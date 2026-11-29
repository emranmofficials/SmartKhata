package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.localization.Formatters
import com.example.localization.LocalAppStrings
import com.example.localization.ShopCatalogs
import com.example.ui.theme.FinancialAmountTextStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.SmartKhataUiState

@Composable
fun StockScreen(
    uiState: SmartKhataUiState,
    openAddProductTrigger: Boolean,
    onAddProductTriggerConsumed: () -> Unit,
    onSaveProduct: (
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
        onDone: () -> Unit
    ) -> Unit,
    onAdjustStock: (productId: String, isAdd: Boolean, qty: Double, reason: String, onDone: () -> Unit) -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current

    var searchQuery by remember { mutableStateOf("") }
    var stockFilter by remember { mutableStateOf("ALL") }
    var showProductForm by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var detailProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var adjustProduct by remember { mutableStateOf<ProductEntity?>(null) }

    if (openAddProductTrigger && !showProductForm) {
        editingProduct = null
        showProductForm = true
        onAddProductTriggerConsumed()
    }

    val filteredProducts = remember(uiState.products, searchQuery, stockFilter) {
        uiState.products.filter { p ->
            val matchQuery = searchQuery.isBlank() ||
                p.name.contains(searchQuery, ignoreCase = true) ||
                p.sku.contains(searchQuery, ignoreCase = true) ||
                p.barcode.contains(searchQuery, ignoreCase = true) ||
                p.category.contains(searchQuery, ignoreCase = true)
            val matchStatus = when (stockFilter) {
                "LOW" -> p.currentStock > 0.0 && p.currentStock <= p.minStockAlert
                "OUT" -> p.currentStock <= 0.0
                else -> true
            }
            matchQuery && matchStatus
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiMetricCard(
                        label = strings.totalProducts,
                        value = Formatters.formatNumber(uiState.products.size.toDouble(), strings.language),
                        icon = Icons.Filled.Inventory2,
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerTint = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = strings.stockValuation,
                        value = Formatters.formatMoney(uiState.totalStockValuation, uiState.currencyCode, strings.language),
                        icon = Icons.Filled.Tune,
                        accentColor = financeColors.gold,
                        containerTint = financeColors.goldContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                Column(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SmartSearchField(
                        query = searchQuery,
                        onQueryChange = { searchQuery = it },
                        placeholder = strings.searchProducts
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        val chips = listOf(
                            "ALL" to "${strings.all} (${uiState.products.size})",
                            "LOW" to "${strings.lowStock} (${uiState.lowStockProducts.size})",
                            "OUT" to "${strings.outOfStock} (${uiState.outOfStockProducts.size})"
                        )
                        items(chips) { (key, label) ->
                            FilterChip(selected = stockFilter == key, onClick = { stockFilter = key }, label = { Text(label) })
                        }
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.Inventory2,
                        title = strings.navStock,
                        subtitle = strings.noProductsSubtitle,
                        actionLabel = strings.addProduct,
                        onAction = { editingProduct = null; showProductForm = true },
                        modifier = Modifier.widthIn(max = 720.dp)
                    )
                }
            } else {
                items(filteredProducts, key = { it.id }) { prod ->
                    val stockColor = when {
                        prod.currentStock <= 0.0 -> financeColors.expense
                        prod.currentStock <= prod.minStockAlert -> financeColors.due
                        else -> financeColors.income
                    }
                    val stockBg = when {
                        prod.currentStock <= 0.0 -> financeColors.expenseContainer
                        prod.currentStock <= prod.minStockAlert -> financeColors.dueContainer
                        else -> financeColors.incomeContainer
                    }

                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, financeColors.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 720.dp)
                            .clickable { detailProduct = prod }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${prod.category}${if (prod.sku.isNotBlank()) " • ${prod.sku}" else ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Surface(color = stockBg, shape = RoundedCornerShape(10.dp)) {
                                    Text(
                                        text = "${Formatters.formatNumber(prod.currentStock, strings.language)} ${prod.unit}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = stockColor,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            val targetHealthy = (prod.minStockAlert * 3.0).coerceAtLeast(10.0)
                            val healthRatio = (prod.currentStock / targetHealthy).toFloat().coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { healthRatio },
                                color = stockColor,
                                trackColor = stockBg,
                                modifier = Modifier.fillMaxWidth().height(5.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(strings.weightedAvgCost, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(Formatters.formatMoney(prod.purchasePrice, uiState.currencyCode, strings.language), style = MaterialTheme.typography.titleSmall)
                                }
                                Column {
                                    Text(strings.sellingPrice, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(
                                        Formatters.formatMoney(prod.sellingPrice, uiState.currencyCode, strings.language),
                                        style = FinancialAmountTextStyle.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                OutlinedButton(
                                    onClick = { adjustProduct = prod },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(strings.adjustStock, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(72.dp)) }
        }

        FloatingActionButton(
            onClick = { editingProduct = null; showProductForm = true },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("stock_fab")
        ) {
            Icon(Icons.Filled.Add, contentDescription = strings.addProduct)
        }
    }

    if (showProductForm) {
        ProductFormDialog(
            existing = editingProduct,
            currencyCode = uiState.currencyCode,
            onDismiss = { showProductForm = false },
            onSave = { name, sku, barcode, cat, unit, buy, sell, stock, minAlert, desc ->
                onSaveProduct(editingProduct, name, sku, barcode, cat, unit, buy, sell, stock, minAlert, desc) {
                    showProductForm = false
                }
            }
        )
    }

    detailProduct?.let { prod ->
        val history = uiState.stockMovements.filter { it.productId == prod.id }.take(12)
        ProductDetailDialog(
            product = prod,
            history = history,
            currencyCode = uiState.currencyCode,
            onDismiss = { detailProduct = null },
            onEdit = {
                detailProduct = null
                editingProduct = prod
                showProductForm = true
            },
            onAdjust = {
                detailProduct = null
                adjustProduct = prod
            }
        )
    }

    adjustProduct?.let { prod ->
        AdjustStockDialog(
            product = prod,
            onDismiss = { adjustProduct = null },
            onConfirm = { isAdd, qty, reason ->
                onAdjustStock(prod.id, isAdd, qty, reason) { adjustProduct = null }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductFormDialog(
    existing: ProductEntity?,
    currencyCode: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Double, Double, Double, Double, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var sku by remember { mutableStateOf(existing?.sku ?: "") }
    var barcode by remember { mutableStateOf(existing?.barcode ?: "") }
    var category by remember { mutableStateOf(existing?.category ?: ShopCatalogs.defaultProductCategories.first()) }
    var unit by remember { mutableStateOf(existing?.unit ?: ShopCatalogs.defaultUnits.first()) }
    var buyText by remember { mutableStateOf(existing?.purchasePrice?.toString() ?: "") }
    var sellText by remember { mutableStateOf(existing?.sellingPrice?.toString() ?: "") }
    var stockText by remember { mutableStateOf(existing?.currentStock?.toString() ?: "0") }
    var minAlertText by remember { mutableStateOf(existing?.minStockAlert?.toString() ?: "5") }
    var desc by remember { mutableStateOf(existing?.description ?: "") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) strings.addProduct else "${strings.edit} ${existing.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text("${strings.productName} *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = sku, onValueChange = { sku = it }, label = { Text(strings.skuOptional) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = barcode, onValueChange = { barcode = it }, label = { Text(strings.barcodeOptional) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Text(strings.category, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShopCatalogs.defaultProductCategories.forEach { cat ->
                        FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Text(strings.unit, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ShopCatalogs.defaultUnits.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(u, style = MaterialTheme.typography.labelSmall) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buyText,
                        onValueChange = { buyText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("${strings.purchasePrice} ($currencyCode)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = sellText,
                        onValueChange = { sellText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("${strings.sellingPrice} ($currencyCode)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (existing == null) {
                        OutlinedTextField(
                            value = stockText,
                            onValueChange = { stockText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(strings.currentStock) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = minAlertText,
                        onValueChange = { minAlertText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text(strings.minStockAlert) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(strings.noteOptional) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) { err = "Product name is required"; return@Button }
                onSave(
                    name.trim(),
                    sku.trim(),
                    barcode.trim(),
                    category,
                    unit,
                    buyText.toDoubleOrNull() ?: 0.0,
                    sellText.toDoubleOrNull() ?: 0.0,
                    stockText.toDoubleOrNull() ?: 0.0,
                    minAlertText.toDoubleOrNull() ?: 5.0,
                    desc.trim()
                )
            }) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
private fun ProductDetailDialog(
    product: ProductEntity,
    history: List<StockMovementEntity>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onAdjust: () -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(product.name) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("${strings.category}: ${product.category} • ${strings.unit}: ${product.unit}", style = MaterialTheme.typography.bodySmall)
                Text("${strings.currentStock}: ${Formatters.formatNumber(product.currentStock, strings.language)} ${product.unit}", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text("${strings.weightedAvgCost}: ${Formatters.formatMoney(product.purchasePrice, currencyCode, strings.language)}", style = MaterialTheme.typography.bodyMedium)
                Text("${strings.sellingPrice}: ${Formatters.formatMoney(product.sellingPrice, currencyCode, strings.language)}", style = MaterialTheme.typography.bodyMedium)
                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                Text(strings.stockHistory, style = MaterialTheme.typography.titleSmall)
                if (history.isEmpty()) {
                    Text(strings.noStockMovementsYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    history.forEach { m ->
                        val deltaStr = (if (m.quantityDelta >= 0) "+" else "") + Formatters.formatNumber(m.quantityDelta, strings.language)
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${m.movementType} • ${m.reason}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                deltaStr,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (m.quantityDelta >= 0) financeColors.income else financeColors.expense
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onAdjust) { Text(strings.adjustStock) }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.edit)
                }
                TextButton(onClick = onDismiss) { Text(strings.close) }
            }
        }
    )
}

@Composable
private fun AdjustStockDialog(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onConfirm: (Boolean, Double, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var isAdd by remember { mutableStateOf(true) }
    var qtyText by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.adjustStock} • ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = isAdd, onClick = { isAdd = true }, label = { Text(strings.stockIn) }, modifier = Modifier.weight(1f))
                    FilterChip(selected = !isAdd, onClick = { isAdd = false }, label = { Text(strings.stockOut) }, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it.filter { c -> c.isDigit() || c == '.' }; err = null },
                    label = { Text("${strings.quantity} (${product.unit}) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it; err = null },
                    label = { Text("${strings.adjustmentReason} *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val qty = qtyText.toDoubleOrNull() ?: 0.0
                if (qty <= 0.0 || reason.isBlank()) {
                    err = "Enter valid quantity and mandatory reason"
                    return@Button
                }
                onConfirm(isAdd, qty, reason.trim())
            }) { Text(strings.confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}
