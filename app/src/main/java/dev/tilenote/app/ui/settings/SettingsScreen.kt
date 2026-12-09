package dev.tilenote.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.components.GlyphButton
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.core.document.model.PaperStyle

@Composable
fun SettingsScreen(state: UiState, vm: WorkspaceViewModel) {
    var confirmClear by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(Ink.Base)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GlyphButton(
                glyph = Glyph.BACK,
                description = "Back to workspace",
                onClick = vm::showWorkspace,
                size = 40.dp,
                tint = Ink.Text,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = Ink.Text,
            )
        }
        HorizontalDivider(color = Ink.Hairline)
        Box(Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 760.dp)
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                item {
                    SettingsCard("Paper") {
                        Text(
                            text = "Every page uses the same guide. Changing it redraws all " +
                                "pages; existing ink stays where it is.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink.Muted,
                        )
                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            PaperStyle.all.forEach { style ->
                                PaperOption(
                                    style = style,
                                    selected = state.library.settings.paperStyle == style,
                                    onClick = { vm.setPaperStyle(style) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
                item {
                    SettingsCard("Storage") {
                        Text(
                            text = "Library file",
                            style = MaterialTheme.typography.labelSmall,
                            color = Ink.Muted,
                        )
                        Spacer(Modifier.height(4.dp))
                        SelectionContainer {
                            Text(
                                text = state.storePath,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 12.sp,
                                ),
                                color = Ink.Text,
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "${state.library.notebooks.size} notebooks · " +
                                "${state.library.pageCount} pages · saved after every change",
                            style = MaterialTheme.typography.labelMedium,
                            color = Ink.Muted,
                        )
                        if (state.saveError != null) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = state.saveError,
                                style = MaterialTheme.typography.labelMedium,
                                color = Ink.Danger,
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(
                            onClick = { confirmClear = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink.Danger),
                            border = BorderStroke(1.dp, Ink.Danger.copy(alpha = 0.4f)),
                        ) {
                            Text("Clear library")
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Removes every notebook, page and imported file from this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink.Muted,
                        )
                    }
                }
                item {
                    SettingsCard("Workspace") {
                        AboutRow("Panels", "Up to four pages side by side")
                        AboutRow("Layout", "Auto · Main · Grid, resizable splits")
                        AboutRow("Undo", "Per panel")
                        AboutRow("Zoom", "10% – 600%, page centred")
                        AboutRow("Sidebars", "Folders and pages, remembered")
                    }
                }
                item {
                    SettingsCard("About") {
                        AboutRow("Version", "0.1.0 · M1")
                        AboutRow("Licence", "GPL-3.0-or-later")
                        AboutRow("Drawing", "Custom Android View")
                        AboutRow("Shell", "Jetpack Compose")
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No account, no sync, no telemetry. Notes live in this app's " +
                                "private storage and are never uploaded.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink.Muted,
                        )
                    }
                }
                item {
                    Text(
                        text = "TileNote M1 · offline-first prototype",
                        style = MaterialTheme.typography.labelSmall,
                        color = Ink.Muted.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear this library?") },
            text = {
                Text(
                    "Every notebook, page and imported file is deleted from this device. " +
                        "Exports you already saved elsewhere are not affected. This cannot be undone.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClear = false
                        vm.clearLibrary()
                    },
                ) {
                    Text("Clear everything", color = Ink.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) {
                    Text("Cancel", color = Ink.Muted)
                }
            },
            containerColor = Ink.Panel,
            titleContentColor = Ink.Text,
            textContentColor = Ink.Muted,
        )
    }
}

@Composable
private fun PaperOption(
    style: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Ink.VioletWash else Ink.Raised)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Ink.Violet else Ink.Hairline,
                shape = RoundedCornerShape(12.dp),
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "${PaperStyle.label(style)} paper" }
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PaperPreview(style, Modifier.fillMaxWidth().height(58.dp))
        Spacer(Modifier.height(8.dp))
        Text(
            text = PaperStyle.label(style),
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Ink.Violet else Ink.Text,
        )
    }
}

@Composable
private fun PaperPreview(style: String, modifier: Modifier = Modifier) {
    Canvas(modifier.clip(RoundedCornerShape(5.dp)).background(Ink.Paper)) {
        when (PaperStyle.normalize(style)) {
            PaperStyle.DOTS -> {
                var y = size.height * 0.22f
                while (y < size.height) {
                    var x = size.width * 0.12f
                    while (x < size.width) {
                        drawCircle(Color(0xFFD8CFBD), 1.7f, Offset(x, y))
                        x += size.width * 0.16f
                    }
                    y += size.height * 0.28f
                }
            }
            PaperStyle.RULED -> {
                var y = size.height * 0.3f
                while (y < size.height) {
                    drawLine(
                        color = Color(0xFFDCD3C2),
                        start = Offset(size.width * 0.08f, y),
                        end = Offset(size.width * 0.92f, y),
                        strokeWidth = 1.4f,
                    )
                    y += size.height * 0.26f
                }
            }
            else -> Unit
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Ink.Panel)
            .border(1.dp, Ink.Hairline, RoundedCornerShape(18.dp))
            .padding(20.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = Ink.Violet,
        )
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun AboutRow(label: String, value: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = Ink.Muted,
        )
        Spacer(Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = Ink.Text,
            textAlign = TextAlign.End,
        )
    }
}
