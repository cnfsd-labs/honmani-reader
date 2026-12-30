package app.honmani.reader.ui.review

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.decks.DeckCard
import app.honmani.reader.data.decks.DeckExtras
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.ReviewFilter
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.review.ReviewRules
import app.honmani.reader.data.settings.ReviewAutoPlay
import app.honmani.reader.data.settings.ReviewAutoPlayContent
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.data.settings.ReviewSwipeHint
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.platform.AndroidKeyValueStore
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ReviewViewModelTest {
    private lateinit var database: HonmaniDatabase
    private lateinit var settings: ReviewSettings
    private val audio = FakeAudio()
    private var ringerNormal = true
    private val main = UnconfinedTestDispatcher()

    /** Records what the speaker buttons ask for; [gate] holds a sound back like a recording still being made. */
    private class FakeAudio : ReviewAudio {
        val played = java.util.concurrent.CopyOnWriteArrayList<String>()
        val stops = mutableListOf<String>()
        val ownStops = mutableListOf<String>()
        val phoneOnly = java.util.concurrent.CopyOnWriteArrayList<Boolean>()
        var gate: CompletableDeferred<Unit>? = null
        var problem: VoiceProblem? = null

        override suspend fun word(text: String, phoneOnly: Boolean): VoiceProblem? {
            gate?.await()
            // An open gate lets even a cancelled sound through; the app itself does all this on one thread.
            currentCoroutineContext().ensureActive()
            played += "word:$text"
            this.phoneOnly += phoneOnly
            return problem
        }

        override suspend fun sentence(text: String, bookId: Long?, bookTitle: String?): VoiceProblem? {
            gate?.await()
            currentCoroutineContext().ensureActive()
            played += "sentence:$text:$bookId"
            return problem
        }

        /** Null: recordings play. */
        var recordingProblem: VoiceProblem? = null

        override suspend fun recording(file: File): VoiceProblem? {
            if (recordingProblem == null) played += "recording:${file.name}"
            return recordingProblem
        }

        override fun stop(reason: String) {
            stops += reason
        }

        override fun stopOwn(reason: String) {
            stops += reason
            ownStops += reason
        }
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(main)
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, HonmaniDatabase::class.java).allowMainThreadQueries().build()
        settings = ReviewSettings(AndroidKeyValueStore(context.getSharedPreferences("review-test", Context.MODE_PRIVATE)))
        // Every card once: ReviewSessionTest has the second round of new words.
        settings.setNewTwice(false)
    }

    // A write still running would fail on the closed database and surface in a later test class
    // as "uncaught exceptions before test": cancel the view models' work and wait for it first.
    private val owned = mutableListOf<ReviewViewModel>()

    @After
    fun tearDown() {
        owned.forEach { it.viewModelScope.cancel() }
        runBlocking { withTimeout(5_000) { owned.forEach { it.viewModelScope.coroutineContext.job.join() } } }
        database.close()
        Dispatchers.resetMain()
    }

    private suspend fun word(expression: String, reading: String, rank: Double) {
        database.wordDao().insert(
            WordEntity(
                expression = expression, reading = reading, gloss = "g", lookupCount = 1, firstLookedUpAt = 1,
                lastLookedUpAt = 1, rankKey = rank, lastSentence = "${expression}が好き。", lastSurfaceStart = 0,
                lastSurfaceEnd = expression.length,
            ),
        )
    }

    private fun model(hint: ReviewSwipeHint? = null): ReviewViewModel {
        val reviews = ReviewRepository(database)
        return ReviewViewModel(reviews, WordRepository(database), settings, audio = audio, ringerNormal = { ringerNormal }, swipeHint = hint)
            .also { owned += it }
    }

    private fun started(hint: ReviewSwipeHint? = null): ReviewViewModel = runBlocking {
        word("猫", "ねこ", 2.0)
        word("犬", "いぬ", 1.0)
        model(hint).also {
            it.start()
            waitFor(it) { state -> state.card != null }
        }
    }

    private fun waitFor(model: ReviewViewModel, condition: (ReviewUiState) -> Boolean) = runBlocking {
        withTimeout(10_000) { model.state.first { condition(it) } }
    }

    @Test
    fun undoIsOfferedOnlyOnceThereIsAnAnswer() {
        val model = started()
        assertFalse(model.state.value.canUndo)

        model.reveal()
        model.gotIt()
        waitFor(model) { it.canUndo }
    }

    @Test
    fun theSwipeHintGoesAfterTheThirdFinishedSession() {
        val preferences = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("review-swipe-hint-vm-test", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        val hint = ReviewSwipeHint(AndroidKeyValueStore(preferences))
        repeat(ReviewSwipeHint.SESSIONS - 1) { hint.sessionFinished() }
        val model = started(hint)
        assertTrue(model.state.value.swipeHint)

        model.reveal()
        model.gotIt()
        waitFor(model) { it.card?.expression == "犬" }
        model.reveal()
        model.gotIt()
        waitFor(model) { it.card == null && it.remembered == 2 }

        assertFalse(hint.shown)
        model.start()
        // start() builds the new (empty) session in a coroutine: wait for it before reading the state.
        waitFor(model) { !it.loading && it.remembered == 0 }
        assertFalse(model.state.value.swipeHint)
    }

    @Test
    fun aSwipeEndsTheSwipeHint() {
        val preferences = ApplicationProvider.getApplicationContext<Context>()
            .getSharedPreferences("review-swipe-hint-vm-test", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        val store = AndroidKeyValueStore(preferences)
        val model = started(ReviewSwipeHint(store))
        assertTrue(model.state.value.swipeHint)

        model.swiped()

        assertFalse(model.state.value.swipeHint)
        assertFalse(ReviewSwipeHint(store).shown)
    }

    @Test
    fun eachPressPlaysOnce_theWordByItsReading_theSentenceWithItsBook() {
        val model = started()

        model.speakWord()
        model.speakSentence()

        assertEquals(listOf("word:ねこ", "sentence:猫が好き。:null"), audio.played)
    }

    @Test
    fun aPressAgainPlaysAgain() {
        val model = started()

        model.speakWord()
        model.speakWord()

        assertEquals(listOf("word:ねこ", "word:ねこ"), audio.played)
    }

    @Test
    fun theSentenceButtonDoesNothingWhenTheFrontShowsTheWordAlone() {
        settings.setShowSentence(false)
        val model = started()

        model.speakSentence()

        assertEquals(emptyList<String>(), audio.played)
    }

    @Test
    fun leavingStopsTheSound_andARecordingStillOnItsWayNeverPlays() {
        val model = started()
        audio.gate = CompletableDeferred()

        model.speakWord()
        model.stopAudio("background")
        audio.gate!!.complete(Unit)

        assertEquals(emptyList<String>(), audio.played)
        assertEquals("background", audio.stops.last())
    }

    @Test
    fun closingTheScreenStopsTheSoundAndTheRecording() {
        val store = ViewModelStore()
        val model = started()
        val provider = ViewModelProvider(store, object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = model as T
        })
        provider[ReviewViewModel::class.java]
        audio.gate = CompletableDeferred()
        model.speakSentence()

        store.clear()
        audio.gate!!.complete(Unit)

        assertEquals(emptyList<String>(), audio.played)
        assertEquals("cleared", audio.stops.last())
    }

    @Test
    fun aLateRecordingDoesNotPlayOverTheNextCard() {
        val model = started()
        val first = model.state.value.card!!.wordId
        audio.gate = CompletableDeferred()

        model.speakWord()
        model.reveal()
        model.gotIt()
        waitFor(model) { it.card?.wordId != first }
        audio.gate!!.complete(Unit)

        assertEquals(emptyList<String>(), audio.played)
        assertEquals("card", audio.stops.last())
    }

    @Test
    fun editingTheMeaningKeepsTheSound() {
        val model = started()
        val before = audio.stops.size

        model.editMeaning("a cat")
        waitFor(model) { it.card?.gloss == "a cat" }

        assertEquals(before, audio.stops.size)
    }

    @Test
    fun aFailedPressIsReported() {
        val model = started()
        audio.problem = VoiceProblem.NO_ENGINE

        model.speakWord()

        assertEquals(VoiceProblem.NO_ENGINE, runBlocking { withTimeout(10_000) { model.voiceProblems.first() } })
    }

    @Test
    fun theSwitchDecidesWhetherTheCardShowsSpeakers() {
        assertTrue(started().state.value.speakers)
        settings.setSpeakers(false)

        assertEquals(false, model().also { it.start() }.state.value.speakers)
    }

    /** What was played once at least [count] sounds have started: auto-play starts a moment after the card shows. */
    private fun played(count: Int): List<String> = runBlocking {
        withTimeout(10_000) { while (audio.played.size < count) delay(10) }
        audio.played.toList()
    }

    /** What was played after giving a sound that should not come a moment to show up. */
    private fun playedAfterAWhile(): List<String> = runBlocking {
        delay(150)
        audio.played.toList()
    }

    private fun autoPlay(mode: ReviewAutoPlay, content: ReviewAutoPlayContent = ReviewAutoPlayContent.WORD) {
        settings.setAutoPlay(mode)
        settings.setAutoPlayContent(content)
    }

    private fun nextCard(model: ReviewViewModel) {
        val first = model.state.value.card!!.wordId
        model.gotIt()
        waitFor(model) { it.card?.wordId != first }
    }

    @Test
    fun autoPlayIsOffByDefault_andOffPlaysNothing() {
        val model = started()

        model.reveal()

        assertEquals(ReviewAutoPlay.OFF, settings.autoPlay.value)
        assertEquals(emptyList<String>(), playedAfterAWhile())
    }

    @Test
    fun onReveal_theWordPlaysOnceWithThePhoneVoice_whenTheAnswerShows() {
        autoPlay(ReviewAutoPlay.ON_REVEAL)
        val model = started()
        assertEquals(emptyList<String>(), playedAfterAWhile())

        model.reveal()
        model.reveal()

        assertEquals(listOf("word:ねこ"), playedAfterAWhile())
        assertEquals(listOf(true), audio.phoneOnly)
    }

    @Test
    fun theButtonsKeepTheChosenVoice() {
        val model = started()

        model.speakWord()

        assertEquals(listOf(false), audio.phoneOnly)
    }

    @Test
    fun onReveal_aRotationOrAnEditDoesNotPlayAgain() {
        autoPlay(ReviewAutoPlay.ON_REVEAL)
        val model = started()
        model.reveal()

        model.editMeaning("a cat")
        waitFor(model) { it.card?.gloss == "a cat" }
        model.reveal()
        // The screen asks for the queue again after a rotation, and the answer is hidden again.
        model.start()
        waitFor(model) { it.card != null }
        model.reveal()

        assertEquals(listOf("word:ねこ"), playedAfterAWhile())
    }

    @Test
    fun onCardShow_theFrontPlaysAtOnce_notTheReveal_andAnEditOrRotationDoesNotRepeatIt() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        val model = started()
        assertEquals(listOf("word:ねこ"), played(1))

        model.reveal()
        model.editMeaning("a cat")
        waitFor(model) { it.card?.gloss == "a cat" }
        model.start()
        waitFor(model) { it.card != null }

        assertEquals(listOf("word:ねこ"), playedAfterAWhile())
    }

    @Test
    fun onCardShow_eachNewCardPlays_andUndoPlaysTheFrontAgain() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        val model = started()

        nextCard(model)
        assertEquals(listOf("word:ねこ", "word:いぬ"), played(2))
        model.undo()
        waitFor(model) { it.card?.expression == "猫" }

        assertEquals(listOf("word:ねこ", "word:いぬ", "word:ねこ"), played(3))
    }

    @Test
    fun onCardShow_aRecordingOfTheOldCardNeverPlaysOverTheNextOne() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        audio.gate = CompletableDeferred()
        val model = started()

        nextCard(model)
        audio.gate!!.complete(Unit)

        assertEquals(listOf("word:いぬ"), playedAfterAWhile())
    }

    @Test
    fun leavingCancelsAnAutoPlayOnItsWay() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        audio.gate = CompletableDeferred()
        val model = started()

        model.stopAudio("background")
        audio.gate!!.complete(Unit)

        assertEquals(emptyList<String>(), playedAfterAWhile())
    }

    @Test
    fun autoPlayCanSayTheSentence() {
        autoPlay(ReviewAutoPlay.ON_REVEAL, ReviewAutoPlayContent.SENTENCE)
        val model = started()

        model.reveal()

        assertEquals(listOf("sentence:猫が好き。:null"), played(1))
    }

    @Test
    fun aCardThatAsksForTheWordAlone_saysOnlyTheWordOnItsFront_andTheSentenceWithTheAnswer() {
        autoPlay(ReviewAutoPlay.ON_SHOW, ReviewAutoPlayContent.SENTENCE)
        settings.setShowSentence(false)
        val model = started()
        assertEquals(listOf("word:ねこ"), played(1))

        model.reveal()
        model.speakSentence()

        assertEquals(listOf("word:ねこ", "sentence:猫が好き。:null"), played(2))
    }

    @Test
    fun autoPlayCanSayTheWordAndThenTheSentence_andStopsForTheNextCard() {
        autoPlay(ReviewAutoPlay.ON_REVEAL, ReviewAutoPlayContent.BOTH)
        val model = started()

        model.reveal()
        played(1)
        main.scheduler.advanceTimeBy(1_000)
        assertEquals(listOf("word:ねこ", "sentence:猫が好き。:null"), played(2))

        nextCard(model)
        model.reveal()
        assertEquals("word:いぬ", played(3).last())
        nextCard(model)
        main.scheduler.advanceTimeBy(1_000)
        assertEquals(3, playedAfterAWhile().size)
    }

    @Test
    fun aNewCardStopsOnlyASoundReviewStarted() {
        val model = started()

        nextCard(model)
        assertEquals(emptyList<String>(), audio.stops)

        model.speakWord()
        nextCard(model)
        assertEquals(listOf("card"), audio.ownStops.takeLast(1))
        assertEquals(emptyList<String>(), audio.stops.filter { it != "card" && it != "replaced" })
    }

    @Test
    fun aDoubleTapGradesOnlyTheCardOnScreen() {
        val model = started()
        val first = model.state.value.card!!.wordId

        // The database is held meanwhile: were the first answer saved already, the second tap would be a new one.
        runBlocking {
            database.useWriterConnection {
                model.gotIt()
                model.gotIt()
                model.undo()
            }
        }

        // Had the second tap graded the next card, the undo would bring that one back.
        waitFor(model) { it.card?.wordId == first && it.remembered == 0 && it.remaining == 2 }
    }

    @Test
    fun gradingTwiceStopsTheSoundOnlyOnce() {
        val model = started()
        model.speakWord()
        val first = model.state.value.card!!.wordId

        model.gotIt()
        waitFor(model) { it.card?.wordId != first }
        val after = audio.stops.size
        model.undo()
        waitFor(model) { it.card?.wordId == first }

        assertEquals(after, audio.stops.size)
    }

    @Test
    fun aWordPressStopsTheSentenceStillPlaying() {
        val model = started()
        model.speakSentence()
        audio.gate = CompletableDeferred()

        model.speakWord()

        assertEquals(listOf("replaced"), audio.ownStops)
        audio.gate!!.complete(Unit)
    }

    @Test
    fun leavingStopsEverySound_evenOneReviewDidNotStart() {
        val model = started()

        model.stopAudio("background")

        assertEquals(listOf("background"), audio.stops)
        assertEquals(emptyList<String>(), audio.ownStops)
    }

    @Test
    fun theButtonsFollowTheSettingsLive() {
        val model = started()
        assertTrue(model.state.value.speakers)

        settings.setSpeakers(false)
        settings.setShowSentence(false)

        assertEquals(false, model.state.value.speakers)
        assertEquals(false, model.state.value.showSentence)
    }

    @Test
    fun aSilentPhoneSkipsAutoPlay_butNotTheButtons() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        ringerNormal = false
        val model = started()
        assertEquals(emptyList<String>(), playedAfterAWhile())

        model.speakWord()

        assertEquals(listOf("word:ねこ"), played(1))
    }

    @Test
    fun autoPlayNeedsTheSpeakers() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        settings.setSpeakers(false)
        val model = started()

        model.reveal()

        assertEquals(emptyList<String>(), playedAfterAWhile())
    }

    @Test
    fun aFailedAutoPlayOnlyGoesToTheLog() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        audio.problem = VoiceProblem.NO_ENGINE
        val model = started()

        assertEquals(listOf("word:ねこ"), played(1))
        assertEquals(null, runBlocking { withTimeoutOrNull(300) { model.voiceProblems.first() } })
    }

    @Test
    fun startIfNeededKeepsActiveSessionAcrossConfigChange() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        val model = started()
        assertEquals(listOf("word:ねこ"), played(1))

        model.reveal()
        model.gotIt()
        waitFor(model) { it.card?.expression == "犬" && it.canUndo && it.remembered == 1 }
        model.reveal()

        model.startIfNeeded()

        assertEquals("犬", model.state.value.card?.expression)
        assertTrue(model.state.value.revealed)
        assertTrue(model.state.value.canUndo)
        assertEquals(1, model.state.value.remembered)
        assertEquals(listOf("word:ねこ", "word:いぬ"), playedAfterAWhile())
    }

    @Test
    fun endSessionAllowsFreshSessionAndAutoPlayOnReopen() {
        autoPlay(ReviewAutoPlay.ON_SHOW)
        val model = started()
        assertEquals(listOf("word:ねこ"), played(1))

        model.endSession()
        model.startIfNeeded()

        assertEquals(listOf("word:ねこ", "word:ねこ"), played(2))
    }

    @Test
    fun aLookIntoTheCardsBookComesBackToTheRevealedCard_unlessTheWordWasAnsweredThere() {
        val model = started()
        val asked = model.state.value.card!!.wordId
        model.reveal()

        model.waitForBook()
        model.endSession()
        model.startIfNeeded()
        assertEquals(asked, model.state.value.card!!.wordId)
        assertTrue(model.state.value.revealed)

        model.waitForBook()
        model.endSession()
        runBlocking { ReviewRepository(database).record(asked, app.honmani.reader.data.review.Grade.GOOD) }
        model.startIfNeeded()
        waitFor(model) { it.card != null && it.card!!.wordId != asked }
    }

    @Test
    fun theEndNamesTheWordsForgottenBeforeABreakToo() {
        val model = started()
        val forgotten = model.state.value.card!!.expression
        model.reveal()
        model.forgot()
        waitFor(model) { it.done == 1 }
        model.endSession()
        waitFor(model) { it.loading }
        model.start()
        // Left halfway: the rest goes on from there.
        waitFor(model) { it.card != null && it.done == 1 }
        while (model.state.value.card != null) nextCard(model)

        assertEquals(listOf(forgotten), model.state.value.missed.map { it.expression })
        assertEquals(1, model.state.value.wordsForgotten)
    }

    @Test
    fun swipeBeforeRevealDefaultsOffAndFollowsSettings() {
        val model = started()
        assertFalse(model.state.value.swipeBeforeReveal)

        settings.setSwipeBeforeReveal(true)
        waitFor(model) { it.swipeBeforeReveal }
        assertTrue(model.state.value.swipeBeforeReveal)
    }

    @Test
    fun progressGrowsWithEveryStepAndAForgotAddsItsCardAgain() {
        assertEquals(0f, sessionProgress(0, 0), 0f)
        assertEquals(0f, sessionProgress(0, 4), 0f)
        assertEquals(0.25f, sessionProgress(1, 3), 1e-6f)
        // A Forgot: one step more, the card still left.
        assertEquals(0.4f, sessionProgress(2, 3), 1e-6f)
        assertEquals(1f, sessionProgress(5, 0), 0f)
    }

    @Test
    fun theFinishedSessionTellsItsStepsAndTomorrow() {
        val model = started()
        assertEquals(0, model.state.value.done)
        assertEquals(null, model.state.value.tomorrow)

        model.reveal()
        model.gotIt()
        waitFor(model) { it.card?.expression == "犬" }
        assertEquals(0.5f, model.state.value.progress, 1e-6f)
        model.reveal()
        model.gotIt()
        waitFor(model) { it.card == null && it.remembered == 2 }

        val end = model.state.value
        assertEquals(2, end.done)
        assertEquals(1f, end.progress, 0f)
        // Two new words just learned: nothing kept back, nothing moved to Known.
        assertEquals(0, end.heldBack)
        assertEquals(emptyList<String>(), end.newlyKnown)
        assertTrue(end.tomorrow != null)
    }

    @Test
    fun theEndTellsWhatTheDailyLimitKeptBackAndReviewMoreTakesIt() {
        var time = System.currentTimeMillis() - 100 * ReviewRules.DAY_MS
        val reviews = ReviewRepository(database, now = { time })
        runBlocking {
            for ((index, expression) in listOf("猫", "犬", "鳥").withIndex()) {
                val id = database.wordDao().insert(
                    WordEntity(
                        expression = expression, reading = "よみ", gloss = "g", lookupCount = 1, firstLookedUpAt = 1,
                        lastLookedUpAt = 1, rankKey = 3.0 - index, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
                    ),
                )
                reviews.introduce(id)
                reviews.record(id, Grade.GOOD)
            }
        }
        time = System.currentTimeMillis()
        settings.setReviewsPerDay(1)
        val model = ReviewViewModel(reviews, WordRepository(database), settings, withNew = { false }, audio = audio).also { owned += it }
        model.start()
        waitFor(model) { it.card != null }
        assertEquals(1, model.state.value.remaining)
        model.reveal()
        model.gotIt()
        waitFor(model) { it.card == null && !it.loading }
        assertEquals(2, model.state.value.heldBack)

        model.reviewMore()
        waitFor(model) { it.card != null }
        assertEquals(2, model.state.value.remaining)
        assertEquals(0, model.state.value.done)
        model.reveal()
        model.gotIt()
        waitFor(model) { it.done == 1 }
        model.reveal()
        model.gotIt()
        waitFor(model) { it.card == null && !it.loading }
        assertEquals(0, model.state.value.heldBack)
        assertEquals(2, model.state.value.remembered)
    }

    @Test
    fun afterAGroupTheEndTellsWhatElseIsDueTodayAndGoesOnWithIt() {
        var time = System.currentTimeMillis() - 100 * ReviewRules.DAY_MS
        val reviews = ReviewRepository(database, now = { time })
        runBlocking {
            for ((expression, reading) in listOf("猫" to "ねこ", "犬" to "いぬ", "鳥" to "とり")) {
                word(expression, reading, 1.0)
                val id = database.wordDao().find(expression, reading)!!.id
                reviews.introduce(id)
                reviews.record(id, Grade.GOOD)
            }
            database.wordDao().find("猫", "ねこ")!!.let { database.wordDao().setStarred(it.id, true) }
        }
        time = System.currentTimeMillis()
        val model = ReviewViewModel(
            reviews, WordRepository(database), settings, filter = { ReviewFilter { it.starred } }, withNew = { false }, audio = audio,
        ).also { owned += it }
        model.start()
        waitFor(model) { it.card?.expression == "猫" }
        assertEquals(1, model.state.value.remaining)
        model.reveal()
        model.gotIt()
        waitFor(model) { it.card == null && !it.loading }
        assertEquals(2, model.state.value.dueToday)

        model.reviewToday()
        waitFor(model) { it.card != null }
        assertEquals(2, model.state.value.remaining)
        assertEquals(0, model.state.value.dueToday)
    }

    @Test
    fun aPersonsRecordingIsPlayedWhereThereIsOne_elseTheVoice() {
        runBlocking { word("猫", "ねこ", 1.0) }
        var found: File? = File("neko.aac")
        val asked = mutableListOf<Triple<String, String, Boolean>>()
        val model = ReviewViewModel(
            ReviewRepository(database), WordRepository(database), settings, audio = audio,
            recordingOf = { expression, reading, online -> found.also { asked += Triple(expression, reading, online) } },
        ).also { owned += it }
        model.start()
        waitFor(model) { it.card != null }
        model.speakWord()
        waitFor(model) { it.speaking == ReviewSpeaking.NONE }
        found = null
        model.speakWord()
        waitFor(model) { it.speaking == ReviewSpeaking.NONE }
        assertEquals(listOf("recording:neko.aac", "word:ねこ"), audio.played.toList().map { it.substringBefore(":null") })
        assertEquals(Triple("猫", "ねこ", true), asked.first())
    }

    @Test
    fun aDecksRecordingsPictureAndTranslationComeWithItsWord() {
        runBlocking { word("猫", "ねこ", 1.0) }
        fun model(sentence: String): ReviewViewModel {
            val card = DeckCard("猫", "ねこ", "cat", sentence, 0, 1, "I like cats.")
            val extras = DeckExtras("Core", card, File("cat.webp"), File("word.mp3"), File("sentence.mp3"))
            return ReviewViewModel(
                ReviewRepository(database), WordRepository(database), settings, audio = audio,
                extras = { expression, _ -> extras.takeIf { expression == "猫" } },
            ).also { owned += it }
        }
        val model = model("猫が好き。")
        model.start()
        val card = waitFor(model) { it.card != null }.card!!
        assertEquals("cat.webp", card.picture?.name)
        assertEquals("I like cats.", card.sentenceMeaning)
        model.speakWord()
        model.speakSentence()
        audio.recordingProblem = VoiceProblem.FAILED
        model.speakSentence()
        assertEquals(listOf("recording:word.mp3", "recording:sentence.mp3", "sentence:猫が好き。:null"), audio.played.toList())

        // The reader's own sentence shows: the deck's translation and recording of another one don't belong to it.
        val other = model("猫はどこ。")
        other.start()
        val own = waitFor(other) { it.card != null }.card!!
        assertEquals("猫が好き。", own.sentence?.text)
        assertEquals("", own.sentenceMeaning)
        assertNull(own.sentenceRecording)
        assertEquals("word.mp3", own.wordRecording?.name)
    }
}
