package app.honmani.reader.data.stats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LevelPaceTest {
    private val today = LocalDate.of(2026, 10, 17)

    private fun row(daysAgo: Long, characters: Long, seconds: Long = 600) =
        ReadingDayEntity(1, today.minusDays(daysAgo).toString(), seconds, characters)

    /** Three reading days of 1,400 characters: 300 a day over the 14-day window. */
    private val steady = listOf(row(0, 1_400), row(3, 1_400), row(10, 1_400))

    @Test
    fun theWindowIsSpreadOverAllFourteenDays_readingOrNot() {
        assertEquals(300.0, LevelPace.charactersPerDay(steady, today)!!, 0.0001)
    }

    @Test
    fun daysToTheNextLevel_roundUp() {
        assertEquals(4, LevelPace.daysToNext(steady, today, remaining = 1_000))
        assertEquals(3, LevelPace.daysToNext(steady, today, remaining = 900))
        assertEquals(1, LevelPace.daysToNext(steady, today, remaining = 1))
    }

    @Test
    fun tooFewReadingDays_sayNothing() {
        assertNull(LevelPace.daysToNext(listOf(row(0, 5_000), row(1, 5_000)), today, remaining = 1_000))
        assertNull(LevelPace.daysToNext(emptyList(), today, remaining = 1_000))
    }

    @Test
    fun daysBeforeTheWindowDontCount() {
        // 14 days ago is outside; only two reading days remain inside.
        assertNull(LevelPace.daysToNext(listOf(row(0, 1_400), row(13, 1_400), row(14, 1_400)), today, remaining = 1_000))
        assertEquals(300.0, LevelPace.charactersPerDay(listOf(row(0, 1_400), row(13, 1_400), row(5, 1_400), row(14, 9_999)), today)!!, 0.0001)
    }

    @Test
    fun anOtherPhonesDayIsAddedUp() {
        val rows = steady + ReadingDayEntity(1, today.toString(), 600, 700, deviceId = "other")
        assertEquals(350.0, LevelPace.charactersPerDay(rows, today)!!, 0.0001)
    }

    @Test
    fun noCharactersInTheWindow_noPace() {
        val rows = listOf(row(0, 0, seconds = 900), row(1, 0, seconds = 900), row(2, 0, seconds = 900))
        assertNull(LevelPace.daysToNext(rows, today, remaining = 1_000))
    }

    @Test
    fun aYearOrMoreAway_isNoNumberToShow() {
        assertEquals(365, LevelPace.daysToNext(steady, today, remaining = 300L * 365))
        assertNull(LevelPace.daysToNext(steady, today, remaining = 300L * 365 + 1))
    }

    @Test
    fun nothingRemaining_hasNoDays() {
        assertNull(LevelPace.daysToNext(steady, today, remaining = 0))
    }

    @Test
    fun closeToTheLevel_theMinutesOfReadingAreTold() {
        // Three days of an hour and 6,000 characters each: 100 a minute.
        val rows = listOf(1L, 2L, 3L).map { ReadingDayEntity(1, today.minusDays(it).toString(), 3_600, 6_000) }
        assertEquals(13, LevelPace.minutesToNext(rows, today, remaining = 1_250))
        assertEquals(1, LevelPace.minutesToNext(rows, today, remaining = 3))
        assertNull(LevelPace.minutesToNext(rows, today, remaining = 6_000))
        assertNull(LevelPace.minutesToNext(rows.take(2), today, remaining = 100))
    }
}
