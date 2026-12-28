package com.camprobe.diagnostic.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream

object ReportPdf {
    fun render(report: DiagnosticReport): ByteArray {
        val text = ReportText.render(report)
        val document = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 32f
        val bodySize = 8.2f
        val lineHeight = 11.2f
        val bodyPaint = Paint().apply {
            color = Color.rgb(20, 35, 40)
            textSize = bodySize
            typeface = Typeface.MONOSPACE
            isAntiAlias = true
        }
        val titlePaint = Paint().apply {
            color = Color.rgb(11, 92, 107)
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        var pageNumber = 1
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = margin
        var firstLineOnPage = true

        fun finishPage() {
            val p = page ?: return
            bodyPaint.color = Color.rgb(100, 115, 120)
            bodyPaint.textSize = 7f
            canvas?.drawText("CamProbe 2.0 - pagina $pageNumber - generado localmente", margin, pageHeight - 18f, bodyPaint)
            bodyPaint.color = Color.rgb(20, 35, 40)
            bodyPaint.textSize = bodySize
            document.finishPage(p)
        }

        fun newPage() {
            finishPage()
            pageNumber++
            val info = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            val newPage = document.startPage(info)
            page = newPage
            canvas = newPage.canvas
            y = margin
            firstLineOnPage = true
        }

        fun wrap(text: String, paint: Paint, maxWidth: Float): List<String> {
            if (text.isEmpty()) return listOf("")
            val result = mutableListOf<String>()
            var remaining = text
            while (remaining.isNotEmpty()) {
                val count = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
                result.add(remaining.substring(0, count))
                remaining = remaining.substring(count)
            }
            return result
        }

        newPage()
        text.split("\n").forEach { rawLine ->
            val isTitle = rawLine.startsWith("===") || rawLine.startsWith("CamProbe ")
            val paint = if (isTitle) titlePaint else bodyPaint
            val lines = wrap(rawLine, paint, pageWidth - margin * 2)
            lines.forEach { line ->
                val needed = if (isTitle) 15f else lineHeight
                if (y + needed > pageHeight - 30f) newPage()
                canvas?.drawText(line, margin, y + bodySize, paint)
                y += needed
                firstLineOnPage = false
            }
        }
        finishPage()
        val out = ByteArrayOutputStream()
        document.writeTo(out)
        document.close()
        return out.toByteArray()
    }
}
