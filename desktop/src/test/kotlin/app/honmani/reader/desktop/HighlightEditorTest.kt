package app.honmani.reader.desktop

import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.sharedui.app.HighlightEditor
import app.honmani.reader.sharedui.app.PageHighlights
import app.honmani.reader.ui.reader.HighlightExtent
import app.honmani.reader.ui.reader.HighlightExtents
import app.honmani.reader.ui.reader.SelectedPassage
import app.honmani.reader.ui.reader.TapLookup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Making and changing highlights from the lookup beside a book, with the real database. */
class HighlightEditorTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var container: DesktopContainer
    private lateinit var editor: HighlightEditor

    private val word = SelectedPassage(100, 102, "吾輩")
    private val sentence = SelectedPassage(100, 108, "吾輩は猫である")
    private val selection = TapLookup("吾輩", "吾輩は猫である。", 0, bySelection = true, selected = HighlightExtents(word, sentence))

    @Before
    fun setUp() {
        container = DesktopContainer(tempFolder.root)
        editor = HighlightEditor(container.highlightDao, container.highlightSettings, CoroutineScope(Dispatchers.Unconfined))
        editor.page = PageHighlights("hash", 1_000, emptyList())
    }

    @After
    fun tearDown() = container.close()

    /** The saved highlights once there are [count] of them, shown to the editor as the window does. */
    private fun saved(count: Int): List<HighlightEntity> = runBlocking {
        withTimeout(5_000) {
            while (container.highlightDao.forBook("hash").size != count) delay(10)
        }
        container.highlightDao.forBook("hash").also { editor.page = PageHighlights("hash", 1_000, it) }
    }

    private fun undo() = runBlocking {
        withTimeout(5_000) { while (editor.done == null) delay(10) }
        editor.done!!.undo()
    }

    @Test
    fun aSelectionIsHighlightedOverTheChosenPart_andCanBeTakenBack() {
        editor.onLookup()
        val controls = editor.controls(selection)!!
        assertNull(controls.current)
        assertNull(controls.onRemove)

        controls.onPick(2, HighlightExtent.Sentence)

        val made = saved(1).single()
        assertEquals(listOf(100L, 108L, 1_000L), listOf(made.start, made.end, made.total))
        assertEquals("吾輩は猫である", made.text)
        // The lookup that is still open now changes the highlight it made.
        assertEquals(2, editor.controls(selection)!!.current)

        undo()

        saved(0)
        assertNull(editor.done)
        assertNull(editor.controls(selection)!!.current)
    }

    @Test
    fun aNoteMakesTheHighlight_andIsChangedOnIt() {
        editor.onLookup()
        editor.controls(selection)!!.onNote("first", HighlightExtent.Sentence)

        assertEquals("first", saved(1).single().note)
        editor.controls(selection)!!.onNote("second", HighlightExtent.Sentence)

        runBlocking { withTimeout(5_000) { while (container.highlightDao.forBook("hash").single().note != "second") delay(10) } }
    }

    @Test
    fun aTappedHighlightIsRemoved_andComesBack() {
        editor.onLookup()
        editor.controls(selection)!!.onPick(0, HighlightExtent.Selection)
        val made = saved(1).single()
        editor.onLookup()
        val tap = TapLookup("吾輩", "吾輩は猫である。", 0, highlightId = made.id)

        editor.controls(tap)!!.onRemove!!()

        saved(0)
        assertNull(editor.controls(tap))
        undo()
        assertEquals("吾輩", saved(1).single().text)
    }

    @Test
    fun anOrdinaryTapAndABookWithoutPlacesOfferNoHighlight() {
        assertNull(editor.controls(TapLookup("吾輩", "吾輩は猫である。", 0)))
        editor.page = null
        assertNull(editor.controls(selection))
    }
}
