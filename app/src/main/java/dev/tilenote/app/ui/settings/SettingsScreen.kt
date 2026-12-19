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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.assistant.AssistantSettings
import dev.tilenote.app.ui.components.GlyphButton
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.app.ui.theme.Palettes
import dev.tilenote.core.document.model.DockGroups
import dev.tilenote.core.document.model.PaperStyle
import dev.tilenote.core.document.model.SavedTheme
import dev.tilenote.core.document.model.ThemeMode
import dev.tilenote.core.document.model.ThemePreset
import dev.tilenote.core.document.model.ThemeSettings

@Composable
fun SettingsScreen(
    state: UiState,
    vm: WorkspaceViewModel,
    scrollState: LazyListState,
) {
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
                state = scrollState,
                modifier = Modifier
                    .fillMaxHeight()
                    .widthIn(max = 680.dp)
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
                    SettingsCard("Appearance") {
                        Text(
                            text = "Six dark presets and two free-form modes. The preset picks " +
                                "the chassis, icon family and default accent; the colours below " +
                                "can still be tuned and saved as your own theme.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink.Muted,
                        )
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = "Preset",
                            style = MaterialTheme.typography.labelSmall,
                            color = Ink.Violet,
                        )
                        Spacer(Modifier.height(8.dp))
                        ThemePreset.all.chunked(2).forEach { row ->
                            Row(
                                Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                row.forEach { preset ->
                                    ThemePresetCard(
                                        preset = preset,
                                        selected = state.theme.selectedPreset == preset,
                                        onClick = { vm.selectThemePreset(preset) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Custom derives its chassis from the toolbar colour: " +
                                "a light toolbar gives a light workspace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink.Faint,
                        )
                        Spacer(Modifier.height(14.dp))
                        Text("Accent", style = MaterialTheme.typography.labelSmall, color = Ink.Violet)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Palettes.accents.forEach { argb ->
                                ThemeSwatch(
                                    argb = argb,
                                    label = "Accent",
                                    selected = state.theme.accentArgb == argb,
                                    onClick = { vm.setAccent(argb) },
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Toolbar", style = MaterialTheme.typography.labelSmall, color = Ink.Violet)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ThemeSwatch(
                                argb = state.theme.toolbarArgb ?: Ink.Panel.toArgb(),
                                label = "Follow the panel colour",
                                selected = state.theme.toolbarArgb == null,
                                onClick = { vm.setToolbarColor(null) },
                                follow = true,
                            )
                            Palettes.toolbars.forEach { argb ->
                                ThemeSwatch(
                                    argb = argb,
                                    label = "Toolbar",
                                    selected = state.theme.toolbarArgb == argb,
                                    onClick = { vm.setToolbarColor(argb) },
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text("Page", style = MaterialTheme.typography.labelSmall, color = Ink.Violet)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Palettes.pages.forEach { argb ->
                                ThemeSwatch(
                                    argb = argb,
                                    label = "Page",
                                    selected = state.theme.pageArgb == argb,
                                    onClick = { vm.setPageColor(argb) },
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(color = Ink.Hairline)
                        Spacer(Modifier.height(12.dp))
                        SavedThemes(vm = vm, saved = state.theme.saved)
                    }
                }
                item {
                    SettingsCard("Dock") {
                        ToggleRow(
                            label = "Floating toolbar",
                            detail = "Drag it by its handle. The position is remembered.",
                            checked = state.uiPrefs.toolbarFloating,
                            onToggle = vm::toggleFloatingToolbar,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Show these sections in the dock:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink.Muted,
                        )
                        Spacer(Modifier.height(4.dp))
                        DockGroups.all.forEach { group ->
                            ToggleRow(
                                label = DockGroups.labels[group] ?: group,
                                detail = null,
                                checked = group in state.uiPrefs.toolbarGroups,
                                onToggle = { vm.toggleToolbarGroup(group) },
                            )
                        }
                    }
                }
                item {
                    BridgeSettingsCard(state, vm)
                }
                item {
                    AssistantSettingsCard()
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
                        AboutRow("Theme", "Dark, light or custom · saved presets")
                        AboutRow("Dock", "Docked or floating · sections toggleable")
                        AboutRow("Tools", "Calculator, assistant, image editing")
                    }
                }
                item {
                    SettingsCard("About") {
                        AboutRow("Version", "0.2.0 · M2")
                        AboutRow("Licence", "GPL-3.0-or-later")
                        AboutRow("Drawing", "Custom Android View")
                        AboutRow("Shell", "Jetpack Compose")
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "No account, no sync, no telemetry. Notes live in this app's " +
                                "private storage and are never uploaded. An external assistant " +
                                "is opt-in and only contacted when you ask it a question.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Ink.Muted,
                        )
                    }
                }
                item {
                    Text(
                        text = "TileNote M2 · offline-first notebook",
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

@Composable
private fun ThemePresetCard(
    preset: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val mode = when (preset) {
        ThemePreset.LIGHT -> ThemeMode.LIGHT
        ThemePreset.CUSTOM -> ThemeMode.CUSTOM
        else -> ThemeMode.DARK
    }
    val sample = ThemeSettings(
        mode = mode,
        preset = preset,
        accentArgb = ThemePreset.accent(preset),
        pageArgb = ThemePreset.page(preset),
    )
    val palette = Palettes.resolve(sample)
    Column(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.base)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) palette.violet else Ink.Hairline,
                shape = RoundedCornerShape(10.dp),
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "${ThemePreset.label(preset)} theme" }
            .padding(9.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                palette.panel,
                palette.dock,
                palette.raised,
                palette.violet,
                palette.paper,
            ).forEach { colour ->
                Box(
                    Modifier
                        .size(13.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(colour)
                        .border(1.dp, palette.hairline, RoundedCornerShape(4.dp)),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = ThemePreset.label(preset),
            style = MaterialTheme.typography.labelMedium,
            color = palette.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun SettingChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) Ink.VioletWash else Ink.Raised)
            .border(
                width = if (selected) 1.5.dp else 1.dp,
                color = if (selected) Ink.Violet else Ink.Hairline,
                shape = RoundedCornerShape(8.dp),
            )
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) Ink.Violet else Ink.Text,
        )
    }
}

@Composable
private fun ThemeSwatch(
    argb: Int,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    follow: Boolean = false,
) {
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = "$label colour" },
        contentAlignment = Alignment.Center,
    ) {
        if (follow) {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Ink.Panel)
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) Ink.Violet else Ink.Hairline,
                        shape = RoundedCornerShape(7.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text("A", style = MaterialTheme.typography.labelMedium, color = Ink.Muted)
            }
        } else {
            Box(
                Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(argb))
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) Ink.Violet else Ink.Hairline,
                        shape = RoundedCornerShape(7.dp),
                    ),
            )
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    detail: String?,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(if (checked) Ink.VioletWash else Color.Transparent)
                .border(
                    1.dp,
                    if (checked) Ink.Violet else Ink.Hairline,
                    RoundedCornerShape(5.dp),
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                androidx.compose.foundation.Canvas(Modifier.size(12.dp)) {
                    drawLine(
                        color = Ink.Violet,
                        start = Offset(size.width * 0.12f, size.height * 0.55f),
                        end = Offset(size.width * 0.42f, size.height * 0.85f),
                        strokeWidth = 2.2f,
                    )
                    drawLine(
                        color = Ink.Violet,
                        start = Offset(size.width * 0.42f, size.height * 0.85f),
                        end = Offset(size.width * 0.9f, size.height * 0.2f),
                        strokeWidth = 2.2f,
                    )
                }
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Ink.Text)
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = Ink.Muted)
            }
        }
    }
}

@Composable
private fun SavedThemes(vm: WorkspaceViewModel, saved: List<SavedTheme>) {
    var name by remember { mutableStateOf("") }
    Text(
        text = "Saved themes",
        style = MaterialTheme.typography.labelSmall,
        color = Ink.Violet,
    )
    Spacer(Modifier.height(6.dp))
    if (saved.isEmpty()) {
        Text(
            text = "No saved theme yet. Tune the colours above, give them a name and save.",
            style = MaterialTheme.typography.bodySmall,
            color = Ink.Muted,
        )
    } else {
        saved.forEach { theme ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(theme.accentArgb)),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = theme.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink.Text,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                TextButton(onClick = { vm.applyTheme(theme.id) }) {
                    Text("Apply", color = Ink.Violet)
                }
                TextButton(onClick = { vm.deleteTheme(theme.id) }) {
                    Text("Delete", color = Ink.Muted)
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            singleLine = true,
            label = { Text("Theme name") },
            textStyle = MaterialTheme.typography.bodyMedium,
            colors = settingsFieldColors(),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        OutlinedButton(
            onClick = {
                vm.saveTheme(name)
                name = ""
            },
            enabled = name.isNotBlank(),
        ) {
            Text("Save")
        }
    }
}

@Composable
private fun BridgeSettingsCard(state: UiState, vm: WorkspaceViewModel) {
    var url by remember { mutableStateOf(state.bridgeUrl) }
    var confirmPull by remember { mutableStateOf(false) }
    val failed = state.bridgeStatus.startsWith("Push failed") || state.bridgeStatus.startsWith("Pull failed")

    SettingsCard("Bridge & file exchange") {
        Text(
            text = "Exchange this library and its images, audio and exports with the TileNote " +
                "desktop companion on your laptop. The bridge runs on your own Wi-Fi; nothing " +
                "is sent anywhere else, and only when you press a button below.",
            style = MaterialTheme.typography.bodyMedium,
            color = Ink.Muted,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = url,
            onValueChange = { url = it.trim().take(200) },
            singleLine = true,
            label = { Text("Bridge address") },
            placeholder = { Text("http://192.168.1.20:8787") },
            textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            colors = settingsFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { vm.bridgePush(url) },
                enabled = !state.bridgeBusy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink.Text),
                border = BorderStroke(1.dp, Ink.Hairline),
            ) {
                Text(if (state.bridgeBusy) "Working…" else "Push to laptop")
            }
            OutlinedButton(
                onClick = { confirmPull = true },
                enabled = !state.bridgeBusy,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Ink.Text),
                border = BorderStroke(1.dp, Ink.Hairline),
            ) {
                Text("Pull latest")
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = state.bridgeStatus.ifBlank {
                "On the laptop run python3 bridge/server.py, then open the printed address " +
                    "for the Virtual Office dashboard and /desktop/ for the companion app."
            },
            style = MaterialTheme.typography.bodySmall,
            color = when {
                state.bridgeBusy -> Ink.Violet
                failed -> Ink.Danger
                state.bridgeStatus.startsWith("Pulled") || state.bridgeStatus.startsWith("Library") -> Ink.Success
                else -> Ink.Muted
            },
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Pushing never changes this tablet. Pulling replaces the library on this " +
                "tablet with the newest one on the bridge; media placed on the desktop is " +
                "downloaded into app-private storage automatically.",
            style = MaterialTheme.typography.labelSmall,
            color = Ink.Faint,
        )
    }

    if (confirmPull) {
        AlertDialog(
            onDismissRequest = { confirmPull = false },
            title = { Text("Pull from the bridge?") },
            text = {
                Text(
                    "The library on this tablet will be replaced by the newest library.json on " +
                        "the bridge. Push first if you want to keep the current pages.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmPull = false
                        vm.bridgePull(url)
                    },
                ) {
                    Text("Pull and replace", color = Ink.Violet)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmPull = false }) {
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
private fun AssistantSettingsCard() {
    val context = LocalContext.current
    val settings = remember { AssistantSettings(context) }
    var endpoint by remember { mutableStateOf(settings.endpoint) }
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(settings.model) }
    var hasKey by remember { mutableStateOf(settings.apiKey.isNotBlank()) }
    var configured by remember { mutableStateOf(settings.isConfigured) }
    var host by remember { mutableStateOf(settings.host) }
    var notice by remember { mutableStateOf<String?>(null) }

    SettingsCard("Assistant (optional)") {
        Text(
            text = "On-device answers work with no setup. To use an external model, point " +
                "the app at an OpenAI-compatible HTTPS endpoint. The key is stored in this " +
                "app's private preferences, never in the notebook file, and is only sent to " +
                "that endpoint when you press Ask model.",
            style = MaterialTheme.typography.bodyMedium,
            color = Ink.Muted,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = endpoint,
            onValueChange = { endpoint = it.trim().take(300) },
            singleLine = true,
            label = { Text("HTTPS endpoint") },
            placeholder = { Text("https://api.example.com/v1/chat/completions") },
            textStyle = MaterialTheme.typography.bodyMedium,
            colors = settingsFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = key,
            onValueChange = { key = it.take(300) },
            singleLine = true,
            label = { Text(if (hasKey) "API key (saved)" else "API key") },
            placeholder = { Text(if (hasKey) "Leave blank to keep the saved key" else "Required") },
            textStyle = MaterialTheme.typography.bodyMedium,
            visualTransformation = PasswordVisualTransformation(),
            colors = settingsFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = model,
            onValueChange = { model = it.trim().take(120) },
            singleLine = true,
            label = { Text("Model") },
            textStyle = MaterialTheme.typography.bodyMedium,
            colors = settingsFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = {
                    settings.endpoint = endpoint
                    settings.model = model.ifBlank { AssistantSettings.DEFAULT_MODEL }
                    if (key.isNotBlank()) settings.apiKey = key
                    key = ""
                    hasKey = settings.apiKey.isNotBlank()
                    configured = settings.isConfigured
                    host = settings.host
                    notice = if (configured) {
                        "Saved. External answers are available."
                    } else {
                        "Saved, but an HTTPS endpoint and a key are both required."
                    }
                },
            ) {
                Text("Save assistant settings")
            }
            if (hasKey) {
                Spacer(Modifier.width(8.dp))
                TextButton(onClick = {
                    settings.clearKey()
                    hasKey = false
                    configured = false
                    notice = "Key removed. The assistant stays on-device."
                }) {
                    Text("Remove key", color = Ink.Danger)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (configured) {
                "Configured · $host. Only questions you send leave this device."
            } else {
                "Not configured · on-device assistant only."
            },
            style = MaterialTheme.typography.labelMedium,
            color = if (configured) Ink.Success else Ink.Muted,
        )
        if (notice != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = notice!!,
                style = MaterialTheme.typography.bodySmall,
                color = Ink.Muted,
            )
        }
    }
}

@Composable
private fun settingsFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Ink.Text,
    unfocusedTextColor = Ink.Text,
    cursorColor = Ink.Violet,
    focusedBorderColor = Ink.Violet,
    unfocusedBorderColor = Ink.Hairline,
)
