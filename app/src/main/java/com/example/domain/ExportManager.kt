package com.example.domain

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.localization.AppLanguage
import com.example.localization.Formatters
import java.io.File
import java.io.FileOutputStream

data class ReceiptPdfData(
    val shopName: String,
    val shopPhone: String,
    val shopAddress: String,
    val transactionNumber: String,
    val dateMillis: Long,
    val customerName: String,
    val itemsLines: List<String>,
    val subtotal: Double,
    val discount: Double,
    val additionalCharge: Double,
    val totalAmount: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val paymentMethod: String,
    val status: String,
    val currencyCode: String,
    val language: AppLanguage
)

data class BusinessReportPdfData(
    val shopName: String,
    val periodLabel: String,
    val generatedMillis: Long,
    val pnl: ProfitAndLossSummary,
    val totalReceivable: Double,
    val totalPayable: Double,
    val stockValuation: Double,
    val cashBalance: Double,
    val salesCount: Int,
    val expensesCount: Int,
    val currencyCode: String,
    val language: AppLanguage
)

data class PartyStatementLine(
    val dateMillis: Long,
    val description: String,
    val debit: Double,
    val credit: Double
)

data class PartyStatementPdfData(
    val shopName: String,
    val shopPhone: String,
    val partyRole: String, // "Customer" or "Supplier"
    val partyName: String,
    val partyPhone: String,
    val partyAddress: String,
    val openingBalance: Double,
    val totalBilled: Double,
    val totalPaid: Double,
    val currentBalance: Double,
    val lines: List<PartyStatementLine>,
    val currencyCode: String
)

object ExportManager {

    fun generateAndShareReceiptPdf(context: Context, data: ReceiptPdfData): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "Receipt_${data.transactionNumber}.pdf")

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(420, 620, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val headerPaint = Paint().apply {
            color = Color.parseColor("#064E3B")
            style = Paint.Style.FILL
        }
        canvas.drawRect(0f, 0f, 420f, 92f, headerPaint)

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subPaint = Paint().apply {
            color = Color.parseColor("#D4AF63")
            textSize = 11f
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1F2937")
            textSize = 11.5f
            isAntiAlias = true
        }
        val boldPaint = Paint().apply {
            color = Color.parseColor("#064E3B")
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D1D5DB")
            strokeWidth = 1f
        }

        canvas.drawText(data.shopName, 24f, 36f, titlePaint)
        canvas.drawText("SmartKhata Official Receipt", 24f, 56f, subPaint)
        if (data.shopPhone.isNotBlank() || data.shopAddress.isNotBlank()) {
            val contact = listOf(data.shopPhone, data.shopAddress).filter { it.isNotBlank() }.joinToString(" | ")
            val whiteSmall = Paint(bodyPaint).apply { color = Color.parseColor("#E5E7EB"); textSize = 10f }
            canvas.drawText(contact.take(58), 24f, 76f, whiteSmall)
        }

        var y = 118f
        canvas.drawText("Invoice: ${data.transactionNumber}", 24f, y, boldPaint)
        canvas.drawText("Status: ${data.status}", 290f, y, bodyPaint)
        y += 20f
        canvas.drawText("Date: ${Formatters.formatDateTime(data.dateMillis, AppLanguage.ENGLISH)}", 24f, y, bodyPaint)
        y += 18f
        canvas.drawText("Customer: ${data.customerName}", 24f, y, bodyPaint)
        y += 18f
        canvas.drawText("Payment: ${data.paymentMethod}", 24f, y, bodyPaint)
        y += 14f
        canvas.drawLine(24f, y, 396f, y, linePaint)
        y += 20f

        canvas.drawText("Items", 24f, y, boldPaint)
        y += 18f
        for (line in data.itemsLines.take(14)) {
            canvas.drawText(line.take(58), 24f, y, bodyPaint)
            y += 16f
        }

        y += 8f
        canvas.drawLine(24f, y, 396f, y, linePaint)
        y += 20f

        fun drawRow(label: String, value: Double, isBold: Boolean = false) {
            val paint = if (isBold) boldPaint else bodyPaint
            canvas.drawText(label, 24f, y, paint)
            val valStr = Formatters.formatMoney(value, data.currencyCode, AppLanguage.ENGLISH)
            val w = paint.measureText(valStr)
            canvas.drawText(valStr, 396f - w, y, paint)
            y += 20f
        }

        drawRow("Subtotal", data.subtotal)
        if (data.discount > 0.0) drawRow("Discount", -data.discount)
        if (data.additionalCharge > 0.0) drawRow("Additional Charge", data.additionalCharge)
        drawRow("Grand Total", data.totalAmount, isBold = true)
        drawRow("Paid Amount", data.paidAmount)
        drawRow("Due Amount", data.dueAmount, isBold = data.dueAmount > 0.0)

        y += 20f
        val footerPaint = Paint(bodyPaint).apply { color = Color.GRAY; textSize = 9.5f }
        canvas.drawText("Generated by SmartKhata — Smart Business. Simple Hisab.", 24f, 595f, footerPaint)

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()

        shareFile(context, file, "application/pdf", "Share Receipt ${data.transactionNumber}")
        file
    }

    fun generateAndShareReportPdf(context: Context, data: BusinessReportPdfData): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "SmartKhata_Report_${System.currentTimeMillis()}.pdf")

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val headerPaint = Paint().apply { color = Color.parseColor("#064E3B") }
        canvas.drawRect(0f, 0f, 595f, 108f, headerPaint)

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val goldPaint = Paint().apply {
            color = Color.parseColor("#D4AF63")
            textSize = 13f
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#064E3B")
            textSize = 15f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1F2937")
            textSize = 12.5f
            isAntiAlias = true
        }
        val linePaint = Paint().apply { color = Color.parseColor("#D1D5DB"); strokeWidth = 1f }

        canvas.drawText(data.shopName, 36f, 46f, titlePaint)
        canvas.drawText("Financial Report — ${data.periodLabel}", 36f, 72f, goldPaint)
        val dateText = "Generated: ${Formatters.formatDateTime(data.generatedMillis, AppLanguage.ENGLISH)}"
        canvas.drawText(dateText, 36f, 94f, Paint(bodyPaint).apply { color = Color.WHITE; textSize = 10.5f })

        var y = 148f
        fun drawLineItem(label: String, value: String, highlight: Boolean = false) {
            val paint = if (highlight) sectionPaint else bodyPaint
            canvas.drawText(label, 36f, y, paint)
            val w = paint.measureText(value)
            canvas.drawText(value, 559f - w, y, paint)
            y += 26f
        }

        fun money(v: Double) = Formatters.formatMoney(v, data.currencyCode, AppLanguage.ENGLISH)

        canvas.drawText("Profit & Loss Statement", 36f, y, sectionPaint)
        y += 12f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 24f

        drawLineItem("Net Sales (${data.salesCount} sales)", money(data.pnl.netSales))
        drawLineItem("Cost of Goods Sold (COGS)", money(data.pnl.totalCogs))
        drawLineItem("Gross Profit", money(data.pnl.grossProfit), highlight = true)
        drawLineItem("Operating Expenses (${data.expensesCount} entries)", money(data.pnl.operatingExpenses))
        canvas.drawLine(36f, y - 10f, 559f, y - 10f, linePaint)
        y += 8f
        drawLineItem("Net Profit", money(data.pnl.netProfit), highlight = true)
        drawLineItem("Net Profit Margin", "${data.pnl.netMarginPercent}%")

        y += 24f
        canvas.drawText("Balance & Inventory Position", 36f, y, sectionPaint)
        y += 12f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 24f

        drawLineItem("Total Cash / Bank / Mobile Balance", money(data.cashBalance), highlight = true)
        drawLineItem("Total Customer Receivable", money(data.totalReceivable))
        drawLineItem("Total Supplier Payable", money(data.totalPayable))
        drawLineItem("Inventory Stock Valuation (WAC)", money(data.stockValuation))

        canvas.drawText(
            "SmartKhata Small Business Accounting — Verified Local + Cloud Ledger",
            36f,
            810f,
            Paint(bodyPaint).apply { color = Color.GRAY; textSize = 10f }
        )

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()

        shareFile(context, file, "application/pdf", "Share Business Report PDF")
        file
    }

    fun generateAndSharePartyStatementPdf(context: Context, data: PartyStatementPdfData): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeName = data.partyName.replace(Regex("[^A-Za-z0-9]"), "_").take(24).ifBlank { "Party" }
        val file = File(dir, "Statement_${safeName}_${System.currentTimeMillis()}.pdf")

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        val headerPaint = Paint().apply { color = Color.parseColor("#064E3B") }
        canvas.drawRect(0f, 0f, 595f, 100f, headerPaint)

        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val goldPaint = Paint().apply {
            color = Color.parseColor("#D4AF63")
            textSize = 12.5f
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#064E3B")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1F2937")
            textSize = 11.5f
            isAntiAlias = true
        }
        val linePaint = Paint().apply { color = Color.parseColor("#D1D5DB"); strokeWidth = 1f }

        canvas.drawText(data.shopName, 36f, 42f, titlePaint)
        canvas.drawText("${data.partyRole} Ledger Statement", 36f, 66f, goldPaint)
        if (data.shopPhone.isNotBlank()) {
            canvas.drawText("Phone: ${data.shopPhone}", 36f, 86f, Paint(bodyPaint).apply { color = Color.WHITE; textSize = 10f })
        }

        fun money(v: Double) = Formatters.formatMoney(v, data.currencyCode, AppLanguage.ENGLISH)

        var y = 132f
        canvas.drawText("${data.partyRole}: ${data.partyName}", 36f, y, sectionPaint)
        y += 20f
        if (data.partyPhone.isNotBlank() || data.partyAddress.isNotBlank()) {
            val info = listOf(data.partyPhone, data.partyAddress).filter { it.isNotBlank() }.joinToString(" | ")
            canvas.drawText(info.take(75), 36f, y, bodyPaint)
            y += 18f
        }
        canvas.drawText("Generated: ${Formatters.formatDateTime(System.currentTimeMillis(), AppLanguage.ENGLISH)}", 36f, y, bodyPaint)
        y += 18f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 22f

        fun drawSummary(label: String, value: String, bold: Boolean = false) {
            val p = if (bold) sectionPaint else bodyPaint
            canvas.drawText(label, 36f, y, p)
            canvas.drawText(value, 559f - p.measureText(value), y, p)
            y += 20f
        }
        drawSummary("Opening Balance", money(data.openingBalance))
        drawSummary("Total Billed", money(data.totalBilled))
        drawSummary("Total Paid", money(data.totalPaid))
        drawSummary("Current Balance", money(data.currentBalance), bold = true)

        y += 12f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 22f
        canvas.drawText("Date", 36f, y, sectionPaint)
        canvas.drawText("Details", 125f, y, sectionPaint)
        canvas.drawText("Billed", 390f, y, sectionPaint)
        canvas.drawText("Paid", 495f, y, sectionPaint)
        y += 10f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 18f

        for (line in data.lines.take(24)) {
            if (y > 780f) break
            canvas.drawText(Formatters.formatDate(line.dateMillis, AppLanguage.ENGLISH), 36f, y, bodyPaint)
            canvas.drawText(line.description.take(36), 125f, y, bodyPaint)
            if (line.debit > 0.0) canvas.drawText(money(line.debit), 390f, y, bodyPaint)
            if (line.credit > 0.0) canvas.drawText(money(line.credit), 495f, y, bodyPaint)
            y += 18f
        }

        canvas.drawText(
            "SmartKhata — Official Account Statement",
            36f,
            812f,
            Paint(bodyPaint).apply { color = Color.GRAY; textSize = 10f }
        )

        pdf.finishPage(page)
        FileOutputStream(file).use { pdf.writeTo(it) }
        pdf.close()

        shareFile(context, file, "application/pdf", "Share ${data.partyName} Statement")
        file
    }

    fun generateAndShareCsv(context: Context, fileName: String, csvContent: String): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(csvContent, Charsets.UTF_8)
        shareFile(context, file, "text/csv", "Export CSV")
        file
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
