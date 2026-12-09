package dev.tilenote.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Graphite chrome, violet accent, warm paper. */
object Ink {
    val Base = Color(0xFF0A0C11)
    val Panel = Color(0xFF121620)
    val Raised = Color(0xFF1A202B)
    val Hairline = Color(0xFF2A3140)
    val Text = Color(0xFFE9ECF4)
    val Muted = Color(0xFF9BA3B6)
    val Faint = Color(0xFF6B7387)
    val Violet = Color(0xFFA08CFF)
    val VioletDeep = Color(0xFF5B45E0)
    val VioletWash = Color(0xFF221D3A)
    val Paper = Color(0xFFF4EFE3)
    val PaperEdge = Color(0xFFDED5C3)
    val Danger = Color(0xFFFF9B9B)
    val Success = Color(0xFF8FD3B6)
}

object Metrics {
    val RailWidth = 64.dp
    val FoldersWidth = 208.dp
    val FoldersMinWidth = 160.dp
    val FoldersMaxWidth = 300.dp
    val PagesWidth = 296.dp
    val PagesMinWidth = 248.dp
    val PagesMaxWidth = 420.dp
    val Breakpoint = 900.dp
    val TouchTarget = 48.dp
    val TopBarHeight = 54.dp
    val PanelHeaderHeight = 46.dp
    val DockHeight = 66.dp
    val MinTileWidth = 220.dp
}

private val scheme = darkColorScheme(
    primary = Ink.Violet,
    onPrimary = Color(0xFF14102B),
    primaryContainer = Ink.VioletDeep,
    onPrimaryContainer = Ink.Text,
    secondary = Ink.Violet,
    onSecondary = Color(0xFF14102B),
    background = Ink.Base,
    onBackground = Ink.Text,
    surface = Ink.Panel,
    onSurface = Ink.Text,
    surfaceVariant = Ink.Raised,
    onSurfaceVariant = Ink.Muted,
    outline = Ink.Hairline,
    outlineVariant = Ink.Hairline,
    error = Ink.Danger,
    onError = Color(0xFF2A0F12),
)

private val typography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.3).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Serif,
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

@Composable
fun TileNoteTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}
