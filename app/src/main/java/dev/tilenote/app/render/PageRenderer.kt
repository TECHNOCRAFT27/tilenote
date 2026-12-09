package dev.tilenote.app.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import dev.tilenote.core.document.model.PAGE_HEIGHT
import dev.tilenote.core.document.model.PAGE_WIDTH
import dev.tilenote.core.document.model.PaperStyle
import dev.tilenote.core.document.model.Pt
import dev.tilenote.core.document.model.Stroke
import dev.tilenote.core.document.model.ToolId

/**
 * Draws page space (1240 × 1754 units). Callers scale the canvas first, so the canvas
 * view and the PNG/PDF exporter produce the same picture from the same data.
 */
object PageRenderer {
    const val PAPER_COLOR = 0xFFF7F2E8.toInt()
    private const val DOT_COLOR = 0xFFD8CFBD.toInt()
    private const val RULE_COLOR = 0xFFDCD3C2.toInt()
    private const val MARGIN_COLOR = 0xFFE5BDB1.toInt()

    private const val DOT_SPACING = 31f
    private const val DOT_MARGIN = 31f
    private const val RULE_SPACING = 58f
    private const val RULE_TOP = 96f

    fun drawPaper(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = PAPER_COLOR
        }
        canvas.drawRect(0f, 0f, PAGE_WIDTH, PAGE_HEIGHT, paint)
    }

    fun drawGuide(canvas: Canvas, paperStyle: String) {
        when (PaperStyle.normalize(paperStyle)) {
            PaperStyle.DOTS -> drawDots(canvas)
            PaperStyle.RULED -> drawRules(canvas)
            else -> Unit
        }
    }

    private fun drawDots(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = DOT_COLOR
        }
        val points = gridPoints
        canvas.drawPoints(points, paint)
    }

    private fun drawRules(canvas: Canvas) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
            color = RULE_COLOR
        }
        var y = RULE_TOP
        while (y < PAGE_HEIGHT - 40f) {
            canvas.drawLine(74f, y, PAGE_WIDTH - 74f, y, paint)
            y += RULE_SPACING
        }
        val margin = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.4f
            color = MARGIN_COLOR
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
