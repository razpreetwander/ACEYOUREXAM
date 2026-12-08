package com.example.ui.screens.notes

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * Converts a lightweight [JsonNoteDocument] into a crisp multi-page A4 PDF on demand
 * using native [PdfDocument] + [StaticLayout] (zero external PDF library bloat).
 */
object JsonNotePdfExporter {
    private const val PAGE_WIDTH = 595   // A4 width at 72 dpi
    private const val PAGE_HEIGHT = 842  // A4 height at 72 dpi
    private const val MARGIN_H = 40f
    private const val MARGIN_TOP = 44f
    private const val MARGIN_BOTTOM = 44f
    private val CONTENT_WIDTH = (PAGE_WIDTH - 2 * MARGIN_H).toInt()

    data class ExportResult(
        val success: Boolean,
        val fileName: String = "",
        val shareUri: Uri? = null,
        val errorMessage: String? = null
    )

    fun exportToPdf(context: Context, note: JsonNoteDocument): ExportResult {
        val pdfDocument = PdfDocument()
        return try {
            var pageNum = 1
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas
            var y = MARGIN_TOP

            val headerBandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F4739") }
            val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0284C7") }
            val tableBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F1F5F9") }
            val tipBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF3C7") }

            val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 17f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subWhitePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#D1FAE5")
                textSize = 10.5f
            }
            val headingPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F4739")
                textSize = 13.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 10.8f
            }
            val boldBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 10.8f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 9f
            }

            fun drawFooter(c: Canvas, pNum: Int) {
                c.drawText(
                    "AceYourExam Smart Notes • Page $pNum",
                    MARGIN_H,
                    PAGE_HEIGHT - 18f,
                    footerPaint
                )
            }

            fun finishAndStartNewPage() {
                drawFooter(canvas, pageNum)
                pdfDocument.finishPage(page)
                pageNum += 1
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN_TOP
            }

            fun makeLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
                return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
                    .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                    .setLineSpacing(2.5f, 1.15f)
                    .build()
            }

            fun drawWrapped(text: String, paint: TextPaint, xOffset: Float = MARGIN_H, maxWidth: Int = CONTENT_WIDTH) {
                if (text.isBlank()) return
                val layout = makeLayout(text, paint, maxWidth)
                if (y + layout.height > PAGE_HEIGHT - MARGIN_BOTTOM) {
                    finishAndStartNewPage()
                }
                canvas.save()
                canvas.translate(xOffset, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + 6f
            }

            // Top Banner
            val bannerTitleLayout = makeLayout(note.title, titlePaint, CONTENT_WIDTH - 24)
            val bannerSub = listOf(note.examTag, note.subtitle).filter { it.isNotBlank() }.joinToString(" • ")
            val bannerSubLayout = if (bannerSub.isNotBlank()) makeLayout(bannerSub, subWhitePaint, CONTENT_WIDTH - 24) else null
            val bannerHeight = 24f + bannerTitleLayout.height + (bannerSubLayout?.height ?: 0) + 14f
            canvas.drawRoundRect(
                RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + bannerHeight),
                10f, 10f, headerBandPaint
            )
            canvas.save()
            canvas.translate(MARGIN_H + 12f, y + 12f)
            bannerTitleLayout.draw(canvas)
            if (bannerSubLayout != null) {
                canvas.translate(0f, bannerTitleLayout.height + 6f)
                bannerSubLayout.draw(canvas)
            }
            canvas.restore()
            y += bannerHeight + 16f

            // Sections
            for (sec in note.sections) {
                if (y + 44f > PAGE_HEIGHT - MARGIN_BOTTOM) finishAndStartNewPage()
                drawWrapped(sec.heading, headingPaint)
                canvas.drawRect(MARGIN_H, y - 3f, MARGIN_H + 42f, y - 1f, accentPaint)
                y += 4f

                if (sec.summary.isNotBlank()) {
                    drawWrapped(sec.summary, bodyPaint)
                }
                for (b in sec.bullets) {
                    drawWrapped("•  $b", bodyPaint, xOffset = MARGIN_H + 6f, maxWidth = CONTENT_WIDTH - 6)
                }
                for (kp in sec.keyPoints) {
                    drawWrapped("★  $kp", boldBodyPaint, xOffset = MARGIN_H + 6f, maxWidth = CONTENT_WIDTH - 6)
                }
                for (row in sec.formulasOrTables) {
                    val rowText = "${row.label}:  ${row.value}"
                    val rowLayout = makeLayout(rowText, bodyPaint, CONTENT_WIDTH - 16)
                    if (y + rowLayout.height + 10f > PAGE_HEIGHT - MARGIN_BOTTOM) finishAndStartNewPage()
                    canvas.drawRoundRect(
                        RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + rowLayout.height + 10f),
                        6f, 6f, tableBgPaint
                    )
                    canvas.save()
                    canvas.translate(MARGIN_H + 8f, y + 5f)
                    rowLayout.draw(canvas)
                    canvas.restore()
                    y += rowLayout.height + 14f
                }
                if (sec.tip.isNotBlank()) {
                    val tipText = "Exam Tip: ${sec.tip}"
                    val tipLayout = makeLayout(tipText, boldBodyPaint, CONTENT_WIDTH - 16)
                    if (y + tipLayout.height + 12f > PAGE_HEIGHT - MARGIN_BOTTOM) finishAndStartNewPage()
                    canvas.drawRoundRect(
                        RectF(MARGIN_H, y, PAGE_WIDTH - MARGIN_H, y + tipLayout.height + 12f),
                        6f, 6f, tipBgPaint
                    )
                    canvas.save()
                    canvas.translate(MARGIN_H + 8f, y + 6f)
                    tipLayout.draw(canvas)
                    canvas.restore()
                    y += tipLayout.height + 16f
                }
                y += 6f
            }

            if (note.quickRevisionOneLiners.isNotEmpty()) {
                if (y + 44f > PAGE_HEIGHT - MARGIN_BOTTOM) finishAndStartNewPage()
                drawWrapped("Quick One-Liners For Last-Minute Revision", headingPaint)
                note.quickRevisionOneLiners.forEachIndexed { idx, line ->
                    drawWrapped("${idx + 1}. $line", bodyPaint, xOffset = MARGIN_H + 4f, maxWidth = CONTENT_WIDTH - 4)
                }
            }

            drawFooter(canvas, pageNum)
            pdfDocument.finishPage(page)

            val safeName = note.title
                .replace(Regex("[^a-zA-Z0-9._-]+"), "_")
                .trim('_')
                .ifBlank { note.id }
                .take(64)
            val fileName = "${safeName}.pdf"

            // Always write a shareable cache copy for FileProvider open/share
            val cacheDir = File(context.cacheDir, "exported_notes_pdf").apply { mkdirs() }
            val cacheFile = File(cacheDir, fileName)
            FileOutputStream(cacheFile).use { out -> pdfDocument.writeTo(out) }

            // Also save to public Downloads collection
            saveCopyToDownloads(context, fileName, cacheFile)

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", cacheFile)
            ExportResult(success = true, fileName = fileName, shareUri = uri)
        } catch (t: Throwable) {
            ExportResult(success = false, errorMessage = t.localizedMessage ?: "PDF export failed")
        } finally {
            try { pdfDocument.close() } catch (_: Throwable) {}
        }
    }

    private fun saveCopyToDownloads(context: Context, fileName: String, sourceFile: File) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                    put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                    put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AceYourExam")
                    put(MediaStore.Downloads.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val itemUri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                if (itemUri != null) {
                    resolver.openOutputStream(itemUri)?.use { out ->
                        sourceFile.inputStream().use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.Downloads.IS_PENDING, 0)
                    resolver.update(itemUri, values, null, null)
                    return
                }
            }
            @Suppress("DEPRECATION")
            val dlDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "AceYourExam")
            if (!dlDir.exists()) dlDir.mkdirs()
            val dest = File(dlDir, fileName)
            sourceFile.copyTo(dest, overwrite = true)
        } catch (_: Throwable) {
            // Public Downloads fallback ignored cleanly since cache FileProvider URI remains valid
        }
    }

    fun openOrSharePdf(context: Context, uri: Uri, title: String) {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(Intent.createChooser(viewIntent, "Open $title PDF"))
        } catch (_: Throwable) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share $title PDF"))
        }
    }
}
