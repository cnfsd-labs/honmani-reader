package app.honmani.reader.known

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.anki.AnkiProgress
import app.honmani.reader.anki.DeckProgress
import app.honmani.reader.anki.DeckWord
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.dictionary.DictionaryImporter
import app.honmani.reader.data.dictionary.index
import app.honmani.reader.data.dictionary.writeZip
import app.honmani.reader.data.difficulty.LexiconLoader
import app.honmani.reader.data.difficulty.LexiconSources
import app.honmani.reader.data.review.Grade
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.words.KnownBatchRepository
import app.honmani.reader.data.words.KnownCandidate
import app.honmani.reader.data.words.KnownSource
import app.honmani.reader.data.words.KnownUndo
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordScheduler
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.lookup.DictionaryLookup
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class KnownWordsTest {
    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var database: HonmaniDatabase
    private lateinit var known: KnownWords

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            HonmaniDatabase::class.java,
        ).allowMainThreadQueries().build()
        val lookup = DictionaryLookup(database.dictionaryDao(), database.termDao(), database.termMetaDao(), database.kanjiDao())
        known = KnownWords(
            resolver = KnownWordResolver(lookup),
            batches = KnownBatchRepository(database),
            frequencyDictionary = {
                LexiconSources.frequencyOf(database.dictionaryDao().enabledReady()) { database.difficultyDao().hasFrequencies(it.id) }
                    ?.let { it.id to it.title }
            },
            hasWordDictionary = { database.dictionaryDao().enabledReady().any { it.termCount > 0 } },
            topWords = { dictionary, maxRank ->
                database.difficultyDao().topFrequencies(dictionary, maxRank.toDouble()).map { RankedWord(it.expression, it.reading, LexiconLoader.isKanaRank(it.display)) }
            },
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    /** Each row is expression, reading, rules, score, gloss. */
    private suspend fun install(title: String, vararg rows: List<Any>) {
        val bank = rows.withIndex().joinToString(",", "[", "]") { (i, row) ->
            val (expression, reading, rules, score, gloss) = row
            """["$expression","$reading","","$rules",$score,["$gloss"],${i + 1},""]"""
        }
        val files = mapOf("index.json" to index(title), "term_bank_1.json" to bank)
        DictionaryImporter(database).import(writeZip(temp.root, files, "$title.zip"))
    }

    private suspend fun jmdict() = install(
        "JMdict",
        listOf("食べる", "たべる", "v1", 10, "to eat"),
        listOf("高い", "たかい", "adj-i", 10, "high"),
        listOf("猫", "ねこ", "", 10, "cat"),
        listOf("の", "の", "prt", 10, "of"),
        listOf("帰る", "かえる", "v5", 10, "to return"),
        listOf("変える", "かえる", "v1", 10, "to change"),
        listOf("犬", "いぬ", "", 10, "dog"),
    )

    /** A rank of [word]; [kana] marks it as the rank of the word written in kana, as Jiten does ("45" plus the mark). */
    private suspend fun jiten(vararg ranks: Triple<String, String, Int>, kana: Set<Int> = emptySet()) {
        val rows = ranks.joinToString(",", "[", "]") { (word, reading, rank) ->
            val shown = if (rank in kana) "$rank\u32D5" else "$rank"
            """["$word","freq",{"reading":"$reading","frequency":{"value":$rank,"displayValue":"$shown"}}]"""
        }
        val files = mapOf("index.json" to index("Jiten", extra = ",\"frequencyMode\":\"rank-based\""), "term_meta_bank_1.json" to rows)
        DictionaryImporter(database).import(writeZip(temp.root, files, "jiten.zip"))
    }

    private suspend fun statusOf(expression: String) =
        database.backupDao().words().first { it.expression == expression }.status

    @Test
    fun aWordListIsMatchedByFormReadingAndInflection_namesAndStrangersAreCounted() = runTest {
        jmdict()
        install("JMnedict", listOf("山田", "やまだ", "surname", 0, "Yamada (surname)"))
        val list = WordListParser.parse("# my words\n食べた\nねこ\n帰る\tかえる\n山田\nzzz\n")

        val plan = known.planWordList("words.txt", list)

        assertEquals(listOf("食べる", "猫", "帰る"), plan.resolved.words.map { it.expression })
        assertEquals("to eat", plan.resolved.words[0].gloss)
        assertEquals(listOf("zzz"), plan.resolved.unmatched)
        assertEquals(1, plan.resolved.names)
        assertEquals(3, plan.change.created)
    }

    @Test
    fun aGivenReadingPicksThatHomophone_otherwiseTheCommonOneAloneWhenMeaningsDiffer() = runTest {
        jmdict()
        val asked = known.planWordList("l", WordListParser.parse("変える\tかえる\n")).resolved.words
        assertEquals(listOf("変える" to "かえる"), asked.map { it.expression to it.reading })

        // Reading-only text with two different words behind it: one of them, never both.
        val byReading = known.planWordList("l", WordListParser.parse("かえる\n")).resolved.words
        assertEquals(1, byReading.size)
    }

    @Test
    fun confirmedWordListIsOneBatchThatUndoRemoves() = runTest {
        jmdict()
        val plan = known.planWordList("words.txt", WordListParser.parse("食べる\n猫\n"))

        val (id, change) = known.confirm(plan)

        assertEquals(2, change.created)
        assertEquals(WordStatus.LEARNED, statusOf("食べる"))
        assertEquals(KnownSource.WORD_LIST, database.knownBatchDao().batch(id!!)!!.source)
        assertEquals(2, known.batches.undo(id).removed)
        assertTrue(database.backupDao().words().isEmpty())
    }

    @Test
    fun topNTakesTheMostCommonWords_particlesIn_namesOut() = runTest {
        jmdict()
        install("JMnedict", listOf("山田", "やまだ", "surname", 0, "Yamada (surname)"))
        jiten(Triple("の", "の", 1), Triple("山田", "やまだ", 2), Triple("猫", "ねこ", 3), Triple("zzz", "zzz", 4), Triple("犬", "いぬ", 5), Triple("高い", "たかい", 900))

        val result = known.planTopN(4) as TopNResult.Ready

        assertEquals("Jiten", result.dictionary)
        assertEquals(listOf("の", "猫"), result.plan.resolved.words.map { it.expression })
        assertEquals(1, result.plan.resolved.names)
        assertEquals(listOf("zzz"), result.plan.resolved.unmatched)
        assertEquals(KnownSource.TOP_N, result.plan.source)
        assertEquals("4", result.plan.detail)
    }

    @Test
    fun topNWithoutAFrequencyDictionaryAsksForOne() = runTest {
        jmdict()

        assertEquals(TopNResult.Missing(MissingDictionary.FREQUENCY), known.planTopN(500))
        assertEquals(MissingDictionary.FREQUENCY, known.missingDictionary())
    }

    @Test
    fun aFrequencyListWithoutAWordDictionaryAsksForWords_notForTheListAgain() = runTest {
        jiten(Triple("の", "の", 1), Triple("猫", "ねこ", 2))

        assertEquals(MissingDictionary.WORDS, known.missingDictionary())
        assertEquals(TopNResult.Missing(MissingDictionary.WORDS), known.planTopN(500))
        assertNull(known.prepareQuiz())

        jmdict()
        assertNull(known.missingDictionary())
        assertTrue(known.planTopN(500) is TopNResult.Ready)
    }

    @Test
    fun anAnkiDeckUpgradesWhatWasLookedUp_addsTheRestAsNew_andSkipsWhatIsKnown() = runTest {
        jmdict()
        WordRepository(database).record(LookedUpWord("猫", "ねこ", "cat", "猫", "猫だ。", 0))
        known.confirm(known.planWordList("l", WordListParser.parse("犬\n")))

        val plan = known.planDeck("Core", listOf("猫", "犬", "食べる", "qqq").map { WantedWord(it) }, skippedNotes = 2)

        assertEquals(1, plan.change.created)
        assertEquals(1, plan.change.upgraded)
        assertEquals(1, plan.change.unchanged)
        assertEquals(listOf("qqq"), plan.resolved.unmatched)
        assertEquals(2, plan.skipped)
        val (id, _) = known.confirm(plan)
        assertEquals(KnownSource.ANKI_DECK, database.knownBatchDao().batch(id!!)!!.source)
        assertEquals(WordStatus.LEARNED, statusOf("猫"))
    }

    @Test
    fun aStudiedDeckBringsKnownWords_andThoseBeingLearnedWithTheirProgress_andCanBeUndone() = runTest {
        jmdict()
        val words = listOf(DeckWord(1, "猫"), DeckWord(2, "犬"), DeckWord(3, "食べる"), DeckWord(4, "高い"))
        val progress = DeckProgress(known = setOf(1), learning = mapOf(2L to AnkiProgress(8.0, 3), 4L to AnkiProgress(2.0, 0)))
        val every = known.planDeck("Core", words.map { WantedWord(it.form) }, skippedNotes = 0)
        val reviews = ReviewRepository(database)

        val plan = known.planStudied(every, words, progress)
        assertEquals(1, plan.change.created)
        assertEquals(2, plan.change.learning)
        assertEquals(1, plan.leftOut)

        // Still Anki's to review: marked as in Anki, no card here.
        val (inAnki, _) = known.confirm(plan)
        val dog = database.wordDao().find("犬", "いぬ")!!
        assertEquals(WordStatus.LEARNING, dog.status)
        assertEquals(2L, dog.ankiNoteId)
        assertEquals(WordScheduler.ANKI, dog.scheduler)
        assertNull(reviews.card(dog.id))
        assertEquals(WordStatus.LEARNED, statusOf("猫"))
        assertEquals(3, known.batches.undo(inAnki!!).removed)
        assertNull(database.wordDao().find("犬", "いぬ"))

        // Honmani's from now on: a card that goes on where Anki was.
        val (here, _) = known.confirm(plan) { reviews.carriedOver(it.stability, it.dueInDays) }
        val moved = database.wordDao().find("犬", "いぬ")!!
        val card = reviews.card(moved.id)!!
        assertNull(moved.ankiNoteId)
        assertEquals(8.0, card.stability, 0.0)
        assertEquals(3, reviews.daysUntil(card.due))
        assertEquals(1, reviews.dueCount())
        // A word reviewed since is the reader's own now.
        reviews.record(moved.id, Grade.GOOD)
        assertEquals(KnownUndo(removed = 2, leftAlone = 1), known.batches.undo(here!!))
    }

    @Test
    fun aDeckThatWasNeverStudiedBringsNothingByItself() = runTest {
        jmdict()
        val words = listOf(DeckWord(1, "猫"), DeckWord(2, "犬"))
        val every = known.planDeck("Mining", words.map { WantedWord(it.form) }, skippedNotes = 0)
        val plan = known.planStudied(every, words, DeckProgress(known = emptySet(), learning = emptyMap()))
        assertEquals(0, plan.change.changed + plan.change.learning)
        assertEquals(2, plan.leftOut)
    }

    @Test
    fun twoWordsWrittenAlikeKeepTheirOwnProgress() = runTest {
        install("JMdict", listOf("辛い", "からい", "", 10, "spicy"), listOf("辛い", "つらい", "", 9, "painful"), listOf("猫", "ねこ", "", 10, "cat"))
        // The same word twice in the deck, once in kana: the better known note counts.
        val words = listOf(DeckWord(1, "辛い", "からい"), DeckWord(2, "辛い", "つらい"), DeckWord(3, "ねこ"), DeckWord(4, "猫", "ねこ"))
        val every = known.planDeck("Core", words.map { WantedWord(it.form, it.reading) }, skippedNotes = 0)

        val plan = known.planStudied(every, words, DeckProgress(known = setOf(1, 4), learning = emptyMap()))

        assertEquals(setOf("からい", "ねこ"), plan.resolved.words.map { it.reading }.toSet())
        assertEquals(1, plan.leftOut)
    }

    @Test
    fun quizPlanTakesTheCutoffWords_dropsDontKnowAnswers_addsKnownBeyondTheCutoff() = runTest {
        jmdict()
        jiten(Triple("の", "の", 1), Triple("猫", "ねこ", 2), Triple("犬", "いぬ", 3), Triple("食べる", "たべる", 4), Triple("高い", "たかい", 900))
        val cat = QuizQuestion(2, KnownCandidate("猫", "ねこ", "cat"))
        val tall = QuizQuestion(900, KnownCandidate("高い", "たかい", "high"))

        val result = known.planQuiz(4, listOf(cat to false, tall to true)) as TopNResult.Ready

        assertEquals(listOf("の", "犬", "食べる", "高い"), result.plan.resolved.words.map { it.expression })
        assertEquals(KnownSource.QUIZ, result.plan.source)
        assertEquals("4", result.plan.detail)
        val (id, change) = known.confirm(result.plan)
        assertEquals(4, change.created)
        assertEquals(KnownSource.QUIZ, database.knownBatchDao().batch(id!!)!!.source)
        assertEquals(4, known.batches.undo(id).removed)
    }

    private suspend fun kanaWords() {
        install(
            "JMdict",
            listOf("此処", "ここ", "", 10, "here"),
            listOf("是", "これ", "", 10, "this"),
            listOf("猫", "ねこ", "", 10, "cat"),
        )
        // The kana rows of a Jiten list come with the kanji rows; the kana rank is marked.
        jiten(Triple("ここ", "ここ", 1), Triple("此処", "ここ", 1), Triple("これ", "これ", 2), Triple("是", "これ", 2), Triple("猫", "ねこ", 3), kana = setOf(1, 2))
    }

    private suspend fun knownKeys(result: TopNResult) =
        (result as TopNResult.Ready).plan.resolved.words.map { it.expression }

    @Test
    fun aWordRankedInKanaIsAskedInKana_andKnowingItMarksTheKanaSpellingToo() = runTest {
        kanaWords()
        val cat = QuizQuestion(3, KnownCandidate("猫", "ねこ", "cat"))
        val here = QuizQuestion(1, KnownCandidate("此処", "ここ", "here"), usuallyKana = true)

        assertEquals("猫", cat.shown)
        assertEquals("ここ", here.shown)
        assertEquals(listOf("猫"), cat.marked.map { it.expression })
        assertEquals(listOf("此処" to "ここ", "ここ" to "ここ"), here.marked.map { it.expression to it.reading })
        assertEquals("here", here.marked.last().gloss)

        val (id, _) = known.confirm((known.planQuiz(1, listOf(here to true)) as TopNResult.Ready).plan)

        // A book that writes ここ is matched by the word ここ, one that writes 此処 by the other.
        assertEquals(WordStatus.LEARNED, statusOf("ここ"))
        assertEquals(WordStatus.LEARNED, statusOf("此処"))
        assertEquals(2, known.batches.undo(id!!).removed)
    }

    @Test
    fun dontKnowDropsBothSpellings_andTheTopWordsGetTheKanaSpellingToo() = runTest {
        kanaWords()
        val here = QuizQuestion(1, KnownCandidate("此処", "ここ", "here"), usuallyKana = true)

        val all = knownKeys(known.planQuiz(5, emptyList()))
        val without = knownKeys(known.planQuiz(5, listOf(here to false)))
        val top = knownKeys(known.planTopN(5))

        assertEquals(listOf("此処", "ここ", "是", "これ", "猫"), all)
        assertEquals(listOf("是", "これ", "猫"), without)
        assertEquals(all, top)
    }

    @Test
    fun theQuizAsksTheRanksMarkedKanaInKana() = runTest {
        install("JMdict", listOf("此処", "ここ", "", 10, "here"))
        val ranks = (1..700).map { Triple("此処", "ここ", it) }
        jiten(*ranks.toTypedArray(), kana = ranks.map { it.third }.toSet())

        val setup = known.prepareQuiz(kotlin.random.Random(1))!!

        assertEquals(1, setup.questions.size)
        assertEquals("ここ", setup.questions.single().shown)
        assertEquals(listOf("此処", "ここ"), setup.questions.single().marked.map { it.expression })
    }

    @Test
    fun theQuizAsksOnlyTheBestRankedReadingOfAWrittenForm() = runTest {
        install(
            "JMdict",
            listOf("女性", "じょせい", "", 10, "woman"),
            listOf("女性", "にょしょう", "", 10, "lady"),
            listOf("猫", "ねこ", "", 10, "cat"),
        )
        // じょせい ranks above the first asked rank; にょしょう fills the ranks the draws land on.
        val ranks = (1..5).map { Triple("女性", "じょせい", it) } +
            (30..100).map { Triple("猫", "ねこ", it) } +
            (101..700).map { Triple("女性", "にょしょう", it) }
        jiten(*ranks.toTypedArray())

        val setup = known.prepareQuiz(kotlin.random.Random(1))!!

        assertEquals(listOf("猫"), setup.questions.map { it.word.expression })
    }

    @Test
    fun readingsOfOneRank_areAskedWithTheDictionarysFirst() = runTest {
        install(
            "JMdict",
            listOf("今日", "きょう", "", 10, "today"),
            listOf("今日", "こんち", "", 2, "today"),
        )
        // Jiten ranks both alike, the rare reading first.
        jiten(*(1..600).flatMap { listOf(Triple("今日", "こんち", it), Triple("今日", "きょう", it)) }.toTypedArray())

        val setup = known.prepareQuiz(kotlin.random.Random(1))!!

        assertEquals(listOf("今日" to "きょう"), setup.questions.map { it.word.expression to it.word.reading })
    }

    @Test
    fun theQuizAsksContentWordsOnly_eachWithItsOwnRank() = runTest {
        // JMdict-style: the word classes are the definition tags.
        val rows = listOf(
            listOf("の", "の", "prt", "of"),
            listOf("猫", "ねこ", "n", "cat"),
            listOf("には", "には", "prt conj", "in"),
            listOf("食べる", "たべる", "v1 vt", "to eat"),
            listOf("んです", "んです", "exp", "it is that"),
            listOf("きれい", "きれい", "adj-na n", "pretty"),
        )
        val bank = rows.withIndex().joinToString(",", "[", "]") { (i, row) ->
            val (expression, reading, tags, gloss) = row
            """["$expression","$reading","$tags","",10,["$gloss"],${i + 1},""]"""
        }
        DictionaryImporter(database).import(writeZip(temp.root, mapOf("index.json" to index("JMdict"), "term_bank_1.json" to bank), "JMdict.zip"))
        val ranks = (1..700).map { Triple(rows[it % rows.size][0] as String, rows[it % rows.size][1] as String, it) }
        jiten(*ranks.toTypedArray())

        val setup = known.prepareQuiz(kotlin.random.Random(1))!!

        val asked = setup.questions.map { it.word.expression }
        assertTrue("asked $asked", asked.isNotEmpty() && asked.all { it in setOf("猫", "食べる", "きれい") })
        for (question in setup.questions) assertEquals(ranks[question.rank - 1].first, question.word.expression)
    }

    @Test
    fun quizNeedsAFrequencyDictionaryWithEnoughWords() = runTest {
        jmdict()
        assertNull(known.prepareQuiz())
        jiten(Triple("の", "の", 1), Triple("猫", "ねこ", 2))
        assertNull(known.prepareQuiz())
    }
}
