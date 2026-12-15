package app.honmani.reader.data.stats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekRecapTest {
    private val today = LocalDate.of(2026, 10, 17)

    private fun row(daysAgo: Long, minutes: Long, characters: Long = 0, book: Long = 1, device: String = "") =
        ReadingDayEntity(book, today.minusDays(daysAgo).toString(), minutes * 60, characters, deviceId = device)

    @Test
    fun theLastSevenDaysAgainstTheSevenBefore() {
        val recap = WeekRecap.of(
            listOf(
                row(0, 20, 4_000),
                row(6, 10, 1_000),
                // The 7 days before: 7 to 13 days ago.
                row(7, 30, 6_000),
                row(13, 15, 2_000),
                // Older still, in neither.
                row(14, 60, 12_000),
            ),
            today,
        )

        assertEquals(30 * 60L, recap.seconds)
        assertEquals(5_000L, recap.characters)
        assertEquals(2, recap.daysRead)
        assertEquals(45 * 60L, recap.earlierSeconds)
        assertEquals(8_000L, recap.earlierCharacters)
        assertEquals(2, recap.earlierDaysRead)
        assertTrue(recap.hasEarlier)
        assertEquals(-15 * 60L, recap.secondsChange)
        assertEquals(Trend.DOWN, recap.timeTrend)
        assertEquals(Trend.DOWN, recap.charactersTrend)
        assertEquals(Trend.SAME, recap.daysTrend)
    }

    @Test
    fun booksAndPhonesAreAddedUpPerDay() {
        val recap = WeekRecap.of(
            listOf(row(0, 20, 4_000, book = 1), row(0, 10, 1_000, book = 2), row(0, 5, 500, book = 1, device = "other")),
            today,
        )

        assertEquals(35 * 60L, recap.seconds)
        assertEquals(5_500L, recap.characters)
        assertEquals(1, recap.daysRead)
    }

    @Test
    fun withoutReadingBeforeThereIsNothingToCompareWith() {
        val recap = WeekRecap.of(listOf(row(1, 20, 4_000)), today)

        assertFalse(recap.hasEarlier)
        assertTrue(recap.any)
        assertEquals(Trend.UP, recap.timeTrend)
    }

    @Test
    fun noReadingAtAll_isNotARecap() {
        assertFalse(WeekRecap.of(emptyList(), today).any)
        assertFalse(WeekRecap.of(listOf(row(30, 20, 4_000)), today).any)
    }

    @Test
    fun readingOnlyBefore_stillShowsTheDrop() {
        val recap = WeekRecap.of(listOf(row(8, 20, 4_000)), today)

        assertTrue(recap.any)
        assertEquals(0L, recap.seconds)
        assertEquals(Trend.DOWN, recap.timeTrend)
        assertEquals(Trend.DOWN, recap.daysTrend)
    }

    @Test
    fun aDayUnderAMinuteWithoutCharactersCountsTimeButNotADay() {
        val recap = WeekRecap.of(listOf(ReadingDayEntity(1, today.toString(), 30, 0)), today)

        assertEquals(30L, recap.seconds)
        assertEquals(0, recap.daysRead)
    }

    @Test
    fun timeWithinAMinuteIsTheSame_characterAndDayChangesAreExact() {
        assertEquals(Trend.SAME, WeekRecap.trendOf(59, tolerance = 60))
        assertEquals(Trend.SAME, WeekRecap.trendOf(-59, tolerance = 60))
        assertEquals(Trend.UP, WeekRecap.trendOf(60, tolerance = 60))
        assertEquals(Trend.DOWN, WeekRecap.trendOf(-60, tolerance = 60))
        assertEquals(Trend.SAME, WeekRecap.trendOf(0))
        assertEquals(Trend.UP, WeekRecap.trendOf(1))
        assertEquals(Trend.DOWN, WeekRecap.trendOf(-1))

        val close = WeekRecap(seconds = 1_030, characters = 5, daysRead = 2, earlierSeconds = 1_000, earlierCharacters = 5, earlierDaysRead = 2)
        assertEquals(Trend.SAME, close.timeTrend)
        assertEquals(Trend.SAME, close.charactersTrend)
    }
}
