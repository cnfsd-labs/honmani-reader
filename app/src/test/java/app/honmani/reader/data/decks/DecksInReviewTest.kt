package app.honmani.reader.data.decks

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.review.DeckStanding
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.NewWords
import app.honmani.reader.data.review.ReviewFilter
import app.honmani.reader.data.review.ReviewLimit
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.review.ReviewRules
import app.honmani.reader.data.review.ReviewSession
import app.honmani.reader.data.review.ScopeCount
import app.honmani.reader.data.settings.NewOrder
import app.honmani.reader.data.words.KnownBatchRepository
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.known.KnownWordResolver
import app.honmani.reader.lookup.DictionaryLookup
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Words of an Anki deck added to Honmani: how they come in, take turns with the reader's own and leave again. */
@RunWith(RobolectricTestRunner::class)
class DecksInReviewTest {
    @get:Rule
    val temp = TemporaryFolder()

    @get:Rule
    val fixedUpdateClock = app.honmani.reader.data.merge.FixedUpdateClock()

    private val zone = ZoneId.of("Europe/Berlin")
    private var now = LocalDateTime.of(2026, 5, 1, 12, 0).atZone(zone).toInstant().toEpochMilli()
    private lateinit var database: HonmaniDatabase
    private lateinit var store: DeckStore
    private lateinit var reviews: ReviewRepository
    private lateinit var words: WordRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HonmaniDatabase::class.java).allowMainThreadQueries().build()
        store = DeckStore(File(temp.root, "decks")) { now }
        reviews = ReviewRepository(database, now = { now }, zone = { zone }, decks = store)
        words = WordRepository(database, now = { now })
    }

    @After
    fun tearDown() = database.close()

    private fun card(word: String) = DeckCard(word, "よみ", "meaning of $word", "これは${word}です。", 3, 3 + word.length, "This is $word.")

    private suspend fun deck(name: String, vararg cards: String): StudyDeck = store.add(name) { cards.map(::card) }.also { now += 1 }

    private suspend fun own(expression: String, rank: Double) = database.wordDao().insert(
        WordEntity(
            expression = expression, reading = "よみ", gloss = "g", lookupCount = 1, firstLookedUpAt = now, lastLookedUpAt = now,
            rankKey = rank, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
        ),
    )

    private fun session(newPerDay: Int) = ReviewSession(reviews, words, newPerDay, now = { now })

    private suspend fun ReviewSession.rest(): List<String> {
        val seen = ArrayList<String>()
        while (current != null) {
            seen += current!!.word.expression
            answer(Grade.GOOD)
        }
        return seen
    }

    @Test
    fun ownWordsAndDecksTakeTurnsAndTheDeckKeepsItsOrder() = runTest {
        deck("Core", "一", "二", "三")
        own("猫", 1.0)
        own("犬", 2.0)
        assertEquals(3, reviews.sessionSize(ReviewLimit.NO_LIMIT, 3, true))
        assertEquals(3, reviews.observeNewAvailable(flowOf(3)).first())
        assertEquals(listOf("犬", "一", "猫"), session(3).also { it.start() }.rest())
        assertEquals(0, reviews.observeNewAvailable(flowOf(3)).first())
        // Only what came up became one of the reader's words.
        assertNull(words.find("二", "よみ"))
    }

    @Test
    fun aWordTwoDecksHaveComesFromTheChosenOne() = runTest {
        deck("Core", "一")
        val second = store.add("Novel") { listOf(card("一").copy(gloss = "the novel's meaning")) }
        val filter = ReviewFilter(decks = true, early = false, deck = second.id) { it.expression == "一" }
        assertEquals("the novel's meaning", reviews.introduceNew(5, filter).single().word.gloss)
        assertEquals(listOf(emptySet<String>(), setOf(card("一").key)), listOf("Core", "Novel").map { name -> store.all().first { it.name == name }.started })
    }

    @Test
    fun anIgnoredOrBuriedNewCardLeavesItsDecksPlace() = runTest {
        val core = deck("Core", "一", "二", "三", "四")
        store.setNewPerDay(core.id, 1)
        val first = session(5).also { it.start() }.current!!.word
        assertEquals("一", first.expression)
        assertEquals(1, reviews.observeNewAvailable(flowOf(5)).first())
        words.setIgnored(first.id, true)
        assertEquals(1, reviews.observeNewAvailable(flowOf(5)).first())
        assertEquals(1, reviews.sessionSize(ReviewLimit.NO_LIMIT, 5, true))
        val second = session(5).also { it.start() }.current!!.word
        assertEquals("二", second.expression)
        reviews.bury(second.id)
        assertEquals(1, reviews.sessionSize(ReviewLimit.NO_LIMIT, 5, true))
    }

    @Test
    fun aWordCalledKnownIsNotAskedAgainSoon_andUndoBringsItsReviewBack() = runTest {
        val id = own("猫", 1.0)
        val session = session(5).also { it.start() }
        session.answer(Grade.GOOD)
        now += 40 * 86_400_000L
        assertEquals(1, reviews.dueCount())
        val before = database.reviewDao().find(id)!!
        val byHand = WordRepository(database, onCalledKnown = { word, known -> if (known) reviews.calledKnown(word, 21) else reviews.calledLearning(word) }, now = { now })
        byHand.markKnown(id)
        assertEquals(0, reviews.dueCount())
        byHand.markLearning(id)
        assertEquals(1, reviews.dueCount())
        assertEquals(before.stability, database.reviewDao().find(id)!!.stability, 0.0)
    }

    @Test
    fun aDeckWordComesWithItsSentenceAndIsNoLookup() = runTest {
        deck("Core", "一")
        val session = session(5).also { it.start() }
        val word = session.current!!.word
        assertEquals("meaning of 一", word.gloss)
        assertEquals(0, word.lookupCount)
        val sentence = words.latestLookups(word.id).single()
        assertEquals("これは一です。" to "Core", sentence.sentence to sentence.bookTitle)
        assertEquals(LookupOrigin.PREPARE, sentence.origin)
    }

    @Test
    fun aWordLeftUnansweredIsStillTheDecksTurn() = runTest {
        deck("Core", "一", "二")
        own("猫", 1.0)
        session(2).start()
        // Nothing was answered: the same two again, not further ones of the deck.
        assertEquals(listOf("猫", "一"), session(2).also { it.start() }.rest())
        assertNull(words.find("二", "よみ"))
    }

    @Test
    fun aSavedOrDeletedWordDoesNotComeBackAsNew() = runTest {
        deck("Core", "一", "二", "三")
        own("二", 1.0).also { words.markLearned(it) }
        val session = session(1).also { it.start() }
        assertEquals("一", session.current!!.word.expression)
        session.removeWord()
        assertNull(words.find("一", "よみ"))
        assertEquals(listOf("三"), session(5).also { it.start() }.rest())
        // After a restart of the app too.
        assertEquals(setOf("一", "三"), DeckStore(File(temp.root, "decks")) { now }.all().single().started.mapTo(HashSet()) { it.substringBefore('\u0000') })
    }

    @Test
    fun aDecksScopeTakesItsWordsOnlyAndNoneEarly() = runTest {
        val deck = deck("Core", "一", "二", "三", "四")
        own("猫", 1.0)
        val filter = ReviewFilter(score = { word -> deck.place(word)?.let { -it.toDouble() } ?: -99.0 }, decks = true, early = false) {
            deck.card(WordRepository.key(it.expression, it.reading)) != null
        }
        assertEquals(ScopeCount(due = 0, more = 2, later = 2), reviews.pool(2).count(filter.decks, filter.early, filter.accepts))
        // Taken by a session but not answered: still to come, in both places.
        val opened = session(2).also { it.start(filter) }
        assertEquals(DeckStanding(known = 0, learning = 0, waiting = 4, total = 4), reviews.observeDeckProgress(deck).first())
        opened.answer(Grade.GOOD)
        assertEquals(DeckStanding(known = 0, learning = 1, waiting = 3, total = 4), reviews.observeDeckProgress(deck).first())
        assertEquals(ScopeCount(due = 0, more = 1, later = 2), reviews.pool(2).count(filter.decks, filter.early, filter.accepts))
        assertEquals(listOf("二"), opened.rest())
        // In review now and not due: a deck is not a place to review early.
        assertEquals(emptyList<String>(), session(2).also { it.start(filter) }.rest())
        now += 3 * ReviewRules.DAY_MS
        assertEquals(ScopeCount(due = 2, more = 2, later = 0), reviews.pool(2).count(filter.decks, filter.early, filter.accepts))
        assertEquals(DeckStanding(known = 0, learning = 2, waiting = 2, total = 4), reviews.observeDeckProgress(deck).first())
    }

    @Test
    fun theStarredScopeStartsNoDeckWord() = runTest {
        deck("Core", "一")
        session(5).start(ReviewFilter { it.starred })
        assertNull(words.find("一", "よみ"))
        assertEquals(ScopeCount(0, 0), reviews.pool(5).count { it.starred })
    }

    @Test
    fun moreNewWordsTodayOnRequestOnly() = runTest {
        deck("Core", "猫", "犬", "鳥", "魚", "馬")
        assertEquals(listOf("猫", "犬"), session(2).apply { start() }.rest())
        assertEquals(NewWords(0, 3), reviews.observeNew(flowOf(2)).first())
        assertEquals("no new words wanted", NewWords(0, 0), reviews.observeNew(flowOf(0)).first())
        val starvedScope = reviews.pool(2).count(decks = true) { it.lastBookTitle == "Core" }
        assertEquals("what the limit holds back is counted", 3, starvedScope.later)

        reviews.learnMoreToday(2, 2)
        assertEquals(NewWords(2, 1), reviews.observeNew(flowOf(2)).first())
        assertEquals(listOf("鳥", "魚"), session(2).apply { start(withNew = true) }.rest().filter { it == "鳥" || it == "魚" })

        now += ReviewRules.DAY_MS
        assertEquals("tomorrow the limit counts again", 2, reviews.newLeftToday(2))
    }

    @Test
    fun aDeckWordKnownAlreadyIsNeverAsked() = runTest {
        val deck = deck("Core", "猫", "犬")
        own("犬", 1.0)
        reviews.knowDeckWord(deck, deck.cards[0])
        reviews.knowDeckWord(deck, deck.cards[1])
        assertEquals(mapOf(deck.cards[0].key to WordStatus.LEARNED, deck.cards[1].key to WordStatus.LEARNED), reviews.observeDeckWords(deck).first())
        assertNull("not one learned today", database.wordDao().find("猫", "よみ")!!.learnedAt)
        assertEquals(emptyList<String>(), session(10).apply { start() }.rest())
    }

    @Test
    fun removingADeckKeepsItsStartedWords() = runTest {
        val deck = deck("Core", "一", "二")
        session(1).also { it.start() }.rest()
        store.remove(deck.id)
        assertEquals(emptyList<StudyDeck>(), store.decks.first())
        assertFalse(deck.dir.exists())
        assertEquals(WordStatus.LEARNING, words.find("一", "よみ")?.status)
        assertEquals(0, reviews.observeNewAvailable(flowOf(5)).first())
    }

    @Test
    fun aPausedDeckGivesNoNewWords_unlessItIsChosenItself() = runTest {
        val core = deck("Core", "一", "二")
        store.setPaused(core.id, true)
        assertEquals(emptyList<String>(), session(5).also { it.start() }.rest())
        assertEquals(0, reviews.observeNewAvailable(flowOf(5)).first())
        assertTrue("kept in the files", DeckStore(File(temp.root, "decks")).all().single().paused)
        assertEquals(listOf("一", "二"), session(5).also { it.start(ReviewFilter(decks = true) { true }) }.rest())
        store.setPaused(core.id, false)
        assertEquals(false, store.all().single().paused)
    }

    @Test
    fun aDeckGivesNoMoreThanItsOwnNumberADay() = runTest {
        val core = deck("Core", "一", "二", "三", "四")
        deck("Other", "猫", "犬")
        store.setNewPerDay(core.id, 2)
        assertEquals(NewWords(4, 2), reviews.observeNew(flowOf(10)).first())
        assertEquals(4, reviews.sessionSize(10, 10, withNew = true))
        val session = session(10).also { it.start() }
        // Taken but not answered: the same words again, not more.
        assertEquals(NewWords(4, 2), reviews.observeNew(flowOf(10)).first())
        assertEquals(listOf("一", "猫", "二", "犬"), session.rest())
        assertEquals("the day's limit has room, the deck's has none", NewWords(0, 2), reviews.observeNew(flowOf(10)).first())
        assertEquals("kept in the files", 2, DeckStore(File(temp.root, "decks")).all().first { it.name == "Core" }.options.newPerDay)

        reviews.learnMoreToday(4, 2)
        assertEquals("asked for more today", listOf("三", "四"), session(4).also { it.start() }.rest().filter { it in listOf("三", "四") })
        now += ReviewRules.DAY_MS
        store.setNewPerDay(core.id, null)
        assertEquals(null, store.all().first { it.name == "Core" }.options.newPerDay)
    }

    @Test
    fun aBackupBringsTheDecksBackWhereTheyWere() = runTest {
        val core = deck("Core", "一", "二", "三")
        store.setNewPerDay(core.id, 1)
        session(1).also { it.start() }.rest()
        val saved = store.backup()
        val other = DeckStore(File(temp.root, "elsewhere"), now = { now })
        other.restore(saved + saved.map { it.copy(content = it.content.copy(name = "Second")) })
        other.restore(saved)
        val back = DeckStore(File(temp.root, "elsewhere")).all()
        assertEquals(setOf("Core", "Second"), back.map { it.name }.toSet())
        val again = back.first { it.name == "Core" }
        assertEquals(listOf("一", "二", "三"), again.cards.map { it.expression })
        assertEquals(1, again.started.size)
        assertEquals(1, again.options.newPerDay)
    }

    @Test
    fun aDeckPausedByAnEarlierVersionStaysPaused() = runTest {
        val core = deck("Core", "一")
        File(core.dir, "options.json").delete()
        File(core.dir, "paused").createNewFile()
        assertTrue(DeckStore(File(temp.root, "decks")).all().single().paused)
        store.setPaused(core.id, false)
        assertFalse(DeckStore(File(temp.root, "decks")).all().single().paused)
    }

    @Test
    fun severalWordsLeaveTheReviewsAtOnce() = runTest {
        own("犬", 1.0)
        own("猫", 2.0)
        val ids = listOf("犬", "猫").map { words.find(it, "よみ")!!.id }
        reviews.suspend(ids[0].also { reviews.introduce(it) })
        assertEquals("the other was out already", listOf(ids[1]), reviews.suspendAll(ids))
        assertEquals(emptyList<String>(), session(5).also { it.start() }.rest())
    }

    @Test
    fun ownWordsOrDecksCanComeFirst() = runTest {
        deck("Core", "一", "二")
        own("本", 1.0)
        own("机", 2.0)
        suspend fun first(order: NewOrder) =
            ReviewRepository(database, now = { now }, zone = { zone }, decks = store, newOrder = { order }).introduceNew(3).map { it.word.expression }
        assertEquals(listOf("机", "本", "一"), first(NewOrder.OWN_FIRST))
        assertEquals(listOf("一", "二"), first(NewOrder.DECKS_FIRST).take(2))
    }

    @Test
    fun aFailedImportLeavesNothing() = runTest {
        val failure = runCatching { store.add("Core") { media -> File(media, "0.mp3").writeText("x"); error("cancelled") } }
        assertTrue(failure.isFailure)
        assertEquals(emptyList<String>(), File(temp.root, "decks").list().orEmpty().toList())
    }

    /** An old-format file with a studied, a known and a new word, sound and a repeated word. */
    private fun apkg(): File {
        val collection = File(temp.root, "collection.anki2")
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(collection, null).use { db ->
            db.execSQL("CREATE TABLE col (id integer, crt integer, models text, decks text)")
            db.execSQL("CREATE TABLE notes (id integer PRIMARY KEY, mid integer, flds text)")
            db.execSQL("CREATE TABLE cards (id integer PRIMARY KEY, nid integer, did integer, type integer, queue integer, due integer, ivl integer)")
            val fields = listOf("Word", "Reading", "Meaning", "Audio", "Notes").mapIndexed { i, name -> """{"name":"$name","ord":$i}""" }
            val crt = now / 1000 - 100 * 86_400
            db.execSQL("INSERT INTO col VALUES (1, $crt, '{\"7\":{\"name\":\"Vocab\",\"flds\":$fields}}', '{\"2\":{\"name\":\"My deck\"}}')")
            fun note(id: Int, vararg values: String) = db.execSQL("INSERT INTO notes VALUES (?, 7, ?)", arrayOf<Any>(id, values.joinToString("\u001f")))
            note(1, "猫", "ねこ", "cat", "[sound:neko.mp3]", "purrs")
            note(2, "犬", "いぬ", "dog", "[sound:gone.mp3]", "barks")
            note(3, "鳥", "とり", "bird", "", "")
            note(4, "猫", "ねこ", "cat again", "", "")
            note(5, "Welcome!", "", "", "", "")
            db.execSQL("INSERT INTO cards VALUES (1,1,2,0,0,1,0), (2,2,2,2,2,105,10), (3,3,2,2,2,150,60), (4,4,2,0,0,4,0), (5,5,2,0,0,5,0)")
        }
        return File(temp.root, "deck.apkg").also { file ->
            ZipOutputStream(file.outputStream()).use { zip ->
                for ((name, bytes) in listOf("collection.anki2" to collection.readBytes(), "media" to """{"0":"neko.mp3"}""".toByteArray(), "0" to "sound".toByteArray())) {
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(bytes)
                }
            }
        }
    }

    @Test
    fun aDeckFileBringsWordsSoundAndProgress() = runTest {
        val lookup = DictionaryLookup(database.dictionaryDao(), database.termDao(), database.termMetaDao(), database.kanjiDao())
        val importer = DeckImporter(store, KnownWordResolver(lookup), KnownBatchRepository(database), { reviews.carriedOver(it.stability, it.dueInDays) }, { Long.MAX_VALUE })
        val file = apkg()
        suspend fun add() = AnkiPackage.open(file, temp.newFolder(), now).use { source ->
            val type = source.noteTypes.single()
            importer.import(source, type, DeckFields.guess(type.fieldNames, type.notes.map { it.fields }), source.name, withProgress = true, knownAfterDays = 30)
        }
        val result = add()
        assertNull("no deck of this name before", result.added)
        assertEquals("My deck", result.deck.name)
        // Studied ones first, the second 猫 is the same word, the welcome holds none.
        assertEquals(listOf("犬", "鳥", "猫"), result.deck.cards.map { it.expression })
        assertEquals(1, result.skipped)
        assertEquals("their notes in Anki", listOf(2L, 3L, 1L), result.deck.cards.map { it.ankiNote })
        assertEquals(1 to 1, result.known to result.learning)
        assertEquals(WordStatus.LEARNED, words.find("鳥", "とり")?.status)
        // What the second one says is not lost.
        assertEquals("cat; cat again", result.deck.cards.last().gloss)
        val dog = words.find("犬", "いぬ")!!
        assertEquals(5, reviews.daysUntil(reviews.card(dog.id)!!.due))
        assertEquals("barks", dog.note)
        val cat = store.extras("猫", "ねこ")!!
        assertEquals("sound", cat.wordAudio!!.readText())
        assertNull("the file lacks this sound", store.extras("犬", "いぬ")!!.wordAudio)
        assertEquals(listOf("猫"), session(5).also { it.start() }.rest())
        assertEquals("purrs", words.find("猫", "ねこ")?.note)
        now += 1
        assertEquals("the same deck again", 0, add().added)
    }
}
