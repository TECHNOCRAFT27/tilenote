package dev.tilenote.app.ui.workspace

import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.tilenote.app.ui.PagePanelState
import dev.tilenote.app.ui.UiState
import dev.tilenote.app.ui.WorkspaceViewModel
import dev.tilenote.app.ui.components.GlyphButton
import dev.tilenote.app.ui.media.formatDuration
import dev.tilenote.app.ui.media.loadImageBitmap
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.GlyphIcon
import dev.tilenote.app.ui.theme.Ink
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

    Column(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Ink.Panel)
            .border(
                BorderStroke(if (focused) 1.5.dp else 1.dp, if (focused) Ink.Violet else Ink.Hairline),
                RoundedCornerShape(8.dp),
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
            GlyphButton(
                glyph = Glyph.SPLIT,
                description = "Open a new panel",
                onClick = { vm.splitPanel(panel.id) },
                enabled = state.panels.size < 4,
                size = 36.dp,
                tint = Ink.Muted,
            )
            GlyphButton(
                glyph = Glyph.MAXIMISE,
                description = if (state.maximizedPanelId == panel.id) "Restore tile" else "Maximise tile",
                onClick = { vm.toggleMaximized(panel.id) },
                size = 36.dp,
                tint = if (state.maximizedPanelId == panel.id) Ink.Violet else Ink.Muted,
            )
            GlyphButton(
                glyph = Glyph.CLOSE,
                description = "Close panel",
                onClick = { vm.closePanel(panel.id) },
                size = 36.dp,
                tint = Ink.Muted,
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
            PageStage(state = state, page = page, panel = panel, vm = vm, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun PageStage(
    state: UiState,
    page: Page,
    panel: PagePanelState,
    vm: WorkspaceViewModel,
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

        // The custom View owns the ink surface and the pan/zoom transform; the overlay
        // below only carries media chips and follows the same viewport state.
        InkCanvas(
            page = page,
            tool = state.tool,
            colorArgb = state.colorArgb,
            strokeWidth = state.strokeWidth,
            eraserRadius = state.eraserRadius,
            paperStyle = state.library.settings.paperStyle,
            zoom = panel.zoom,
            panX = panel.panX,
            panY = panel.panY,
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
            PageElements(page = page, factor = factor, vm = vm, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun PageElements(
    page: Page,
    factor: Float,
    vm: WorkspaceViewModel,
    modifier: Modifier = Modifier,
) {
    var pendingDelete by remember { mutableStateOf<Element?>(null) }
    Box(modifier) {
        page.elements.forEach { element ->
            Box(
                Modifier
                    .offset(x = (element.x * factor).dp, y = (element.y * factor).dp)
                    .size((element.width * factor).dp, (element.height * factor).dp),
            ) {
                when (element.kind) {
                    ElementKind.IMAGE -> ImageElement(element, vm)
                    ElementKind.AUDIO -> AudioElement(element, vm)
                    else -> LinkElement(element, vm)
                }
                RemoveBadge(
                    description = "Remove ${element.kind}",
                    onClick = {
                        if (element.kind == ElementKind.AUDIO) {
                            pendingDelete = element
                        } else {
                            vm.removeElement(element.id)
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
                        vm.removeElement(target.id)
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
}

@Composable
private fun BoxScope.RemoveBadge(description: String, onClick: () -> Unit) {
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
private fun LinkElement(element: Element, vm: WorkspaceViewModel) {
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
private fun AudioElement(element: Element, vm: WorkspaceViewModel) {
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
private fun ImageElement(element: Element, vm: WorkspaceViewModel) {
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
            Image(
                bitmap = image,
                contentDescription = element.label.ifBlank { "Inserted image" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text(
                text = "Image",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = Ink.Faint,
            )
        }
    }
}
