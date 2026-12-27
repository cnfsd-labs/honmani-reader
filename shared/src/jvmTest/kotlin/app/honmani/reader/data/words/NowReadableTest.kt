package app.honmani.reader.data.words

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NowReadableTest {
    private val sentence = "兵十は、ごんの目をさまして言った。"
    private fun lookup(word: Long, at: Long, sentence: String = this.sentence, start: Int = 0, origin: LookupOrigin = LookupOrigin.READER) =
        WordLookupEntity(wordId = word, surface = "", sentence = sentence, surfaceStart = start, surfaceEnd = start + 1, lookedUpAt = at, origin = origin)

    @Test
    fun aSentenceCountsOnceAllItsWordsAreKnown() {
        val lookups = listOf(lookup(2, 20, start = 7), lookup(1, 10, start = 0), lookup(1, 30, start = 0))
        assertEquals(emptyList<NowReadable>(), NowReadable.all(lookups, known = setOf(1), settled = 100))
        val found = NowReadable.all(lookups, known = setOf(1, 2), settled = 100).single()
        assertEquals(listOf(1L, 2L), found.lookups.map { it.wordId })
        assertEquals(10L, found.readAt)
    }

    @Test
    fun oneWordOrAFreshLookupIsNotEnough() {
        assertEquals(emptyList<NowReadable>(), NowReadable.all(listOf(lookup(1, 10)), setOf(1), settled = 100))
        assertEquals(emptyList<NowReadable>(), NowReadable.all(listOf(lookup(1, 10), lookup(2, 100)), setOf(1, 2), settled = 100))
        // A sentence added from a list was not looked up while reading.
        assertEquals(emptyList<NowReadable>(), NowReadable.all(listOf(lookup(1, 10), lookup(2, 10, origin = LookupOrigin.PREPARE)), setOf(1, 2), settled = 100))
    }

    @Test
    fun everySentenceHasItsDay() {
        val lookups = (1..3L).flatMap { listOf(lookup(1, it, "これは${it}つめの文です。"), lookup(2, it, "これは${it}つめの文です。")) }
        val all = NowReadable.all(lookups, setOf(1, 2), settled = 100)
        val start = LocalDate.ofEpochDay(3 * 6000L)
        assertEquals(3, (0..2L).map { NowReadable.pick(all, start.plusDays(it)) }.toSet().size)
        assertNull(NowReadable.pick(emptyList(), start))
    }
}
