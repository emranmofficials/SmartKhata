package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.CashTransactionEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.PurchaseItemEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.ShopEntity
import com.example.data.local.SmartKhataDatabase
import com.example.data.local.StockMovementEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncQueueEntity
import com.example.data.local.SyncStatusValue
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.CloudSyncStatus
import com.example.data.remote.SyncEntityTypes
import com.example.domain.AccountingEngine
import com.example.domain.SaleCartLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.util.UUID

data class PurchaseCartLine(
    val productId: String,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitCost: Double
) {
    val lineTotal: Double get() = AccountingEngine.roundMoney(quantity * unitCost)
}

/**
 * Offline-first repository combining atomic Room transactions (Local Source of Truth),
 * AccountingEngine business rules, and automatic Firestore Sync Queue orchestration.
 */
class SmartKhataRepository(
    private val database: SmartKhataDatabase,
    private val cloudSyncRepository: CloudSyncRepository
) {
    val syncStatus: StateFlow<CloudSyncStatus> = cloudSyncRepository.syncStatus
    val lastSyncError: StateFlow<String?> = cloudSyncRepository.lastSyncError

    fun observeConnectivity(): Flow<Boolean> = cloudSyncRepository.observeConnectivity()
    fun observeShop(userId: String): Flow<ShopEntity?> = database.shopDao().observeShop(userId)
    fun observeProducts(userId: String): Flow<List<ProductEntity>> = database.productDao().observeProducts(userId)
    fun observeCustomers(userId: String): Flow<List<CustomerEntity>> = database.customerDao().observeCustomers(userId)
    fun observeSuppliers(userId: String): Flow<List<SupplierEntity>> = database.supplierDao().observeSuppliers(userId)
    fun observeSales(userId: String): Flow<List<SaleEntity>> = database.saleDao().observeSales(userId)
    fun observeSaleItems(userId: String): Flow<List<SaleItemEntity>> = database.saleDao().observeAllSaleItems(userId)
    fun observePurchases(userId: String): Flow<List<PurchaseEntity>> = database.purchaseDao().observePurchases(userId)
    fun observeExpenses(userId: String): Flow<List<ExpenseEntity>> = database.expenseDao().observeExpenses(userId)
    fun observePayments(userId: String): Flow<List<PaymentEntity>> = database.paymentDao().observePayments(userId)
    fun observeStockMovements(userId: String): Flow<List<StockMovementEntity>> = database.stockMovementDao().observeStockMovements(userId)
    fun observeCashTransactions(userId: String): Flow<List<CashTransactionEntity>> = database.cashTransactionDao().observeCashTransactions(userId)
    fun observePendingSyncCount(userId: String): Flow<Int> = database.syncQueueDao().observePendingCount(userId)

    private fun newId(): String = UUID.randomUUID().toString()

    private fun txNumber(prefix: String): String {
        val suffix = (System.currentTimeMillis() % 1_000_000L).toString().padStart(6, '0')
        return "$prefix-$suffix"
    }

    private suspend fun enqueueUpsert(userId: String, entityType: String, entityId: String, now: Long) {
        database.syncQueueDao().enqueue(
            SyncQueueEntity(
                operationId = "${entityType}_${entityId}",
                userId = userId,
                entityType = entityType,
                entityId = entityId,
                action = "UPSERT",
                status = SyncStatusValue.PENDING,
                createdAtMillis = now,
                updatedAtMillis = now
            )
        )
    }

    suspend fun triggerSync(userId: String): Result<Int> = cloudSyncRepository.flushPendingQueue(userId)

    suspend fun restoreFromCloud(userId: String): Result<Int> = cloudSyncRepository.restoreFromCloud(userId)

    fun setOfflineStatus() = cloudSyncRepository.setOfflineStatus()

    suspend fun createOrUpdateShop(
        userId: String,
        existingShop: ShopEntity?,
        name: String,
        ownerName: String,
        phone: String,
        address: String,
        category: String,
        currencyCode: String,
        openingCashBalance: Double
    ): Result<ShopEntity> = runSafe {
        require(name.isNotBlank()) { "Shop name is required" }
        require(ownerName.isNotBlank()) { "Owner name is required" }
        require(openingCashBalance >= 0.0) { "Opening balance cannot be negative" }

        val now = System.currentTimeMillis()
        val shopId = existingShop?.id ?: newId()
        val entity = ShopEntity(
            id = shopId,
            userId = userId,
            name = name.trim().take(120),
            ownerName = ownerName.trim().take(120),
            phone = phone.trim().take(30),
            address = address.trim().take(250),
            category = category.trim().ifBlank { "General Retail" }.take(60),
            currencyCode = currencyCode.trim().ifBlank { "BDT" }.take(6),
            openingCashBalance = AccountingEngine.roundMoney(openingCashBalance),
            createdAtMillis = existingShop?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatusValue.PENDING
        )

        database.withTransaction {
            database.shopDao().upsert(entity)
            enqueueUpsert(userId, SyncEntityTypes.SHOP, shopId, now)

            if (existingShop == null && openingCashBalance > 0.0) {
                val cashId = newId()
                database.cashTransactionDao().upsert(
                    CashTransactionEntity(
                        id = cashId,
                        userId = userId,
                        shopId = shopId,
                        accountType = "CASH",
                        direction = "IN",
                        category = "OPENING_BALANCE",
                        amount = AccountingEngine.roundMoney(openingCashBalance),
                        description = "Opening Cash Balance",
                        referenceId = shopId,
                        transactionDateMillis = now,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, cashId, now)
            }
        }
        cloudSyncRepository.flushPendingQueue(userId)
        entity
    }

    suspend fun saveProduct(
        userId: String,
        shopId: String,
        existing: ProductEntity?,
        name: String,
        sku: String,
        barcode: String,
        category: String,
        unit: String,
        purchasePrice: Double,
        sellingPrice: Double,
        initialStock: Double,
        minStockAlert: Double,
        description: String
    ): Result<ProductEntity> = runSafe {
        require(name.isNotBlank()) { "Product name is required" }
        require(purchasePrice >= 0.0 && sellingPrice >= 0.0) { "Prices cannot be negative" }
        require(initialStock >= 0.0 && minStockAlert >= 0.0) { "Stock values cannot be negative" }

        val now = System.currentTimeMillis()
        val id = existing?.id ?: newId()
        val stockToSave = existing?.currentStock ?: initialStock
        val entity = ProductEntity(
            id = id,
            userId = userId,
            shopId = shopId,
            name = name.trim().take(120),
            sku = sku.trim().take(60),
            barcode = barcode.trim().take(80),
            category = category.trim().ifBlank { "General" }.take(60),
            unit = unit.trim().ifBlank { "Piece" }.take(30),
            purchasePrice = AccountingEngine.roundMoney(purchasePrice),
            sellingPrice = AccountingEngine.roundMoney(sellingPrice),
            currentStock = stockToSave,
            minStockAlert = minStockAlert,
            description = description.trim().take(300),
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatusValue.PENDING
        )

        database.withTransaction {
            database.productDao().upsert(entity)
            enqueueUpsert(userId, SyncEntityTypes.PRODUCT, id, now)

            if (existing == null && initialStock > 0.0) {
                val moveId = newId()
                database.stockMovementDao().upsert(
                    StockMovementEntity(
                        id = moveId,
                        userId = userId,
                        shopId = shopId,
                        productId = id,
                        productName = entity.name,
                        movementType = "OPENING",
                        quantityDelta = initialStock,
                        unitCost = entity.purchasePrice,
                        resultingStock = initialStock,
                        reason = "Opening Stock",
                        referenceId = id,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.STOCK_MOVEMENT, moveId, now)
            }
        }
        cloudSyncRepository.flushPendingQueue(userId)
        entity
    }

    suspend fun adjustStock(
        userId: String,
        shopId: String,
        productId: String,
        isAddition: Boolean,
        quantity: Double,
        reason: String
    ): Result<Unit> = runSafe {
        require(quantity > 0.0) { "Adjustment quantity must be greater than zero" }
        require(reason.isNotBlank()) { "Adjustment reason is required" }

        val now = System.currentTimeMillis()
        database.withTransaction {
            val product = database.productDao().getById(productId)
                ?: error("Product not found")
            val delta = if (isAddition) quantity else -quantity
            val newStock = product.currentStock + delta
            if (newStock < -1e-6) {
                error("Cannot adjust stock below zero (current: ${product.currentStock})")
            }
            val safeNewStock = newStock.coerceAtLeast(0.0)
            database.productDao().upsert(
                product.copy(
                    currentStock = safeNewStock,
                    updatedAtMillis = now,
                    syncStatus = SyncStatusValue.PENDING
                )
            )
            enqueueUpsert(userId, SyncEntityTypes.PRODUCT, product.id, now)

            val moveId = newId()
            database.stockMovementDao().upsert(
                StockMovementEntity(
                    id = moveId,
                    userId = userId,
                    shopId = shopId,
                    productId = product.id,
                    productName = product.name,
                    movementType = if (isAddition) "ADJUSTMENT_IN" else "ADJUSTMENT_OUT",
                    quantityDelta = delta,
                    unitCost = product.purchasePrice,
                    resultingStock = safeNewStock,
                    reason = reason.trim().take(200),
                    referenceId = product.id,
                    createdAtMillis = now,
                    syncStatus = SyncStatusValue.PENDING
                )
            )
            enqueueUpsert(userId, SyncEntityTypes.STOCK_MOVEMENT, moveId, now)
        }
        cloudSyncRepository.flushPendingQueue(userId)
    }

    suspend fun saveCustomer(
        userId: String,
        shopId: String,
        existing: CustomerEntity?,
        name: String,
        phone: String,
        address: String,
        openingBalance: Double
    ): Result<CustomerEntity> = runSafe {
        require(name.isNotBlank()) { "Customer name is required" }
        val now = System.currentTimeMillis()
        val id = existing?.id ?: newId()
        val due = existing?.currentDue ?: AccountingEngine.roundMoney(openingBalance)
        val entity = CustomerEntity(
            id = id,
            userId = userId,
            shopId = shopId,
            name = name.trim().take(120),
            phone = phone.trim().take(30),
            address = address.trim().take(250),
            openingBalance = existing?.openingBalance ?: AccountingEngine.roundMoney(openingBalance),
            totalPurchase = existing?.totalPurchase ?: 0.0,
            totalPaid = existing?.totalPaid ?: 0.0,
            currentDue = due,
            lastTransactionMillis = existing?.lastTransactionMillis ?: now,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatusValue.PENDING
        )
        database.withTransaction {
            database.customerDao().upsert(entity)
            enqueueUpsert(userId, SyncEntityTypes.CUSTOMER, id, now)
        }
        cloudSyncRepository.flushPendingQueue(userId)
        entity
    }

    suspend fun saveSupplier(
        userId: String,
        shopId: String,
        existing: SupplierEntity?,
        name: String,
        phone: String,
        address: String,
        openingBalance: Double
    ): Result<SupplierEntity> = runSafe {
        require(name.isNotBlank()) { "Supplier name is required" }
        val now = System.currentTimeMillis()
        val id = existing?.id ?: newId()
        val payable = existing?.currentPayable ?: AccountingEngine.roundMoney(openingBalance)
        val entity = SupplierEntity(
            id = id,
            userId = userId,
            shopId = shopId,
            name = name.trim().take(120),
            phone = phone.trim().take(30),
            address = address.trim().take(250),
            openingBalance = existing?.openingBalance ?: AccountingEngine.roundMoney(openingBalance),
            totalPurchase = existing?.totalPurchase ?: 0.0,
            totalPaid = existing?.totalPaid ?: 0.0,
            currentPayable = payable,
            lastTransactionMillis = existing?.lastTransactionMillis ?: now,
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now,
            syncStatus = SyncStatusValue.PENDING
        )
        database.withTransaction {
            database.supplierDao().upsert(entity)
            enqueueUpsert(userId, SyncEntityTypes.SUPPLIER, id, now)
        }
        cloudSyncRepository.flushPendingQueue(userId)
        entity
    }

    suspend fun createSale(
        userId: String,
        shopId: String,
        lines: List<SaleCartLine>,
        customerId: String?,
        customerName: String,
        discount: Double,
        additionalCharge: Double,
        paidAmount: Double,
        paymentMethod: String,
        paymentAccount: String,
        note: String
    ): Result<SaleEntity> = runSafe {
        val validation = AccountingEngine.validateStockForSale(lines)
        if (validation.isFailure) throw validation.exceptionOrNull()!!

        val calc = AccountingEngine.calculateSale(
            lines = lines,
            discount = discount,
            additionalCharge = additionalCharge,
            paidAmount = paidAmount,
            hasTrackedCustomer = !customerId.isNullOrBlank()
        )
        if (calc.dueAmount > 0.004 && customerId.isNullOrBlank()) {
            error("Please select a customer for credit/due sales")
        }

        val now = System.currentTimeMillis()
        val saleId = newId()
        val txNo = txNumber("SL")
        val summary = lines.joinToString(", ") { "${it.productName} x${it.quantity.let { q -> if (q % 1.0 == 0.0) q.toInt().toString() else q.toString() }}" }.take(1000)

        val saleEntity = SaleEntity(
            id = saleId,
            userId = userId,
            shopId = shopId,
            transactionNumber = txNo,
            customerId = customerId?.ifBlank { null },
            customerName = customerName.ifBlank { "Walk-in Customer" }.take(120),
            subtotal = calc.subtotal,
            discount = calc.discount,
            additionalCharge = calc.additionalCharge,
            totalAmount = calc.totalAmount,
            totalCogs = calc.totalCogs,
            paidAmount = calc.paidAmount,
            dueAmount = calc.dueAmount,
            paymentMethod = paymentMethod,
            paymentAccount = paymentAccount,
            status = "COMPLETED",
            itemsSummary = summary,
            itemCount = lines.size,
            note = note.trim().take(300),
            transactionDateMillis = now,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatusValue.PENDING
        )

        database.withTransaction {
            // 1. Verify fresh stock inside transaction & deduct
            val saleItems = mutableListOf<SaleItemEntity>()
            for (line in lines) {
                val product = database.productDao().getById(line.productId)
                    ?: error("Product ${line.productName} not found")
                if (line.quantity > product.currentStock + 1e-6) {
                    error("Insufficient stock for ${product.name}")
                }
                val newStock = (product.currentStock - line.quantity).coerceAtLeast(0.0)
                database.productDao().upsert(
                    product.copy(
                        currentStock = newStock,
                        updatedAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.PRODUCT, product.id, now)

                saleItems.add(
                    SaleItemEntity(
                        id = newId(),
                        saleId = saleId,
                        userId = userId,
                        productId = product.id,
                        productName = product.name,
                        unit = product.unit,
                        quantity = line.quantity,
                        unitSellingPrice = line.unitSellingPrice,
                        unitPurchaseCost = product.purchasePrice,
                        lineTotal = line.lineTotal
                    )
                )

                val moveId = newId()
                database.stockMovementDao().upsert(
                    StockMovementEntity(
                        id = moveId,
                        userId = userId,
                        shopId = shopId,
                        productId = product.id,
                        productName = product.name,
                        movementType = "SALE",
                        quantityDelta = -line.quantity,
                        unitCost = product.purchasePrice,
                        resultingStock = newStock,
                        reason = "Sale $txNo",
                        referenceId = saleId,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.STOCK_MOVEMENT, moveId, now)
            }

            // 2. Save Sale & SaleItems
            database.saleDao().upsertSale(saleEntity)
            database.saleDao().insertItems(saleItems)
            enqueueUpsert(userId, SyncEntityTypes.SALE, saleId, now)

            // 3. Update Customer Ledger if tracked
            if (!customerId.isNullOrBlank()) {
                val customer = database.customerDao().getById(customerId)
                if (customer != null) {
                    database.customerDao().upsert(
                        customer.copy(
                            totalPurchase = AccountingEngine.roundMoney(customer.totalPurchase + calc.totalAmount),
                            totalPaid = AccountingEngine.roundMoney(customer.totalPaid + calc.paidAmount),
                            currentDue = AccountingEngine.roundMoney(customer.currentDue + calc.customerBalanceDelta),
                            lastTransactionMillis = now,
                            updatedAtMillis = now,
                            syncStatus = SyncStatusValue.PENDING
                        )
                    )
                    enqueueUpsert(userId, SyncEntityTypes.CUSTOMER, customer.id, now)
                }
            }

            // 4. Record Cash Inflow if paidAmount > 0
            if (calc.paidAmount > 0.0) {
                val cashId = newId()
                database.cashTransactionDao().upsert(
                    CashTransactionEntity(
                        id = cashId,
                        userId = userId,
                        shopId = shopId,
                        accountType = paymentAccount,
                        direction = "IN",
                        category = "SALE",
                        amount = calc.paidAmount,
                        description = "Sale $txNo (${saleEntity.customerName})",
                        referenceId = saleId,
                        transactionDateMillis = now,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, cashId, now)
            }
        }
        cloudSyncRepository.flushPendingQueue(userId)
        saleEntity
    }

    suspend fun cancelSale(userId: String, saleId: String, reason: String): Result<Unit> = runSafe {
        val now = System.currentTimeMillis()
        database.withTransaction {
            val sale = database.saleDao().getById(saleId) ?: error("Sale not found")
            if (sale.status == "CANCELLED") error("Sale is already cancelled")

            val updatedSale = sale.copy(
                status = "CANCELLED",
                note = if (reason.isNotBlank()) "Cancelled: ${reason.trim()}".take(300) else sale.note,
                updatedAtMillis = now,
                syncStatus = SyncStatusValue.PENDING
            )
            database.saleDao().upsertSale(updatedSale)
            enqueueUpsert(userId, SyncEntityTypes.SALE, sale.id, now)

            // Restore Stock
            val items = database.saleDao().getItemsForSale(sale.id)
            for (item in items) {
                val product = database.productDao().getById(item.productId) ?: continue
                val restoredStock = product.currentStock + item.quantity
                database.productDao().upsert(
                    product.copy(
                        currentStock = restoredStock,
                        updatedAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.PRODUCT, product.id, now)

                val moveId = newId()
                database.stockMovementDao().upsert(
                    StockMovementEntity(
                        id = moveId,
                        userId = userId,
                        shopId = sale.shopId,
                        productId = product.id,
                        productName = product.name,
                        movementType = "SALE_CANCEL",
                        quantityDelta = item.quantity,
                        unitCost = item.unitPurchaseCost,
                        resultingStock = restoredStock,
                        reason = "Cancelled ${sale.transactionNumber}",
                        referenceId = sale.id,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.STOCK_MOVEMENT, moveId, now)
            }

            // Reverse Customer Ledger
            if (!sale.customerId.isNullOrBlank()) {
                val customer = database.customerDao().getById(sale.customerId)
                if (customer != null) {
                    val delta = AccountingEngine.roundMoney(sale.totalAmount - sale.paidAmount)
                    database.customerDao().upsert(
                        customer.copy(
                            totalPurchase = AccountingEngine.roundMoney((customer.totalPurchase - sale.totalAmount).coerceAtLeast(0.0)),
                            totalPaid = AccountingEngine.roundMoney((customer.totalPaid - sale.paidAmount).coerceAtLeast(0.0)),
                            currentDue = AccountingEngine.roundMoney(customer.currentDue - delta),
                            lastTransactionMillis = now,
                            updatedAtMillis = now,
                            syncStatus = SyncStatusValue.PENDING
                        )
                    )
                    enqueueUpsert(userId, SyncEntityTypes.CUSTOMER, customer.id, now)
                }
            }

            // Reverse Cash Inflow
            if (sale.paidAmount > 0.0) {
                val cashId = newId()
                database.cashTransactionDao().upsert(
                    CashTransactionEntity(
                        id = cashId,
                        userId = userId,
                        shopId = sale.shopId,
                        accountType = sale.paymentAccount,
                        direction = "OUT",
                        category = "SALE_CANCEL",
                        amount = sale.paidAmount,
                        description = "Reversal for cancelled ${sale.transactionNumber}",
                        referenceId = sale.id,
                        transactionDateMillis = now,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, cashId, now)
            }
        }
        cloudSyncRepository.flushPendingQueue(userId)
    }

    suspend fun createPurchase(
        userId: String,
        shopId: String,
        lines: List<PurchaseCartLine>,
        supplierId: String?,
        supplierName: String,
        paidAmount: Double,
        paymentMethod: String,
        paymentAccount: String,
        note: String
    ): Result<PurchaseEntity> = runSafe {
        require(lines.isNotEmpty()) { "Add at least one item to purchase" }
        require(paidAmount >= 0.0) { "Paid amount cannot be negative" }

        val totalAmount = AccountingEngine.roundMoney(lines.sumOf { it.lineTotal })
        val effectivePaid = if (!supplierId.isNullOrBlank()) AccountingEngine.roundMoney(paidAmount) else AccountingEngine.roundMoney(paidAmount.coerceAtMost(totalAmount))
        val dueAmount = AccountingEngine.roundMoney((totalAmount - effectivePaid).coerceAtLeast(0.0))
        if (dueAmount > 0.004 && supplierId.isNullOrBlank()) {
            error("Please select a supplier for credit purchases")
        }

        val now = System.currentTimeMillis()
        val purchaseId = newId()
        val txNo = txNumber("PR")
        val summary = lines.joinToString(", ") { "${it.productName} x${it.quantity.let { q -> if (q % 1.0 == 0.0) q.toInt().toString() else q.toString() }}" }.take(1000)

        val purchaseEntity = PurchaseEntity(
            id = purchaseId,
            userId = userId,
            shopId = shopId,
            transactionNumber = txNo,
            supplierId = supplierId?.ifBlank { null },
            supplierName = supplierName.ifBlank { "General Supplier" }.take(120),
            totalAmount = totalAmount,
            paidAmount = effectivePaid,
            dueAmount = dueAmount,
            paymentMethod = paymentMethod,
            paymentAccount = paymentAccount,
            status = "COMPLETED",
            itemsSummary = summary,
            itemCount = lines.size,
            note = note.trim().take(300),
            transactionDateMillis = now,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatusValue.PENDING
        )

        database.withTransaction {
            val items = mutableListOf<PurchaseItemEntity>()
            for (line in lines) {
                val product = database.productDao().getById(line.productId)
                    ?: error("Product ${line.productName} not found")
                val newWac = AccountingEngine.calculateWeightedAverageCost(
                    currentStock = product.currentStock,
                    currentAvgCost = product.purchasePrice,
                    purchasedQty = line.quantity,
                    purchaseUnitCost = line.unitCost
                )
                val newStock = product.currentStock + line.quantity
                database.productDao().upsert(
                    product.copy(
                        purchasePrice = newWac,
                        currentStock = newStock,
                        updatedAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.PRODUCT, product.id, now)

                items.add(
                    PurchaseItemEntity(
                        id = newId(),
                        purchaseId = purchaseId,
                        userId = userId,
                        productId = product.id,
                        productName = product.name,
                        unit = product.unit,
                        quantity = line.quantity,
                        unitCost = line.unitCost,
                        lineTotal = line.lineTotal
                    )
                )

                val moveId = newId()
                database.stockMovementDao().upsert(
                    StockMovementEntity(
                        id = moveId,
                        userId = userId,
                        shopId = shopId,
                        productId = product.id,
                        productName = product.name,
                        movementType = "PURCHASE",
                        quantityDelta = line.quantity,
                        unitCost = line.unitCost,
                        resultingStock = newStock,
                        reason = "Purchase $txNo",
                        referenceId = purchaseId,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.STOCK_MOVEMENT, moveId, now)
            }

            database.purchaseDao().upsertPurchase(purchaseEntity)
            database.purchaseDao().insertItems(items)
            enqueueUpsert(userId, SyncEntityTypes.PURCHASE, purchaseId, now)

            if (!supplierId.isNullOrBlank()) {
                val supplier = database.supplierDao().getById(supplierId)
                if (supplier != null) {
                    val delta = AccountingEngine.roundMoney(totalAmount - effectivePaid)
                    database.supplierDao().upsert(
                        supplier.copy(
                            totalPurchase = AccountingEngine.roundMoney(supplier.totalPurchase + totalAmount),
                            totalPaid = AccountingEngine.roundMoney(supplier.totalPaid + effectivePaid),
                            currentPayable = AccountingEngine.roundMoney(supplier.currentPayable + delta),
                            lastTransactionMillis = now,
                            updatedAtMillis = now,
                            syncStatus = SyncStatusValue.PENDING
                        )
                    )
                    enqueueUpsert(userId, SyncEntityTypes.SUPPLIER, supplier.id, now)
                }
            }

            if (effectivePaid > 0.0) {
                val cashId = newId()
                database.cashTransactionDao().upsert(
                    CashTransactionEntity(
                        id = cashId,
                        userId = userId,
                        shopId = shopId,
                        accountType = paymentAccount,
                        direction = "OUT",
                        category = "PURCHASE",
                        amount = effectivePaid,
                        description = "Purchase $txNo (${purchaseEntity.supplierName})",
                        referenceId = purchaseId,
                        transactionDateMillis = now,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, cashId, now)
            }
        }
        cloudSyncRepository.flushPendingQueue(userId)
        purchaseEntity
    }

    suspend fun returnPurchase(userId: String, purchaseId: String): Result<Unit> = runSafe {
        val now = System.currentTimeMillis()
        database.withTransaction {
            val purchase = database.purchaseDao().getById(purchaseId) ?: error("Purchase not found")
            if (purchase.status == "RETURNED") error("Purchase already returned")

            val items = database.purchaseDao().getItemsForPurchase(purchase.id)
            for (item in items) {
                val product = database.productDao().getById(item.productId) ?: continue
                if (product.currentStock + 1e-6 < item.quantity) {
                    error("Insufficient stock of ${product.name} to return purchase")
                }
            }

            database.purchaseDao().upsertPurchase(
                purchase.copy(
                    status = "RETURNED",
                    updatedAtMillis = now,
                    syncStatus = SyncStatusValue.PENDING
                )
            )
            enqueueUpsert(userId, SyncEntityTypes.PURCHASE, purchase.id, now)

            for (item in items) {
                val product = database.productDao().getById(item.productId) ?: continue
                val newStock = (product.currentStock - item.quantity).coerceAtLeast(0.0)
                database.productDao().upsert(
                    product.copy(
                        currentStock = newStock,
                        updatedAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.PRODUCT, product.id, now)

                val moveId = newId()
                database.stockMovementDao().upsert(
                    StockMovementEntity(
                        id = moveId,
                        userId = userId,
                        shopId = purchase.shopId,
                        productId = product.id,
                        productName = product.name,
                        movementType = "PURCHASE_RETURN",
                        quantityDelta = -item.quantity,
                        unitCost = item.unitCost,
                        resultingStock = newStock,
                        reason = "Returned ${purchase.transactionNumber}",
                        referenceId = purchase.id,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.STOCK_MOVEMENT, moveId, now)
            }

            if (!purchase.supplierId.isNullOrBlank()) {
                val supplier = database.supplierDao().getById(purchase.supplierId)
                if (supplier != null) {
                    val delta = AccountingEngine.roundMoney(purchase.totalAmount - purchase.paidAmount)
                    database.supplierDao().upsert(
                        supplier.copy(
                            totalPurchase = AccountingEngine.roundMoney((supplier.totalPurchase - purchase.totalAmount).coerceAtLeast(0.0)),
                            totalPaid = AccountingEngine.roundMoney((supplier.totalPaid - purchase.paidAmount).coerceAtLeast(0.0)),
                            currentPayable = AccountingEngine.roundMoney(supplier.currentPayable - delta),
                            lastTransactionMillis = now,
                            updatedAtMillis = now,
                            syncStatus = SyncStatusValue.PENDING
                        )
                    )
                    enqueueUpsert(userId, SyncEntityTypes.SUPPLIER, supplier.id, now)
                }
            }

            if (purchase.paidAmount > 0.0) {
                val cashId = newId()
                database.cashTransactionDao().upsert(
                    CashTransactionEntity(
                        id = cashId,
                        userId = userId,
                        shopId = purchase.shopId,
                        accountType = purchase.paymentAccount,
                        direction = "IN",
                        category = "PURCHASE_RETURN",
                        amount = purchase.paidAmount,
                        description = "Refund for returned ${purchase.transactionNumber}",
                        referenceId = purchase.id,
                        transactionDateMillis = now,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, cashId, now)
            }
        }
        cloudSyncRepository.flushPendingQueue(userId)
    }

    suspend fun recordExpense(
        userId: String,
        shopId: String,
        category: String,
        title: String,
        amount: Double,
        paymentAccount: String,
        note: String
    ): Result<ExpenseEntity> = runSafe {
        require(title.isNotBlank()) { "Expense description is required" }
        require(amount > 0.0) { "Amount must be greater than zero" }

        val now = System.currentTimeMillis()
        val id = newId()
        val txNo = txNumber("EX")
        val roundedAmount = AccountingEngine.roundMoney(amount)
        val expense = ExpenseEntity(
            id = id,
            userId = userId,
            shopId = shopId,
            transactionNumber = txNo,
            category = category.trim().ifBlank { "Other Expenses" }.take(60),
            title = title.trim().take(150),
            amount = roundedAmount,
            paymentAccount = paymentAccount,
            note = note.trim().take(300),
            transactionDateMillis = now,
            createdAtMillis = now,
            updatedAtMillis = now,
            syncStatus = SyncStatusValue.PENDING
        )

        database.withTransaction {
            database.expenseDao().upsert(expense)
            enqueueUpsert(userId, SyncEntityTypes.EXPENSE, id, now)

            val cashId = newId()
            database.cashTransactionDao().upsert(
                CashTransactionEntity(
                    id = cashId,
                    userId = userId,
                    shopId = shopId,
                    accountType = paymentAccount,
                    direction = "OUT",
                    category = "EXPENSE",
                    amount = roundedAmount,
                    description = "${expense.category}: ${expense.title}".take(250),
                    referenceId = id,
                    transactionDateMillis = now,
                    createdAtMillis = now,
                    syncStatus = SyncStatusValue.PENDING
                )
            )
            enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, cashId, now)
        }
        cloudSyncRepository.flushPendingQueue(userId)
        expense
    }

    suspend fun recordPartyPayment(
        userId: String,
        shopId: String,
        partyType: String, // CUSTOMER or SUPPLIER
        partyId: String,
        amount: Double,
        paymentAccount: String,
        note: String
    ): Result<PaymentEntity> = runSafe {
        require(amount > 0.0) { "Payment amount must be greater than zero" }
        val now = System.currentTimeMillis()
        val payId = newId()
        val txNo = txNumber("PM")
        val roundedAmount = AccountingEngine.roundMoney(amount)
        lateinit var savedPayment: PaymentEntity

        database.withTransaction {
            if (partyType == "CUSTOMER") {
                val customer = database.customerDao().getById(partyId) ?: error("Customer not found")
                savedPayment = PaymentEntity(
                    id = payId,
                    userId = userId,
                    shopId = shopId,
                    transactionNumber = txNo,
                    partyType = "CUSTOMER",
                    partyId = customer.id,
                    partyName = customer.name,
                    direction = "RECEIVE",
                    amount = roundedAmount,
                    paymentAccount = paymentAccount,
                    note = note.trim().take(300),
                    transactionDateMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatusValue.PENDING
                )
                database.paymentDao().upsert(savedPayment)
                enqueueUpsert(userId, SyncEntityTypes.PAYMENT, payId, now)

                database.customerDao().upsert(
                    customer.copy(
                        totalPaid = AccountingEngine.roundMoney(customer.totalPaid + roundedAmount),
                        currentDue = AccountingEngine.roundMoney(customer.currentDue - roundedAmount),
                        lastTransactionMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.CUSTOMER, customer.id, now)

                val cashId = newId()
                database.cashTransactionDao().upsert(
                    CashTransactionEntity(
                        id = cashId,
                        userId = userId,
                        shopId = shopId,
                        accountType = paymentAccount,
                        direction = "IN",
                        category = "CUSTOMER_PAYMENT",
                        amount = roundedAmount,
                        description = "Received from ${customer.name} ($txNo)".take(250),
                        referenceId = payId,
                        transactionDateMillis = now,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, cashId, now)
            } else {
                val supplier = database.supplierDao().getById(partyId) ?: error("Supplier not found")
                savedPayment = PaymentEntity(
                    id = payId,
                    userId = userId,
                    shopId = shopId,
                    transactionNumber = txNo,
                    partyType = "SUPPLIER",
                    partyId = supplier.id,
                    partyName = supplier.name,
                    direction = "PAY",
                    amount = roundedAmount,
                    paymentAccount = paymentAccount,
                    note = note.trim().take(300),
                    transactionDateMillis = now,
                    createdAtMillis = now,
                    updatedAtMillis = now,
                    syncStatus = SyncStatusValue.PENDING
                )
                database.paymentDao().upsert(savedPayment)
                enqueueUpsert(userId, SyncEntityTypes.PAYMENT, payId, now)

                database.supplierDao().upsert(
                    supplier.copy(
                        totalPaid = AccountingEngine.roundMoney(supplier.totalPaid + roundedAmount),
                        currentPayable = AccountingEngine.roundMoney(supplier.currentPayable - roundedAmount),
                        lastTransactionMillis = now,
                        updatedAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.SUPPLIER, supplier.id, now)

                val cashId = newId()
                database.cashTransactionDao().upsert(
                    CashTransactionEntity(
                        id = cashId,
                        userId = userId,
                        shopId = shopId,
                        accountType = paymentAccount,
                        direction = "OUT",
                        category = "SUPPLIER_PAYMENT",
                        amount = roundedAmount,
                        description = "Paid to ${supplier.name} ($txNo)".take(250),
                        referenceId = payId,
                        transactionDateMillis = now,
                        createdAtMillis = now,
                        syncStatus = SyncStatusValue.PENDING
                    )
                )
                enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, cashId, now)
            }
        }
        cloudSyncRepository.flushPendingQueue(userId)
        savedPayment
    }

    suspend fun recordManualCashTransaction(
        userId: String,
        shopId: String,
        accountType: String,
        direction: String, // IN or OUT
        category: String, // OWNER_CAPITAL, OWNER_WITHDRAWAL, ADJUSTMENT
        amount: Double,
        description: String
    ): Result<Unit> = runSafe {
        require(amount > 0.0) { "Amount must be greater than zero" }
        val now = System.currentTimeMillis()
        val id = newId()
        database.withTransaction {
            database.cashTransactionDao().upsert(
                CashTransactionEntity(
                    id = id,
                    userId = userId,
                    shopId = shopId,
                    accountType = accountType,
                    direction = direction,
                    category = category,
                    amount = AccountingEngine.roundMoney(amount),
                    description = description.trim().ifBlank { category }.take(250),
                    referenceId = null,
                    transactionDateMillis = now,
                    createdAtMillis = now,
                    syncStatus = SyncStatusValue.PENDING
                )
            )
            enqueueUpsert(userId, SyncEntityTypes.CASH_TRANSACTION, id, now)
        }
        cloudSyncRepository.flushPendingQueue(userId)
    }

    suspend fun getSaleItems(saleId: String): List<SaleItemEntity> = database.saleDao().getItemsForSale(saleId)

    private inline fun <T> runSafe(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
