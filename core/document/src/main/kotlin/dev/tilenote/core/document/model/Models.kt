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
    /** Degrees clockwise, around the element centre. Images use this. */
    val rotation: Float = 0f,
    /** Crop as a fraction of the source image, 0..1, measured from each edge. */
    val cropLeft: Float = 0f,
    val cropTop: Float = 0f,
    val cropRight: Float = 0f,
    val cropBottom: Float = 0f,
    /** 0 = above the ink, 1 = beneath the ink so strokes draw over the media. */
    val layer: Int = LAYER_OVER_INK,
) {
    companion object {
        const val LAYER_OVER_INK = 0
        const val LAYER_UNDER_INK = 1
    }
}

object ElementKind {
    const val IMAGE = "image"
    const val LINK = "link"
    const val AUDIO = "audio"
    const val TEXT = "text"

    val all = listOf(IMAGE, LINK, AUDIO, TEXT)

    fun normalize(value: String): String = if (value in all) value else LINK
}

/** Legacy chassis selector, kept so older library files load and custom themes still work. */
object ThemeMode {
    const val DARK = "dark"
    const val LIGHT = "light"
    const val CUSTOM = "custom"

    val all = listOf(DARK, LIGHT, CUSTOM)

    fun normalize(value: String): String = if (value in all) value else DARK

    fun label(value: String): String = when (normalize(value)) {
        LIGHT -> "Light"
        CUSTOM -> "Custom"
        else -> "Dark"
    }
}

/**
 * Built-in appearance presets. Six dark themes carry their own chassis, accent and paper
 * defaults; Light and Custom keep the previous free-form colour pickers. The ids are
 * persisted, so they must stay stable.
 */
object ThemePreset {
    const val PURE_BLACK = "pure_black"
    const val ANIME = "anime"
    const val TOKYO_NIGHT = "tokyo_night"
    const val HIPHOP = "hiphop"
    const val GAMING = "gaming"
    const val COSMIC_PURPLE = "cosmic_purple"
    const val LIGHT = "light"
    const val CUSTOM = "custom"

    val dark = listOf(PURE_BLACK, ANIME, TOKYO_NIGHT, HIPHOP, GAMING, COSMIC_PURPLE)
    val all = dark + listOf(LIGHT, CUSTOM)

    fun normalize(value: String): String = if (value in all) value else PURE_BLACK

    fun label(value: String): String = when (normalize(value)) {
        ANIME -> "Anime Night"
        TOKYO_NIGHT -> "Tokyo Night"
        HIPHOP -> "Hip-Hop"
        GAMING -> "Cyber Gaming"
        COSMIC_PURPLE -> "Cosmic Purple"
        LIGHT -> "Light"
        CUSTOM -> "Custom"
        else -> "Pure Black"
    }

    /** The soft accent each preset starts with; Settings can still override it. */
    fun accent(value: String): Int = when (normalize(value)) {
        ANIME -> 0xFFFF6B9D.toInt()
        TOKYO_NIGHT -> 0xFF7AA2F7.toInt()
        HIPHOP -> 0xFFF59E0B.toInt()
        GAMING -> 0xFF10B981.toInt()
        COSMIC_PURPLE -> 0xFF8B5CF6.toInt()
        LIGHT -> 0xFFFFB900.toInt()
        CUSTOM -> 0xFFA08CFF.toInt()
        else -> 0xFF7B8CFF.toInt()
    }

    fun page(value: String): Int = when (normalize(value)) {
        ANIME -> 0xFF131629.toInt()
        TOKYO_NIGHT -> 0xFF1F2335.toInt()
        HIPHOP -> 0xFF141417.toInt()
        GAMING -> 0xFF11141D.toInt()
        COSMIC_PURPLE -> 0xFF130F26.toInt()
        LIGHT -> 0xFFFFFFFF.toInt()
        CUSTOM -> 0xFFF4EFE3.toInt()
        else -> 0xFF121215.toInt()
    }

    fun isDark(value: String): Boolean = normalize(value) != LIGHT
}

@Serializable
data class SavedTheme(
    val id: String,
    val name: String,
    val mode: String = ThemeMode.LIGHT,
    val preset: String = ThemePreset.LIGHT,
    val accentArgb: Int = DEFAULT_ACCENT,
    val toolbarArgb: Int? = null,
    val pageArgb: Int = DEFAULT_PAGE,
) {
    companion object {
        const val DEFAULT_ACCENT = 0xFFFFB900.toInt()
        const val DEFAULT_PAGE = 0xFFFFFFFF.toInt()
    }
}

/**
 * Appearance settings. Redmi-style light is the first-launch chassis and palette, while the accent,
 * toolbar and page colours remain independent so a custom theme can mix them. `mode` is
 * retained for older files and mirrors Light/Custom. Saved themes are named copies of
 * these values; nothing here leaves the library file.
 */
@Serializable
data class ThemeSettings(
    val mode: String = ThemeMode.LIGHT,
    val preset: String = ThemePreset.LIGHT,
    val accentArgb: Int = ThemePreset.accent(ThemePreset.LIGHT),
    val toolbarArgb: Int? = null,
    val pageArgb: Int = ThemePreset.page(ThemePreset.LIGHT),
    val saved: List<SavedTheme> = emptyList(),
) {
    /** The single value the palette resolver and Settings selector agree on. */
    val selectedPreset: String
        get() = when (ThemeMode.normalize(mode)) {
            ThemeMode.LIGHT -> ThemePreset.LIGHT
            ThemeMode.CUSTOM -> ThemePreset.CUSTOM
            else -> ThemePreset.normalize(preset)
        }

    val key: String get() = "$mode|$preset|$accentArgb|$toolbarArgb|$pageArgb"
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
    /** Floating tool dock, its position as a fraction of the workspace, and its groups. */
    val toolbarFloating: Boolean = false,
    val toolbarX: Float = 0.55f,
    val toolbarY: Float = 0.82f,
    val toolbarGroups: List<String> = DockGroups.all,
)

/** Toggleable sections of the tool dock; persisted so a slimmed dock survives a launch. */
object DockGroups {
    const val TOOLS = "tools"
    const val SIZE = "size"
    const val COLOR = "color"
    const val HISTORY = "history"
    const val MEDIA = "media"
    const val EXPORT = "export"
    const val EXTRAS = "extras"

    val all = listOf(TOOLS, SIZE, COLOR, HISTORY, MEDIA, EXPORT, EXTRAS)

    val labels = mapOf(
        TOOLS to "Drawing tools",
        SIZE to "Stroke size",
        COLOR to "Ink colours",
        HISTORY to "Undo and redo",
        MEDIA to "Media and voice",
        EXPORT to "Export",
        EXTRAS to "Calculator and assistant",
    )

    fun normalize(values: List<String>): List<String> =
        values.filter { it in all }.distinct().ifEmpty { all }
}

@Serializable
data class AppSettings(
    val paperStyle: String = PaperStyle.DOTS,
    /** Custom ink colours the user chose to keep, oldest first. */
    val savedColors: List<Int> = emptyList(),
    val ui: UiPrefs = UiPrefs(),
    val theme: ThemeSettings = ThemeSettings(),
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
