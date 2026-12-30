package app.honmani.reader.data.review

import app.honmani.reader.data.time.DayClock
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordScheduler
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * When reading and lookups count as evidence about a word's memory, and how a grade changes a
 * card. Pure functions of the card and the clock, so the rules are testable at any time and zone.
 * Days are local calendar days of [ZoneId] starting at `startHour` (Settings → "Day starts at",
 * see [DayClock]; 0 is midnight), so a day is 23 or 25 hours long when the clock changes.
 *
 * Evidence: reading a due-ish word without looking it up is a pass with a small gain (Hard);
 * looking it up in the reader is a lapse (Again). Both only touch cards of Honmani's own
 * scheduler that are in review, not buried; reading needs one real passed review first.
 */
object ReviewRules {
    /** A card is "due-ish" for evidence once recall has fallen to this, or to the share the reader wants to remember if that is higher. */
    const val DUE_ISH = 0.9

    const val DAY_MS = 86_400_000L

    /** Days between two reviews of one day, at most: [Fsrs.next] takes less than a day for that. */
    private const val SAME_DAY = 0.99
    const val AGAIN_DELAY_MS = 10 * 60_000L
    const val DEFAULT_KNOWN_AFTER_DAYS = 21

    /**
     * A card this stable (days) is retired: never due again, so the queue stays free of words known
     * for good. Reading still feeds it; a reader lookup lapse ([onLookup]) drops its stability, so it
     * comes back by itself.
     */
    const val RETIRE_AFTER_DAYS = 365

    /** Shorter intervals are not spread ([spreadInterval]). */
    private const val SPREAD_FROM_DAYS = 3

    fun retrievability(card: ReviewCardEntity, now: Long, schedule: ReviewSchedule = ReviewSchedule.STANDARD): Double {
        val last = card.lastReviewAt ?: return 1.0
        if (card.stability <= 0) return 1.0
        return Fsrs.retrievability(card.stability, (now - last) / DAY_MS.toDouble(), schedule.weights)
    }

    /**
     * [card] after a [grade] at [now]. A [real] review (review screen) is logged by the caller,
     * counts towards [ReviewCardEntity.passedReviews] and unburies; evidence doesn't. An Again
     * [inSession] comes back in 10 minutes, though never later than this day's end (in the evening it would
     * leave the day's count and wait for tomorrow), otherwise tomorrow; any other grade comes after the
     * FSRS interval (at least a day), a little earlier or later with [spread] ([spreadInterval]).
     */
    fun grade(
        card: ReviewCardEntity,
        grade: Grade,
        now: Long,
        zone: ZoneId,
        real: Boolean,
        inSession: Boolean = false,
        startHour: Int = 0,
        spread: Boolean = false,
        schedule: ReviewSchedule = ReviewSchedule.STANDARD,
    ): ReviewCardEntity {
        val reviewed = card.stability > 0 && card.lastReviewAt != null
        val memory = if (reviewed) {
            // By the day, as cards are due: asked late last night and early this morning is a day apart.
            val apart = (now - card.lastReviewAt!!) / DAY_MS.toDouble()
            val sameDay = startOfDay(now, zone, 0, startHour) == startOfDay(card.lastReviewAt, zone, 0, startHour)
            Fsrs.next(
                Memory(card.stability, card.difficulty),
                grade,
                if (sameDay) apart.coerceAtMost(SAME_DAY) else apart.coerceAtLeast(1.0),
                schedule.weights,
            )
        } else {
            Fsrs.first(grade, schedule.weights)
        }
        val due = if (grade == Grade.AGAIN) {
            val tomorrow = startOfDay(now, zone, 1, startHour)
            if (inSession) minOf(now + AGAIN_DELAY_MS, tomorrow - 1) else tomorrow
        } else {
            val days = schedule.interval(memory.stability)
            startOfDay(now, zone, if (spread) spreadInterval(days, card.wordId, card.reps).coerceAtMost(schedule.longestDays) else days, startHour)
        }
        return card.copy(
            state = if (card.state == ReviewState.SUSPENDED) card.state else ReviewState.REVIEW,
            due = due,
            stability = memory.stability,
            difficulty = memory.difficulty,
            reps = card.reps + 1,
            lapses = card.lapses + if (grade == Grade.AGAIN && reviewed) 1 else 0,
            passedReviews = card.passedReviews + if (real && grade.passed) 1 else 0,
            reviewStability = if (!real) card.reviewStability else if (grade.passed) memory.stability else 0.0,
            lastGrade = grade.value,
            lastReviewAt = now,
            buriedUntil = if (real) null else card.buriedUntil,
        )
    }

    /**
     * [days] a little shorter or longer, as Anki does it, so that words learned together don't all come back on
     * the same day. The same card gets the same answer each time: the button tells the day before it is pressed.
     */
    fun spreadInterval(days: Int, wordId: Long, reps: Int): Int {
        if (days < SPREAD_FROM_DAYS) return days
        val room = 1 + 0.15 * (minOf(days, 7) - 2.5) + 0.1 * (minOf(days, 20) - 7).coerceAtLeast(0) + 0.05 * (days - 20).coerceAtLeast(0)
        val from = (days - room).roundToInt().coerceAtLeast(2)
        val to = (days + room).roundToInt()
        return from + Random(wordId * 1_000_003 + reps).nextInt(to - from + 1)
    }

    /**
     * Reading [card]'s word in a book without a lookup: the card after a Hard, or null if it
     * doesn't count. [readToday]: a read was already counted for the word on this local day.
     */
    fun onRead(card: ReviewCardEntity, scheduler: WordScheduler, now: Long, zone: ZoneId, readToday: Boolean, startHour: Int = 0, schedule: ReviewSchedule = ReviewSchedule.STANDARD): ReviewCardEntity? {
        if (!active(card, scheduler, now)) return null
        if (card.passedReviews < 1 || readToday) return null
        if (retrievability(card, now, schedule) > maxOf(DUE_ISH, schedule.retention)) return null
        return grade(card, Grade.HARD, now, zone, real = false, startHour = startHour, schedule = schedule)
    }

    /**
     * A lookup of [card]'s word: the card after an Again (due tomorrow), or null if it doesn't
     * count: not from the reader, not due-ish, added within a day, or already lapsed today.
     */
    fun onLookup(card: ReviewCardEntity, scheduler: WordScheduler, origin: LookupOrigin, now: Long, zone: ZoneId, startHour: Int = 0, schedule: ReviewSchedule = ReviewSchedule.STANDARD): ReviewCardEntity? {
        if (origin != LookupOrigin.READER || !active(card, scheduler, now)) return null
        if (now - card.addedAt <= DAY_MS) return null
        if (retrievability(card, now, schedule) > maxOf(DUE_ISH, schedule.retention)) return null
        if (lapsedToday(card, now, zone, startHour)) return null
        return grade(card, Grade.AGAIN, now, zone, real = false, startHour = startHour, schedule = schedule)
    }

    /** Whether a lookup already counted as a lapse today (the latest grading was an Again today). */
    fun lapsedToday(card: ReviewCardEntity, now: Long, zone: ZoneId, startHour: Int = 0): Boolean {
        val last = card.lastReviewAt ?: return false
        return card.lastGrade == Grade.AGAIN.value && localDay(last, zone, startHour) == localDay(now, zone, startHour)
    }

    /** In review, Honmani's own, and not buried: the only cards evidence reaches. */
    private fun active(card: ReviewCardEntity, scheduler: WordScheduler, now: Long) =
        card.state == ReviewState.REVIEW && scheduler == WordScheduler.HONMANI && !isBuried(card, now)

    /** How far [card] is towards known by memory, 0 to 1: its stability against [knownAfterDays]. */
    fun memory(card: ReviewCardEntity, knownAfterDays: Int = DEFAULT_KNOWN_AFTER_DAYS): Float =
        if (isKnownByMemory(card, knownAfterDays)) 1f else (card.stability / knownAfterDays).toFloat().coerceIn(0f, 0.99f)

    fun isBuried(card: ReviewCardEntity, now: Long) = (card.buriedUntil ?: 0L) > now

    /**
     * [card] of [word] is due before [cutoff] ([dueCutoff]): in review, Honmani's own, the word not
     * ignored, not buried at [now] and not retired. The same test as the review queue's SQL (`DUE`
     * in ReviewDao), for one card in memory.
     */
    fun isDue(card: ReviewCardEntity, word: WordEntity, cutoff: Long, now: Long, schedule: ReviewSchedule = ReviewSchedule.STANDARD): Boolean =
        card.wordId == word.id &&
            card.state == ReviewState.REVIEW &&
            word.scheduler == WordScheduler.HONMANI &&
            !word.ignored &&
            card.due < cutoff &&
            !isBuried(card, now) &&
            !schedule.retires(card)

    /** A grading took the card from [before] to [after] and so across the line to known by memory. */
    fun becameKnown(before: ReviewCardEntity, after: ReviewCardEntity, knownAfterDays: Int = DEFAULT_KNOWN_AFTER_DAYS): Boolean =
        !isKnownByMemory(before, knownAfterDays) && isKnownByMemory(after, knownAfterDays)

    /**
     * Counts as known by memory: in review, stable for [knownAfterDays] or more, the latest real
     * review passed at that stability already, and not failed since (the latest grading, even from
     * a lookup, passed). Reading can't get a card here, only keep it: it needs a real review at
     * [knownAfterDays] (or [ReviewRepository.setKnown]).
     */
    fun isKnownByMemory(card: ReviewCardEntity, knownAfterDays: Int = DEFAULT_KNOWN_AFTER_DAYS): Boolean =
        card.state == ReviewState.REVIEW &&
            card.stability >= knownAfterDays &&
            card.reviewStability >= knownAfterDays &&
            card.passedReviews >= 1 &&
            card.lastGrade != Grade.AGAIN.value

    /** The next local midnight after [now]. */
    fun buryUntil(now: Long, zone: ZoneId, startHour: Int = 0): Long = startOfDay(now, zone, 1, startHour)

    fun localDay(time: Long, zone: ZoneId, startHour: Int = 0): Long = DayClock.date(time, zone, startHour).toEpochDay()

    /** The start (midnight, or [startHour]) of the local day [plusDays] after the day of [time]. */
    fun startOfDay(time: Long, zone: ZoneId, plusDays: Int = 0, startHour: Int = 0): Long =
        DayClock.startOfDay(time, zone, startHour, plusDays)

    /** Due the same day or earlier than the end of the local day of [now]. */
    fun dueCutoff(now: Long, zone: ZoneId, startHour: Int = 0): Long = startOfDay(now, zone, 1, startHour)
}
