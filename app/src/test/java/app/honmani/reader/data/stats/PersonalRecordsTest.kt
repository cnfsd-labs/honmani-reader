package app.honmani.reader.data.stats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalRecordsTest {
    private val today = LocalDate.of(2026, 10, 17)

    private fun row(daysAgo: Long, minutes: Long, characters: Long = 0, device: String = "") =
        ReadingDayEntity(1, today.minusDays(daysAgo).toString(), minutes * 60, characters, deviceId = device)

    private fun records(vararg rows: ReadingDayEntity) = PersonalRecords.of(rows.toList(), today)!!

    @Test
    fun noReadingDay_noRecords() {
        assertNull(PersonalRecords.of(emptyList(), today))
        assertNull(PersonalRecords.of(listOf(row(0, 0, 0)), today))
        // Under a minute and no characters is not a reading day.
        assertNull(PersonalRecords.of(listOf(ReadingDayEntity(1, today.toString(), 30, 0)), today))
    }

    @Test
    fun theLongestStreakWithItsDays() {
        val records = records(row(0, 10), row(1, 10), row(2, 10), row(5, 10), row(6, 10), row(7, 10), row(8, 10), row(9, 10))

        assertEquals(5, records.longestStreak)
        assertEquals(today.minusDays(5), records.longestStreakEnd)
        assertEquals(today.minusDays(9), records.longestStreakStart)
        assertEquals(3, records.currentStreak)
        assertFalse(records.onStreakRecord)
    }

    @Test
    fun aStreakThatMatchesTheLongestAndIsOnNowIsTheRecord_theLaterRunWinsATie() {
        val records = records(row(12, 10), row(11, 10), row(10, 10), row(2, 10), row(1, 10), row(0, 10))

        assertEquals(3, records.longestStreak)
        assertEquals(today, records.longestStreakEnd)
        assertEquals(today.minusDays(2), records.longestStreakStart)
        assertTrue(records.onStreakRecord)
    }

    @Test
    fun aStreakThatEndedYesterdayIsStillOn() {
        val records = records(row(3, 10), row(2, 10), row(1, 10))

        assertEquals(3, records.currentStreak)
        assertTrue(records.onStreakRecord)
    }

    @Test
    fun aShortStreakIsNotCalledARecord() {
        val records = records(row(1, 10), row(0, 10))

        assertEquals(2, records.longestStreak)
        assertFalse(records.onStreakRecord)
    }

    @Test
    fun aSingleDayIsAStreakOfOne_withItsOwnStartAndEnd() {
        val records = records(row(4, 10))

        assertEquals(1, records.longestStreak)
        assertEquals(records.longestStreakStart, records.longestStreakEnd)
        assertEquals(0, records.currentStreak)
    }

    @Test
    fun theBusiestDayAndTheDayWithTheMostCharactersAreFoundSeparately() {
        val records = records(row(2, 60, 3_000), row(1, 90, 1_000), row(0, 30, 8_000))

        assertEquals(today.minusDays(1), records.busiestDay)
        assertEquals(90 * 60L, records.busiestSeconds)
        assertEquals(today, records.mostCharactersDay)
        assertEquals(8_000L, records.mostCharacters)
        assertFalse(records.busiestIsToday)
        assertTrue(records.mostCharactersIsToday)
    }

    @Test
    fun phonesAndBooksOfADayAreAddedUp() {
        val records = records(row(1, 20, 1_000), row(1, 25, 2_000, device = "other"), row(2, 40, 500))

        assertEquals(today.minusDays(1), records.busiestDay)
        assertEquals(45 * 60L, records.busiestSeconds)
        assertEquals(3_000L, records.mostCharacters)
    }

    @Test
    fun aTieKeepsTheEarlierDay_soTodayOnlyCountsWhenItBeatsTheRest() {
        val tied = records(row(3, 60), row(1, 20), row(0, 60))

        assertEquals(today.minusDays(3), tied.busiestDay)
        assertFalse(tied.busiestIsToday)

        val beaten = records(row(3, 60), row(1, 20), row(0, 61))
        assertEquals(today, beaten.busiestDay)
        assertTrue(beaten.busiestIsToday)
    }

    @Test
    fun todayIsNoRecordWithoutDaysToCompareWith() {
        val twoDays = records(row(1, 10, 100), row(0, 20, 200))
        assertEquals(today, twoDays.busiestDay)
        assertFalse(twoDays.busiestIsToday)
        assertFalse(twoDays.mostCharactersIsToday)

        val threeDays = records(row(2, 10, 100), row(1, 10, 100), row(0, 20, 200))
        assertTrue(threeDays.busiestIsToday)
        assertTrue(threeDays.mostCharactersIsToday)
    }

    @Test
    fun aDayOfCharactersOnly_hasNoBusiestDay() {
        val records = records(row(1, 0, 500))

        assertNull(records.busiestDay)
        assertEquals(0L, records.busiestSeconds)
        assertNotNull(records.mostCharactersDay)
    }
}
