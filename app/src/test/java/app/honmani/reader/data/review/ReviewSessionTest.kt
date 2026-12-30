package app.honmani.reader.data.review

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordStatus
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ReviewSessionTest {
    @get:org.junit.Rule
    val fixedUpdateClock = app.honmani.reader.data.merge.FixedUpdateClock()

    private val zone = ZoneId.of("Europe/Berlin")
    private val day = ReviewRules.DAY_MS
    private var now = LocalDateTime.of(2026, 5, 1, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private lateinit var database: HonmaniDatabase
    private lateinit var reviews: ReviewRepository
    private lateinit var words: WordRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            HonmaniDatabase::class.java,
        ).allowMainThreadQueries().build()
        reviews = ReviewRepository(database, now = { now }, zone = { zone })
        words = WordRepository(database, now = { now })
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** Higher [rank] is learned first. */
    private suspend fun word(expression: String, rank: Double = 1.0, sentence: String = ""): Long =
        database.wordDao().insert(
            WordEntity(
                expression = expression, reading = "よみ", gloss = "g", lookupCount = 1, firstLookedUpAt = now,
                lastLookedUpAt = now, rankKey = rank, lastSentence = sentence, lastSurfaceStart = 0, lastSurfaceEnd = 0,
            ),
        )

    /** A word reviewed once, a month ago: due today. */
    private suspend fun dueWord(expression: String): Long {
        val id = word(expression)
        reviews.introduce(id)
        reviews.record(id, Grade.GOOD)
        now += 40 * day
        return id
    }

    private suspend fun session(newPerDay: Int = 10) = ReviewSession(reviews, words, newPerDay).also { it.start() }

    @Test
    fun theDailyLimitCutsTheDueCardsAndAChipBypassesIt() = runTest {
        val first = dueWord("一")
        val second = dueWord("二")
        dueWord("三")
        val limited = ReviewSession(reviews, words, newPerDay = 10, reviewsPerDay = 2).also { it.start() }
        assertEquals(2, limited.remaining)
        assertEquals(first, limited.current?.word?.id)
        assertTrue(limited.answer(Grade.GOOD))
        assertEquals(second, limited.current?.word?.id)
        // A later session the same day: the one answered already counts against the limit.
        val again = ReviewSession(reviews, words, newPerDay = 10, reviewsPerDay = 2).also { it.start() }
        assertEquals(listOf(second), listOf(again.current?.word?.id))
        assertEquals(1, again.remaining)
        // A chip is a choice of words: all three are asked (the answered one is no longer due).
        val chip = ReviewSession(reviews, words, newPerDay = 0, reviewsPerDay = 1).also { it.start(ReviewFilter { true }) }
        assertEquals(2, chip.remaining)
    }

    @Test
    fun aChipTakesOnlyItsWordsAndReviewsTheRestEarly() = runTest {
        val due = dueWord("旧")
        dueWord("外")
        val early = word("早")
        reviews.introduce(early)
        reviews.record(early, Grade.GOOD)
        word("他", rank = 9.0)
        val fresh = word("新")
        val book = setOf("旧", "新", "早")
        val filter = ReviewFilter(score = { if (it == "新") 1.0 else 0.0 }) { it.expression in book }
        val session = ReviewSession(reviews, words, newPerDay = 10).also { it.start(filter) }
        val order = ArrayList<Long>()
        while (session.current != null) {
            order += session.current!!.word.id
            session.bury()
        }
        assertEquals(listOf(due, fresh, early), order)
    }

    @Test
    fun theStarredChipTakesStarredWords() = runTest {
        word("他", rank = 9.0)
        val starred = word("星")
        words.setStarred(starred, true)
        val session = ReviewSession(reviews, words, newPerDay = 10).also { it.start(ReviewFilter { it.starred }) }
        assertEquals(1, session.remaining)
        assertEquals(starred, session.current!!.word.id)
    }

    @Test
    fun dueCardsComeBeforeNewOnes() = runTest {
        val fresh = word("新", rank = 9.0)
        val due = dueWord("旧")
        val session = session()
        assertEquals(2, session.remaining)
        assertEquals(due, session.current!!.word.id)
        session.answer(Grade.GOOD)
        assertEquals(fresh, session.current!!.word.id)
        assertTrue(session.current!!.card.state == ReviewState.NEW)
    }

    @Test
    fun reviewsOnlyHoldsTheDueCardsAndNoNewOnes() = runTest {
        word("新", rank = 9.0)
        val due = dueWord("旧")
        val session = ReviewSession(reviews, words, newPerDay = 10).also { it.start(withNew = false) }
        assertEquals(1, session.remaining)
        assertEquals(due, session.current!!.word.id)
        session.answer(Grade.GOOD)
        assertEquals(null, session.current)
        // The new word was not introduced either: a normal session still finds it.
        assertEquals(1, session(newPerDay = 10).remaining)
    }

    /** The widget's count ([ReviewRepository.sessionSize]) is what the review screen opens with. */
    @Test
    fun sessionSizeMatchesTheSessionsQueue() = runTest {
        dueWord("一")
        dueWord("二")
        dueWord("三")
        repeat(4) { word("語$it", rank = it.toDouble()) }
        reviews.introduce(word("入"))
        suspend fun check(perDay: Int, newPerDay: Int, withNew: Boolean) {
            val expected = reviews.sessionSize(perDay, newPerDay, withNew)
            val session = ReviewSession(reviews, words, newPerDay, reviewsPerDay = perDay).also { it.start(withNew = withNew) }
            assertEquals("perDay=$perDay newPerDay=$newPerDay withNew=$withNew", expected, session.remaining)
        }
        check(ReviewLimit.NO_LIMIT, 10, true)
        check(ReviewLimit.NO_LIMIT, 3, true)
        check(2, 3, true)
        check(ReviewLimit.NO_LIMIT, 10, false)
        assertEquals(3, reviews.sessionSize(ReviewLimit.NO_LIMIT, 0, true))
        // After answering some cards today, both count what is left.
        val session = ReviewSession(reviews, words, 2, reviewsPerDay = 2).also { it.start() }
        while (session.current != null) session.answer(Grade.GOOD)
        check(2, 2, true)
        check(3, 4, true)
    }

    @Test
    fun newCardsStopAtTheDailyLimitAcrossSessions() = runTest {
        repeat(5) { word("語$it", rank = it.toDouble()) }
        val first = session(newPerDay = 2)
        assertEquals(2, first.remaining)
        first.answer(Grade.GOOD)
        first.answer(Grade.GOOD)
        assertNull(first.current)
        // Both new words were reviewed today: a second session adds none.
        val second = session(newPerDay = 2)
        assertEquals(0, second.remaining)
        // A bigger limit later the same day lets more in.
        assertEquals(1, session(newPerDay = 3).remaining)
        assertEquals(0, session(newPerDay = 0).remaining)
    }

    @Test
    fun newWordsComeBestRankedFirst() = runTest {
        val low = word("低", rank = 1.0)
        val high = word("高", rank = 5.0)
        val session = session(newPerDay = 5)
        val order = listOf(session.current!!.word.id)
        session.answer(Grade.GOOD)
        assertEquals(listOf(high, low), order + session.current!!.word.id)
    }

    @Test
    fun forgottenCardsComeBackAtTheEnd() = runTest {
        val a = dueWord("一")
        val b = dueWord("二")
        val session = session()
        val first = session.current!!.word.id
        session.answer(Grade.AGAIN)
        assertEquals(2, session.remaining)
        val second = session.current!!.word.id
        assertFalse(second == first)
        session.answer(Grade.GOOD)
        assertEquals(first, session.current!!.word.id)
        assertEquals(setOf(a, b), setOf(first, second))
        assertEquals(1, session.forgotten)
        // Forgotten twice, it is still one word to look at again.
        session.answer(Grade.AGAIN)
        assertEquals(listOf(first), session.missed.map { it.id })
        session.undo()
        assertEquals(1, session.remembered)
    }

    @Test
    fun aForgottenCardComesBackAFewCardsLater() = runTest {
        repeat(ReviewSession.RETRY_AFTER + 4) { dueWord("語$it") }
        val session = session()
        val forgotten = session.current!!.word.id
        val size = session.remaining
        session.answer(Grade.AGAIN)
        assertEquals(size, session.remaining)
        repeat(ReviewSession.RETRY_AFTER) {
            assertFalse(session.current!!.word.id == forgotten)
            session.answer(Grade.GOOD)
        }
        assertEquals(forgotten, session.current!!.word.id)
        // Undone back to the start, it is asked once, not twice.
        while (session.canUndo) session.undo()
        assertEquals(forgotten, session.current!!.word.id)
        assertEquals(size, session.remaining)
    }

    @Test
    fun aNewWordIsAskedTwice_andOnlyTheSecondAnswerCounts() = runTest {
        repeat(4) { word("字$it") }
        val session = ReviewSession(reviews, words, newPerDay = 10, newTwice = true).also { it.start() }
        val asked = session.current!!.word.id
        assertTrue(session.asksAgain)
        assertEquals(4 to 4, session.remaining to session.remainingNew)
        session.answer(Grade.GOOD)
        assertEquals(4, session.remaining)
        // Whoever leaves now finds it new again.
        assertEquals(ReviewState.NEW, reviews.card(asked)!!.state)
        assertEquals(0, reviews.reviewsToday())
        repeat(3) { session.answer(Grade.GOOD) }
        assertEquals(asked, session.current!!.word.id)
        assertFalse(session.asksAgain)
        session.answer(Grade.GOOD)
        assertEquals(1, reviews.card(asked)!!.reps)
        assertEquals(3, session.remaining)
        // Undone back to the start, each is asked twice again.
        while (session.canUndo) session.undo()
        assertEquals(asked, session.current!!.word.id)
        assertTrue(session.asksAgain)
        assertEquals(4, session.remaining)
    }

    @Test
    fun aNewWordsFirstPassAndUndoOutliveLeavingTheSession() = runTest {
        repeat(4) { word("字$it") }
        fun session() = ReviewSession(reviews, words, newPerDay = 10, newTwice = true)
        val left = session().also { it.start() }
        val passed = left.current!!.word.id
        left.answer(Grade.GOOD)
        assertEquals(4 to 3, left.remaining to left.remainingNew)
        assertEquals(1, left.remainingAgain)
        val next = session().also { it.start(); it.follow(left) }
        assertEquals(4 to 3, next.remaining to next.remainingNew)
        assertEquals(0, next.done)
        while (next.current!!.word.id != passed) next.answer(Grade.AGAIN)
        assertFalse(next.asksAgain)
        next.answer(Grade.GOOD)
        assertEquals(1, reviews.card(passed)!!.reps)
        // Back through this session and into the one before.
        while (next.canUndo) assertTrue(next.undo())
        assertEquals(passed, next.current!!.word.id)
        assertTrue(next.asksAgain)
        assertEquals(4 to 4, next.remaining to next.remainingNew)
        assertEquals(0, reviews.reviewsToday())
        // The next day it is a new word like any other.
        next.answer(Grade.GOOD)
        now += day
        assertTrue(session().also { it.start() }.asksAgain)
    }

    @Test
    fun whatWasJustAnsweredIsNotTheFirstAfterComingBack() = runTest {
        repeat(9) { word("字$it") }
        fun session() = ReviewSession(reviews, words, newPerDay = 20, now = { now }, newTwice = true)
        val left = session().also { it.start() }
        val passed = left.current!!.word.id
        left.answer(Grade.GOOD)
        val forgotten = left.current!!.word.id
        left.answer(Grade.AGAIN)
        now += 10_000
        val next = session().also { it.start(); it.follow(left, goOn = true) }
        val order = buildList {
            while (next.current != null) {
                add(next.current!!.word.id)
                next.bury()
            }
        }
        assertEquals(9, order.size)
        assertEquals(setOf(6, 7), setOf(order.indexOf(passed), order.indexOf(forgotten)))
    }

    @Test
    fun wordsOfOneSentenceAreKeptApart() {
        fun card(id: Long, sentence: String) = CardWithWord(
            ReviewCardEntity(wordId = id, due = 0, addedAt = 0),
            WordEntity(
                id = id, expression = "字$id", reading = "", gloss = "", lookupCount = 1, firstLookedUpAt = 0,
                lastLookedUpAt = 0, rankKey = 1.0, lastSentence = sentence, lastSurfaceStart = 0, lastSurfaceEnd = 0,
            ),
        )
        fun order(vararg sentences: String) = ReviewSession.sentencesApart(sentences.mapIndexed { i, s -> card(i.toLong(), s) }).map { it.word.id }
        assertEquals(listOf(0L, 2L, 3L, 4L, 1L), order("a", "a", "b", "c", "d"))
        assertEquals("no other left", listOf(0L, 2L, 1L), order("a", "a", "b"))
        assertEquals("without a sentence nothing is given away", listOf(0L, 1L, 2L), order("", "", ""))
    }

    @Test
    fun aWordOfTheSentenceJustReadWaitsForAnother() = runTest {
        listOf("s", "x", "y", "s").forEachIndexed { i, sentence -> word("字$i", rank = i.toDouble(), sentence = sentence) }
        val session = ReviewSession(reviews, words, newPerDay = 10).also { it.start() }
        fun sentence() = session.current!!.word.lastSentence
        assertEquals("s", sentence())
        session.answer(Grade.AGAIN)
        session.answer(Grade.GOOD)
        session.answer(Grade.AGAIN)
        assertEquals("s", sentence())
        session.answer(Grade.GOOD)
        // The forgotten word of that very sentence would be next; the other forgotten one goes first.
        assertNotEquals("s", sentence())
        session.answer(Grade.GOOD)
        assertEquals("s", sentence())
        assertEquals(1, session.remaining)
    }

    @Test
    fun aWordForgottenInAnEarlierSessionOfTheDayIsToRepeat() = runTest {
        repeat(3) { word("字$it") }
        val left = ReviewSession(reviews, words, newPerDay = 10).also { it.start() }
        left.answer(Grade.AGAIN)
        val next = ReviewSession(reviews, words, newPerDay = 10).also { it.start() }
        assertEquals(1, next.remainingAgain)
        assertEquals(2, next.remainingNew)
        assertEquals(3, next.remaining)
    }

    @Test
    fun theRestOfASessionLeftHalfwayGoesOnWithItsCounts() = runTest {
        repeat(5) { word("字$it") }
        fun session() = ReviewSession(reviews, words, newPerDay = 10, newTwice = true)
        val left = session().also { it.start() }
        val forgotten = left.current!!.word.id
        left.answer(Grade.AGAIN)
        left.answer(Grade.GOOD)
        val next = session().also { it.start(); it.follow(left, goOn = true) }
        assertEquals(2, next.done)
        assertEquals(1, next.forgotten)
        assertEquals("the forgotten one and the one passed once", 2, next.remainingAgain)
        assertEquals(listOf(forgotten), next.missed.map { it.id })
        while (next.current != null) next.answer(Grade.GOOD)
        assertEquals(5, next.remembered)
        assertEquals(5, next.wordsAnswered)
        while (next.canUndo) assertTrue(next.undo())
        assertEquals(0, next.done)
    }

    @Test
    fun aFirstPassIsNotTakenBackOnceItsWordIsLeftOutOfTheReviews() = runTest {
        repeat(4) { word("字$it") }
        fun session() = ReviewSession(reviews, words, newPerDay = 10, newTwice = true)
        val left = session().also { it.start() }
        val passed = left.current!!.word.id
        left.answer(Grade.GOOD)
        assertTrue(session().also { it.start(); it.follow(left) }.canUndo)
        words.setIgnored(passed, true)
        assertFalse(session().also { it.start(); it.follow(left) }.canUndo)
    }

    @Test
    fun undoStopsAtACardThatWasChangedSince() = runTest {
        val id = dueWord("猫")
        dueWord("犬")
        val left = ReviewSession(reviews, words, newPerDay = 0).also { it.start() }
        while (left.current != null) left.answer(Grade.GOOD)
        val other = ReviewSession(reviews, words, newPerDay = 0).also { it.start(); it.follow(left) }
        assertTrue(other.canUndo)
        reviews.reviewNow(id)
        val changed = ReviewSession(reviews, words, newPerDay = 0).also { it.start(); it.follow(left) }
        while (changed.canUndo) changed.undo()
        assertTrue(reviews.card(id)!!.reps > 1)
    }

    @Test
    fun theLastTwoNewWordsAreAskedTwiceAsWell() = runTest {
        repeat(2) { word("字$it") }
        val session = ReviewSession(reviews, words, newPerDay = 10, newTwice = true).also { it.start() }
        var answers = 0
        while (session.current != null) {
            session.answer(Grade.GOOD)
            answers++
        }
        assertEquals(4, answers)
        assertEquals(2, session.wordsAnswered)
    }

    @Test
    fun aNewWordAloneIsAskedOnce_andAForgottenOneIsGradedAtOnce() = runTest {
        repeat(3) { word("字$it") }
        val session = ReviewSession(reviews, words, newPerDay = 10, newTwice = true).also { it.start() }
        val forgotten = session.current!!.word.id
        session.answer(Grade.AGAIN)
        assertEquals(1, reviews.card(forgotten)!!.reps)
        var answers = 0
        while (session.current != null) {
            session.answer(Grade.GOOD)
            answers++
        }
        assertEquals(2, reviews.card(forgotten)!!.reps)
        assertEquals(5, answers)
    }

    @Test
    fun aCardTellsItsHistory() = runTest {
        val id = dueWord("猫")
        reviews.record(id, Grade.AGAIN)
        now += 2 * day
        val history = reviews.history(id)
        assertEquals(listOf(Grade.AGAIN.value, Grade.GOOD.value), history.reviews.map { it.grade })
        assertEquals(1, history.forgotten)
        assertTrue(history.days!! >= 1)
        assertTrue(history.chance!! in 0.0..1.0)
        // Never reviewed: nothing to tell yet.
        val fresh = word("犬").also { reviews.introduce(it) }
        assertEquals(null, reviews.history(fresh).days)
        assertTrue(reviews.history(fresh).reviews.isEmpty())
    }

    @Test
    fun undoTakesBackAnAnswerAndTheLogRow() = runTest {
        val id = dueWord("猫")
        val before = reviews.card(id)!!
        val session = session()
        assertFalse(session.canUndo)
        session.answer(Grade.AGAIN)
        assertEquals(1, session.forgotten)
        assertTrue(session.canUndo)
        assertTrue(session.undo())
        assertEquals(before, reviews.card(id))
        assertEquals(id, session.current!!.word.id)
        assertEquals(1, session.remaining)
        assertEquals(0, session.forgotten)
        assertEquals(emptyList<WordEntity>(), session.missed)
        assertFalse(session.canUndo)
        assertFalse(session.undo())
        // The grading's log row is gone with it.
        assertEquals(0, reviews.reviewsToday())
    }

    @Test
    fun undoGoesBackStepByStep() = runTest {
        val a = dueWord("一")
        val b = dueWord("二")
        val session = session()
        val first = session.current!!.word.id
        session.answer(Grade.GOOD)
        val second = session.current!!.word.id
        session.answer(Grade.GOOD)
        assertNull(session.current)
        session.undo()
        assertEquals(second, session.current!!.word.id)
        session.undo()
        assertEquals(first, session.current!!.word.id)
        assertEquals(setOf(a, b), setOf(first, second))
        assertEquals(2, session.remaining)
    }

    @Test
    fun anUndoForAnEarlierActionTakesNothingBack() = runTest {
        dueWord("一")
        dueWord("二")
        val session = session()
        session.bury()
        val buried = session.lastAction!!
        val graded = session.current!!.word.id
        session.answer(Grade.GOOD)
        // The snackbar of the bury is still up: its Undo must not take back the grade.
        assertFalse(session.undo(buried))
        assertEquals(1, session.remembered)
        assertTrue(session.undo(session.lastAction))
        assertEquals(graded, session.current!!.word.id)
        assertTrue(session.undo(buried))
    }

    @Test
    fun buriedCardsLeaveTheQueueUntilTomorrow() = runTest {
        dueWord("猫")
        dueWord("犬")
        val session = session()
        val buried = session.current!!.word.id
        session.bury()
        assertFalse(session.current!!.word.id == buried)
        assertEquals(1, session.remaining)
        assertNotNull(reviews.card(buried)!!.buriedUntil)
        // A new session the same day leaves it out; the next day it is back.
        assertEquals(1, session().remaining)
        now += day
        assertEquals(2, session().remaining)
    }

    @Test
    fun undoingABuryBringsTheCardBack() = runTest {
        dueWord("猫")
        val session = session()
        val id = session.current!!.word.id
        session.bury()
        assertNull(session.current)
        session.undo()
        assertEquals(id, session.current!!.word.id)
        assertNull(reviews.card(id)!!.buriedUntil)
    }

    @Test
    fun suspendedCardsAreNotReviewedAgain() = runTest {
        dueWord("猫")
        val session = session()
        val id = session.current!!.word.id
        session.suspend()
        assertEquals(ReviewState.SUSPENDED, reviews.card(id)!!.state)
        assertEquals(0, session().remaining)
        session.undo()
        assertEquals(ReviewState.REVIEW, reviews.card(id)!!.state)
    }

    @Test
    fun markKnownMovesTheWordToKnownAndUndoBringsItBack() = runTest {
        dueWord("猫")
        val session = session()
        val id = session.current!!.word.id
        session.markKnown()
        assertNull(session.current)
        assertEquals(WordStatus.LEARNED, words.find(id)!!.status)
        session.undo()
        assertEquals(WordStatus.LEARNING, words.find(id)!!.status)
        assertEquals(id, session.current!!.word.id)
    }

    @Test
    fun aPassThatReachesKnownByMemoryMovesTheWordToKnownAndALapseKeepsIt() = runTest {
        val id = dueWord("猫")
        val card = reviews.card(id)!!
        reviews.restore(card.copy(stability = 20.0, reviewStability = 20.0))
        // Reading alone never moves a word to Known, however long its memory gets.
        reviews.onReadKeys(setOf("猫"))
        assertEquals(WordStatus.LEARNING, words.find(id)!!.status)
        reviews.restore(card.copy(stability = 20.0, reviewStability = 20.0))
        val session = session()
        session.answer(Grade.GOOD)
        assertTrue(ReviewRules.isKnownByMemory(reviews.card(id)!!))
        assertEquals(WordStatus.LEARNED, words.find(id)!!.status)
        session.undo()
        assertEquals(WordStatus.LEARNING, words.find(id)!!.status)
        session.answer(Grade.GOOD)
        assertEquals(WordStatus.LEARNED, words.find(id)!!.status)
        // A later Forgot drops the memory below Known but keeps the word Known and the card in review.
        now += 400 * day
        val later = session()
        later.answer(Grade.AGAIN)
        assertFalse(ReviewRules.isKnownByMemory(reviews.card(id)!!))
        assertEquals(WordStatus.LEARNED, words.find(id)!!.status)
        assertEquals(ReviewState.REVIEW, reviews.card(id)!!.state)
    }

    @Test
    fun reviewNowAsksAgainAtTheEndOfTheSession() = runTest {
        dueWord("一")
        dueWord("二")
        val session = session()
        val first = session.current!!.word.id
        session.reviewNow()
        assertEquals(2, session.remaining)
        assertFalse(session.current!!.word.id == first)
        session.undo()
        assertEquals(first, session.current!!.word.id)
        assertEquals(2, session.remaining)
    }

    @Test
    fun removingAWordTakesItsCardAndUndoPutsBoth() = runTest {
        dueWord("猫")
        val session = session()
        val id = session.current!!.word.id
        val card = reviews.card(id)!!
        assertTrue(session.removeWord())
        assertNull(session.current)
        assertNull(words.find(id))
        assertNull(reviews.card(id))
        session.undo()
        assertNotNull(words.find(id))
        assertEquals(card, reviews.card(id))
        assertEquals(id, session.current!!.word.id)
    }

    @Test
    fun notAWordIgnoresTheWordAndUndoTakesItBack() = runTest {
        dueWord("猫")
        val session = session()
        val id = session.current!!.word.id
        val card = reviews.card(id)!!
        session.ignoreWord()
        assertNull(session.current)
        assertTrue(words.find(id)!!.ignored)
        assertEquals(card, reviews.card(id))
        session.undo()
        assertFalse(words.find(id)!!.ignored)
        assertEquals(id, session.current!!.word.id)
    }

    @Test
    fun editingTheMeaningChangesTheCardOnScreen() = runTest {
        dueWord("猫")
        val session = session()
        session.editMeaning("cat")
        assertEquals("cat", session.current!!.word.gloss)
        assertEquals("cat", words.find(session.current!!.word.id)!!.gloss)
    }

    @Test
    fun aNoteIsSetEditedAndClearedOnTheCardOnScreen() = runTest {
        dueWord("猫")
        val session = session()
        val id = session.current!!.word.id
        assertEquals("", session.current!!.word.note)
        session.editNote("ねこ\nneko  ")
        assertEquals("ねこ\nneko", session.current!!.word.note)
        assertEquals("ねこ\nneko", words.find(id)!!.note)
        session.editNote("changed")
        assertEquals("changed", words.find(id)!!.note)
        session.editNote("   ")
        assertEquals("", session.current!!.word.note)
        assertEquals("", words.find(id)!!.note)
        // The meaning is not touched.
        assertEquals("g", words.find(id)!!.gloss)
    }

    @Test
    fun aSentenceIsShortenedWhereverTheWordKeepsIt() = runTest {
        val id = dueWord("猫")
        val long = "庭に出ると、猫が寝ていた。"
        val lookup = WordLookupEntity(
            wordId = id, surface = "猫", sentence = "」$long", surfaceStart = 7, surfaceEnd = 8, lookedUpAt = now,
        )
        database.wordDao().insertLookups(listOf(lookup, lookup.copy(lookedUpAt = now + 1), lookup.copy(sentence = "猫だ。", surfaceStart = 0, surfaceEnd = 1)))
        database.wordDao().setLastSentence(id, "」$long", 7, 8)
        val session = session()
        val old = ReviewSentence(long, 6, 7, null, null)

        // Without the word nothing changes.
        session.editSentence(old, "庭に出ると、")
        assertEquals("」$long", session.current!!.word.lastSentence)

        session.editSentence(old, " 猫が寝ていた。 ")
        assertEquals("猫が寝ていた。", session.current!!.word.lastSentence)
        val kept = database.wordDao().allLookups(id)
        assertEquals(listOf("猫が寝ていた。", "猫が寝ていた。", "猫だ。"), kept.map { it.sentence })
        assertTrue(kept.all { it.surfaceStart == 0 && it.surfaceEnd == 1 })
    }

    @Test
    fun aNoteIsCutAtTheLimit() = runTest {
        dueWord("猫")
        val session = session()
        session.editNote("あ".repeat(WordRepository.MAX_NOTE_LENGTH + 50))
        assertEquals(WordRepository.MAX_NOTE_LENGTH, session.current!!.word.note.length)
    }

    @Test
    fun aNoteComesBackWithTheWordWhenRemovingIsTakenBack() = runTest {
        dueWord("猫")
        val session = session()
        val id = session.current!!.word.id
        session.editNote("hint")
        assertTrue(session.removeWord())
        assertNull(words.find(id))
        session.undo()
        assertEquals("hint", words.find(id)!!.note)
        assertEquals("hint", session.current!!.word.note)
    }

    @Test
    fun aSessionWithNothingDueIsEmpty() = runTest {
        val session = session(newPerDay = 0)
        assertNull(session.current)
        assertEquals(0, session.remaining)
        assertFalse(session.answer(Grade.GOOD))
    }

    @Test
    fun aFuriganaOverrideShowsOnTheCardAtOnce_andComesBackWithTheWordWhenRemovingIsTakenBack() = runTest {
        dueWord("飛び散る")
        val session = session()
        val id = session.current!!.word.id
        session.editFurigana("飛[と]び 散[ち]る")
        assertEquals("飛[と]び 散[ち]る", session.current!!.word.furigana)
        assertEquals("飛[と]び 散[ち]る", words.find(id)!!.furigana)
        assertTrue(session.removeWord())
        assertNull(words.find(id))
        session.undo()
        assertEquals("飛[と]び 散[ち]る", words.find(id)!!.furigana)
        assertEquals("飛[と]び 散[ち]る", session.current!!.word.furigana)
        session.editFurigana("")
        assertEquals("", session.current!!.word.furigana)
        assertEquals("", words.find(id)!!.furigana)
    }

    @Test
    fun undoingRemoveAfterWordWasLookedUpAgainDoesNotRequeueGhostCard() = runTest {
        dueWord("猫")
        val session = session()
        assertTrue(session.removeWord())
        // Same word is looked up again under a new row id before Undo is tapped.
        word("猫")

        assertFalse(session.undo())
        assertNull(session.current)
    }

    @Test
    fun theSessionCountsItsStepsItsTimeAndTheWordsItMovedToKnown() = runTest {
        val cat = dueWord("猫")
        dueWord("犬")
        dueWord("鳥")
        reviews.restore(reviews.card(cat)!!.copy(stability = 20.0, reviewStability = 20.0))
        val session = ReviewSession(reviews, words, newPerDay = 0, now = { now }).also { it.start() }
        assertEquals(0, session.done)
        assertEquals(0L, session.millis)
        assertEquals(cat, session.current!!.word.id)
        now += 6_000
        assertTrue(session.answer(Grade.GOOD))
        now += 4_000
        // A Forgot is a step taken; its card comes back at the end.
        assertTrue(session.answer(Grade.AGAIN))
        assertEquals(2, session.done)
        assertEquals(2, session.remaining)
        // Mark as learned moves the word to Known too, but is not an answer: no time.
        now += 30_000
        session.markKnown()
        assertEquals(listOf("猫", "鳥"), session.newlyKnown)
        assertEquals(3, session.done)
        assertEquals(10_000L, session.millis)
        session.undo()
        assertEquals(listOf("猫"), session.newlyKnown)
        assertEquals(2, session.done)
        // A new session starts counting afresh.
        session.start()
        assertEquals(0, session.done)
        assertEquals(emptyList<String>(), session.newlyKnown)
    }

    @Test
    fun reviewMoreTakesTheDueCardsTheLimitKeptBackAndNoNewWord() = runTest {
        val ids = listOf("一", "二", "三").map { dueWord(it) }
        word("新", rank = 9.0)
        val limited = ReviewSession(reviews, words, newPerDay = 0, reviewsPerDay = 1).also { it.start() }
        assertEquals(1, limited.remaining)
        assertTrue(limited.answer(Grade.GOOD))
        assertNull(limited.current)
        assertEquals(2, reviews.heldBackToday(1))

        val more = ReviewSession(reviews, words, newPerDay = 10, reviewsPerDay = 1).also { it.startMore(1) }
        assertEquals(1, more.remaining)
        assertEquals(ids[1], more.current!!.word.id)
        assertTrue(more.answer(Grade.GOOD))
        assertNull(more.current)
        assertEquals(1, reviews.heldBackToday(1))
        // More than is left: only what is still due.
        val rest = ReviewSession(reviews, words, newPerDay = 10, reviewsPerDay = 1).also { it.startMore(20) }
        assertEquals(listOf(ids[2]), listOfNotNull(rest.current?.word?.id))
        assertEquals(1, rest.remaining)
    }

    @Test
    fun thePoolCountsWhatASessionOfThatScopeWouldTake() = runTest {
        dueWord("一")
        val early = word("二")
        reviews.introduce(early)
        reviews.record(early, Grade.GOOD)
        for (fresh in listOf("三", "四", "五")) word(fresh)
        // One new word was started today, so two of the three are left.
        val pool = reviews.pool(newPerDay = 3)
        assertEquals(ScopeCount(due = 1, more = 3, later = 1), pool.count { true })
        assertEquals(ScopeCount(due = 0, more = 1), pool.count { it.expression == "二" })
        assertEquals(ScopeCount(due = 0, more = 0), pool.count { false })
        val all = ReviewSession(reviews, words, newPerDay = 3).also { it.start(ReviewFilter { true }) }
        assertEquals(pool.count { true }.total, all.remaining)
    }

    @Test
    fun theDaysTheButtonNamesAreTheDaysTheAnswerGives() = runTest {
        val id = dueWord("一")
        val session = session()
        val named = reviews.daysAfterPass(session.current!!.card)
        session.answer(Grade.GOOD)
        assertEquals(named, reviews.daysUntil(reviews.card(id)!!.due))
        assertTrue(named > 1)
    }

    @Test
    fun theTotalsCountTheReviewsSinceADay() = runTest {
        dueWord("一")
        val before = now
        session().also { it.answer(Grade.AGAIN) }
        now += 20_000
        session().also { it.answer(Grade.GOOD) }
        val ever = reviews.observeTotals(null).first()
        assertEquals(3, ever.count)
        // Only the first answer asked the memory; the second was the same card again.
        val today = Instant.ofEpochMilli(before).atZone(zone).toLocalDate()
        assertEquals(ReviewTotals(2, ReviewStats.FIRST_MS + 20_000, retention = 0.0, perDay = mapOf(today to 2)), reviews.observeTotals(before).first())
    }

    @Test
    fun aCardForgottenShortlyBeforeMidnightStaysInTodaysCount() = runTest {
        dueWord("一")
        now = LocalDateTime.of(2026, 6, 10, 23, 55).atZone(zone).toInstant().toEpochMilli()
        session().answer(Grade.AGAIN)
        // The reader leaves the session: the card still waits today.
        assertEquals(1, reviews.dueCountToday(50))
        assertEquals("一", session().current!!.word.expression)
    }
}
