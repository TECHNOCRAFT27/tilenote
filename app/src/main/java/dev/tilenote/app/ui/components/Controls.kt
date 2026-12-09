package dev.tilenote.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.GlyphIcon
import dev.tilenote.app.ui.theme.Ink

/** A square, touch-friendly icon action with a real content description. */
@Composable
fun GlyphButton(
    glyph: Glyph,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    size: Dp = 44.dp,
    tint: Color? = null,
    selectedBackground: Color = Ink.VioletWash,
) {
    val resolvedTint = tint ?: when {
        !enabled -> Ink.Muted.copy(alpha = 0.38f)
        selected -> Ink.Violet
        else -> Ink.Muted
    }
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) selectedBackground else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(glyph = glyph, tint = resolvedTint, modifier = Modifier.size(size * 0.48f))
    }
}

@Composable
fun DockLabel(text: String, modifier: Modifier = Modifier, color: Color = Ink.Faint) {
    Text(
        text = text,
        style = androidx.compose.material3.MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}
