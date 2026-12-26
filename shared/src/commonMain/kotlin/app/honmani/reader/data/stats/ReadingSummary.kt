package app.honmani.reader.data.stats

import java.time.LocalDate

/** How long a reading summary looks back. */
enum class SummarySpan { MONTH, YEAR }

/** A calendar month or year: [start] is its first day. */
data class SummaryPeriod(val span: SummarySpan, val start: LocalDate) {
    /** The first day after the period. */
    val end: LocalDate get() = when (span) {
        SummarySpan.MONTH -> start.plusMonths(1)
        SummarySpan.YEAR -> start.plusYears(1)
    }

    fun previous(): SummaryPeriod = copy(start = if (span == SummarySpan.MONTH) start.minusMonths(1) else start.minusYears(1))

    fun next(): SummaryPeriod = copy(start = end)

    /** Whether a later period has begun by [today]: the summary never shows the future. */
    fun hasNext(today: LocalDate): Boolean = !end.isAfter(today)

    operator fun contains(day: LocalDate): Boolean = !day.isBefore(start) && day.isBefore(end)

    /** The same moment seen as the other span (the month's year, or the year's month that holds [today] or its last). */
    fun withSpan(span: SummarySpan, today: LocalDate): SummaryPeriod = when (span) {
        this.span -> this
        SummarySpan.YEAR -> of(SummarySpan.YEAR, start)
        SummarySpan.MONTH -> of(SummarySpan.MONTH, if (today in this) today else end.minusDays(1))
    }

    companion object {
        fun of(span: SummarySpan, day: LocalDate): SummaryPeriod = when (span) {
            SummarySpan.MONTH -> SummaryPeriod(span, day.withDayOfMonth(1))
            SummarySpan.YEAR -> SummaryPeriod(span, day.withDayOfYear(1))
        }
    }
}

/** The word looked up most often in a period. */
data class TopLookup(val expression: String, val reading: String, val count: Int)

/** Everything a reading summary shows; all of it from reading already recorded. */
data class ReadingSummary(
    val period: SummaryPeriod,
    val seconds: Long,
    val characters: Long,
    val booksFinished: Int,
    /** Words looked up for the first time in the period. */
    val newWords: Int,
    val topLookup: TopLookup?,
    /** Words made Known by hand or by review in the period (not those marked from lists or Anki). */
    val wordsLearned: Int = 0,
    /** The longest run of reading days inside the period. */
    val bestStreak: Int,
    /** The reading level before the period and at its end ([Progression.level]). */
    val levelBefore: Int,
    val levelAfter: Int,
    /** The day with the most time read, and that time; null without reading. */
    val busiestDay: LocalDate?,
    val busiestSeconds: Long,
    /** Seconds read on each day of a month, or in each month of a year. */
    val course: List<Long> = emptyList(),
) {
    val anyReading: Boolean get() = seconds > 0 || characters > 0 || booksFinished > 0 || newWords > 0 || wordsLearned > 0
}

object ReadingSummaries {
    /**
     * Sums [rows] (every phone's reading) for [period]. [finished] holds one entry per finished book: the
     * day it was finished, null where unknown (not counted). [newWords], [topLookup] and [wordsLearned] come from the word
     * store for the same period.
     */
    fun summarize(
        period: SummaryPeriod,
        rows: List<ReadingDayEntity>,
        finished: List<LocalDate?>,
        newWords: Int,
        topLookup: TopLookup?,
        wordsLearned: Int = 0,
    ): ReadingSummary {
        val days = rows.groupBy { LocalDate.parse(it.day) }
            .mapValues { (day, list) -> DayTotal(day, list.sumOf { it.seconds }, list.sumOf { it.characters }) }
        val inPeriod = days.filterKeys { it in period }
        val before = days.filterKeys { it.isBefore(period.start) }.values.sumOf { it.characters }
        val characters = inPeriod.values.sumOf { it.characters }
        val busiest = inPeriod.values.filter { it.seconds > 0 }.maxWithOrNull(compareBy<DayTotal> { it.seconds }.thenBy { it.day })
        return ReadingSummary(
            period = period,
            seconds = inPeriod.values.sumOf { it.seconds },
            characters = characters,
            booksFinished = finished.count { it != null && it in period },
            newWords = newWords,
            topLookup = topLookup,
            wordsLearned = wordsLearned,
            bestStreak = bestStreak(inPeriod.values.filter(ReadingStats::isReadingDay).map { it.day }),
            levelBefore = Progression.level(before).level,
            levelAfter = Progression.level(before + characters).level,
            busiestDay = busiest?.day,
            busiestSeconds = busiest?.seconds ?: 0,
            course = course(period, inPeriod.values),
        )
    }

    private fun course(period: SummaryPeriod, days: Collection<DayTotal>): List<Long> = when (period.span) {
        SummarySpan.MONTH -> LongArray(period.start.lengthOfMonth()).also { bars -> days.forEach { bars[it.day.dayOfMonth - 1] += it.seconds } }
        SummarySpan.YEAR -> LongArray(12).also { bars -> days.forEach { bars[it.day.monthValue - 1] += it.seconds } }
    }.toList()

    /** The longest run of consecutive [days]. */
    fun bestStreak(days: List<LocalDate>): Int {
        var best = 0
        var run = 0
        var last: LocalDate? = null
        for (day in days.distinct().sorted()) {
            run = if (last != null && last.plusDays(1) == day) run + 1 else 1
            best = maxOf(best, run)
            last = day
        }
        return best
    }
}
