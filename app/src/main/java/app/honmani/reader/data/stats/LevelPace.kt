package app.honmani.reader.data.stats

import java.time.LocalDate
import kotlin.math.ceil

/**
 * How soon the next reading level comes at the pace of the last [WINDOW_DAYS] days: an estimate, and
 * shown as one. Silent while there is too little reading to say.
 */
object LevelPace {
    const val WINDOW_DAYS = 14

    /** Fewer reading days in the window say nothing about a pace. */
    const val MIN_READING_DAYS = 3

    /** Further away than this is no number worth showing. */
    const val MAX_DAYS = 365

    /** Characters per calendar day over the window (days without reading count as zero); null with too few reading days. */
    fun charactersPerDay(rows: List<ReadingDayEntity>, today: LocalDate): Double? {
        val byDay = rows.dayTotals()
        val window = (0 until WINDOW_DAYS).mapNotNull { byDay[today.minusDays(it.toLong())] }
        if (window.count(ReadingStats::isReadingDay) < MIN_READING_DAYS) return null
        return window.sumOf { it.characters }.toDouble() / WINDOW_DAYS
    }

    /** Days until [remaining] more characters are read, rounded up, at least 1; null when it can't be told or is far off. */
    fun daysToNext(rows: List<ReadingDayEntity>, today: LocalDate, remaining: Long): Int? {
        if (remaining <= 0) return null
        val pace = charactersPerDay(rows, today)?.takeIf { it > 0 } ?: return null
        val days = ceil(remaining / pace)
        return if (days > MAX_DAYS) null else days.toInt().coerceAtLeast(1)
    }
}
