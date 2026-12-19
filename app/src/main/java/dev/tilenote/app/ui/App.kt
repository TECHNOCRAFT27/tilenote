package dev.tilenote.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.tilenote.app.ui.library.LibrarySidebar
import dev.tilenote.app.ui.settings.SettingsScreen
import dev.tilenote.app.ui.theme.AppIcon
import dev.tilenote.app.ui.theme.AppIcons
import dev.tilenote.app.ui.theme.Ink
import dev.tilenote.app.ui.theme.Metrics
import dev.tilenote.app.ui.theme.TileNoteTheme
import dev.tilenote.app.ui.theme.inkShape
import dev.tilenote.app.ui.workspace.ToolDock
import dev.tilenote.app.ui.workspace.ToolSheet
import dev.tilenote.app.ui.workspace.ToolSlideOver
import dev.tilenote.app.ui.workspace.WorkspaceGrid
import dev.tilenote.core.document.layout.TileMode
import dev.tilenote.core.document.model.CanvasZoom
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * One state-driven shell: a 60 dp rail, a single collapsible library column, a compact
 * single-line top bar, the tiled pages and a floating or docked tool dock. Focus hides the
 * rail and library; Settings replaces the workspace without losing its own scroll state.
 */
@Composable
fun TileNoteApp(vm: WorkspaceViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    var sidebarWidth by remember { mutableStateOf(300.dp) }
    var searchRequest by remember { mutableIntStateOf(0) }
    var sheet by remember { mutableStateOf<ToolSheet?>(null) }
    var lastSheet by remember { mutableStateOf(ToolSheet.CALCULATOR) }
    // Hoisted above the theme key so changing a colour does not jump Settings to the top.
    val settingsScroll = rememberLazyListState()

    fun openSheet(target: ToolSheet) {
        lastSheet = target
        sheet = target
    }

    TileNoteTheme(theme = state.library.settings.theme) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Ink.Base)
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth >= Metrics.Breakpoint
                val pageOpen = state.focusedPanel != null
                val sidebarVisible = state.foldersVisible && state.pagesVisible

                BackHandler(enabled = state.section == Section.SETTINGS) { vm.showWorkspace() }
                BackHandler(enabled = state.section != Section.SETTINGS && state.focus) {
                    vm.toggleFullscreen()
                }
                BackHandler(
                    enabled = state.section != Section.SETTINGS && !wide && !state.focus &&
                        state.compactOpen && pageOpen,
                ) { vm.leaveCompactWorkspace() }
                BackHandler(enabled = sheet != null) { sheet = null }

                if (state.section == Section.SETTINGS) {
                    SettingsScreen(state, vm, settingsScroll)
                } else if (wide) {
                    Row(Modifier.fillMaxSize()) {
                        if (!state.focus) {
                            AppRail(
                                state = state,
                                vm = vm,
                                onSearch = {
                                    if (!sidebarVisible) vm.toggleSidebar()
                                    searchRequest++
                                },
                            )
                        }
                        AnimatedVisibility(
                            visible = !state.focus && sidebarVisible,
                            enter = expandHorizontally() + fadeIn(),
                            exit = shrinkHorizontally() + fadeOut(),
                        ) {
                            Row(Modifier.fillMaxHeight()) {
                                LibrarySidebar(
                                    state = state,
                                    vm = vm,
                                    searchRequest = searchRequest,
                                    modifier = Modifier.width(sidebarWidth).fillMaxHeight(),
                                )
                                ResizeHandle { delta ->
                                    sidebarWidth = (sidebarWidth + delta).coerceIn(
                                        Metrics.SidebarMinWidth,
                                        Metrics.SidebarMaxWidth,
                                    )
                                }
                            }
                        }
                        if (!state.focus && !sidebarVisible) {
                            RailHint("Library hidden · tap Folders to show it")
                        }
                        WorkspaceColumn(
                            state = state,
                            vm = vm,
                            compact = false,
                            onOpenSheet = ::openSheet,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                } else if ((state.compactOpen || state.focus) && pageOpen) {
                    WorkspaceColumn(
                        state = state,
                        vm = vm,
                        compact = true,
                        onOpenSheet = ::openSheet,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Row(Modifier.fillMaxSize()) {
                        if (!state.focus) {
                            AppRail(
                                state = state,
                                vm = vm,
                                onSearch = {
                                    if (state.focus) vm.toggleFullscreen()
                                    if (!sidebarVisible) vm.toggleSidebar()
                                    searchRequest++
                                },
                            )
                        }
                        AnimatedVisibility(
                            visible = sidebarVisible,
                            enter = expandHorizontally() + fadeIn(),
                            exit = shrinkHorizontally() + fadeOut(),
                        ) {
                            LibrarySidebar(
                                state = state,
                                vm = vm,
                                searchRequest = searchRequest,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        if (!sidebarVisible) {
                            RailHint("Library hidden · tap Folders to show it")
                        }
                    }
                }

                ToolSlideOver(
                    visible = sheet != null,
                    sheet = sheet ?: lastSheet,
                    state = state,
                    vm = vm,
                    onClose = { sheet = null },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

@Composable
private fun WorkspaceColumn(
    state: UiState,
    vm: WorkspaceViewModel,
    compact: Boolean,
    onOpenSheet: (ToolSheet) -> Unit,
    modifier: Modifier,
) {
    val floating = state.uiPrefs.toolbarFloating
    Box(modifier) {
        Column(Modifier.fillMaxSize()) {
            WorkspaceTopBar(state, vm, compact)
            if (state.panels.size > 1 && !state.focus) {
                PanelTabs(state, vm)
            }
            WorkspaceGrid(state = state, vm = vm, modifier = Modifier.weight(1f))
            MessageBar(state, vm)
            if (!floating) {
                ToolDock(
                    state = state,
                    vm = vm,
                    onOpenCalculator = { onOpenSheet(ToolSheet.CALCULATOR) },
                    onOpenAssistant = { onOpenSheet(ToolSheet.ASSISTANT) },
                )
            }
        }
        if (floating) {
            FloatingToolDock(state, vm, onOpenSheet)
        }
    }
}

/**
 * The floating variant keeps its position as a fraction of the workspace, so a rotation
 * lands it in the same relative place. A generous top strip is the drag handle.
 */
@Composable
private fun FloatingToolDock(
    state: UiState,
    vm: WorkspaceViewModel,
    onOpenSheet: (ToolSheet) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val dockWidth = minOf(660.dp, maxWidth - 16.dp)
        val dockHeight = Metrics.DockHeight + 22.dp
        val spanX = (maxWidth - dockWidth).coerceAtLeast(0.dp)
        val spanY = (maxHeight - dockHeight).coerceAtLeast(0.dp)
        var xFraction by remember { mutableFloatStateOf(state.uiPrefs.toolbarX) }
        var yFraction by remember { mutableFloatStateOf(state.uiPrefs.toolbarY) }

        LaunchedEffect(state.uiPrefs.toolbarX, state.uiPrefs.toolbarY) {
            xFraction = state.uiPrefs.toolbarX
            yFraction = state.uiPrefs.toolbarY
        }

        Column(
            Modifier
                .offset {
                    IntOffset(
                        (spanX * xFraction).roundToPx(),
                        (spanY * yFraction).roundToPx(),
                    )
                }
                .width(dockWidth)
                .clip(inkShape(16.dp))
                .background(Ink.Dock)
                .border(1.dp, Ink.BorderStrong, inkShape(16.dp)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(22.dp)
                    .pointerInput(spanX, spanY) {
                        val unitX = with(density) { spanX.toPx() }
                        val unitY = with(density) { spanY.toPx() }
                        detectDragGestures(
                            onDrag = { change, drag ->
                                change.consume()
                                if (unitX > 0f) {
                                    xFraction = (xFraction + drag.x / unitX).coerceIn(0f, 1f)
                                }
                                if (unitY > 0f) {
                                    yFraction = (yFraction + drag.y / unitY).coerceIn(0f, 1f)
                                }
                            },
                            onDragEnd = { vm.moveToolbar(xFraction, yFraction) },
                            onDragCancel = { vm.moveToolbar(xFraction, yFraction) },
                        )
                    }
                    .semantics { contentDescription = "Drag the floating toolbar" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .width(30.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Ink.Faint.copy(alpha = 0.7f)),
                )
            }
            ToolDock(
                state = state,
                vm = vm,
                floating = true,
                onOpenCalculator = { onOpenSheet(ToolSheet.CALCULATOR) },
                onOpenAssistant = { onOpenSheet(ToolSheet.ASSISTANT) },
            )
        }
    }
}

/**
 * Open-page strip for tiled sessions: one chip per panel with its notebook colour, the
 * page title, and a touch-sized close target. Tapping a chip focuses that tile. It hides
 * in Focus mode, where only the focused page matters.
 */
@Composable
private fun PanelTabs(state: UiState, vm: WorkspaceViewModel) {
    val scroll = rememberScrollState()
    Row(
        Modifier
            .fillMaxWidth()
            .height(38.dp)
            .background(Ink.Panel)
            .horizontalScroll(scroll)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        state.panels.forEach { panel ->
            val notebook = state.notebookOf(panel)
            val page = state.pageOf(panel)
            val active = panel.id == state.focusedPanel?.id
            val title = page?.title ?: "Missing page"
            val subtitle = notebook?.title.orEmpty()
            Row(
                Modifier
                    .height(28.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (active) Ink.Raised else Color.Transparent)
                    .border(
                        1.dp,
                        if (active) Ink.BorderStrong else Color.Transparent,
                        RoundedCornerShape(9.dp),
                    )
                    .clickable(role = Role.Tab) { vm.focusPanel(panel.id) }
                    .padding(start = 9.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(if (active) Ink.Violet else Ink.Faint),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) Ink.Text else Ink.Muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 150.dp),
                )
                if (subtitle.isNotBlank()) {
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = Ink.Faint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 96.dp),
                    )
                }
                Spacer(Modifier.width(3.dp))
                Box(
                    Modifier
                        .size(24.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .clickable(role = Role.Button) { vm.closePanel(panel.id) }
                        .semantics { contentDescription = "Close $title" },
                    contentAlignment = Alignment.Center,
                ) {
                    AppIcon(
                        icon = AppIcons.Close,
                        description = null,
                        tint = if (active) Ink.Muted else Ink.Faint,
                        size = 11.dp,
                    )
                }
            }
        }
    }
    HorizontalDivider(color = Ink.Hairline)
}

@Composable
private fun WorkspaceTopBar(state: UiState, vm: WorkspaceViewModel, compact: Boolean) {
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(Metrics.TopBarHeight)
            .background(Ink.Panel),
    ) {
        val roomy = maxWidth >= 620.dp
        val showSteppers = maxWidth >= 430.dp
        Column {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (compact) {
                    TopBarAction(
                        icon = AppIcons.Back,
                        description = "Back to pages",
                        onClick = vm::leaveCompactWorkspace,
                    )
                }
                Text(
                    text = state.notebook?.let { notebook ->
                        val page = state.page
                        if (page == null) {
                            notebook.title
                        } else {
                            "${notebook.title}  ·  ${page.title}"
                        }
                    } ?: if (state.panels.isEmpty()) "Workspace" else "Choose a page",
                    style = MaterialTheme.typography.titleMedium,
                    color = Ink.Text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                )

                if (state.panels.size > 1) {
                    if (roomy) {
                        ModeChip("Auto", state.tileMode == TileMode.AUTO) { vm.setTileMode(TileMode.AUTO) }
                        ModeChip("Main", state.tileMode == TileMode.MAIN) { vm.setTileMode(TileMode.MAIN) }
                        ModeChip("Grid", state.tileMode == TileMode.GRID) { vm.setTileMode(TileMode.GRID) }
                    } else {
                        ModeChip(
                            label = state.tileMode.name.lowercase().replaceFirstChar { it.uppercase() },
                            selected = true,
                            description = "Tile mode. Tap to change.",
                            onClick = { vm.setTileMode(nextTileMode(state.tileMode)) },
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }

                TopBarAction(
                    icon = AppIcons.Undo,
                    description = "Undo",
                    onClick = vm::undo,
                    enabled = state.canUndo,
                )
                TopBarAction(
                    icon = AppIcons.Redo,
                    description = "Redo",
                    onClick = vm::redo,
                    enabled = state.canRedo,
                )

                if (showSteppers) {
                    TopBarAction(
                        icon = AppIcons.ZoomOut,
                        description = "Zoom out",
                        onClick = { vm.zoomBy(-0.1f) },
                        enabled = state.focusedPanel != null && state.zoom > CanvasZoom.MIN,
                    )
                }
                Slider(
                    value = CanvasZoom.toSlider(state.zoom),
                    onValueChange = { vm.setZoom(CanvasZoom.fromSlider(it)) },
                    valueRange = 0f..1f,
                    enabled = state.focusedPanel != null,
                    modifier = Modifier
                        .width(if (roomy) 92.dp else 64.dp)
                        .padding(horizontal = 2.dp),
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
                    modifier = Modifier.width(34.dp),
                    textAlign = TextAlign.Center,
                )
                if (showSteppers) {
                    TopBarAction(
                        icon = AppIcons.ZoomIn,
                        description = "Zoom in",
                        onClick = { vm.zoomBy(0.1f) },
                        enabled = state.focusedPanel != null && state.zoom < CanvasZoom.MAX,
                    )
                }
                TopBarAction(
                    icon = AppIcons.ResetZoom,
                    description = "Reset zoom to 100% and centre the page",
                    onClick = vm::resetViewport,
                    enabled = state.focusedPanel != null &&
                        (state.zoom != 1f || state.panX != 0f || state.panY != 0f),
                )
                if (state.page != null && state.panels.size < 4) {
                    TopBarAction(
                        icon = AppIcons.Split,
                        description = "Open another page in a new panel",
                        onClick = vm::splitCurrentPanel,
                    )
                }
                TopBarAction(
                    icon = if (state.focus) AppIcons.FullscreenExit else AppIcons.Fullscreen,
                    description = if (state.focus) "Leave full screen" else "Write in full screen",
                    onClick = vm::toggleFullscreen,
                    selected = state.focus,
                    enabled = state.focusedPanel != null,
                )
            }
            HorizontalDivider(color = Ink.Hairline)
        }
    }
}

@Composable
private fun TopBarAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    selected: Boolean = false,
) {
    Box(
        Modifier
            .size(32.dp)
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
            .padding(horizontal = 8.dp, vertical = 4.dp),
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
            .padding(horizontal = 14.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.labelMedium,
            color = Ink.Text,
            modifier = Modifier.weight(1f),
        )
        AppIcon(AppIcons.Close, "Dismiss", Ink.Muted, size = 13.dp)
    }
}

@Composable
private fun ResizeHandle(onDrag: (Dp) -> Unit) {
    val density = LocalDensity.current
    Box(
        Modifier
            .width(7.dp)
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
private fun AppRail(
    state: UiState,
    vm: WorkspaceViewModel,
    onSearch: () -> Unit,
) {
    val sidebarVisible = state.foldersVisible && state.pagesVisible
    Column(
        Modifier
            .width(Metrics.RailWidth)
            .fillMaxHeight()
            .background(Ink.Rail),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Ink.VioletDeep)
                .border(1.dp, Ink.Violet.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "T",
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = Ink.Text,
            )
        }
        Spacer(Modifier.height(18.dp))
        RailItem(
            icon = AppIcons.Notes,
            label = "Notes",
            selected = state.section == Section.WORKSPACE && !state.focus,
            onClick = {
                vm.showWorkspace()
                if (state.focus) vm.toggleFullscreen()
            },
        )
        RailItem(
            icon = AppIcons.Folders,
            label = "Folders",
            selected = sidebarVisible,
            onClick = vm::toggleSidebar,
        )
        RailItem(
            icon = AppIcons.Search,
            label = "Search",
            selected = false,
            onClick = onSearch,
        )
        RailItem(
            icon = AppIcons.Focus,
            label = "Focus",
            selected = state.focus,
            onClick = vm::toggleFullscreen,
        )
        RailItem(
            icon = AppIcons.Settings,
            label = "Settings",
            selected = state.section == Section.SETTINGS,
            onClick = vm::openSettings,
        )
        Spacer(Modifier.weight(1f))
        LocalIndicator(state)
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun RailItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .padding(horizontal = 7.dp, vertical = 2.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Ink.Raised else Color.Transparent)
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 7.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        AppIcon(
            icon = icon,
            description = null,
            tint = if (selected) Ink.Violet else Ink.Muted,
            size = Metrics.IconRail,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
            color = if (selected) Ink.Text else Ink.Muted,
            maxLines = 1,
        )
    }
}

@Composable
private fun LocalIndicator(state: UiState) {
    Column(
        Modifier.padding(bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(7.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(if (state.saveError == null) Ink.Success else Ink.Danger),
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (state.saveError == null) "Local" else "Error",
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp),
            color = if (state.saveError == null) Ink.Muted else Ink.Danger,
        )
    }
}

@Composable
private fun RailHint(text: String) {
    Box(
        Modifier
            .width(180.dp)
            .padding(18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = Ink.Muted,
            textAlign = TextAlign.Center,
        )
    }
}
