package dev.tilenote.app.ui.workspace

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tilenote.app.ui.PagePanelState
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.media.formatDuration
import dev.tilenote.app.ui.media.loadImageBitmap
import dev.tilenote.app.ui.theme.AppIcon
import dev.tilenote.app.ui.theme.AppIcons
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.GlyphIcon
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.app.ui.theme.Metrics
import dev.tilenote.app.ui.theme.inkShape
import dev.tilenote.core.document.model.Element
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.PAGE_HEIGHT
import dev.tilenote.core.document.model.PAGE_WIDTH
import dev.tilenote.core.document.model.Page

/**
 * One tile in the workspace: its header, a paper stage, and the media overlays that sit
 * on top of the ink surface. The custom View handles strokes; Compose handles the rest.
 */
@Composable
fun PagePanel(
    state: UiState,
    panel: PagePanelState,
    vm: WorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    val notebook = state.notebookOf(panel)
    val page = state.pageOf(panel)
    val focused = state.focusedPanel?.id == panel.id
    val pageNumber = if (notebook != null && page != null) {
        notebook.pages.indexOfFirst { it.id == page.id } + 1
    } else {
        0
    }
    val shape = inkShape(8.dp)

    Column(
        modifier
            .clip(shape)
            .background(Ink.Panel)
            .border(
                BorderStroke(if (focused) 1.5.dp else 1.dp, if (focused) Ink.Violet else Ink.Hairline),
                shape,
            ),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(if (focused) Ink.Violet else Color.Transparent),
        )
        Row(
            Modifier.fillMaxWidth().height(46.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { vm.focusPanel(panel.id) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = if (notebook != null) {
                        val total = notebook.pages.size
                        "${notebook.title} · $pageNumber/$total"
                    } else {
                        "No notebook"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = Ink.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = page?.title ?: "No page",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (focused) Ink.Text else Ink.Text.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            PanelAction(
                icon = AppIcons.Split,
                description = "Open a new panel",
                onClick = { vm.splitPanel(panel.id) },
                enabled = state.panels.size < 4,
            )
            PanelAction(
                icon = if (state.maximizedPanelId == panel.id) {
                    AppIcons.Restore
                } else {
                    AppIcons.Maximise
                },
                description = if (state.maximizedPanelId == panel.id) "Restore tile" else "Maximise tile",
                onClick = { vm.toggleMaximized(panel.id) },
                selected = state.maximizedPanelId == panel.id,
            )
            PanelAction(
                icon = AppIcons.Close,
                description = "Close panel",
                onClick = { vm.closePanel(panel.id) },
            )
            Spacer(Modifier.width(2.dp))
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))

        if (page == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "This page is no longer available.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink.Muted,
                )
            }
        } else {
            PageStage(
                state = state,
                page = page,
                panel = panel,
                vm = vm,
                editable = focused,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun PanelAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    Box(
        Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(8.dp))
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
                else -> Ink.Muted
            },
            size = Metrics.IconRail,
        )
    }
}

@Composable
private fun PageStage(
    state: UiState,
    page: Page,
    panel: PagePanelState,
    vm: WorkspaceViewModel,
    editable: Boolean,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Ink.Base)
            .padding(8.dp),
    ) {
        val aspect = PAGE_WIDTH / PAGE_HEIGHT
        val baseWidth = minOf(maxWidth, maxHeight * aspect)
        val pageWidth = baseWidth * panel.zoom
        val factor = pageWidth.value / PAGE_WIDTH
        val density = LocalDensity.current
        val panX = with(density) { panel.panX.toDp() }
        val panY = with(density) { panel.panY.toDp() }
        val theme = state.library.settings.theme
        val underInk = page.elements.filter {
            it.kind == ElementKind.IMAGE && it.layer == Element.LAYER_UNDER_INK
        }

        // The custom View owns the ink surface and the pan/zoom transform; the overlay
        // below only carries media chips and follows the same viewport state.
        InkCanvas(
            page = page,
            tool = state.tool,
            colorArgb = state.colorArgb,
            strokeWidth = state.strokeWidth,
            eraserRadius = state.eraserRadius,
            paperStyle = state.library.settings.paperStyle,
            paperColorArgb = theme.pageArgb,
            underInkImages = underInk,
            zoom = panel.zoom,
            panX = panel.panX,
            panY = panel.panY,
            ruler = state.ruler,
            onStroke = {
                vm.focusPanel(panel.id)
                vm.addStroke(it)
            },
            onErase = {
                vm.focusPanel(panel.id)
                vm.erase(it)
            },
            onViewportChanged = { zoom, x, y ->
                vm.focusPanel(panel.id)
                vm.setPanelViewport(panel.id, zoom, x, y)
            },
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .align(Alignment.Center)
                .offset(panX, panY)
                .requiredSize(pageWidth, pageWidth / aspect)
                .clip(RoundedCornerShape(4.dp)),
        ) {
            PageElements(
                page = page,
                factor = factor,
                panel = panel,
                vm = vm,
                editable = editable,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun PageElements(
    page: Page,
    factor: Float,
    panel: PagePanelState,
    vm: WorkspaceViewModel,
    editable: Boolean,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<Element?>(null) }
    var selectedId by remember(page.id) { mutableStateOf<String?>(null) }
    var editing by remember(page.id) { mutableStateOf<Element?>(null) }
    val density = LocalDensity.current

    Box(modifier) {
        page.elements.forEach { element ->
            val selected = selectedId == element.id
            Box(
                Modifier
                    .offset(x = (element.x * factor).dp, y = (element.y * factor).dp)
                    .size((element.width * factor).dp, (element.height * factor).dp)
                    .rotate(element.rotation),
            ) {
                when (element.kind) {
                    ElementKind.IMAGE -> {
                        val under = element.layer == Element.LAYER_UNDER_INK
                        // An unselected under-ink photo must not swallow touches: the
                        // whole point of that layer is to draw on top of it. A small
                        // badge selects it when editing is needed.
                        val interactive = editable && (!under || selected)
                        Box(
                            Modifier
                                .fillMaxSize()
                                .then(
                                    if (interactive) {
                                        Modifier
                                            .pointerInput(element.id) {
                                                detectTapGestures {
                                                    selectedId = element.id
                                                    vm.focusPanel(panel.id)
                                                }
                                            }
                                            .then(
                                                if (selected) {
                                                    Modifier.pointerInput(element.id, factor) {
                                                        vm.recordElementHistory(
                                                            panel.notebookId,
                                                            panel.pageId,
                                                        )
                                                        detectDragGestures { change, drag ->
                                                            change.consume()
                                                            val unit = factor * density.density
                                                            if (unit <= 0f) return@detectDragGestures
                                                            vm.moveElement(
                                                                panel.notebookId,
                                                                panel.pageId,
                                                                element.id,
                                                                element.x + drag.x / unit,
                                                                element.y + drag.y / unit,
                                                                record = false,
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Modifier
                                                },
                                            )
                                    } else {
                                        Modifier
                                    },
                                )
                                .then(
                                    if (selected) {
                                        Modifier.border(2.dp, Ink.Violet, RoundedCornerShape(4.dp))
                                    } else {
                                        Modifier
                                    },
                                )
                                .semantics {
                                    contentDescription = "Image ${element.label.ifBlank { "on page" }}"
                                },
                        ) {
                            if (!under) ImageElement(element)
                            if (editable && under && !selected) {
                                SelectImageBadge {
                                    selectedId = element.id
                                    vm.focusPanel(panel.id)
                                }
                            }
                            if (selected && editable) {
                                ImageHandles(
                                    element = element,
                                    factor = factor,
                                    panel = panel,
                                    vm = vm,
                                    density = density.density,
                                    onEdit = {
                                        vm.recordElementHistory(panel.notebookId, panel.pageId)
                                        editing = element
                                    },
                                )
                                DeselectImageBadge { selectedId = null }
                            }
                        }
                    }
                    ElementKind.AUDIO -> AudioElement(element)
                    ElementKind.TEXT -> TextNoteElement(element)
                    else -> LinkElement(element)
                }
                RemoveBadge(
                    description = "Remove ${element.kind}",
                    visible = element.kind != ElementKind.IMAGE || selected || !editable,
                    onClick = {
                        selectedId = null
                        if (element.kind == ElementKind.AUDIO) {
                            pendingDelete = element
                        } else {
                            vm.removeElement(panel.notebookId, panel.pageId, element.id)
                        }
                    },
                )
            }
        }
    }

    val target = pendingDelete
    if (target != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Delete this recording?") },
            text = {
                Text(
                    "The voice note is removed from this page and its local audio file " +
                        "is deleted. This cannot be undone.",
                    color = Ink.Muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDelete = null
                        vm.removeElement(panel.notebookId, panel.pageId, target.id)
                        java.io.File(target.target).delete()
                    },
                ) {
                    Text("Delete", color = Ink.Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text("Cancel", color = Ink.Muted)
                }
            },
            containerColor = Ink.Panel,
            titleContentColor = Ink.Text,
            textContentColor = Ink.Muted,
        )
    }

    val editTarget = editing
    if (editTarget != null) {
        val current = page.elements.firstOrNull { it.id == editTarget.id } ?: editTarget
        ImageEditorDialog(
            element = current,
            panel = panel,
            vm = vm,
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun BoxScope.ImageHandles(
    element: Element,
    factor: Float,
    panel: PagePanelState,
    vm: WorkspaceViewModel,
    density: Float,
    onEdit: () -> Unit,
) {
    val unit = factor * density
    Box(
        Modifier
            .align(Alignment.BottomEnd)
            .padding(1.dp)
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Ink.Violet.copy(alpha = 0.9f))
            .pointerInput(element.id, factor) {
                vm.recordElementHistory(panel.notebookId, panel.pageId)
                detectDragGestures { change, drag ->
                    change.consume()
                    if (unit <= 0f) return@detectDragGestures
                    val aspect = (element.width / element.height).coerceAtLeast(0.1f)
                    val width = (element.width + drag.x / unit).coerceAtLeast(90f)
                    vm.resizeElement(
                        panel.notebookId,
                        panel.pageId,
                        element.id,
                        width,
                        (width / aspect).coerceAtLeast(60f),
                        record = false,
                    )
                }
            }
            .semantics { contentDescription = "Resize image" },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(Glyph.MAXIMISE, Color.White, Modifier.size(11.dp))
    }
    Box(
        Modifier
            .align(Alignment.TopStart)
            .padding(1.dp)
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Ink.Violet.copy(alpha = 0.9f))
            .clickable(role = Role.Button, onClick = onEdit)
            .semantics { contentDescription = "Edit image" },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(Glyph.SIZE, Color.White, Modifier.size(11.dp))
    }
}

@Composable
private fun BoxScope.RemoveBadge(
    description: String,
    visible: Boolean,
    onClick: () -> Unit,
) {
    if (!visible) return
    Box(
        Modifier
            .align(Alignment.TopEnd)
            .padding(2.dp)
            .size(20.dp)
            .clip(CircleShape)
            .background(Ink.Base.copy(alpha = 0.74f))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(Glyph.CLOSE, Color.White, Modifier.size(10.dp))
    }
}

@Composable
private fun BoxScope.SelectImageBadge(onClick: () -> Unit) {
    Box(
        Modifier
            .align(Alignment.TopStart)
            .padding(2.dp)
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Ink.Base.copy(alpha = 0.74f))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Select image beneath the ink" },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(Glyph.LAYERS, Color.White, Modifier.size(12.dp))
    }
}

@Composable
private fun BoxScope.DeselectImageBadge(onClick: () -> Unit) {
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .padding(1.dp)
            .size(22.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(Ink.Violet.copy(alpha = 0.9f))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Finish editing image" },
        contentAlignment = Alignment.Center,
    ) {
        GlyphIcon(Glyph.CHECK, Color.White, Modifier.size(11.dp))
    }
}

@Composable
private fun LinkElement(element: Element) {
    val context = LocalContext.current
    Row(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFEFE8DA))
            .border(1.dp, Color(0xFFC9B9E8), RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(element.target))
                runCatching { context.startActivity(intent) }.onFailure {
                    Toast.makeText(context, "No app can open this link.", Toast.LENGTH_SHORT).show()
                }
            }
            .padding(horizontal = 6.dp, vertical = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(16.dp).clip(CircleShape).background(Ink.VioletDeep),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(Glyph.LINK, Color.White, Modifier.size(9.dp))
        }
        Spacer(Modifier.width(5.dp))
        Text(
            text = element.label.ifBlank { element.target },
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF263041),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TextNoteElement(element: Element) {
    Row(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFF3EFE2))
            .border(1.dp, Color(0xFFB9A77E), RoundedCornerShape(10.dp))
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = element.label.ifBlank { element.target },
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = Color(0xFF263041),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AudioElement(element: Element) {
    val context = LocalContext.current
    var player by remember(element.id) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember(element.id) { mutableStateOf(false) }
    var failed by remember(element.id) { mutableStateOf(false) }

    DisposableEffect(element.id) {
        onDispose {
            player?.release()
            player = null
        }
    }

    Row(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFEDE9F8))
            .border(1.dp, Color(0xFFBCA9EE), RoundedCornerShape(10.dp))
            .clickable(role = Role.Button) {
                runCatching {
                    val current = player
                    if (current == null) {
                        val created = MediaPlayer()
                        created.setDataSource(element.target)
                        created.setOnCompletionListener { playing = false }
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
                    failed = true
                    Toast.makeText(context, "Cannot play this audio file.", Toast.LENGTH_SHORT).show()
                }
            }
            .padding(horizontal = 6.dp, vertical = 0.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(16.dp).clip(CircleShape).background(if (failed) Ink.Faint else Ink.VioletDeep),
            contentAlignment = Alignment.Center,
        ) {
            GlyphIcon(
                glyph = when {
                    failed -> Glyph.AUDIO
                    playing -> Glyph.PAUSE
                    else -> Glyph.PLAY
                },
                tint = Color.White,
                modifier = Modifier.size(9.dp),
            )
        }
        Spacer(Modifier.width(5.dp))
        Text(
            text = if (failed) {
                "Audio unavailable"
            } else {
                buildString {
                    append(element.label.ifBlank { "Audio note" })
                    if (element.durationMs > 0L) {
                        append(" · ")
                        append(formatDuration(element.durationMs))
                    }
                }
            },
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF26304A),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ImageElement(element: Element) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, element.target) {
        value = loadImageBitmap(element.target)
    }
    Box(
        Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFFE6DFD1))
            .border(1.dp, Color(0xFFCFC5B2), RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        val image = bitmap
        if (image != null) {
            Canvas(Modifier.fillMaxSize()) {
                val left = element.cropLeft.coerceIn(0f, 0.94f)
                val top = element.cropTop.coerceIn(0f, 0.94f)
                val right = element.cropRight.coerceIn(0f, 0.94f)
                val bottom = element.cropBottom.coerceIn(0f, 0.94f)
                val srcOffset = IntOffset(
                    (left * image.width).toInt().coerceIn(0, image.width - 1),
                    (top * image.height).toInt().coerceIn(0, image.height - 1),
                )
                val srcSize = IntSize(
                    (((1f - right) * image.width).toInt() - srcOffset.x).coerceAtLeast(1),
                    (((1f - bottom) * image.height).toInt() - srcOffset.y).coerceAtLeast(1),
                )
                drawImage(
                    image = image,
                    srcOffset = srcOffset,
                    srcSize = srcSize,
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                )
            }
        } else {
            Text(
                text = "Image",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Ink.Faint,
            )
        }
    }
}

/**
 * Rotation, crop, aspect and layer controls for one image. The page snapshot is recorded
 * once when the editor opens, so the whole editing session undoes as a single step.
 */
@Composable
private fun ImageEditorDialog(
    element: Element,
    panel: PagePanelState,
    vm: WorkspaceViewModel,
    onDismiss: () -> Unit,
) {
    fun update(transform: (Element) -> Element) {
        vm.updateElement(panel.notebookId, panel.pageId, element.id, record = false, transform)
    }

    fun crop(left: Float, top: Float, right: Float, bottom: Float) {
        vm.cropImage(panel.notebookId, panel.pageId, element.id, left, top, right, bottom, record = false)
    }

    fun applyAspect(ratio: Float) {
        val height = (element.width / ratio).coerceIn(60f, PAGE_HEIGHT - element.y)
        vm.resizeElement(
            panel.notebookId,
            panel.pageId,
            element.id,
            element.width,
            height,
            record = false,
        )
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = Ink.Violet,
        activeTrackColor = Ink.Violet,
        inactiveTrackColor = Ink.Hairline,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit image", color = Ink.Text) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = element.label.ifBlank { "Image on this page" },
                    style = MaterialTheme.typography.labelMedium,
                    color = Ink.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                EditorLabel("Rotation · ${element.rotation.toInt()}°")
                Slider(
                    value = element.rotation,
                    onValueChange = { update { current -> current.copy(rotation = it) } },
                    valueRange = 0f..359f,
                    colors = sliderColors,
                    modifier = Modifier.semantics { contentDescription = "Image rotation" },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        update { it.copy(rotation = ((it.rotation - 90f) % 360f + 360f) % 360f) }
                    }) { Text("−90°", color = Ink.Muted) }
                    TextButton(onClick = {
                        update { it.copy(rotation = (it.rotation + 90f) % 360f) }
                    }) { Text("+90°", color = Ink.Muted) }
                    TextButton(onClick = { update { it.copy(rotation = 0f) } }) {
                        Text("Reset", color = Ink.Muted)
                    }
                }

                HorizontalDivider(color = Ink.Hairline)
                EditorLabel("Crop")
                CropSlider("Left", element.cropLeft, sliderColors) {
                    crop(it, element.cropTop, element.cropRight, element.cropBottom)
                }
                CropSlider("Top", element.cropTop, sliderColors) {
                    crop(element.cropLeft, it, element.cropRight, element.cropBottom)
                }
                CropSlider("Right", element.cropRight, sliderColors) {
                    crop(element.cropLeft, element.cropTop, it, element.cropBottom)
                }
                CropSlider("Bottom", element.cropBottom, sliderColors) {
                    crop(element.cropLeft, element.cropTop, element.cropRight, it)
                }

                HorizontalDivider(color = Ink.Hairline)
                EditorLabel("Aspect ratio")
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    AspectButton("1:1") { applyAspect(1f) }
                    AspectButton("4:3") { applyAspect(4f / 3f) }
                    AspectButton("3:4") { applyAspect(3f / 4f) }
                    AspectButton("16:9") { applyAspect(16f / 9f) }
                }

                HorizontalDivider(color = Ink.Hairline)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(role = Role.Checkbox) {
                            update {
                                it.copy(
                                    layer = if (it.layer == Element.LAYER_UNDER_INK) {
                                        Element.LAYER_OVER_INK
                                    } else {
                                        Element.LAYER_UNDER_INK
                                    },
                                )
                            }
                        }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(20.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                if (element.layer == Element.LAYER_UNDER_INK) {
                                    Ink.VioletWash
                                } else {
                                    Color.Transparent
                                },
                            )
                            .border(
                                1.dp,
                                if (element.layer == Element.LAYER_UNDER_INK) Ink.Violet else Ink.Hairline,
                                RoundedCornerShape(5.dp),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (element.layer == Element.LAYER_UNDER_INK) {
                            GlyphIcon(Glyph.CHECK, Ink.Violet, Modifier.size(12.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Draw over the image",
                            style = MaterialTheme.typography.labelLarge,
                            color = Ink.Text,
                        )
                        Text(
                            text = "Puts the photo beneath the ink layer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = Ink.Muted,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = Ink.Violet)
            }
        },
        dismissButton = {
            TextButton(onClick = {
                update {
                    it.copy(
                        rotation = 0f,
                        cropLeft = 0f,
                        cropTop = 0f,
                        cropRight = 0f,
                        cropBottom = 0f,
                        layer = Element.LAYER_OVER_INK,
                    )
                }
            }) {
                Text("Reset all", color = Ink.Muted)
            }
        },
        containerColor = Ink.Panel,
        titleContentColor = Ink.Text,
        textContentColor = Ink.Muted,
    )
}

@Composable
private fun EditorLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = Ink.Violet,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun CropSlider(
    label: String,
    value: Float,
    colors: androidx.compose.material3.SliderColors,
    onChange: (Float) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Ink.Muted,
            modifier = Modifier.width(58.dp),
        )
        Slider(
            value = value.coerceIn(0f, 0.45f),
            onValueChange = onChange,
            valueRange = 0f..0.45f,
            colors = colors,
            modifier = Modifier
                .weight(1f)
                .semantics { contentDescription = "$label crop" },
        )
        Text(
            text = "${(value * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = Ink.Faint,
            modifier = Modifier.width(40.dp),
        )
    }
}

@Composable
private fun AspectButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(Ink.Raised)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$label aspect ratio" }
            .padding(horizontal = 10.dp, vertical = 7.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Ink.Text,
        )
    }
}
