package dev.tilenote.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tilenote.app.ui.components.GlyphButton
import dev.tilenote.app.ui.library.FolderSidebar
import dev.tilenote.app.ui.library.PagesPanel
import dev.tilenote.app.ui.settings.SettingsScreen
import dev.tilenote.app.ui.theme.Glyph
import dev.tilenote.app.ui.theme.GlyphIcon
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.app.ui.theme.Metrics
import dev.tilenote.app.ui.theme.TileNoteTheme
import dev.tilenote.app.ui.workspace.ToolDock
import dev.tilenote.app.ui.workspace.WorkspaceGrid
import dev.tilenote.core.document.layout.TileMode
import dev.tilenote.core.document.model.CanvasZoom
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * One state-driven shell. Wide screens keep the rail, folders, pages and workspace on
 * screen together with draggable column edges; narrow screens swap between the page list
 * and the workspace. Focus hides every column except the pages themselves.
 */
@Composable
fun TileNoteApp(vm: WorkspaceViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var foldersWidth by remember { mutableStateOf(Metrics.FoldersWidth) }
    var pagesWidth by remember { mutableStateOf(Metrics.PagesWidth) }
    TileNoteTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(Ink.Base)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= Metrics.Breakpoint
                val pageOpen = state.focusedPanel != null

                BackHandler(enabled = state.section == Section.SETTINGS) { vm.showWorkspace() }
                BackHandler(enabled = state.section != Section.SETTINGS && state.focus) {
                    vm.toggleFullscreen()
                }
                BackHandler(
                    enabled = state.section != Section.SETTINGS && !wide && !state.focus &&
                        state.compactOpen && pageOpen,
                ) { vm.leaveCompactWorkspace() }

                if (state.section == Section.SETTINGS) {
                    SettingsScreen(state, vm)
                } else if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        if (!state.focus) {
                            AppRail(state, vm, showFolders = true)
                            if (state.foldersVisible) {
                                FolderSidebar(
                                    state = state,
                                    vm = vm,
                                    modifier = Modifier.width(foldersWidth).fillMaxHeight(),
                                )
                                ResizeHandle { delta ->
                                    foldersWidth = (foldersWidth + delta)
                                        .coerceIn(Metrics.FoldersMinWidth, Metrics.FoldersMaxWidth)
                                }
                            }
                            if (state.pagesVisible) {
                                PagesPanel(
                                    state = state,
                                    vm = vm,
                                    modifier = Modifier.width(pagesWidth).fillMaxHeight(),
                                )
                                ResizeHandle { delta ->
                                    pagesWidth = (pagesWidth + delta)
                                        .coerceIn(Metrics.PagesMinWidth, Metrics.PagesMaxWidth)
                                }
                            }
                        }
                        WorkspaceColumn(state, vm, Modifier.weight(1f).fillMaxHeight(), compact = false)
                    }
                } else if (state.compactOpen && pageOpen) {
                    WorkspaceColumn(state, vm, Modifier.fillMaxSize(), compact = true)
                } else {
                    Row(Modifier.fillMaxSize()) {
                        AppRail(state, vm, showFolders = false)
                        PagesPanel(
                            state = state,
                            vm = vm,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceColumn(
    state: UiState,
    vm: WorkspaceViewModel,
    modifier: Modifier,
    compact: Boolean,
) {
    Column(modifier) {
        WorkspaceTopBar(state, vm, compact)
        WorkspaceTabs(state, vm)
        WorkspaceGrid(state = state, vm = vm, modifier = Modifier.weight(1f))
        MessageBar(state, vm)
        ToolDock(state = state, vm = vm)
    }
}

@Composable
private fun WorkspaceTabs(state: UiState, vm: WorkspaceViewModel) {
    if (state.panels.size < 2) return
    Row(
        Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(Ink.Base)
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        state.panels.forEach { panel ->
            val page = state.pageOf(panel)
            val selected = state.focusedPanel?.id == panel.id
            Row(
                Modifier
                    .padding(start = 6.dp, top = 4.dp, bottom = 4.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (selected) Ink.VioletWash else Ink.Raised)
                    .clickable(role = Role.Tab) { vm.focusPanel(panel.id) }
                    .semantics {
                        contentDescription = "Switch to ${page?.title ?: "page"}"
                    }
                    .padding(start = 9.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = page?.title ?: "Page",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) Ink.Text else Ink.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 142.dp),
                )
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .clickable(role = Role.Button) { vm.closePanel(panel.id) }
                        .semantics { contentDescription = "Close ${page?.title ?: "page"}" },
                    contentAlignment = Alignment.Center,
                ) {
                    GlyphIcon(Glyph.CLOSE, Ink.Faint, Modifier.size(12.dp))
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        if (state.panels.size < 4) {
            Box(
                Modifier
                    .padding(end = 6.dp)
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .clickable(role = Role.Button) { vm.splitCurrentPanel() }
                    .semantics { contentDescription = "Open another page in a new panel" },
                contentAlignment = Alignment.Center,
            ) {
                GlyphIcon(Glyph.PLUS, Ink.Muted, Modifier.size(13.dp))
            }
        }
    }
}

@Composable
private fun WorkspaceTopBar(state: UiState, vm: WorkspaceViewModel, compact: Boolean) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(Metrics.TopBarHeight)
            .background(Ink.Panel)
            .padding(horizontal = 8.dp),
    ) {
        // Keep the title, mode chips and full zoom cluster together only when the column
        // is wide enough; a narrow workspace drops the ±10% buttons so the slider itself
        // still fits and every zoom control stays reachable.
        val roomy = maxWidth >= 560.dp
        val showSteppers = maxWidth >= 420.dp
        Row(
            Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (compact) {
                GlyphButton(
                    glyph = Glyph.BACK,
                    description = "Back to pages",
                    onClick = vm::leaveCompactWorkspace,
                    size = 36.dp,
                    tint = Ink.Muted,
                )
            }
            Column(
                Modifier
                    .weight(1f)
                    .padding(horizontal = 6.dp),
            ) {
                Text(
                    text = state.notebook?.title ?: "Workspace",
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = state.page?.let { "Page ${state.pageIndex + 1} · ${it.title}" }
                        ?: if (state.panels.isEmpty()) "No page open" else "Choose a page",
                    style = MaterialTheme.typography.labelSmall,
                    color = Ink.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (state.panels.size > 1) {
                if (roomy) {
                    ModeChip("Auto", state.tileMode == TileMode.AUTO) { vm.setTileMode(TileMode.AUTO) }
                    ModeChip("Main", state.tileMode == TileMode.MAIN) { vm.setTileMode(TileMode.MAIN) }
                    ModeChip("Grid", state.tileMode == TileMode.GRID) { vm.setTileMode(TileMode.GRID) }
                } else {
                    ModeChip(
                        label = when (state.tileMode) {
                            TileMode.AUTO -> "Auto"
                            TileMode.MAIN -> "Main"
                            TileMode.GRID -> "Grid"
                        },
                        selected = true,
                        description = "Tile mode ${state.tileMode.name.lowercase()}. Tap to change.",
                        onClick = { vm.setTileMode(nextTileMode(state.tileMode)) },
                    )
                }
                Spacer(Modifier.width(8.dp))
            }

            if (showSteppers) {
                GlyphButton(
                    glyph = Glyph.ZOOM_OUT,
                    description = "Zoom out",
                    onClick = { vm.zoomBy(-0.1f) },
                    size = 36.dp,
                    enabled = state.focusedPanel != null && state.zoom > CanvasZoom.MIN,
                )
            }
            Slider(
                value = CanvasZoom.toSlider(state.zoom),
                onValueChange = { vm.setZoom(CanvasZoom.fromSlider(it)) },
                valueRange = 0f..1f,
                enabled = state.focusedPanel != null,
                modifier = Modifier
                    .width(if (roomy) 116.dp else 88.dp)
                    .padding(horizontal = 4.dp),
                colors = SliderDefaults.colors(
                    thumbColor = Ink.Violet,
                    activeTrackColor = Ink.Violet,
                    inactiveTrackColor = Ink.Hairline,
                ),
            )
            Text(
                text = "${(state.zoom * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelSmall,
                color = Ink.Muted,
                modifier = Modifier.width(38.dp),
                textAlign = TextAlign.Center,
            )
            if (showSteppers) {
                GlyphButton(
                    glyph = Glyph.ZOOM_IN,
                    description = "Zoom in",
                    onClick = { vm.zoomBy(0.1f) },
                    size = 36.dp,
                    enabled = state.focusedPanel != null && state.zoom < CanvasZoom.MAX,
                )
            }
            GlyphButton(
                glyph = Glyph.RESET,
                description = "Reset zoom to 100% and centre the page",
                onClick = vm::resetViewport,
                size = 36.dp,
                enabled = state.focusedPanel != null && (state.zoom != 1f || state.panX != 0f || state.panY != 0f),
            )
            GlyphButton(
                glyph = Glyph.FOCUS,
                description = if (state.focus) "Leave full screen" else "Write in full screen",
                onClick = vm::toggleFullscreen,
                selected = state.focus,
                size = 36.dp,
                enabled = state.focusedPanel != null,
            )
        }
    }
}

@Composable
private fun ModeChip(
    label: String,
    selected: Boolean,
    description: String = "$label tile mode",
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .padding(horizontal = 1.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) Ink.VioletWash else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 9.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Ink.Violet else Ink.Faint,
        )
    }
}

private fun nextTileMode(mode: TileMode): TileMode = when (mode) {
    TileMode.AUTO -> TileMode.MAIN
    TileMode.MAIN -> TileMode.GRID
    TileMode.GRID -> TileMode.AUTO
}

@Composable
private fun MessageBar(state: UiState, vm: WorkspaceViewModel) {
    val message = state.message
    LaunchedEffect(message) {
        if (message != null) {
            delay(4200)
            vm.dismissMessage()
        }
    }
    if (message == null) return
    Row(
        Modifier
            .fillMaxWidth()
            .background(Ink.VioletWash)
            .clickable(role = Role.Button) { vm.dismissMessage() }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            color = Ink.Text,
            modifier = Modifier.weight(1f),
        )
        GlyphIcon(Glyph.CLOSE, Ink.Muted, Modifier.size(13.dp))
    }
}

@Composable
private fun ResizeHandle(onDrag: (Dp) -> Unit) {
    val density = LocalDensity.current
    Box(
        Modifier
            .width(9.dp)
            .fillMaxHeight()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, amount ->
                    change.consume()
                    onDrag(with(density) { amount.toDp() })
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(Ink.Hairline),
        )
    }
}

@Composable
private fun AppRail(state: UiState, vm: WorkspaceViewModel, showFolders: Boolean) {
    Column(
        Modifier
            .width(Metrics.RailWidth)
            .fillMaxHeight()
            .background(Ink.Panel),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Ink.VioletDeep),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "T",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                color = Ink.Text,
            )
        }
        Spacer(Modifier.height(24.dp))
        RailItem(
            glyph = Glyph.LIBRARY,
            label = "Notes",
            selected = state.section == Section.WORKSPACE && !state.focus,
            onClick = { vm.showWorkspace(); if (state.focus) vm.toggleFullscreen() },
        )
        if (showFolders) {
            RailItem(
                glyph = Glyph.FOLDER,
                label = "Folders",
                selected = state.foldersVisible,
                onClick = vm::toggleFolders,
            )
            RailItem(
                glyph = Glyph.PAGE,
                label = "Pages",
                selected = state.pagesVisible,
                onClick = vm::togglePages,
            )
        }
        RailItem(
            glyph = Glyph.SETTINGS,
            label = "Settings",
            selected = state.section == Section.SETTINGS,
            onClick = vm::openSettings,
        )
        Spacer(Modifier.weight(1f))
        RailItem(
            glyph = Glyph.FOCUS,
            label = "Focus",
            selected = state.focus,
            onClick = vm::toggleFullscreen,
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "M1",
            style = MaterialTheme.typography.labelSmall,
            color = Ink.Muted.copy(alpha = 0.55f),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun RailItem(
    glyph: Glyph,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) Ink.VioletWash else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        GlyphIcon(
            glyph = glyph,
            tint = if (selected) Ink.Violet else Ink.Muted,
            modifier = Modifier.size(21.dp),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) Ink.Text else Ink.Muted,
            maxLines = 1,
        )
    }
}
