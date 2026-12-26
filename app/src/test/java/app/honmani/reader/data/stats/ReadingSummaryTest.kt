package app.honmani.reader.data.stats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingSummaryTest {
    private val november = SummaryPeriod.of(SummarySpan.MONTH, LocalDate.of(2026, 11, 30))

    private fun row(day: String, seconds: Long, characters: Long, book: Long = 1, device: String = "") =
        ReadingDayEntity(book, day, seconds, characters, deviceId = device)

    @Test
    fun periodsStartOnTheFirstDayAndNeverReachTheFuture() {
        assertEquals(LocalDate.of(2026, 11, 1), november.start)
        assertEquals(LocalDate.of(2026, 12, 1), november.end)
        assertFalse(november.hasNext(LocalDate.of(2026, 11, 30)))
        assertTrue(november.previous().hasNext(LocalDate.of(2026, 11, 30)))
        assertEquals(LocalDate.of(2026, 10, 1), november.previous().start)
        val year = november.withSpan(SummarySpan.YEAR, LocalDate.of(2026, 11, 30))
        assertEquals(SummaryPeriod(SummarySpan.YEAR, LocalDate.of(2026, 1, 1)), year)
        // Back to months: the month of today in this year, the last month of an earlier year.
        assertEquals(november, year.withSpan(SummarySpan.MONTH, LocalDate.of(2026, 11, 30)))
        assertEquals(LocalDate.of(2025, 12, 1), year.previous().withSpan(SummarySpan.MONTH, LocalDate.of(2026, 11, 30)).start)
    }

    @Test
    fun sumsOnlyThePeriod_addingUpPhonesAndBooks() {
        val summary = ReadingSummaries.summarize(
            november,
            listOf(
                row("2026-10-31", 600, 5_000),
                row("2026-11-01", 600, 1_000),
                row("2026-11-01", 300, 500, device = "other"),
                row("2026-11-02", 120, 200, book = 2),
                row("2026-12-01", 999, 999),
            ),
            finished = listOf(LocalDate.of(2026, 11, 5), LocalDate.of(2026, 10, 5), null),
            newWords = 4,
            topLookup = TopLookup("猫", "ねこ", 3),
        )
        assertEquals(1_020L, summary.seconds)
        assertEquals(1_700L, summary.characters)
        assertEquals(1, summary.booksFinished)
        assertEquals(4, summary.newWords)
        assertEquals("猫", summary.topLookup?.expression)
        assertEquals(LocalDate.of(2026, 11, 1), summary.busiestDay)
        assertEquals(900L, summary.busiestSeconds)
        assertEquals(2, summary.bestStreak)
        assertTrue(summary.anyReading)
    }

    @Test
    fun theCourseHasABarForEveryDayOfAMonthAndEveryMonthOfAYear() {
        val rows = listOf(row("2026-10-31", 600, 1), row("2026-11-01", 60, 1), row("2026-11-01", 30, 1, book = 2), row("2026-11-30", 90, 1))
        fun course(period: SummaryPeriod) = ReadingSummaries.summarize(period, rows, emptyList(), newWords = 0, topLookup = null).course
        val month = course(november)
        assertEquals(30, month.size)
        assertEquals(mapOf(0 to 90L, 29 to 90L), month.withIndex().filter { it.value > 0 }.associate { it.index to it.value })
        val year = course(november.withSpan(SummarySpan.YEAR, LocalDate.of(2026, 11, 30)))
        assertEquals(12, year.size)
        assertEquals(listOf(600L, 180L), year.subList(9, 11))
    }

    @Test
    fun theLevelBeforeCountsEverythingReadEarlier() {
        // Level 2 begins at 2,000 characters, level 3 at 8,000.
        val summary = ReadingSummaries.summarize(
            november,
            listOf(row("2026-10-31", 600, 3_000), row("2026-11-10", 600, 6_000)),
            finished = emptyList(),
            newWords = 0,
            topLookup = null,
        )
        assertEquals(2, summary.levelBefore)
        assertEquals(3, summary.levelAfter)
    }

    @Test
    fun theBestStreakIsTheLongestRunInsideThePeriod() {
        // A minute-short day without characters is not a reading day; the run before the period doesn't count.
        val summary = ReadingSummaries.summarize(
            november,
            listOf(
                row("2026-10-30", 600, 100), row("2026-10-31", 600, 100), row("2026-11-01", 600, 100),
                row("2026-11-10", 600, 100), row("2026-11-11", 600, 100), row("2026-11-12", 30, 0), row("2026-11-13", 600, 100),
                row("2026-11-20", 600, 100), row("2026-11-21", 600, 100), row("2026-11-22", 600, 100),
            ),
            finished = emptyList(),
            newWords = 0,
            topLookup = null,
        )
        assertEquals(3, summary.bestStreak)
        assertEquals(listOf(1, 3, 0), listOf(listOf(LocalDate.of(2026, 1, 1)), (1..3).map { LocalDate.of(2026, 1, it) }, emptyList()).map(ReadingSummaries::bestStreak))
    }

    @Test
    fun aPeriodWithoutReadingHasNoBusiestDay() {
        val summary = ReadingSummaries.summarize(november, emptyList(), emptyList(), 0, null)
        assertFalse(summary.anyReading)
        assertNull(summary.busiestDay)
        assertEquals(0, summary.bestStreak)
        assertEquals(1, summary.levelAfter)
    }
}
