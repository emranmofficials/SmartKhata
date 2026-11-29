package com.example

import com.example.domain.AccountingEngine
import com.example.domain.SaleCartLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountingEngineTest {

    @Test
    fun `weighted average cost updates accurately across multiple purchases`() {
        // Initial stock: 10 units @ 50.00 = 500.00
        // Purchase: 20 units @ 65.00 = 1300.00 -> Total 30 units = 1800.00 -> WAC = 60.00
        val wac1 = AccountingEngine.calculateWeightedAverageCost(
            currentStock = 10.0,
            currentAvgCost = 50.0,
            purchasedQty = 20.0,
            purchaseUnitCost = 65.0
        )
        assertEquals(60.0, wac1, 0.001)

        // Second purchase: 10 units @ 80.00 = 800.00 -> Total 40 units = 2600.00 -> WAC = 65.00
        val wac2 = AccountingEngine.calculateWeightedAverageCost(
            currentStock = 30.0,
            currentAvgCost = wac1,
            purchasedQty = 10.0,
            purchaseUnitCost = 80.0
        )
        assertEquals(65.0, wac2, 0.001)
    }

    @Test
    fun `weighted average cost treats zero or negative stock cleanly`() {
        val wac = AccountingEngine.calculateWeightedAverageCost(
            currentStock = 0.0,
            currentAvgCost = 0.0,
            purchasedQty = 15.0,
            purchaseUnitCost = 42.5
        )
        assertEquals(42.5, wac, 0.001)
    }

    @Test
    fun `validateStockForSale prevents negative stock including duplicate product lines`() {
        val validCart = listOf(
            SaleCartLine("p1", "Miniket Rice", "Kilogram", 4.0, 75.0, 62.0, 10.0),
            SaleCartLine("p2", "Soybean Oil", "Liter", 2.0, 180.0, 160.0, 2.0)
        )
        assertTrue(AccountingEngine.validateStockForSale(validCart).isSuccess)

        val oversoldCart = listOf(
            SaleCartLine("p1", "Miniket Rice", "Kilogram", 6.0, 75.0, 62.0, 10.0),
            SaleCartLine("p1", "Miniket Rice", "Kilogram", 5.0, 75.0, 62.0, 10.0)
        )
        val result = AccountingEngine.validateStockForSale(oversoldCart)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("Insufficient stock") == true)
    }

    @Test
    fun `calculateSale handles discount, additional charge, and partial payment`() {
        val lines = listOf(
            SaleCartLine("p1", "Sugar", "Kilogram", 2.0, 140.0, 120.0, 20.0), // 280, COGS 240
            SaleCartLine("p2", "Salt", "Piece", 3.0, 40.0, 30.0, 50.0)        // 120, COGS 90
        )
        val calc = AccountingEngine.calculateSale(
            lines = lines,
            discount = 25.0,
            additionalCharge = 15.0,
            paidAmount = 250.0,
            hasTrackedCustomer = true
        )
        assertEquals(400.0, calc.subtotal, 0.001)
        assertEquals(25.0, calc.discount, 0.001)
        assertEquals(15.0, calc.additionalCharge, 0.001)
        assertEquals(390.0, calc.totalAmount, 0.001)
        assertEquals(330.0, calc.totalCogs, 0.001)
        assertEquals(250.0, calc.paidAmount, 0.001)
        assertEquals(140.0, calc.dueAmount, 0.001)
        assertEquals(140.0, calc.customerBalanceDelta, 0.001)
    }

    @Test
    fun `calculateSale handles overpayment as negative customer balance delta for tracked customer`() {
        val lines = listOf(
            SaleCartLine("p1", "Tea", "Piece", 1.0, 200.0, 150.0, 10.0)
        )
        val calc = AccountingEngine.calculateSale(
            lines = lines,
            paidAmount = 250.0,
            hasTrackedCustomer = true
        )
        assertEquals(200.0, calc.totalAmount, 0.001)
        assertEquals(250.0, calc.paidAmount, 0.001)
        assertEquals(0.0, calc.dueAmount, 0.001)
        assertEquals(-50.0, calc.customerBalanceDelta, 0.001)
    }

    @Test
    fun `calculateProfitAndLoss computes gross profit, net profit, and margin accurately`() {
        val pnl = AccountingEngine.calculateProfitAndLoss(
            completedSalesNetTotals = listOf(5000.0, 3000.0, 2000.0), // 10,000
            completedSalesCogs = listOf(3500.0, 2100.0, 1400.0),      // 7,000
            operatingExpenses = listOf(600.0, 400.0)                  // 1,000
        )
        assertEquals(10000.0, pnl.netSales, 0.001)
        assertEquals(7000.0, pnl.totalCogs, 0.001)
        assertEquals(3000.0, pnl.grossProfit, 0.001)
        assertEquals(1000.0, pnl.operatingExpenses, 0.001)
        assertEquals(2000.0, pnl.netProfit, 0.001)
        assertEquals(20.0, pnl.netMarginPercent, 0.001)
    }

    @Test
    fun `unit conversions handle dozen, kilogram, and liter pairs`() {
        assertEquals(24.0, AccountingEngine.convertUnit(2.0, "Dozen", "Piece"), 0.001)
        assertEquals(1.5, AccountingEngine.convertUnit(18.0, "Piece", "Dozen"), 0.001)
        assertEquals(2500.0, AccountingEngine.convertUnit(2.5, "Kilogram", "Gram"), 0.001)
        assertEquals(0.5, AccountingEngine.convertUnit(500.0, "Milliliter", "Liter"), 0.001)
    }
}
