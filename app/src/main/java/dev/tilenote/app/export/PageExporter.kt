package dev.tilenote.app.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.TextUtils
import dev.tilenote.app.render.PageRenderer
import dev.tilenote.core.document.model.AppSettings
import dev.tilenote.core.document.model.Element
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.PAGE_HEIGHT
import dev.tilenote.core.document.model.PAGE_WIDTH
import dev.tilenote.core.document.model.Page
import java.io.File

enum class ExportFormat { PNG, PDF }

/**
 * Writes one page to a user-chosen document URI using the Storage Access Framework, so
 * no storage permission is needed. Rendering is shared with the on-screen canvas.
 */
object PageExporter {
    private const val PNG_SCALE = 1.5f
    private const val PDF_WIDTH = 595f
    private const val PDF_HEIGHT = 842f

    fun export(
        context: Context,
        uri: Uri,
        page: Page,
        settings: AppSettings,
        format: ExportFormat,
    ): Result<Unit> = runCatching {
        when (format) {
            ExportFormat.PNG -> writePng(context, uri, page, settings)
            ExportFormat.PDF -> writePdf(context, uri, page, settings)
        }
    }

    private fun writePng(context: Context, uri: Uri, page: Page, settings: AppSettings) {
        val width = (PAGE_WIDTH * PNG_SCALE).toInt()
        val height = (PAGE_HEIGHT * PNG_SCALE).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.scale(PNG_SCALE, PNG_SCALE)
            drawPage(context, canvas, page, settings)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                    "The encoder could not write the PNG."
                }
            } ?: error("Could not open the selected file for writing.")
        } finally {
            bitmap.recycle()
        }
    }

    private fun writePdf(context: Context, uri: Uri, page: Page, settings: AppSettings) {
        val document = PdfDocument()
        try {
            val info = PdfDocument.PageInfo.Builder(
                PDF_WIDTH.toInt(),
                PDF_HEIGHT.toInt(),
                1,
            ).create()
            val pdfPage = document.startPage(info)
            pdfPage.canvas.scale(PDF_WIDTH / PAGE_WIDTH, PDF_HEIGHT / PAGE_HEIGHT)
            drawPage(context, pdfPage.canvas, page, settings)
            document.finishPage(pdfPage)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                document.writeTo(out)
            } ?: error("Could not open the selected file for writing.")
        } finally {
            document.close()
        }
    }

    private fun drawPage(context: Context, canvas: Canvas, page: Page, settings: AppSettings) {
        val paper = settings.theme.pageArgb
        PageRenderer.drawPaper(canvas, paper)
        PageRenderer.drawGuide(canvas, settings.paperStyle, paper)
        page.elements
            .filter { it.kind == ElementKind.IMAGE && it.layer == Element.LAYER_UNDER_INK }
            .forEach { drawImage(context, canvas, it) }
        PageRenderer.drawStrokes(canvas, page.strokes)
        page.elements
            .filter { it.kind == ElementKind.IMAGE && it.layer != Element.LAYER_UNDER_INK }
            .forEach { drawImage(context, canvas, it) }
        page.elements
            .filter { it.kind != ElementKind.IMAGE }
            .forEach { drawChip(canvas, it) }
    }

    private fun drawImage(context: Context, canvas: Canvas, element: Element) {
        val bitmap = decodeSampled(File(element.target), 1600) ?: run {
            drawChip(canvas, element.copy(label = element.label.ifBlank { "Missing image" }))
            return
        }
        PageRenderer.drawImage(canvas, bitmap, element)
        bitmap.recycle()
    }

    private fun drawChip(canvas: Canvas, element: Element) {
        val rect = RectF(element.x, element.y, element.x + element.width, element.y + element.height)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when (element.kind) {
                ElementKind.AUDIO -> 0xFFEDE9F8.toInt()
                ElementKind.TEXT -> 0xFFF3EFE2.toInt()
                else -> 0xFFEFE8DA.toInt()
            }
        }
        canvas.drawRoundRect(rect, 20f, 20f, fill)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = when (element.kind) {
                ElementKind.AUDIO -> 0xFF6E5BD6.toInt()
                ElementKind.TEXT -> 0xFFB9A77E.toInt()
                else -> 0xFFC9B9E8.toInt()
            }
        }
        canvas.drawRoundRect(rect, 20f, 20f, border)

        val isText = element.kind == ElementKind.TEXT
        val accent = if (element.kind == ElementKind.AUDIO) 0xFF5B45E0.toInt() else 0xFF7A68D8.toInt()
        val badge = 34f
        val cx = element.x + 24f + badge / 2f
        val cy = element.y + element.height / 2f
        if (!isText) {
            canvas.drawCircle(cx, cy, badge / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = accent
            })
            val glyph = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3.2f
                strokeCap = Paint.Cap.ROUND
                color = Color.WHITE
            }
            if (element.kind == ElementKind.AUDIO) {
                val triangle = Path().apply {
                    moveTo(cx - 5f, cy - 8f)
                    lineTo(cx + 9f, cy)
                    lineTo(cx - 5f, cy + 8f)
                    close()
                }
                canvas.drawPath(triangle, Paint(glyph).apply { style = Paint.Style.FILL; color = Color.WHITE })
            } else {
                canvas.drawArc(
                    RectF(cx - 6f, cy - 7f, cx + 2f, cy + 7f),
                    -70f, 140f, false, glyph,
                )
                canvas.drawArc(
                    RectF(cx - 2f, cy - 7f, cx + 6f, cy + 7f),
                    -70f, 140f, false, glyph,
                )
            }
        }

        val textLeft = if (isText) element.x + 24f else element.x + 24f + badge + 18f
        val maxWidth = (element.x + element.width - 24f - textLeft).coerceAtLeast(40f)
        val label = element.label.ifBlank {
            when (element.kind) {
                ElementKind.AUDIO -> "Audio note"
                ElementKind.LINK -> element.target
                ElementKind.TEXT -> element.target
                else -> "Attachment"
            }
        }
        val titlePaint = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF263041.toInt()
            textSize = if (isText) 26f else 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(
            TextUtils.ellipsize(label, titlePaint, maxWidth, TextUtils.TruncateAt.END).toString(),
            textLeft,
            element.y + element.height / 2f + 2f,
            titlePaint,
        )
        val hint = when (element.kind) {
            ElementKind.AUDIO -> "Audio file"
            ElementKind.LINK -> "Link"
            ElementKind.TEXT -> "Text note"
            else -> ""
        }
        if (hint.isNotEmpty()) {
            val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFF7B8496.toInt()
                textSize = 20f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            canvas.drawText(hint, textLeft, element.y + element.height / 2f + 26f, hintPaint)
        }
    }

    private fun decodeSampled(file: File, maxSize: Int): Bitmap? {
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }.getOrNull()
    }

    fun suggestedName(title: String, format: ExportFormat): String {
        val base = title.trim()
            .ifBlank { "page" }
            .replace(Regex("[^A-Za-z0-9 _-]"), "")
            .trim()
            .replace(Regex("\\s+"), "-")
            .take(48)
            .ifBlank { "page" }
            .lowercase()
        return if (format == ExportFormat.PNG) "$base.png" else "$base.pdf"
    }
}
