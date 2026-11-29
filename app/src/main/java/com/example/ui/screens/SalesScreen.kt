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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.CustomerEntity
import com.example.data.local.ProductEntity
import com.example.data.local.SaleEntity
import com.example.domain.AccountingEngine
import com.example.domain.ExportManager
import com.example.domain.ReceiptPdfData
import com.example.domain.SaleCartLine
import com.example.localization.Formatters
import com.example.localization.LocalAppStrings
import com.example.ui.theme.FinancialAmountTextStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.SmartKhataUiState

@Composable
fun SalesScreen(
    uiState: SmartKhataUiState,
    openNewSaleTrigger: Boolean,
    onNewSaleTriggerConsumed: () -> Unit,
    onCreateSale: (
        lines: List<SaleCartLine>,
        customerId: String?,
        customerName: String,
        discount: Double,
        additionalCharge: Double,
        paidAmount: Double,
        paymentMethod: String,
        paymentAccount: String,
        note: String,
        onDone: () -> Unit
    ) -> Unit,
    onCancelSale: (saleId: String, reason: String, onDone: () -> Unit) -> Unit,
    onAddProductShortcut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val context = LocalContext.current

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("ALL") }
    var showNewSaleDialog by remember { mutableStateOf(false) }
    var selectedSaleForDetail by remember { mutableStateOf<SaleEntity?>(null) }

    if (openNewSaleTrigger && !showNewSaleDialog) {
        showNewSaleDialog = true
        onNewSaleTriggerConsumed()
    }

    val filteredSales = remember(uiState.sales, searchQuery, statusFilter) {
        uiState.sales.filter { sale ->
            val matchesQuery = searchQuery.isBlank() ||
                sale.transactionNumber.contains(searchQuery, ignoreCase = true) ||
                sale.customerName.contains(searchQuery, ignoreCase = true) ||
                sale.itemsSummary.contains(searchQuery, ignoreCase = true)
            val matchesStatus = when (statusFilter) {
                "COMPLETED" -> sale.status == "COMPLETED" && sale.dueAmount <= 0.004
                "DUE" -> sale.status == "COMPLETED" && sale.dueAmount > 0.004
                "CANCELLED" -> sale.status == "CANCELLED"
                else -> true
            }
            matchesQuery && matchesStatus
        }
    }

    val todayStart = AccountingEngine.startMillisForRange(com.example.domain.DateRangeFilter.TODAY)
    val todayTotal = uiState.sales
        .filter { it.status == "COMPLETED" && it.transactionDateMillis >= todayStart }
        .sumOf { it.totalAmount }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${strings.today} • ${strings.totalSales}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = Formatters.formatMoney(todayTotal, uiState.currencyCode, strings.language),
                                style = FinancialAmountTextStyle,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Button(
                            onClick = { showNewSaleDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("sales_new_sale_button")
                        ) {
                            Icon(Icons.Filled.AddShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(strings.newSale)
                        }
                    }
                }
            }

            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmartSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = strings.searchSales
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val filters = listOf(
                            "ALL" to strings.all,
                            "COMPLETED" to strings.completed,
                            "DUE" to strings.due,
                            "CANCELLED" to strings.cancelled
                        )
                        items(filters) { (key, label) ->
                            FilterChip(
                                selected = statusFilter == key,
                                onClick = { statusFilter = key },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }

            if (filteredSales.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.AddShoppingCart,
                        title = strings.salesHistory,
                        subtitle = strings.startFirstTransaction,
                        actionLabel = strings.newSale,
                        onAction = { showNewSaleDialog = true },
                        modifier = Modifier.widthIn(max = 720.dp)
                    )
                }
            } else {
                items(filteredSales, key = { it.id }) { sale ->
                    SaleListCard(
                        sale = sale,
                        currency = uiState.currencyCode,
                        onClick = { selectedSaleForDetail = sale },
                        modifier = Modifier.widthIn(max = 720.dp)
                    )
                }
            }

            item { Spacer(Modifier.height(72.dp)) }
        }

        FloatingActionButton(
            onClick = { showNewSaleDialog = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("sales_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = strings.newSale)
        }
    }

    if (showNewSaleDialog) {
        NewSaleDialog(
            products = uiState.products,
            customers = uiState.customers,
            currencyCode = uiState.currencyCode,
            onDismiss = { showNewSaleDialog = false },
            onAddProductShortcut = {
                showNewSaleDialog = false
                onAddProductShortcut()
            },
            onConfirmSale = { lines, custId, custName, disc, extra, paid, method, account, note ->
                onCreateSale(lines, custId, custName, disc, extra, paid, method, account, note) {
                    showNewSaleDialog = false
                }
            }
        )
    }

    selectedSaleForDetail?.let { sale ->
        SaleDetailDialog(
            sale = sale,
            currencyCode = uiState.currencyCode,
            onDismiss = { selectedSaleForDetail = null },
            onSharePdf = {
                val shop = uiState.shop
                ExportManager.generateAndShareReceiptPdf(
                    context = context,
                    data = ReceiptPdfData(
                        shopName = shop?.name ?: "SmartKhata",
                        shopPhone = shop?.phone ?: "",
                        shopAddress = shop?.address ?: "",
                        transactionNumber = sale.transactionNumber,
                        dateMillis = sale.transactionDateMillis,
                        customerName = sale.customerName,
                        itemsLines = sale.itemsSummary.split(", ").filter { it.isNotBlank() },
                        subtotal = sale.subtotal,
                        discount = sale.discount,
                        additionalCharge = sale.additionalCharge,
                        totalAmount = sale.totalAmount,
                        paidAmount = sale.paidAmount,
                        dueAmount = sale.dueAmount,
                        paymentMethod = sale.paymentMethod,
                        status = sale.status,
                        currencyCode = uiState.currencyCode,
                        language = strings.language
                    )
                )
            },
            onCancelSale = { reason ->
                onCancelSale(sale.id, reason) {
                    selectedSaleForDetail = null
                }
            }
        )
    }
}

@Composable
private fun SaleListCard(
    sale: SaleEntity,
    currency: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val badgeColor = when {
        sale.status == "CANCELLED" -> financeColors.expense
        sale.dueAmount > 0.004 -> financeColors.due
        else -> financeColors.income
    }
    val badgeBg = when {
        sale.status == "CANCELLED" -> financeColors.expenseContainer
        sale.dueAmount > 0.004 -> financeColors.dueContainer
        else -> financeColors.incomeContainer
    }
    val badgeLabel = when {
        sale.status == "CANCELLED" -> strings.cancelled
        sale.dueAmount > 0.004 -> "${strings.due}: ${Formatters.formatMoney(sale.dueAmount, currency, strings.language)}"
        else -> strings.completed
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, financeColors.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${sale.transactionNumber} • ${sale.customerName}",
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = Formatters.formatDateTime(sale.transactionDateMillis, strings.language),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = Formatters.formatMoney(sale.totalAmount, currency, strings.language),
                    style = FinancialAmountTextStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                    color = if (sale.status == "CANCELLED") MaterialTheme.colorScheme.onSurfaceVariant else financeColors.income
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = sale.itemsSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = sale.paymentMethod,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NewSaleDialog(
    products: List<ProductEntity>,
    customers: List<CustomerEntity>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onAddProductShortcut: () -> Unit,
    onConfirmSale: (
        lines: List<SaleCartLine>,
        customerId: String?,
        customerName: String,
        discount: Double,
        additionalCharge: Double,
        paidAmount: Double,
        paymentMethod: String,
        paymentAccount: String,
        note: String
    ) -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val cart = remember { mutableStateListOf<SaleCartLine>() }
    var productSearch by remember { mutableStateOf("") }
    var selectedCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var discountText by remember { mutableStateOf("0") }
    var extraChargeText by remember { mutableStateOf("0") }
    var paidText by remember { mutableStateOf("") }
    var paymentAccount by remember { mutableStateOf("CASH") }
    var note by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var editingLineIndex by remember { mutableStateOf<Int?>(null) }

    val discount = discountText.toDoubleOrNull() ?: 0.0
    val extraCharge = extraChargeText.toDoubleOrNull() ?: 0.0
    val rawSubtotal = cart.sumOf { it.lineTotal }
    val grandTotal = AccountingEngine.roundMoney((rawSubtotal - discount.coerceAtMost(rawSubtotal) + extraCharge).coerceAtLeast(0.0))
    val paidAmount = if (paidText.isBlank()) grandTotal else (paidText.toDoubleOrNull() ?: 0.0)
    val dueAmount = AccountingEngine.roundMoney((grandTotal - paidAmount).coerceAtLeast(0.0))

    val filteredProducts = remember(products, productSearch) {
        products.filter {
            it.currentStock > 0.0 && (productSearch.isBlank() || it.name.contains(productSearch, ignoreCase = true))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 600.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.newSale, style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onDismiss) { Text(strings.close) }
                }

                if (products.none { it.currentStock > 0.0 }) {
                    EmptyStateCard(
                        icon = Icons.Filled.AddShoppingCart,
                        title = strings.outOfStock,
                        subtitle = strings.addProductStockFirst,
                        actionLabel = strings.addProduct,
                        onAction = onAddProductShortcut
                    )
                } else {
                    Text(strings.selectProducts, style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(
                        value = productSearch,
                        onValueChange = { productSearch = it },
                        placeholder = { Text(strings.searchProducts) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredProducts.take(15), key = { it.id }) { prod ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clickable {
                                        errorMsg = null
                                        val existingIdx = cart.indexOfFirst { it.productId == prod.id }
                                        if (existingIdx >= 0) {
                                            val cur = cart[existingIdx]
                                            if (cur.quantity + 1.0 <= prod.currentStock) {
                                                cart[existingIdx] = cur.copy(quantity = cur.quantity + 1.0)
                                            } else {
                                                errorMsg = "Max available stock reached for ${prod.name}"
                                            }
                                        } else {
                                            cart.add(
                                                SaleCartLine(
                                                    productId = prod.id,
                                                    productName = prod.name,
                                                    unit = prod.unit,
                                                    quantity = 1.0,
                                                    unitSellingPrice = prod.sellingPrice,
                                                    unitPurchaseCost = prod.purchasePrice,
                                                    availableStock = prod.currentStock
                                                )
                                            )
                                        }
                                    }
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Text(prod.name, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                                    Text(
                                        "${Formatters.formatMoney(prod.sellingPrice, currencyCode, strings.language)} • ${Formatters.formatNumber(prod.currentStock, strings.language)} ${prod.unit}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    if (cart.isNotEmpty()) {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
                            border = BorderStroke(1.dp, financeColors.cardBorder)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(strings.cartSummary, style = MaterialTheme.typography.titleSmall)
                                cart.forEachIndexed { idx, line ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { editingLineIndex = idx }
                                        ) {
                                            Text(line.productName, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                            Text(
                                                "${Formatters.formatMoney(line.unitSellingPrice, currencyCode, strings.language)} / ${line.unit} ✎",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (line.quantity > 1.0) cart[idx] = line.copy(quantity = line.quantity - 1.0)
                                                else cart.removeAt(idx)
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Filled.Remove, contentDescription = "Decrease")
                                        }
                                        Text(
                                            text = Formatters.formatNumber(line.quantity, strings.language),
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier
                                                .clickable { editingLineIndex = idx }
                                                .padding(horizontal = 6.dp)
                                        )
                                        IconButton(
                                            onClick = {
                                                if (line.quantity + 1.0 <= line.availableStock) {
                                                    cart[idx] = line.copy(quantity = line.quantity + 1.0)
                                                } else {
                                                    errorMsg = "Stock limit: ${line.availableStock}"
                                                }
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = "Increase")
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = Formatters.formatMoney(line.lineTotal, currencyCode, strings.language),
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Customer Selector
                    Text(strings.selectCustomer, style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = selectedCustomer == null,
                                onClick = { selectedCustomer = null },
                                label = { Text(strings.walkInCustomer) }
                            )
                        }
                        items(customers, key = { it.id }) { cust ->
                            FilterChip(
                                selected = selectedCustomer?.id == cust.id,
                                onClick = { selectedCustomer = cust },
                                label = { Text(cust.name) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = discountText,
                            onValueChange = { discountText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(strings.discount) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = extraChargeText,
                            onValueChange = { extraChargeText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(strings.extraCharge) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Text(strings.paymentMethod, style = MaterialTheme.typography.titleSmall)
                    PaymentAccountSelector(selected = paymentAccount, onSelect = { paymentAccount = it })

                    if (grandTotal > 0.0) {
                        val isBn = strings.language == com.example.localization.AppLanguage.BANGLA
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = paidAmount >= grandTotal - 0.004,
                                onClick = { paidText = grandTotal.toString() },
                                label = { Text(if (isBn) "সম্পূর্ণ নগদ" else "Full Paid", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = paidAmount > 0.0 && paidAmount < grandTotal - 0.004,
                                onClick = { paidText = AccountingEngine.roundMoney(grandTotal / 2.0).toString() },
                                label = { Text("50%", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = paidAmount <= 0.004,
                                onClick = { paidText = "0" },
                                label = { Text(if (isBn) "সম্পূর্ণ বাকি" else "Full Due", style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("${strings.paidAmount} (${strings.grandTotal}: ${Formatters.formatMoney(grandTotal, currencyCode, strings.language)})") },
                        placeholder = { Text(grandTotal.toString()) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text(strings.noteOptional) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Grand Total Summary Banner
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SummaryMoneyRow(strings.grandTotal, Formatters.formatMoney(grandTotal, currencyCode, strings.language), bold = true)
                            SummaryMoneyRow(strings.paidAmount, Formatters.formatMoney(paidAmount, currencyCode, strings.language))
                            if (dueAmount > 0.004) {
                                SummaryMoneyRow(strings.dueAmount, Formatters.formatMoney(dueAmount, currencyCode, strings.language), color = financeColors.due)
                            }
                        }
                    }

                    if (errorMsg != null) {
                        Text(errorMsg!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }

                    Button(
                        onClick = {
                            if (cart.isEmpty()) {
                                errorMsg = "Select at least one product"
                                return@Button
                            }
                            if (dueAmount > 0.004 && selectedCustomer == null) {
                                errorMsg = "Select a customer to record a due/credit sale"
                                return@Button
                            }
                            val method = when {
                                paidAmount <= 0.0 && dueAmount > 0.0 -> "DUE"
                                paymentAccount == "BANK" -> "BANK"
                                paymentAccount == "MOBILE" -> "MOBILE_WALLET"
                                else -> "CASH"
                            }
                            onConfirmSale(
                                cart.toList(),
                                selectedCustomer?.id,
                                selectedCustomer?.name ?: strings.walkInCustomer,
                                discount,
                                extraCharge,
                                paidAmount,
                                method,
                                paymentAccount,
                                note
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("confirm_sale_button")
                    ) {
                        Text(strings.confirmSale, style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        }
    }

    editingLineIndex?.let { idx ->
        val line = cart.getOrNull(idx)
        if (line != null) {
            var qtyInput by remember(idx) { mutableStateOf(line.quantity.toString()) }
            var priceInput by remember(idx) { mutableStateOf(line.unitSellingPrice.toString()) }
            var lineErr by remember(idx) { mutableStateOf<String?>(null) }
            AlertDialog(
                onDismissRequest = { editingLineIndex = null },
                title = { Text("${strings.editLineItem} • ${line.productName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = qtyInput,
                            onValueChange = { qtyInput = it.filter { c -> c.isDigit() || c == '.' }; lineErr = null },
                            label = { Text("${strings.quantity} (${line.unit}, max ${Formatters.formatNumber(line.availableStock, strings.language)})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = priceInput,
                            onValueChange = { priceInput = it.filter { c -> c.isDigit() || c == '.' }; lineErr = null },
                            label = { Text("${strings.sellingPrice} ($currencyCode)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (lineErr != null) {
                            Text(lineErr!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val q = qtyInput.toDoubleOrNull() ?: 0.0
                        val p = priceInput.toDoubleOrNull() ?: -1.0
                        when {
                            q <= 0.0 -> lineErr = "${strings.quantity} > 0"
                            q > line.availableStock + 1e-6 -> lineErr = "Max stock: ${line.availableStock}"
                            p < 0.0 -> lineErr = "${strings.sellingPrice} >= 0"
                            else -> {
                                cart[idx] = line.copy(quantity = q, unitSellingPrice = p)
                                editingLineIndex = null
                            }
                        }
                    }) { Text(strings.save) }
                },
                dismissButton = { TextButton(onClick = { editingLineIndex = null }) { Text(strings.cancel) } }
            )
        }
    }
}

@Composable
private fun SummaryMoneyRow(
    label: String,
    value: String,
    bold: Boolean = false,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onPrimaryContainer
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall, color = color)
        Text(value, style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, color = color)
    }
}

@Composable
private fun SaleDetailDialog(
    sale: SaleEntity,
    currencyCode: String,
    onDismiss: () -> Unit,
    onSharePdf: () -> Unit,
    onCancelSale: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    var showCancelConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.saleDetails} • ${sale.transactionNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("${strings.customers}: ${sale.customerName}", style = MaterialTheme.typography.bodyMedium)
                Text(Formatters.formatDateTime(sale.transactionDateMillis, strings.language), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(sale.itemsSummary, style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                SummaryMoneyRow(strings.subtotal, Formatters.formatMoney(sale.subtotal, currencyCode, strings.language), color = MaterialTheme.colorScheme.onSurface)
                if (sale.discount > 0) SummaryMoneyRow(strings.discount, "-${Formatters.formatMoney(sale.discount, currencyCode, strings.language)}", color = financeColors.expense)
                if (sale.additionalCharge > 0) SummaryMoneyRow(strings.extraCharge, Formatters.formatMoney(sale.additionalCharge, currencyCode, strings.language), color = MaterialTheme.colorScheme.onSurface)
                SummaryMoneyRow(strings.grandTotal, Formatters.formatMoney(sale.totalAmount, currencyCode, strings.language), bold = true, color = MaterialTheme.colorScheme.primary)
                SummaryMoneyRow(strings.paidAmount, Formatters.formatMoney(sale.paidAmount, currencyCode, strings.language), color = financeColors.income)
                if (sale.dueAmount > 0.004) SummaryMoneyRow(strings.dueAmount, Formatters.formatMoney(sale.dueAmount, currencyCode, strings.language), color = financeColors.due)
                if (sale.note.isNotBlank()) {
                    Text(sale.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            Button(onClick = onSharePdf) {
                Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(strings.exportPdfReceipt)
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (sale.status == "COMPLETED") {
                    OutlinedButton(
                        onClick = { showCancelConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = financeColors.expense)
                    ) {
                        Icon(Icons.Filled.Cancel, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(strings.cancelSale)
                    }
                }
                TextButton(onClick = onDismiss) { Text(strings.close) }
            }
        }
    )

    if (showCancelConfirm) {
        AlertDialog(
            onDismissRequest = { showCancelConfirm = false },
            title = { Text(strings.cancelSale) },
            text = { Text(strings.cancelSaleConfirm) },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelConfirm = false
                        onCancelSale("Reversed by owner")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = financeColors.expense)
                ) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCancelConfirm = false }) { Text(strings.cancel) }
            }
        )
    }
}
