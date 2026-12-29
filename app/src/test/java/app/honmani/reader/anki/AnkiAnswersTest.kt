package app.honmani.reader.anki

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.decks.DeckCard
import app.honmani.reader.data.decks.DeckStore
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordScheduler
import app.honmani.reader.platform.AndroidKeyValueStore
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Answers given in Honmani that go on to the same cards in Anki. */
@RunWith(RobolectricTestRunner::class)
class AnkiAnswersTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val minute = 60_000L
    private val zone = ZoneId.of("Europe/Berlin")
    private var now = LocalDateTime.of(2026, 5, 1, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private lateinit var database: HonmaniDatabase
    private lateinit var reviews: ReviewRepository
    private lateinit var answers: AnkiAnswers
    private lateinit var settings: AnkiAnswerSettings
    private val anki = FakeReviews()
    private var told = 0

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HonmaniDatabase::class.java).allowMainThreadQueries().build()
        val store = DeckStore(File(temp.root, "decks")) { now }
        store.add("Core") { listOf(card("犬", 1), card("猫", 2), card("鳥", null)) }
        reviews = ReviewRepository(database, now = { now }, zone = { zone }, decks = store, onAnswer = { told++ })
        settings = AnkiAnswerSettings(AndroidKeyValueStore(ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("answers", Context.MODE_PRIVATE).also { it.edit().clear().commit() }))
        settings.setOn(true, now)
        answers = AnkiAnswers(database, store, anki, settings) { now }
        anki.note(1, "<b>犬</b>")
        anki.note(2, "猫")
        now += minute
    }

    @After
    fun tearDown() = database.close()

    private fun card(word: String, note: Long?) = DeckCard(word, "よみ", "meaning", ankiNote = note)

    private suspend fun word(expression: String, scheduler: WordScheduler = WordScheduler.HONMANI): Long = database.wordDao().insert(
        WordEntity(
            expression = expression, reading = "よみ", gloss = "g", lookupCount = 1, firstLookedUpAt = now, lastLookedUpAt = now,
            rankKey = 1.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0, scheduler = scheduler,
        ),
    )

    @Test
    fun anAnswerWaitsUntilItCanNoLongerBeUndone() = runTest {
        val dog = word("犬")
        reviews.record(dog, Grade.GOOD)
        assertEquals(1, told)
        now += 9 * minute
        assertTrue("it still waits", answers.send())
        assertEquals(emptyList<Any>(), anki.answered)
        now += 2 * minute
        assertFalse(answers.send())
        assertEquals(listOf(1L to Grade.GOOD), anki.answered)
        assertEquals(1, settings.lastCount.value)
        now += 11 * minute
        assertFalse(answers.send())
        assertEquals("only once", 1, anki.answered.size)
    }

    @Test
    fun anUndoneAnswerIsNeverSent() = runTest {
        reviews.undo(reviews.record(word("犬"), Grade.AGAIN)!!)
        now += 11 * minute
        assertFalse(answers.send())
        assertEquals(emptyList<Any>(), anki.answered)
    }

    @Test
    fun forgottenThenPassedGoesOnInThatOrder() = runTest {
        val dog = word("犬")
        reviews.record(dog, Grade.AGAIN)
        now += minute
        reviews.record(dog, Grade.GOOD)
        now += 11 * minute
        answers.send()
        assertEquals(listOf(1L to Grade.AGAIN, 1L to Grade.GOOD), anki.answered)
    }

    @Test
    fun aNewWordIsPassedUntilItsLearningStepsAreDone() = runTest {
        anki.steps[1] = 2
        reviews.record(word("犬"), Grade.GOOD)
        now += 11 * minute
        answers.send()
        assertEquals(listOf(1L to Grade.GOOD, 1L to Grade.GOOD), anki.answered)
        // Many steps are not run through.
        anki.answered.clear()
        anki.steps[2] = 9
        reviews.record(word("猫"), Grade.GOOD)
        now += 11 * minute
        answers.send()
        assertEquals(3, anki.answered.size)
    }

    @Test
    fun cardsAnkiHasItsOwnWordOnAreLeftAlone() = runTest {
        anki.ratedToday += 1L
        anki.suspended += 2L
        reviews.record(word("犬"), Grade.GOOD)
        reviews.record(word("猫"), Grade.GOOD)
        reviews.record(word("鳥"), Grade.GOOD)
        reviews.record(word("魚"), Grade.GOOD)
        now += 11 * minute
        answers.send()
        assertEquals(emptyList<Any>(), anki.answered)
    }

    @Test
    fun aNoteOfAnotherWordIsNotAnswered() = runTest {
        anki.note(1, "something else")
        reviews.record(word("犬"), Grade.GOOD)
        now += 11 * minute
        answers.send()
        assertEquals(emptyList<Any>(), anki.answered)
    }

    @Test
    fun answersStayWhenAnkiDoesNotReplyButNotForDays() = runTest {
        reviews.record(word("犬"), Grade.GOOD)
        now += 11 * minute
        anki.failure = IllegalStateException("closed")
        assertThrows(IllegalStateException::class.java) { kotlinx.coroutines.runBlocking { answers.send() } }
        anki.failure = null
        answers.send()
        assertEquals(1, anki.answered.size)
        reviews.record(word("猫"), Grade.GOOD)
        now += 3 * 24 * 60 * minute
        answers.send()
        assertEquals("too old", 1, anki.answered.size)
    }

    @Test
    fun answersFromBeforeItWasOnAreNotSent() = runTest {
        settings.setOn(false)
        reviews.record(word("犬"), Grade.GOOD)
        now += minute
        assertFalse(answers.send())
        settings.setOn(true, now)
        now += 11 * minute
        answers.send()
        assertEquals(emptyList<Any>(), anki.answered)
    }

    private class FakeReviews : AnkiReviews {
        val answered = mutableListOf<Pair<Long, Grade>>()
        val ratedToday = mutableSetOf<Long>()
        val suspended = mutableSetOf<Long>()
        /** Passes each new card still wants. */
        val steps = mutableMapOf<Long, Int>()
        var failure: Exception? = null
        private val notes = linkedMapOf<Long, AnkiNote>()

        fun note(id: Long, field: String) {
            notes[id] = AnkiNote(id, 9, listOf(field, "meaning"))
        }

        override fun search(search: String): List<AnkiNote> {
            failure?.let { throw it }
            val terms = search.split(' ')
            val ids = terms.first().removePrefix("nid:").split(',').map(String::toLong)
            return ids.mapNotNull(notes::get).filter { note ->
                terms.drop(1).all { term ->
                    when (term) {
                        "rated:1" -> note.id in ratedToday
                        "-is:learn" -> (steps[note.id] ?: 0) == 0
                        "is:learn", "is:due" -> (steps[note.id] ?: 0) > 0
                        "-is:suspended" -> note.id !in suspended
                        else -> error("unknown search $term")
                    }
                }
            }
        }

        override fun answer(note: Long, grade: Grade): Boolean {
            answered += note to grade
            steps.computeIfPresent(note) { _, left -> maxOf(left - 1, 0) }
            return true
        }
    }
}
