package com.pocketledger.app.util

import android.content.Context
import android.net.Uri
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.pocketledger.app.data.TransactionWithCategory
import java.io.IOException

/**
 * Writes monthly reports as CSV or PDF to a user-chosen document URI
 * (Storage Access Framework), so no storage permissions are required.
 */
object ReportExporter {

    private const val PAGE_WIDTH = 595   // A4 @72dpi
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 40f

    fun exportCsv(
        context: Context,
        uri: Uri,
        monthLabel: String,
        rows: List<TransactionWithCategory>,
        income: Double,
        expense: Double
    ) {
        val sb = StringBuilder()
        sb.appendLine("PocketLedger Report,$monthLabel")
        sb.appendLine("Total Income,${"%.2f".format(income)}")
        sb.appendLine("Total Expense,${"%.2f".format(expense)}")
        sb.appendLine("Balance,${"%.2f".format(income - expense)}")
        sb.appendLine()
        sb.appendLine("Date,Type,Category,Amount,Note")
        rows.forEach { t ->
            val note = t.note.orEmpty().replace("\"", "\"\"")
            sb.appendLine(
                "\"${t.date}\",${t.type},\"${t.category_name}\"," +
                    "%.2f".format(t.amount) + ",\"$note\""
            )
        }
        writeText(context, uri, sb.toString())
    }

    fun exportPdf(
        context: Context,
        uri: Uri,
        monthLabel: String,
        rows: List<TransactionWithCategory>,
        income: Double,
        expense: Double
    ) {
        val document = PdfDocument()
        val titlePaint = Paint().apply {
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.parseColor("#1B5E20")
        }
        val subtitlePaint = Paint().apply {
            textSize = 12f
            color = Color.DKGRAY
        }
        val headerPaint = Paint().apply {
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            color = Color.BLACK
        }
        val cellPaint = Paint().apply {
            textSize = 11f
            color = Color.BLACK
        }
        val linePaint = Paint().apply {
            strokeWidth = 0.5f
            color = Color.LTGRAY
        }

        var pageNumber = 1
        var page = document.startPage(
            PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
        )
        var canvas = page.canvas
        var y = MARGIN + 16f

        canvas.drawText("PocketLedger — $monthLabel", MARGIN, y, titlePaint)
        y += 26f
        canvas.drawText(
            "Income: ${FormatUtils.peso(income)}   " +
                "Expense: ${FormatUtils.peso(expense)}   " +
                "Balance: ${FormatUtils.peso(income - expense)}",
            MARGIN, y, subtitlePaint
        )
        y += 24f

        // Column layout: Date(95) Type(55) Category(110) Amount(80) Note(rest)
        val colDate = MARGIN
        val colType = colDate + 95f
        val colCat = colType + 55f
        val colAmt = colCat + 110f
        val colNote = colAmt + 80f

        fun drawHeader() {
            canvas.drawText("Date", colDate, y, headerPaint)
            canvas.drawText("Type", colType, y, headerPaint)
            canvas.drawText("Category", colCat, y, headerPaint)
            canvas.drawText("Amount", colAmt, y, headerPaint)
            canvas.drawText("Note", colNote, y, headerPaint)
            y += 6f
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, linePaint)
            y += 16f
        }

        drawHeader()

        for (t in rows) {
            if (y > PAGE_HEIGHT - MARGIN - 20f) {
                document.finishPage(page)
                pageNumber++
                page = document.startPage(
                    PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber)
                        .create()
                )
                canvas = page.canvas
                y = MARGIN + 16f
                drawHeader()
            }
            val date = DateUtils.formatDisplayDate(t.date)
            val type = if (t.type == "INCOME") "Income" else "Expense"
            val amount = (if (t.type == "INCOME") "+" else "-") +
                FormatUtils.peso(t.amount)
            canvas.drawText(date, colDate, y, cellPaint)
            canvas.drawText(type, colType, y, cellPaint)
            canvas.drawText(t.category_name.take(14), colCat, y, cellPaint)
            canvas.drawText(amount, colAmt, y, cellPaint)
            canvas.drawText(t.note.orEmpty().take(24), colNote, y, cellPaint)
            y += 18f
        }

        if (rows.isEmpty()) {
            canvas.drawText("No transactions this month.", MARGIN, y, cellPaint)
        }

        document.finishPage(page)
        try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                document.writeTo(out)
            } ?: throw IOException("Cannot open output stream")
        } finally {
            document.close()
        }
    }

    private fun writeText(context: Context, uri: Uri, content: String) {
        context.contentResolver.openOutputStream(uri)?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
        } ?: throw IOException("Cannot open output stream")
    }
}
