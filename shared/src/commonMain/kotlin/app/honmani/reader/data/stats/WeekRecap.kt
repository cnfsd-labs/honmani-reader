package app.honmani.reader.data.stats

import java.time.LocalDate
import kotlin.math.abs

/** Whether a figure is above, below or about the same as the one before. */
enum class Trend { UP, DOWN, SAME }

/**
 * Reading in the last 7 days (today and the 6 before) next to the 7 days before those, all books and
 * phones together. Only counts: nothing here is an estimate.
 */
data class WeekRecap(
    val seconds: Long,
    val characters: Long,
    val daysRead: Int,
    val earlierSeconds: Long,
    val earlierCharacters: Long,
    val earlierDaysRead: Int,
    /** The [DAYS] days up to today, oldest first. */
    val days: List<DayTotal> = emptyList(),
) {
    /** Whether the 7 days before had reading to compare with; without it the recap states no change. */
    val hasEarlier: Boolean get() = earlierSeconds > 0 || earlierCharacters > 0 || earlierDaysRead > 0

    /** Whether there was any reading in either week. */
    val any: Boolean get() = seconds > 0 || characters > 0 || daysRead > 0 || hasEarlier

    val secondsChange: Long get() = seconds - earlierSeconds
    val charactersChange: Long get() = characters - earlierCharacters
    val daysChange: Int get() = daysRead - earlierDaysRead

    /** Time within a minute of the week before is the same. */
    val timeTrend: Trend get() = trendOf(secondsChange, tolerance = TIME_TOLERANCE_SECONDS)
    val charactersTrend: Trend get() = trendOf(charactersChange)
    val daysTrend: Trend get() = trendOf(daysChange.toLong())

    companion object {
        const val DAYS = 7
        private const val TIME_TOLERANCE_SECONDS = 60L

        /** Up or down once [change] is at least [tolerance] away from zero. */
        fun trendOf(change: Long, tolerance: Long = 1): Trend = when {
            abs(change) < tolerance -> Trend.SAME
            change > 0 -> Trend.UP
            else -> Trend.DOWN
        }

        fun of(rows: List<ReadingDayEntity>, today: LocalDate): WeekRecap {
            val byDay = rows.dayTotals()

            /** The totals of the [DAYS] days ending [daysAgo] days before today. */
            fun week(daysAgo: Long) = (0 until DAYS).mapNotNull { byDay[today.minusDays(it + daysAgo)] }
            val now = week(0)
            val before = week(DAYS.toLong())
            return WeekRecap(
                seconds = now.sumOf { it.seconds },
                characters = now.sumOf { it.characters },
                daysRead = now.count(ReadingStats::isReadingDay),
                earlierSeconds = before.sumOf { it.seconds },
                earlierCharacters = before.sumOf { it.characters },
                earlierDaysRead = before.count(ReadingStats::isReadingDay),
                days = (DAYS - 1L downTo 0).map { today.minusDays(it).let { day -> byDay[day] ?: DayTotal(day, 0, 0) } },
            )
        }
    }
}
