package dev.tilenote.app.ui.workspace

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.media.MediaPlayer
import android.widget.Toast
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import dev.tilenote.app.export.ExportFormat
import dev.tilenote.app.export.PageExporter
import dev.tilenote.app.recording.VoiceNoteRecorder
import dev.tilenote.app.ui.InkArgb
import dev.tilenote.app.ui.StrokeRange
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.media.formatDuration
import dev.tilenote.app.ui.theme.AppIcon
import dev.tilenote.app.ui.theme.AppIcons
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.app.ui.theme.Metrics
import dev.tilenote.core.document.model.DockGroups
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.ToolKind
import dev.tilenote.core.document.model.ToolSizes
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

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
    floating: Boolean = false,
    onOpenCalculator: () -> Unit = {},
    onOpenAssistant: () -> Unit = {},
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
    var recordDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val micPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            recordDialog = true
        } else {
            Toast.makeText(
                context,
                "Microphone permission is needed to record a voice note.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    val scroll = rememberScrollState()
    val palette = InkArgb.paletteFor(if (state.tool == ToolKind.ERASER) ToolKind.PEN else state.tool)
    val savedColors = state.library.settings.savedColors
    val groups = state.uiPrefs.toolbarGroups

    Column(
        modifier
            .fillMaxWidth()
            .then(if (floating) Modifier else Modifier.background(Ink.Panel)),
    ) {
        if (!floating) HorizontalDivider(color = Ink.Hairline)
        Box(
            Modifier
                .fillMaxWidth()
                .height(Metrics.DockHeight)
                .horizontalScroll(scroll),
        ) {
            Row(
                Modifier
                    .height(Metrics.DockHeight)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                if (DockGroups.TOOLS in groups) {
                    ToolButton(AppIcons.Pen, "Pen", state.tool == ToolKind.PEN) { vm.setTool(ToolKind.PEN) }
                    ToolButton(AppIcons.Pencil, "Pencil", state.tool == ToolKind.PENCIL) { vm.setTool(ToolKind.PENCIL) }
                    ToolButton(AppIcons.Highlighter, "Highlighter", state.tool == ToolKind.MARKER) { vm.setTool(ToolKind.MARKER) }
                    ToolButton(AppIcons.Eraser, "Eraser", state.tool == ToolKind.ERASER) { vm.setTool(ToolKind.ERASER) }
                    ToolButton(AppIcons.Ruler, "Straight edge", state.ruler) { vm.toggleRuler() }
                    DockDivider()
                }

                if (DockGroups.SIZE in groups) {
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
                }

                if (DockGroups.COLOR in groups) {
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
                }

                if (DockGroups.HISTORY in groups) {
                    DockButton(
                        icon = AppIcons.Undo,
                        description = "Undo",
                        onClick = vm::undo,
                        enabled = state.canUndo,
                    )
                    DockButton(
                        icon = AppIcons.Redo,
                        description = "Redo",
                        onClick = vm::redo,
                        enabled = state.canRedo,
                    )
                    DockDivider()
                }

                if (DockGroups.MEDIA in groups) {
                    DockButton(
                        icon = AppIcons.Image,
                        description = "Insert image",
                        onClick = { imagePicker.launch(arrayOf("image/*")) },
                        enabled = state.page != null,
                    )
                    DockButton(
                        icon = AppIcons.Paste,
                        description = "Paste image from clipboard",
                        onClick = vm::pasteImageFromClipboard,
                        enabled = state.page != null,
                    )
                    DockButton(
                        icon = AppIcons.Link,
                        description = "Insert link",
                        onClick = { linkDialog = true },
                        enabled = state.page != null,
                    )
                    DockButton(
                        icon = AppIcons.Layers,
                        description = "Insert audio",
                        onClick = { audioPicker.launch(arrayOf("audio/*")) },
                        enabled = state.page != null,
                    )
                    DockButton(
                        icon = AppIcons.Voice,
                        description = "Record voice note",
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO,
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                recordDialog = true
                            } else {
                                micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        enabled = state.page != null,
                    )
                    DockDivider()
                }

                if (DockGroups.EXPORT in groups) {
                    Box {
                        DockButton(
                            icon = AppIcons.Export,
                            description = "Export page",
                            onClick = { exportMenu = true },
                            enabled = state.page != null,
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

                if (DockGroups.EXTRAS in groups) {
                    DockDivider()
                    DockButton(
                        icon = AppIcons.Calculator,
                        description = "Calculator",
                        onClick = onOpenCalculator,
                    )
                    DockButton(
                        icon = AppIcons.Assistant,
                        description = "Assistant",
                        onClick = onOpenAssistant,
                    )
                }

                DockDivider()
                DockButton(
                    icon = if (state.uiPrefs.toolbarFloating) AppIcons.Dock else AppIcons.Drag,
                    description = if (state.uiPrefs.toolbarFloating) {
                        "Dock the floating toolbar"
                    } else {
                        "Float the toolbar"
                    },
                    onClick = vm::toggleFloatingToolbar,
                    tint = if (state.uiPrefs.toolbarFloating) Ink.Violet else Ink.Muted,
                )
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

    if (recordDialog) {
        VoiceRecordDialog(
            onDismiss = { recordDialog = false },
            onSave = { file, duration ->
                vm.attachRecording(file, duration)
                recordDialog = false
            },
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
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    DockButton(
        icon = icon,
        description = label,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun DockButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    enabled: Boolean = true,
    tint: Color = Ink.Muted,
) {
    Box(
        Modifier
            .size(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) Ink.VioletWash else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        AppIcon(
            icon = icon,
            description = null,
            tint = when {
                !enabled -> Ink.Faint.copy(alpha = 0.4f)
                selected -> Ink.Violet
                else -> tint
            },
            size = Metrics.IconDock,
        )
    }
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
            AppIcon(AppIcons.Add, null, Ink.Text, size = 8.dp)
        }
    }
}

@Composable
private fun VoiceRecordDialog(
    onDismiss: () -> Unit,
    onSave: (File, Long) -> Unit,
) {
    val context = LocalContext.current
    val recorder = remember { VoiceNoteRecorder(context) }
    var recording by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var finished by remember { mutableStateOf<Pair<File, Long>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }

    fun releasePlayer() {
        player?.release()
        player = null
        playing = false
    }

    fun dismiss() {
        if (recording) recorder.cancel()
        releasePlayer()
        finished?.first?.delete()
        finished = null
        onDismiss()
    }

    fun start() {
        runCatching { recorder.start() }
            .onSuccess {
                elapsed = 0L
                error = null
                recording = true
            }
            .onFailure {
                error = "Could not start recording: ${it.message ?: it::class.simpleName}"
            }
    }

    fun stop() {
        val result = runCatching { recorder.stop() }
        recording = false
        result.onSuccess { pair ->
            if (pair == null) {
                elapsed = 0L
                error = "That recording was too short. Hold a little longer and try again."
            } else {
                finished = pair
                elapsed = pair.second
            }
        }.onFailure {
            elapsed = 0L
            error = "Recording failed: ${it.message ?: it::class.simpleName}"
        }
    }

    fun togglePlay() {
        val file = finished?.first ?: return
        runCatching {
            val current = player
            if (current == null) {
                val created = MediaPlayer()
                created.setDataSource(file.absolutePath)
                created.setOnCompletionListener {
                    it.seekTo(0)
                    playing = false
                }
                created.prepare()
                player = created
                created.start()
                playing = true
            } else if (playing) {
                current.pause()
                playing = false
            } else {
                current.start()
                playing = true
            }
        }.onFailure {
            releasePlayer()
            error = "Could not play this recording."
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (recording) recorder.cancel()
            player?.release()
        }
    }

    LaunchedEffect(recording) {
        while (recording) {
            elapsed = recorder.elapsedMs
            delay(200)
        }
    }

    AlertDialog(
        onDismissRequest = { dismiss() },
        title = {
            Text(
                text = when {
                    finished != null -> "Voice note ready"
                    recording -> "Recording"
                    else -> "Record a voice note"
                },
                color = Ink.Text,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (finished == null) {
                    Text(
                        text = "The microphone records into this page's private media " +
                            "storage. Nothing is uploaded.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink.Muted,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (recording) {
                            Box(
                                Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(Ink.Danger),
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            text = if (recording) {
                                "Recording · ${formatDuration(elapsed)}"
                            } else {
                                "Ready"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = if (recording) Ink.Danger else Ink.Text,
                        )
                    }
                } else {
                    Text(
                        text = "Recorded ${formatDuration(finished!!.second)}. Save the clip to " +
                            "this page, or discard it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ink.Muted,
                    )
                    Text(
                        text = formatDuration(finished!!.second),
                        style = MaterialTheme.typography.headlineSmall,
                        color = Ink.Text,
                    )
                }
                if (error != null) {
                    Text(
                        text = error!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = Ink.Danger,
                    )
                }
            }
        },
        confirmButton = {
            when {
                finished != null -> TextButton(
                    onClick = {
                        val pair = finished ?: return@TextButton
                        releasePlayer()
                        onSave(pair.first, pair.second)
                    },
                ) {
                    Text("Save to page", color = Ink.Violet)
                }
                recording -> TextButton(onClick = { stop() }) {
                    Text("Stop", color = Ink.Text)
                }
                else -> TextButton(onClick = { start() }) {
                    Text("Record", color = Ink.Violet)
                }
            }
        },
        dismissButton = {
            when {
                finished != null -> Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { togglePlay() }) {
                        Text(if (playing) "Pause" else "Play", color = Ink.Muted)
                    }
                    TextButton(onClick = { confirmDiscard = true }) {
                        Text("Discard", color = Ink.Danger)
                    }
                }
                recording -> TextButton(onClick = { dismiss() }) {
                    Text("Cancel", color = Ink.Muted)
                }
                else -> TextButton(onClick = { dismiss() }) {
                    Text("Close", color = Ink.Muted)
                }
            }
        },
        containerColor = Ink.Panel,
        titleContentColor = Ink.Text,
        textContentColor = Ink.Muted,
    )

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard this recording?") },
            text = {
                Text(
                    "The local audio file is deleted. This cannot be undone.",
                    color = Ink.Muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        dismiss()
                    },
                ) {
                    Text("Discard", color = Ink.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) {
                    Text("Keep", color = Ink.Muted)
                }
            },
            containerColor = Ink.Panel,
            titleContentColor = Ink.Text,
            textContentColor = Ink.Muted,
        )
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
                        AppIcon(AppIcons.Check, null, Ink.Success, size = 14.dp)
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
                            if (keep) AppIcon(AppIcons.Check, null, Ink.Violet, size = 12.dp)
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
