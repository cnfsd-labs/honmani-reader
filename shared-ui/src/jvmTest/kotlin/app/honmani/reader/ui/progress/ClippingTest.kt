package app.honmani.reader.ui.progress

import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.HighlightEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClippingTest {
    private val book = BookEntity(contentHash = "a", title = "猫", format = BookFormat.EPUB, fileName = "a.epub", addedAt = 0)

    private fun highlight(text: String, at: Long, hash: String = "a") =
        HighlightEntity(contentHash = hash, start = at, end = at + 1, color = 0, text = text, total = 100, createdAt = at)

    @Test
    fun theNewestComesFirst_withoutEmptyOnesAndThoseOfRemovedBooks() = runBlocking {
        val rows = listOf(highlight("古い", 1), highlight("新しい", 3), highlight(" ", 4), highlight("本がない", 5, hash = "gone"))
        val clippings = Clipping.of(rows) { hash -> book.takeIf { it.contentHash == hash } }
        assertEquals(listOf("新しい", "古い"), clippings.map { it.highlight.text })
    }

    @Test
    fun aLongPassageIsCutOnATallerPage() {
        val short = Clipping(highlight("短い", 1), book)
        val long = Clipping(highlight("長".repeat(150), 1), book)
        assertEquals("短い", short.excerpt)
        assertTrue(long.excerpt.endsWith("…") && long.excerpt.length < 80)
        assertTrue(long.ratio < short.ratio)
    }
}
