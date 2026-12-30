package app.honmani.reader.data.stats

import java.time.DayOfWeek
import java.time.LocalDate

/** Reading on one day (or, in [PeriodSummary.chart] for all time, one week), all books together. */
data class DayTotal(val day: LocalDate, val seconds: Long, val characters: Long, val listenSeconds: Long = 0)

/** The time span the statistics screen shows. */
enum class StatsPeriod { TODAY, WEEK, MONTH, ALL }

/** One figure of a week for a trend, such as characters per hour; null for a week with too little reading to tell. */
data class WeekValue(val start: LocalDate, val value: Long?)

/** What the statistics screen shows for one [StatsPeriod]. */
data class PeriodSummary(
    val period: StatsPeriod,
    val seconds: Long,
    val characters: Long,
    /** The part of [seconds] with audio playing (an audiobook or Read aloud). */
    val listenSeconds: Long = 0,
    /** Days with reading in the period. */
    val daysRead: Int,
    /** Days in a row with reading, up to today (or yesterday, if today has none yet). */
    val streak: Int,
    /** The longest run of reading days ever, at least [streak]. */
    val bestStreak: Int = streak,
    /**
     * Characters per hour: today's, the last 7 days', or (for all time) the last
     * [ReadingStats.RECENT_DAYS] days': speed counts what was read recently. Null until there
     * is enough reading to say.
     */
    val charactersPerHour: Long?,
    /** The speed to compare with: the 7 days before today or before the last 7 days; for all time, the first weeks read. */
    val earlierCharactersPerHour: Long?,
    /** The speed over the whole period; for all time not the recent one of [charactersPerHour]. */
    val averageCharactersPerHour: Long? = charactersPerHour,
    /** Bars, oldest first: the last 7 days, or for all time the last [ReadingStats.TREND_WEEKS] weeks. */
    val chart: List<DayTotal>,
    /** All time only: speed per week over the last [ReadingStats.TREND_WEEKS] weeks, oldest first. */
    val speedTrend: List<WeekValue>,
    /** Reading per book in the period (book id to its total, dated its last day), most time first. */
    val books: List<Pair<Long, DayTotal>>,
    /** Whether anything at all has been counted, in any period. */
    val anyReading: Boolean,
    /** Today only: yesterday's reading, for the hint while today has none yet. */
    val yesterday: DayTotal? = null,
    /** Whether all reading there is was today's. */
    val firstDay: Boolean = false,
) {
    /** The day with the most reading time of a week or month, once there is more than one to choose from. */
    val bestDay: DayTotal?
        get() = chart.takeIf { period == StatsPeriod.WEEK || period == StatsPeriod.MONTH }
            ?.filter(ReadingStats::isReadingDay)?.takeIf { it.size > 1 }?.maxByOrNull { it.seconds }
}

/** The one line under Today: what keeps an empty day from looking like nothing, or that it is the first one. */
sealed interface TodayHint {
    /** A streak of [days] (2 or more) ends unless today has reading. */
    data class KeepStreak(val days: Int) : TodayHint

    /** Nothing read today yet; yesterday had [seconds] of reading. */
    data class Yesterday(val seconds: Long, val characters: Long) : TodayHint

    /** The first day with reading ever. */
    data object FirstDay : TodayHint

    companion object {
        /** Null unless the summary is today's and it is the first day, or has no reading yet and yesterday had some. */
        fun of(summary: PeriodSummary): TodayHint? {
            if (summary.period != StatsPeriod.TODAY) return null
            if (summary.daysRead > 0) return FirstDay.takeIf { summary.firstDay }
            val yesterday = summary.yesterday?.takeIf(ReadingStats::isReadingDay) ?: return null
            return if (summary.streak >= 2) KeepStreak(summary.streak) else Yesterday(yesterday.seconds, yesterday.characters)
        }
    }
}

/** The line under the streak: how it stands against the longest one. */
sealed interface StreakNote {
    /** The streak is shorter than the longest one, of [days]. */
    data class Longest(val days: Int) : StreakNote

    /** The streak is the longest so far, and long enough to be worth saying. */
    data object OnRecord : StreakNote

    companion object {
        /** A streak of fewer days than this is the longest too easily to be a record. */
        const val MIN_RECORD_DAYS = 3

        /** Null without a longer streak in the past or a streak worth calling a record. */
        fun of(streak: Int, best: Int): StreakNote? = when {
            best > streak -> Longest(best)
            streak >= MIN_RECORD_DAYS -> OnRecord
            else -> null
        }
    }
}

/** One book's reading. */
data class BookReading(
    val seconds: Long,
    val characters: Long,
    val daysRead: Int,
    val firstDay: LocalDate?,
    val lastDay: LocalDate?,
    val charactersPerHour: Long?,
)

/** The rows of every book and phone added up per day. */
fun List<ReadingDayEntity>.dayTotals(): Map<LocalDate, DayTotal> =
    perBookAndDay().groupBy { LocalDate.parse(it.day) }.mapValues { (day, list) ->
        DayTotal(day, list.sumOf { it.seconds }, list.sumOf { it.characters }, list.sumOf { it.listenSeconds })
    }

object ReadingStats {
    /** Speed for all time counts the last two weeks: how fast the reader reads now. */
    const val RECENT_DAYS = 14

    /** The days of [StatsPeriod.MONTH]. */
    const val MONTH_DAYS = 30

    const val TREND_WEEKS = 12

    /** A day counts as a reading day from one minute or any characters. */
    private const val MIN_DAY_SECONDS = 60L

    /** Speed is shown from ten minutes of reading. */
    const val MIN_SPEED_SECONDS = 600L

    /** The speed is compared with an earlier week from half an hour of reading in that week. */
    private const val MIN_EARLIER_SECONDS = 1_800L

    /** A week with fewer characters than this says nothing about how often words are looked up. */
    private const val MIN_LOOKUP_CHARACTERS = 3_000L

    /**
     * How often the reader looks a word up, per week over the last [TREND_WEEKS] weeks, oldest first: lookups per
     * 10,000 characters read (a whole number; the screen shows them per 1,000). [lookups]: the day of each lookup.
     */
    fun lookupTrend(rows: List<ReadingDayEntity>, lookups: List<LocalDate>, today: LocalDate): List<WeekValue> {
        val characters = rows.dayTotals().mapValues { it.value.characters }
        val perDay = lookups.groupingBy { it }.eachCount()
        return (TREND_WEEKS - 1 downTo 0).map { week ->
            val days = week(today, week)
            val read = days.sumOf { characters[it] ?: 0L }
            WeekValue(days.first(), if (read < MIN_LOOKUP_CHARACTERS) null else days.sumOf { perDay[it] ?: 0 } * 10_000L / read)
        }
    }

    /** The days from Monday to Sunday, as in the calendar, of the week [ago] weeks before this one; this one's ahead are empty still. */
    private fun week(today: LocalDate, ago: Int): List<LocalDate> =
        today.with(DayOfWeek.MONDAY).minusWeeks(ago.toLong()).let { monday -> (0L..6L).map(monday::plusDays) }

    /**
     * Whole minutes for the [seconds] of each book that add up to those of [total]: what rounding down loses goes to
     * the books that lost the most. For books that make up the whole [total], give or take a glance into another; a book of under a minute keeps 0.
     */
    fun minutesOfParts(total: Long, seconds: List<Long>): List<Long> {
        val minutes = seconds.map { it / 60 }
        if (total - seconds.sum() !in 0L..59L) return minutes
        val left = (total / 60 - minutes.sum()).toInt()
        val raised = seconds.indices.filter { minutes[it] > 0 }.sortedByDescending { seconds[it] % 60 }.take(left).toSet()
        return minutes.mapIndexed { i, minute -> if (i in raised) minute + 1 else minute }
    }

    /** Whether the week starting on [monday] is not over on [today]. */
    fun isThisWeek(monday: LocalDate, today: LocalDate): Boolean = monday == today.with(DayOfWeek.MONDAY)

    fun period(rows: List<ReadingDayEntity>, today: LocalDate, period: StatsPeriod): PeriodSummary {
        val byDay = rows.dayTotals()
        fun total(day: LocalDate) = byDay[day] ?: DayTotal(day, 0, 0)

        /** The [count] days ending [daysAgo] days before today, oldest first. */
        fun days(count: Int, daysAgo: Long = 0) = (count - 1 downTo 0).map { total(today.minusDays(it + daysAgo)) }
        fun speedOf(days: List<DayTotal>) = speed(days.sumOf { it.seconds }, days.sumOf { it.characters })

        // Little reading says little: a comparison with it showed "192% faster".
        fun earlier(days: List<DayTotal>) = speedOf(days).takeIf { days.sumOf { it.seconds } >= MIN_EARLIER_SECONDS }

        val inPeriod = when (period) {
            StatsPeriod.TODAY -> listOf(total(today))
            StatsPeriod.WEEK -> days(7)
            StatsPeriod.MONTH -> days(MONTH_DAYS)
            StatsPeriod.ALL -> byDay.values.sortedBy { it.day }
        }
        val (speedNow, speedBefore) = when (period) {
            StatsPeriod.TODAY -> speedOf(inPeriod) to earlier(days(7, daysAgo = 1))
            StatsPeriod.WEEK -> speedOf(inPeriod) to earlier(days(7, daysAgo = 7))
            StatsPeriod.MONTH -> speedOf(inPeriod) to earlier(days(MONTH_DAYS, daysAgo = MONTH_DAYS.toLong()))
            StatsPeriod.ALL -> speedOf(days(RECENT_DAYS)) to firstSpeed(byDay.values.sortedBy { it.day })
        }
        val trend = if (period == StatsPeriod.ALL) {
            (TREND_WEEKS - 1 downTo 0).map { week -> week(today, week).map(::total) }
        } else {
            emptyList()
        }
        return PeriodSummary(
            period = period,
            seconds = inPeriod.sumOf { it.seconds },
            characters = inPeriod.sumOf { it.characters },
            listenSeconds = inPeriod.sumOf { it.listenSeconds },
            daysRead = inPeriod.count(::isReadingDay),
            streak = streak(byDay, today),
            // A run that ends today or yesterday is one of the runs counted, so this is never below the streak.
            bestStreak = ReadingSummaries.bestStreak(byDay.values.filter(::isReadingDay).map { it.day }),
            charactersPerHour = speedNow,
            averageCharactersPerHour = speedOf(inPeriod),
            // For all time, only once the first weeks and the recent ones don't overlap.
            earlierCharactersPerHour = speedBefore.takeIf {
                // No days yet (nothing read): nothing to compare, and no first day.
                period != StatsPeriod.ALL || byDay.keys.minOrNull()?.let { it <= today.minusDays(2L * RECENT_DAYS - 1) } == true
            },
            chart = when (period) {
                // Today by itself is one bar; the days before it say whether it is much.
                StatsPeriod.TODAY -> days(7)
                StatsPeriod.WEEK, StatsPeriod.MONTH -> inPeriod
                StatsPeriod.ALL -> trend.map { week -> DayTotal(week.first().day, week.sumOf { it.seconds }, week.sumOf { it.characters }) }
            },
            speedTrend = trend.map { week -> WeekValue(week.first().day, speedOf(week)) },
            books = if (period == StatsPeriod.ALL) booksIn(rows) else booksIn(rows, inPeriod.first().day, today),
            anyReading = rows.any { it.seconds > 0 || it.characters > 0 },
            firstDay = byDay.values.filter(::isReadingDay).map { it.day } == listOf(today),
            yesterday = if (period == StatsPeriod.TODAY) total(today.minusDays(1)) else null,
        )
    }

    /** The reading of each book from [from] to [until] (null: ever), most time first. A day after today can come from another device. */
    private fun booksIn(rows: List<ReadingDayEntity>, from: LocalDate? = null, until: LocalDate? = null): List<Pair<Long, DayTotal>> =
        // The days are written so that they sort as text: no parsing of every row.
        rows.filter { (from == null || it.day >= from.toString()) && (until == null || it.day <= until.toString()) && (it.seconds > 0 || it.characters > 0) }
            .groupBy { it.bookId }
            .map { (book, list) -> book to DayTotal(LocalDate.parse(list.maxOf { it.day }), list.sumOf { it.seconds }, list.sumOf { it.characters }) }
            .sortedByDescending { it.second.seconds }

    fun book(rows: List<ReadingDayEntity>): BookReading {
        val days = rows.perBookAndDay().filter { it.seconds >= MIN_DAY_SECONDS || it.characters > 0 }.map { LocalDate.parse(it.day) }
        val seconds = rows.sumOf { it.seconds }
        val characters = rows.sumOf { it.characters }
        return BookReading(
            seconds = seconds,
            characters = characters,
            daysRead = days.distinct().size,
            firstDay = days.minOrNull(),
            lastDay = days.maxOrNull(),
            charactersPerHour = speed(seconds, characters),
        )
    }

    /**
     * The speed that tells how long the rest of a book takes: the one it is read at, once it was read
     * long enough to have one, else the reader's recent speed, else the overall one.
     */
    fun speedIn(bookRows: List<ReadingDayEntity>, allRows: List<ReadingDayEntity>, today: LocalDate): Long? =
        book(bookRows).charactersPerHour ?: period(allRows, today, StatsPeriod.ALL).charactersPerHour ?: book(allRows).charactersPerHour

    /** The speed over the first [RECENT_DAYS] days from the first day read. */
    private fun firstSpeed(days: List<DayTotal>): Long? {
        val start = days.firstOrNull()?.day ?: return null
        val first = days.takeWhile { it.day < start.plusDays(RECENT_DAYS.toLong()) }
        return speed(first.sumOf { it.seconds }, first.sumOf { it.characters })
    }

    fun isReadingDay(total: DayTotal) = total.seconds >= MIN_DAY_SECONDS || total.characters > 0

    fun streak(byDay: Map<LocalDate, DayTotal>, today: LocalDate): Int {
        fun read(day: LocalDate) = byDay[day]?.let(::isReadingDay) == true
        var day = if (read(today)) today else today.minusDays(1)
        var count = 0
        while (read(day)) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun speed(seconds: Long, characters: Long): Long? =
        if (seconds >= MIN_SPEED_SECONDS && characters > 0) {
            // Under one character an hour rounds to 0, which is no speed.
            (characters * 3_600 / seconds).takeIf { it > 0 }
        } else {
            null
        }
}
