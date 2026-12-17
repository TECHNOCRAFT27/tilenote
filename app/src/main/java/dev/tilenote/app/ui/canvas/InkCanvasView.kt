package dev.tilenote.app.ui.canvas

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import dev.tilenote.app.render.PageRenderer
import dev.tilenote.core.document.edit.eraseHits
import dev.tilenote.core.document.model.CanvasZoom
import dev.tilenote.core.document.model.Element
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.PAGE_HEIGHT
import dev.tilenote.core.document.model.PAGE_WIDTH
import dev.tilenote.core.document.model.PaperStyle
import dev.tilenote.core.document.model.Pt
import dev.tilenote.core.document.model.Stroke
import dev.tilenote.core.document.model.ToolId
import dev.tilenote.core.document.model.ToolKind
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/**
 * The ink surface. A plain Android View handles MotionEvent input, page-space coordinates
 * and Canvas output. One pointer draws/erases; two pointers pan and pinch-zoom the page.
 * The view assumes no pressure, tilt, hover or stylus.
 */
class InkCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs) {

    private val erasedIds = LinkedHashSet<String>()

    var strokes: List<Stroke> = emptyList()
        set(value) {
            if (field != value) {
                field = value
                erasedIds.clear()
                invalidate()
            }
        }

    var tool: ToolKind = ToolKind.PEN
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var colorArgb: Int = Color.rgb(35, 42, 58)
    var strokeWidth: Float = 5.6f
    var eraserRadius: Float = 32f

    /** Snap freehand input to a straight segment; the ruler toggle lives in the dock. */
    var rulerEnabled: Boolean = false

    var paperStyle: String = PaperStyle.DOTS
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var paperColorArgb: Int = PageRenderer.PAPER_COLOR
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** Images with `layer == LAYER_UNDER_INK`, painted between the guide and the strokes. */
    var underInkImages: List<Element> = emptyList()
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val imageCache = HashMap<String, Bitmap?>()

    var onStroke: ((Stroke) -> Unit)? = null
    var onErase: ((Set<String>) -> Unit)? = null

    private val paperRect = RectF()
    private val clipPath = Path()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x42000000 }

    private var baseScale = 1f
    private var scale = 1f
    private var offsetX = 0f
    private var offsetY = 0f

    private val livePoints = mutableListOf<Pt>()
    private var drawing = false
    private var erasing = false
    private var liveWidth = 5.6f
    private var rulerStart: Pt? = null

    var zoomFactor: Float = 1f
        set(value) {
            val clamped = CanvasZoom.clamp(value)
            if (field != clamped) {
                field = clamped
                updateTransform(width, height)
                invalidate()
            }
        }

    var panX: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                updateTransform(width, height)
                invalidate()
            }
        }

    var panY: Float = 0f
        set(value) {
            if (field != value) {
                field = value
                updateTransform(width, height)
                invalidate()
            }
        }

    var onViewportChanged: ((zoom: Float, panX: Float, panY: Float) -> Unit)? = null

    private var viewportGesture = false
    private var lastCentroidX = 0f
    private var lastCentroidY = 0f
    private var lastSpan = 0f
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()

    init {
        contentDescription = "Drawing page. Draw with one finger or a stylus."
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateTransform(w, h)
    }

    private fun updateTransform(w: Int, h: Int) {
        if (w <= 0 || h <= 0) return
        baseScale = min(w / PAGE_WIDTH, h / PAGE_HEIGHT)
        scale = baseScale * zoomFactor
        val paperWidth = PAGE_WIDTH * scale
        val paperHeight = PAGE_HEIGHT * scale
        val minVisible = 120f * resources.displayMetrics.density
        val centeredX = (w - paperWidth) / 2f
        val centeredY = (h - paperHeight) / 2f
        val maxPanX = ((w + paperWidth) / 2f - minVisible).coerceAtLeast(0f)
        val maxPanY = ((h + paperHeight) / 2f - minVisible).coerceAtLeast(0f)
        val beforeX = panX
        val beforeY = panY
        panX = panX.coerceIn(-maxPanX, maxPanX)
        panY = panY.coerceIn(-maxPanY, maxPanY)
        // A resize, a zoom or a reset can push the pan past its new clamp. Report the
        // corrected values once so overlaid page elements stay on the paper; during a
        // pinch the gesture owns the transform and reports when it ends.
        if (!viewportGesture && (panX != beforeX || panY != beforeY)) {
            val settledX = panX
            val settledY = panY
            post { onViewportChanged?.invoke(zoomFactor, settledX, settledY) }
        }
        offsetX = centeredX + panX
        offsetY = centeredY + panY
        paperRect.set(offsetX, offsetY, offsetX + paperWidth, offsetY + paperHeight)
        clipPath.reset()
        clipPath.addRoundRect(paperRect, 6f, 6f, Path.Direction.CW)
    }

    // The preview stroke is a small, short-lived allocation and only exists while a finger
    // is down; preallocating it would add a mutable copy of every committed stroke.
    @android.annotation.SuppressLint("DrawAllocation")
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        updateTransform(width, height)
        val lift = 6f * resources.displayMetrics.density
        canvas.drawRoundRect(
            paperRect.left + lift * 0.35f,
            paperRect.top + lift,
            paperRect.right + lift,
            paperRect.bottom + lift,
            10f,
            10f,
            shadowPaint,
        )
        canvas.save()
        canvas.clipPath(clipPath)
        canvas.translate(offsetX, offsetY)
        canvas.scale(scale, scale)

        PageRenderer.drawPaper(canvas, paperColorArgb)
        PageRenderer.drawGuide(canvas, paperStyle, paperColorArgb)
        drawUnderInkImages(canvas)
        if (erasedIds.isEmpty()) {
            PageRenderer.drawStrokes(canvas, strokes)
        } else {
            PageRenderer.drawStrokes(canvas, strokes.filterNot { it.id in erasedIds })
        }
        if (drawing && livePoints.isNotEmpty()) {
            PageRenderer.drawStrokes(
                canvas,
                listOf(
                    Stroke(
                        id = "live",
                        tool = ToolId.of(tool),
                        colorArgb = colorArgb,
                        width = liveWidth,
                        points = livePoints,
                    ),
                ),
            )
        }
        canvas.restore()
    }

    private fun drawUnderInkImages(canvas: Canvas) {
        underInkImages.forEach { element ->
            if (ElementKind.normalize(element.kind) != ElementKind.IMAGE) return@forEach
            val bitmap = imageCache.getOrPut(element.target) { decodeSampled(element.target) }
                ?: return@forEach
            PageRenderer.drawImage(canvas, bitmap, element)
        }
    }

    private fun decodeSampled(path: String): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / sample > 1600 || bounds.outHeight / sample > 1600) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching { BitmapFactory.decodeFile(path, options) }.getOrNull()
    }

    override fun onDetachedFromWindow() {
        imageCache.values.forEach { it?.recycle() }
        imageCache.clear()
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                requestUnbufferedDispatch(event)
                viewportGesture = false
                if (event.pointerCount > 1) {
                    beginViewportGesture(event)
                    return true
                }
                // Accept the gesture across the whole stage so a pinch can start in the
                // margin; only a touch that lands on the paper begins a stroke.
                parent?.requestDisallowInterceptTouchEvent(true)
                val point = toPage(event.x, event.y)
                if (point != null) beginStroke(point)
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                cancelStrokeGesture()
                beginViewportGesture(event)
                parent?.requestDisallowInterceptTouchEvent(true)
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (viewportGesture || event.pointerCount > 1) {
                    if (!viewportGesture) beginViewportGesture(event)
                    applyViewportGesture(event)
                    return true
                }
                if (!drawing && !erasing) return true
                for (index in 0 until event.historySize) {
                    val historical = toPage(
                        event.getHistoricalX(0, index),
                        event.getHistoricalY(0, index),
                    ) ?: continue
                    if (erasing) collectErased(historical) else addLive(historical)
                }
                val point = toPage(event.x, event.y)
                if (point != null) {
                    if (erasing) collectErased(point) else addLive(point)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (viewportGesture) {
                    if (event.pointerCount - 1 <= 1) {
                        endViewportGesture()
                    } else {
                        lastCentroidX = centroidX(event, ignoreIndex = event.actionIndex)
                        lastCentroidY = centroidY(event, ignoreIndex = event.actionIndex)
                        lastSpan = span(event, ignoreIndex = event.actionIndex)
                    }
                    return true
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (viewportGesture) {
                    endViewportGesture()
                    return true
                }
                if (!drawing && !erasing) return true
                val point = toPage(event.x, event.y)
                if (point != null) {
                    if (erasing) collectErased(point) else addLive(point)
                }
                finishStrokeGesture()
                performClick()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                cancelStrokeGesture()
                endViewportGesture()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    private fun beginStroke(point: Pt) {
        if (tool == ToolKind.ERASER) {
            erasing = true
            erasedIds.clear()
            collectErased(point)
        } else {
            drawing = true
            liveWidth = strokeWidth
            livePoints.clear()
            livePoints.add(point)
            rulerStart = point
        }
    }

    private fun cancelStrokeGesture() {
        drawing = false
        erasing = false
        livePoints.clear()
        erasedIds.clear()
        rulerStart = null
    }

    private fun finishStrokeGesture() {
        if (drawing) {
            if (livePoints.isNotEmpty()) {
                val points = if (livePoints.size == 1) {
                    val only = livePoints[0]
                    listOf(only, Pt(only.x + 0.4f, only.y + 0.4f))
                } else {
                    livePoints.toList()
                }
                onStroke?.invoke(
                    Stroke(
                        id = UUID.randomUUID().toString(),
                        tool = ToolId.of(tool),
                        colorArgb = colorArgb,
                        width = liveWidth,
                        points = points,
                    ),
                )
            }
            livePoints.clear()
        }
        if (erasing) {
            val erased = erasedIds.toSet()
            if (erased.isNotEmpty() && onErase != null) {
                onErase?.invoke(erased)
                // Hold the preview mask until the new list arrives so strokes never flash back.
                postDelayed(
                    {
                        erasedIds.removeAll(erased)
                        invalidate()
                    },
                    150L,
                )
            } else {
                erasedIds.clear()
            }
        }
        drawing = false
        erasing = false
        rulerStart = null
        invalidate()
    }

    private fun beginViewportGesture(event: MotionEvent) {
        viewportGesture = true
        lastCentroidX = centroidX(event)
        lastCentroidY = centroidY(event)
        lastSpan = span(event)
    }

    private fun applyViewportGesture(event: MotionEvent) {
        val cx = centroidX(event)
        val cy = centroidY(event)
        val newSpan = span(event)
        if (lastSpan > touchSlop && newSpan > touchSlop) {
            val nextZoom = CanvasZoom.clamp(zoomFactor * (newSpan / lastSpan))
            if (abs(nextZoom - zoomFactor) > 0.0005f) {
                val oldScale = baseScale * zoomFactor
                val newScale = baseScale * nextZoom
                if (oldScale > 0f && newScale > 0f) {
                    val pageX = (cx - offsetX) / oldScale
                    val pageY = (cy - offsetY) / oldScale
                    val centeredX = (width - PAGE_WIDTH * newScale) / 2f
                    val centeredY = (height - PAGE_HEIGHT * newScale) / 2f
                    zoomFactor = nextZoom
                    panX += (cx - pageX * newScale - centeredX) - panX
                    panY += (cy - pageY * newScale - centeredY) - panY
                }
            }
        }
        panX += cx - lastCentroidX
        panY += cy - lastCentroidY
        lastCentroidX = cx
        lastCentroidY = cy
        lastSpan = newSpan
        updateTransform(width, height)
        invalidate()
    }

    private fun endViewportGesture() {
        if (!viewportGesture) return
        viewportGesture = false
        onViewportChanged?.invoke(zoomFactor, panX, panY)
    }

    private fun centroidX(event: MotionEvent, ignoreIndex: Int = -1): Float {
        var sum = 0f
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i == ignoreIndex) continue
            sum += event.getX(i)
            count++
        }
        return if (count == 0) 0f else sum / count
    }

    private fun centroidY(event: MotionEvent, ignoreIndex: Int = -1): Float {
        var sum = 0f
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i == ignoreIndex) continue
            sum += event.getY(i)
            count++
        }
        return if (count == 0) 0f else sum / count
    }

    private fun span(event: MotionEvent, ignoreIndex: Int = -1): Float {
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var count = 0
        for (i in 0 until event.pointerCount) {
            if (i == ignoreIndex) continue
            val x = event.getX(i)
            val y = event.getY(i)
            minX = min(minX, x)
            maxX = max(maxX, x)
            minY = min(minY, y)
            maxY = max(maxY, y)
            count++
        }
        if (count < 2) return 0f
        return hypot(maxX - minX, maxY - minY)
    }

    private fun min(a: Float, b: Float): Float = kotlin.math.min(a, b)
    private fun max(a: Float, b: Float): Float = kotlin.math.max(a, b)

    private fun addLive(point: Pt) {
        val start = rulerStart
        if (rulerEnabled && start != null) {
            livePoints.clear()
            livePoints.add(start)
            val dx = point.x - start.x
            val dy = point.y - start.y
            if (dx * dx + dy * dy >= 4f) livePoints.add(point)
            return
        }
        val last = livePoints.lastOrNull()
        if (last == null) {
            livePoints.add(point)
            return
        }
        val dx = point.x - last.x
        val dy = point.y - last.y
        if (dx * dx + dy * dy >= 4f) livePoints.add(point)
    }

    private fun collectErased(point: Pt) {
        erasedIds.addAll(eraseHits(strokes, point.x, point.y, eraserRadius))
    }

    private fun toPage(x: Float, y: Float): Pt? {
        if (scale <= 0f) return null
        if (x < paperRect.left || x > paperRect.right || y < paperRect.top || y > paperRect.bottom) {
            return null
        }
        return Pt((x - offsetX) / scale, (y - offsetY) / scale)
    }
}
