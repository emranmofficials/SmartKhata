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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.DateRangeFilter
import com.example.localization.Formatters
import com.example.localization.LocalAppStrings
import com.example.ui.theme.FinancialAmountTextStyle
import com.example.ui.theme.FinancialHeroTextStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.RecentFeedItem
import com.example.ui.viewmodel.SmartKhataUiState

@Composable
fun DashboardScreen(
    uiState: SmartKhataUiState,
    onDateRangeChange: (DateRangeFilter) -> Unit,
    onQuickAddSale: () -> Unit,
    onQuickAddExpense: () -> Unit,
    onQuickAddPurchase: () -> Unit,
    onQuickReceiveDue: () -> Unit,
    onQuickPaySupplier: () -> Unit,
    onQuickAddProduct: () -> Unit,
    onOpenLedgerCustomers: () -> Unit,
    onOpenLedgerSuppliers: () -> Unit,
    onOpenAlerts: () -> Unit
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val currency = uiState.currencyCode
    val lang = strings.language

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            DateRangeFilterRow(
                selected = uiState.dateRange,
                onSelect = onDateRangeChange
            )
        }

        // Hero Financial Banner (Deep Emerald -> Teal Gradient with Gold Accent)
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(financeColors.heroStart, financeColors.heroEnd)
                            )
                        )
                        .drawBehind {
                            drawCircle(
                                color = financeColors.gold.copy(alpha = 0.14f),
                                radius = size.height * 0.85f,
                                center = Offset(size.width * 0.94f, size.height * 0.08f)
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.06f),
                                radius = size.height * 0.55f,
                                center = Offset(size.width * 0.12f, size.height * 0.95f)
                            )
                        }
                        .padding(20.dp)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = strings.cashBalance,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.8f)
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = Formatters.formatMoney(uiState.cashBreakdown.totalBalance, currency, lang),
                                    style = FinancialHeroTextStyle,
                                    color = Color.White
                                )
                            }
                            Surface(
                                color = Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = strings.netProfit,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = financeColors.gold
                                    )
                                    Text(
                                        text = Formatters.formatMoney(uiState.pnl.netProfit, currency, lang),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black.copy(alpha = 0.18f))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiniCashPill(strings.cash, Formatters.formatMoney(uiState.cashBreakdown.cashBalance, currency, lang))
                            MiniCashPill(strings.bank, Formatters.formatMoney(uiState.cashBreakdown.bankBalance, currency, lang))
                            MiniCashPill(strings.mobileWallet, Formatters.formatMoney(uiState.cashBreakdown.mobileBalance, currency, lang))
                        }
                    }
                }
            }
        }

        // KPI Metric 2x2 Grid + Receivable/Payable Row
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = strings.totalSales,
                        value = Formatters.formatMoney(uiState.pnl.netSales, currency, lang),
                        icon = Icons.Filled.PointOfSale,
                        accentColor = financeColors.income,
                        containerTint = financeColors.incomeContainer,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = strings.totalExpenses,
                        value = Formatters.formatMoney(uiState.pnl.operatingExpenses, currency, lang),
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        accentColor = financeColors.expense,
                        containerTint = financeColors.expenseContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = strings.grossProfit,
                        value = Formatters.formatMoney(uiState.pnl.grossProfit, currency, lang),
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        accentColor = MaterialTheme.colorScheme.primary,
                        containerTint = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = strings.stockValuation,
                        value = Formatters.formatMoney(uiState.totalStockValuation, currency, lang),
                        icon = Icons.Filled.ShoppingBag,
                        accentColor = financeColors.gold,
                        containerTint = financeColors.goldContainer,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    KpiMetricCard(
                        label = strings.customerReceivable,
                        value = Formatters.formatMoney(uiState.totalCustomerReceivable, currency, lang),
                        icon = Icons.Filled.ArrowDownward,
                        accentColor = financeColors.due,
                        containerTint = financeColors.dueContainer,
                        onClick = onOpenLedgerCustomers,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        label = strings.supplierPayable,
                        value = Formatters.formatMoney(uiState.totalSupplierPayable, currency, lang),
                        icon = Icons.Filled.ArrowUpward,
                        accentColor = financeColors.info,
                        containerTint = financeColors.infoContainer,
                        onClick = onOpenLedgerSuppliers,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Quick Actions (10-15 second Quick Entry System)
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Text(
                    text = strings.quickActions,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(
                        label = strings.newSale,
                        icon = Icons.Filled.AddShoppingCart,
                        tint = financeColors.income,
                        bgTint = financeColors.incomeContainer,
                        testTag = "quick_new_sale",
                        onClick = onQuickAddSale,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        label = strings.newExpense,
                        icon = Icons.AutoMirrored.Filled.ReceiptLong,
                        tint = financeColors.expense,
                        bgTint = financeColors.expenseContainer,
                        testTag = "quick_new_expense",
                        onClick = onQuickAddExpense,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        label = strings.newPurchase,
                        icon = Icons.Filled.LocalShipping,
                        tint = financeColors.info,
                        bgTint = financeColors.infoContainer,
                        testTag = "quick_new_purchase",
                        onClick = onQuickAddPurchase,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionTile(
                        label = strings.receivePayment,
                        icon = Icons.Filled.Payments,
                        tint = MaterialTheme.colorScheme.primary,
                        bgTint = MaterialTheme.colorScheme.primaryContainer,
                        testTag = "quick_receive_payment",
                        onClick = onQuickReceiveDue,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        label = strings.paySupplier,
                        icon = Icons.Filled.AccountBalanceWallet,
                        tint = financeColors.due,
                        bgTint = financeColors.dueContainer,
                        testTag = "quick_pay_supplier",
                        onClick = onQuickPaySupplier,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionTile(
                        label = strings.addProduct,
                        icon = Icons.Filled.AddBox,
                        tint = financeColors.gold,
                        bgTint = financeColors.goldContainer,
                        testTag = "quick_add_product",
                        onClick = onQuickAddProduct,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Sales vs Expenses 7-Day Chart
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.salesVsExpenses, style = MaterialTheme.typography.titleMedium)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ChartLegendDot(financeColors.income, strings.navSales)
                            ChartLegendDot(financeColors.expense, strings.expenses)
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SalesVsExpensesBarChart(points = uiState.chartPoints, currencyCode = currency)
                }
            }
        }

        // Smart Alerts Card (if any)
        if (uiState.alerts.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = financeColors.dueContainer.copy(alpha = 0.55f)),
                    border = BorderStroke(1.dp, financeColors.due.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 16.dp)
                        .clickable(onClick = onOpenAlerts)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.WarningAmber,
                                contentDescription = null,
                                tint = financeColors.due,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${strings.alertsReminders} (${uiState.alerts.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = financeColors.due,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        uiState.alerts.take(3).forEach { alert ->
                            Text(
                                text = "• ${alert.title} — ${alert.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Recent Transactions Section
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.recentTransactions, style = MaterialTheme.typography.titleMedium)
            }
        }

        if (uiState.recentTransactions.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Filled.PointOfSale,
                    title = strings.noTransactionsYet,
                    subtitle = strings.startFirstTransaction,
                    actionLabel = strings.newSale,
                    onAction = onQuickAddSale,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 16.dp)
                )
            }
        } else {
            items(uiState.recentTransactions, key = { it.id }) { tx ->
                RecentTransactionRow(
                    item = tx,
                    currency = currency,
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 16.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniCashPill(label: String, amount: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.72f)
        )
        Text(
            text = amount,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ChartLegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RecentTransactionRow(
    item: RecentFeedItem,
    currency: String,
    modifier: Modifier = Modifier
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val amountColor = if (item.statusBadge == "CANCELLED") MaterialTheme.colorScheme.onSurfaceVariant
    else if (item.isPositive) financeColors.income else financeColors.expense

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, financeColors.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(if (item.isPositive) financeColors.incomeContainer else financeColors.expenseContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (item.isPositive) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                    contentDescription = null,
                    tint = amountColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.subtitle} • ${Formatters.formatDate(item.timestampMillis, strings.language)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = (if (item.isPositive) "+" else "-") + Formatters.formatMoney(item.amount, currency, strings.language),
                    style = FinancialAmountTextStyle.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize),
                    color = amountColor
                )
                Text(
                    text = item.statusBadge,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
