package dev.tilenote.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale

/**
 * Hand-built line icons on a 24×24 grid. Keeping them as Canvas drawings avoids adding
 * material-icons-extended for a handful of drawing and workspace symbols.
 */
enum class Glyph {
    PEN, PENCIL, HIGHLIGHTER, ERASER, SIZE,
    UNDO, REDO, PLUS, MINUS, CHECK, CHEVRON_DOWN, MORE, CLOSE, BACK, PLAY, PAUSE,
    SPLIT, MAXIMISE, FOCUS, LAYOUT_MAIN, LAYOUT_GRID,
    IMAGE, LINK, AUDIO, EXPORT, TRASH,
    MIC,
    NOTEBOOK, PAGE, FOLDER, SEARCH, LIBRARY, SETTINGS,
    ZOOM_IN, ZOOM_OUT, RESET,
    ROTATE, CROP, LAYERS, DRAG, CALC, ASSISTANT, DOCK, PASTE,
}

@Composable
fun GlyphIcon(
    glyph: Glyph,
    tint: Color,
    modifier: Modifier = Modifier,
    strokeWidth: Float = 1.7f,
) {
    Canvas(modifier) {
        val unit = size.minDimension / 24f
        scale(unit, unit, pivot = Offset.Zero) {
            val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (glyph) {
                Glyph.PEN -> pen(stroke, tint)
                Glyph.PENCIL -> pencil(stroke, tint)
                Glyph.HIGHLIGHTER -> highlighter(stroke, tint)
                Glyph.ERASER -> eraser(stroke, tint)
                Glyph.SIZE -> sizeGlyph(tint)
                Glyph.UNDO -> drawUndo(stroke, tint)
                Glyph.REDO -> scale(-1f, 1f, pivot = Offset(12f, 12f)) { drawUndo(stroke, tint) }
                Glyph.PLUS -> plus(tint, stroke)
                Glyph.MINUS -> drawLine(tint, Offset(6f, 12f), Offset(18f, 12f), stroke.width, StrokeCap.Round)
                Glyph.CHECK -> drawPath(Path().apply {
                    moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f)
                }, tint, style = stroke)
                Glyph.CHEVRON_DOWN -> drawPath(Path().apply {
                    moveTo(6f, 9.5f); lineTo(12f, 15.5f); lineTo(18f, 9.5f)
                }, tint, style = stroke)
                Glyph.MORE -> {
                    drawCircle(tint, 1.5f, Offset(6f, 12f))
                    drawCircle(tint, 1.5f, Offset(12f, 12f))
                    drawCircle(tint, 1.5f, Offset(18f, 12f))
                }
                Glyph.PLAY -> {
                    drawPath(Path().apply {
                        moveTo(8f, 5f); lineTo(19f, 12f); lineTo(8f, 19f); close()
                    }, tint)
                }
                Glyph.PAUSE -> {
                    drawRoundRect(tint, Offset(7f, 5f), Size(3.5f, 14f), CornerRadius(1.2f))
                    drawRoundRect(tint, Offset(13.5f, 5f), Size(3.5f, 14f), CornerRadius(1.2f))
                }
                Glyph.CLOSE -> {
                    drawLine(tint, Offset(6f, 6f), Offset(18f, 18f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(18f, 6f), Offset(6f, 18f), stroke.width, StrokeCap.Round)
                }
                Glyph.BACK -> {
                    drawLine(tint, Offset(19f, 12f), Offset(5f, 12f), stroke.width, StrokeCap.Round)
                    drawPath(Path().apply {
                        moveTo(10.5f, 6.5f); lineTo(5f, 12f); lineTo(10.5f, 17.5f)
                    }, tint, style = stroke)
                }
                Glyph.SPLIT -> {
                    drawRoundRect(tint, Offset(3f, 4.5f), Size(18f, 15f), CornerRadius(2.5f), style = stroke)
                    drawLine(tint, Offset(12f, 4.5f), Offset(12f, 19.5f), stroke.width, StrokeCap.Round)
                }
                Glyph.MAXIMISE -> {
                    drawPath(Path().apply {
                        moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
                        moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
                        moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
                        moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
                    }, tint, style = stroke)
                }
                Glyph.FOCUS -> {
                    drawRoundRect(tint, Offset(4f, 4f), Size(16f, 16f), CornerRadius(2f), style = stroke)
                    drawCircle(tint, 2.6f, Offset(12f, 12f))
                }
                Glyph.LAYOUT_MAIN -> {
                    drawRoundRect(tint, Offset(3f, 4.5f), Size(18f, 15f), CornerRadius(2f), style = stroke)
                    drawLine(tint, Offset(14f, 4.5f), Offset(14f, 19.5f), stroke.width, StrokeCap.Round)
                }
                Glyph.LAYOUT_GRID -> {
                    drawRoundRect(tint, Offset(3f, 4.5f), Size(18f, 15f), CornerRadius(2f), style = stroke)
                    drawLine(tint, Offset(12f, 4.5f), Offset(12f, 19.5f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(3f, 12f), Offset(21f, 12f), stroke.width, StrokeCap.Round)
                }
                Glyph.IMAGE -> {
                    drawRoundRect(tint, Offset(3.5f, 4.5f), Size(17f, 15f), CornerRadius(2.5f), style = stroke)
                    drawCircle(tint, 1.6f, Offset(8.5f, 9f))
                    drawPath(Path().apply {
                        moveTo(5f, 17f); lineTo(10f, 12f); lineTo(13.5f, 15.5f)
                        lineTo(16f, 13f); lineTo(19f, 16f)
                    }, tint, style = stroke)
                }
                Glyph.LINK -> rotate(-45f, Offset(12f, 12f)) {
                    drawRoundRect(tint, Offset(3f, 9f), Size(11f, 6f), CornerRadius(3f), style = stroke)
                    drawRoundRect(tint, Offset(10f, 9f), Size(11f, 6f), CornerRadius(3f), style = stroke)
                }
                Glyph.AUDIO -> {
                    drawPath(Path().apply {
                        moveTo(9.5f, 16.5f); lineTo(9.5f, 6.5f); lineTo(18f, 4.5f); lineTo(18f, 14f)
                    }, tint, style = stroke)
                    drawCircle(tint, 3f, Offset(6.5f, 18f), style = stroke)
                    drawCircle(tint, 3f, Offset(15f, 15.5f), style = stroke)
                }
                Glyph.MIC -> {
                    drawRoundRect(
                        tint,
                        topLeft = Offset(8.5f, 2.5f),
                        size = Size(7f, 11f),
                        cornerRadius = CornerRadius(3.5f),
                        style = stroke,
                    )
                    drawArc(
                        color = tint,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(5.5f, 7.5f),
                        size = Size(13f, 11f),
                        style = stroke,
                    )
                    drawLine(tint, Offset(12f, 18.5f), Offset(12f, 21f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(8.5f, 21f), Offset(15.5f, 21f), stroke.width, StrokeCap.Round)
                }
                Glyph.EXPORT -> {
                    drawPath(Path().apply {
                        moveTo(6f, 3.5f); lineTo(14f, 3.5f); lineTo(19f, 8.5f); lineTo(19f, 20.5f)
                        lineTo(6f, 20.5f); close()
                    }, tint, style = stroke)
                    drawLine(tint, Offset(12.5f, 11f), Offset(12.5f, 17f), stroke.width, StrokeCap.Round)
                    drawPath(Path().apply {
                        moveTo(9.5f, 14f); lineTo(12.5f, 17f); lineTo(15.5f, 14f)
                    }, tint, style = stroke)
                }
                Glyph.TRASH -> {
                    drawLine(tint, Offset(4f, 6.5f), Offset(20f, 6.5f), stroke.width, StrokeCap.Round)
                    drawPath(Path().apply {
                        moveTo(7f, 6.5f); lineTo(8f, 20f); lineTo(16f, 20f); lineTo(17f, 6.5f)
                    }, tint, style = stroke)
                    drawPath(Path().apply {
                        moveTo(9.5f, 6.5f); lineTo(10f, 4f); lineTo(14f, 4f); lineTo(14.5f, 6.5f)
                    }, tint, style = stroke)
                }
                Glyph.NOTEBOOK -> {
                    drawRoundRect(tint, Offset(5f, 3f), Size(14f, 18f), CornerRadius(2f), style = stroke)
                    drawLine(tint, Offset(9f, 3f), Offset(9f, 21f), stroke.width, StrokeCap.Round)
                }
                Glyph.PAGE -> {
                    drawPath(Path().apply {
                        moveTo(6f, 3f); lineTo(15f, 3f); lineTo(19f, 7f); lineTo(19f, 21f)
                        lineTo(6f, 21f); close()
                    }, tint, style = stroke)
                    drawPath(Path().apply {
                        moveTo(15f, 3f); lineTo(15f, 7f); lineTo(19f, 7f)
                    }, tint, style = stroke)
                }
                Glyph.FOLDER -> {
                    drawPath(Path().apply {
                        moveTo(3.5f, 7f); lineTo(9.5f, 7f); lineTo(11.5f, 9f); lineTo(20.5f, 9f)
                        lineTo(20.5f, 19f); lineTo(3.5f, 19f); close()
                    }, tint, style = stroke)
                }
                Glyph.SEARCH -> {
                    drawCircle(tint, 5.5f, Offset(10.5f, 10.5f), style = stroke)
                    drawLine(tint, Offset(14.8f, 14.8f), Offset(20f, 20f), stroke.width, StrokeCap.Round)
                }
                Glyph.LIBRARY -> {
                    drawLine(tint, Offset(4f, 5f), Offset(4f, 19f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(9f, 4f), Offset(9f, 20f), stroke.width, StrokeCap.Round)
                    drawPath(Path().apply {
                        moveTo(13.5f, 5f); lineTo(18f, 4f); lineTo(20.5f, 18.5f); lineTo(16f, 19.5f); close()
                    }, tint, style = stroke)
                }
                Glyph.SETTINGS -> {
                    listOf(6.5f, 12f, 17.5f).forEachIndexed { index, y ->
                        drawLine(tint, Offset(4f, y), Offset(20f, y), stroke.width, StrokeCap.Round)
                        drawCircle(tint, 2.1f, Offset(listOf(15f, 8f, 13f)[index], y), style = stroke)
                    }
                }
                Glyph.ZOOM_IN, Glyph.ZOOM_OUT -> {
                    drawCircle(tint, 6f, Offset(10.5f, 10.5f), style = stroke)
                    drawLine(tint, Offset(15f, 15f), Offset(20.5f, 20.5f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(7.5f, 10.5f), Offset(13.5f, 10.5f), stroke.width, StrokeCap.Round)
                    if (glyph == Glyph.ZOOM_IN) {
                        drawLine(tint, Offset(10.5f, 7.5f), Offset(10.5f, 13.5f), stroke.width, StrokeCap.Round)
                    }
                }
                Glyph.RESET -> {
                    drawArc(
                        color = tint,
                        startAngle = 40f,
                        sweepAngle = 285f,
                        useCenter = false,
                        topLeft = Offset(4.5f, 4.5f),
                        size = Size(15f, 15f),
                        style = stroke,
                    )
                    drawPath(Path().apply {
                        moveTo(16.3f, 3.6f); lineTo(20.4f, 5.6f); lineTo(18.2f, 9.4f)
                    }, tint, style = stroke)
                }
                Glyph.ROTATE -> {
                    drawArc(
                        color = tint,
                        startAngle = 90f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(5f, 5f),
                        size = Size(14f, 14f),
                        style = stroke,
                    )
                    drawPath(Path().apply {
                        moveTo(17.5f, 3.4f); lineTo(21f, 6.4f); lineTo(17f, 8.2f)
                    }, tint, style = stroke)
                }
                Glyph.CROP -> {
                    drawPath(Path().apply {
                        moveTo(7f, 3f); lineTo(7f, 17f); lineTo(21f, 17f)
                    }, tint, style = stroke)
                    drawPath(Path().apply {
                        moveTo(17f, 21f); lineTo(17f, 7f); lineTo(3f, 7f)
                    }, tint, style = stroke)
                }
                Glyph.LAYERS -> {
                    drawPath(Path().apply {
                        moveTo(12f, 3.5f); lineTo(21f, 8.5f); lineTo(12f, 13.5f)
                        lineTo(3f, 8.5f); close()
                    }, tint, style = stroke)
                    drawPath(Path().apply {
                        moveTo(4f, 12.5f); lineTo(12f, 16.8f); lineTo(20f, 12.5f)
                    }, tint, style = stroke)
                    drawPath(Path().apply {
                        moveTo(4f, 16.5f); lineTo(12f, 20.8f); lineTo(20f, 16.5f)
                    }, tint, style = stroke)
                }
                Glyph.DRAG -> {
                    drawLine(tint, Offset(5f, 9f), Offset(19f, 9f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(5f, 15f), Offset(19f, 15f), stroke.width, StrokeCap.Round)
                }
                Glyph.CALC -> {
                    drawRoundRect(tint, Offset(4.5f, 2.5f), Size(15f, 19f), CornerRadius(2.5f), style = stroke)
                    drawLine(tint, Offset(7.5f, 7f), Offset(16.5f, 7f), stroke.width, StrokeCap.Round)
                    listOf(8f, 12f, 16f).forEach { x ->
                        drawCircle(tint, 1.1f, Offset(x, 12f))
                        drawCircle(tint, 1.1f, Offset(x, 17f))
                    }
                }
                Glyph.ASSISTANT -> {
                    drawRoundRect(tint, Offset(4f, 7f), Size(16f, 12f), CornerRadius(3.5f), style = stroke)
                    drawLine(tint, Offset(12f, 7f), Offset(12f, 3.5f), stroke.width, StrokeCap.Round)
                    drawCircle(tint, 1.6f, Offset(12f, 3f))
                    drawCircle(tint, 1.2f, Offset(9f, 12.5f))
                    drawCircle(tint, 1.2f, Offset(15f, 12.5f))
                    drawLine(tint, Offset(9.5f, 16f), Offset(14.5f, 16f), stroke.width, StrokeCap.Round)
                }
                Glyph.DOCK -> {
                    drawRoundRect(tint, Offset(3f, 6f), Size(18f, 12f), CornerRadius(2f), style = stroke)
                    drawLine(tint, Offset(3f, 10f), Offset(21f, 10f), stroke.width, StrokeCap.Round)
                    drawCircle(tint, 1.1f, Offset(7f, 14f))
                    drawCircle(tint, 1.1f, Offset(12f, 14f))
                    drawCircle(tint, 1.1f, Offset(17f, 14f))
                }
                Glyph.PASTE -> {
                    drawRoundRect(tint, Offset(5f, 4f), Size(14f, 17f), CornerRadius(2f), style = stroke)
                    drawRoundRect(tint, Offset(8.5f, 2.5f), Size(7f, 4f), CornerRadius(1.5f), style = stroke)
                    drawLine(tint, Offset(8f, 10f), Offset(16f, 10f), stroke.width, StrokeCap.Round)
                    drawLine(tint, Offset(8f, 14f), Offset(16f, 14f), stroke.width, StrokeCap.Round)
                }
            }
        }
    }
}

private fun DrawScope.pen(stroke: Stroke, tint: Color) {
    drawPath(Path().apply {
        moveTo(4.5f, 19.5f)
        lineTo(6.2f, 13.2f)
        lineTo(15.8f, 3.6f)
        lineTo(20.4f, 8.2f)
        lineTo(10.8f, 17.8f)
        close()
    }, tint, style = stroke)
    drawLine(tint, Offset(6.2f, 13.2f), Offset(10.8f, 17.8f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(14f, 5.4f), Offset(18.6f, 10f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.pencil(stroke: Stroke, tint: Color) {
    drawPath(Path().apply {
        moveTo(4f, 20f)
        lineTo(5.2f, 15.6f)
        lineTo(15.6f, 5.2f)
        lineTo(18.8f, 8.4f)
        lineTo(8.4f, 18.8f)
        close()
    }, tint, style = stroke)
    drawLine(tint, Offset(5.2f, 15.6f), Offset(8.4f, 18.8f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(13.5f, 7.3f), Offset(16.7f, 10.5f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.highlighter(stroke: Stroke, tint: Color) {
    drawPath(Path().apply {
        moveTo(3.5f, 17.8f)
        lineTo(6.2f, 15.1f)
        lineTo(14.8f, 6.5f)
        lineTo(17.5f, 9.2f)
        lineTo(8.9f, 17.8f)
        close()
    }, tint, style = stroke)
    drawLine(tint, Offset(6.2f, 15.1f), Offset(8.9f, 17.8f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(3.5f, 20.5f), Offset(20.5f, 20.5f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.eraser(stroke: Stroke, tint: Color) {
    rotate(-38f, Offset(12f, 12f)) {
        drawRoundRect(tint, Offset(4f, 9f), Size(16f, 7f), CornerRadius(2f), style = stroke)
        drawLine(tint, Offset(10f, 9f), Offset(10f, 16f), stroke.width, StrokeCap.Round)
    }
    drawLine(tint, Offset(3f, 21f), Offset(21f, 21f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.sizeGlyph(tint: Color) {
    drawCircle(tint, 1.8f, Offset(6f, 17f))
    drawCircle(tint, 3.2f, Offset(12f, 15f))
    drawCircle(tint, 5f, Offset(18.5f, 12f))
}

private fun DrawScope.plus(tint: Color, stroke: Stroke) {
    drawLine(tint, Offset(12f, 5f), Offset(12f, 19f), stroke.width, StrokeCap.Round)
    drawLine(tint, Offset(5f, 12f), Offset(19f, 12f), stroke.width, StrokeCap.Round)
}

private fun DrawScope.drawUndo(stroke: Stroke, tint: Color) {
    drawArc(
        color = tint,
        startAngle = 45f,
        sweepAngle = -250f,
        useCenter = false,
        topLeft = Offset(4.5f, 5.5f),
        size = Size(15f, 15f),
        style = stroke,
    )
    drawPath(Path().apply {
        moveTo(5.5f, 15.5f)
        lineTo(4.8f, 10f)
        lineTo(10.2f, 12.4f)
    }, tint, style = stroke)
}
