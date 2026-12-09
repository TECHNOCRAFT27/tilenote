package dev.tilenote.app.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.components.GlyphButton
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.GlyphIcon
import dev.tilenote.app.ui.theme.Ink

/**
 * The folder column. Folders are derived from the notebook subject, which keeps the
 * document schema unchanged while still giving the three-area reference layout.
 */
@Composable
fun FolderSidebar(
    state: UiState,
    vm: WorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val groups = state.library.notebooks
        .groupBy { it.subject.ifBlank { "Unfiled" } }
        .toList()
        .sortedBy { it.first.lowercase() }

    Column(modifier.fillMaxHeight().background(Ink.Panel)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 10.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Folders",
                    style = MaterialTheme.typography.titleLarge,
                    color = Ink.Text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${state.library.notebooks.size} notebooks · " +
                        "${state.library.pageCount} pages",
                    style = MaterialTheme.typography.labelSmall,
                    color = Ink.Muted,
                )
            }
            GlyphButton(
                glyph = Glyph.PLUS,
                description = "New notebook",
                onClick = vm::addNotebook,
                size = 36.dp,
                tint = Ink.Violet,
            )
        }

        LazyColumn(Modifier.weight(1f)) {
            item {
                FolderRow(
                    label = "All notes",
                    count = state.library.notebooks.size,
                    glyph = Glyph.LIBRARY,
                    selected = state.selectedSubject == null,
                    onClick = { vm.setSubject(null) },
                )
            }
            groups.forEach { (subject, notebooks) ->
                item(key = subject) {
                    FolderRow(
                        label = subject,
                        count = notebooks.size,
                        glyph = Glyph.FOLDER,
                        selected = state.selectedSubject == subject,
                        onClick = { vm.setSubject(subject) },
                    )
                }
            }
            if (groups.isEmpty()) {
                item {
                    Text(
                        text = "No notebooks yet. Create one to start writing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Ink.Muted,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
                    )
                }
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (state.saveError == null) Ink.Success else Ink.Danger),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = state.saveError ?: "Local files · no cloud",
                style = MaterialTheme.typography.labelSmall,
                color = if (state.saveError == null) Ink.Muted else Ink.Danger,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FolderRow(
    label: String,
    count: Int,
    glyph: Glyph,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(if (selected) Ink.VioletWash else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(if (selected) Ink.Violet else Color.Transparent),
        )
        Spacer(Modifier.width(14.dp))
        GlyphIcon(
            glyph = glyph,
            tint = if (selected) Ink.Violet else Ink.Muted,
            modifier = Modifier.size(17.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) Ink.Text else Ink.Text.copy(alpha = 0.82f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Ink.Violet else Ink.Faint,
            modifier = Modifier.padding(end = 14.dp),
        )
    }
}
