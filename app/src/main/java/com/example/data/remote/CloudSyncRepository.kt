package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.example.R
import com.example.data.local.CashTransactionEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.ShopEntity
import com.example.data.local.SmartKhataDatabase
import com.example.data.local.StockMovementEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatusValue
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

enum class CloudSyncStatus {
    SYNCED, SYNCING, OFFLINE, FAILED
}

object SyncEntityTypes {
    const val SHOP = "shops"
    const val PRODUCT = "products"
    const val CUSTOMER = "customers"
    const val SUPPLIER = "suppliers"
    const val SALE = "sales"
    const val PURCHASE = "purchases"
    const val EXPENSE = "expenses"
    const val PAYMENT = "payments"
    const val STOCK_MOVEMENT = "stock_movements"
    const val CASH_TRANSACTION = "cash_transactions"
}

class CloudSyncRepository(
    private val firestore: FirebaseFirestore,
    private val database: SmartKhataDatabase,
    private val preferencesRepository: PreferencesRepository,
    private val appContext: Context,
    private val auth: FirebaseAuth = Firebase.auth
) : CloudSync {
    constructor(
        context: Context,
        database: SmartKhataDatabase,
        preferencesRepository: PreferencesRepository
    ) : this(
        firestore = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        database = database,
        preferencesRepository = preferencesRepository,
        appContext = context.applicationContext
    )

    private val syncMutex = Mutex()
    private val _syncStatus = MutableStateFlow(CloudSyncStatus.SYNCED)
    override val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    private val _lastSyncError = MutableStateFlow<String?>(null)
    override val lastSyncError: StateFlow<String?> = _lastSyncError.asStateFlow()

    private fun requireAuthenticatedUid(expectedUserId: String): String {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before syncing.")
        check(currentUid == expectedUserId) { "Signed-in user changed; refusing cross-user sync." }
        return currentUid
    }

    fun isOnline(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun observeConnectivity(): Flow<Boolean> = callbackFlow {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            trySend(true)
            awaitClose {}
            return@callbackFlow
        }
        trySend(isOnline())
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                trySend(true)
            }

            override fun onLost(network: Network) {
                trySend(isOnline())
            }
        }
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        try {
            cm.registerNetworkCallback(request, callback)
        } catch (_: Exception) {
            trySend(isOnline())
        }
        awaitClose {
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    override suspend fun flushPendingQueue(userId: String): Result<Int> = syncMutex.withLock {
        if (!isOnline()) {
            _syncStatus.value = CloudSyncStatus.OFFLINE
            return Result.success(0)
        }
        val uid = try {
            requireAuthenticatedUid(userId)
        } catch (e: Exception) {
            return Result.failure(e)
        }

        val pendingItems = database.syncQueueDao().getPendingForUser(uid)
        if (pendingItems.isEmpty()) {
            _syncStatus.value = CloudSyncStatus.SYNCED
            _lastSyncError.value = null
            return Result.success(0)
        }

        _syncStatus.value = CloudSyncStatus.SYNCING
        var syncedCount = 0
        var hadFailure = false

        for (item in pendingItems) {
            val result = syncSingleQueueItem(uid, item)
            if (result.isSuccess) {
                database.syncQueueDao().remove(item.operationId)
                markLocalEntitySynced(item.entityType, item.entityId)
                syncedCount++
            } else {
                hadFailure = true
                val errMsg = result.exceptionOrNull()?.localizedMessage ?: "Sync error"
                database.syncQueueDao().markFailed(
                    operationId = item.operationId,
                    status = SyncStatusValue.FAILED,
                    error = errMsg.take(240),
                    now = System.currentTimeMillis()
                )
                _lastSyncError.value = errMsg
            }
        }

        if (hadFailure) {
            _syncStatus.value = if (isOnline()) CloudSyncStatus.FAILED else CloudSyncStatus.OFFLINE
            Result.failure(IllegalStateException(_lastSyncError.value ?: "Some items failed to sync"))
        } else {
            val now = System.currentTimeMillis()
            preferencesRepository.setLastSyncedMillis(now)
            _syncStatus.value = CloudSyncStatus.SYNCED
            _lastSyncError.value = null
            Result.success(syncedCount)
        }
    }

    private suspend fun syncSingleQueueItem(uid: String, item: SyncQueueEntity): Result<Unit> {
        val docRef = firestore.collection("users")
            .document(uid)
            .collection(item.entityType)
            .document(item.entityId)
        val path = docRef.path

        return try {
            if (item.action == "DELETE") {
                docRef.delete().await()
                return Result.success(Unit)
            }

            when (item.entityType) {
                SyncEntityTypes.SHOP -> {
                    val entity = database.shopDao().getById(item.entityId) ?: return Result.success(Unit)
                    upsertDocument(
                        docRef = docRef,
                        createMap = entity.toCreateMap(),
                        updateMap = entity.toUpdateMap(),
                        immutableOnly = false
                    )
                }
                SyncEntityTypes.PRODUCT -> {
                    val entity = database.productDao().getById(item.entityId) ?: return Result.success(Unit)
                    upsertDocument(docRef, entity.toCreateMap(), entity.toUpdateMap(), immutableOnly = false)
                }
                SyncEntityTypes.CUSTOMER -> {
                    val entity = database.customerDao().getById(item.entityId) ?: return Result.success(Unit)
                    upsertDocument(docRef, entity.toCreateMap(), entity.toUpdateMap(), immutableOnly = false)
                }
                SyncEntityTypes.SUPPLIER -> {
                    val entity = database.supplierDao().getById(item.entityId) ?: return Result.success(Unit)
                    upsertDocument(docRef, entity.toCreateMap(), entity.toUpdateMap(), immutableOnly = false)
                }
                SyncEntityTypes.SALE -> {
                    val entity = database.saleDao().getById(item.entityId) ?: return Result.success(Unit)
                    val snap = docRef.get().await()
                    if (!snap.exists()) {
                        docRef.set(entity.toCreateMap()).await()
                    } else if (snap.getString("status") == "COMPLETED" && entity.status == "CANCELLED") {
                        docRef.update(entity.toCancelUpdateMap()).await()
                    }
                }
                SyncEntityTypes.PURCHASE -> {
                    val entity = database.purchaseDao().getById(item.entityId) ?: return Result.success(Unit)
                    val snap = docRef.get().await()
                    if (!snap.exists()) {
                        docRef.set(entity.toCreateMap()).await()
                    } else if (snap.getString("status") == "COMPLETED" && entity.status == "RETURNED") {
                        docRef.update(entity.toReturnUpdateMap()).await()
                    }
                }
                SyncEntityTypes.EXPENSE -> {
                    val entity = database.expenseDao().getById(item.entityId) ?: return Result.success(Unit)
                    upsertDocument(docRef, entity.toCreateMap(), entity.toUpdateMap(), immutableOnly = false)
                }
                SyncEntityTypes.PAYMENT -> {
                    val entity = database.paymentDao().getById(item.entityId) ?: return Result.success(Unit)
                    upsertDocument(docRef, entity.toCreateMap(), emptyMap(), immutableOnly = true)
                }
                SyncEntityTypes.STOCK_MOVEMENT -> {
                    val entity = database.stockMovementDao().getById(item.entityId) ?: return Result.success(Unit)
                    upsertDocument(docRef, entity.toCreateMap(), emptyMap(), immutableOnly = true)
                }
                SyncEntityTypes.CASH_TRANSACTION -> {
                    val entity = database.cashTransactionDao().getById(item.entityId) ?: return Result.success(Unit)
                    upsertDocument(docRef, entity.toCreateMap(), emptyMap(), immutableOnly = true)
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private suspend fun upsertDocument(
        docRef: com.google.firebase.firestore.DocumentReference,
        createMap: Map<String, Any>,
        updateMap: Map<String, Any>,
        immutableOnly: Boolean
    ) {
        val snap = docRef.get().await()
        if (!snap.exists()) {
            docRef.set(createMap).await()
        } else if (!immutableOnly && updateMap.isNotEmpty()) {
            docRef.update(updateMap).await()
        }
    }

    private suspend fun markLocalEntitySynced(entityType: String, entityId: String) {
        when (entityType) {
            SyncEntityTypes.SHOP -> database.shopDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.PRODUCT -> database.productDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.CUSTOMER -> database.customerDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.SUPPLIER -> database.supplierDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.SALE -> database.saleDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.PURCHASE -> database.purchaseDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.EXPENSE -> database.expenseDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.PAYMENT -> database.paymentDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.STOCK_MOVEMENT -> database.stockMovementDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
            SyncEntityTypes.CASH_TRANSACTION -> database.cashTransactionDao().updateSyncStatus(entityId, SyncStatusValue.SYNCED)
        }
    }

    /**
     * Pulls all cloud records from Firestore into Room while preserving any local unsynced pending writes.
     */
    override suspend fun restoreFromCloud(userId: String): Result<Int> = syncMutex.withLock {
        if (!isOnline()) {
            _syncStatus.value = CloudSyncStatus.OFFLINE
            return Result.failure(IllegalStateException("Device is offline"))
        }
        val uid = try {
            requireAuthenticatedUid(userId)
        } catch (e: Exception) {
            return Result.failure(e)
        }

        _syncStatus.value = CloudSyncStatus.SYNCING
        val basePath = "users/$uid"
        return try {
            val userDoc = firestore.collection("users").document(uid)
            var restored = 0

            // 1. Shops
            val pendingShops = database.syncQueueDao().getPendingEntityIds(uid, SyncEntityTypes.SHOP).toSet()
            val shopDocs = userDoc.collection(SyncEntityTypes.SHOP).get().await()
            for (doc in shopDocs.documents) {
                if (doc.id in pendingShops) continue
                val d = doc.data ?: continue
                database.shopDao().upsert(
                    ShopEntity(
                        id = doc.id,
                        userId = uid,
                        name = d["name"] as? String ?: continue,
                        ownerName = d["ownerName"] as? String ?: "",
                        phone = d["phone"] as? String ?: "",
                        address = d["address"] as? String ?: "",
                        category = d["category"] as? String ?: "General Retail",
                        currencyCode = d["currencyCode"] as? String ?: "BDT",
                        openingCashBalance = (d["openingCashBalance"] as? Number)?.toDouble() ?: 0.0,
                        createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                        updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                        syncStatus = SyncStatusValue.SYNCED
                    )
                )
                restored++
            }

            // 2. Products
            val pendingProducts = database.syncQueueDao().getPendingEntityIds(uid, SyncEntityTypes.PRODUCT).toSet()
            val productDocs = userDoc.collection(SyncEntityTypes.PRODUCT).get().await()
            val products = productDocs.documents.mapNotNull { doc ->
                if (doc.id in pendingProducts) return@mapNotNull null
                val d = doc.data ?: return@mapNotNull null
                ProductEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    name = d["name"] as? String ?: return@mapNotNull null,
                    sku = d["sku"] as? String ?: "",
                    barcode = d["barcode"] as? String ?: "",
                    category = d["category"] as? String ?: "Other",
                    unit = d["unit"] as? String ?: "Piece",
                    purchasePrice = (d["purchasePrice"] as? Number)?.toDouble() ?: 0.0,
                    sellingPrice = (d["sellingPrice"] as? Number)?.toDouble() ?: 0.0,
                    currentStock = (d["currentStock"] as? Number)?.toDouble() ?: 0.0,
                    minStockAlert = (d["minStockAlert"] as? Number)?.toDouble() ?: 5.0,
                    description = d["description"] as? String ?: "",
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (products.isNotEmpty()) {
                database.productDao().upsertAll(products)
                restored += products.size
            }

            // 3. Customers
            val pendingCust = database.syncQueueDao().getPendingEntityIds(uid, SyncEntityTypes.CUSTOMER).toSet()
            val custDocs = userDoc.collection(SyncEntityTypes.CUSTOMER).get().await()
            val customers = custDocs.documents.mapNotNull { doc ->
                if (doc.id in pendingCust) return@mapNotNull null
                val d = doc.data ?: return@mapNotNull null
                CustomerEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    name = d["name"] as? String ?: return@mapNotNull null,
                    phone = d["phone"] as? String ?: "",
                    address = d["address"] as? String ?: "",
                    openingBalance = (d["openingBalance"] as? Number)?.toDouble() ?: 0.0,
                    totalPurchase = (d["totalPurchase"] as? Number)?.toDouble() ?: 0.0,
                    totalPaid = (d["totalPaid"] as? Number)?.toDouble() ?: 0.0,
                    currentDue = (d["currentDue"] as? Number)?.toDouble() ?: 0.0,
                    lastTransactionMillis = (d["lastTransactionMillis"] as? Number)?.toLong() ?: 0L,
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (customers.isNotEmpty()) {
                database.customerDao().upsertAll(customers)
                restored += customers.size
            }

            // 4. Suppliers
            val pendingSupp = database.syncQueueDao().getPendingEntityIds(uid, SyncEntityTypes.SUPPLIER).toSet()
            val suppDocs = userDoc.collection(SyncEntityTypes.SUPPLIER).get().await()
            val suppliers = suppDocs.documents.mapNotNull { doc ->
                if (doc.id in pendingSupp) return@mapNotNull null
                val d = doc.data ?: return@mapNotNull null
                SupplierEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    name = d["name"] as? String ?: return@mapNotNull null,
                    phone = d["phone"] as? String ?: "",
                    address = d["address"] as? String ?: "",
                    openingBalance = (d["openingBalance"] as? Number)?.toDouble() ?: 0.0,
                    totalPurchase = (d["totalPurchase"] as? Number)?.toDouble() ?: 0.0,
                    totalPaid = (d["totalPaid"] as? Number)?.toDouble() ?: 0.0,
                    currentPayable = (d["currentPayable"] as? Number)?.toDouble() ?: 0.0,
                    lastTransactionMillis = (d["lastTransactionMillis"] as? Number)?.toLong() ?: 0L,
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (suppliers.isNotEmpty()) {
                database.supplierDao().upsertAll(suppliers)
                restored += suppliers.size
            }

            // 5. Sales
            val pendingSales = database.syncQueueDao().getPendingEntityIds(uid, SyncEntityTypes.SALE).toSet()
            val saleDocs = userDoc.collection(SyncEntityTypes.SALE).get().await()
            val sales = saleDocs.documents.mapNotNull { doc ->
                if (doc.id in pendingSales) return@mapNotNull null
                val d = doc.data ?: return@mapNotNull null
                SaleEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    transactionNumber = d["transactionNumber"] as? String ?: "",
                    customerId = d["customerId"] as? String,
                    customerName = d["customerName"] as? String ?: "Walk-in",
                    subtotal = (d["subtotal"] as? Number)?.toDouble() ?: 0.0,
                    discount = (d["discount"] as? Number)?.toDouble() ?: 0.0,
                    additionalCharge = (d["additionalCharge"] as? Number)?.toDouble() ?: 0.0,
                    totalAmount = (d["totalAmount"] as? Number)?.toDouble() ?: 0.0,
                    totalCogs = (d["totalCogs"] as? Number)?.toDouble() ?: 0.0,
                    paidAmount = (d["paidAmount"] as? Number)?.toDouble() ?: 0.0,
                    dueAmount = (d["dueAmount"] as? Number)?.toDouble() ?: 0.0,
                    paymentMethod = d["paymentMethod"] as? String ?: "CASH",
                    paymentAccount = d["paymentAccount"] as? String ?: "CASH",
                    status = d["status"] as? String ?: "COMPLETED",
                    itemsSummary = d["itemsSummary"] as? String ?: "",
                    itemCount = (d["itemCount"] as? Number)?.toInt() ?: 0,
                    note = d["note"] as? String ?: "",
                    transactionDateMillis = (d["transactionDateMillis"] as? Number)?.toLong() ?: 0L,
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (sales.isNotEmpty()) {
                database.saleDao().upsertSales(sales)
                restored += sales.size
            }

            // 6. Purchases
            val pendingPur = database.syncQueueDao().getPendingEntityIds(uid, SyncEntityTypes.PURCHASE).toSet()
            val purDocs = userDoc.collection(SyncEntityTypes.PURCHASE).get().await()
            val purchases = purDocs.documents.mapNotNull { doc ->
                if (doc.id in pendingPur) return@mapNotNull null
                val d = doc.data ?: return@mapNotNull null
                PurchaseEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    transactionNumber = d["transactionNumber"] as? String ?: "",
                    supplierId = d["supplierId"] as? String,
                    supplierName = d["supplierName"] as? String ?: "Supplier",
                    totalAmount = (d["totalAmount"] as? Number)?.toDouble() ?: 0.0,
                    paidAmount = (d["paidAmount"] as? Number)?.toDouble() ?: 0.0,
                    dueAmount = (d["dueAmount"] as? Number)?.toDouble() ?: 0.0,
                    paymentMethod = d["paymentMethod"] as? String ?: "CASH",
                    paymentAccount = d["paymentAccount"] as? String ?: "CASH",
                    status = d["status"] as? String ?: "COMPLETED",
                    itemsSummary = d["itemsSummary"] as? String ?: "",
                    itemCount = (d["itemCount"] as? Number)?.toInt() ?: 0,
                    note = d["note"] as? String ?: "",
                    transactionDateMillis = (d["transactionDateMillis"] as? Number)?.toLong() ?: 0L,
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (purchases.isNotEmpty()) {
                database.purchaseDao().upsertPurchases(purchases)
                restored += purchases.size
            }

            // 7. Expenses
            val pendingExp = database.syncQueueDao().getPendingEntityIds(uid, SyncEntityTypes.EXPENSE).toSet()
            val expDocs = userDoc.collection(SyncEntityTypes.EXPENSE).get().await()
            val expenses = expDocs.documents.mapNotNull { doc ->
                if (doc.id in pendingExp) return@mapNotNull null
                val d = doc.data ?: return@mapNotNull null
                ExpenseEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    transactionNumber = d["transactionNumber"] as? String ?: "",
                    category = d["category"] as? String ?: "Other Expenses",
                    title = d["title"] as? String ?: "",
                    amount = (d["amount"] as? Number)?.toDouble() ?: 0.0,
                    paymentAccount = d["paymentAccount"] as? String ?: "CASH",
                    note = d["note"] as? String ?: "",
                    transactionDateMillis = (d["transactionDateMillis"] as? Number)?.toLong() ?: 0L,
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (expenses.isNotEmpty()) {
                database.expenseDao().upsertAll(expenses)
                restored += expenses.size
            }

            // 8. Payments
            val payDocs = userDoc.collection(SyncEntityTypes.PAYMENT).get().await()
            val payments = payDocs.documents.mapNotNull { doc ->
                val d = doc.data ?: return@mapNotNull null
                PaymentEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    transactionNumber = d["transactionNumber"] as? String ?: "",
                    partyType = d["partyType"] as? String ?: "CUSTOMER",
                    partyId = d["partyId"] as? String ?: "",
                    partyName = d["partyName"] as? String ?: "",
                    direction = d["direction"] as? String ?: "RECEIVE",
                    amount = (d["amount"] as? Number)?.toDouble() ?: 0.0,
                    paymentAccount = d["paymentAccount"] as? String ?: "CASH",
                    note = d["note"] as? String ?: "",
                    transactionDateMillis = (d["transactionDateMillis"] as? Number)?.toLong() ?: 0L,
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    updatedAtMillis = doc.getTimestamp("updatedAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (payments.isNotEmpty()) {
                database.paymentDao().upsertAll(payments)
                restored += payments.size
            }

            // 9. Stock Movements
            val smDocs = userDoc.collection(SyncEntityTypes.STOCK_MOVEMENT).get().await()
            val movements = smDocs.documents.mapNotNull { doc ->
                val d = doc.data ?: return@mapNotNull null
                StockMovementEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    productId = d["productId"] as? String ?: "",
                    productName = d["productName"] as? String ?: "",
                    movementType = d["movementType"] as? String ?: "OPENING",
                    quantityDelta = (d["quantityDelta"] as? Number)?.toDouble() ?: 0.0,
                    unitCost = (d["unitCost"] as? Number)?.toDouble() ?: 0.0,
                    resultingStock = (d["resultingStock"] as? Number)?.toDouble() ?: 0.0,
                    reason = d["reason"] as? String ?: "",
                    referenceId = d["referenceId"] as? String,
                    createdAtMillis = (d["createdAtMillis"] as? Number)?.toLong() ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (movements.isNotEmpty()) {
                database.stockMovementDao().upsertAll(movements)
                restored += movements.size
            }

            // 10. Cash Transactions
            val ctDocs = userDoc.collection(SyncEntityTypes.CASH_TRANSACTION).get().await()
            val cashTxs = ctDocs.documents.mapNotNull { doc ->
                val d = doc.data ?: return@mapNotNull null
                CashTransactionEntity(
                    id = doc.id,
                    userId = uid,
                    shopId = d["shopId"] as? String ?: "",
                    accountType = d["accountType"] as? String ?: "CASH",
                    direction = d["direction"] as? String ?: "IN",
                    category = d["category"] as? String ?: "ADJUSTMENT",
                    amount = (d["amount"] as? Number)?.toDouble() ?: 0.0,
                    description = d["description"] as? String ?: "",
                    referenceId = d["referenceId"] as? String,
                    transactionDateMillis = (d["transactionDateMillis"] as? Number)?.toLong() ?: 0L,
                    createdAtMillis = doc.getTimestamp("createdAt")?.toDate()?.time ?: System.currentTimeMillis(),
                    syncStatus = SyncStatusValue.SYNCED
                )
            }
            if (cashTxs.isNotEmpty()) {
                database.cashTransactionDao().upsertAll(cashTxs)
                restored += cashTxs.size
            }

            preferencesRepository.setLastSyncedMillis(System.currentTimeMillis())
            _syncStatus.value = CloudSyncStatus.SYNCED
            _lastSyncError.value = null
            Result.success(restored)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, basePath)
            _syncStatus.value = if (isOnline()) CloudSyncStatus.FAILED else CloudSyncStatus.OFFLINE
            _lastSyncError.value = e.localizedMessage ?: "Cloud restore failed"
            Result.failure(e)
        }
    }

    override fun setOfflineStatus() {
        _syncStatus.value = CloudSyncStatus.OFFLINE
    }
}

// --- 1:1 FIRESTORE RULE-ALIGNED SERIALIZATION MAPS (NO 'id' KEY, NO EXPLICIT NULLS) ---

private fun nonNullMap(vararg pairs: Pair<String, Any?>): Map<String, Any> {
    val result = LinkedHashMap<String, Any>()
    for ((k, v) in pairs) {
        if (v != null) result[k] = v
    }
    return result
}

private fun ShopEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "name" to name.take(120),
    "ownerName" to ownerName.take(120),
    "phone" to phone.take(30).ifBlank { null },
    "address" to address.take(250).ifBlank { null },
    "category" to category.take(60),
    "currencyCode" to currencyCode.take(6),
    "openingCashBalance" to openingCashBalance.coerceAtLeast(0.0),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun ShopEntity.toUpdateMap(): Map<String, Any> = nonNullMap(
    "name" to name.take(120),
    "ownerName" to ownerName.take(120),
    "phone" to phone.take(30),
    "address" to address.take(250),
    "category" to category.take(60),
    "currencyCode" to currencyCode.take(6),
    "openingCashBalance" to openingCashBalance.coerceAtLeast(0.0),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun ProductEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "name" to name.take(120),
    "sku" to sku.take(60).ifBlank { null },
    "barcode" to barcode.take(80).ifBlank { null },
    "category" to category.take(60),
    "unit" to unit.take(30),
    "purchasePrice" to purchasePrice.coerceAtLeast(0.0),
    "sellingPrice" to sellingPrice.coerceAtLeast(0.0),
    "currentStock" to currentStock.coerceAtLeast(0.0),
    "minStockAlert" to minStockAlert.coerceAtLeast(0.0),
    "description" to description.take(300).ifBlank { null },
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun ProductEntity.toUpdateMap(): Map<String, Any> = nonNullMap(
    "name" to name.take(120),
    "sku" to sku.take(60),
    "barcode" to barcode.take(80),
    "category" to category.take(60),
    "unit" to unit.take(30),
    "purchasePrice" to purchasePrice.coerceAtLeast(0.0),
    "sellingPrice" to sellingPrice.coerceAtLeast(0.0),
    "currentStock" to currentStock.coerceAtLeast(0.0),
    "minStockAlert" to minStockAlert.coerceAtLeast(0.0),
    "description" to description.take(300),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun CustomerEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "name" to name.take(120),
    "phone" to phone.take(30).ifBlank { null },
    "address" to address.take(250).ifBlank { null },
    "openingBalance" to openingBalance,
    "totalPurchase" to totalPurchase.coerceAtLeast(0.0),
    "totalPaid" to totalPaid.coerceAtLeast(0.0),
    "currentDue" to currentDue,
    "lastTransactionMillis" to lastTransactionMillis.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun CustomerEntity.toUpdateMap(): Map<String, Any> = nonNullMap(
    "name" to name.take(120),
    "phone" to phone.take(30),
    "address" to address.take(250),
    "openingBalance" to openingBalance,
    "totalPurchase" to totalPurchase.coerceAtLeast(0.0),
    "totalPaid" to totalPaid.coerceAtLeast(0.0),
    "currentDue" to currentDue,
    "lastTransactionMillis" to lastTransactionMillis.coerceAtLeast(0L),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun SupplierEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "name" to name.take(120),
    "phone" to phone.take(30).ifBlank { null },
    "address" to address.take(250).ifBlank { null },
    "openingBalance" to openingBalance,
    "totalPurchase" to totalPurchase.coerceAtLeast(0.0),
    "totalPaid" to totalPaid.coerceAtLeast(0.0),
    "currentPayable" to currentPayable,
    "lastTransactionMillis" to lastTransactionMillis.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun SupplierEntity.toUpdateMap(): Map<String, Any> = nonNullMap(
    "name" to name.take(120),
    "phone" to phone.take(30),
    "address" to address.take(250),
    "openingBalance" to openingBalance,
    "totalPurchase" to totalPurchase.coerceAtLeast(0.0),
    "totalPaid" to totalPaid.coerceAtLeast(0.0),
    "currentPayable" to currentPayable,
    "lastTransactionMillis" to lastTransactionMillis.coerceAtLeast(0L),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun SaleEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "transactionNumber" to transactionNumber.take(40),
    "customerId" to customerId?.take(128)?.ifBlank { null },
    "customerName" to customerName.take(120),
    "subtotal" to subtotal.coerceAtLeast(0.0),
    "discount" to discount.coerceAtLeast(0.0),
    "additionalCharge" to additionalCharge.coerceAtLeast(0.0),
    "totalAmount" to totalAmount.coerceAtLeast(0.0),
    "totalCogs" to totalCogs.coerceAtLeast(0.0),
    "paidAmount" to paidAmount.coerceAtLeast(0.0),
    "dueAmount" to dueAmount.coerceAtLeast(0.0),
    "paymentMethod" to paymentMethod,
    "paymentAccount" to paymentAccount,
    "status" to status,
    "itemsSummary" to itemsSummary.take(1000),
    "itemCount" to itemCount.coerceAtLeast(0),
    "note" to note.take(300).ifBlank { null },
    "transactionDateMillis" to transactionDateMillis.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun SaleEntity.toCancelUpdateMap(): Map<String, Any> = nonNullMap(
    "status" to "CANCELLED",
    "note" to note.take(300),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun PurchaseEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "transactionNumber" to transactionNumber.take(40),
    "supplierId" to supplierId?.take(128)?.ifBlank { null },
    "supplierName" to supplierName.take(120),
    "totalAmount" to totalAmount.coerceAtLeast(0.0),
    "paidAmount" to paidAmount.coerceAtLeast(0.0),
    "dueAmount" to dueAmount.coerceAtLeast(0.0),
    "paymentMethod" to paymentMethod,
    "paymentAccount" to paymentAccount,
    "status" to status,
    "itemsSummary" to itemsSummary.take(1000),
    "itemCount" to itemCount.coerceAtLeast(0),
    "note" to note.take(300).ifBlank { null },
    "transactionDateMillis" to transactionDateMillis.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun PurchaseEntity.toReturnUpdateMap(): Map<String, Any> = nonNullMap(
    "status" to "RETURNED",
    "note" to note.take(300),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun ExpenseEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "transactionNumber" to transactionNumber.take(40),
    "category" to category.take(60),
    "title" to title.take(150),
    "amount" to amount.coerceAtLeast(0.01),
    "paymentAccount" to paymentAccount,
    "note" to note.take(300).ifBlank { null },
    "transactionDateMillis" to transactionDateMillis.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun ExpenseEntity.toUpdateMap(): Map<String, Any> = nonNullMap(
    "category" to category.take(60),
    "title" to title.take(150),
    "amount" to amount.coerceAtLeast(0.01),
    "paymentAccount" to paymentAccount,
    "note" to note.take(300),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun PaymentEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "transactionNumber" to transactionNumber.take(40),
    "partyType" to partyType,
    "partyId" to partyId,
    "partyName" to partyName.take(120),
    "direction" to direction,
    "amount" to amount.coerceAtLeast(0.01),
    "paymentAccount" to paymentAccount,
    "note" to note.take(300).ifBlank { null },
    "transactionDateMillis" to transactionDateMillis.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun StockMovementEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "productId" to productId,
    "productName" to productName.take(120),
    "movementType" to movementType,
    "quantityDelta" to quantityDelta,
    "unitCost" to unitCost.coerceAtLeast(0.0),
    "resultingStock" to resultingStock.coerceAtLeast(0.0),
    "reason" to reason.take(200),
    "referenceId" to referenceId?.take(128)?.ifBlank { null },
    "createdAtMillis" to createdAtMillis.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)

private fun CashTransactionEntity.toCreateMap(): Map<String, Any> = nonNullMap(
    "userId" to userId,
    "shopId" to shopId,
    "accountType" to accountType,
    "direction" to direction,
    "category" to category,
    "amount" to amount.coerceAtLeast(0.0),
    "description" to description.take(250),
    "referenceId" to referenceId?.take(128)?.ifBlank { null },
    "transactionDateMillis" to transactionDateMillis.coerceAtLeast(0L),
    "createdAt" to FieldValue.serverTimestamp(),
    "updatedAt" to FieldValue.serverTimestamp()
)
