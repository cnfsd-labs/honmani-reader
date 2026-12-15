package app.honmani.reader.ui.library

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CoverMemoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val decoded = mutableListOf<String>()

    /** Decodes a file into its text, or null for a file holding "broken". */
    private fun decode(file: File): String? {
        decoded += file.name
        return file.readText().takeUnless { it == "broken" }
    }

    private fun cover(name: String, text: String) = folder.newFile(name).apply { writeText(text) }

    @Test
    fun aMissingFileIsNeverDecoded() {
        val memory = CoverMemory<String>(maxBytes = 100) { it.length }
        val missing = File(folder.root, "gone.jpg")

        assertNull(memory.load("gone", missing, ::decode))
        assertNull(memory.load("gone", missing, ::decode))
        assertEquals(emptyList<String>(), decoded)
    }

    @Test
    fun aCoverThatAppearsLaterIsShown() {
        val memory = CoverMemory<String>(maxBytes = 100) { it.length }
        val file = File(folder.root, "late.jpg")
        assertNull(memory.load("late", file, ::decode))

        file.writeText("late")

        assertEquals("late", memory.load("late", file, ::decode))
    }

    @Test
    fun aDecodedCoverComesFromMemory() {
        val memory = CoverMemory<String>(maxBytes = 100) { it.length }
        val file = cover("a.jpg", "a")

        val first = memory.load("a", file, ::decode)
        val second = memory.load("a", file, ::decode)

        assertSame(first, second)
        assertSame(first, memory.get("a"))
        assertEquals(listOf("a.jpg"), decoded)
    }

    @Test
    fun aFileThatHeldNoPictureIsTriedAgainOnlyOnceChanged() {
        val memory = CoverMemory<String>(maxBytes = 100) { it.length }
        val file = cover("b.jpg", "broken")

        assertNull(memory.load("b", file, ::decode))
        assertNull(memory.load("b", file, ::decode))
        assertEquals(listOf("b.jpg"), decoded)

        file.writeText("fixed now")

        assertEquals("fixed now", memory.load("b", file, ::decode))
    }

    @Test
    fun theLeastRecentlyUsedGoFirstOverTheLimit() {
        val memory = CoverMemory<String>(maxBytes = 10) { it.length }
        memory.load("a", cover("a.jpg", "aaaa"), ::decode)
        memory.load("b", cover("b.jpg", "bbbb"), ::decode)
        // Used again: now "b" is the oldest.
        memory.get("a")

        memory.load("c", cover("c.jpg", "cccc"), ::decode)

        assertEquals("aaaa", memory.get("a"))
        assertNull(memory.get("b"))
        assertEquals("cccc", memory.get("c"))
    }

    @Test
    fun aCoverOverTheLimitAloneStays() {
        val memory = CoverMemory<String>(maxBytes = 3) { it.length }
        memory.load("a", cover("a.jpg", "aa"), ::decode)

        memory.load("big", cover("big.jpg", "bigger than the limit"), ::decode)

        assertEquals(1, memory.size)
        assertEquals("bigger than the limit", memory.get("big"))
    }

    @Test
    fun theTargetWidthFitsTheWidestCoverShown() {
        // OnePlus 7 Pro: 1440 px wide at 3.5: three covers of about 413 px.
        assertEquals(480, CoverCache.targetWidth(1440, 3.5f))
        // A narrow phone: the book sheet's 112 dp cover is wider than a grid cell.
        assertEquals(224, CoverCache.targetWidth(540, 2f))
        // A tablet: no grid cell is 216 dp wide or more.
        assertEquals(432, CoverCache.targetWidth(1600, 2f))
        // Before the window has a size.
        assertEquals(336, CoverCache.targetWidth(0, 3f))
    }

    @Test
    fun theSampleSizeKeepsAtLeastTheTargetWidth() {
        assertEquals(1, CoverCache.sampleSize(400, 360))
        assertEquals(1, CoverCache.sampleSize(719, 360))
        assertEquals(2, CoverCache.sampleSize(720, 360))
        assertEquals(4, CoverCache.sampleSize(1600, 400))
        assertEquals(1, CoverCache.sampleSize(100, 360))
    }
}
