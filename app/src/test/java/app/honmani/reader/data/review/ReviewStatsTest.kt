package app.honmani.reader.data.review

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReviewStatsTest {
    private val zone = ZoneId.of("UTC")
    private val day = ReviewRules.DAY_MS
    private val now = 20_000 * day + 12 * 3_600_000L
    private val dayStart = 20_000 * day
    private var nextId = 1L

    private fun log(at: Long, grade: Grade = Grade.GOOD, elapsed: Double = 1.0, word: Long = 1) =
        ReviewLogEntity(id = nextId++, wordId = word, at = at, grade = grade.value, elapsedDays = elapsed)

    @Test
    fun timeIsTheGapBetweenAnswersWithPausesAndTheFirstCountingAFixedShare() {
        val logs = listOf(
            log(dayStart - day), // yesterday: not today's time, but today's first review is not close to it
            log(dayStart + 3_600_000),
            log(dayStart + 3_600_000 + 5_000),
            log(dayStart + 3_600_000 + 25_000),
            log(dayStart + 3_600_000 + 25_000 + 600_000), // a long pause: a new sitting
            log(dayStart + 3_600_000 + 25_000 + 600_000 + 40_000),
        )

        val time = ReviewStats.timeSpent(logs, dayStart)

        assertEquals(ReviewStats.FIRST_MS + 5_000 + 20_000 + ReviewStats.FIRST_MS + 40_000, time)
    }

    @Test
    fun noReviewsTodayTakeNoTime() {
        assertEquals(0L, ReviewStats.timeSpent(listOf(log(dayStart - 5_000)), dayStart))
        assertEquals(0L, ReviewStats.timeSpent(emptyList(), dayStart))
    }

    @Test
    fun retentionIsTheShareOfPassedReviewsOfKnownCardsInTheLast30Days() {
        val from = now - 30 * day
        val logs = listOf(
            log(now - 40 * day, Grade.AGAIN), // too old
            log(now - 20 * day, Grade.GOOD, elapsed = 0.0), // the first grading is learning, not remembering
            log(now - 10 * day, Grade.GOOD),
            log(now - 9 * day, Grade.GOOD),
            log(now - 8 * day, Grade.AGAIN),
            log(now - 7 * day, Grade.HARD),
        )

        val (retention, count) = ReviewStats.retention(logs, from, zone)!!

        assertEquals(0.75, retention, 1e-9)
        assertEquals(4, count)
    }

    @Test
    fun retentionLeavesOutRepeatsOnTheSameDayButCountsTheNextDayUnder24Hours() {
        val logs = listOf(
            log(dayStart + 3_600_000, Grade.AGAIN, elapsed = 3.0), // a real review
            log(dayStart + 3_600_000 + 600_000, Grade.GOOD, elapsed = 600_000.0 / day), // a learning step
            log(dayStart + 2 * 3_600_000, Grade.GOOD, elapsed = 0.5), // last reviewed yesterday evening
        )

        val (retention, count) = ReviewStats.retention(logs, now - 30 * day, zone)!!

        assertEquals(0.5, retention, 1e-9)
        assertEquals(2, count)
    }

    @Test
    fun retentionIsNullWithoutReviewsOfKnownCards() {
        assertNull(ReviewStats.retention(listOf(log(now - day, elapsed = 0.0)), now - 30 * day, zone))
        assertNull(ReviewStats.retention(emptyList(), 0, zone))
    }

    @Test
    fun summaryCountsTodaysReviewsAndHidesWhenThereIsNothing() {
        val logs = listOf(log(dayStart - 1_000), log(dayStart + 10_000), log(dayStart + 20_000, Grade.AGAIN, word = 2), log(dayStart + 20_000, elapsed = 0.0, word = 2))

        val summary = ReviewStats.summary(logs, cardsInReview = 7, anyCard = true, newToday = 1, now = now, zone = zone)

        assertEquals("a word forgotten and asked again is one", 2, summary.today)
        assertEquals(1, summary.newToday)
        assertEquals(7, summary.inReview)
        // The first of today follows an answer 11 s before midnight: that gap counts.
        assertEquals(11_000L + 10_000, summary.todayMillis)
        assertEquals(2.0 / 3, summary.retention!!, 1e-9)
        assertTrue(summary.any)
        assertFalse(ReviewStats.summary(emptyList(), 0, false, 0, now, zone).any)
    }

    @Test
    fun aSessionsTimeCountsFromItsStartAndCapsPauses() {
        val start = 1_000_000L
        // 8 s to the first answer, 12 s to the next, then a 5-minute pause that counts as one card's share.
        val answers = listOf(start + 8_000, start + 300_000 + 20_000, start + 20_000)
        assertEquals(8_000L + 12_000 + ReviewStats.FIRST_MS, ReviewStats.sessionTime(start, answers))
        assertEquals(0L, ReviewStats.sessionTime(start, emptyList()))
        // An answer before the start (a clock change) counts the fixed share, never a negative time.
        assertEquals(ReviewStats.FIRST_MS, ReviewStats.sessionTime(start, listOf(start - 5_000)))
    }

    @Test
    fun aPaceNeedsSomeReviews() {
        val few = (0 until ReviewStats.PACE_MIN_REVIEWS - 1).map { log(dayStart + it * 6_000L) }
        assertNull(ReviewStats.summary(few, 1, true, 0, now, zone).millisPerCard)
        // Ten seconds for the first, six for each of the nineteen after it.
        val enough = few + log(dayStart + few.size * 6_000L)
        assertEquals((10_000L + 19 * 6_000L) / 20, ReviewStats.summary(enough, 1, true, 0, now, zone).millisPerCard)
    }

    @Test
    fun theForecastPutsOverdueCardsOnTodayAndLeavesOutLaterOnes() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        val now = java.time.LocalDateTime.of(2026, 5, 1, 12, 0).atZone(zone).toInstant().toEpochMilli()
        val day = ReviewRules.DAY_MS
        val due = listOf(now - 9 * day, now, now + day, now + day, now + 6 * day, now + 7 * day)
        assertEquals(listOf(2, 2, 0, 0, 0, 0, 1), ReviewStats.forecast(due, now, zone))
    }

    @Test
    fun theOutlookSortsWordsByHowLongTheyLast() {
        fun card(id: Long, days: Double, state: ReviewState = ReviewState.REVIEW) = ReviewCardEntity(wordId = id, state = state, due = 0, stability = days, addedAt = 0)
        val now = 1_700_000_000_000
        val outlook = ReviewStats.outlook(
            listOf(card(1, 1.0), card(2, 6.9), card(3, 7.0), card(4, 21.0), card(5, 90.0), card(6, 50.0, ReviewState.SUSPENDED), card(7, 0.0, ReviewState.NEW)),
            due = listOf(now, now + 13 * ReviewRules.DAY_MS, now + 20 * ReviewRules.DAY_MS), now = now, zone = ZoneId.of("UTC"),
        )
        assertEquals(listOf(2, 1, 2, 5), listOf(outlook.fresh, outlook.settling, outlook.firm, outlook.words))
        assertEquals(ReviewStats.OUTLOOK_DAYS, outlook.perDay.size)
        assertEquals(listOf(1, 1), listOf(outlook.perDay.first(), outlook.perDay.last()))
    }

    @Test
    fun newWordsOfTodayCountInTheForecast() {
        assertEquals(listOf(5, 0, 2), listOf(1, 0, 2).withNewToday(4))
        assertEquals(emptyList<Int>(), emptyList<Int>().withNewToday(4))
    }

    @Test
    fun whatIsRememberedIsToldApartByHowLongAgoItWasAsked() {
        val logs = listOf(
            log(dayStart, elapsed = 3.0), log(dayStart + 1, Grade.AGAIN, elapsed = 20.0),
            log(dayStart + 2, elapsed = 21.0), log(dayStart + 3, elapsed = 60.0),
        )
        val summary = ReviewStats.summary(logs, 4, true, 0, now, zone)
        assertEquals(0.5 to 2, summary.retentionYoung)
        assertEquals(1.0 to 2, summary.retentionFirm)
        assertNull(ReviewStats.summary(logs.take(2), 4, true, 0, now, zone).retentionFirm)
    }
}
