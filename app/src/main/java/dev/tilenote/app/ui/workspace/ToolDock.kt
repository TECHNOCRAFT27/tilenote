package dev.tilenote.app.ui.workspace

import android.graphics.Color as AndroidColor
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.tilenote.app.export.ExportFormat
import dev.tilenote.app.export.PageExporter
import dev.tilenote.app.ui.InkArgb
import dev.tilenote.app.ui.StrokeRange
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.components.GlyphButton
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.GlyphIcon
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.app.ui.theme.Metrics
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.ToolKind
import dev.tilenote.core.document.model.ToolSizes
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The writing toolbar: tools, three sizes, the palette for the active tool, undo/redo,
 * media insertion and export. It scrolls horizontally on narrow tiles rather than hiding
 * actions behind an overflow menu.
 */
@Composable
fun ToolDock(
    state: UiState,
    vm: WorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importMedia(it, ElementKind.IMAGE) }
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { vm.importMedia(it, ElementKind.AUDIO) }
    }
    val pdfExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        uri?.let { vm.export(ExportFormat.PDF, it) }
    }
    val pngExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        uri?.let { vm.export(ExportFormat.PNG, it) }
    }

    var linkDialog by remember { mutableStateOf(false) }
    var colorPicker by remember { mutableStateOf(false) }
    var exportMenu by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val palette = InkArgb.paletteFor(if (state.tool == ToolKind.ERASER) ToolKind.PEN else state.tool)
    val savedColors = state.library.settings.savedColors

    Column(modifier.fillMaxWidth().background(Ink.Panel)) {
        HorizontalDivider(color = Ink.Hairline)
        Box(
            Modifier
                .fillMaxWidth()
                .height(Metrics.DockHeight)
                .horizontalScroll(scroll),
        ) {
            Row(
                Modifier
                    .height(Metrics.DockHeight)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ToolButton(Glyph.PEN, "Pen", state.tool == ToolKind.PEN) { vm.setTool(ToolKind.PEN) }
                ToolButton(Glyph.PENCIL, "Pencil", state.tool == ToolKind.PENCIL) { vm.setTool(ToolKind.PENCIL) }
                ToolButton(Glyph.HIGHLIGHTER, "Highlighter", state.tool == ToolKind.MARKER) { vm.setTool(ToolKind.MARKER) }
                ToolButton(Glyph.ERASER, "Eraser", state.tool == ToolKind.ERASER) { vm.setTool(ToolKind.ERASER) }

                DockDivider()

                if (state.tool == ToolKind.ERASER) {
                    ToolSizes.eraser.forEachIndexed { index, radius ->
                        SizeDot(
                            diameter = (6 + index * 6).dp,
                            selected = state.eraserIndex == index,
                            description = "Eraser size ${ToolSizes.names[index]}",
                            onClick = { vm.setEraserIndex(index) },
                        )
                    }
                } else {
                    ToolSizes.pen.forEachIndexed { index, _ ->
                        SizeDot(
                            diameter = (6 + index * 5).dp,
                            selected = state.strokeWidthOverride == null && state.sizeIndex == index,
                            description = "${ToolSizes.names[index]} stroke",
                            onClick = { vm.setSizeIndex(index) },
                        )
                    }
                    ThicknessSlider(
                        value = state.strokeWidth,
                        range = StrokeRange.forTool(state.tool),
                        onChange = vm::setStrokeWidth,
                    )
                }

                ToolSummary(state)

                DockDivider()

                palette.forEach { swatch ->
                    ColorDot(
                        argb = swatch.argb,
                        name = swatch.name,
                        selected = state.colorArgb == swatch.argb && state.tool != ToolKind.ERASER,
                        onClick = {
                            if (state.tool == ToolKind.ERASER) vm.setTool(ToolKind.PEN)
                            vm.setColor(swatch.argb)
                        },
                    )
                }
                CustomColorDot(
                    argb = state.colorArgb,
                    onClick = { colorPicker = true },
                )
                if (savedColors.isNotEmpty()) {
                    savedColors.forEach { argb ->
                        ColorDot(
                            argb = argb,
                            name = "Saved",
                            selected = state.colorArgb == argb && state.tool != ToolKind.ERASER,
                            onClick = {
                                if (state.tool == ToolKind.ERASER) vm.setTool(ToolKind.PEN)
                                vm.setColor(argb)
                            },
                        )
                    }
                }

                DockDivider()

                GlyphButton(
                    glyph = Glyph.UNDO,
                    description = "Undo",
                    onClick = vm::undo,
                    enabled = state.canUndo,
                    size = 42.dp,
                )
                GlyphButton(
                    glyph = Glyph.REDO,
                    description = "Redo",
                    onClick = vm::redo,
                    enabled = state.canRedo,
                    size = 42.dp,
                )

                DockDivider()

                GlyphButton(
                    glyph = Glyph.IMAGE,
                    description = "Insert image",
                    onClick = { imagePicker.launch(arrayOf("image/*")) },
                    enabled = state.page != null,
                    size = 42.dp,
                )
                GlyphButton(
                    glyph = Glyph.LINK,
                    description = "Insert link",
                    onClick = { linkDialog = true },
                    enabled = state.page != null,
                    size = 42.dp,
                )
                GlyphButton(
                    glyph = Glyph.AUDIO,
                    description = "Insert audio",
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    enabled = state.page != null,
                    size = 42.dp,
                )

                DockDivider()

                Box {
                    GlyphButton(
                        glyph = Glyph.EXPORT,
                        description = "Export page",
                        onClick = { exportMenu = true },
                        enabled = state.page != null,
                        size = 42.dp,
                    )
                    DropdownMenu(
                        expanded = exportMenu,
                        onDismissRequest = { exportMenu = false },
                        containerColor = Ink.Raised,
                        border = androidx.compose.foundation.BorderStroke(1.dp, Ink.Hairline),
                    ) {
                        val title = state.page?.title ?: "page"
                        DropdownMenuItem(
                            text = { Text("Export PDF", color = Ink.Text) },
                            onClick = {
                                exportMenu = false
                                pdfExport.launch(PageExporter.suggestedName(title, ExportFormat.PDF))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Export PNG", color = Ink.Text) },
                            onClick = {
                                exportMenu = false
                                pngExport.launch(PageExporter.suggestedName(title, ExportFormat.PNG))
                            },
                        )
                    }
                }
            }
        }
    }

    if (linkDialog) {
        LinkDialog(
            onDismiss = { linkDialog = false },
            onConfirm = { url, label ->
                vm.addLink(url, label)
                linkDialog = false
            },
        )
    }

    if (colorPicker) {
        ColorPickerDialog(
            initial = state.colorArgb,
            saved = savedColors,
            onDismiss = { colorPicker = false },
            onPick = { argb, save ->
                if (state.tool == ToolKind.ERASER) vm.setTool(ToolKind.PEN)
                vm.setColor(argb)
                if (save) vm.saveColor(argb)
                colorPicker = false
            },
            onRemoveSaved = vm::removeSavedColor,
        )
    }
}

private fun widthLabel(width: Float): String =
    if (width == width.toInt().toFloat()) {
        width.toInt().toString()
    } else {
        String.format(Locale.US, "%.1f", width)
    }

@Composable
private fun ToolSummary(state: UiState) {
    Text(
        text = when (state.tool) {
            ToolKind.PEN -> "Pen · ${widthLabel(state.strokeWidth)}"
            ToolKind.PENCIL -> "Pencil · ${widthLabel(state.strokeWidth)}"
            ToolKind.MARKER -> "Highlighter · ${widthLabel(state.strokeWidth)}"
            ToolKind.ERASER -> "Eraser · ${ToolSizes.names[state.eraserIndex]}"
        },
        style = MaterialTheme.typography.labelSmall,
        color = Ink.Faint,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 6.dp, end = 6.dp),
    )
}

@Composable
private fun ToolButton(
    glyph: Glyph,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    GlyphButton(
        glyph = glyph,
        description = label,
        onClick = onClick,
        selected = selected,
        size = 44.dp,
    )
}

@Composable
private fun DockDivider() {
    Box(
        Modifier
            .padding(horizontal = 7.dp)
            .width(1.dp)
            .height(26.dp)
            .background(Ink.Hairline),
    )
}

@Composable
private fun SizeDot(
    diameter: androidx.compose.ui.unit.Dp,
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) Ink.VioletWash else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(diameter)
                .clip(CircleShape)
                .background(if (selected) Ink.Violet else Ink.Muted),
        )
    }
}

@Composable
private fun ColorDot(
    argb: Int,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$name ink" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(androidx.compose.ui.graphics.Color(argb))
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) Ink.Violet else Ink.Hairline,
                    shape = CircleShape,
                ),
        )
    }
}

@Composable
private fun ThicknessSlider(
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    val span = (range.endInclusive - range.start).coerceAtLeast(0.001f)
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)
    Row(
        Modifier.padding(horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .size((5 + 13 * fraction).dp)
                    .clip(CircleShape)
                    .background(Ink.Text.copy(alpha = 0.82f)),
            )
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier
                .width(96.dp)
                .semantics { contentDescription = "Ink thickness" },
            colors = SliderDefaults.colors(
                thumbColor = Ink.Violet,
                activeTrackColor = Ink.Violet,
                inactiveTrackColor = Ink.Hairline,
            ),
        )
    }
}

@Composable
private fun CustomColorDot(argb: Int, onClick: () -> Unit) {
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Custom ink colour" },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(androidx.compose.ui.graphics.Color(argb))
                .border(1.dp, Ink.Violet, CircleShape),
        )
        Box(
            Modifier
                .size(11.dp)
                .clip(CircleShape)
                .background(Ink.Base.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.PLUS, Ink.Text, Modifier.size(8.dp))
        }
    }
}

@Composable
private fun ColorPickerDialog(
    initial: Int,
    saved: List<Int>,
    onDismiss: () -> Unit,
    onPick: (Int, Boolean) -> Unit,
    onRemoveSaved: (Int) -> Unit,
) {
    val hsv = remember(initial) { FloatArray(3).also { AndroidColor.colorToHSV(initial, it) } }
    var hue by remember(initial) { mutableStateOf(hsv[0]) }
    var saturation by remember(initial) { mutableStateOf(hsv[1]) }
    var brightness by remember(initial) { mutableStateOf(hsv[2]) }
    var keep by remember(initial) { mutableStateOf(false) }

    val argb = AndroidColor.HSVToColor(floatArrayOf(hue, saturation, brightness))
    val alreadySaved = argb in saved

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Custom ink colour", color = Ink.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(androidx.compose.ui.graphics.Color(argb))
                            .border(1.dp, Ink.PaperEdge, CircleShape),
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "#%06X".format(Locale.US, argb and 0xFFFFFF),
                        style = MaterialTheme.typography.labelMedium,
                        color = Ink.Muted,
                    )
                }
                Spacer(Modifier.height(4.dp))
                PickerSlider("Hue", hue, 0f..360f) { hue = it }
                PickerSlider("Saturation", saturation, 0f..1f) { saturation = it }
                PickerSlider("Brightness", brightness, 0f..1f) { brightness = it }
                Spacer(Modifier.height(4.dp))
                if (alreadySaved) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(Glyph.CHECK, Ink.Success, Modifier.size(14.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "In the dock palette",
                            style = MaterialTheme.typography.labelMedium,
                            color = Ink.Muted,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { onRemoveSaved(argb) }) {
                            Text("Remove", color = Ink.Danger)
                        }
                    }
                } else {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(role = Role.Checkbox) { keep = !keep }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(if (keep) Ink.VioletWash else androidx.compose.ui.graphics.Color.Transparent)
                                .border(
                                    1.dp,
                                    if (keep) Ink.Violet else Ink.Hairline,
                                    RoundedCornerShape(5.dp),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (keep) GlyphIcon(Glyph.CHECK, Ink.Violet, Modifier.size(12.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Keep in the dock palette",
                            style = MaterialTheme.typography.labelMedium,
                            color = Ink.Text,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(argb, keep) }) {
                Text("Use colour", color = Ink.Violet)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Ink.Muted)
            }
        },
        containerColor = Ink.Panel,
    )
}

@Composable
private fun PickerSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Ink.Muted,
            modifier = Modifier.width(76.dp),
        )
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = label },
            colors = SliderDefaults.colors(
                thumbColor = Ink.Violet,
                activeTrackColor = Ink.Violet,
                inactiveTrackColor = Ink.Hairline,
            ),
        )
        Text(
            text = if (range.endInclusive <= 1f) {
                "${(value * 100).roundToInt()}%"
            } else {
                "${value.roundToInt()}°"
            },
            style = MaterialTheme.typography.labelSmall,
            color = Ink.Faint,
            modifier = Modifier.width(38.dp),
        )
    }
}

@Composable
private fun LinkDialog(onDismiss: () -> Unit, onConfirm: (String, String) -> Unit) {
    var url by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Ink.Text,
        unfocusedTextColor = Ink.Text,
        cursorColor = Ink.Violet,
        focusedBorderColor = Ink.Violet,
        unfocusedBorderColor = Ink.Hairline,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Insert link", color = Ink.Text) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    singleLine = true,
                    label = { Text("Address") },
                    placeholder = { Text("example.com") },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    colors = fieldColors,
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it.take(80) },
                    singleLine = true,
                    label = { Text("Label (optional)") },
                    textStyle = MaterialTheme.typography.bodyMedium,
                    colors = fieldColors,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(url, label) },
                enabled = url.isNotBlank(),
            ) {
                Text("Insert", color = if (url.isBlank()) Ink.Faint else Ink.Violet)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = Ink.Muted)
            }
        },
        containerColor = Ink.Panel,
    )
}
