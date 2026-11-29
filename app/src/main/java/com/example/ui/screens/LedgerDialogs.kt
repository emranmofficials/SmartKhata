package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.CustomerEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.ProductEntity
import com.example.data.local.PurchaseEntity
import com.example.data.local.SaleEntity
import com.example.data.local.ShopEntity
import com.example.data.local.SupplierEntity
import com.example.data.repository.PurchaseCartLine
import com.example.domain.AccountingEngine
import com.example.domain.ExportManager
import com.example.domain.PartyStatementLine
import com.example.domain.PartyStatementPdfData
import com.example.localization.AppLanguage
import com.example.localization.Formatters
import com.example.localization.LocalAppStrings
import com.example.localization.ShopCatalogs
import com.example.ui.theme.LocalFinanceColors
import kotlin.math.abs

@Composable
fun CustomerDetailStatementDialog(
    customer: CustomerEntity,
    shop: ShopEntity?,
    sales: List<SaleEntity>,
    payments: List<PaymentEntity>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onCollectDue: () -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val context = LocalContext.current

    val ledgerLines = remember(customer.id, sales, payments) {
        val list = mutableListOf<PartyStatementLine>()
        sales.filter { it.customerId == customer.id && it.status != "CANCELLED" }.forEach { s ->
            list.add(
                PartyStatementLine(
                    dateMillis = s.transactionDateMillis,
                    description = "${s.transactionNumber} • ${s.itemsSummary}",
                    debit = s.totalAmount,
                    credit = s.paidAmount
                )
            )
        }
        payments.filter { it.partyType == "CUSTOMER" && it.partyId == customer.id }.forEach { p ->
            list.add(
                PartyStatementLine(
                    dateMillis = p.transactionDateMillis,
                    description = "${p.transactionNumber} • ${p.paymentAccount}${if (p.note.isNotBlank()) " (${p.note})" else ""}",
                    debit = 0.0,
                    credit = p.amount
                )
            )
        }
        list.sortedByDescending { it.dateMillis }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(customer.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = strings.edit)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (customer.phone.isNotBlank()) {
                    Text("${strings.phone}: ${customer.phone}", style = MaterialTheme.typography.bodySmall)
                }
                if (customer.address.isNotBlank()) {
                    Text("${strings.address}: ${customer.address}", style = MaterialTheme.typography.bodySmall)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PartySummaryRow(strings.openingBalance, Formatters.formatMoney(customer.openingBalance, currencyCode, strings.language))
                        PartySummaryRow(strings.totalPurchase, Formatters.formatMoney(customer.totalPurchase, currencyCode, strings.language))
                        PartySummaryRow(strings.totalPaid, Formatters.formatMoney(customer.totalPaid, currencyCode, strings.language))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        val statusLabel = when {
                            customer.currentDue > 0.004 -> strings.currentDue
                            customer.currentDue < -0.004 -> strings.advance
                            else -> strings.settled
                        }
                        PartySummaryRow(
                            statusLabel,
                            Formatters.formatMoney(abs(customer.currentDue), currencyCode, strings.language),
                            highlight = true
                        )
                    }
                }

                Text(strings.transactionHistory, style = MaterialTheme.typography.titleSmall)
                if (ledgerLines.isEmpty()) {
                    Text(strings.noTransactionsYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    ledgerLines.take(12).forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(line.description, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(Formatters.formatDate(line.dateMillis, strings.language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (line.debit > 0.0) {
                                    Text(
                                        "+${Formatters.formatMoney(line.debit, currencyCode, strings.language)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = financeColors.due
                                    )
                                }
                                if (line.credit > 0.0) {
                                    Text(
                                        "-${Formatters.formatMoney(line.credit, currencyCode, strings.language)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = financeColors.income
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = financeColors.cardBorder)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        ExportManager.generateAndSharePartyStatementPdf(
                            context = context,
                            data = PartyStatementPdfData(
                                shopName = shop?.name ?: "SmartKhata",
                                shopPhone = shop?.phone ?: "",
                                partyRole = "Customer",
                                partyName = customer.name,
                                partyPhone = customer.phone,
                                partyAddress = customer.address,
                                openingBalance = customer.openingBalance,
                                totalBilled = customer.totalPurchase,
                                totalPaid = customer.totalPaid,
                                currentBalance = customer.currentDue,
                                lines = ledgerLines,
                                currencyCode = currencyCode
                            )
                        )
                    }
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportStatement, style = MaterialTheme.typography.labelMedium)
                }
                Button(onClick = onCollectDue) {
                    Text(strings.collectDue, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.close) } }
    )
}

@Composable
fun SupplierDetailStatementDialog(
    supplier: SupplierEntity,
    shop: ShopEntity?,
    purchases: List<PurchaseEntity>,
    payments: List<PaymentEntity>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onPaySupplier: () -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val context = LocalContext.current

    val ledgerLines = remember(supplier.id, purchases, payments) {
        val list = mutableListOf<PartyStatementLine>()
        purchases.filter { it.supplierId == supplier.id && it.status != "RETURNED" }.forEach { p ->
            list.add(
                PartyStatementLine(
                    dateMillis = p.transactionDateMillis,
                    description = "${p.transactionNumber} • ${p.itemsSummary}",
                    debit = p.totalAmount,
                    credit = p.paidAmount
                )
            )
        }
        payments.filter { it.partyType == "SUPPLIER" && it.partyId == supplier.id }.forEach { pay ->
            list.add(
                PartyStatementLine(
                    dateMillis = pay.transactionDateMillis,
                    description = "${pay.transactionNumber} • ${pay.paymentAccount}${if (pay.note.isNotBlank()) " (${pay.note})" else ""}",
                    debit = 0.0,
                    credit = pay.amount
                )
            )
        }
        list.sortedByDescending { it.dateMillis }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(supplier.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Filled.Edit, contentDescription = strings.edit)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (supplier.phone.isNotBlank()) {
                    Text("${strings.phone}: ${supplier.phone}", style = MaterialTheme.typography.bodySmall)
                }
                if (supplier.address.isNotBlank()) {
                    Text("${strings.address}: ${supplier.address}", style = MaterialTheme.typography.bodySmall)
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PartySummaryRow(strings.openingBalance, Formatters.formatMoney(supplier.openingBalance, currencyCode, strings.language))
                        PartySummaryRow(strings.totalPurchase, Formatters.formatMoney(supplier.totalPurchase, currencyCode, strings.language))
                        PartySummaryRow(strings.totalPaid, Formatters.formatMoney(supplier.totalPaid, currencyCode, strings.language))
                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                        PartySummaryRow(
                            strings.currentPayable,
                            Formatters.formatMoney(abs(supplier.currentPayable), currencyCode, strings.language),
                            highlight = true
                        )
                    }
                }

                Text(strings.transactionHistory, style = MaterialTheme.typography.titleSmall)
                if (ledgerLines.isEmpty()) {
                    Text(strings.noTransactionsYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    ledgerLines.take(12).forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(line.description, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(Formatters.formatDate(line.dateMillis, strings.language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                if (line.debit > 0.0) {
                                    Text(
                                        "+${Formatters.formatMoney(line.debit, currencyCode, strings.language)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = financeColors.expense
                                    )
                                }
                                if (line.credit > 0.0) {
                                    Text(
                                        "-${Formatters.formatMoney(line.credit, currencyCode, strings.language)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = financeColors.income
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = financeColors.cardBorder)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        ExportManager.generateAndSharePartyStatementPdf(
                            context = context,
                            data = PartyStatementPdfData(
                                shopName = shop?.name ?: "SmartKhata",
                                shopPhone = shop?.phone ?: "",
                                partyRole = "Supplier",
                                partyName = supplier.name,
                                partyPhone = supplier.phone,
                                partyAddress = supplier.address,
                                openingBalance = supplier.openingBalance,
                                totalBilled = supplier.totalPurchase,
                                totalPaid = supplier.totalPaid,
                                currentBalance = supplier.currentPayable,
                                lines = ledgerLines,
                                currencyCode = currencyCode
                            )
                        )
                    }
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(strings.exportStatement, style = MaterialTheme.typography.labelMedium)
                }
                Button(onClick = onPaySupplier) {
                    Text(strings.makePayment, style = MaterialTheme.typography.labelMedium)
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.close) } }
    )
}

@Composable
private fun PartySummaryRow(label: String, value: String, highlight: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            label,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = if (highlight) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            value,
            style = if (highlight) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (highlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
fun PartyFormDialog(
    title: String,
    nameFieldLabel: String,
    currencyCode: String,
    initialName: String = "",
    initialPhone: String = "",
    initialAddress: String = "",
    initialOpening: Double = 0.0,
    isEdit: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Double) -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(initialName) }
    var phone by remember { mutableStateOf(initialPhone) }
    var address by remember { mutableStateOf(initialAddress) }
    var opening by remember { mutableStateOf(if (initialOpening == 0.0) "0" else initialOpening.toString()) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; err = null },
                    label = { Text("$nameFieldLabel *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(strings.phone) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(strings.address) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!isEdit) {
                    OutlinedTextField(
                        value = opening,
                        onValueChange = { opening = it.filter { c -> c.isDigit() || c == '.' || c == '-' } },
                        label = { Text("${strings.openingBalance} ($currencyCode)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                if (name.isBlank()) {
                    err = "$nameFieldLabel *"
                    return@Button
                }
                onSave(name.trim(), phone.trim(), address.trim(), opening.toDoubleOrNull() ?: 0.0)
            }) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun PartyPickerDialog(
    title: String,
    names: List<Pair<String, String>>,
    emptyMessage: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            if (names.isEmpty()) {
                Text(emptyMessage)
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    names.forEach { (id, label) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(id) }
                        ) {
                            Text(label, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.close) } }
    )
}

@Composable
fun RecordPartyPaymentDialog(
    title: String,
    currentBalanceLabel: String,
    suggestedAmount: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double, String, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var amountText by remember { mutableStateOf(if (suggestedAmount > 0) suggestedAmount.toString() else "") }
    var account by remember { mutableStateOf("CASH") }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(currentBalanceLabel, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }; err = null },
                    label = { Text("${strings.amount} *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                PaymentAccountSelector(selected = account, onSelect = { account = it })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.noteOptional) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (amt <= 0.0) { err = "${strings.amount} > 0"; return@Button }
                onConfirm(amt, account, note)
            }) { Text(strings.confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun NewPurchaseDialog(
    products: List<ProductEntity>,
    suppliers: List<SupplierEntity>,
    currencyCode: String,
    onDismiss: () -> Unit,
    onConfirm: (List<PurchaseCartLine>, String?, String, Double, String, String, String) -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val cart = remember { mutableStateListOf<PurchaseCartLine>() }
    var selectedSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var paidText by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("CASH") }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var editingLineIndex by remember { mutableStateOf<Int?>(null) }

    val total = AccountingEngine.roundMoney(cart.sumOf { it.lineTotal })
    val paid = if (paidText.isBlank()) total else (paidText.toDoubleOrNull() ?: 0.0)
    val due = AccountingEngine.roundMoney((total - paid).coerceAtLeast(0.0))

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.fillMaxWidth(0.95f).widthIn(max = 600.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.newPurchase, style = MaterialTheme.typography.headlineSmall)
                    TextButton(onClick = onDismiss) { Text(strings.close) }
                }

                if (products.isEmpty()) {
                    Text(strings.noProductsSubtitle, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text(strings.selectProducts, style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(products.take(20), key = { it.id }) { prod ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable {
                                    err = null
                                    val idx = cart.indexOfFirst { it.productId == prod.id }
                                    if (idx >= 0) {
                                        val c = cart[idx]
                                        cart[idx] = c.copy(quantity = c.quantity + 1.0)
                                    } else {
                                        cart.add(PurchaseCartLine(prod.id, prod.name, prod.unit, 1.0, prod.purchasePrice))
                                    }
                                }
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(prod.name, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        "${strings.purchasePrice}: ${Formatters.formatMoney(prod.purchasePrice, currencyCode, strings.language)}",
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
                                            Text(line.productName, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${Formatters.formatMoney(line.unitCost, currencyCode, strings.language)} / ${line.unit} ✎",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (line.quantity > 1.0) cart[idx] = line.copy(quantity = line.quantity - 1.0)
                                                else cart.removeAt(idx)
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) { Icon(Icons.Filled.Remove, contentDescription = null) }
                                        Text(
                                            Formatters.formatNumber(line.quantity, strings.language),
                                            modifier = Modifier
                                                .clickable { editingLineIndex = idx }
                                                .padding(horizontal = 6.dp),
                                            style = MaterialTheme.typography.titleSmall
                                        )
                                        IconButton(
                                            onClick = { cart[idx] = line.copy(quantity = line.quantity + 1.0) },
                                            modifier = Modifier.size(34.dp)
                                        ) { Icon(Icons.Filled.Add, contentDescription = null) }
                                        Spacer(Modifier.width(6.dp))
                                        Text(Formatters.formatMoney(line.lineTotal, currencyCode, strings.language), style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }

                    Text(strings.suppliers, style = MaterialTheme.typography.titleSmall)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(selected = selectedSupplier == null, onClick = { selectedSupplier = null }, label = { Text(strings.cashSupplier) })
                        }
                        items(suppliers, key = { it.id }) { sup ->
                            FilterChip(selected = selectedSupplier?.id == sup.id, onClick = { selectedSupplier = sup }, label = { Text(sup.name) })
                        }
                    }

                    PaymentAccountSelector(selected = account, onSelect = { account = it })
                    OutlinedTextField(
                        value = paidText,
                        onValueChange = { paidText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("${strings.paidAmount} (${strings.grandTotal}: ${Formatters.formatMoney(total, currencyCode, strings.language)})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.noteOptional) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                    if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)

                    Button(
                        onClick = {
                            if (cart.isEmpty()) { err = strings.selectProducts; return@Button }
                            if (due > 0.004 && selectedSupplier == null) { err = strings.suppliers; return@Button }
                            val method = when {
                                paid <= 0.0 && due > 0.0 -> "DUE"
                                account == "BANK" -> "BANK"
                                account == "MOBILE" -> "MOBILE_WALLET"
                                else -> "CASH"
                            }
                            onConfirm(cart.toList(), selectedSupplier?.id, selectedSupplier?.name ?: strings.cashSupplier, paid, method, account, note)
                        },
                        modifier = Modifier.fillMaxWidth().height(50.dp)
                    ) { Text(strings.save) }
                }
            }
        }
    }

    editingLineIndex?.let { idx ->
        val line = cart.getOrNull(idx)
        if (line != null) {
            var qtyInput by remember(idx) { mutableStateOf(line.quantity.toString()) }
            var costInput by remember(idx) { mutableStateOf(line.unitCost.toString()) }
            AlertDialog(
                onDismissRequest = { editingLineIndex = null },
                title = { Text("${strings.editLineItem} • ${line.productName}") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = qtyInput,
                            onValueChange = { qtyInput = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("${strings.quantity} (${line.unit})") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = costInput,
                            onValueChange = { costInput = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("${strings.purchasePrice} ($currencyCode)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val q = qtyInput.toDoubleOrNull() ?: line.quantity
                        val c = costInput.toDoubleOrNull() ?: line.unitCost
                        if (q > 0.0 && c >= 0.0) {
                            cart[idx] = line.copy(quantity = q, unitCost = c)
                        }
                        editingLineIndex = null
                    }) { Text(strings.save) }
                },
                dismissButton = { TextButton(onClick = { editingLineIndex = null }) { Text(strings.cancel) } }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddExpenseDialog(
    currencyCode: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, Double, String, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var category by remember { mutableStateOf(ShopCatalogs.defaultExpenseCategories.first().first) }
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("CASH") }
    var note by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.newExpense) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(strings.expenseCategory, style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ShopCatalogs.defaultExpenseCategories.forEach { (en, bn) ->
                        FilterChip(
                            selected = category == en,
                            onClick = { category = en },
                            label = { Text(if (strings.language == AppLanguage.BANGLA) bn else en, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it; err = null }, label = { Text("${strings.expenseTitle} *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }; err = null },
                    label = { Text("${strings.amount} ($currencyCode) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                PaymentAccountSelector(selected = account, onSelect = { account = it })
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(strings.noteOptional) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (title.isBlank() || amt <= 0.0) { err = "${strings.expenseTitle} & ${strings.amount}"; return@Button }
                onConfirm(category, title.trim(), amt, account, note)
            }) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}

@Composable
fun ManualCashDialog(
    currencyCode: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, Double, String) -> Unit
) {
    val strings = LocalAppStrings.current
    var direction by remember { mutableStateOf("IN") }
    var category by remember { mutableStateOf("OWNER_CAPITAL") }
    var account by remember { mutableStateOf("CASH") }
    var amountText by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${strings.cashIn} / ${strings.cashOut}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = direction == "IN",
                        onClick = { direction = "IN"; category = "OWNER_CAPITAL" },
                        label = { Text(strings.ownerCapital) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = direction == "OUT",
                        onClick = { direction = "OUT"; category = "OWNER_WITHDRAWAL" },
                        label = { Text(strings.ownerWithdrawal) },
                        modifier = Modifier.weight(1f)
                    )
                }
                PaymentAccountSelector(selected = account, onSelect = { account = it })
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it.filter { c -> c.isDigit() || c == '.' }; err = null },
                    label = { Text("${strings.amount} ($currencyCode) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text(strings.noteOptional) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(onClick = {
                val amt = amountText.toDoubleOrNull() ?: 0.0
                if (amt <= 0.0) { err = "${strings.amount} > 0"; return@Button }
                onConfirm(account, direction, category, amt, desc.ifBlank { if (direction == "IN") strings.ownerCapital else strings.ownerWithdrawal })
            }) { Text(strings.save) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(strings.cancel) } }
    )
}
