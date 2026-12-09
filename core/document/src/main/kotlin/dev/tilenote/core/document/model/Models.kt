package dev.tilenote.core.document.model

import kotlinx.serialization.Serializable

/** Page geometry is fixed so a drawing never depends on the screen it was made on. */
const val PAGE_WIDTH = 1240f
const val PAGE_HEIGHT = 1754f

const val LIBRARY_SCHEMA = 1

@Serializable
data class Pt(
    val x: Float,
    val y: Float,
)

/**
 * A committed ink stroke. `tool` stores a stable tool id, never a UI enum, so the file
 * format survives UI changes.
 */
@Serializable
data class Stroke(
    val id: String,
    val tool: String,
    val colorArgb: Int,
    val width: Float,
    val points: List<Pt> = emptyList(),
)

/**
 * Non-ink content placed on a page. One flat record keeps adding media kinds backwards
 * compatible: unknown kinds can be ignored by older builds without losing the rest.
 */
@Serializable
data class Element(
    val id: String,
    val kind: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val label: String = "",
    val target: String = "",
    /** Recorded voice-note length; 0 means unknown (imported audio or non-audio). */
    val durationMs: Long = 0L,
)

object ElementKind {
    const val IMAGE = "image"
    const val LINK = "link"
    const val AUDIO = "audio"

    val all = listOf(IMAGE, LINK, AUDIO)

    fun normalize(value: String): String = if (value in all) value else LINK
}

@Serializable
data class Page(
    val id: String,
    val title: String,
    val strokes: List<Stroke> = emptyList(),
    val elements: List<Element> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

@Serializable
data class Notebook(
    val id: String,
    val title: String,
    val subject: String = "",
    val pages: List<Page> = emptyList(),
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,
)

/** Canvas zoom bounds shared by the viewport, the top-bar slider and the tests. */
object CanvasZoom {
    const val MIN = 0.1f
    const val MAX = 6f

    fun clamp(value: Float): Float = value.coerceIn(MIN, MAX)

    /** Log scale so 100% sits mid-track instead of hugging the left edge. */
    fun toSlider(zoom: Float): Float =
        (kotlin.math.ln(clamp(zoom) / MIN) / kotlin.math.ln(MAX / MIN)).coerceIn(0f, 1f)

    fun fromSlider(fraction: Float): Float {
        val t = fraction.coerceIn(0f, 1f).toDouble()
        return clamp((MIN * Math.pow((MAX / MIN).toDouble(), t)).toFloat())
    }
}

/**
 * Session preferences worth remembering between launches. Additive with defaults so an
 * older library file keeps working unchanged.
 */
@Serializable
data class UiPrefs(
    val foldersVisible: Boolean = true,
    val pagesVisible: Boolean = true,
)

@Serializable
data class AppSettings(
    val paperStyle: String = PaperStyle.DOTS,
    /** Custom ink colours the user chose to keep, oldest first. */
    val savedColors: List<Int> = emptyList(),
    val ui: UiPrefs = UiPrefs(),
)

@Serializable
data class Library(
    val schemaVersion: Int = LIBRARY_SCHEMA,
    val notebooks: List<Notebook> = emptyList(),
    val lastNotebookId: String? = null,
    val lastPageId: String? = null,
    val settings: AppSettings = AppSettings(),
) {
    val pageCount: Int get() = notebooks.sumOf { it.pages.size }
}

/** Tools are UI-level; only ink tool ids are persisted on a stroke. */
enum class ToolKind { PEN, PENCIL, MARKER, ERASER }

object ToolId {
    const val PEN = "pen"
    const val PENCIL = "pencil"
    const val MARKER = "marker"

    fun of(tool: ToolKind): String = when (tool) {
        ToolKind.PENCIL -> PENCIL
        ToolKind.MARKER -> MARKER
        else -> PEN
    }
}

/** Preset sizes in page units, shared by the canvas, the toolbar, and the exporter. */
object ToolSizes {
    val pen = listOf(3.2f, 5.6f, 9.5f)
    val marker = listOf(10f, 16f, 24f)
    val eraser = listOf(18f, 32f, 52f)
    val names = listOf("Fine", "Medium", "Bold")

    fun width(tool: ToolKind, index: Int): Float {
        val list = if (tool == ToolKind.MARKER) marker else pen
        return list[index.coerceIn(0, list.lastIndex)]
    }

    fun eraser(index: Int): Float = eraser[index.coerceIn(0, eraser.lastIndex)]
}

object PaperStyle {
    const val DOTS = "dots"
    const val RULED = "ruled"
    const val BLANK = "blank"

    val all = listOf(DOTS, RULED, BLANK)

    fun normalize(value: String): String = if (value in all) value else DOTS

    fun label(value: String): String = when (normalize(value)) {
        RULED -> "Ruled"
        BLANK -> "Blank"
        else -> "Dots"
    }
}
