package com.example.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ReportType(val title: String, val subtitle: String) {
    DAILY_ACTIVITY("Daily Activity Report", "Working hours, visits, stops & distance per employee"),
    WEEKLY_PERFORMANCE("Weekly Performance Report", "Productivity ratio, visit efficiency & score trends"),
    MONTHLY_EMPLOYEE("Monthly Employee Report", "Consolidated attendance days, mileage & KPI summary"),
    ATTENDANCE("Attendance Report", "Duty start/end, late arrivals, early departures & breaks"),
    ROUTE_HISTORY("Route History Report", "Start/destination, KM travelled, travel time & deviations"),
    TRAVEL_EXPENSE("Travel Expense Report", "Verified GPS distance mileage & reimbursement breakdown"),
    STOP_DURATION("Stop Duration Report", "All stationary stops, waiting durations & unplanned flags")
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String) {
    PDF("PDF", "pdf", "application/pdf"),
    EXCEL("Excel", "xls", "application/vnd.ms-excel"),
    CSV("CSV", "csv", "text/csv")
}

data class ReportTableData(
    val title: String,
    val orgName: String,
    val summaryMetrics: List<Pair<String, String>>,
    val headers: List<String>,
    val rows: List<List<String>>
)

object ReportExporter {

    fun exportAndShare(
        context: Context,
        report: ReportTableData,
        format: ExportFormat
    ): Result<File> {
        return try {
            val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val slug = report.title.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_")
            val file = File(reportsDir, "${slug}_$stamp.${format.extension}")

            when (format) {
                ExportFormat.CSV -> writeCsv(file, report)
                ExportFormat.EXCEL -> writeExcelXml(file, report)
                ExportFormat.PDF -> writePdf(file, report)
            }

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                file
            )
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = format.mimeType
                putExtra(Intent.EXTRA_SUBJECT, "${report.orgName} — ${report.title}")
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Export ${report.title} (${format.label})").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n')
        val escaped = value.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    private fun writeCsv(file: File, report: ReportTableData) {
        val sb = StringBuilder()
        sb.appendLine(escapeCsv("${report.orgName} - ${report.title}"))
        sb.appendLine(escapeCsv("Generated: ${SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())}"))
        sb.appendLine()
        sb.appendLine(report.headers.joinToString(",") { escapeCsv(it) })
        report.rows.forEach { row ->
            sb.appendLine(row.joinToString(",") { escapeCsv(it) })
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
    }

    private fun escapeXml(value: String): String =
        value.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private fun writeExcelXml(file: File, report: ReportTableData) {
        val sb = StringBuilder()
        sb.appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        sb.appendLine("""<?mso-application progid="Excel.Sheet"?>""")
        sb.appendLine("""<Workbook xmlns="urn:schemas-microsoft-com:office:spreadsheet" xmlns:ss="urn:schemas-microsoft-com:office:spreadsheet">""")
        sb.appendLine("""  <Worksheet ss:Name="FieldPulse Report">""")
        sb.appendLine("""    <Table>""")
        sb.appendLine("""      <Row><Cell><Data ss:Type="String">${escapeXml(report.orgName)} - ${escapeXml(report.title)}</Data></Cell></Row>""")
        sb.appendLine("""      <Row>${report.headers.joinToString("") { "<Cell><Data ss:Type=\"String\">${escapeXml(it)}</Data></Cell>" }}</Row>""")
        report.rows.forEach { row ->
            sb.appendLine("""      <Row>${row.joinToString("") { "<Cell><Data ss:Type=\"String\">${escapeXml(it)}</Data></Cell>" }}</Row>""")
        }
        sb.appendLine("""    </Table>""")
        sb.appendLine("""  </Worksheet>""")
        sb.appendLine("""</Workbook>""")
        file.writeText(sb.toString(), Charsets.UTF_8)
    }

    private fun writePdf(file: File, report: ReportTableData) {
        val document = PdfDocument()
        val pageWidth = 842 // A4 Landscape for clean enterprise tables
        val pageHeight = 595
        val margin = 36f

        val headerBgPaint = Paint().apply { color = Color.rgb(15, 36, 71) }
        val tableHeaderPaint = Paint().apply { color = Color.rgb(241, 245, 249) }
        val zebraPaint = Paint().apply { color = Color.rgb(248, 250, 252) }
        val linePaint = Paint().apply {
            color = Color.rgb(226, 232, 240)
            strokeWidth = 1f
        }
        val titlePaint = Paint().apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.rgb(191, 219, 254)
            textSize = 11f
            isAntiAlias = true
        }
        val colHeaderText = Paint().apply {
            color = Color.rgb(15, 36, 71)
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyText = Paint().apply {
            color = Color.rgb(30, 41, 59)
            textSize = 9.5f
            isAntiAlias = true
        }

        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        // Top Navy Banner
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 74f, headerBgPaint)
        canvas.drawText(report.title, margin, 34f, titlePaint)
        val genTime = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US).format(Date())
        canvas.drawText("${report.orgName}  •  Generated $genTime", margin, 54f, subtitlePaint)

        // Summary KPI strip
        var y = 98f
        if (report.summaryMetrics.isNotEmpty()) {
            val kpiWidth = (pageWidth - margin * 2) / report.summaryMetrics.size.coerceAtLeast(1)
            report.summaryMetrics.forEachIndexed { idx, (label, value) ->
                val x = margin + idx * kpiWidth
                canvas.drawText(label.uppercase(Locale.US), x, y, colHeaderText)
                canvas.drawText(value, x, y + 16f, bodyText.apply { textSize = 13f; typeface = Typeface.DEFAULT_BOLD })
                bodyText.textSize = 9.5f
                bodyText.typeface = Typeface.DEFAULT
            }
            y += 34f
        }

        // Table Header
        val colCount = report.headers.size.coerceAtLeast(1)
        val colWidth = (pageWidth - margin * 2) / colCount
        canvas.drawRect(margin, y, pageWidth - margin, y + 24f, tableHeaderPaint)
        report.headers.forEachIndexed { idx, header ->
            canvas.drawText(header.take(18), margin + idx * colWidth + 6f, y + 16f, colHeaderText)
        }
        y += 24f

        // Table Rows
        val maxRows = 18
        report.rows.take(maxRows).forEachIndexed { rowIdx, row ->
            if (rowIdx % 2 == 1) {
                canvas.drawRect(margin, y, pageWidth - margin, y + 22f, zebraPaint)
            }
            row.forEachIndexed { colIdx, cell ->
                canvas.drawText(cell.take(22), margin + colIdx * colWidth + 6f, y + 15f, bodyText)
            }
            canvas.drawLine(margin, y + 22f, pageWidth - margin, y + 22f, linePaint)
            y += 22f
        }

        if (report.rows.isEmpty()) {
            canvas.drawText("No records available for the selected report period.", margin + 6f, y + 20f, bodyText)
        }

        document.finishPage(page)
        FileOutputStream(file).use { out -> document.writeTo(out) }
        document.close()
    }
}
