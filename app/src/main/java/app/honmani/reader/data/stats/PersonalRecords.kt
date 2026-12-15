package app.honmani.reader.data.stats

import java.time.LocalDate

/**
 * The reader's bests over all recorded days, computed each time from the reading per day (nothing is
 * stored). Ties go to the earlier day for the day records, so a day only counts as the record when it
 * beat the others; for the streak a tie goes to the later run, so a streak that matches the longest one
 * and is still going shows as the record.
 */
data class PersonalRecords(
    /** Days in a row with reading; 0 without any. */
    val longestStreak: Int,
    /** The first and last day of the longest streak. */
    val longestStreakStart: LocalDate?,
    val longestStreakEnd: LocalDate?,
    /** The streak that is on now (see [PeriodSummary.streak]). */
    val currentStreak: Int,
    /** The day with the most reading time, and that time. */
    val busiestDay: LocalDate?,
    val busiestSeconds: Long,
    /** The day with the most characters read, and their number. */
    val mostCharactersDay: LocalDate?,
    val mostCharacters: Long,
    /** Days with reading in all, to tell a record from a first day. */
    val readingDays: Int,
    val today: LocalDate,
) {
    /** The streak that is on now is the longest ever, and long enough for that to say something. */
    val onStreakRecord: Boolean get() = longestStreak >= StreakNote.MIN_RECORD_DAYS && currentStreak == longestStreak

    /** Today is the day with the most time, with enough days behind it to compare with. */
    val busiestIsToday: Boolean get() = busiestDay == today && readingDays >= MIN_DAYS_TO_COMPARE

    val mostCharactersIsToday: Boolean get() = mostCharactersDay == today && readingDays >= MIN_DAYS_TO_COMPARE

    companion object {
        /** A day is only a record against at least this many reading days (itself included). */
        const val MIN_DAYS_TO_COMPARE = 3

        /** Null until a day has been read. */
        fun of(rows: List<ReadingDayEntity>, today: LocalDate): PersonalRecords? {
            val byDay = rows.dayTotals()
            val reading = byDay.values.filter(ReadingStats::isReadingDay).sortedBy { it.day }
            if (reading.isEmpty()) return null
            var longest = 0
            var longestEnd: LocalDate? = null
            var run = 0
            var previous: LocalDate? = null
            for (total in reading) {
                run = if (previous != null && previous.plusDays(1) == total.day) run + 1 else 1
                // At least: a later run of the same length takes over.
                if (run >= longest) {
                    longest = run
                    longestEnd = total.day
                }
                previous = total.day
            }
            // Strictly more: the first day to reach a figure keeps it.
            val busiest = reading.fold(null as DayTotal?) { best, day -> if (best == null || day.seconds > best.seconds) day else best }
            val mostCharacters = reading.fold(null as DayTotal?) { best, day -> if (best == null || day.characters > best.characters) day else best }
            return PersonalRecords(
                longestStreak = longest,
                longestStreakStart = longestEnd?.minusDays(longest - 1L),
                longestStreakEnd = longestEnd,
                currentStreak = ReadingStats.streak(byDay, today),
                busiestDay = busiest?.takeIf { it.seconds > 0 }?.day,
                busiestSeconds = busiest?.seconds ?: 0,
                mostCharactersDay = mostCharacters?.takeIf { it.characters > 0 }?.day,
                mostCharacters = mostCharacters?.characters ?: 0,
                readingDays = reading.size,
                today = today,
            )
        }
    }
}
