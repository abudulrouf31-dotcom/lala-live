package com.example.data.agent

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Generates real PDF (via Android PdfDocument) and Excel-compatible CSV spreadsheets
 * inside app-scoped cache storage and shares them via FileProvider (zero storage permissions required).
 */
object AgentReportExporter {

    private fun fmt(v: Long): String = NumberFormat.getNumberInstance(Locale.US).format(v)

    fun exportCsvAndShare(
        context: Context,
        agencyName: String,
        report: FinancialReportSummary
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeName = agencyName.replace(Regex("[^A-Za-z0-9]"), "_").take(24).ifBlank { "Agency" }
        val file = File(dir, "LALA_LIVE_${safeName}_Report_$stamp.csv")
        val csv = "\uFEFF" + AgentV2IntelligenceEngine.generateCsvReport(agencyName, report)
        file.writeText(csv, Charsets.UTF_8)
        shareFile(context, file, "text/csv", "LALA LIVE Financial Report (Excel/CSV)")
        file
    }

    fun exportPdfAndShare(
        context: Context,
        agencyName: String,
        report: FinancialReportSummary
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeName = agencyName.replace(Regex("[^A-Za-z0-9]"), "_").take(24).ifBlank { "Agency" }
        val file = File(dir, "LALA_LIVE_${safeName}_Statement_$stamp.pdf")

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(31, 41, 79)
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(92, 102, 128)
            textSize = 10.5f
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.rgb(79, 98, 255)
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(25, 30, 48)
            textSize = 9.5f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(220, 226, 240)
            strokeWidth = 1f
        }

        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm 'UTC'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }

        var y = 44f
        canvas.drawText("LALA LIVE — AGENT FINANCIAL STATEMENT", 36f, y, titlePaint)
        y += 18f
        canvas.drawText(
            "Agency: $agencyName  |  Generated: ${sdf.format(Date())}",
            36f,
            y,
            subtitlePaint
        )
        y += 14f
        canvas.drawText(
            "Range: ${sdf.format(Date(report.startMillis))} to ${sdf.format(Date(report.endMillis))}",
            36f,
            y,
            subtitlePaint
        )
        y += 12f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 22f

        canvas.drawText("EARNINGS & WALLET SUMMARY", 36f, y, headerPaint)
        y += 18f

        val metrics = listOf(
            "Daily Earnings: ${fmt(report.dailyEarningsCoins)} coins" to "Weekly Earnings: ${fmt(report.weeklyEarningsCoins)} coins",
            "Monthly Earnings: ${fmt(report.monthlyEarningsCoins)} coins" to "Lifetime Earnings: ${fmt(report.lifetimeEarningsCoins)} coins",
            "Parent Comm: ${fmt(report.parentAgencyCommissionCoins)} coins" to "Child Comm: ${fmt(report.childAgencyCommissionCoins)} coins",
            "Commission Diff: ${fmt(report.commissionDifferenceCoins)} coins" to "Available Wallet: ${fmt(report.availableWalletCoins)} coins",
            "Pending Comm: ${fmt(report.pendingCommissionCoins)} coins" to "Paid / Withdrawn: ${fmt(report.withdrawnCoins)} coins"
        )
        metrics.forEach { (left, right) ->
            canvas.drawText(left, 36f, y, bodyPaint)
            canvas.drawText(right, 305f, y, bodyPaint)
            y += 16f
        }

        y += 8f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 20f

        canvas.drawText("TRANSACTION LEDGER (${report.transactions.size} RECORDS)", 36f, y, headerPaint)
        y += 16f
        canvas.drawText("Tx ID", 36f, y, subtitlePaint)
        canvas.drawText("Agency / Host", 130f, y, subtitlePaint)
        canvas.drawText("Gross", 275f, y, subtitlePaint)
        canvas.drawText("P% / C% / Diff%", 340f, y, subtitlePaint)
        canvas.drawText("Comm", 445f, y, subtitlePaint)
        canvas.drawText("Status", 510f, y, subtitlePaint)
        y += 6f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 14f

        report.transactions.take(32).forEach { row ->
            if (y > 800f) return@forEach
            canvas.drawText(row.transactionId.take(14), 36f, y, bodyPaint)
            canvas.drawText("${row.sourceAgencyName.take(12)} / ${row.hostName.take(10)}", 130f, y, bodyPaint)
            canvas.drawText(fmt(row.grossEligibleAmount), 275f, y, bodyPaint)
            canvas.drawText("${row.parentCommissionPercent}% / ${row.childCommissionPercent}% / ${row.agentCommissionPercent}%", 340f, y, bodyPaint)
            canvas.drawText("+${fmt(row.commissionAmount)}", 445f, y, bodyPaint)
            canvas.drawText(row.settlementStatus.uppercase(Locale.US), 510f, y, bodyPaint)
            y += 15f
        }

        doc.finishPage(page)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()

        shareFile(context, file, "application/pdf", "LALA LIVE Financial Statement (PDF)")
        file
    }

    fun exportMonthlyAgencyReportCsv(
        context: Context,
        monthKey: String,
        statements: List<com.example.data.commission.AgencyCommissionStatement>
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeMonth = monthKey.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "All" }
        val file = File(dir, "LALA_LIVE_Agency_Commission_${safeMonth}_$stamp.csv")
        val csv = "\uFEFF" + com.example.data.commission.MonthlyCommissionEngine.generateAgencyMonthlyReportCsv(statements)
        file.writeText(csv, Charsets.UTF_8)
        shareFile(context, file, "text/csv", "LALA LIVE Agency Monthly Commission Report (CSV)")
        file
    }

    fun exportMonthlyAgencyReportPdf(
        context: Context,
        monthKey: String,
        statements: List<com.example.data.commission.AgencyCommissionStatement>
    ): Result<File> = runCatching {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val safeMonth = monthKey.replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "All" }
        val file = File(dir, "LALA_LIVE_Agency_Commission_${safeMonth}_$stamp.pdf")

        val doc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(20, 26, 46)
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(92, 102, 128)
            textSize = 10f
            isAntiAlias = true
        }
        val headerPaint = Paint().apply {
            color = Color.rgb(79, 98, 255)
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.rgb(25, 30, 48)
            textSize = 9f
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.rgb(220, 226, 240)
            strokeWidth = 1f
        }

        val totalEligible = statements.sumOf { it.totalEligibleCoins }
        val totalGross = statements.sumOf { it.grossCommission }
        val totalNet = statements.sumOf { it.netCommission }
        val totalPaid = statements.sumOf { it.paidAmount }
        val totalPending = statements.sumOf { it.pendingAmount }

        var y = 42f
        canvas.drawText("LALA LIVE — AGENCY MONTHLY COMMISSION REPORT", 36f, y, titlePaint)
        y += 18f
        canvas.drawText("Period: $monthKey  |  Agencies: ${statements.size}", 36f, y, subtitlePaint)
        y += 12f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 20f

        canvas.drawText("FINANCIAL TOTALS", 36f, y, headerPaint)
        y += 16f
        canvas.drawText("Total Eligible Host Coins: ${fmt(totalEligible)}", 36f, y, bodyPaint)
        canvas.drawText("Gross Commission: ${fmt(totalGross)}", 315f, y, bodyPaint)
        y += 15f
        canvas.drawText("Net Commission: ${fmt(totalNet)}", 36f, y, bodyPaint)
        canvas.drawText("Paid: ${fmt(totalPaid)}  |  Pending: ${fmt(totalPending)}", 315f, y, bodyPaint)
        y += 14f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 18f

        canvas.drawText("AGENCY STATEMENTS", 36f, y, headerPaint)
        y += 15f
        canvas.drawText("Agency", 36f, y, subtitlePaint)
        canvas.drawText("Hosts", 175f, y, subtitlePaint)
        canvas.drawText("Eligible Coins", 220f, y, subtitlePaint)
        canvas.drawText("Tier", 315f, y, subtitlePaint)
        canvas.drawText("Net Comm", 375f, y, subtitlePaint)
        canvas.drawText("Pending", 448f, y, subtitlePaint)
        canvas.drawText("Status", 512f, y, subtitlePaint)
        y += 6f
        canvas.drawLine(36f, y, 559f, y, linePaint)
        y += 14f

        statements.take(36).forEach { s ->
            if (y > 805f) return@forEach
            canvas.drawText(s.agencyName.take(20), 36f, y, bodyPaint)
            canvas.drawText("${s.activeHostCount}/${s.eligibleHostCount}", 175f, y, bodyPaint)
            canvas.drawText(fmt(s.totalEligibleCoins), 220f, y, bodyPaint)
            canvas.drawText("${s.commissionRatePercent}%", 315f, y, bodyPaint)
            canvas.drawText(fmt(s.netCommission), 375f, y, bodyPaint)
            canvas.drawText(fmt(s.pendingAmount), 448f, y, bodyPaint)
            canvas.drawText(s.status.uppercase(Locale.US), 512f, y, bodyPaint)
            y += 15f
        }

        doc.finishPage(page)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()

        shareFile(context, file, "application/pdf", "LALA LIVE Agency Monthly Commission Report (PDF)")
        file
    }

    private fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        runCatching {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, chooserTitle)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }
}
