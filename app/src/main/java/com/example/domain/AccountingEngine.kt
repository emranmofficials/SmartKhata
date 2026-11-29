package com.example.domain

import java.util.Calendar
import kotlin.math.max
import kotlin.math.round

enum class DateRangeFilter {
    TODAY, WEEKLY, MONTHLY, ALL
}

data class SaleCartLine(
    val productId: String,
    val productName: String,
    val unit: String,
    val quantity: Double,
    val unitSellingPrice: Double,
    val unitPurchaseCost: Double,
    val availableStock: Double
) {
    val lineTotal: Double get() = AccountingEngine.roundMoney(quantity * unitSellingPrice)
    val lineCogs: Double get() = AccountingEngine.roundMoney(quantity * unitPurchaseCost)
}

data class SaleCalculationResult(
    val subtotal: Double,
    val discount: Double,
    val additionalCharge: Double,
    val totalAmount: Double,
    val totalCogs: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val customerBalanceDelta: Double
)

data class ProfitAndLossSummary(
    val netSales: Double,
    val totalCogs: Double,
    val grossProfit: Double,
    val operatingExpenses: Double,
    val netProfit: Double,
    val netMarginPercent: Double
)

data class CashAccountBreakdown(
    val cashBalance: Double,
    val bankBalance: Double,
    val mobileBalance: Double
) {
    val totalBalance: Double get() = AccountingEngine.roundMoney(cashBalance + bankBalance + mobileBalance)
}

/**
 * Pure, deterministic Accounting Transaction Engine implementing all SmartKhata financial rules:
 * - Weighted Average Cost (WAC)
 * - Negative stock prevention
 * - Partial & advance payment calculations
 * - Strict separation of Opening Balance & Owner Capital/Withdrawals from P&L
 * - Gross Profit = Net Sales - COGS; Net Profit = Gross Profit - Operating Expenses
 */
object AccountingEngine {

    fun roundMoney(value: Double): Double = round(value * 100.0) / 100.0

    /**
     * Weighted Average Cost calculation on purchase.
     */
    fun calculateWeightedAverageCost(
        currentStock: Double,
        currentAvgCost: Double,
        purchasedQty: Double,
        purchaseUnitCost: Double
    ): Double {
        require(purchasedQty > 0.0) { "Purchased quantity must be positive" }
        require(purchaseUnitCost >= 0.0) { "Purchase unit cost cannot be negative" }
        val safeStock = max(0.0, currentStock)
        val totalUnits = safeStock + purchasedQty
        if (totalUnits <= 0.0) return roundMoney(purchaseUnitCost)
        val totalValue = (safeStock * currentAvgCost) + (purchasedQty * purchaseUnitCost)
        return roundMoney(totalValue / totalUnits)
    }

    /**
     * Validates that no item in the cart exceeds available stock (prevents negative stock).
     */
    fun validateStockForSale(lines: List<SaleCartLine>): Result<Unit> {
        if (lines.isEmpty()) {
            return Result.failure(IllegalArgumentException("Cart cannot be empty"))
        }
        val grouped = lines.groupBy { it.productId }
        for ((_, productLines) in grouped) {
            val requiredQty = productLines.sumOf { it.quantity }
            val available = productLines.first().availableStock
            if (requiredQty <= 0.0) {
                return Result.failure(IllegalArgumentException("Quantity must be greater than zero"))
            }
            if (requiredQty > available + 1e-6) {
                return Result.failure(
                    IllegalStateException(
                        "Insufficient stock for ${productLines.first().productName} (available: $available)"
                    )
                )
            }
        }
        return Result.success(Unit)
    }

    /**
     * Computes exact sale invoice totals, COGS, due amount, and customer ledger delta.
     * Note: If paidAmount > totalAmount for a tracked customer, dueAmount = 0 and customerBalanceDelta is negative (advance).
     */
    fun calculateSale(
        lines: List<SaleCartLine>,
        discount: Double = 0.0,
        additionalCharge: Double = 0.0,
        paidAmount: Double = 0.0,
        hasTrackedCustomer: Boolean = false
    ): SaleCalculationResult {
        require(discount >= 0.0) { "Discount cannot be negative" }
        require(additionalCharge >= 0.0) { "Additional charge cannot be negative" }
        require(paidAmount >= 0.0) { "Paid amount cannot be negative" }

        val subtotal = roundMoney(lines.sumOf { it.quantity * it.unitSellingPrice })
        val totalCogs = roundMoney(lines.sumOf { it.quantity * it.unitPurchaseCost })
        val effectiveDiscount = discount.coerceAtMost(subtotal)
        val totalAmount = roundMoney((subtotal - effectiveDiscount + additionalCharge).coerceAtLeast(0.0))
        val effectivePaid = if (hasTrackedCustomer) roundMoney(paidAmount) else roundMoney(paidAmount.coerceAtMost(totalAmount))
        val dueAmount = roundMoney((totalAmount - effectivePaid).coerceAtLeast(0.0))
        val customerDelta = roundMoney(totalAmount - effectivePaid)

        return SaleCalculationResult(
            subtotal = subtotal,
            discount = roundMoney(effectiveDiscount),
            additionalCharge = roundMoney(additionalCharge),
            totalAmount = totalAmount,
            totalCogs = totalCogs,
            paidAmount = effectivePaid,
            dueAmount = dueAmount,
            customerBalanceDelta = customerDelta
        )
    }

    /**
     * Computes Gross Profit, Net Profit, and Net Profit Margin %.
     * Excludes cancelled sales, opening balances, and owner capital/withdrawals.
     */
    fun calculateProfitAndLoss(
        completedSalesNetTotals: List<Double>,
        completedSalesCogs: List<Double>,
        operatingExpenses: List<Double>
    ): ProfitAndLossSummary {
        val netSales = roundMoney(completedSalesNetTotals.sum())
        val totalCogs = roundMoney(completedSalesCogs.sum())
        val grossProfit = roundMoney(netSales - totalCogs)
        val totalExpenses = roundMoney(operatingExpenses.sum())
        val netProfit = roundMoney(grossProfit - totalExpenses)
        val margin = if (netSales > 0.0) roundMoney((netProfit / netSales) * 100.0) else 0.0
        return ProfitAndLossSummary(
            netSales = netSales,
            totalCogs = totalCogs,
            grossProfit = grossProfit,
            operatingExpenses = totalExpenses,
            netProfit = netProfit,
            netMarginPercent = margin
        )
    }

    /**
     * Converts unit quantity into base sub-units where defined (e.g., 1 Dozen = 12 Pieces).
     */
    fun convertUnit(quantity: Double, fromUnit: String, toUnit: String): Double {
        if (fromUnit.equals(toUnit, ignoreCase = true)) return quantity
        return when (fromUnit.lowercase() to toUnit.lowercase()) {
            "dozen" to "piece" -> quantity * 12.0
            "piece" to "dozen" -> quantity / 12.0
            "kilogram" to "gram" -> quantity * 1000.0
            "gram" to "kilogram" -> quantity / 1000.0
            "liter" to "milliliter" -> quantity * 1000.0
            "milliliter" to "liter" -> quantity / 1000.0
            else -> quantity
        }
    }

    fun startMillisForRange(range: DateRangeFilter, nowMillis: Long = System.currentTimeMillis()): Long {
        if (range == DateRangeFilter.ALL) return 0L
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        when (range) {
            DateRangeFilter.TODAY -> Unit
            DateRangeFilter.WEEKLY -> cal.add(Calendar.DAY_OF_YEAR, -6)
            DateRangeFilter.MONTHLY -> cal.set(Calendar.DAY_OF_MONTH, 1)
            DateRangeFilter.ALL -> return 0L
        }
        return cal.timeInMillis
    }
}
