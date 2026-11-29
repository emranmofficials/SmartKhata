package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppPreferences
import com.example.data.local.CashTransactionEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PreferencesRepository
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.SaleItemEntity
import com.example.data.local.ShopEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.SupplierEntity
import com.example.data.remote.CloudSyncStatus
import com.example.data.repository.PurchaseCartLine
import com.example.data.repository.SmartKhataRepository
import com.example.domain.AccountingEngine
import com.example.domain.CashAccountBreakdown
import com.example.domain.DateRangeFilter
import com.example.domain.ProfitAndLossSummary
import com.example.domain.SaleCartLine
import com.example.localization.AppLanguage
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyChartPoint(
    val label: String,
    val sales: Double,
    val expenses: Double
)

data class TopProductStat(
    val productId: String,
    val productName: String,
    val unitsSold: Double,
    val revenue: Double
)

data class CategoryExpenseStat(
    val category: String,
    val amount: Double,
    val sharePercent: Float
)

data class SmartAlert(
    val id: String,
    val type: AlertType,
    val title: String,
    val subtitle: String,
    val isUrgent: Boolean
)

enum class AlertType {
    LOW_STOCK, OUT_OF_STOCK, CUSTOMER_DUE, SUPPLIER_PAYABLE, PENDING_SYNC
}

data class RecentFeedItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val amount: Double,
    val isPositive: Boolean,
    val timestampMillis: Long,
    val statusBadge: String
)

data class SmartKhataUiState(
    val isLoaded: Boolean = false,
    val shop: ShopEntity? = null,
    val preferences: AppPreferences = AppPreferences(),
    val dateRange: DateRangeFilter = DateRangeFilter.TODAY,
    val syncStatus: CloudSyncStatus = CloudSyncStatus.SYNCED,
    val pendingSyncCount: Int = 0,
    val lastSyncError: String? = null,
    val products: List<ProductEntity> = emptyList(),
    val customers: List<CustomerEntity> = emptyList(),
    val suppliers: List<SupplierEntity> = emptyList(),
    val sales: List<SaleEntity> = emptyList(),
    val purchases: List<PurchaseEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val stockMovements: List<StockMovementEntity> = emptyList(),
    val cashTransactions: List<CashTransactionEntity> = emptyList(),
    val filteredSales: List<SaleEntity> = emptyList(),
    val filteredExpenses: List<ExpenseEntity> = emptyList(),
    val pnl: ProfitAndLossSummary = ProfitAndLossSummary(0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
    val cashBreakdown: CashAccountBreakdown = CashAccountBreakdown(0.0, 0.0, 0.0),
    val totalCustomerReceivable: Double = 0.0,
    val totalSupplierPayable: Double = 0.0,
    val totalStockValuation: Double = 0.0,
    val totalStockUnits: Double = 0.0,
    val lowStockProducts: List<ProductEntity> = emptyList(),
    val outOfStockProducts: List<ProductEntity> = emptyList(),
    val chartPoints: List<DailyChartPoint> = emptyList(),
    val topSellingProducts: List<TopProductStat> = emptyList(),
    val expenseBreakdown: List<CategoryExpenseStat> = emptyList(),
    val alerts: List<SmartAlert> = emptyList(),
    val recentTransactions: List<RecentFeedItem> = emptyList()
) {
    val currencyCode: String get() = shop?.currencyCode ?: "BDT"
}

class SmartKhataViewModel(
    private val repository: SmartKhataRepository,
    private val preferencesRepository: PreferencesRepository,
    val currentUserId: String
) : ViewModel() {

    private val _dateRange = MutableStateFlow(DateRangeFilter.TODAY)
    val dateRange: StateFlow<DateRangeFilter> = _dateRange.asStateFlow()

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _isSyncActionRunning = MutableStateFlow(false)
    val isSyncActionRunning: StateFlow<Boolean> = _isSyncActionRunning.asStateFlow()

    private val coreEntitiesFlow = combine(
        repository.observeShop(currentUserId),
        repository.observeProducts(currentUserId),
        repository.observeCustomers(currentUserId),
        repository.observeSuppliers(currentUserId),
        repository.observeSales(currentUserId)
    ) { shop, products, customers, suppliers, sales ->
        CoreEntitiesBundle(shop, products, customers, suppliers, sales)
    }

    private val ledgerEntitiesFlow = combine(
        repository.observeSaleItems(currentUserId),
        repository.observePurchases(currentUserId),
        repository.observeExpenses(currentUserId),
        repository.observePayments(currentUserId),
        repository.observeStockMovements(currentUserId)
    ) { saleItems, purchases, expenses, payments, movements ->
        LedgerEntitiesBundle(saleItems, purchases, expenses, payments, movements)
    }

    private val metaFlow = combine(
        repository.observeCashTransactions(currentUserId),
        repository.syncStatus,
        repository.observePendingSyncCount(currentUserId),
        repository.lastSyncError,
        preferencesRepository.preferencesFlow
    ) { cashTxs, syncStatus, pendingCount, lastError, prefs ->
        MetaBundle(cashTxs, syncStatus, pendingCount, lastError, prefs)
    }

    val uiState: StateFlow<SmartKhataUiState> = combine(
        coreEntitiesFlow,
        ledgerEntitiesFlow,
        metaFlow,
        _dateRange
    ) { core, ledger, meta, range ->
        buildUiState(core, ledger, meta, range)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = SmartKhataUiState()
    )

    init {
        viewModelScope.launch {
            // Pull cloud backup on login (preserves any pending local changes) then flush queue
            repository.restoreFromCloud(currentUserId)
            repository.triggerSync(currentUserId)
        }
        viewModelScope.launch {
            repository.observeConnectivity().collect { online ->
                if (online) {
                    repository.triggerSync(currentUserId)
                } else {
                    repository.setOfflineStatus()
                }
            }
        }
    }

    fun setDateRange(range: DateRangeFilter) {
        _dateRange.value = range
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { preferencesRepository.setLanguage(language) }
    }

    fun setThemeMode(themeMode: AppThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(themeMode) }
    }

    fun setLowStockAlerts(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setLowStockAlertsEnabled(enabled) }
    }

    fun setDueReminders(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setDueRemindersEnabled(enabled) }
    }

    fun triggerManualSync() {
        viewModelScope.launch {
            _isSyncActionRunning.value = true
            val result = repository.triggerSync(currentUserId)
            _isSyncActionRunning.value = false
            result.fold(
                onSuccess = { count ->
                    _snackbarMessages.tryEmit(if (count > 0) "Synced $count records to cloud" else "All data is up to date")
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Sync failed — saved locally")
                }
            )
        }
    }

    fun restoreFromCloud() {
        viewModelScope.launch {
            _isSyncActionRunning.value = true
            val result = repository.restoreFromCloud(currentUserId)
            _isSyncActionRunning.value = false
            result.fold(
                onSuccess = { count ->
                    _snackbarMessages.tryEmit("Restored $count records from cloud backup")
                },
                onFailure = { err ->
                    _snackbarMessages.tryEmit(err.localizedMessage ?: "Cloud restore failed")
                }
            )
        }
    }

    fun saveShop(
        name: String,
        ownerName: String,
        phone: String,
        address: String,
        category: String,
        currencyCode: String,
        openingCashBalance: Double,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val res = repository.createOrUpdateShop(
                userId = currentUserId,
                existingShop = uiState.value.shop,
                name = name,
                ownerName = ownerName,
                phone = phone,
                address = address,
                category = category,
                currencyCode = currencyCode,
                openingCashBalance = openingCashBalance
            )
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Shop profile saved")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Failed to save shop") }
            )
        }
    }

    fun saveProduct(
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
        description: String,
        onSuccess: () -> Unit = {}
    ) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.saveProduct(
                userId = currentUserId,
                shopId = shopId,
                existing = existing,
                name = name,
                sku = sku,
                barcode = barcode,
                category = category,
                unit = unit,
                purchasePrice = purchasePrice,
                sellingPrice = sellingPrice,
                initialStock = initialStock,
                minStockAlert = minStockAlert,
                description = description
            )
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Product saved")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Failed to save product") }
            )
        }
    }

    fun adjustStock(productId: String, isAddition: Boolean, quantity: Double, reason: String, onSuccess: () -> Unit = {}) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.adjustStock(currentUserId, shopId, productId, isAddition, quantity, reason)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Stock adjusted successfully")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Stock adjustment failed") }
            )
        }
    }

    fun saveCustomer(
        existing: CustomerEntity?,
        name: String,
        phone: String,
        address: String,
        openingBalance: Double,
        onSuccess: (CustomerEntity) -> Unit = {}
    ) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.saveCustomer(currentUserId, shopId, existing, name, phone, address, openingBalance)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Customer saved")
                    onSuccess(it)
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Failed to save customer") }
            )
        }
    }

    fun saveSupplier(
        existing: SupplierEntity?,
        name: String,
        phone: String,
        address: String,
        openingBalance: Double,
        onSuccess: (SupplierEntity) -> Unit = {}
    ) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.saveSupplier(currentUserId, shopId, existing, name, phone, address, openingBalance)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Supplier saved")
                    onSuccess(it)
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Failed to save supplier") }
            )
        }
    }

    fun createSale(
        lines: List<SaleCartLine>,
        customerId: String?,
        customerName: String,
        discount: Double,
        additionalCharge: Double,
        paidAmount: Double,
        paymentMethod: String,
        paymentAccount: String,
        note: String,
        onSuccess: (SaleEntity) -> Unit = {}
    ) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.createSale(
                userId = currentUserId,
                shopId = shopId,
                lines = lines,
                customerId = customerId,
                customerName = customerName,
                discount = discount,
                additionalCharge = additionalCharge,
                paidAmount = paidAmount,
                paymentMethod = paymentMethod,
                paymentAccount = paymentAccount,
                note = note
            )
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Sale ${it.transactionNumber} recorded")
                    onSuccess(it)
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Sale failed") }
            )
        }
    }

    fun cancelSale(saleId: String, reason: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.cancelSale(currentUserId, saleId, reason)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Sale cancelled & reversed")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Cancel failed") }
            )
        }
    }

    fun createPurchase(
        lines: List<PurchaseCartLine>,
        supplierId: String?,
        supplierName: String,
        paidAmount: Double,
        paymentMethod: String,
        paymentAccount: String,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.createPurchase(
                userId = currentUserId,
                shopId = shopId,
                lines = lines,
                supplierId = supplierId,
                supplierName = supplierName,
                paidAmount = paidAmount,
                paymentMethod = paymentMethod,
                paymentAccount = paymentAccount,
                note = note
            )
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Purchase ${it.transactionNumber} saved & stock updated")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Purchase failed") }
            )
        }
    }

    fun returnPurchase(purchaseId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            val res = repository.returnPurchase(currentUserId, purchaseId)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Purchase returned & reversed")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Return failed") }
            )
        }
    }

    fun recordExpense(
        category: String,
        title: String,
        amount: Double,
        paymentAccount: String,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.recordExpense(currentUserId, shopId, category, title, amount, paymentAccount, note)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Expense recorded")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Expense failed") }
            )
        }
    }

    fun recordPartyPayment(
        partyType: String,
        partyId: String,
        amount: Double,
        paymentAccount: String,
        note: String,
        onSuccess: () -> Unit = {}
    ) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.recordPartyPayment(currentUserId, shopId, partyType, partyId, amount, paymentAccount, note)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Payment recorded")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Payment failed") }
            )
        }
    }

    fun recordManualCash(
        accountType: String,
        direction: String,
        category: String,
        amount: Double,
        description: String,
        onSuccess: () -> Unit = {}
    ) {
        val shopId = uiState.value.shop?.id ?: return
        viewModelScope.launch {
            val res = repository.recordManualCashTransaction(currentUserId, shopId, accountType, direction, category, amount, description)
            res.fold(
                onSuccess = {
                    _snackbarMessages.tryEmit("Cashbook updated")
                    onSuccess()
                },
                onFailure = { _snackbarMessages.tryEmit(it.localizedMessage ?: "Failed to update cashbook") }
            )
        }
    }

    fun buildCsvExport(): String {
        val s = uiState.value
        val sb = StringBuilder()
        sb.appendLine("Type,TransactionNo,Party/Title,Category/Method,TotalAmount,PaidAmount,DueAmount,Status,Date")
        s.sales.forEach { sale ->
            sb.appendLine("SALE,${sale.transactionNumber},\"${sale.customerName}\",${sale.paymentMethod},${sale.totalAmount},${sale.paidAmount},${sale.dueAmount},${sale.status},${Date(sale.transactionDateMillis)}")
        }
        s.expenses.forEach { exp ->
            sb.appendLine("EXPENSE,${exp.transactionNumber},\"${exp.title}\",\"${exp.category}\",${exp.amount},${exp.amount},0,COMPLETED,${Date(exp.transactionDateMillis)}")
        }
        s.purchases.forEach { pur ->
            sb.appendLine("PURCHASE,${pur.transactionNumber},\"${pur.supplierName}\",${pur.paymentMethod},${pur.totalAmount},${pur.paidAmount},${pur.dueAmount},${pur.status},${Date(pur.transactionDateMillis)}")
        }
        return sb.toString()
    }

    private fun buildUiState(
        core: CoreEntitiesBundle,
        ledger: LedgerEntitiesBundle,
        meta: MetaBundle,
        range: DateRangeFilter
    ): SmartKhataUiState {
        val startMillis = AccountingEngine.startMillisForRange(range)
        val filteredSales = core.sales.filter { it.transactionDateMillis >= startMillis }
        val completedSales = filteredSales.filter { it.status == "COMPLETED" }
        val filteredExpenses = ledger.expenses.filter { it.transactionDateMillis >= startMillis }

        val pnl = AccountingEngine.calculateProfitAndLoss(
            completedSalesNetTotals = completedSales.map { it.totalAmount },
            completedSalesCogs = completedSales.map { it.totalCogs },
            operatingExpenses = filteredExpenses.map { it.amount }
        )

        var cashBal = 0.0
        var bankBal = 0.0
        var mobileBal = 0.0
        for (tx in meta.cashTransactions) {
            val signed = if (tx.direction == "IN") tx.amount else -tx.amount
            when (tx.accountType) {
                "BANK" -> bankBal += signed
                "MOBILE" -> mobileBal += signed
                else -> cashBal += signed
            }
        }
        val cashBreakdown = CashAccountBreakdown(
            cashBalance = AccountingEngine.roundMoney(cashBal),
            bankBalance = AccountingEngine.roundMoney(bankBal),
            mobileBalance = AccountingEngine.roundMoney(mobileBal)
        )

        val receivable = AccountingEngine.roundMoney(core.customers.sumOf { it.currentDue.coerceAtLeast(0.0) })
        val payable = AccountingEngine.roundMoney(core.suppliers.sumOf { it.currentPayable.coerceAtLeast(0.0) })
        val stockValuation = AccountingEngine.roundMoney(core.products.sumOf { it.currentStock * it.purchasePrice })
        val stockUnits = core.products.sumOf { it.currentStock }
        val outOfStock = core.products.filter { it.currentStock <= 0.0 }
        val lowStock = core.products.filter { it.currentStock > 0.0 && it.currentStock <= it.minStockAlert }

        // 7-day chart buckets
        val chartPoints = build7DayChart(core.sales, ledger.expenses)

        // Top selling products from completed sales
        val completedSaleIds = core.sales.filter { it.status == "COMPLETED" }.map { it.id }.toSet()
        val topProducts = ledger.saleItems
            .filter { it.saleId in completedSaleIds }
            .groupBy { it.productId }
            .map { (pid, items) ->
                TopProductStat(
                    productId = pid,
                    productName = items.first().productName,
                    unitsSold = items.sumOf { it.quantity },
                    revenue = AccountingEngine.roundMoney(items.sumOf { it.lineTotal })
                )
            }
            .sortedByDescending { it.revenue }
            .take(5)

        // Expense breakdown by category for selected range
        val totalFilteredExpenses = filteredExpenses.sumOf { it.amount }
        val expenseBreakdown = filteredExpenses
            .groupBy { it.category }
            .map { (cat, list) ->
                val catTotal = AccountingEngine.roundMoney(list.sumOf { it.amount })
                val share = if (totalFilteredExpenses > 0.0) (catTotal / totalFilteredExpenses).toFloat().coerceIn(0f, 1f) else 0f
                CategoryExpenseStat(category = cat, amount = catTotal, sharePercent = share)
            }
            .sortedByDescending { it.amount }

        val isBn = meta.preferences.language == AppLanguage.BANGLA

        // Actionable Alerts (fully bilingual)
        val alerts = mutableListOf<SmartAlert>()
        if (meta.preferences.lowStockAlertsEnabled) {
            outOfStock.take(3).forEach { p ->
                alerts.add(
                    SmartAlert(
                        id = "oos_${p.id}",
                        type = AlertType.OUT_OF_STOCK,
                        title = if (isBn) "${p.name} — স্টক শেষ" else "${p.name} — Out of Stock",
                        subtitle = if (isBn) "০ ${p.unit} বাকি আছে" else "0 ${p.unit} remaining",
                        isUrgent = true
                    )
                )
            }
            lowStock.take(3).forEach { p ->
                alerts.add(
                    SmartAlert(
                        id = "low_${p.id}",
                        type = AlertType.LOW_STOCK,
                        title = if (isBn) "${p.name} — কম স্টক" else "${p.name} — Low Stock",
                        subtitle = if (isBn) "${p.currentStock} ${p.unit} বাকি (সর্বনিম্ন ${p.minStockAlert})" else "${p.currentStock} ${p.unit} left (min ${p.minStockAlert})",
                        isUrgent = false
                    )
                )
            }
        }
        if (meta.preferences.dueRemindersEnabled) {
            core.customers.filter { it.currentDue > 0.0 }.sortedByDescending { it.currentDue }.take(3).forEach { c ->
                alerts.add(
                    SmartAlert(
                        id = "due_${c.id}",
                        type = AlertType.CUSTOMER_DUE,
                        title = if (isBn) "${c.name} — কাস্টমার বাকি" else "${c.name} — Customer Due",
                        subtitle = if (isBn) "বকেয়া পাওনা আদায় বাকি আছে" else "Receivable balance pending",
                        isUrgent = false
                    )
                )
            }
            core.suppliers.filter { it.currentPayable > 0.0 }.sortedByDescending { it.currentPayable }.take(2).forEach { sup ->
                alerts.add(
                    SmartAlert(
                        id = "pay_${sup.id}",
                        type = AlertType.SUPPLIER_PAYABLE,
                        title = if (isBn) "${sup.name} — সাপ্লায়ার দেনা" else "${sup.name} — Supplier Payable",
                        subtitle = if (isBn) "সাপ্লায়ারকে টাকা পরিশোধ বাকি" else "Payment due to supplier",
                        isUrgent = false
                    )
                )
            }
        }
        if (meta.pendingSyncCount > 0) {
            alerts.add(
                SmartAlert(
                    id = "sync_pending",
                    type = AlertType.PENDING_SYNC,
                    title = if (isBn) "${meta.pendingSyncCount}টি তথ্য সিঙ্ক বাকি" else "${meta.pendingSyncCount} Pending Cloud Sync",
                    subtitle = if (isBn) "অফলাইনে নিরাপদে সংরক্ষিত — অনলাইনে এলে সিঙ্ক হবে" else "Saved safely offline — tap sync when online",
                    isUrgent = false
                )
            )
        }

        // Recent Transactions Feed
        val feed = mutableListOf<RecentFeedItem>()
        core.sales.take(6).forEach { s ->
            feed.add(
                RecentFeedItem(
                    id = "sale_${s.id}",
                    title = "${s.transactionNumber} • ${s.customerName}",
                    subtitle = s.itemsSummary,
                    amount = s.totalAmount,
                    isPositive = true,
                    timestampMillis = s.transactionDateMillis,
                    statusBadge = when {
                        s.status == "CANCELLED" -> if (isBn) "বাতিল" else "CANCELLED"
                        s.dueAmount > 0 -> if (isBn) "বাকি" else "DUE"
                        else -> if (isBn) "পরিশোধিত" else "PAID"
                    }
                )
            )
        }
        ledger.expenses.take(5).forEach { e ->
            feed.add(
                RecentFeedItem(
                    id = "exp_${e.id}",
                    title = e.title,
                    subtitle = e.category,
                    amount = e.amount,
                    isPositive = false,
                    timestampMillis = e.transactionDateMillis,
                    statusBadge = if (isBn) "খরচ" else "EXPENSE"
                )
            )
        }
        ledger.payments.take(5).forEach { p ->
            feed.add(
                RecentFeedItem(
                    id = "pay_${p.id}",
                    title = p.partyName,
                    subtitle = if (p.direction == "RECEIVE") {
                        if (isBn) "বাকি আদায়" else "Due Collected"
                    } else {
                        if (isBn) "সাপ্লায়ার পরিশোধ" else "Supplier Paid"
                    },
                    amount = p.amount,
                    isPositive = p.direction == "RECEIVE",
                    timestampMillis = p.transactionDateMillis,
                    statusBadge = p.paymentAccount
                )
            )
        }
        val sortedFeed = feed.sortedByDescending { it.timestampMillis }.take(10)

        return SmartKhataUiState(
            isLoaded = true,
            shop = core.shop,
            preferences = meta.preferences,
            dateRange = range,
            syncStatus = meta.syncStatus,
            pendingSyncCount = meta.pendingSyncCount,
            lastSyncError = meta.lastSyncError,
            products = core.products,
            customers = core.customers,
            suppliers = core.suppliers,
            sales = core.sales,
            purchases = ledger.purchases,
            expenses = ledger.expenses,
            payments = ledger.payments,
            stockMovements = ledger.stockMovements,
            cashTransactions = meta.cashTransactions,
            filteredSales = filteredSales,
            filteredExpenses = filteredExpenses,
            pnl = pnl,
            cashBreakdown = cashBreakdown,
            totalCustomerReceivable = receivable,
            totalSupplierPayable = payable,
            totalStockValuation = stockValuation,
            totalStockUnits = stockUnits,
            lowStockProducts = lowStock,
            outOfStockProducts = outOfStock,
            chartPoints = chartPoints,
            topSellingProducts = topProducts,
            expenseBreakdown = expenseBreakdown,
            alerts = alerts,
            recentTransactions = sortedFeed
        )
    }

    private fun build7DayChart(sales: List<SaleEntity>, expenses: List<ExpenseEntity>): List<DailyChartPoint> {
        val sdf = SimpleDateFormat("EEE", Locale.ENGLISH)
        val points = mutableListOf<DailyChartPoint>()
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        cal.add(Calendar.DAY_OF_YEAR, -6)

        repeat(7) {
            val dayStart = cal.timeInMillis
            val dayEnd = dayStart + 86_400_000L
            val daySales = sales.filter { it.status == "COMPLETED" && it.transactionDateMillis in dayStart until dayEnd }
                .sumOf { it.totalAmount }
            val dayExp = expenses.filter { it.transactionDateMillis in dayStart until dayEnd }
                .sumOf { it.amount }
            points.add(DailyChartPoint(sdf.format(Date(dayStart)), daySales, dayExp))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return points
    }
}

private data class CoreEntitiesBundle(
    val shop: ShopEntity?,
    val products: List<ProductEntity>,
    val customers: List<CustomerEntity>,
    val suppliers: List<SupplierEntity>,
    val sales: List<SaleEntity>
)

private data class LedgerEntitiesBundle(
    val saleItems: List<SaleItemEntity>,
    val purchases: List<PurchaseEntity>,
    val expenses: List<ExpenseEntity>,
    val payments: List<PaymentEntity>,
    val stockMovements: List<StockMovementEntity>
)

private data class MetaBundle(
    val cashTransactions: List<CashTransactionEntity>,
    val syncStatus: CloudSyncStatus,
    val pendingSyncCount: Int,
    val lastSyncError: String?,
    val preferences: AppPreferences
)
