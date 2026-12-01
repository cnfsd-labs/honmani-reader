package app.honmani.reader.data.words

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterLengthsTest {
    @Test
    fun measuresABookOnce() {
        val cache = ChapterLengths()
        var measured = 0
        repeat(3) { assertEquals(listOf(10, 20), cache.get("a") { measured++; listOf(10, 20) }) }
        assertEquals(1, measured)
    }

    @Test
    fun anotherHashIsMeasuredAnew() {
        val cache = ChapterLengths()
        cache.get("a") { listOf(1) }
        assertEquals(listOf(2), cache.get("b") { listOf(2) })
        assertEquals(listOf(1), cache.get("a") { error("cached") })
    }

    @Test
    fun aMissingBookIsNotKept() {
        val cache = ChapterLengths()
        assertNull(cache.get("a") { null })
        assertEquals(listOf(5), cache.get("a") { listOf(5) })
    }

    @Test
    fun dropsTheLeastRecentlyUsed() {
        val cache = ChapterLengths(capacity = 2)
        cache.get("a") { listOf(1) }
        cache.get("b") { listOf(2) }
        cache.get("a") { error("cached") }
        cache.get("c") { listOf(3) }
        var measured = false
        cache.get("b") { measured = true; listOf(2) }
        assertEquals(true, measured)
        cache.get("a") { listOf(1) }
    }
}
