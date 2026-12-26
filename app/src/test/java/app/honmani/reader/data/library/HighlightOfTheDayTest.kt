package app.honmani.reader.data.library

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HighlightOfTheDayTest {
    private val day = LocalDate.of(2026, 12, 26)

    private fun highlight(id: Long, text: String = "国境の長いトンネルを抜けると", createdAt: Long = 0) =
        HighlightEntity(id = id, contentHash = "a", start = id * 100, end = id * 100 + 10, color = 0, text = text, total = 10_000, createdAt = createdAt)

    @Test
    fun everyHighlightComesOnceBeforeAnyComesAgain() {
        val all = (1L..7L).map(::highlight)
        // From a day the round of seven begins on.
        val first = (0L..6L).map(day::plusDays).first { it.toEpochDay() % 7 == 0L }
        val round = (0L..6L).map { HighlightOfTheDay.pick(all, first.plusDays(it), recent = 1)!!.id }
        assertEquals((1L..7L).toSet(), round.toSet())
    }

    @Test
    fun aDayKeepsItsHighlight() {
        val all = (1L..5L).map(::highlight)
        assertEquals(HighlightOfTheDay.pick(all, day, recent = 1), HighlightOfTheDay.pick(all.reversed(), day, recent = 1))
    }

    @Test
    fun freshOnesWaitWhileThereAreOthers() {
        val old = highlight(1)
        val fresh = highlight(2, createdAt = 50)
        for (i in 0L..5L) assertEquals(old, HighlightOfTheDay.pick(listOf(old, fresh), day.plusDays(i), recent = 10))
        assertEquals(fresh, HighlightOfTheDay.pick(listOf(fresh), day, recent = 10))
    }

    @Test
    fun aSingleWordIsNoPassage() {
        assertNull(HighlightOfTheDay.pick(listOf(highlight(1, text = "狐")), day, recent = 1))
        assertNull(HighlightOfTheDay.pick(emptyList(), day, recent = 1))
    }
}
