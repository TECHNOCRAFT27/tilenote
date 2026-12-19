package dev.tilenote.app.ui

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dev.tilenote.app.bridge.BridgeClient
import dev.tilenote.app.export.ExportFormat
import dev.tilenote.app.export.PageExporter
import dev.tilenote.app.ui.media.readAudioDurationMs
import dev.tilenote.core.document.calc.SmartCalc
import dev.tilenote.core.document.edit.UndoRedo
import dev.tilenote.core.document.layout.TileLayout
import dev.tilenote.core.document.layout.TileMode
import dev.tilenote.core.document.model.CanvasZoom
import dev.tilenote.core.document.model.AppSettings
import dev.tilenote.core.document.model.DockGroups
import dev.tilenote.core.document.model.Element
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.Library
import dev.tilenote.core.document.model.Notebook
import dev.tilenote.core.document.model.PAGE_HEIGHT
import dev.tilenote.core.document.model.PAGE_WIDTH
import dev.tilenote.core.document.model.Page
import dev.tilenote.core.document.model.PaperStyle
import dev.tilenote.core.document.model.SavedTheme
import dev.tilenote.core.document.model.Stroke
import dev.tilenote.core.document.model.ThemeMode
import dev.tilenote.core.document.model.ThemePreset
import dev.tilenote.core.document.model.ThemeSettings
import dev.tilenote.core.document.model.ToolKind
import dev.tilenote.core.document.model.ToolSizes
import dev.tilenote.core.document.store.LibraryStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

enum class Section { WORKSPACE, SETTINGS }

object InkArgb {
    data class Swatch(val argb: Int, val name: String)

    const val GRAPHITE = 0xFF232A3A.toInt()
    const val PAPER_INK = 0xFFE9ECF4.toInt()

    val pen = listOf(
        Swatch(GRAPHITE, "Graphite"),
        Swatch(0xFF5B45E0.toInt(), "Violet"),
        Swatch(0xFF3B5BDB.toInt(), "Indigo"),
        Swatch(0xFF2F6F68.toInt(), "Teal"),
        Swatch(0xFF2F6B3F.toInt(), "Forest"),
        Swatch(0xFFB7791F.toInt(), "Ochre"),
        Swatch(0xFFC2544D.toInt(), "Coral"),
        Swatch(0xFFB23A6B.toInt(), "Rose"),
        Swatch(PAPER_INK, "Paper"),
    )

    /** Dark paper needs light ink to stay legible; warm paper keeps graphite. */
    fun defaultFor(paperArgb: Int): Int {
        val r = (paperArgb shr 16) and 0xFF
        val g = (paperArgb shr 8) and 0xFF
        val b = paperArgb and 0xFF
        val luminance = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        return if (luminance < 0.45f) PAPER_INK else GRAPHITE
    }

    val highlighter = listOf(
        Swatch(0xFFF2D45C.toInt(), "Yellow"),
        Swatch(0xFF9FE0B5.toInt(), "Mint"),
        Swatch(0xFF9CCBEF.toInt(), "Sky"),
        Swatch(0xFFCDBBF5.toInt(), "Lilac"),
        Swatch(0xFFF5C09A.toInt(), "Peach"),
        Swatch(0xFFF2A7BA.toInt(), "Rose"),
    )

    fun paletteFor(tool: ToolKind): List<Swatch> =
        if (tool == ToolKind.MARKER) highlighter else pen
}

/** Continuous thickness ranges in page units, used by the dock slider. */
object StrokeRange {
    val pen = 2f..16f
    val marker = 8f..36f
    val eraser = 12f..64f

    fun forTool(tool: ToolKind): ClosedFloatingPointRange<Float> = when (tool) {
        ToolKind.MARKER -> marker
        ToolKind.ERASER -> eraser
        else -> pen
    }
}

data class PagePanelState(
    val id: String,
    val notebookId: String,
    val pageId: String,
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
)

data class UiState(
    val library: Library = Library(),
    val section: Section = Section.WORKSPACE,
    val panels: List<PagePanelState> = emptyList(),
    val focusedPanelId: String? = null,
    val tileMode: TileMode = TileMode.AUTO,
    val splitA: Float = 0.58f,
    val splitB: Float = 0.5f,
    val maximizedPanelId: String? = null,
    val tool: ToolKind = ToolKind.PEN,
    val colorArgb: Int = InkArgb.GRAPHITE,
    val sizeIndex: Int = 1,
    val eraserIndex: Int = 1,
    /** Fine adjustment from the thickness slider; null follows the size preset. */
    val strokeWidthOverride: Float? = null,
    val search: String = "",
    val selectedSubject: String? = null,
    val foldersVisible: Boolean = true,
    val pagesVisible: Boolean = true,
    val compactOpen: Boolean = false,
    val focus: Boolean = false,
    val ruler: Boolean = false,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val storePath: String = "",
    val saveError: String? = null,
    val message: String? = null,
    /** Optional local TileNote Bridge (Settings → Bridge). Never contacted until asked. */
    val bridgeUrl: String = "",
    val bridgeBusy: Boolean = false,
    val bridgeStatus: String = "",
) {
    val focusedPanel: PagePanelState?
        get() = panels.firstOrNull { it.id == focusedPanelId } ?: panels.firstOrNull()

    /** Viewport of the focused tile; each tile keeps its own pan/zoom while open. */
    val zoom: Float get() = focusedPanel?.zoom ?: 1f
    val panX: Float get() = focusedPanel?.panX ?: 0f
    val panY: Float get() = focusedPanel?.panY ?: 0f

    fun notebookOf(panel: PagePanelState): Notebook? =
        library.notebooks.firstOrNull { it.id == panel.notebookId }

    fun pageOf(panel: PagePanelState): Page? =
        notebookOf(panel)?.pages?.firstOrNull { it.id == panel.pageId }

    val notebook: Notebook? get() = focusedPanel?.let(::notebookOf)
    val page: Page? get() = focusedPanel?.let(::pageOf)

    val pageIndex: Int
        get() {
            val nb = notebook ?: return -1
            val id = page?.id ?: return -1
            return nb.pages.indexOfFirst { it.id == id }
        }

    val effectiveTileMode: TileMode
        get() = TileLayout.resolve(panels.size, tileMode)

    val uiPrefs get() = library.settings.ui
    val theme get() = library.settings.theme

    val strokeWidth: Float
        get() = strokeWidthOverride ?: ToolSizes.width(tool, sizeIndex)

    val eraserRadius: Float
        get() = ToolSizes.eraser(eraserIndex)
}

private data class PanelContent(
    val strokes: List<Stroke>,
    val elements: List<Element>,
)

/**
 * Owns the document, the open page panels, tool state and saving.
 *
 * Panels are session state: the document persists `lastNotebookId` / `lastPageId`, and a
 * fresh launch reopens one panel there. Undo history is kept per panel so switching a
 * focused tile never applies another page's history.
 */
class WorkspaceViewModel(app: Application) : AndroidViewModel(app) {
    private val store = LibraryStore(File(app.filesDir, "tilenote"))
    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "tilenote-save").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())
    private val histories = HashMap<String, UndoRedo<PanelContent>>()
    private val bridgeClient = BridgeClient(app)
    private val bridgePrefs = app.getSharedPreferences("bridge", Context.MODE_PRIVATE)
    private val network = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "tilenote-bridge").apply { isDaemon = true }
    }
    private val _state = MutableStateFlow(UiState(storePath = store.path))
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        val loaded = store.load() ?: Library()
        val notebook = loaded.notebooks.firstOrNull { it.id == loaded.lastNotebookId }
            ?: loaded.notebooks.firstOrNull()
        val page = notebook?.pages?.firstOrNull { it.id == loaded.lastPageId }
            ?: notebook?.pages?.firstOrNull()
        val panel = if (notebook != null && page != null) {
            PagePanelState(UUID.randomUUID().toString(), notebook.id, page.id)
        } else {
            null
        }
        val savedBridge = bridgePrefs.getString("url", "").orEmpty()
        _state.value = _state.value.copy(
            library = loaded.copy(
                lastNotebookId = notebook?.id,
                lastPageId = page?.id,
            ),
            panels = listOfNotNull(panel),
            focusedPanelId = panel?.id,
            colorArgb = InkArgb.defaultFor(loaded.settings.theme.pageArgb),
            foldersVisible = loaded.settings.ui.foldersVisible,
            pagesVisible = loaded.settings.ui.pagesVisible,
            bridgeUrl = savedBridge,
            bridgeStatus = if (savedBridge.isBlank()) {
                ""
            } else {
                "Bridge address saved on this device. Push or pull when you are on the same Wi-Fi."
            },
        ).withFlags()
    }

    // --- navigation -----------------------------------------------------------------

    fun showWorkspace() = _state.update { it.copy(section = Section.WORKSPACE) }

    fun openSettings() = _state.update { it.copy(section = Section.SETTINGS) }

    fun selectNotebook(notebookId: String) {
        val notebook = _state.value.library.notebooks.firstOrNull { it.id == notebookId } ?: return
        val page = notebook.pages.firstOrNull() ?: createPageIn(notebook)
        openPage(notebook.id, page.id)
    }

    fun openPage(notebookId: String, pageId: String, inNewPanel: Boolean = false) {
        val current = _state.value
        val notebook = current.library.notebooks.firstOrNull { it.id == notebookId } ?: return
        val page = notebook.pages.firstOrNull { it.id == pageId } ?: return
        if (inNewPanel && current.panels.size >= TileLayout.MAX_PANELS) {
            notify("Four panels is the maximum. Close one first.")
            return
        }
        val focused = current.focusedPanel
        val targetId = if (inNewPanel || focused == null) {
            UUID.randomUUID().toString()
        } else {
            focused.id
        }
        val previous = current.panels.firstOrNull { it.id == targetId }
        if (previous != null && (previous.pageId != page.id || previous.notebookId != notebook.id)) {
            histories.remove(targetId)
        }
        _state.update { st ->
            val panels = if (previous == null) {
                st.panels + PagePanelState(targetId, notebook.id, page.id)
            } else {
                st.panels.map {
                    if (it.id == targetId) it.copy(notebookId = notebook.id, pageId = page.id) else it
                }
            }
            st.copy(
                panels = panels,
                focusedPanelId = targetId,
                compactOpen = true,
                section = Section.WORKSPACE,
            ).withFlags().syncLast()
        }
        persist()
    }

    fun openInNewPanel(notebookId: String, pageId: String) =
        openPage(notebookId, pageId, inNewPanel = true)

    fun splitCurrentPanel() {
        val panel = _state.value.focusedPanel ?: return
        openPage(panel.notebookId, panel.pageId, inNewPanel = true)
    }

    fun splitPanel(panelId: String) {
        val panel = _state.value.panels.firstOrNull { it.id == panelId } ?: return
        focusPanel(panelId)
        openPage(panel.notebookId, panel.pageId, inNewPanel = true)
    }

    fun focusPanel(panelId: String) {
        if (_state.value.panels.none { it.id == panelId }) return
        _state.update {
            it.copy(
                focusedPanelId = panelId,
                maximizedPanelId = if (it.focus) panelId else it.maximizedPanelId,
            ).withFlags().syncLast()
        }
    }

    fun closePanel(panelId: String) {
        histories.remove(panelId)
        _state.update { st ->
            val index = st.panels.indexOfFirst { it.id == panelId }
            val remaining = st.panels.filterNot { it.id == panelId }
            val nextFocus = when {
                remaining.isEmpty() -> null
                st.focusedPanelId != panelId -> st.focusedPanelId
                else -> remaining[index.coerceAtMost(remaining.lastIndex)].id
            }
            st.copy(
                panels = remaining,
                focusedPanelId = nextFocus,
                maximizedPanelId = st.maximizedPanelId.takeIf { it != panelId },
                compactOpen = remaining.isNotEmpty() && st.compactOpen,
                focus = st.focus && remaining.isNotEmpty(),
            ).withFlags().syncLast()
        }
        persist()
    }

    fun toggleMaximized(panelId: String) {
        _state.update {
            it.copy(maximizedPanelId = if (it.maximizedPanelId == panelId) null else panelId)
                .withFlags()
        }
    }

    fun clearMaximized() = _state.update { it.copy(maximizedPanelId = null) }

    fun setTileMode(mode: TileMode) =
        _state.update { it.copy(tileMode = mode, maximizedPanelId = null) }

    fun setSplitA(value: Float) =
        _state.update { it.copy(splitA = value.coerceIn(TileLayout.MIN_SPLIT_A, TileLayout.MAX_SPLIT_A)) }

    fun setSplitB(value: Float) =
        _state.update { it.copy(splitB = value.coerceIn(TileLayout.MIN_SPLIT_B, TileLayout.MAX_SPLIT_B)) }

    /** Full-screen writing: hide the side columns and show only the focused page. */
    fun toggleFullscreen() {
        _state.update { st ->
            val panel = st.focusedPanel ?: return@update st.copy(focus = false)
            if (st.focus) {
                st.copy(focus = false, maximizedPanelId = null)
            } else {
                st.copy(focus = true, maximizedPanelId = panel.id, section = Section.WORKSPACE)
            }
        }
    }

    fun toggleFolders() {
        _state.update { st ->
            val visible = !st.foldersVisible
            st.copy(
                foldersVisible = visible,
                library = st.library.copy(
                    settings = st.library.settings.copy(
                        ui = st.library.settings.ui.copy(foldersVisible = visible),
                    ),
                ),
            )
        }
        persist()
    }

    fun togglePages() {
        _state.update { st ->
            val visible = !st.pagesVisible
            st.copy(
                pagesVisible = visible,
                library = st.library.copy(
                    settings = st.library.settings.copy(
                        ui = st.library.settings.ui.copy(pagesVisible = visible),
                    ),
                ),
            )
        }
        persist()
    }

    /** One remembered switch for the unified library sidebar. */
    fun toggleSidebar() {
        val show = !(_state.value.foldersVisible && _state.value.pagesVisible)
        _state.update { st ->
            st.copy(
                foldersVisible = show,
                pagesVisible = show,
                library = st.library.copy(
                    settings = st.library.settings.copy(
                        ui = st.library.settings.ui.copy(
                            foldersVisible = show,
                            pagesVisible = show,
                        ),
                    ),
                ),
            )
        }
        persist()
    }

    fun leaveCompactWorkspace() = _state.update { it.copy(compactOpen = false) }

    fun setSearch(query: String) = _state.update { it.copy(search = query) }

    fun setSubject(subject: String?) = _state.update { it.copy(selectedSubject = subject) }

    // --- tools ----------------------------------------------------------------------

    fun setTool(tool: ToolKind) = _state.update {
        it.copy(
            tool = tool,
            strokeWidthOverride = if (tool == it.tool) it.strokeWidthOverride else null,
            ruler = if (tool == ToolKind.ERASER) false else it.ruler,
        )
    }

    /** Straight-edge mode: freehand input is snapped to the gesture's start and end. */
    fun toggleRuler() = _state.update { it.copy(ruler = !it.ruler) }

    fun setColor(argb: Int) = _state.update { it.copy(colorArgb = argb) }

    fun setSizeIndex(index: Int) = _state.update {
        it.copy(sizeIndex = index.coerceIn(0, 2), strokeWidthOverride = null)
    }

    fun setEraserIndex(index: Int) = _state.update { it.copy(eraserIndex = index.coerceIn(0, 2)) }

    fun setStrokeWidth(width: Float) = _state.update {
        if (it.tool == ToolKind.ERASER) {
            it
        } else {
            val range = StrokeRange.forTool(it.tool)
            it.copy(strokeWidthOverride = width.coerceIn(range))
        }
    }

    /** Keep a custom ink colour in the dock, newest last, capped so the row stays short. */
    fun saveColor(argb: Int) {
        _state.update { current ->
            val saved = current.library.settings.savedColors
            if (argb in saved) {
                current
            } else {
                current.copy(
                    library = current.library.copy(
                        settings = current.library.settings.copy(
                            savedColors = (saved + argb).takeLast(MAX_SAVED_COLORS),
                        ),
                    ),
                )
            }
        }
        persist()
    }

    fun removeSavedColor(argb: Int) {
        _state.update { current ->
            val saved = current.library.settings.savedColors
            if (argb !in saved) {
                current
            } else {
                current.copy(
                    library = current.library.copy(
                        settings = current.library.settings.copy(savedColors = saved - argb),
                    ),
                )
            }
        }
        persist()
    }

    fun zoomBy(delta: Float) = setZoom(_state.value.zoom + delta)

    fun setZoom(value: Float) {
        val id = _state.value.focusedPanel?.id ?: return
        setPanelViewport(id, CanvasZoom.clamp(value), _state.value.panX, _state.value.panY)
    }

    /**
     * Pinch gestures belong to one tile, but the zoom controls act on the focused one.
     * Keeping the viewport on the panel means a split workspace never yanks another page.
     */
    fun setPanelViewport(panelId: String, zoom: Float, panX: Float, panY: Float) {
        val clampedZoom = CanvasZoom.clamp(zoom)
        _state.update { current ->
            val panel = current.panels.firstOrNull { it.id == panelId } ?: return@update current
            // The view reports the settled viewport after a zoom; skip the copy when it
            // already matches so the canvas does not recompose for nothing.
            if (panel.zoom == clampedZoom && panel.panX == panX && panel.panY == panY) {
                return@update current
            }
            current.copy(
                panels = current.panels.map {
                    if (it.id == panelId) {
                        it.copy(zoom = clampedZoom, panX = panX, panY = panY)
                    } else {
                        it
                    }
                },
            )
        }
    }

    fun resetViewport() {
        val id = _state.value.focusedPanel?.id ?: return
        setPanelViewport(id, 1f, 0f, 0f)
    }

    fun setPaperStyle(style: String) {
        val normalized = PaperStyle.normalize(style)
        _state.update {
            it.copy(library = it.library.copy(settings = it.library.settings.copy(paperStyle = normalized)))
        }
        persist()
    }

    // --- appearance -----------------------------------------------------------------

    private fun updateSettings(transform: (AppSettings) -> AppSettings) {
        _state.update { current ->
            current.copy(
                library = current.library.copy(settings = transform(current.library.settings)),
            )
        }
        persist()
    }

    private fun updateTheme(transform: (ThemeSettings) -> ThemeSettings) {
        updateSettings { it.copy(theme = transform(it.theme)) }
    }

    fun setThemeMode(mode: String) {
        when (ThemeMode.normalize(mode)) {
            ThemeMode.LIGHT -> selectThemePreset(ThemePreset.LIGHT)
            ThemeMode.CUSTOM -> selectThemePreset(ThemePreset.CUSTOM)
            else -> selectThemePreset(ThemePreset.PURE_BLACK)
        }
    }

    /** Apply one built-in preset, including its default accent and paper stock. */
    fun selectThemePreset(preset: String) {
        val normalized = ThemePreset.normalize(preset)
        val mode = when (normalized) {
            ThemePreset.LIGHT -> ThemeMode.LIGHT
            ThemePreset.CUSTOM -> ThemeMode.CUSTOM
            else -> ThemeMode.DARK
        }
        updateTheme {
            it.copy(
                mode = mode,
                preset = normalized,
                accentArgb = ThemePreset.accent(normalized),
                pageArgb = ThemePreset.page(normalized),
                toolbarArgb = if (normalized == ThemePreset.CUSTOM) it.toolbarArgb else null,
            )
        }
        val ink = InkArgb.defaultFor(ThemePreset.page(normalized))
        _state.update { current ->
            if (current.colorArgb == InkArgb.GRAPHITE || current.colorArgb == InkArgb.PAPER_INK) {
                current.copy(colorArgb = ink)
            } else {
                current
            }
        }
    }

    fun setAccent(argb: Int) = updateTheme { it.copy(accentArgb = argb) }

    fun setToolbarColor(argb: Int?) = updateTheme { it.copy(toolbarArgb = argb) }

    fun setPageColor(argb: Int) = updateTheme { it.copy(pageArgb = argb) }

    fun saveTheme(name: String) {
        val clean = name.trim().ifBlank { "My theme" }.take(40)
        val theme = _state.value.theme
        val saved = SavedTheme(
            id = UUID.randomUUID().toString(),
            name = clean,
            mode = theme.mode,
            preset = theme.preset,
            accentArgb = theme.accentArgb,
            toolbarArgb = theme.toolbarArgb,
            pageArgb = theme.pageArgb,
        )
        updateTheme { it.copy(saved = (it.saved + saved).takeLast(12)) }
        notify("Saved the theme “$clean”.")
    }

    fun applyTheme(id: String) {
        val saved = _state.value.theme.saved.firstOrNull { it.id == id } ?: return
        updateTheme {
            it.copy(
                mode = saved.mode,
                preset = saved.preset,
                accentArgb = saved.accentArgb,
                toolbarArgb = saved.toolbarArgb,
                pageArgb = saved.pageArgb,
            )
        }
        notify("Applied “${saved.name}”.")
    }

    fun deleteTheme(id: String) =
        updateTheme { it.copy(saved = it.saved.filterNot { theme -> theme.id == id }) }

    // --- floating tool dock ---------------------------------------------------------

    fun toggleFloatingToolbar() {
        updateSettings { settings ->
            settings.copy(
                ui = settings.ui.copy(toolbarFloating = !settings.ui.toolbarFloating),
            )
        }
    }

    fun moveToolbar(x: Float, y: Float) {
        updateSettings { settings ->
            settings.copy(
                ui = settings.ui.copy(
                    toolbarX = x.coerceIn(0f, 1f),
                    toolbarY = y.coerceIn(0f, 1f),
                ),
            )
        }
    }

    fun toggleToolbarGroup(group: String) {
        val current = _state.value.uiPrefs.toolbarGroups
        if (group in current && current.size == 1) {
            notify("Keep at least one dock section, or float the dock instead.")
            return
        }
        updateSettings { settings ->
            val active = settings.ui.toolbarGroups
            val next = if (group in active) active - group else active + group
            settings.copy(ui = settings.ui.copy(toolbarGroups = DockGroups.normalize(next)))
        }
    }

    // --- editing ---------------------------------------------------------------------

    fun addStroke(stroke: Stroke) {
        val panel = _state.value.focusedPanel ?: return
        updatePage(panel.notebookId, panel.pageId, record = true) { page ->
            page.copy(strokes = page.strokes + stroke)
        }
    }

    fun erase(ids: Set<String>) {
        if (ids.isEmpty()) return
        val panel = _state.value.focusedPanel ?: return
        val page = _state.value.page ?: return
        if (page.strokes.none { it.id in ids }) return
        updatePage(panel.notebookId, panel.pageId, record = true) { current ->
            current.copy(strokes = current.strokes.filterNot { it.id in ids })
        }
    }

    fun undo() {
        val panel = _state.value.focusedPanel ?: return
        val page = _state.value.pageOf(panel) ?: return
        val previous = histories.getOrPut(panel.id) { UndoRedo() }
            .undo(PanelContent(page.strokes, page.elements)) ?: return
        applyContent(panel, previous)
    }

    fun redo() {
        val panel = _state.value.focusedPanel ?: return
        val page = _state.value.pageOf(panel) ?: return
        val next = histories.getOrPut(panel.id) { UndoRedo() }
            .redo(PanelContent(page.strokes, page.elements)) ?: return
        applyContent(panel, next)
    }

    fun addPage() {
        val notebook = _state.value.notebook
        if (notebook == null) {
            addNotebook()
            return
        }
        addPage(notebook.id)
    }

    fun addPage(notebookId: String) {
        val notebook = _state.value.library.notebooks.firstOrNull { it.id == notebookId } ?: return
        val page = createPageIn(notebook)
        openPage(notebook.id, page.id)
    }

    fun addNotebook() {
        val now = System.currentTimeMillis()
        val page = Page(
            id = UUID.randomUUID().toString(),
            title = "Untitled page",
            createdAt = now,
            updatedAt = now,
        )
        val notebook = Notebook(
            id = UUID.randomUUID().toString(),
            title = "Untitled notebook",
            subject = _state.value.selectedSubject ?: "Unfiled",
            pages = listOf(page),
            createdAt = now,
            updatedAt = now,
        )
        _state.update {
            it.copy(
                library = it.library.copy(
                    notebooks = listOf(notebook) + it.library.notebooks,
                    lastNotebookId = notebook.id,
                    lastPageId = page.id,
                ),
                search = "",
                compactOpen = true,
                section = Section.WORKSPACE,
            )
        }
        persist()
        openPage(notebook.id, page.id)
    }

    fun renamePage(notebookId: String, pageId: String, title: String) {
        val clean = title.trim().ifBlank { "Untitled page" }.take(80)
        updatePage(notebookId, pageId, record = false) { it.copy(title = clean) }
    }

    fun renameNotebook(notebookId: String, title: String) {
        val clean = title.trim().ifBlank { "Untitled notebook" }.take(80)
        val now = System.currentTimeMillis()
        _state.update { st ->
            st.copy(
                library = st.library.copy(
                    notebooks = st.library.notebooks.map {
                        if (it.id == notebookId) it.copy(title = clean, updatedAt = now) else it
                    },
                ),
            )
        }
        persist()
    }

    /** Deletes a page after the sidebar confirms; open panels move to the nearest page. */
    fun deletePage(notebookId: String, pageId: String) {
        val current = _state.value
        val notebook = current.library.notebooks.firstOrNull { it.id == notebookId } ?: return
        val index = notebook.pages.indexOfFirst { it.id == pageId }
        if (index < 0) return
        val title = notebook.pages[index].title
        val remaining = notebook.pages.filterNot { it.id == pageId }
        val replacement = remaining.getOrNull(index.coerceAtMost(remaining.lastIndex))
        val now = System.currentTimeMillis()
        current.panels
            .filter { it.notebookId == notebookId && it.pageId == pageId }
            .forEach { histories.remove(it.id) }
        _state.update { st ->
            val panels = st.panels.mapNotNull { panel ->
                if (panel.notebookId != notebookId || panel.pageId != pageId) {
                    panel
                } else {
                    replacement?.let { panel.copy(pageId = it.id) }
                }
            }
            val nextFocus = st.focusedPanelId?.takeIf { id -> panels.any { it.id == id } }
                ?: panels.firstOrNull()?.id
            st.copy(
                library = st.library.copy(
                    notebooks = st.library.notebooks.map { candidate ->
                        if (candidate.id == notebookId) {
                            candidate.copy(pages = remaining, updatedAt = now)
                        } else {
                            candidate
                        }
                    },
                ),
                panels = panels,
                focusedPanelId = nextFocus,
                maximizedPanelId = st.maximizedPanelId?.takeIf { id -> panels.any { it.id == id } },
                focus = st.focus && panels.isNotEmpty(),
                compactOpen = panels.isNotEmpty() && st.compactOpen,
                message = "Deleted page “$title”.",
            ).withFlags().syncLast()
        }
        persist()
    }

    /** Deletes a whole notebook; panels showing it close and its history is dropped. */
    fun deleteNotebook(notebookId: String) {
        val current = _state.value
        val notebook = current.library.notebooks.firstOrNull { it.id == notebookId } ?: return
        val remaining = current.library.notebooks.filterNot { it.id == notebookId }
        current.panels.filter { it.notebookId == notebookId }.forEach { histories.remove(it.id) }
        _state.update { st ->
            val panels = st.panels.filterNot { it.notebookId == notebookId }
            val nextFocus = st.focusedPanelId?.takeIf { id -> panels.any { it.id == id } }
                ?: panels.firstOrNull()?.id
            st.copy(
                library = st.library.copy(
                    notebooks = remaining,
                    lastNotebookId = st.library.lastNotebookId.takeUnless { it == notebookId },
                    lastPageId = st.library.lastPageId.takeUnless { id -> notebook.pages.any { it.id == id } },
                ),
                panels = panels,
                focusedPanelId = nextFocus,
                maximizedPanelId = st.maximizedPanelId?.takeIf { id -> panels.any { it.id == id } },
                focus = st.focus && panels.isNotEmpty(),
                compactOpen = panels.isNotEmpty() && st.compactOpen,
                selectedSubject = st.selectedSubject?.takeIf { subject ->
                    remaining.any { it.subject.ifBlank { "Unfiled" } == subject }
                },
                message = "Deleted notebook “${notebook.title}”.",
            ).withFlags().syncLast()
        }
        persist()
    }

    fun addLink(rawUrl: String, label: String) {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return
        val target = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val cleanLabel = label.trim().ifBlank { target.removePrefix("https://").removePrefix("http://") }
        addElement(ElementKind.LINK, cleanLabel.take(80), target, 540f, 84f)
    }

    fun addElement(
        kind: String,
        label: String,
        target: String,
        width: Float,
        height: Float,
        durationMs: Long = 0L,
    ) {
        val panel = _state.value.focusedPanel ?: return
        addElementTo(panel.notebookId, panel.pageId, kind, label, target, width, height, durationMs)
    }

    /** Attach a finished recording to the focused page; the file is already local. */
    fun attachRecording(file: File, durationMs: Long) {
        val panel = _state.value.focusedPanel ?: run {
            file.delete()
            notify("Open a page before saving a recording.")
            return
        }
        addElementTo(
            panel.notebookId,
            panel.pageId,
            ElementKind.AUDIO,
            "Voice note",
            file.absolutePath,
            440f,
            84f,
            durationMs,
        )
        notify("Voice note saved to this page.")
    }

    private fun addElementTo(
        notebookId: String,
        pageId: String,
        kind: String,
        label: String,
        target: String,
        width: Float,
        height: Float,
        durationMs: Long = 0L,
    ) {
        val notebook = _state.value.library.notebooks.firstOrNull { it.id == notebookId } ?: return
        val page = notebook.pages.firstOrNull { it.id == pageId } ?: return
        val normalized = ElementKind.normalize(kind)
        val index = page.elements.size
        val x = (110f + (index % 3) * 34f).coerceAtMost(PAGE_WIDTH - width - 80f)
        val y = (130f + (index % 6) * 44f).coerceAtMost(PAGE_HEIGHT - height - 80f)
        val element = Element(
            id = UUID.randomUUID().toString(),
            kind = normalized,
            x = x,
            y = y,
            width = width,
            height = height,
            label = label,
            target = target,
            durationMs = durationMs,
        )
        updatePage(notebookId, pageId, record = true) {
            it.copy(elements = it.elements + element)
        }
    }

    fun removeElement(elementId: String) {
        val panel = _state.value.focusedPanel ?: return
        removeElement(panel.notebookId, panel.pageId, elementId)
    }

    fun removeElement(notebookId: String, pageId: String, elementId: String) {
        updatePage(notebookId, pageId, record = true) { page ->
            page.copy(elements = page.elements.filterNot { it.id == elementId })
        }
    }

    /** Snapshot the page once before a continuous drag, then update without recording. */
    fun recordElementHistory(notebookId: String, pageId: String) {
        val panel = _state.value.panels.firstOrNull {
            it.notebookId == notebookId && it.pageId == pageId
        } ?: return
        val page = _state.value.library.notebooks.firstOrNull { it.id == notebookId }
            ?.pages?.firstOrNull { it.id == pageId } ?: return
        histories.getOrPut(panel.id) { UndoRedo() }
            .record(PanelContent(page.strokes, page.elements))
        _state.update { it.withFlags() }
    }

    fun updateElement(
        notebookId: String,
        pageId: String,
        elementId: String,
        record: Boolean = true,
        transform: (Element) -> Element,
    ) {
        updatePage(notebookId, pageId, record = record) { page ->
            page.copy(
                elements = page.elements.map {
                    if (it.id == elementId) transform(it) else it
                },
            )
        }
    }

    fun moveElement(
        notebookId: String,
        pageId: String,
        elementId: String,
        x: Float,
        y: Float,
        record: Boolean = false,
    ) = updateElement(notebookId, pageId, elementId, record) { element ->
        element.copy(
            x = x.coerceIn(0f, (PAGE_WIDTH - element.width).coerceAtLeast(0f)),
            y = y.coerceIn(0f, (PAGE_HEIGHT - element.height).coerceAtLeast(0f)),
        )
    }

    fun resizeElement(
        notebookId: String,
        pageId: String,
        elementId: String,
        width: Float,
        height: Float,
        record: Boolean = false,
    ) = updateElement(notebookId, pageId, elementId, record) { element ->
        val w = width.coerceIn(90f, PAGE_WIDTH - element.x)
        val h = height.coerceIn(60f, PAGE_HEIGHT - element.y)
        element.copy(width = w, height = h)
    }

    fun rotateElement(
        notebookId: String,
        pageId: String,
        elementId: String,
        rotation: Float,
        record: Boolean = true,
    ) = updateElement(notebookId, pageId, elementId, record) { element ->
        element.copy(rotation = ((rotation % 360f) + 360f) % 360f)
    }

    fun cropImage(
        notebookId: String,
        pageId: String,
        elementId: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        record: Boolean = false,
    ) = updateElement(notebookId, pageId, elementId, record) { element ->
        val l = left.coerceIn(0f, 0.9f)
        val t = top.coerceIn(0f, 0.9f)
        element.copy(
            cropLeft = l,
            cropTop = t,
            cropRight = right.coerceIn(0f, 0.9f - l),
            cropBottom = bottom.coerceIn(0f, 0.9f - t),
        )
    }

    fun setImageLayer(
        notebookId: String,
        pageId: String,
        elementId: String,
        underInk: Boolean,
    ) = updateElement(notebookId, pageId, elementId, record = true) { element ->
        element.copy(
            layer = if (underInk) Element.LAYER_UNDER_INK else Element.LAYER_OVER_INK,
        )
    }

    /** Attach a calculator result as a small text card on the focused page. */
    fun addTextNote(expression: String, result: String) {
        val panel = _state.value.focusedPanel ?: run {
            notify("Open a page before inserting a result.")
            return
        }
        addElementTo(
            panel.notebookId,
            panel.pageId,
            ElementKind.TEXT,
            "$expression = $result".take(160),
            result,
            460f,
            96f,
        )
        notify("Inserted the result on this page.")
    }

    /** Attach an assistant answer as a text card on the focused page. */
    fun addAssistantNote(answer: String) {
        val panel = _state.value.focusedPanel ?: run {
            notify("Open a page before inserting an answer.")
            return
        }
        val body = answer.trim().take(400)
        addElementTo(
            panel.notebookId,
            panel.pageId,
            ElementKind.TEXT,
            body.take(160),
            body,
            520f,
            112f,
        )
        notify("Inserted the assistant answer on this page.")
    }

    /** Paste an image from the system clipboard, falling back to a clear message. */
    fun pasteImageFromClipboard() {
        val app = getApplication<Application>()
        val clipboard = app.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val clip = clipboard?.primaryClip
        if (clip == null) {
            notify("The clipboard is empty.")
            return
        }
        var found: Uri? = null
        for (index in 0 until clip.itemCount) {
            val uri = clip.getItemAt(index).uri
            if (uri != null) {
                found = uri
                break
            }
        }
        val uri = found
        if (uri == null) {
            notify("The clipboard does not contain an image file.")
            return
        }
        importMedia(uri, ElementKind.IMAGE)
    }

    /**
     * Copies media into app-private storage so the page keeps working after the picker's
     * temporary grant expires, then adds an element on the main thread.
     */
    fun importMedia(uri: Uri, kind: String) {
        val panel = _state.value.focusedPanel ?: run {
            notify("Open a page before adding media.")
            return
        }
        val resolver = getApplication<Application>().contentResolver
        val persisted = runCatching {
            resolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        // Some providers do not offer a persistable grant; the local copy below is what
        // the page actually renders from either way.
        if (persisted.isFailure) Unit
        val name = displayName(uri) ?: when (kind) {
            ElementKind.AUDIO -> "Audio note"
            else -> "Image"
        }
        val mime = resolver.getType(uri).orEmpty()
        writer.execute {
            var copied: File? = null
            val result = runCatching {
                val dir = File(getApplication<Application>().filesDir, "media").apply { mkdirs() }
                val extension = extensionFor(mime, name)
                val target = File(dir, "${UUID.randomUUID()}.$extension")
                copied = target
                resolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: error("The picker returned no readable stream.")
                check(target.length() <= 40L * 1024 * 1024) {
                    "Files are limited to 40 MB."
                }
                target
            }
            if (result.isFailure) copied?.delete()
            val audioDuration = result.getOrNull()
                ?.takeIf { ElementKind.normalize(kind) == ElementKind.AUDIO }
                ?.let { readAudioDurationMs(it.absolutePath) }
                ?: 0L
            main.post {
                result.onSuccess { file ->
                    when (ElementKind.normalize(kind)) {
                        ElementKind.IMAGE -> {
                            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            BitmapFactory.decodeFile(file.absolutePath, bounds)
                            val ratio = if (bounds.outWidth > 0) {
                                bounds.outHeight.toFloat() / bounds.outWidth
                            } else {
                                0.75f
                            }
                            val width = 620f
                            val height = (width * ratio).coerceIn(180f, 900f)
                            addElementTo(
                                panel.notebookId,
                                panel.pageId,
                                ElementKind.IMAGE,
                                name,
                                file.absolutePath,
                                width,
                                height,
                            )
                        }
                        ElementKind.AUDIO -> addElementTo(
                            panel.notebookId,
                            panel.pageId,
                            ElementKind.AUDIO,
                            name,
                            file.absolutePath,
                            440f,
                            84f,
                            audioDuration,
                        )
                        else -> addElementTo(
                            panel.notebookId,
                            panel.pageId,
                            ElementKind.LINK,
                            name,
                            file.absolutePath,
                            540f,
                            84f,
                        )
                    }
                }.onFailure {
                    notify("Could not add file: ${it.message ?: it::class.simpleName}")
                }
            }
        }
    }

    fun export(format: ExportFormat, uri: Uri) {
        val page = _state.value.page
        if (page == null) {
            notify("Open a page before exporting.")
            return
        }
        val settings = _state.value.library.settings
        val app = getApplication<Application>()
        notify("Exporting ${format.name}…")
        writer.execute {
            val result = PageExporter.export(app, uri, page, settings, format)
            _state.update {
                it.copy(
                    message = result.fold(
                        onSuccess = { "${format.name} saved to the selected folder." },
                        onFailure = { error ->
                            "Export failed: ${error.message ?: error::class.simpleName}"
                        },
                    ),
                )
            }
        }
    }

    /**
     * Sends this tablet's library and referenced media to the laptop bridge. Local data is
     * untouched, so a failed upload leaves the tablet exactly as it was.
     */
    fun bridgePush(rawUrl: String) {
        val base = saveBridgeUrl(rawUrl)
        if (base == null) {
            _state.update { it.copy(bridgeStatus = BridgeClient.INVALID_URL) }
            notify(BridgeClient.INVALID_URL)
            return
        }
        if (_state.value.bridgeBusy) return
        val library = _state.value.library
        _state.update { it.copy(bridgeBusy = true, bridgeStatus = "Uploading library and media to $base…") }
        network.execute {
            try {
                val result = bridgeClient.pushLibrary(base, library)
                val detail = buildString {
                    append(if (result.libraryCreated) "Library uploaded" else "Library already up to date on the bridge")
                    append(" · ").append(result.mediaUploaded).append(" media uploaded")
                    if (result.mediaDeduped > 0) {
                        append(", ").append(result.mediaDeduped).append(" already there")
                    }
                }
                _state.update {
                    it.copy(
                        bridgeBusy = false,
                        bridgeStatus = "$detail (${result.bytes / 1024} KB). Dashboard: $base/",
                    )
                }
                notify("Bridge: $detail.")
            } catch (error: Exception) {
                val reason = error.message ?: error::class.simpleName ?: "unknown error"
                _state.update { it.copy(bridgeBusy = false, bridgeStatus = "Push failed: $reason") }
                notify("Bridge push failed: $reason")
            }
        }
    }

    /** Replaces the local library with the newest one on the bridge after the user confirms. */
    fun bridgePull(rawUrl: String) {
        val base = saveBridgeUrl(rawUrl)
        if (base == null) {
            _state.update { it.copy(bridgeStatus = BridgeClient.INVALID_URL) }
            notify(BridgeClient.INVALID_URL)
            return
        }
        if (_state.value.bridgeBusy) return
        _state.update { it.copy(bridgeBusy = true, bridgeStatus = "Pulling the latest library from $base…") }
        val mediaDir = File(getApplication<Application>().filesDir, "media")
        network.execute {
            try {
                val pulled = bridgeClient.pullLibrary(base, mediaDir)
                main.post { applyPulledLibrary(pulled, base) }
            } catch (error: Exception) {
                val reason = error.message ?: error::class.simpleName ?: "unknown error"
                _state.update { it.copy(bridgeBusy = false, bridgeStatus = "Pull failed: $reason") }
                notify("Bridge pull failed: $reason")
            }
        }
    }

    private fun saveBridgeUrl(raw: String): String? {
        val base = BridgeClient.normalizeUrl(raw) ?: return null
        bridgePrefs.edit().putString("url", base).apply()
        _state.update { it.copy(bridgeUrl = base) }
        return base
    }

    private fun applyPulledLibrary(pulled: Library, base: String) {
        val notebook = pulled.notebooks.firstOrNull { it.id == pulled.lastNotebookId }
            ?: pulled.notebooks.firstOrNull()
        val page = notebook?.pages?.firstOrNull { it.id == pulled.lastPageId }
            ?: notebook?.pages?.firstOrNull()
        val panel = if (notebook != null && page != null) {
            PagePanelState(UUID.randomUUID().toString(), notebook.id, page.id)
        } else {
            null
        }
        histories.clear()
        val pages = pulled.pageCount
        val notebooks = pulled.notebooks.size
        _state.update { st ->
            st.copy(
                library = pulled.copy(lastNotebookId = notebook?.id, lastPageId = page?.id),
                panels = listOfNotNull(panel),
                focusedPanelId = panel?.id,
                maximizedPanelId = null,
                compactOpen = false,
                canUndo = false,
                canRedo = false,
                bridgeBusy = false,
                bridgeStatus = "Pulled $notebooks notebooks · $pages pages from $base",
                section = Section.WORKSPACE,
                message = "Synced from the bridge: $notebooks notebooks, $pages pages.",
            ).withFlags()
        }
        persist()
    }

    fun clearLibrary() {
        histories.clear()
        File(getApplication<Application>().filesDir, "media").deleteRecursively()
        _state.update {
            it.copy(
                library = Library(),
                panels = emptyList(),
                focusedPanelId = null,
                maximizedPanelId = null,
                compactOpen = false,
                canUndo = false,
                canRedo = false,
                message = "Library cleared.",
            )
        }
        persist()
    }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    // --- internals -------------------------------------------------------------------

    private fun notify(message: String) = _state.update { it.copy(message = message) }

    private fun createPageIn(notebook: Notebook): Page {
        val now = System.currentTimeMillis()
        val page = Page(
            id = UUID.randomUUID().toString(),
            title = "Untitled page",
            createdAt = now,
            updatedAt = now,
        )
        _state.update { st ->
            st.copy(
                library = st.library.copy(
                    notebooks = st.library.notebooks.map { candidate ->
                        if (candidate.id == notebook.id) {
                            candidate.copy(pages = candidate.pages + page, updatedAt = now)
                        } else {
                            candidate
                        }
                    },
                ),
            )
        }
        persist()
        return page
    }

    private fun updatePage(
        notebookId: String,
        pageId: String,
        record: Boolean,
        transform: (Page) -> Page,
    ) {
        val current = _state.value
        val notebook = current.library.notebooks.firstOrNull { it.id == notebookId } ?: return
        val page = notebook.pages.firstOrNull { it.id == pageId } ?: return
        val panel = current.focusedPanel
        if (record && panel != null && panel.notebookId == notebookId && panel.pageId == pageId) {
            histories.getOrPut(panel.id) { UndoRedo() }
                .record(PanelContent(page.strokes, page.elements))
        }
        val updated = transform(page).copy(updatedAt = System.currentTimeMillis())
        _state.update { st ->
            st.copy(
                library = st.library.copy(
                    notebooks = st.library.notebooks.map { candidate ->
                        if (candidate.id != notebookId) {
                            candidate
                        } else {
                            candidate.copy(
                                pages = candidate.pages.map {
                                    if (it.id == pageId) updated else it
                                },
                                updatedAt = updated.updatedAt,
                            )
                        }
                    },
                ),
            ).withFlags()
        }
        persist()
    }

    private fun applyContent(panel: PagePanelState, content: PanelContent) {
        updatePage(panel.notebookId, panel.pageId, record = false) {
            it.copy(strokes = content.strokes, elements = content.elements)
        }
    }

    private fun persist() {
        val snapshot = _state.value.library
        writer.execute {
            val error = runCatching { store.save(snapshot) }.exceptionOrNull()
            val message = error?.let { "Could not save: ${it.message ?: it::class.simpleName}" }
            if (_state.value.saveError != message) {
                _state.update { it.copy(saveError = message) }
            }
        }
    }

    private fun UiState.withFlags(): UiState {
        val history = focusedPanel?.id?.let { histories[it] }
        return copy(canUndo = history?.canUndo == true, canRedo = history?.canRedo == true)
    }

    private fun UiState.syncLast(): UiState {
        val panel = focusedPanel ?: return this
        return copy(
            library = library.copy(
                lastNotebookId = panel.notebookId,
                lastPageId = panel.pageId,
            ),
        )
    }

    private fun displayName(uri: Uri): String? = runCatching {
        val cursor = getApplication<Application>().contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null,
        ) ?: return null
        try {
            if (cursor.moveToFirst()) cursor.getString(0) else null
        } finally {
            cursor.close()
        }
    }.getOrNull()

    private fun extensionFor(mime: String, name: String): String {
        val fromName = name.substringAfterLast('.', "").lowercase()
        if (fromName.length in 2..5 && fromName.all { it.isLetterOrDigit() }) return fromName
        return when {
            mime.contains("png") -> "png"
            mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
            mime.contains("webp") -> "webp"
            mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
            mime.contains("m4a") || mime.contains("mp4") -> "m4a"
            mime.contains("ogg") -> "ogg"
            mime.contains("wav") -> "wav"
            else -> "bin"
        }
    }

    override fun onCleared() {
        writer.shutdown()
        super.onCleared()
    }

    private companion object {
        const val MAX_SAVED_COLORS = 8
    }

    class Factory(private val application: Application) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(WorkspaceViewModel::class.java))
            return WorkspaceViewModel(application) as T
        }
    }
}
