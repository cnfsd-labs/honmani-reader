package app.honmani.reader.data.review

import app.honmani.reader.data.time.DayClock
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToLong

/** What the Progress tab shows about reviews. */
data class ReviewSummary(
    /** Real reviews since the start of the local day, and the words among them reviewed for the first time. */
    val today: Int = 0,
    val newToday: Int = 0,
    /** Estimated time spent on today's reviews ([ReviewStats.timeSpent]), milliseconds. */
    val todayMillis: Long = 0,
    /** Share of the last [ReviewStats.RETENTION_DAYS] days' reviews of known cards that passed; null without any. */
    val retention: Double? = null,
    val retentionReviews: Int = 0,
    /** Cards in review (learning, not new and not suspended). */
    val inReview: Int = 0,
    /** Any review ever made or card introduced: the tiles are hidden before that. */
    val any: Boolean = false,
    /** What one card takes this reader, milliseconds; null before [ReviewStats.PACE_MIN_REVIEWS]. */
    val millisPerCard: Long? = null,
    /** Cards that wait today, due and new ones, within the daily limits. */
    val due: Int = 0,
    /** Cards due on each of the next [ReviewStats.FORECAST_DAYS] days, today (with everything overdue) first. */
    val forecast: List<Int> = emptyList(),
    /** The same for [ReviewStats.MONTH_DAYS] days. */
    val month: List<Int> = emptyList(),
    /** [retention] with its number of reviews, of words asked after less than [ReviewStats.FIRM_DAYS] days and of the others. */
    val retentionYoung: Pair<Double, Int>? = null,
    val retentionFirm: Pair<Double, Int>? = null,
)

/** A forecast (cards due by day, today first) with the [new] words that wait today: "to review today" counts them, too. */
fun List<Int>.withNewToday(new: Int): List<Int> = if (isEmpty()) this else listOf(first() + new) + drop(1)

/**
 * Real reviews of a period and the estimated time on them ([ReviewStats.timeSpent]), milliseconds; the share of words
 * remembered ([ReviewStats.retention], null without any) and the reviews of each day that had some.
 */
data class ReviewTotals(val count: Int = 0, val millis: Long = 0, val retention: Double? = null, val perDay: Map<LocalDate, Int> = emptyMap())

/**
 * What the reviews hold in store: the cards due on each of the next days ([ReviewSummary.forecast]) and how firmly
 * the words in review sit, by how long each is likely to be remembered: under a week, up to three, and longer.
 */
data class ReviewOutlook(val perDay: List<Int> = emptyList(), val fresh: Int = 0, val settling: Int = 0, val firm: Int = 0) {
    val words: Int get() = fresh + settling + firm
}

/** The story of one card: its [reviews], latest first, how many [days] it is likely to be remembered and the [chance] that it is now. */
class ReviewHistory(val reviews: List<ReviewLogEntity>, val days: Int?, val chance: Double?) {
    val forgotten: Int get() = reviews.count { it.grade == Grade.AGAIN.value }
}

/** Review statistics from the log. Pure, so the numbers can be tested without a database. */
object ReviewStats {
    const val RETENTION_DAYS = 30
    const val FORECAST_DAYS = 7
    const val MONTH_DAYS = 30

    /** The longer look ahead of the statistics. */
    const val OUTLOOK_DAYS = 14
    private const val FRESH_DAYS = 7.0
    const val FIRM_DAYS = 21.0

    /** So many reviews make a pace. */
    const val PACE_MIN_REVIEWS = 20

    /**
     * The log has no durations, so the time is estimated from the answers: each review costs the
     * time since the answer before it, at most [MAX_GAP_MS]; one that follows a longer pause (or
     * is the first of the day) costs [FIRST_MS], about the time to read a card and answer.
     */
    const val MAX_GAP_MS = 60_000L
    const val FIRST_MS = 10_000L

    /** [logs] oldest first (they may reach back before [from]); the time of those at [from] or later. */
    fun timeSpent(logs: List<ReviewLogEntity>, from: Long): Long {
        var total = 0L
        var previous: Long? = null
        for (log in logs.sortedBy { it.at }) {
            if (log.at >= from) {
                val gap = previous?.let { log.at - it }
                total += if (gap != null && gap in 0..MAX_GAP_MS) gap else FIRST_MS
            }
            previous = log.at
        }
        return total
    }

    /**
     * A session's time, estimated as [timeSpent] does: each answer at [answers] costs the time
     * since the one before it (the first: since [start]), or [FIRST_MS] after a longer pause.
     */
    fun sessionTime(start: Long, answers: List<Long>): Long {
        var total = 0L
        var previous = start
        for (at in answers.sorted()) {
            val gap = at - previous
            total += if (gap in 0..MAX_GAP_MS) gap else FIRST_MS
            previous = at
        }
        return total
    }

    /**
     * Passed reviews over all of those in [from]..now by cards that had been graded before: the
     * first grading of a word is learning it, not remembering it, and so is a repeat on the same
     * review day (a learning step). Null if there are none.
     */
    fun retention(logs: List<ReviewLogEntity>, from: Long, zone: ZoneId, startHour: Int = 0): Pair<Double, Int>? {
        val reviews = logs.filter {
            it.at >= from && it.elapsedDays > 0.0 &&
                it.at - (it.elapsedDays * ReviewRules.DAY_MS).roundToLong() < ReviewRules.startOfDay(it.at, zone, startHour = startHour)
        }
        if (reviews.isEmpty()) return null
        return reviews.count { it.grade != Grade.AGAIN.value }.toDouble() / reviews.size to reviews.size
    }

    /** The [ReviewTotals] of [logs] since [from]. */
    fun totals(logs: List<ReviewLogEntity>, from: Long, zone: ZoneId, startHour: Int = 0) = ReviewTotals(
        count = logs.size,
        millis = timeSpent(logs, from),
        retention = retention(logs, from, zone, startHour)?.first,
        perDay = logs.groupingBy { DayClock.date(it.at, zone, startHour) }.eachCount(),
    )

    /** [ReviewSummary.forecast] of cards due at [due]. */
    fun forecast(due: List<Long>, now: Long, zone: ZoneId, startHour: Int = 0, days: Int = FORECAST_DAYS): List<Int> {
        val ends = (1..days).map { ReviewRules.startOfDay(now, zone, it, startHour) }
        val perDay = due.groupingBy { time -> ends.indexOfFirst { time < it } }.eachCount()
        return ends.indices.map { perDay[it] ?: 0 }
    }

    /** [ReviewOutlook] of [cards] and the times others [due] come up. */
    fun outlook(cards: List<ReviewCardEntity>, due: List<Long>, now: Long, zone: ZoneId, startHour: Int = 0): ReviewOutlook {
        val inReview = cards.filter { it.state == ReviewState.REVIEW }
        return ReviewOutlook(
            perDay = forecast(due, now, zone, startHour, OUTLOOK_DAYS),
            fresh = inReview.count { it.stability < FRESH_DAYS },
            settling = inReview.count { it.stability >= FRESH_DAYS && it.stability < FIRM_DAYS },
            firm = inReview.count { it.stability >= FIRM_DAYS },
        )
    }

    fun summary(logs: List<ReviewLogEntity>, cardsInReview: Int, anyCard: Boolean, newToday: Int, now: Long, zone: ZoneId, startHour: Int = 0): ReviewSummary {
        val dayStart = ReviewRules.startOfDay(now, zone, startHour = startHour)
        val from = now - RETENTION_DAYS * ReviewRules.DAY_MS
        val retention = retention(logs, from, zone, startHour)
        val (young, firm) = logs.partition { it.elapsedDays < FIRM_DAYS }
        return ReviewSummary(
            // Words, as the end of a session counts them: one forgotten and asked again is still one.
            today = logs.filter { it.at >= dayStart }.distinctBy { it.wordId }.size,
            newToday = newToday,
            todayMillis = timeSpent(logs, dayStart),
            retention = retention?.first,
            retentionReviews = retention?.second ?: 0,
            retentionYoung = retention(young, from, zone, startHour),
            retentionFirm = retention(firm, from, zone, startHour),
            inReview = cardsInReview,
            any = logs.isNotEmpty() || anyCard,
            millisPerCard = if (logs.size < PACE_MIN_REVIEWS) null else timeSpent(logs, Long.MIN_VALUE) / logs.size,
        )
    }
}
