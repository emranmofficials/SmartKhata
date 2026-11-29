package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.BusinessReportPdfData
import com.example.domain.DateRangeFilter
import com.example.domain.ExportManager
import com.example.localization.Formatters
import com.example.localization.LocalAppStrings
import com.example.ui.theme.FinancialAmountTextStyle
import com.example.ui.theme.LocalFinanceColors
import com.example.ui.viewmodel.SmartKhataUiState

@Composable
fun ReportsScreen(
    uiState: SmartKhataUiState,
    onDateRangeChange: (DateRangeFilter) -> Unit,
    onBuildCsv: () -> String
) {
    val strings = LocalAppStrings.current
    val financeColors = LocalFinanceColors.current
    val context = LocalContext.current
    val currency = uiState.currencyCode
    val lang = strings.language

    val periodLabel = when (uiState.dateRange) {
        DateRangeFilter.TODAY -> strings.today
        DateRangeFilter.WEEKLY -> strings.weekly
        DateRangeFilter.MONTHLY -> strings.monthly
        DateRangeFilter.ALL -> strings.allTime
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        item {
            Spacer(Modifier.height(4.dp))
            DateRangeFilterRow(selected = uiState.dateRange, onSelect = onDateRangeChange)
        }

        // Export Action Row (PDF + CSV)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        ExportManager.generateAndShareReportPdf(
                            context = context,
                            data = BusinessReportPdfData(
                                shopName = uiState.shop?.name ?: "SmartKhata",
                                periodLabel = periodLabel,
                                generatedMillis = System.currentTimeMillis(),
                                pnl = uiState.pnl,
                                totalReceivable = uiState.totalCustomerReceivable,
                                totalPayable = uiState.totalSupplierPayable,
                                stockValuation = uiState.totalStockValuation,
                                cashBalance = uiState.cashBreakdown.totalBalance,
                                salesCount = uiState.filteredSales.count { it.status == "COMPLETED" },
                                expensesCount = uiState.filteredExpenses.size,
                                currencyCode = currency,
                                language = lang
                            )
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_pdf_report_button")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.exportPdfReport)
                }
                OutlinedButton(
                    onClick = {
                        ExportManager.generateAndShareCsv(
                            context = context,
                            fileName = "SmartKhata_Export_${System.currentTimeMillis()}.csv",
                            csvContent = onBuildCsv()
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("export_csv_report_button")
                ) {
                    Icon(Icons.Filled.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(strings.exportCsvReport)
                }
            }
        }

        // Profit & Loss Statement Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.profitAndLoss, style = MaterialTheme.typography.titleLarge)
                    HorizontalDivider()
                    ReportMetricRow(strings.netSales, Formatters.formatMoney(uiState.pnl.netSales, currency, lang), financeColors.income)
                    ReportMetricRow(strings.cogsLabel, "-${Formatters.formatMoney(uiState.pnl.totalCogs, currency, lang)}", MaterialTheme.colorScheme.onSurfaceVariant)
                    HorizontalDivider()
                    ReportMetricRow(strings.grossProfit, Formatters.formatMoney(uiState.pnl.grossProfit, currency, lang), MaterialTheme.colorScheme.primary, bold = true)
                    ReportMetricRow(strings.operatingExpenses, "-${Formatters.formatMoney(uiState.pnl.operatingExpenses, currency, lang)}", financeColors.expense)
                    HorizontalDivider()
                    val netColor = if (uiState.pnl.netProfit >= 0) financeColors.income else financeColors.expense
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(strings.netProfit, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "${strings.profitMargin}: ${Formatters.formatNumber(uiState.pnl.netMarginPercent, lang)}%",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            Formatters.formatMoney(uiState.pnl.netProfit, currency, lang),
                            style = FinancialAmountTextStyle,
                            color = netColor
                        )
                    }
                }
            }
        }

        // Chart Card
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(strings.salesVsExpenses, style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(12.dp))
                    SalesVsExpensesBarChart(points = uiState.chartPoints, currencyCode = currency)
                }
            }
        }

        // Balance & Inventory Position
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${strings.stockValuation} & ${strings.navLedger}", style = MaterialTheme.typography.titleMedium)
                    HorizontalDivider()
                    ReportMetricRow(strings.cashBalance, Formatters.formatMoney(uiState.cashBreakdown.totalBalance, currency, lang), MaterialTheme.colorScheme.primary, bold = true)
                    ReportMetricRow(strings.customerReceivable, Formatters.formatMoney(uiState.totalCustomerReceivable, currency, lang), financeColors.due)
                    ReportMetricRow(strings.supplierPayable, Formatters.formatMoney(uiState.totalSupplierPayable, currency, lang), financeColors.info)
                    ReportMetricRow(strings.stockValuation, Formatters.formatMoney(uiState.totalStockValuation, currency, lang), financeColors.gold)
                }
            }
        }

        // Top Selling Products
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.topSellingProducts, style = MaterialTheme.typography.titleMedium)
                    HorizontalDivider()
                    if (uiState.topSellingProducts.isEmpty()) {
                        Text(strings.noTransactionsYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        uiState.topSellingProducts.forEachIndexed { index, stat ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "${index + 1}. ${stat.productName} (${Formatters.formatNumber(stat.unitsSold, lang)})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    Formatters.formatMoney(stat.revenue, currency, lang),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = financeColors.income
                                )
                            }
                        }
                    }
                }
            }
        }

        // Expense Breakdown by Category
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(strings.expenseBreakdown, style = MaterialTheme.typography.titleMedium)
                    HorizontalDivider()
                    if (uiState.expenseBreakdown.isEmpty()) {
                        Text(strings.noTransactionsYet, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        uiState.expenseBreakdown.forEach { stat ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(stat.category, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "${Formatters.formatMoney(stat.amount, currency, lang)} (${Formatters.formatNumber((stat.sharePercent * 100f).toDouble(), lang)}%)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = financeColors.expense
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { stat.sharePercent },
                                    color = financeColors.expense,
                                    trackColor = financeColors.expenseContainer,
                                    modifier = Modifier.fillMaxWidth().height(6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Due Customers & Payable Suppliers
        item {
            val dueCustomers = uiState.customers.filter { it.currentDue > 0.004 }.sortedByDescending { it.currentDue }.take(5)
            val payableSuppliers = uiState.suppliers.filter { it.currentPayable > 0.004 }.sortedByDescending { it.currentPayable }.take(5)
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, financeColors.cardBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${strings.dueCustomers} & ${strings.payableSuppliers}", style = MaterialTheme.typography.titleMedium)
                    HorizontalDivider()
                    if (dueCustomers.isEmpty() && payableSuppliers.isEmpty()) {
                        Text(strings.noDuesPending, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        if (dueCustomers.isNotEmpty()) {
                            Text(strings.dueCustomers, style = MaterialTheme.typography.labelLarge, color = financeColors.due)
                            dueCustomers.forEach { c ->
                                ReportMetricRow(c.name, Formatters.formatMoney(c.currentDue, currency, lang), financeColors.due)
                            }
                        }
                        if (payableSuppliers.isNotEmpty()) {
                            if (dueCustomers.isNotEmpty()) HorizontalDivider()
                            Text(strings.payableSuppliers, style = MaterialTheme.typography.labelLarge, color = financeColors.info)
                            payableSuppliers.forEach { s ->
                                ReportMetricRow(s.name, Formatters.formatMoney(s.currentPayable, currency, lang), financeColors.info)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportMetricRow(
    label: String,
    value: String,
    valueColor: Color,
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (bold) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = value,
            style = if (bold) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}
