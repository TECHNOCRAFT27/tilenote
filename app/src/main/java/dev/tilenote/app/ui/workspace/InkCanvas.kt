package dev.tilenote.app.ui.workspace

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import dev.tilenote.app.ui.canvas.InkCanvasView
import dev.tilenote.core.document.model.Element
import dev.tilenote.core.document.model.Page
import dev.tilenote.core.document.model.Stroke
import dev.tilenote.core.document.model.ToolKind

/** Bridge between immutable document state and the retained custom View. */
@Composable
fun InkCanvas(
    page: Page,
    tool: ToolKind,
    colorArgb: Int,
    strokeWidth: Float,
    eraserRadius: Float,
    paperStyle: String,
    paperColorArgb: Int,
    underInkImages: List<Element>,
    zoom: Float,
    panX: Float,
    panY: Float,
    ruler: Boolean,
    onStroke: (Stroke) -> Unit,
    onErase: (Set<String>) -> Unit,
    onViewportChanged: (Float, Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { context -> InkCanvasView(context) },
        update = { view ->
            view.tool = tool
            view.colorArgb = colorArgb
            view.strokeWidth = strokeWidth
            view.eraserRadius = eraserRadius
            view.paperStyle = paperStyle
            view.paperColorArgb = paperColorArgb
            view.underInkImages = underInkImages
            view.zoomFactor = zoom
            view.panX = panX
            view.panY = panY
            view.rulerEnabled = ruler
            view.onStroke = onStroke
            view.onErase = onErase
            view.onViewportChanged = onViewportChanged
            view.strokes = page.strokes
        },
    )
}
