package app.honmani.reader.data.stats

import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReadingTrackerTest {
    private class FakeStore : ReadingStore {
        val seconds = HashMap<Pair<Long, String>, Long>()
        val characters = HashMap<Pair<Long, String>, Long>()
        val listen = HashMap<Pair<Long, String>, Long>()
        val positions = HashMap<Long, Long>()
        val read = ArrayList<Pair<Float, Float>>()

        override suspend fun add(ttuId: Long, day: String, seconds: Long, characters: Long, listenSeconds: Long) {
            val key = ttuId to day
            this.listen[key] = (this.listen[key] ?: 0) + listenSeconds
            this.seconds[key] = (this.seconds[key] ?: 0) + seconds
            this.characters[key] = (this.characters[key] ?: 0) + characters
        }

        override suspend fun position(ttuId: Long) = positions[ttuId]

        override suspend fun setPosition(ttuId: Long, characters: Long) {
            positions[ttuId] = characters
        }

        override suspend fun addRead(ttuId: Long, from: Float, to: Float) {
            read += from to to
        }
    }

    private val store = FakeStore()
    private var now = DAY_START

    private var startHour = 0

    private fun TestScope.tracker() =
        ReadingTracker(store, this, clock = { now }, zone = { ZoneOffset.UTC }, startHour = { startHour })

    private fun minutes(count: Int) {
        now += count * 60_000L
    }

    @Test
    fun settledWaitsForTheLastWrite() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setBook(7)
        tracker.setVisible(true)
        minutes(2)
        tracker.setVisible(false)

        tracker.settled()

        assertEquals(2 * 60L, store.seconds[7L to DAY])
    }

    @Test
    fun countsTimeOnlyWhileTheBookIsOnScreenAndTheAppInFront() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setBook(7)
        minutes(3) // still covered by the library
        tracker.setVisible(true)
        minutes(2)
        tracker.onActivity()
        minutes(1)
        tracker.setForeground(false)
        minutes(10) // in the background
        tracker.setForeground(true)
        minutes(1)
        tracker.setVisible(false)
        advanceUntilIdle()

        assertEquals(4 * 60L, store.seconds[7L to DAY])
    }

    @Test
    fun timeWithAudioPlayingIsAlsoCountedAsListening_andNeverAddsToTheTotal() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(1) // silent
        tracker.setAudioPlaying(true)
        minutes(2)
        tracker.onActivity()
        minutes(1)
        tracker.setAudioPlaying(false) // paused
        minutes(1)
        tracker.setBook(null)
        advanceUntilIdle()

        assertEquals(5 * 60L, store.seconds[7L to DAY])
        assertEquals(3 * 60L, store.listen[7L to DAY])
    }

    @Test
    fun audioPlayingWhileTheAppIsInTheBackgroundIsNotCounted() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        tracker.setAudioPlaying(true)
        minutes(1)
        tracker.setForeground(false)
        minutes(10)
        tracker.setForeground(true)
        minutes(1)
        tracker.setBook(null)
        advanceUntilIdle()

        assertEquals(2 * 60L, store.seconds[7L to DAY])
        assertEquals(2 * 60L, store.listen[7L to DAY])
    }

    @Test
    fun theListeningPartOfPartlyWrittenTimeNeverExceedsTheTime() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        now += 1_100
        tracker.setAudioPlaying(true) // 1.1 s silent
        now += 1_000
        tracker.setAudioPlaying(false) // 1 s with audio
        now += 1_000
        tracker.setBook(null) // flush: 3.1 s counted, 1.0 s with audio
        advanceUntilIdle()

        assertEquals(3L, store.seconds[7L to DAY])
        assertEquals(1L, store.listen[7L to DAY])
    }

    @Test
    fun timeCountsWhileALookupIsOpenByDefault() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(1)
        tracker.setLookupOpen(true)
        minutes(2)
        tracker.setLookupOpen(false)
        minutes(1)
        tracker.setBook(null)
        advanceUntilIdle()

        assertEquals(4 * 60L, store.seconds[7L to DAY])
    }

    @Test
    fun timePausesWhileALookupIsOpenIfChosen() = runTest {
        val tracker = tracker()
        tracker.setCountLookupTime(false)
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(1)
        tracker.setLookupOpen(true)
        minutes(2)
        tracker.onActivity() // a touch behind the panel doesn't restart it
        minutes(1)
        tracker.setLookupOpen(false)
        minutes(1)
        tracker.setBook(null)
        advanceUntilIdle()

        assertEquals(2 * 60L, store.seconds[7L to DAY])
    }

    @Test
    fun switchingTheSettingOnWhileALookupIsOpenResumesCounting() = runTest {
        val tracker = tracker()
        tracker.setCountLookupTime(false)
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        tracker.setLookupOpen(true)
        minutes(2)
        tracker.setCountLookupTime(true)
        minutes(1)
        tracker.setBook(null)
        advanceUntilIdle()

        assertEquals(60L, store.seconds[7L to DAY])
    }

    @Test
    fun aLongStretchWithoutActivityCountsFiveMinutes() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(30)
        tracker.onActivity()
        minutes(1)
        tracker.setBook(null)
        advanceUntilIdle()

        assertEquals(6 * 60L, store.seconds[7L to DAY])
    }

    @Test
    fun charactersCountUpToWhatTheReadingTimeAllows() = runTest {
        val tracker = tracker()
        store.positions[7] = 1_000
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(2)
        tracker.setVisible(false)
        tracker.onPositions(mapOf(7L to 1_800L))
        advanceUntilIdle()
        assertEquals(800L, store.characters[7L to DAY])
        assertEquals(1_800L, store.positions[7])

        // A jump far ahead after a minute: only the page left.
        tracker.setVisible(true)
        minutes(1)
        tracker.setVisible(false)
        tracker.onPositions(mapOf(7L to 50_000L))
        advanceUntilIdle()
        assertEquals(800L + 800L, store.characters[7L to DAY])

        // Going back counts nothing, and the position follows.
        tracker.onPositions(mapOf(7L to 10_000L))
        advanceUntilIdle()
        assertEquals(10_000L, store.positions[7])
        assertEquals(800L + 800L, store.characters[7L to DAY])
    }

    @Test
    fun firstPositionReportForUnknownBook_remembersPositionWithoutCountingCharacters() = runTest {
        val tracker = tracker()
        tracker.onPositions(mapOf(42L to 12_345L))
        advanceUntilIdle()
        assertEquals(12_345L, store.positions[42])
        assertEquals(null, store.characters[42L to DAY])
    }

    @Test
    fun unchangedPositionReport_keepsAccumulatedReadingTimeForNextTurn() = runTest {
        val tracker = tracker()
        store.positions[7] = 1_000
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(1)
        tracker.setVisible(false)
        // Book left without turning a page: report comes back at the same position.
        tracker.onPositions(mapOf(7L to 1_000L))
        advanceUntilIdle()
        assertEquals(0L, store.characters[7L to DAY])

        // Next turn still has the earlier minute of reading time available.
        tracker.onPositions(mapOf(7L to 1_800L))
        advanceUntilIdle()
        assertEquals(800L, store.characters[7L to DAY])
    }

    private fun seconds(count: Int) {
        now += count * 1_000L
    }

    @Test
    fun onlyPagesReadAddStretches() = runTest {
        // A book of 10,000 characters: the position is a tenth of the characters.
        val tracker = tracker()
        store.positions[7] = 1_000
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        seconds(30)
        tracker.onPage(7, 1_400, 0.14f)
        advanceUntilIdle()
        // Flicked past.
        seconds(2)
        tracker.onPage(7, 1_800, 0.18f)
        advanceUntilIdle()
        // A jump through the table of contents after ten seconds: what ten seconds allow.
        seconds(10)
        tracker.onPage(7, 6_000, 0.6f)
        advanceUntilIdle()
        // Back, then a page read without the position's share (nothing to place it with).
        tracker.onPage(7, 2_000, 0.2f)
        advanceUntilIdle()
        seconds(30)
        tracker.onPage(7, 2_400)
        advanceUntilIdle()

        val expected = listOf(0.1f to 0.14f, 0.18f to 0.18f + 10 * ReadingTracker.MAX_CHARACTERS_PER_SECOND / 10_000f)
        assertEquals(expected.size, store.read.size)
        for ((want, got) in expected.zip(store.read)) {
            assertEquals(want.first, got.first, 0.0001f)
            assertEquals(want.second, got.second, 0.0001f)
        }
    }

    @Test
    fun aJumpThroughTheContentsCountsAtMostThePageLeft_howeverLongItWasOnScreen() = runTest {
        val tracker = tracker()
        store.positions[7] = 0
        tracker.setBook(7)
        tracker.setVisible(true)
        tracker.setForeground(true)
        // Four pages of about 300 characters.
        for (page in 1L..4) {
            seconds(60)
            tracker.onPage(7, page * 300)
            advanceUntilIdle()
        }
        assertEquals(1_200L, store.characters[7L to DAY] ?: 0L)

        // Two minutes with a few lookups, then a chapter further on.
        seconds(120)
        tracker.onPage(7, 4_800)
        advanceUntilIdle()

        assertEquals(1_500L, store.characters[7L to DAY] ?: 0L)
        assertEquals(4_800L, store.positions[7])
        // Reading goes on from there.
        seconds(60)
        tracker.onPage(7, 5_100)
        advanceUntilIdle()
        assertEquals(1_800L, store.characters[7L to DAY] ?: 0L)
    }

    @Test
    fun aShortJumpWithTheSliderCountsNothing_andReadingGoesOnFromThere() = runTest {
        val tracker = tracker()
        store.positions[7] = 3_200
        tracker.setBook(7)
        tracker.setVisible(true)
        tracker.setForeground(true)
        seconds(120)
        tracker.onJump(7, 4_300)
        tracker.onPage(7, 4_192)
        advanceUntilIdle()
        assertEquals(0L, store.characters[7L to DAY] ?: 0L)
        assertEquals(4_192L, store.positions[7])

        seconds(60)
        tracker.onPage(7, 4_392)
        advanceUntilIdle()
        assertEquals(200L, store.characters[7L to DAY] ?: 0L)
    }

    @Test
    fun aJumpRightAfterOpeningCountsNothing() = runTest {
        val tracker = tracker()
        store.positions[7] = 0
        tracker.setBook(7)
        tracker.setVisible(true)
        tracker.setForeground(true)
        seconds(200)
        tracker.onPage(7, 5_000)
        advanceUntilIdle()

        assertEquals(0L, store.characters[7L to DAY] ?: 0L)
    }

    @Test
    fun timeGoesToThePageItWasSpentOnWhenTurnsCome_beforeTheWritesRun() = runTest {
        val tracker = tracker()
        store.positions[7] = 1_000
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        // Flicked past after a second, then a page read for forty: no advance in between.
        seconds(1)
        tracker.onPage(7, 1_400)
        seconds(40)
        tracker.onPage(7, 1_700)
        advanceUntilIdle()

        assertEquals(300L, store.characters[7L to DAY])
        assertEquals(1_700L, store.positions[7])
    }

    @Test
    fun pagesCountWhenTheyWereOnScreenLongEnough() = runTest {
        val tracker = tracker()
        store.positions[7] = 1_000
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        seconds(40)
        tracker.onPage(7, 1_300)
        advanceUntilIdle()
        assertEquals(300L, store.characters[7L to DAY])

        // Flicked past in two seconds each: not read, but the position follows.
        seconds(2)
        tracker.onPage(7, 1_600)
        seconds(2)
        tracker.onPage(7, 1_900)
        advanceUntilIdle()
        assertEquals(300L, store.characters[7L to DAY])
        assertEquals(1_900L, store.positions[7])

        // A page turn within one long paragraph keeps the position; the time adds up.
        seconds(20)
        tracker.onPage(7, 1_900)
        seconds(20)
        tracker.onPage(7, 2_500)
        advanceUntilIdle()
        assertEquals(900L, store.characters[7L to DAY])

        // A jump far ahead: only what the time on the page allows.
        seconds(10)
        tracker.onPage(7, 90_000)
        advanceUntilIdle()
        assertEquals(900L + 10 * ReadingTracker.MAX_CHARACTERS_PER_SECOND, store.characters[7L to DAY])

        // The library's report of the same position adds nothing.
        tracker.onPositions(mapOf(7L to 90_000L))
        advanceUntilIdle()
        assertEquals(900L + 10 * ReadingTracker.MAX_CHARACTERS_PER_SECOND, store.characters[7L to DAY])
    }

    @Test
    fun shortPageTurnsInOneParagraphAddUpOnTheSameDay() = runTest {
        val tracker = tracker()
        store.positions[7] = 1_000
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        // Three turns of three seconds each inside one paragraph, then the position moves:
        // nine seconds together, past the minimum, though each turn alone is under it.
        repeat(3) {
            seconds(3)
            tracker.onPage(7, 1_000)
            advanceUntilIdle()
        }
        seconds(3)
        tracker.onPage(7, 1_200)
        advanceUntilIdle()
        assertEquals(200L, store.characters[7L to DAY])
    }

    @Test
    fun aPageTurnWithoutAStoredPositionCountsNothingAndStoresIt() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        seconds(60)
        tracker.onPage(7, 40_000, progress = 0.4f)
        advanceUntilIdle()

        assertEquals(null, store.characters[7L to DAY])
        assertEquals(0, store.read.size)
        assertEquals(40_000L, store.positions[7])

        // The next page is measured from there.
        seconds(20)
        tracker.onPage(7, 40_300)
        advanceUntilIdle()
        assertEquals(300L, store.characters[7L to DAY])
    }

    @Test
    fun aNewBookStartsAtTheBeginning() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(9)
        minutes(5)
        tracker.setVisible(false)
        tracker.onPositions(mapOf(9L to 2_000L))
        advanceUntilIdle()

        assertEquals(2_000L, store.characters[9L to DAY])
    }

    @Test
    fun theFirstPagesOfANewBookCount() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(9)
        minutes(1)
        tracker.onPage(9, 225)
        advanceUntilIdle()
        minutes(1)
        tracker.onPage(9, 430)
        advanceUntilIdle()
        assertEquals(430L, store.characters[9L to DAY])
    }

    @Test
    fun aJumpInANewBook_isNotReading() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(9)
        minutes(1)
        tracker.setVisible(false)
        tracker.onPositions(mapOf(9L to 40_000L))
        advanceUntilIdle()

        assertEquals(0L, store.characters[9L to DAY] ?: 0L)
        assertEquals(40_000L, store.positions[9])
    }

    @Test
    fun timeIsWrittenEveryMinuteWhileReading() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(2)
        tracker.onActivity()
        advanceUntilIdle()

        assertEquals(2 * 60L, store.seconds[7L to DAY])
    }

    @Test
    fun partsOfASecondAddUpAcrossWrites() = runTest {
        val tracker = tracker()
        tracker.setForeground(true)
        tracker.setBook(7)
        // Ten short looks at the book, 1.5 s each, every one written when the reader is covered.
        repeat(10) {
            tracker.setVisible(true)
            now += 1_500
            tracker.setVisible(false)
        }
        advanceUntilIdle()

        assertEquals(15L, store.seconds[7L to DAY])
    }

    @Test
    fun aStretchAcrossMidnightIsSplitBetweenTheTwoDays_timeAndCharacters() = runTest {
        val tracker = tracker()
        store.positions[7] = 1_000
        now = DAY_START + 16 * 60 * 60_000L - 60_000L // 23:59
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        now += 4 * 60_000L // 00:03: one minute before midnight, three after
        tracker.onPage(7, 2_000, null)
        tracker.setVisible(false)
        advanceUntilIdle()

        assertEquals(60L, store.seconds[7L to DAY])
        assertEquals(180L, store.seconds[7L to NEXT_DAY])
        assertEquals(250L, store.characters[7L to DAY])
        assertEquals(750L, store.characters[7L to NEXT_DAY])
    }

    @Test
    fun aPageTurnAfterMidnightPutsCharactersOnTheDayTheTimeWasCountedOn() = runTest {
        val tracker = tracker()
        store.positions[7] = 1_000
        now = DAY_START + 15 * 60 * 60_000L + 50 * 60_000L // 23:50
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        now += 20 * 60_000L // 00:10: the idle cap counted only 23:50 to 23:55
        tracker.onPage(7, 1_500, null)
        tracker.setVisible(false)
        advanceUntilIdle()

        assertEquals(ReadingTracker.IDLE_MS / 1_000, store.seconds[7L to DAY])
        assertEquals(500L, store.characters[7L to DAY])
        assertEquals(null, store.characters[7L to NEXT_DAY])
    }

    @Test
    fun withADayStartOf4_readingAt0200CountsForThePreviousDay() = runTest {
        startHour = 4
        val tracker = tracker()
        store.positions[7] = 1_000
        now = DAY_START - 6 * 60 * 60_000L // 02:00 on the 17th
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(3)
        tracker.onPage(7, 1_500, null)
        tracker.setVisible(false)
        advanceUntilIdle()

        assertEquals(180L, store.seconds[7L to PREVIOUS_DAY])
        assertEquals(500L, store.characters[7L to PREVIOUS_DAY])
        assertEquals(null, store.seconds[7L to DAY])
    }

    @Test
    fun withADayStartOf4_aStretchIsSplitAt0400NotAtMidnight() = runTest {
        startHour = 4
        val tracker = tracker()
        now = DAY_START - 4 * 60 * 60_000L - 60_000L // 03:59 on the 17th
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        now += 4 * 60_000L // 04:03
        tracker.setVisible(false)
        advanceUntilIdle()

        assertEquals(60L, store.seconds[7L to PREVIOUS_DAY])
        assertEquals(180L, store.seconds[7L to DAY])
    }

    @Test
    fun withTheDefaultDayStart_readingAt0200CountsForTheCalendarDay() = runTest {
        val tracker = tracker()
        now = DAY_START - 6 * 60 * 60_000L // 02:00 on the 17th
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)
        minutes(3)
        tracker.setVisible(false)
        advanceUntilIdle()

        assertEquals(180L, store.seconds[7L to DAY])
    }

    @Test
    fun sessionSnapshotTracksActiveTimeCharactersSpeedAndResetsAfterGapOrBookSwitch() = runTest {
        val tracker = tracker()
        store.positions[7] = 1_000
        store.positions[8] = 500
        tracker.setForeground(true)
        tracker.setVisible(true)
        tracker.setBook(7)

        seconds(90)
        tracker.onPage(7, 1_450)
        advanceUntilIdle()
        seconds(30)

        val live = tracker.sessionSnapshot(7)
        assertEquals(120L, live.seconds)
        assertEquals(450L, live.characters)
        assertEquals("too little for a speed, as in Statistics", null, live.charactersPerHour)
        assertEquals(2_700L, live.copy(seconds = 600).charactersPerHour)

        // Switching to another book starts a fresh session for that book.
        tracker.setBook(8)
        seconds(45)
        val other = tracker.sessionSnapshot(8)
        assertEquals(45L, other.seconds)
        assertEquals(0L, other.characters)
        assertEquals(null, other.charactersPerHour)

        // Pausing for 30+ minutes resets the session.
        tracker.setVisible(false)
        minutes(31)
        val afterGap = tracker.sessionSnapshot(8)
        assertEquals(0L, afterGap.seconds)
        assertEquals(0L, afterGap.characters)
    }

    private companion object {
        const val PREVIOUS_DAY = "2026-10-16"

        /** 2026-10-17 08:00 UTC. */
        const val DAY_START = 1_792_224_000_000L
        const val DAY = "2026-10-17"
        const val NEXT_DAY = "2026-10-18"
    }
}
