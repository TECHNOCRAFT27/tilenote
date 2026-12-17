package dev.tilenote.app.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tilenote.core.document.model.SavedTheme
import dev.tilenote.core.document.model.ThemePreset
import dev.tilenote.core.document.model.ThemeSettings

/** Material icon family the active preset asks for. */
enum class IconStyle { ROUNDED, OUTLINED, FILLED }

/** Resolved colours for one theme. `isDark` picks the Material colour scheme. */
data class Palette(
    val isDark: Boolean,
    val base: Color,
    val rail: Color,
    val panel: Color,
    val dock: Color,
    val raised: Color,
    val hairline: Color,
    val borderStrong: Color,
    val text: Color,
    val muted: Color,
    val faint: Color,
    val violet: Color,
    val violetDeep: Color,
    val violetWash: Color,
    val accent2: Color,
    val paper: Color,
    val paperEdge: Color,
    val danger: Color,
    val success: Color,
    val toolbar: Color,
    val iconStyle: IconStyle = IconStyle.ROUNDED,
    val chamfer: Boolean = false,
    val uppercaseBadges: Boolean = false,
    val microGrid: Boolean = false,
    val nebula: Boolean = false,
    val halftone: Boolean = false,
)

/**
 * Dynamic palette holder. Every existing `Ink.Panel` reference keeps working; the theme
 * composable swaps the palette and keys its content so the whole tree re-reads it.
 */
object Ink {
    var palette: Palette = Palettes.resolve(ThemeSettings())

    val Base get() = palette.base
    val Rail get() = palette.rail
    val Panel get() = palette.panel
    val Dock get() = palette.dock
    val Raised get() = palette.raised
    val Hairline get() = palette.hairline
    val BorderStrong get() = palette.borderStrong
    val Text get() = palette.text
    val Muted get() = palette.muted
    val Faint get() = palette.faint
    val Violet get() = palette.violet
    val VioletDeep get() = palette.violetDeep
    val VioletWash get() = palette.violetWash
    val Accent2 get() = palette.accent2
    val Paper get() = palette.paper
    val PaperEdge get() = palette.paperEdge
    val Danger get() = palette.danger
    val Success get() = palette.success
    val Toolbar get() = palette.toolbar
    val Chamfer get() = palette.chamfer
    val UppercaseBadges get() = palette.uppercaseBadges
    val MicroGrid get() = palette.microGrid
    val Nebula get() = palette.nebula
    val Halftone get() = palette.halftone
}

private data class Chassis(
    val dark: Boolean,
    val base: Long,
    val rail: Long,
    val panel: Long,
    val dock: Long,
    val raised: Long,
    val hairline: Long,
    val borderStrong: Long,
    val text: Long,
    val muted: Long,
    val faint: Long,
    val accent2: Long?,
    val paperEdge: Long,
    val iconStyle: IconStyle,
    val chamfer: Boolean = false,
    val uppercaseBadges: Boolean = false,
    val microGrid: Boolean = false,
    val nebula: Boolean = false,
    val halftone: Boolean = false,
)

object Palettes {
    private val pureBlack = Chassis(
        dark = true,
        base = 0xFF000000,
        rail = 0xFF08080A,
        panel = 0xFF0D0D0F,
        dock = 0xFF141418,
        raised = 0xFF1C1C22,
        hairline = 0xFF1F1F24,
        borderStrong = 0xFF2A2A34,
        text = 0xFFE9ECF4,
        muted = 0xFF9BA3B6,
        faint = 0xFF6B7387,
        accent2 = 0xFFC4B5FD,
        paperEdge = 0xFF1E1E24,
        iconStyle = IconStyle.ROUNDED,
    )
    private val anime = Chassis(
        dark = true,
        base = 0xFF0B0D17,
        rail = 0xFF080911,
        panel = 0xFF101322,
        dock = 0xFF15192E,
        raised = 0xFF1B2140,
        hairline = 0xFF2A2F4F,
        borderStrong = 0xFFFF6B9D,
        text = 0xFFEDF1FF,
        muted = 0xFFA3ADD4,
        faint = 0xFF7481AA,
        accent2 = 0xFF38BDF8,
        paperEdge = 0xFF232846,
        iconStyle = IconStyle.ROUNDED,
        halftone = true,
    )
    private val tokyo = Chassis(
        dark = true,
        base = 0xFF1A1B26,
        rail = 0xFF13141C,
        panel = 0xFF16161E,
        dock = 0xFF1F2335,
        raised = 0xFF24283B,
        hairline = 0xFF292E42,
        borderStrong = 0xFF7AA2F7,
        text = 0xFFC0CAF5,
        muted = 0xFF9AA5CE,
        faint = 0xFF565F89,
        accent2 = 0xFF7DCFFF,
        paperEdge = 0xFF292E42,
        iconStyle = IconStyle.OUTLINED,
    )
    private val hiphop = Chassis(
        dark = true,
        base = 0xFF0C0C0E,
        rail = 0xFF080809,
        panel = 0xFF121215,
        dock = 0xFF18181C,
        raised = 0xFF202024,
        hairline = 0xFF27272A,
        borderStrong = 0xFFF59E0B,
        text = 0xFFF5F5F4,
        muted = 0xFFA8A8AC,
        faint = 0xFF6E6E74,
        accent2 = 0xFFEF4444,
        paperEdge = 0xFF26262B,
        iconStyle = IconStyle.FILLED,
        uppercaseBadges = true,
    )
    private val gaming = Chassis(
        dark = true,
        base = 0xFF090A0F,
        rail = 0xFF06070A,
        panel = 0xFF0C0E16,
        dock = 0xFF10141F,
        raised = 0xFF151B29,
        hairline = 0xFF1B2333,
        borderStrong = 0xFF10B981,
        text = 0xFFD8F3E8,
        muted = 0xFF8FA8A2,
        faint = 0xFF5E736E,
        accent2 = 0xFF06B6D4,
        paperEdge = 0xFF1D2436,
        iconStyle = IconStyle.OUTLINED,
        chamfer = true,
        uppercaseBadges = true,
        microGrid = true,
    )
    private val cosmic = Chassis(
        dark = true,
        base = 0xFF070510,
        rail = 0xFF05040C,
        panel = 0xFF0D0A1D,
        dock = 0xFF140F2D,
        raised = 0xFF1B1538,
        hairline = 0xFF281E4D,
        borderStrong = 0xFF8B5CF6,
        text = 0xFFEDE9FE,
        muted = 0xFFA79BC9,
        faint = 0xFF6F6296,
        accent2 = 0xFFD946EF,
        paperEdge = 0xFF241D42,
        iconStyle = IconStyle.ROUNDED,
        nebula = true,
    )
    private val light = Chassis(
        dark = false,
        base = 0xFFF7F7F7,
        rail = 0xFFFFFFFF,
        panel = 0xFFFFFFFF,
        dock = 0xFFFFFFFF,
        raised = 0xFFF3F3F3,
        hairline = 0xFFEAEAEA,
        borderStrong = 0xFFD8D8D8,
        text = 0xFF202020,
        muted = 0xFF737373,
        faint = 0xFF9A9A9A,
        accent2 = 0xFFFFB900,
        paperEdge = 0xFFE6E6E6,
        iconStyle = IconStyle.ROUNDED,
    )

    private fun chassisFor(preset: String, toolbarPick: Color?): Chassis = when (preset) {
        ThemePreset.ANIME -> anime
        ThemePreset.TOKYO_NIGHT -> tokyo
        ThemePreset.HIPHOP -> hiphop
        ThemePreset.GAMING -> gaming
        ThemePreset.COSMIC_PURPLE -> cosmic
        ThemePreset.LIGHT -> light
        ThemePreset.CUSTOM -> if ((toolbarPick?.luminance() ?: 0f) < 0.5f) {
            pureBlack.copy(
                base = 0xFF0A0C11,
                rail = 0xFF121620,
                panel = 0xFF121620,
                dock = 0xFF1A202B,
                raised = 0xFF1A202B,
                hairline = 0xFF2A3140,
                borderStrong = 0xFF3A4252,
                iconStyle = IconStyle.ROUNDED,
            )
        } else {
            light.copy(dock = 0xFFF5F7FC)
        }
        else -> pureBlack
    }

    fun resolve(theme: ThemeSettings): Palette {
        val preset = theme.selectedPreset
        val toolbarPick = theme.toolbarArgb?.let(::Color)
        val c = chassisFor(preset, toolbarPick)
        val accent = Color(theme.accentArgb)
        val panel = Color(c.panel)
        val toolbar = when {
            toolbarPick == null -> Color(c.dock)
            preset == ThemePreset.CUSTOM -> toolbarPick
            c.dark -> blend(Color(c.dock), toolbarPick, 0.55f)
            else -> blend(Color(c.dock), toolbarPick, 0.42f)
        }
        return Palette(
            isDark = c.dark,
            base = Color(c.base),
            rail = Color(c.rail),
            panel = panel,
            dock = Color(c.dock),
            raised = Color(c.raised),
            hairline = Color(c.hairline),
            borderStrong = Color(c.borderStrong),
            text = Color(c.text),
            muted = Color(c.muted),
            faint = Color(c.faint),
            violet = accent,
            violetDeep = if (c.dark) blend(accent, Color.Black, 0.32f) else blend(accent, Color.Black, 0.18f),
            violetWash = blend(panel, accent, if (c.dark) 0.22f else 0.16f),
            accent2 = Color(c.accent2 ?: theme.accentArgb.toLong()),
            paper = Color(theme.pageArgb),
            paperEdge = Color(c.paperEdge),
            danger = if (c.dark) Color(0xFFFF9B9B) else Color(0xFFB3261E),
            success = if (c.dark) Color(0xFF8FD3B6) else Color(0xFF1E7A52),
            toolbar = toolbar,
            iconStyle = c.iconStyle,
            chamfer = c.chamfer,
            uppercaseBadges = c.uppercaseBadges,
            microGrid = c.microGrid,
            nebula = c.nebula,
            halftone = c.halftone,
        )
    }

    fun blend(from: Color, to: Color, fraction: Float): Color {
        val t = fraction.coerceIn(0f, 1f)
        return Color(
            red = from.red + (to.red - from.red) * t,
            green = from.green + (to.green - from.green) * t,
            blue = from.blue + (to.blue - from.blue) * t,
            alpha = from.alpha + (to.alpha - from.alpha) * t,
        )
    }

    /** Text/guide colour that stays visible on a tinted paper. */
    fun inkOn(paper: Color, amount: Float): Color =
        if (paper.luminance() > 0.5f) blend(paper, Color.Black, amount) else blend(paper, Color.White, amount)

    /** Presets offered in Settings; the first item is the stock violet. */
    val accents = listOf(
        SavedTheme.DEFAULT_ACCENT,
        0xFF3B5BDB.toInt(),
        0xFF0F8B8D.toInt(),
        0xFF2F6B3F.toInt(),
        0xFFB7791F.toInt(),
        0xFFC2544D.toInt(),
        0xFFB23A6B.toInt(),
        0xFF5E6A7C.toInt(),
    )

    val toolbars = listOf(
        0xFF121620.toInt(),
        0xFF1D2432.toInt(),
        0xFF2B2338.toInt(),
        0xFF14303A.toInt(),
        0xFF2E2A22.toInt(),
        0xFFF5F1E6.toInt(),
        0xFFE9EEF7.toInt(),
    )

    val pages = listOf(
        SavedTheme.DEFAULT_PAGE,
        0xFFFFFDF7.toInt(),
        0xFFF1E9D6.toInt(),
        0xFFE8F1EC.toInt(),
        0xFFE9EEF8.toInt(),
        0xFF2A2E38.toInt(),
    )
}

object Metrics {
    val RailWidth = 60.dp
    val SidebarWidth = 240.dp
    val SidebarMinWidth = 208.dp
    val SidebarMaxWidth = 320.dp
    /** Kept for older call sites; the unified sidebar supersedes the split columns. */
    val FoldersWidth = 240.dp
    val FoldersMinWidth = 160.dp
    val FoldersMaxWidth = 300.dp
    val PagesWidth = 296.dp
    val PagesMinWidth = 248.dp
    val PagesMaxWidth = 420.dp
    val Breakpoint = 900.dp
    val TouchTarget = 48.dp
    val TopBarHeight = 44.dp
    val PanelHeaderHeight = 46.dp
    val DockHeight = 52.dp
    val MinTileWidth = 220.dp
    val IconRail = 20.dp
    val IconDock = 22.dp
}

/** Cyber Gaming cuts its corners; every other preset rounds them. */
fun inkShape(radius: Dp): Shape =
    if (Ink.Chamfer) CutCornerShape(radius) else RoundedCornerShape(radius)

/**
 * Very low-contrast ambient texture for the two decorated presets. It sits behind the
 * app content, so it never competes with ink, text or controls.
 */
@Composable
fun ThemeTexture(modifier: Modifier = Modifier) {
    if (!Ink.MicroGrid && !Ink.Nebula && !Ink.Halftone) return
    val accent = Ink.Violet
    val accent2 = Ink.Accent2
    Canvas(modifier) {
        if (Ink.Nebula) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.copy(alpha = 0.13f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.08f),
                    radius = size.maxDimension * 0.55f,
                ),
                radius = size.maxDimension * 0.55f,
                center = Offset(size.width * 0.85f, size.height * 0.08f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent2.copy(alpha = 0.10f), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.92f),
                    radius = size.maxDimension * 0.5f,
                ),
                radius = size.maxDimension * 0.5f,
                center = Offset(size.width * 0.1f, size.height * 0.92f),
            )
        }
        if (Ink.MicroGrid) {
            val step = 32.dp.toPx()
            var x = 0f
            while (x <= size.width) {
                drawLine(
                    color = accent.copy(alpha = 0.045f),
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = 1f,
                )
                x += step
            }
            var y = 0f
            while (y <= size.height) {
                drawLine(
                    color = accent.copy(alpha = 0.045f),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1f,
                )
                y += step
            }
        }
        if (Ink.Halftone) {
            val step = 18.dp.toPx()
            var y = step / 2f
            var row = 0
            while (y <= size.height) {
                var x = if (row % 2 == 0) step / 2f else step
                while (x <= size.width) {
                    drawCircle(
                        color = accent.copy(alpha = 0.05f),
                        radius = 1.3f,
                        center = Offset(x, y),
                    )
                    x += step
                }
                y += step
                row++
            }
        }
    }
}

private fun colourScheme(palette: Palette) = if (palette.isDark) {
    darkColorScheme(
        primary = palette.violet,
        onPrimary = Color(0xFF14102B),
        primaryContainer = palette.violetDeep,
        onPrimaryContainer = palette.text,
        secondary = palette.violet,
        onSecondary = Color(0xFF14102B),
        background = palette.base,
        onBackground = palette.text,
        surface = palette.panel,
        onSurface = palette.text,
        surfaceVariant = palette.raised,
        onSurfaceVariant = palette.muted,
        outline = palette.hairline,
        outlineVariant = palette.hairline,
        error = palette.danger,
        onError = Color(0xFF2A0F12),
    )
} else {
    lightColorScheme(
        primary = palette.violetDeep,
        onPrimary = Color.White,
        primaryContainer = palette.violetWash,
        onPrimaryContainer = palette.text,
        secondary = palette.violetDeep,
        onSecondary = Color.White,
        background = palette.base,
        onBackground = palette.text,
        surface = palette.panel,
        onSurface = palette.text,
        surfaceVariant = palette.raised,
        onSurfaceVariant = palette.muted,
        outline = palette.hairline,
        outlineVariant = palette.hairline,
        error = palette.danger,
        onError = Color.White,
    )
}

private val typography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 23.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.1.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.5.sp,
    ),
)

/**
 * Applies one theme. The `key` is deliberate: swapping the palette is a global change,
 * so a new key guarantees every subtree re-reads the `Ink` getters instead of being
 * skipped by Compose's stability checks.
 */
@Composable
fun TileNoteTheme(
    theme: ThemeSettings = ThemeSettings(),
    content: @Composable () -> Unit,
) {
    val palette = remember(theme.key) { Palettes.resolve(theme) }
    Ink.palette = palette
    key(theme.key) {
        MaterialTheme(colorScheme = colourScheme(palette), typography = typography, content = content)
    }
}
