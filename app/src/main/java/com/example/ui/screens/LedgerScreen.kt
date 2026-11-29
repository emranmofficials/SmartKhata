package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CashTransactionEntity
import com.example.data.local.CustomerEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.SupplierEntity
import com.example.data.repository.PurchaseCartLine
import com.example.localization.AppLanguage
import com.example.localization.Formatters
import com.example.localization.LocalAppStrings
import com.example.localization.ShopCatalogs
import com.example.ui.theme.FinancialAmountTextStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.SmartKhataUiState
import kotlin.math.abs

enum class LedgerQuickTrigger {
    NONE, ADD_EXPENSE, NEW_PURCHASE, RECEIVE_PAYMENT, PAY_SUPPLIER, OPEN_CUSTOMERS, OPEN_SUPPLIERS
}

@Composable
fun LedgerScreen(
    uiState: SmartKhataUiState,
    quickTrigger: LedgerQuickTrigger,
    onQuickTriggerConsumed: () -> Unit,
    onSaveCustomer: (CustomerEntity?, String, String, String, Double, () -> Unit) -> Unit,
    onSaveSupplier: (SupplierEntity?, String, String, String, Double, () -> Unit) -> Unit,
    onRecordPayment: (partyType: String, partyId: String, amount: Double, account: String, note: String, () -> Unit) -> Unit,
    onCreatePurchase: (List<PurchaseCartLine>, String?, String, Double, String, String, String, () -> Unit) -> Unit,
    onReturnPurchase: (String, () -> Unit) -> Unit,
    onRecordExpense: (category: String, title: String, amount: Double, account: String, note: String, () -> Unit) -> Unit,
    onRecordManualCash: (account: String, direction: String, category: String, amount: Double, desc: String, () -> Unit) -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    var showCustomerForm by remember { mutableStateOf(false) }
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var detailCustomer by remember { mutableStateOf<CustomerEntity?>(null) }

    var showSupplierForm by remember { mutableStateOf(false) }
    var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var detailSupplier by remember { mutableStateOf<SupplierEntity?>(null) }

    var showAddExpense by remember { mutableStateOf(false) }
    var showNewPurchase by remember { mutableStateOf(false) }
    var showCashDialog by remember { mutableStateOf(false) }
    var paymentTargetCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var paymentTargetSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var showQuickReceivePicker by remember { mutableStateOf(false) }
    var showQuickPayPicker by remember { mutableStateOf(false) }
    var purchaseToReturn by remember { mutableStateOf<PurchaseEntity?>(null) }

    when (quickTrigger) {
        LedgerQuickTrigger.ADD_EXPENSE -> {
            selectedTab = 2
            showAddExpense = true
            onQuickTriggerConsumed()
        }
        LedgerQuickTrigger.NEW_PURCHASE -> {
            selectedTab = 1
            showNewPurchase = true
            onQuickTriggerConsumed()
        }
        LedgerQuickTrigger.RECEIVE_PAYMENT -> {
            selectedTab = 0
            showQuickReceivePicker = true
            onQuickTriggerConsumed()
        }
        LedgerQuickTrigger.PAY_SUPPLIER -> {
            selectedTab = 1
            showQuickPayPicker = true
            onQuickTriggerConsumed()
        }
        LedgerQuickTrigger.OPEN_CUSTOMERS -> {
            selectedTab = 0
            onQuickTriggerConsumed()
        }
        LedgerQuickTrigger.OPEN_SUPPLIERS -> {
            selectedTab = 1
            onQuickTriggerConsumed()
        }
        LedgerQuickTrigger.NONE -> Unit
    }

    val tabs = listOf(strings.customers, strings.suppliers, strings.expenses, strings.cashbook)

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                edgePadding = 16.dp
            ) {
                tabs.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx; searchQuery = "" },
                        text = { Text(title, style = MaterialTheme.typography.titleSmall) }
                    )
                }
            }

            when (selectedTab) {
                0 -> CustomersTabContent(
                    uiState = uiState,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onAddCustomer = { editingCustomer = null; showCustomerForm = true },
                    onOpenDetail = { detailCustomer = it },
                    onReceivePayment = { paymentTargetCustomer = it }
                )
                1 -> SuppliersTabContent(
                    uiState = uiState,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onAddSupplier = { editingSupplier = null; showSupplierForm = true },
                    onNewPurchase = { showNewPurchase = true },
                    onOpenDetail = { detailSupplier = it },
                    onPaySupplier = { paymentTargetSupplier = it },
                    onReturnPurchase = { purchaseToReturn = it }
                )
                2 -> ExpensesTabContent(
                    uiState = uiState,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    onAddExpense = { showAddExpense = true }
                )
                3 -> CashbookTabContent(
                    uiState = uiState,
                    onOpenCashEntry = { showCashDialog = true }
                )
            }
        }

        FloatingActionButton(
            onClick = {
                when (selectedTab) {
                    0 -> { editingCustomer = null; showCustomerForm = true }
                    1 -> showNewPurchase = true
                    2 -> showAddExpense = true
                    else -> showCashDialog = true
                }
            },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("ledger_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add")
        }
    }

    if (showCustomerForm) {
        val editing = editingCustomer
        PartyFormDialog(
            title = if (editing == null) strings.addCustomer else "${strings.edit} ${editing.name}",
            nameFieldLabel = strings.customerName,
            currencyCode = uiState.currencyCode,
            initialName = editing?.name ?: "",
            initialPhone = editing?.phone ?: "",
            initialAddress = editing?.address ?: "",
            initialOpening = editing?.openingBalance ?: 0.0,
            isEdit = editing != null,
            onDismiss = { showCustomerForm = false },
            onSave = { name, phone, addr, opening ->
                onSaveCustomer(editing, name, phone, addr, opening) { showCustomerForm = false }
            }
        )
    }

    if (showSupplierForm) {
        val editing = editingSupplier
        PartyFormDialog(
            title = if (editing == null) strings.addSupplier else "${strings.edit} ${editing.name}",
            nameFieldLabel = strings.supplierName,
            currencyCode = uiState.currencyCode,
            initialName = editing?.name ?: "",
            initialPhone = editing?.phone ?: "",
            initialAddress = editing?.address ?: "",
            initialOpening = editing?.openingBalance ?: 0.0,
            isEdit = editing != null,
            onDismiss = { showSupplierForm = false },
            onSave = { name, phone, addr, opening ->
                onSaveSupplier(editing, name, phone, addr, opening) { showSupplierForm = false }
            }
        )
    }

    detailCustomer?.let { cust ->
        val latest = uiState.customers.firstOrNull { it.id == cust.id } ?: cust
        CustomerDetailStatementDialog(
            customer = latest,
            shop = uiState.shop,
            sales = uiState.sales,
            payments = uiState.payments,
            currencyCode = uiState.currencyCode,
            onDismiss = { detailCustomer = null },
            onEdit = {
                detailCustomer = null
                editingCustomer = latest
                showCustomerForm = true
            },
            onCollectDue = {
                detailCustomer = null
                paymentTargetCustomer = latest
            }
        )
    }

    detailSupplier?.let { sup ->
        val latest = uiState.suppliers.firstOrNull { it.id == sup.id } ?: sup
        SupplierDetailStatementDialog(
            supplier = latest,
            shop = uiState.shop,
            purchases = uiState.purchases,
            payments = uiState.payments,
            currencyCode = uiState.currencyCode,
            onDismiss = { detailSupplier = null },
            onEdit = {
                detailSupplier = null
                editingSupplier = latest
                showSupplierForm = true
            },
            onPaySupplier = {
                detailSupplier = null
                paymentTargetSupplier = latest
            }
        )
    }

    if (showQuickReceivePicker) {
        PartyPickerDialog(
            title = strings.receivePayment,
            names = uiState.customers.map { it.id to "${it.name} (${Formatters.formatMoney(it.currentDue, uiState.currencyCode, strings.language)})" },
            emptyMessage = strings.noCustomersSubtitle,
            onDismiss = { showQuickReceivePicker = false },
            onPick = { id ->
                showQuickReceivePicker = false
                paymentTargetCustomer = uiState.customers.firstOrNull { it.id == id }
            }
        )
    }

    if (showQuickPayPicker) {
        PartyPickerDialog(
            title = strings.paySupplier,
            names = uiState.suppliers.map { it.id to "${it.name} (${Formatters.formatMoney(it.currentPayable, uiState.currencyCode, strings.language)})" },
            emptyMessage = strings.noSuppliersSubtitle,
            onDismiss = { showQuickPayPicker = false },
            onPick = { id ->
                showQuickPayPicker = false
                paymentTargetSupplier = uiState.suppliers.firstOrNull { it.id == id }
            }
        )
    }

    paymentTargetCustomer?.let { cust ->
        RecordPartyPaymentDialog(
            title = "${strings.collectDue} • ${cust.name}",
            currentBalanceLabel = "${strings.currentDue}: ${Formatters.formatMoney(cust.currentDue, uiState.currencyCode, strings.language)}",
            suggestedAmount = cust.currentDue.coerceAtLeast(0.0),
            onDismiss = { paymentTargetCustomer = null },
            onConfirm = { amount, account, note ->
                onRecordPayment("CUSTOMER", cust.id, amount, account, note) { paymentTargetCustomer = null }
            }
        )
    }

    paymentTargetSupplier?.let { sup ->
        RecordPartyPaymentDialog(
            title = "${strings.makePayment} • ${sup.name}",
            currentBalanceLabel = "${strings.currentPayable}: ${Formatters.formatMoney(sup.currentPayable, uiState.currencyCode, strings.language)}",
            suggestedAmount = sup.currentPayable.coerceAtLeast(0.0),
            onDismiss = { paymentTargetSupplier = null },
            onConfirm = { amount, account, note ->
                onRecordPayment("SUPPLIER", sup.id, amount, account, note) { paymentTargetSupplier = null }
            }
        )
    }

    if (showNewPurchase) {
        NewPurchaseDialog(
            products = uiState.products,
            suppliers = uiState.suppliers,
            currencyCode = uiState.currencyCode,
            onDismiss = { showNewPurchase = false },
            onConfirm = { lines, supId, supName, paid, method, account, note ->
                onCreatePurchase(lines, supId, supName, paid, method, account, note) { showNewPurchase = false }
            }
        )
    }

    purchaseToReturn?.let { pur ->
        AlertDialog(
            onDismissRequest = { purchaseToReturn = null },
            title = { Text(strings.returnPurchase) },
            text = { Text("${pur.transactionNumber} (${pur.supplierName})\n\n${strings.returnPurchaseConfirm}") },
            confirmButton = {
                Button(
                    onClick = { onReturnPurchase(pur.id) { purchaseToReturn = null } },
                    colors = ButtonDefaults.buttonColors(containerColor = financeColors.expense)
                ) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { purchaseToReturn = null }) { Text(strings.cancel) }
            }
        )
    }

    if (showAddExpense) {
        AddExpenseDialog(
            currencyCode = uiState.currencyCode,
            onDismiss = { showAddExpense = false },
            onConfirm = { cat, title, amount, account, note ->
                onRecordExpense(cat, title, amount, account, note) { showAddExpense = false }
            }
        )
    }

    if (showCashDialog) {
        ManualCashDialog(
            currencyCode = uiState.currencyCode,
            onDismiss = { showCashDialog = false },
            onConfirm = { account, direction, category, amount, desc ->
                onRecordManualCash(account, direction, category, amount, desc) { showCashDialog = false }
            }
        )
    }
}

@Composable
private fun CustomersTabContent(
    uiState: SmartKhataUiState,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onAddCustomer: () -> Unit,
    onOpenDetail: (CustomerEntity) -> Unit,
    onReceivePayment: (CustomerEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val filtered = uiState.customers.filter {
        searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) || it.phone.contains(searchQuery, ignoreCase = true)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = financeColors.dueContainer),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(strings.totalReceivable, style = MaterialTheme.typography.labelMedium, color = financeColors.due)
                        Text(
                            Formatters.formatMoney(uiState.totalCustomerReceivable, uiState.currencyCode, strings.language),
                            style = FinancialAmountTextStyle,
                            color = financeColors.due
                        )
                    }
                    Button(onClick = onAddCustomer, shape = RoundedCornerShape(12.dp)) {
                        Icon(Icons.Filled.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(strings.addCustomer)
                    }
                }
            }
        }
        item {
            SmartSearchField(
                query = searchQuery,
                onQueryChange = onSearchChange,
                placeholder = strings.search,
                modifier = Modifier.widthIn(max = 720.dp)
            )
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.People,
                    title = strings.customers,
                    subtitle = strings.noCustomersSubtitle,
                    actionLabel = strings.addCustomer,
                    onAction = onAddCustomer,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        } else {
            items(filtered, key = { it.id }) { cust ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .clickable { onOpenDetail(cust) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PartyAvatarBadge(
                            name = cust.name,
                            tint = financeColors.due,
                            bgTint = financeColors.dueContainer
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(cust.name, style = MaterialTheme.typography.titleMedium)
                            if (cust.phone.isNotBlank()) {
                                Text(cust.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                "${strings.totalPurchase}: ${Formatters.formatMoney(cust.totalPurchase, uiState.currencyCode, strings.language)} • ${strings.totalPaid}: ${Formatters.formatMoney(cust.totalPaid, uiState.currencyCode, strings.language)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            val dueLabel = when {
                                cust.currentDue > 0.004 -> strings.due
                                cust.currentDue < -0.004 -> strings.advance
                                else -> strings.settled
                            }
                            val dueColor = when {
                                cust.currentDue > 0.004 -> financeColors.due
                                cust.currentDue < -0.004 -> financeColors.income
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Text(
                                Formatters.formatMoney(abs(cust.currentDue), uiState.currencyCode, strings.language),
                                style = FinancialAmountTextStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                                color = dueColor
                            )
                            Text(dueLabel, style = MaterialTheme.typography.labelSmall, color = dueColor)
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onReceivePayment(cust) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(strings.collectDue, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SuppliersTabContent(
    uiState: SmartKhataUiState,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onAddSupplier: () -> Unit,
    onNewPurchase: () -> Unit,
    onOpenDetail: (SupplierEntity) -> Unit,
    onPaySupplier: (SupplierEntity) -> Unit,
    onReturnPurchase: (PurchaseEntity) -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val filtered = uiState.suppliers.filter {
        searchQuery.isBlank() || it.name.contains(searchQuery, ignoreCase = true) || it.phone.contains(searchQuery, ignoreCase = true)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = financeColors.infoContainer),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(strings.totalPayable, style = MaterialTheme.typography.labelMedium, color = financeColors.info)
                            Text(
                                Formatters.formatMoney(uiState.totalSupplierPayable, uiState.currencyCode, strings.language),
                                style = FinancialAmountTextStyle,
                                color = financeColors.info
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = onAddSupplier) { Text(strings.addSupplier) }
                            Button(onClick = onNewPurchase) { Text(strings.newPurchase) }
                        }
                    }
                }
            }
        }
        item {
            SmartSearchField(
                query = searchQuery,
                onQueryChange = onSearchChange,
                placeholder = strings.search,
                modifier = Modifier.widthIn(max = 720.dp)
            )
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.LocalShipping,
                    title = strings.suppliers,
                    subtitle = strings.noSuppliersSubtitle,
                    actionLabel = strings.addSupplier,
                    onAction = onAddSupplier,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        } else {
            items(filtered, key = { it.id }) { sup ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .clickable { onOpenDetail(sup) }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PartyAvatarBadge(
                            name = sup.name,
                            tint = financeColors.info,
                            bgTint = financeColors.infoContainer
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(sup.name, style = MaterialTheme.typography.titleMedium)
                            if (sup.phone.isNotBlank()) Text(sup.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                Formatters.formatMoney(abs(sup.currentPayable), uiState.currencyCode, strings.language),
                                style = FinancialAmountTextStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                                color = if (sup.currentPayable > 0.004) financeColors.expense else financeColors.income
                            )
                            Spacer(Modifier.height(6.dp))
                            OutlinedButton(
                                onClick = { onPaySupplier(sup) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                            ) { Text(strings.makePayment, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
            }
        }

        if (uiState.purchases.isNotEmpty()) {
            item {
                Text(
                    text = strings.purchaseHistory,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp).padding(top = 8.dp)
                )
            }
            items(uiState.purchases.take(20), key = { it.id }) { pur ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${pur.transactionNumber} • ${pur.supplierName}", style = MaterialTheme.typography.titleSmall)
                            Text(pur.itemsSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${Formatters.formatDate(pur.transactionDateMillis, strings.language)} • ${pur.status}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (pur.status == "RETURNED") financeColors.expense else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                Formatters.formatMoney(pur.totalAmount, uiState.currencyCode, strings.language),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            if (pur.status == "COMPLETED") {
                                TextButton(onClick = { onReturnPurchase(pur) }) {
                                    Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(strings.returnPurchase, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun ExpensesTabContent(
    uiState: SmartKhataUiState,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onAddExpense: () -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    var selectedCategory by remember { mutableStateOf("ALL") }

    val filtered = remember(uiState.expenses, searchQuery, selectedCategory) {
        uiState.expenses.filter { exp ->
            val matchCat = selectedCategory == "ALL" || exp.category.equals(selectedCategory, ignoreCase = true)
            val matchQuery = searchQuery.isBlank() ||
                exp.title.contains(searchQuery, ignoreCase = true) ||
                exp.category.contains(searchQuery, ignoreCase = true)
            matchCat && matchQuery
        }
    }
    val totalExp = filtered.sumOf { it.amount }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = financeColors.expenseContainer),
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(strings.totalExpenses, style = MaterialTheme.typography.labelMedium, color = financeColors.expense)
                        Text(
                            Formatters.formatMoney(totalExp, uiState.currencyCode, strings.language),
                            style = FinancialAmountTextStyle,
                            color = financeColors.expense
                        )
                    }
                    Button(
                        onClick = onAddExpense,
                        colors = ButtonDefaults.buttonColors(containerColor = financeColors.expense)
                    ) { Text(strings.newExpense) }
                }
            }
        }
        item {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SmartSearchField(
                    query = searchQuery,
                    onQueryChange = onSearchChange,
                    placeholder = strings.search
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == "ALL",
                            onClick = { selectedCategory = "ALL" },
                            label = { Text(strings.all) }
                        )
                    }
                    items(ShopCatalogs.defaultExpenseCategories) { (en, bn) ->
                        FilterChip(
                            selected = selectedCategory == en,
                            onClick = { selectedCategory = en },
                            label = { Text(if (strings.language == AppLanguage.BANGLA) bn else en) }
                        )
                    }
                }
            }
        }
        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = strings.expenses,
                    subtitle = strings.noExpensesSubtitle,
                    actionLabel = strings.newExpense,
                    onAction = onAddExpense,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        } else {
            items(filtered, key = { it.id }) { exp: ExpenseEntity ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(exp.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${exp.category} • ${exp.paymentAccount} • ${Formatters.formatDate(exp.transactionDateMillis, strings.language)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            "-${Formatters.formatMoney(exp.amount, uiState.currencyCode, strings.language)}",
                            style = FinancialAmountTextStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                            color = financeColors.expense
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun CashbookTabContent(
    uiState: SmartKhataUiState,
    onOpenCashEntry: () -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    var accountFilter by remember { mutableStateOf("ALL") }

    val filteredTx = remember(uiState.cashTransactions, accountFilter) {
        uiState.cashTransactions.filter { tx ->
            accountFilter == "ALL" || tx.accountType == accountFilter
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    KpiMetricCard(
                        label = strings.cash,
                        value = Formatters.formatMoney(uiState.cashBreakdown.cashBalance, uiState.currencyCode, strings.language),
                        icon = Icons.Filled.AccountBalanceWallet,
                        accentColor = financeColors.income,
                        containerTint = financeColors.incomeContainer,
                        onClick = { accountFilter = "CASH" },
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = strings.bank,
                        value = Formatters.formatMoney(uiState.cashBreakdown.bankBalance, uiState.currencyCode, strings.language),
                        icon = Icons.Filled.Payments,
                        accentColor = financeColors.info,
                        containerTint = financeColors.infoContainer,
                        onClick = { accountFilter = "BANK" },
                        modifier = Modifier.weight(1f)
                    )
                }
                KpiMetricCard(
                    label = strings.mobileWallet,
                    value = Formatters.formatMoney(uiState.cashBreakdown.mobileBalance, uiState.currencyCode, strings.language),
                    icon = Icons.Filled.PhoneAndroid,
                    accentColor = financeColors.gold,
                    containerTint = financeColors.goldContainer,
                    onClick = { accountFilter = "MOBILE" },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    val filters = listOf(
                        "ALL" to strings.all,
                        "CASH" to strings.cash,
                        "BANK" to strings.bank,
                        "MOBILE" to strings.mobileWallet
                    )
                    items(filters) { (key, label) ->
                        FilterChip(
                            selected = accountFilter == key,
                            onClick = { accountFilter = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = onOpenCashEntry) { Text("${strings.cashIn} / ${strings.cashOut}") }
            }
        }
        if (filteredTx.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.AccountBalanceWallet,
                    title = strings.cashbook,
                    subtitle = strings.noTransactionsYet,
                    actionLabel = "${strings.cashIn} / ${strings.cashOut}",
                    onAction = onOpenCashEntry,
                    modifier = Modifier.widthIn(max = 720.dp)
                )
            }
        } else {
            items(filteredTx.take(50), key = { it.id }) { tx: CashTransactionEntity ->
                val isIn = tx.direction == "IN"
                val color = if (isIn) financeColors.income else financeColors.expense
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, financeColors.cardBorder),
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(if (isIn) financeColors.incomeContainer else financeColors.expenseContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (isIn) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.description, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${tx.accountType} • ${tx.category} • ${Formatters.formatDate(tx.transactionDateMillis, strings.language)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            (if (isIn) "+" else "-") + Formatters.formatMoney(tx.amount, uiState.currencyCode, strings.language),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = color
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}
