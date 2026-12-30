package app.honmani.reader.data.stats

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingStatsTest {
    private val today = LocalDate.of(2026, 10, 17)

    private fun row(book: Long, daysAgo: Long, minutes: Long, characters: Long = 0) =
        ReadingDayEntity(book, today.minusDays(daysAgo).toString(), minutes * 60, characters)

    private val rows = listOf(
        row(1, 0, 20, 4_000),
        row(2, 0, 10, 1_000),
        row(1, 1, 30, 6_000),
        row(1, 2, 15, 2_000),
        // A gap of a day ends the streak.
        row(1, 4, 60, 12_000),
        row(1, 10, 45, 9_000),
    )

    @Test
    fun timeWithAudioIsAPartOfTheTime_addedUpOverPhonesAndDays() {
        val listening = listOf(
            row(1, 0, 20).copy(listenSeconds = 600),
            row(1, 0, 10).copy(deviceId = "other", listenSeconds = 300),
            row(1, 3, 30).copy(listenSeconds = 1_800),
        )

        val summary = ReadingStats.period(listening, today, StatsPeriod.ALL)
        assertEquals(60 * 60L, summary.seconds)
        assertEquals(2_700L, summary.listenSeconds)
        assertEquals(900L, ReadingStats.period(listening, today, StatsPeriod.TODAY).listenSeconds)
        assertEquals(0L, ReadingStats.period(rows, today, StatsPeriod.ALL).listenSeconds)
    }

    @Test
    fun today() {
        val summary = ReadingStats.period(rows, today, StatsPeriod.TODAY)

        assertEquals(30 * 60L, summary.seconds)
        assertEquals(5_000L, summary.characters)
        assertEquals(3, summary.streak)
        assertEquals(10_000L, summary.charactersPerHour)
        // The 7 days before today: 20,000 characters in 105 minutes.
        assertEquals(20_000L * 3_600 / (105 * 60), summary.earlierCharactersPerHour)
        assertEquals(listOf(1L, 2L), summary.books.map { it.first })
        assertEquals(DayTotal(today, 20 * 60, 4_000), summary.books.first().second)
        // The days before it say whether today was much.
        assertEquals((6L downTo 0L).map(today::minusDays), summary.chart.map { it.day })
        assertEquals(30 * 60L, summary.chart.last().seconds)
    }

    @Test
    fun theLastSevenDays_comparedWithTheSevenBefore() {
        val summary = ReadingStats.period(rows, today, StatsPeriod.WEEK)

        assertEquals((30 + 30 + 15 + 60) * 60L, summary.seconds)
        assertEquals(25_000L, summary.characters)
        assertEquals(4, summary.daysRead)
        assertEquals(7, summary.chart.size)
        assertEquals(today, summary.chart.last().day)
        assertEquals(9_000L * 3_600 / (45 * 60), summary.earlierCharactersPerHour)
        // Every book of the days, the one read longest first, dated its last day; book 1's tenth day back is not among them.
        assertEquals(listOf(1L to DayTotal(today, (20 + 30 + 15 + 60) * 60L, 24_000), 2L to DayTotal(today, 10 * 60, 1_000)), summary.books)
        assertEquals(today.minusDays(4), summary.bestDay?.day)
    }

    @Test
    fun allTime_speedIsTheRecentOne_withATrendPerWeek() {
        // Slow at first, faster now.
        val history = listOf(row(1, 60, 60, 6_000), row(1, 59, 60, 6_000), row(1, 3, 60, 12_000), row(1, 1, 30, 6_000))

        val summary = ReadingStats.period(history, today, StatsPeriod.ALL)

        assertEquals(210 * 60L, summary.seconds)
        assertEquals(30_000L, summary.characters)
        assertEquals(4, summary.daysRead)
        assertEquals(12_000L, summary.charactersPerHour)
        assertEquals(30_000L * 3_600 / (210 * 60), summary.averageCharactersPerHour)
        assertNull(summary.bestDay)
        assertEquals(6_000L, summary.earlierCharactersPerHour)
        assertEquals(ReadingStats.TREND_WEEKS, summary.speedTrend.size)
        assertEquals(12_000L, summary.speedTrend.last().value)
        assertNull(summary.speedTrend.first().value)
        assertEquals(ReadingStats.TREND_WEEKS, summary.chart.size)
        assertEquals(90 * 60L, summary.chart.last().seconds)
    }

    @Test
    fun allTime_withLittleHistoryHasNothingToCompare() {
        val summary = ReadingStats.period(rows, today, StatsPeriod.ALL)

        assertNull(summary.earlierCharactersPerHour)
        assertTrue(summary.anyReading)
    }

    @Test
    fun aWeekWithLittleReadingIsNothingToCompareWith() {
        val summary = ReadingStats.period(listOf(row(1, 0, 30, 5_000), row(1, 9, 20, 500)), today, StatsPeriod.WEEK)

        assertEquals(10_000L, summary.charactersPerHour)
        assertNull(summary.earlierCharactersPerHour)
    }

    @Test
    fun aSingleDayIsNoBestDay() {
        assertNull(ReadingStats.period(listOf(row(1, 2, 30, 5_000)), today, StatsPeriod.MONTH).bestDay)
    }

    @Test
    fun nothingReadYet() {
        // A new install: this closed the statistics screen ("All time" had no first day).
        for (period in StatsPeriod.entries) {
            val summary = ReadingStats.period(emptyList(), today, period)

            assertEquals(0L, summary.seconds)
            assertNull(summary.earlierCharactersPerHour)
            assertFalse(summary.anyReading)
        }
    }

    @Test
    fun theStreakStillCountsBeforeReadingToday_andShortDaysDontCount() {
        val short = listOf(row(1, 1, 10), row(1, 2, 10), ReadingDayEntity(1, today.minusDays(3).toString(), 30, 0))

        val summary = ReadingStats.period(short, today, StatsPeriod.ALL)

        assertEquals(2, summary.streak)
        assertEquals(2, summary.daysRead)
        // Under ten minutes of reading: no speed yet.
        assertNull(ReadingStats.period(listOf(row(1, 0, 5, 900)), today, StatsPeriod.TODAY).charactersPerHour)
        assertFalse(ReadingStats.period(emptyList(), today, StatsPeriod.TODAY).anyReading)
    }

    @Test
    fun aDayAfterTodayFromAnotherDeviceIsInNoPeriodsBooks() {
        val ahead = listOf(row(1, 0, 30, 5_000), row(2, -1, 20, 3_000))
        assertEquals(listOf(1L), ReadingStats.period(ahead, today, StatsPeriod.TODAY).books.map { it.first })
        assertEquals(listOf(1L, 2L), ReadingStats.period(ahead, today, StatsPeriod.ALL).books.map { it.first })
    }

    @Test
    fun oneBook() {
        val reading = ReadingStats.book(listOf(row(1, 3, 40, 8_000), row(1, 1, 20, 4_000)))

        assertEquals(3_600L, reading.seconds)
        assertEquals(12_000L, reading.characters)
        assertEquals(2, reading.daysRead)
        assertEquals(today.minusDays(3), reading.firstDay)
        assertEquals(today.minusDays(1), reading.lastDay)
        assertEquals(12_000L, reading.charactersPerHour)
    }

    @Test
    fun aSpeedBelowOneCharacterAnHourIsNoSpeed() {
        assertNull(ReadingStats.speed(seconds = 7_200, characters = 1))
        assertEquals(3_600L, ReadingStats.speed(seconds = 3_600, characters = 3_600))
    }

    @Test
    fun theMinutesOfTheBooksAddUpToTheDays() {
        // 4 min 45 s in two books: 2:50 and 1:55, not 2 and 1.
        assertEquals(listOf(2L, 2L), ReadingStats.minutesOfParts(285, listOf(170, 115)))
        assertEquals(listOf(3L, 2L), ReadingStats.minutesOfParts(300, listOf(180, 120)))
        // A glance of 40 s stays under a minute; books that are not all of it are left as they are.
        assertEquals(listOf(3L, 0L), ReadingStats.minutesOfParts(210, listOf(170, 40)))
        assertEquals(listOf(2L), ReadingStats.minutesOfParts(600, listOf(170)))
    }

    @Test
    fun anEmptyTodayHintsAtTheStreakOrYesterday() {
        fun hint(rows: List<ReadingDayEntity>) = TodayHint.of(ReadingStats.period(rows, today, StatsPeriod.TODAY))

        // Read today: no hint, but on the very first day.
        assertNull(hint(rows))
        assertEquals(TodayHint.FirstDay, hint(listOf(row(1, 0, 25, 3_000), row(2, 0, 10))))
        assertNull(hint(listOf(row(1, 0, 25, 3_000), row(1, 9, 10))))
        // A streak of two or more days ending yesterday.
        assertEquals(TodayHint.KeepStreak(2), hint(listOf(row(1, 1, 25, 3_000), row(1, 2, 10))))
        // Only yesterday: its minutes and characters.
        assertEquals(TodayHint.Yesterday(25 * 60L, 3_000), hint(listOf(row(1, 1, 25, 3_000), row(1, 3, 10))))
        // Nothing yesterday (or under a minute without characters), or nothing ever: no hint.
        assertNull(hint(listOf(row(1, 2, 25))))
        assertNull(hint(listOf(ReadingDayEntity(1, today.minusDays(1).toString(), 30, 0))))
        assertNull(hint(emptyList()))
        // Other periods have no hint.
        assertNull(TodayHint.of(ReadingStats.period(listOf(row(1, 1, 25)), today, StatsPeriod.WEEK)))
    }

    @Test
    fun theLongestStreakEverIsKept_orTheCurrentOneWhenItIsTheLongest() {
        // A run of 5 days long ago, then a streak of 2 now.
        val older = (16L..20L).map { row(1, it, 10, 100) } + listOf(row(1, 0, 10, 100), row(1, 1, 10, 100))
        val summary = ReadingStats.period(older, today, StatsPeriod.TODAY)
        assertEquals(2, summary.streak)
        assertEquals(5, summary.bestStreak)

        // In the usual rows the streak of 3 is the longest.
        val usual = ReadingStats.period(rows, today, StatsPeriod.ALL)
        assertEquals(3, usual.streak)
        assertEquals(3, usual.bestStreak)
        assertEquals(0, ReadingStats.period(emptyList(), today, StatsPeriod.TODAY).bestStreak)
    }

    @Test
    fun theTimeLeftGoesByTheBooksOwnSpeed_untilThenByTheReaders() {
        // Book 1 quickly (6,000 an hour), book 2 only just begun.
        val quick = row(1, 1, 60, 6_000)
        val begun = row(2, 1, 5, 100)
        val slow = row(3, 1, 120, 6_000)
        val all = listOf(quick, begun, slow)
        assertEquals(6_000L, ReadingStats.speedIn(listOf(quick), all, today))
        assertEquals(ReadingStats.period(all, today, StatsPeriod.ALL).charactersPerHour, ReadingStats.speedIn(listOf(begun), all, today))
        assertNull(ReadingStats.speedIn(emptyList(), emptyList(), today))
    }

    @Test
    fun theStreakNote_namesTheLongestOrCallsARecord() {
        assertEquals(StreakNote.Longest(12), StreakNote.of(streak = 4, best = 12))
        assertEquals(StreakNote.Longest(2), StreakNote.of(streak = 0, best = 2))
        assertEquals(StreakNote.OnRecord, StreakNote.of(streak = 3, best = 3))
        assertEquals(StreakNote.OnRecord, StreakNote.of(streak = 9, best = 9))
        // A streak of 1 or 2 days is the longest too easily to say so.
        assertNull(StreakNote.of(streak = 2, best = 2))
        assertNull(StreakNote.of(streak = 1, best = 1))
        assertNull(StreakNote.of(streak = 0, best = 0))
    }

    @Test
    fun lookupsAreComparedWithWhatWasRead() {
        val read = listOf(
            ReadingDayEntity(1, today.toString(), seconds = 600, characters = 4_000),
            ReadingDayEntity(1, today.minusDays(5).toString(), seconds = 600, characters = 1_000),
            // The week before: too little to say anything.
            ReadingDayEntity(1, today.minusDays(6).toString(), seconds = 60, characters = 2_000),
            ReadingDayEntity(1, today.minusDays(14).toString(), seconds = 600, characters = 4_000),
        )
        val lookups = List(10) { today } + today.minusDays(5) + today.minusDays(6)
        val trend = ReadingStats.lookupTrend(read, lookups, today)
        assertEquals(ReadingStats.TREND_WEEKS, trend.size)
        // 11 lookups in 5,000 characters; the week read without a lookup counts as none, not as a gap.
        assertEquals(listOf(0L, null, 22L), trend.takeLast(3).map { it.value })
        // A Saturday: the week began on Monday and is not over.
        assertEquals(today.minusDays(5), trend.last().start)
        assertTrue(ReadingStats.isThisWeek(trend.last().start, today))
        assertFalse(ReadingStats.isThisWeek(trend[trend.lastIndex - 1].start, today))
    }

    @Test
    fun theMonthHasThirtyDays() {
        val summary = ReadingStats.period(listOf(row(1, 0, 10, 1_000), row(1, 29, 20, 2_000), row(1, 30, 40, 4_000)), today, StatsPeriod.MONTH)
        assertEquals(30, summary.chart.size)
        assertEquals(3_000L, summary.characters)
        assertEquals(2, summary.daysRead)
    }
}
