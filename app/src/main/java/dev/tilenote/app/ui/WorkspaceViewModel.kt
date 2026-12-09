package dev.tilenote.app.ui

import android.app.Application
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import dev.tilenote.app.export.ExportFormat
import dev.tilenote.app.export.PageExporter
import dev.tilenote.app.ui.media.readAudioDurationMs
import dev.tilenote.core.document.edit.UndoRedo
import dev.tilenote.core.document.layout.TileLayout
import dev.tilenote.core.document.layout.TileMode
import dev.tilenote.core.document.model.CanvasZoom
import dev.tilenote.core.document.model.Element
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.Library
import dev.tilenote.core.document.model.Notebook
import dev.tilenote.core.document.model.PAGE_HEIGHT
import dev.tilenote.core.document.model.PAGE_WIDTH
import dev.tilenote.core.document.model.Page
import dev.tilenote.core.document.model.PaperStyle
import dev.tilenote.core.document.model.Stroke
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

    val pen = listOf(
        Swatch(GRAPHITE, "Graphite"),
        Swatch(0xFF5B45E0.toInt(), "Violet"),
        Swatch(0xFF3B5BDB.toInt(), "Indigo"),
        Swatch(0xFF2F6F68.toInt(), "Teal"),
        Swatch(0xFF2F6B3F.toInt(), "Forest"),
        Swatch(0xFFB7791F.toInt(), "Ochre"),
        Swatch(0xFFC2544D.toInt(), "Coral"),
        Swatch(0xFFB23A6B.toInt(), "Rose"),
    )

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
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val storePath: String = "",
    val saveError: String? = null,
    val message: String? = null,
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
        _state.value = _state.value.copy(
            library = loaded.copy(
                lastNotebookId = notebook?.id,
                lastPageId = page?.id,
            ),
            panels = listOfNotNull(panel),
            focusedPanelId = panel?.id,
            foldersVisible = loaded.settings.ui.foldersVisible,
            pagesVisible = loaded.settings.ui.pagesVisible,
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

    fun leaveCompactWorkspace() = _state.update { it.copy(compactOpen = false) }

    fun setSearch(query: String) = _state.update { it.copy(search = query) }

    fun setSubject(subject: String?) = _state.update { it.copy(selectedSubject = subject) }

    // --- tools ----------------------------------------------------------------------

    fun setTool(tool: ToolKind) = _state.update {
        it.copy(tool = tool, strokeWidthOverride = if (tool == it.tool) it.strokeWidthOverride else null)
    }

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
        updatePage(panel.notebookId, panel.pageId, record = true) { page ->
            page.copy(elements = page.elements.filterNot { it.id == elementId })
        }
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
