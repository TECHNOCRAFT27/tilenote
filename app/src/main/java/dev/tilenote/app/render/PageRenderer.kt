package dev.tilenote.app.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import dev.tilenote.core.document.model.Element
import dev.tilenote.core.document.model.PAGE_HEIGHT
import dev.tilenote.core.document.model.PAGE_WIDTH
import dev.tilenote.core.document.model.PaperStyle
import dev.tilenote.core.document.model.Pt
import dev.tilenote.core.document.model.Stroke
import dev.tilenote.core.document.model.ToolId

/**
 * Draws page space (1240 × 1754 units). Callers scale the canvas first, so the canvas
 * view and the PNG/PDF exporter produce the same picture from the same data. The paper
 * colour is supplied by the active theme; guide colours are derived from it so a dark
 * page stays legible.
 */
object PageRenderer {
    const val PAPER_COLOR = 0xFFF7F2E8.toInt()

    private const val DOT_SPACING = 31f
    private const val DOT_MARGIN = 31f
    private const val RULE_SPACING = 58f
    private const val RULE_TOP = 96f

    fun drawPaper(canvas: Canvas, paperColor: Int = PAPER_COLOR) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = paperColor
        }
        canvas.drawRect(0f, 0f, PAGE_WIDTH, PAGE_HEIGHT, paint)
    }

    fun drawGuide(canvas: Canvas, paperStyle: String, paperColor: Int = PAPER_COLOR) {
        val light = luminance(paperColor) > 0.5f
        when (PaperStyle.normalize(paperStyle)) {
            PaperStyle.DOTS -> drawDots(canvas, mix(paperColor, if (light) Color.BLACK else Color.WHITE, 0.16f))
            PaperStyle.RULED -> drawRules(
                canvas,
                mix(paperColor, if (light) Color.BLACK else Color.WHITE, 0.13f),
                mix(paperColor, Color.rgb(0xE5, 0xBD, 0xB1), 0.55f),
            )
            else -> Unit
        }
    }

    private fun drawDots(canvas: Canvas, color: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            this.color = color
        }
        canvas.drawPoints(gridPoints, paint)
    }

    private fun drawRules(canvas: Canvas, ruleColor: Int, marginColor: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = ruleColor
        }
        var y = RULE_TOP
        while (y < PAGE_HEIGHT - 40f) {
            canvas.drawLine(74f, y, PAGE_WIDTH - 74f, y, paint)
            y += RULE_SPACING
        }
        val margin = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
            color = marginColor
        }
        canvas.drawLine(74f, 48f, 74f, PAGE_HEIGHT - 48f, margin)
    }

    fun drawStrokes(canvas: Canvas, strokes: List<Stroke>) {
        if (strokes.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = Path()
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            val marker = stroke.tool == ToolId.MARKER
            val pencil = stroke.tool == ToolId.PENCIL
            paint.color = stroke.colorArgb
            paint.alpha = when {
                marker -> 78
                pencil -> 165
                else -> 255
            }
            paint.strokeWidth = stroke.width

            if (stroke.points.size == 1) {
                val dot = Paint(paint).apply { style = Paint.Style.FILL }
                canvas.drawCircle(stroke.points[0].x, stroke.points[0].y, stroke.width / 2f, dot)
                continue
            }
            buildPath(path, stroke.points)
            canvas.drawPath(path, paint)
            if (pencil) {
                canvas.save()
                canvas.translate(0.9f, 1.1f)
                paint.alpha = 90
                paint.strokeWidth = stroke.width * 0.72f
                canvas.drawPath(path, paint)
                canvas.restore()
            }
        }
    }

    /**
     * Draws an image element with its crop and rotation applied. The crop is expressed as
     * fractions of the source, so the same element renders identically at any zoom/export
     * size without rewriting pixels.
     */
    fun drawImage(canvas: Canvas, bitmap: Bitmap, element: Element) {
        val left = element.cropLeft.coerceIn(0f, 0.94f)
        val top = element.cropTop.coerceIn(0f, 0.94f)
        val right = element.cropRight.coerceIn(0f, 0.94f)
        val bottom = element.cropBottom.coerceIn(0f, 0.94f)
        val src = Rect(
            (left * bitmap.width).toInt().coerceIn(0, bitmap.width - 1),
            (top * bitmap.height).toInt().coerceIn(0, bitmap.height - 1),
            ((1f - right) * bitmap.width).toInt().coerceIn(1, bitmap.width),
            ((1f - bottom) * bitmap.height).toInt().coerceIn(1, bitmap.height),
        )
        if (src.width() <= 0 || src.height() <= 0) return
        canvas.save()
        canvas.rotate(
            element.rotation,
            element.x + element.width / 2f,
            element.y + element.height / 2f,
        )
        val dst = RectF(element.x, element.y, element.x + element.width, element.y + element.height)
        val clip = Path().apply { addRoundRect(dst, 18f, 18f, Path.Direction.CW) }
        canvas.clipPath(clip)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        canvas.drawBitmap(bitmap, src, dst, paint)
        canvas.restore()
    }

    fun buildPath(path: Path, points: List<Pt>) {
        path.reset()
        if (points.isEmpty()) return
        path.moveTo(points[0].x, points[0].y)
        if (points.size == 1) {
            path.lineTo(points[0].x + 0.1f, points[0].y + 0.1f)
            return
        }
        for (index in 1 until points.size) {
            val previous = points[index - 1]
            val current = points[index]
            val midX = (previous.x + current.x) / 2f
            val midY = (previous.y + current.y) / 2f
            path.quadTo(previous.x, previous.y, midX, midY)
        }
        val last = points.last()
        path.lineTo(last.x, last.y)
    }

    private fun luminance(color: Int): Float {
        val r = Color.red(color) / 255f
        val g = Color.green(color) / 255f
        val b = Color.blue(color) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun mix(from: Int, to: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        return Color.argb(
            Color.alpha(from),
            (Color.red(from) + (Color.red(to) - Color.red(from)) * f).toInt(),
            (Color.green(from) + (Color.green(to) - Color.green(from)) * f).toInt(),
            (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * f).toInt(),
        )
    }

    private val gridPoints: FloatArray by lazy {
        val columns = ((PAGE_WIDTH - DOT_MARGIN * 2) / DOT_SPACING).toInt()
        val rows = ((PAGE_HEIGHT - DOT_MARGIN * 2) / DOT_SPACING).toInt()
        val points = FloatArray((columns + 1) * (rows + 1) * 2)
        var index = 0
        for (row in 0..rows) {
            for (column in 0..columns) {
                points[index++] = DOT_MARGIN + column * DOT_SPACING
                points[index++] = DOT_MARGIN + row * DOT_SPACING
            }
        }
        points
    }
}
