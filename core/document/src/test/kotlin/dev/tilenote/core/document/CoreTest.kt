package dev.tilenote.core.document

import dev.tilenote.core.document.calc.SmartCalc
import dev.tilenote.core.document.codec.LibraryCodec
import dev.tilenote.core.document.edit.UndoRedo
import dev.tilenote.core.document.edit.eraseHits
import dev.tilenote.core.document.layout.TileLayout
import dev.tilenote.core.document.layout.TileMode
import dev.tilenote.core.document.model.AppSettings
import dev.tilenote.core.document.model.CanvasZoom
import dev.tilenote.core.document.model.DockGroups
import dev.tilenote.core.document.model.Element
import dev.tilenote.core.document.model.ElementKind
import dev.tilenote.core.document.model.LIBRARY_SCHEMA
import dev.tilenote.core.document.model.Library
import dev.tilenote.core.document.model.Notebook
import dev.tilenote.core.document.model.Page
import dev.tilenote.core.document.model.PaperStyle
import dev.tilenote.core.document.model.Pt
import dev.tilenote.core.document.model.SavedTheme
import dev.tilenote.core.document.model.Stroke
import dev.tilenote.core.document.model.ThemeMode
import dev.tilenote.core.document.model.ThemeSettings
import dev.tilenote.core.document.model.ToolId
import dev.tilenote.core.document.model.UiPrefs
import dev.tilenote.core.document.store.LibraryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs

class CoreTest {
    private fun tempDir(): File =
        File.createTempFile("tilenote-test", "").let { file ->
            file.delete()
            file.mkdirs()
            file
        }

    private fun sample(): Library {
        val page = Page(
            id = "p1",
            title = "Organelles",
            strokes = listOf(
                Stroke("s1", ToolId.PEN, 0, 4f, listOf(Pt(10f, 10f), Pt(90f, 90f))),
                Stroke("s2", ToolId.PENCIL, 0, 2f, listOf(Pt(20f, 20f), Pt(80f, 80f))),
                Stroke("s3", ToolId.MARKER, 0, 8f, listOf(Pt(30f, 30f), Pt(70f, 70f))),
            ),
            elements = listOf(
                Element("e1", ElementKind.LINK, 100f, 100f, 400f, 80f, "Docs", "https://example.com"),
                Element("e2", ElementKind.IMAGE, 100f, 500f, 500f, 300f, "", "img.png"),
                Element("e3", ElementKind.AUDIO, 100f, 900f, 320f, 72f, "Lecture 3", "a.m4a", 12_000L),
            ),
        )
        val notebook = Notebook("n1", "Cell Biology", "Biology", listOf(page))
        return Library(notebooks = listOf(notebook), lastNotebookId = "n1", lastPageId = "p1")
    }

    @Test
    fun `codec round trips strokes and elements exactly`() {
        val library = sample()
        val decoded = LibraryCodec.decode(LibraryCodec.encode(library))
        assertEquals(library, decoded)
        assertEquals(3, decoded.notebooks.first().pages.first().strokes.size)
        assertEquals(3, decoded.notebooks.first().pages.first().elements.size)
    }

    @Test
    fun `codec refuses a newer schema`() {
        val newer = LibraryCodec.encode(libraryWith(schema = 99))
        val error = runCatching { LibraryCodec.decode(newer) }.exceptionOrNull()
        assertNotNull(error)
        assertTrue(error!!.message!!.contains("99"))
    }

    @Test
    fun `older file without new fields decodes with defaults`() {
        val legacy = """
            {
              "schemaVersion": 1,
              "notebooks": [
                {
                  "id": "n", "title": "N",
                  "pages": [ { "id": "p", "title": "P" } ]
                }
              ]
            }
        """.trimIndent()
        val library = LibraryCodec.decode(legacy)
        assertEquals(emptyList<Element>(), library.notebooks.first().pages.first().elements)
        assertEquals(PaperStyle.DOTS, library.settings.paperStyle)
        assertEquals(emptyList<Int>(), library.settings.savedColors)

        val oldElement = """
            {
              "schemaVersion": 1,
              "notebooks": [
                {
                  "id": "n", "title": "N",
                  "pages": [ {
                    "id": "p", "title": "P",
                    "elements": [
                      { "id": "e", "kind": "audio", "x": 0, "y": 0,
                        "width": 10, "height": 10, "target": "a.m4a" }
                    ]
                  } ]
                }
              ]
            }
        """.trimIndent()
        val old = LibraryCodec.decode(oldElement)
        assertEquals(0L, old.notebooks.first().pages.first().elements.first().durationMs)
    }

    @Test
    fun `codec round trips saved custom colours`() {
        val colors = listOf(0xFFA08CFF.toInt(), 0xFF2F6F68.toInt())
        val library = Library(settings = AppSettings(savedColors = colors))
        val decoded = LibraryCodec.decode(LibraryCodec.encode(library))
        assertEquals(colors, decoded.settings.savedColors)
        assertEquals(LIBRARY_SCHEMA, decoded.schemaVersion)
    }

    @Test
    fun `ui preferences round trip and legacy files use defaults`() {
        val prefs = UiPrefs(
            foldersVisible = false,
            pagesVisible = false,
            toolbarFloating = true,
            toolbarX = 0.2f,
            toolbarY = 0.7f,
            toolbarGroups = listOf(DockGroups.TOOLS, DockGroups.COLOR, DockGroups.EXTRAS),
        )
        val library = Library(settings = AppSettings(ui = prefs))
        val decoded = LibraryCodec.decode(LibraryCodec.encode(library))
        assertEquals(prefs, decoded.settings.ui)

        val legacy = """{ "schemaVersion": 1, "notebooks": [] }"""
        assertEquals(UiPrefs(), LibraryCodec.decode(legacy).settings.ui)
    }

    @Test
    fun `canvas zoom clamps and survives the log slider`() {
        assertEquals(CanvasZoom.MIN, CanvasZoom.clamp(0f))
        assertEquals(CanvasZoom.MAX, CanvasZoom.clamp(99f))
        assertEquals(0f, CanvasZoom.toSlider(CanvasZoom.MIN), 0.0001f)
        assertEquals(1f, CanvasZoom.toSlider(CanvasZoom.MAX), 0.0001f)
        for (zoom in listOf(0.1f, 0.25f, 0.5f, 1f, 2.5f, 4f, 6f)) {
            val roundTrip = CanvasZoom.fromSlider(CanvasZoom.toSlider(zoom))
            assertTrue(abs(roundTrip - zoom) < 0.001f)
        }
    }

    @Test
    fun `paper styles normalize unknown values`() {
        assertEquals(PaperStyle.DOTS, PaperStyle.normalize(""))
        assertEquals(PaperStyle.RULED, PaperStyle.normalize("ruled"))
        assertEquals(PaperStyle.DOTS, PaperStyle.normalize("spiral"))
    }

    @Test
    fun `store round trips and recovers from backup`() {
        val dir = tempDir()
        val store = LibraryStore(dir)
        assertNull(store.load())

        val first = sample()
        store.save(first)
        assertEquals(first, store.load())

        val second = first.copy(notebooks = first.notebooks.take(1).map {
            it.copy(pages = it.pages.take(0))
        })
        store.save(second)
        assertEquals(second, store.load())

        File(dir, "library.json").writeText("{ broken")
        assertEquals(first, store.load())
        assertEquals(emptyList<File>(), dir.listFiles { it.name.endsWith(".tmp") }!!.toList())
    }

    @Test
    fun `empty library persists`() {
        val dir = tempDir()
        val store = LibraryStore(dir)
        val empty = Library(settings = AppSettings(paperStyle = PaperStyle.RULED))
        store.save(empty)
        assertEquals(empty, store.load())
    }

    @Test
    fun `undo and redo walk snapshots`() {
        val history = UndoRedo<List<Int>>(limit = 2)
        assertFalse(history.canUndo)

        var state = listOf(1)
        history.record(state)
        state = state + 2
        history.record(state)
        state = state + 3
        history.record(state)
        state = state + 4

        assertEquals(listOf(1, 2, 3), history.undo(state))
        assertEquals(listOf(1, 2), history.undo(listOf(1, 2, 3)))
        assertNull(history.undo(listOf(1, 2)))
        assertTrue(history.canRedo)
        assertEquals(listOf(1, 2, 3), history.redo(listOf(1, 2)))
    }

    @Test
    fun `eraser hits strokes near their line but not far away`() {
        val stroke = Stroke(
            id = "s1",
            tool = ToolId.PEN,
            colorArgb = 0,
            width = 4f,
            points = listOf(Pt(100f, 100f), Pt(300f, 100f)),
        )
        val strokes = listOf(stroke)
        assertEquals(setOf("s1"), eraseHits(strokes, 200f, 104f, 8f))
        assertEquals(emptySet<String>(), eraseHits(strokes, 200f, 180f, 8f))
        assertEquals(setOf("s1"), eraseHits(strokes, 300f, 100f, 2f))
    }

    // --- workspace tiling -------------------------------------------------------------

    @Test
    fun `one panel fills the workspace`() {
        val tiles = TileLayout.solve(1, TileMode.AUTO)
        assertEquals(1, tiles.size)
        assertEquals(0f, tiles[0].left)
        assertEquals(0f, tiles[0].top)
        assertEquals(1f, tiles[0].right)
        assertEquals(1f, tiles[0].bottom)
    }

    @Test
    fun `two panels split vertically with full height`() {
        val tiles = TileLayout.solve(2, TileMode.AUTO, splitA = 0.5f)
        assertEquals(2, tiles.size)
        assertEquals(0.5f, tiles[0].right, 0.0001f)
        assertEquals(0.5f, tiles[1].left, 0.0001f)
        assertEquals(1f, tiles[0].height, 0.0001f)
        assertEquals(1f, tiles[1].height, 0.0001f)
    }

    @Test
    fun `three panels auto uses one main panel and a stack`() {
        val tiles = TileLayout.solve(3, TileMode.AUTO, splitA = 0.6f, splitB = 0.45f)
        assertEquals(3, tiles.size)
        assertEquals(1f, tiles[0].height, 0.0001f)
        assertEquals(0.6f, tiles[0].right, 0.0001f)
        assertEquals(0.45f, tiles[1].bottom, 0.0001f)
        assertEquals(0.45f, tiles[2].top, 0.0001f)
        assertEquals(1f, tiles[2].bottom, 0.0001f)
    }

    @Test
    fun `three panel grid puts two on top and one across the bottom`() {
        val tiles = TileLayout.solve(3, TileMode.GRID, splitA = 0.5f, splitB = 0.5f)
        assertEquals(3, tiles.size)
        assertEquals(1f, tiles[2].width, 0.0001f)
        assertEquals(0.5f, tiles[2].top, 0.0001f)
    }

    @Test
    fun `four panel grid covers the workspace without overlap`() {
        val tiles = TileLayout.solve(4, TileMode.GRID, splitA = 0.55f, splitB = 0.45f)
        assertEquals(4, tiles.size)
        var area = 0f
        tiles.forEach { area += it.area }
        assertTrue(abs(area - 1f) < 0.0001f)
        for (i in tiles.indices) {
            for (j in i + 1 until tiles.size) {
                val overlapW = minOf(tiles[i].right, tiles[j].right) - maxOf(tiles[i].left, tiles[j].left)
                val overlapH = minOf(tiles[i].bottom, tiles[j].bottom) - maxOf(tiles[i].top, tiles[j].top)
                assertFalse(overlapW > 0f && overlapH > 0f)
            }
        }
    }

    @Test
    fun `split ratios are clamped and panel count is capped`() {
        val squeezed = TileLayout.solve(2, TileMode.AUTO, splitA = 0.05f, splitB = 99f)
        assertEquals(TileLayout.MIN_SPLIT_A, squeezed[0].right, 0.0001f)
        assertEquals(4, TileLayout.solve(9, TileMode.AUTO).size)
        assertEquals(0, TileLayout.solve(0, TileMode.AUTO).size)
    }

    @Test
    fun `main mode with four panels keeps one large panel`() {
        val tiles = TileLayout.solve(4, TileMode.MAIN, splitA = 0.6f)
        assertEquals(4, tiles.size)
        assertEquals(1f, tiles[0].height, 0.0001f)
        assertEquals(0.4f, tiles[0].right.let { 1f - it }, 0.0001f)
        assertEquals(0f, tiles[1].top, 0.0001f)
        assertEquals(1f, tiles[3].bottom, 0.0001f)
    }

    // --- themes, dock and calculator -------------------------------------------------

    @Test
    fun `theme settings round trip and legacy files start in light mode`() {
        val workspace = ThemeSettings(
            mode = ThemeMode.LIGHT,
            accentArgb = 0xFF3B5BDB.toInt(),
            toolbarArgb = 0xFFF5F1E6.toInt(),
            pageArgb = 0xFFE8F1EC.toInt(),
            saved = listOf(
                SavedTheme(
                    id = "t1",
                    name = "Paper",
                    mode = ThemeMode.CUSTOM,
                    accentArgb = 0xFFB7791F.toInt(),
                    toolbarArgb = 0xFF2E2A22.toInt(),
                    pageArgb = 0xFFF1E9D6.toInt(),
                ),
            ),
        )
        val decoded = LibraryCodec.decode(
            LibraryCodec.encode(Library(settings = AppSettings(theme = workspace))),
        )
        assertEquals(workspace, decoded.settings.theme)

        val legacy = """{ "schemaVersion": 1, "notebooks": [] }"""
        assertEquals(ThemeSettings(), LibraryCodec.decode(legacy).settings.theme)
        assertEquals(ThemeMode.LIGHT, ThemeSettings().mode)
    }

    @Test
    fun `unknown theme modes fall back to dark`() {
        assertEquals(ThemeMode.DARK, ThemeMode.normalize(""))
        assertEquals(ThemeMode.LIGHT, ThemeMode.normalize("light"))
        assertEquals(ThemeMode.CUSTOM, ThemeMode.normalize("custom"))
        assertEquals(ThemeMode.DARK, ThemeMode.normalize("sepia"))
    }

    @Test
    fun `dock groups normalize duplicates and unknown sections`() {
        val normalized = DockGroups.normalize(
            listOf(DockGroups.TOOLS, DockGroups.TOOLS, "nonsense", DockGroups.MEDIA),
        )
        assertEquals(listOf(DockGroups.TOOLS, DockGroups.MEDIA), normalized)
        assertEquals(DockGroups.all, DockGroups.normalize(emptyList()))
        assertEquals(DockGroups.all, DockGroups.normalize(listOf("nope")))
    }

    @Test
    fun `image fields round trip and legacy elements keep the old defaults`() {
        val image = Element(
            id = "e1",
            kind = ElementKind.IMAGE,
            x = 10f,
            y = 20f,
            width = 300f,
            height = 200f,
            label = "Chart",
            target = "chart.png",
            rotation = 90f,
            cropLeft = 0.1f,
            cropTop = 0.2f,
            cropRight = 0.05f,
            cropBottom = 0.1f,
            layer = Element.LAYER_UNDER_INK,
        )
        val decoded = LibraryCodec.decode(
            LibraryCodec.encode(Library(notebooks = listOf(
                Notebook("n", "N", pages = listOf(Page("p", "P", elements = listOf(image)))),
            ))),
        )
        assertEquals(image, decoded.notebooks.first().pages.first().elements.first())
        assertEquals(0f, Element("e", ElementKind.IMAGE, 0f, 0f, 1f, 1f).rotation)
        assertEquals(Element.LAYER_OVER_INK, Element("e", ElementKind.IMAGE, 0f, 0f, 1f, 1f).layer)
        assertEquals(ElementKind.TEXT, ElementKind.normalize("text"))
    }

    @Test
    fun `smart calculator respects precedence brackets and percent`() {
        fun value(expression: String): Double {
            val result = SmartCalc.evaluate(expression)
            assertTrue("Expected $expression to parse", result is SmartCalc.Result.Ok)
            return (result as SmartCalc.Result.Ok).value
        }
        assertEquals(84.0, value("12*(3+4)"), 0.0001)
        assertEquals(7.0, value("3+4"), 0.0001)
        assertEquals(16.0, value("2^4"), 0.0001)
        assertEquals(0.5, value("50%"), 0.0001)
        assertEquals(36.0, value("240*15%"), 0.0001)
        assertEquals(3.0, value("sqrt(9)"), 0.0001)
        assertEquals(-5.0, value("-(2+3)"), 0.0001)
        assertEquals(2.0, value("log(100)"), 0.0001)
    }

    @Test
    fun `smart calculator reports malformed input instead of throwing`() {
        assertTrue(SmartCalc.evaluate("") is SmartCalc.Result.Error)
        assertTrue(SmartCalc.evaluate("3+") is SmartCalc.Result.Error)
        assertTrue(SmartCalc.evaluate("(2+3") is SmartCalc.Result.Error)
        assertTrue(SmartCalc.evaluate("1/0") is SmartCalc.Result.Error)
        assertTrue(SmartCalc.evaluate("sqrt(-1)") is SmartCalc.Result.Error)
        assertTrue(SmartCalc.evaluate("nope(2)") is SmartCalc.Result.Error)
        assertTrue(SmartCalc.evaluate("2 € 3") is SmartCalc.Result.Error)
    }

    @Test
    fun `smart calculator formats whole and fractional answers`() {
        assertEquals("84", SmartCalc.format(84.0))
        assertEquals("0.5", SmartCalc.format(0.5))
        assertEquals("1.25", SmartCalc.format(1.25))
        assertEquals("-3", SmartCalc.format(-3.0))
        assertTrue(SmartCalc.format(1e-7).contains("e"))
    }

    private fun libraryWith(schema: Int): Library {
        val page = Page(id = "p", title = "P")
        return Library(
            schemaVersion = schema,
            notebooks = listOf(Notebook(id = "n", title = "N", pages = listOf(page))),
        )
    }
}
