package app.honmani.reader.ui.reader

import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.anki.AnkiResult
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.Glossary
import app.honmani.reader.data.dictionary.TermEntity
import app.honmani.reader.data.words.DeletedWord
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.LookupUndo
import app.honmani.reader.data.words.WordUndo
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.review.ReviewUndo
import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.review.PanelReviewUndo
import app.honmani.reader.lookup.Inflection
import app.honmani.reader.lookup.KanjiInfo
import app.honmani.reader.lookup.LookupEntry
import app.honmani.reader.lookup.LookupResult
import app.honmani.reader.lookup.RubySpan
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CompletableDeferred
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {
    private val dictionary =
        DictionaryEntity(id = 1, title = "JMdict", revision = "1", formatVersion = 3, importedAt = 0)
    private val pending = mutableMapOf<String, CompletableDeferred<LookupResult>>()
    private val recorded = mutableListOf<LookedUpWord>()
    private val kanji = mapOf(
        "食" to KanjiInfo("食", listOf("eat", "food"), listOf("ショク"), listOf("た.べる"), strokes = 9),
        "嘉" to KanjiInfo("嘉", listOf("applaud"), listOf("カ"), emptyList()),
    )
    private val viewModel = ReaderViewModel(
        lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
        compute = Dispatchers.Unconfined,
        recordLookup = { recorded += it; null },
        findBook = { ttuId -> ReadingBook(id = ttuId * 10, title = "Book $ttuId").takeIf { ttuId == 4L } },
        lookupKanji = { text -> kanji.filterKeys { it in text } },
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun tap(text: String) = TapLookup(text = text, sentence = text, sentenceOffset = 0)

    private fun entry(expression: String, source: String) = LookupEntry(
        term = TermEntity(
            id = expression.hashCode().toLong(),
            dictionaryId = 1,
            expression = expression,
            reading = READINGS[expression] ?: expression,
            definitionTags = null,
            rules = "v1",
            score = 0.0,
            glossary = Glossary.plain("""["to eat"]"""),
            sequence = 1,
            termTags = null,
        ),
        dictionary = dictionary,
        source = source,
        inflections = listOf(Inflection.STEM, Inflection.POLITE, Inflection.PAST),
        matchedExpression = true,
    )

    @Test
    fun tapShowsGroupedResults_andHighlightsTheMatch() {
        viewModel.onTap(tap("食べました。"))
        pending.getValue("食べました。").complete(LookupResult(listOf(entry("食べる", "食べました"))))

        val panel = viewModel.panel.value as LookupPanelState.Results
        assertEquals("食べる", panel.groups.single().expression)
        assertEquals(listOf("to eat"), panel.groups.single().sections.single().senses.single().glosses)
        assertEquals(5, panel.highlight.length)
    }

    @Test
    fun aShorterMatchLooksTheSameStartUpAgain_andMarksAndSavesIt() {
        val sentence = "食べました。"
        viewModel.onTap(TapLookup(text = sentence, sentence = sentence, sentenceOffset = 0, tapNumber = 7))
        pending.getValue(sentence).complete(LookupResult(listOf(entry("食べる", "食べました"), entry("食", "食"))))
        val first = viewModel.panel.value as LookupPanelState.Results
        assertTrue(first.canShorten)
        assertFalse(first.canLengthen)

        viewModel.changeMatch(longer = false)
        pending.getValue("食べまし").complete(LookupResult(listOf(entry("食べる", "食べまし"))))

        val panel = viewModel.panel.value as LookupPanelState.Results
        assertEquals(4, panel.highlight.length)
        // The mark answers the same tap, as a new lookup.
        assertEquals(7, panel.highlight.tapNumber)
        assertNotEquals(first.highlight.lookupId, panel.highlight.lookupId)
        assertEquals(panel.highlight, viewModel.highlight.value)
        assertTrue(panel.canLengthen)
        assertEquals(listOf("食べる", "食べる"), recorded.map { it.expression })
        assertEquals("食べまし", recorded.last().surface)
    }

    @Test
    fun aLongerMatchSkipsLengthsThatMatchNothingNew() {
        val sentence = "食べました。"
        viewModel.onTap(tap(sentence))
        pending.getValue(sentence).complete(LookupResult(listOf(entry("食", "食"), entry("食べる", "食べました"))))
        assertEquals(1, (viewModel.panel.value as LookupPanelState.Results).highlight.length)

        viewModel.changeMatch(longer = true)
        for (text in listOf("食べ", "食べま", "食べまし")) {
            pending.getValue(text).complete(LookupResult(listOf(entry("食", "食"))))
        }
        pending.getValue("食べました").complete(LookupResult(listOf(entry("食べる", "食べました"))))

        val panel = viewModel.panel.value as LookupPanelState.Results
        assertEquals(5, panel.highlight.length)
        assertEquals("食べる", panel.groups.first().expression)
        assertFalse(panel.canLengthen)
        assertTrue(panel.canShorten)
    }

    @Test
    fun aMatchThatFindsNothingHidesItsButton() {
        viewModel.onTap(tap("食べました。"))
        pending.getValue("食べました。").complete(LookupResult(listOf(entry("食べる", "食べました"))))

        viewModel.changeMatch(longer = false)
        pending.getValue("食べまし").complete(LookupResult(emptyList()))

        val panel = viewModel.panel.value as LookupPanelState.Results
        assertFalse(panel.canShorten)
        assertEquals(5, panel.highlight.length)
        assertEquals(listOf("食べる"), recorded.map { it.expression })
    }

    @Test
    fun aReferencedWordHasNoMatchButtons() {
        viewModel.onTap(tap("猫が"))
        pending.getValue("猫が").complete(LookupResult(listOf(entry("猫が", "猫が"))))
        viewModel.lookupWord("犬")
        pending.getValue("犬").complete(LookupResult(listOf(entry("犬", "犬"))))

        val panel = viewModel.panel.value as LookupPanelState.Results
        assertFalse(panel.canShorten)
        assertFalse(panel.canLengthen)
        assertEquals("猫が", panel.firstTap.text)
    }

    @Test
    fun theTappedSentenceCanBeReadAloud_andClosingThePanelStopsIt() {
        val read = mutableListOf<String>()
        var stopped = 0
        val gate = CompletableDeferred<Unit>()
        val model = ReaderViewModel(
            lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
            compute = Dispatchers.Unconfined,
            readAloud = { read += it; gate.await(); null },
            stopSpeaking = { stopped++ },
        )
        model.onTap(TapLookup(text = "猫だ。", sentence = "吾輩は猫だ。", sentenceOffset = 3))
        pending.getValue("猫だ。").complete(LookupResult(listOf(entry("猫", "猫"))))

        model.readSentence()
        assertEquals(listOf("吾輩は猫だ。"), read)

        model.dismiss()
        assertEquals(1, stopped)
        // The reading that was still preparing is cancelled.
        assertTrue(gate.isActive)
    }

    @Test
    fun aSentenceThatCannotBeReadIsReported() {
        val problems = mutableListOf<app.honmani.reader.anki.VoiceProblem>()
        val model = ReaderViewModel(
            lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
            compute = Dispatchers.Unconfined,
            readAloud = { app.honmani.reader.anki.VoiceProblem.NO_JAPANESE },
        )
        model.onTap(TapLookup(text = "猫", sentence = "猫", sentenceOffset = 0))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))

        val collected = kotlinx.coroutines.CoroutineScope(Dispatchers.Unconfined).launch {
            model.voiceProblems.collect { problems += it }
        }
        model.readSentence()
        collected.cancel()

        assertEquals(listOf(app.honmani.reader.anki.VoiceProblem.NO_JAPANESE), problems)
    }

    @Test
    fun aTapOnAGrammarWordShowsIt_butSavesNothing() {
        val particle = entry("の", "の").let { it.copy(term = it.term.copy(definitionTags = "prt", rules = "")) }
        viewModel.onTap(tap("の"))
        pending.getValue("の").complete(LookupResult(listOf(particle)))

        assertEquals("の", (viewModel.panel.value as LookupPanelState.Results).groups.single().expression)
        assertTrue(recorded.isEmpty())
        // Nothing saved, nothing to take back.
        assertNull(viewModel.countedTap.value)

        viewModel.onTap(tap("猫"))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))
        assertEquals(listOf("猫"), recorded.map { it.expression })
    }

    @Test
    fun aReferencedWordOpensInThePanel_andBackReturns() {
        viewModel.onTap(tap("猫"))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))

        viewModel.lookupWord("犬")
        pending.getValue("犬").complete(LookupResult(listOf(entry("犬", "犬"))))

        val panel = viewModel.panel.value as LookupPanelState.Results
        assertEquals("犬", panel.groups.single().expression)
        assertEquals("猫", panel.previous!!.groups.single().expression)
        // Only the word tapped in the book is saved.
        assertEquals(listOf("猫"), recorded.map { it.expression })

        assertTrue(viewModel.back())
        assertEquals("猫", (viewModel.panel.value as LookupPanelState.Results).groups.single().expression)
        assertFalse(viewModel.back())
    }

    @Test
    fun aReferencedWordShowsItsOwnMarks() {
        val model = ReaderViewModel(
            lookup = { text, _ -> LookupResult(listOf(entry(text, text))) },
            compute = Dispatchers.Unconfined,
            starredAmong = { words -> words.filter { it.first == "犬" }.map { WordRepository.key(it.first, it.second) }.toSet() },
            learnedAmong = { words -> words.filter { it.first == "猫" }.map { WordRepository.key(it.first, it.second) }.toSet() },
        )
        model.onTap(tap("猫"))
        model.lookupWord("犬")

        val panel = model.panel.value as LookupPanelState.Results
        assertEquals("犬", panel.groups.single().expression)
        assertEquals(setOf(WordRepository.key("犬", "いぬ")), panel.starred)
        assertEquals(emptySet<String>(), panel.learned)
    }

    @Test
    fun theKanjiOfTheWordsOpenInThePanel_andBackReturns() {
        viewModel.onTap(tap("食べました。"))
        pending.getValue("食べました。").complete(LookupResult(listOf(entry("食べる", "食べました"))))
        val results = viewModel.panel.value as LookupPanelState.Results
        assertEquals(setOf("食"), results.kanji.keys)

        viewModel.showKanji("食")

        val panel = viewModel.panel.value as LookupPanelState.Kanji
        assertEquals(listOf("eat", "food"), panel.kanji.meanings)
        // The word stays marked in the book.
        assertEquals(results.highlight, panel.highlight)
        assertTrue(viewModel.back())
        assertEquals(results, viewModel.panel.value)
    }

    @Test
    fun anAnkiAddThatEndsBehindAKanjiIsDoneWhenBackReturns() {
        val card = CompletableDeferred<AnkiResult>()
        val viewModel = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べました"))) },
            compute = Dispatchers.Unconfined,
            addCard = { card.await() },
            lookupKanji = { text -> kanji.filterKeys { it in text } },
        )
        viewModel.onTap(tap("食べました。"))
        viewModel.addToAnki((viewModel.panel.value as LookupPanelState.Results).groups.single())
        viewModel.showKanji("食")

        card.complete(AnkiResult.Added(1))
        assertTrue(viewModel.back())

        val panel = viewModel.panel.value as LookupPanelState.Results
        assertTrue(panel.addingToAnki.isEmpty())
        assertEquals(1, panel.inAnki.size)
    }

    @Test
    fun aCardJustAddedCanBeTakenOutOfAnkiAgain() = runTest {
        val takenBack = mutableListOf<Long>()
        var refuses = false
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べました"))) },
            compute = Dispatchers.Unconfined,
            addCard = { AnkiResult.Added(7) },
            takeBackCard = { _, _, note -> takenBack += note; !refuses },
        )
        model.onTap(tap("食べました。"))
        fun panel() = model.panel.value as LookupPanelState.Results
        model.addToAnki(panel().groups.single())
        assertEquals(1, panel().inAnki.size)
        model.undo(model.changes.first())
        assertEquals(listOf(7L), takenBack)
        assertTrue(panel().inAnki.isEmpty())
        // Refused: it says so, and the word stays marked.
        refuses = true
        model.addToAnki(panel().groups.single())
        model.undo(model.changes.first())
        assertEquals(AnkiResult.NotTakenBack, model.ankiResults.first().second)
        assertEquals(1, panel().inAnki.size)
    }

    @Test
    fun aLookupThatThrowsShowsNothingFoundInsteadOfCrashing() {
        val viewModel = ReaderViewModel(
            lookup = { _, _ -> error("damaged glossary") },
            compute = Dispatchers.Unconfined,
        )

        viewModel.onTap(tap("猫"))

        assertEquals(LookupPanelState.NothingFound(tap("猫")), viewModel.panel.value)
    }

    @Test
    fun thePanelShowsBeforeTheAnkiCheckAndTheKanji_whichFollow() {
        val anki = CompletableDeferred<Set<String>>()
        val model = ReaderViewModel(
            lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
            compute = Dispatchers.Unconfined,
            recordLookup = { recorded += it; null },
            findBook = { null },
            lookupKanji = { text -> kanji.filterKeys { it in text } },
            inAnki = { anki.await() },
        )
        model.onTap(tap("食べました。"))
        pending.getValue("食べました。").complete(LookupResult(listOf(entry("食べる", "食べました"))))

        val first = model.panel.value as LookupPanelState.Results
        assertEquals("食べる", first.groups.single().expression)
        assertEquals(emptySet<String>(), first.inAnki)

        anki.complete(setOf(WordRepository.key("食べる", "たべる")))
        val filled = model.panel.value as LookupPanelState.Results
        assertEquals(setOf(WordRepository.key("食べる", "たべる")), filled.inAnki)
        assertEquals(setOf("食"), filled.kanji.keys)
    }

    @Test
    fun dontCountTakesBackTheTapsLookupsAndClosesThePanel_butNotAStarredWord() {
        val undone = mutableListOf<LookupUndo>()
        val model = ReaderViewModel(
            lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
            compute = Dispatchers.Unconfined,
            recordLookup = { LookupUndo(WordUndo(1, WordRepository.key(it.expression, it.reading), null, 1, 1, emptyList()), null, null) },
            undoLookup = { undone += it },
            findBook = { null },
        )
        model.onTap(tap("食べました。"))
        pending.getValue("食べました。").complete(LookupResult(listOf(entry("食べる", "食べました"))))
        assertEquals(model.panel.value?.tap, model.countedTap.value)

        model.dontCount()
        assertNull(model.panel.value)
        assertNull(model.countedTap.value)
        assertEquals(1, undone.size)

        model.dontCount()
        assertEquals("nothing more to take back", 1, undone.size)

        // A word starred from the panel is the reader's choice: nothing is left to take back.
        model.onTap(tap("食べました。"))
        val group = (model.panel.value as LookupPanelState.Results).groups.single()
        model.setStarred(group, true)
        model.dontCount()
        assertNull(model.panel.value)
        assertEquals("the starred word stays", 1, undone.size)
    }

    @Test
    fun aShorterMatchTakesTheLongerWordsLookupBack_butNotAStarredOne() {
        val undone = mutableListOf<String>()
        val saved = mutableListOf<String>()
        val model = ReaderViewModel(
            lookup = { text, _ -> LookupResult(listOf(if (text.startsWith("洞穴")) entry("洞穴", "洞穴") else entry("洞", "洞"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = {
                saved += it.expression
                LookupUndo(WordUndo(1, WordRepository.key(it.expression, it.reading), null, 1, 1, emptyList()), null, null)
            },
            undoLookup = { undone += it.key.orEmpty() },
            findBook = { null },
        )
        model.onTap(tap("洞穴の"))
        model.changeMatch(longer = false)
        assertEquals(listOf("洞穴", "洞"), saved)
        assertEquals(1, undone.size)
        assertTrue(undone.single().startsWith("洞穴"))

        model.onTap(tap("洞穴の"))
        model.setStarred((model.panel.value as LookupPanelState.Results).groups.first(), true)
        model.changeMatch(longer = false)
        assertEquals("the starred word stays", 1, undone.size)
    }

    @Test
    fun undoingDontCountRecordsTheLookupAgain() = runTest {
        val recorded = mutableListOf<LookedUpWord>()
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べました"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = {
                recorded += it
                LookupUndo(WordUndo(1, WordRepository.key(it.expression, it.reading), null, 1, 1, emptyList()), null, null)
            },
            findBook = { ReadingBook(7, "本") },
        )
        model.onBookChanged(3)
        model.onTap(tap("食べました。"))
        model.dontCount()
        val change = model.changes.first()
        assertEquals("食べる", change.expression)
        assertEquals(1, recorded.size)

        model.undo(change)
        assertEquals(2, recorded.size)
        assertEquals("the same word, sentence and book", recorded[0], recorded[1])
        assertEquals(7L, recorded[1].bookId)
    }

    @Test
    fun dontCountIsOfferedForATapThatChangedNothing_andTakesBackALookupSavedAfterIt() {
        val undone = mutableListOf<LookupUndo>()
        val saving = CompletableDeferred<LookupUndo?>()
        var repeat = true
        val model = ReaderViewModel(
            lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
            compute = Dispatchers.Unconfined,
            recordLookup = { if (repeat) null else saving.await() },
            undoLookup = { undone += it },
            findBook = { null },
        )
        // A repeat tap (same word and sentence soon after) saves nothing, but the panel still offers it.
        model.onTap(tap("食べました。"))
        pending.getValue("食べました。").complete(LookupResult(listOf(entry("食べる", "食べました"))))
        assertEquals(model.panel.value?.tap, model.countedTap.value)
        model.dontCount()
        assertNull(model.panel.value)
        assertEquals(0, undone.size)

        // "Don't save this lookup" before the lookup is saved takes it back once it is.
        repeat = false
        model.onTap(tap("食べました。"))
        model.dontCount()
        saving.complete(LookupUndo(WordUndo(1, WordRepository.key("食べる", "たべる"), null, 1, 1, emptyList()), null, null))
        assertEquals(1, undone.size)
    }

    @Test
    fun anotherResultCanBeSavedInsteadOfTheFirst() {
        val undone = mutableListOf<String?>()
        val words = mutableSetOf<String>()
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("歯", "は"), entry("葉", "は")).map { it.copy(inflections = emptyList()) }) },
            compute = Dispatchers.Unconfined,
            recordLookup = {
                val key = WordRepository.key(it.expression, it.reading)
                words += key
                LookupUndo(WordUndo(words.size.toLong(), key, null, 1, 1, emptyList()), null, null)
            },
            undoLookup = { undone += it.key; it.key?.let(words::remove) },
            savedAmong = { asked -> asked.map { WordRepository.key(it.first, it.second) }.filterTo(HashSet()) { it in words } },
        )
        model.onTap(tap("はがおちる。"))
        val first = model.panel.value as LookupPanelState.Results
        val (tooth, leaf) = first.groups.map { WordRepository.key(it.expression, it.reading) }
        assertEquals(setOf(tooth), first.saved)

        model.saveInstead(first.groups[1])

        assertEquals(listOf<String?>(tooth), undone)
        assertEquals(setOf(leaf), (model.panel.value as LookupPanelState.Results).saved)
        // "Don't save this lookup" takes the chosen word back.
        model.dontCount()
        assertEquals(emptySet<String>(), words)
    }

    @Test
    fun starringAWordShowsAtOnceAndSavesTheWordFirst() {
        val stars = mutableListOf<Triple<String, String, Boolean>>()
        val saved = mutableSetOf<String>()
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べました"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = { saved += it.expression; null },
            starredAmong = { words -> words.map { WordRepository.key(it.first, it.second) }.toSet() },
            saveStar = { e, r, starred -> stars += Triple(e, r, starred && e in saved) },
        )
        model.onTap(tap("食べました。"))
        val group = (model.panel.value as LookupPanelState.Results).groups.single()
        // The word list says it is starred already.
        assertEquals(setOf(WordRepository.key("食べる", "たべる")), (model.panel.value as LookupPanelState.Results).starred)

        model.setStarred(group, false)

        assertEquals(emptySet<String>(), (model.panel.value as LookupPanelState.Results).starred)
        assertEquals(listOf(Triple("食べる", "たべる", false)), stars)
        model.setStarred(group, true)
        assertEquals(setOf(WordRepository.key("食べる", "たべる")), (model.panel.value as LookupPanelState.Results).starred)
        assertEquals(Triple("食べる", "たべる", true), stars.last())
    }

    @Test
    fun aKanjiNoWordStartsWithShowsTheKanji() {
        viewModel.onTap(tap("嘉兵衛"))
        pending.getValue("嘉兵衛").complete(LookupResult(emptyList()))

        val panel = viewModel.panel.value as LookupPanelState.Kanji
        assertEquals("嘉", panel.kanji.character)
        assertEquals(1, panel.highlight!!.length)
        assertFalse(viewModel.back())

        viewModel.onTap(tap("ほげ"))
        pending.getValue("ほげ").complete(LookupResult(emptyList()))
        assertTrue(viewModel.panel.value is LookupPanelState.NothingFound)
    }

    @Test
    fun aNewTapReplacesASlowerEarlierOne() {
        viewModel.onTap(tap("食べ"))
        viewModel.onTap(tap("猫"))
        pending.getValue("猫").complete(LookupResult(emptyList()))
        // The first lookup finishing late must not overwrite the newer panel.
        pending.getValue("食べ").complete(LookupResult(listOf(entry("食べる", "食べ"))))

        assertEquals(LookupPanelState.NothingFound(tap("猫")), viewModel.panel.value)
    }

    @Test
    fun eachLookupGetsItsOwnHighlight() {
        viewModel.onTap(tap("食べる"))
        pending.getValue("食べる").complete(LookupResult(listOf(entry("食べる", "食べる"))))
        val first = (viewModel.panel.value as LookupPanelState.Results).highlight
        pending.remove("食べる")

        viewModel.onTap(tap("食べる"))
        pending.getValue("食べる").complete(LookupResult(listOf(entry("食べる", "食べる"))))
        val second = (viewModel.panel.value as LookupPanelState.Results).highlight

        // Same word and length, but a new tap: the book must be marked again.
        assertEquals(first.length, second.length)
        assertNotEquals(first, second)
    }

    @Test
    fun theHighlightEchoesTheTapNumber() {
        viewModel.onTap(tap("猫").copy(tapNumber = 5))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))

        assertEquals(5, viewModel.highlight.value?.tapNumber)
    }

    @Test
    fun withoutDictionariesThePanelSaysSo() {
        viewModel.onTap(tap("猫"))
        pending.getValue("猫").complete(LookupResult(emptyList(), dictionariesAvailable = false))

        assertEquals(LookupPanelState.NoDictionaries(tap("猫")), viewModel.panel.value)
    }

    @Test
    fun theBookMarksTheWordBeforeThePanelIsBuilt_andTheMarkFollowsThePanel() {
        // Runs the work sent off the main thread one step at a time: the lookup, then the grouping.
        val compute = object : CoroutineDispatcher() {
            val steps = ArrayDeque<Runnable>()

            override fun dispatch(context: CoroutineContext, block: Runnable) {
                steps.addLast(block)
            }
        }
        val viewModel = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べました"))) },
            compute = compute,
            recordLookup = { null },
            lookupKanji = { text -> kanji.filterKeys { it in text } },
        )
        viewModel.onTap(tap("食べました。"))
        compute.steps.removeFirst().run()

        // Found: the mark goes to the book while the panel's results are still being grouped.
        assertEquals(5, viewModel.highlight.value?.length)
        assertNull(viewModel.panel.value)

        compute.steps.removeFirst().run()
        val results = viewModel.panel.value as LookupPanelState.Results
        assertEquals(results.highlight, viewModel.highlight.value)
        viewModel.showKanji("食")
        assertEquals(results.highlight, viewModel.highlight.value)
        viewModel.dismiss()
        assertNull(viewModel.highlight.value)
    }

    @Test
    fun theMenuOpensOverNoPanel_andCloseBookClosesItAndAsksTheReaderToLeave() = runTest {
        viewModel.onTap(tap("猫"))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))
        assertFalse(viewModel.menuOpen.value)

        viewModel.openMenu()
        assertTrue(viewModel.menuOpen.value)
        assertNull(viewModel.panel.value)
        viewModel.closeMenu()
        assertFalse(viewModel.menuOpen.value)

        val requests = mutableListOf<Unit>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.closeRequests.collect { requests += it } }
        viewModel.openMenu()
        viewModel.closeBook()
        assertFalse(viewModel.menuOpen.value)
        assertEquals(1, requests.size)
    }

    @Test
    fun dismissClosesThePanel_andCancelsALookupInFlight() {
        viewModel.onTap(tap("猫"))
        viewModel.dismiss()
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))

        assertNull(viewModel.panel.value)
    }

    @Test
    fun aLookupIsRecordedAsASavedWord_withTheOpenBook() {
        viewModel.onBookChanged(4)
        viewModel.onTap(TapLookup(text = "食べました。", sentence = "猫が食べました。", sentenceOffset = 2))
        pending.getValue("食べました。").complete(LookupResult(listOf(entry("食べる", "食べました"))))

        assertEquals(
            listOf(
                LookedUpWord(
                    expression = "食べる",
                    reading = "たべる",
                    gloss = "to eat",
                    surface = "食べました",
                    sentence = "猫が食べました。",
                    surfaceStart = 2,
                    bookId = 40,
                    bookTitle = "Book 4",
                ),
            ),
            recorded,
        )
    }

    @Test
    fun aLookupBeforeTheBookIsFound_waitsForItAndIsTiedToIt() {
        val found = CompletableDeferred<ReadingBook?>()
        val slow = ReaderViewModel(
            lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
            compute = Dispatchers.Unconfined,
            recordLookup = { recorded += it; null },
            findBook = { found.await() },
            lookupKanji = { emptyMap() },
        )
        slow.onBookChanged(4)
        slow.onTap(tap("猫"))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))
        assertEquals(0, recorded.size)

        found.complete(ReadingBook(id = 40, title = "Book 4"))

        assertEquals(40L, recorded.single().bookId)
        assertEquals("Book 4", recorded.single().bookTitle)
    }

    @Test
    fun aWordTappedJustBeforeTheReaderCloses_isStillSaved() {
        val saving = CompletableDeferred<Unit>()
        val app = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val store = ViewModelStore()
        val closing = ViewModelProvider(
            store,
            viewModelFactory {
                initializer {
                    ReaderViewModel(
                        lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
                        compute = Dispatchers.Unconfined,
                        recordLookup = { saving.await(); recorded += it; null },
                        findBook = { CompletableDeferred<ReadingBook?>().await() },
                        recordScope = app,
                    )
                }
            },
        )[ReaderViewModel::class.java]
        closing.onBookChanged(4)
        closing.onTap(tap("猫"))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))

        // Back: the reader's scope ends while the book is still being found and the word saved.
        store.clear()
        saving.complete(Unit)

        assertEquals(listOf("猫"), recorded.map { it.expression })
        assertNull(recorded.single().bookId)
        app.cancel()
    }

    @Test
    fun lookupsOutsideALibraryBook_orWithoutResults_areNotTiedToABook() {
        viewModel.onBookChanged(4)
        viewModel.onBookChanged(null)
        viewModel.onTap(tap("猫"))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))
        viewModel.onTap(tap("犬"))
        pending.getValue("犬").complete(LookupResult(emptyList()))

        assertEquals(listOf("猫"), recorded.map { it.expression })
        assertNull(recorded.single().bookId)
    }

    @Test
    fun aFailedRecordingDoesNotDisturbTheLookup() {
        val failing = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("猫", "猫"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = { error("disk full") },
        )

        failing.onTap(tap("猫"))

        assertEquals("猫", (failing.panel.value as LookupPanelState.Results).groups.single().expression)
    }

    @Test
    fun aSearchShowsWordsWithoutSaving_untilLearn() {
        val saved = mutableSetOf<String>()
        val search = ReaderViewModel(
            lookup = { text, _ -> pending.getOrPut(text) { CompletableDeferred() }.await() },
            compute = Dispatchers.Unconfined,
            recordLookup = { recorded += it; saved += WordRepository.key(it.expression, it.reading); null },
            origin = LookupOrigin.SEARCH,
            savedAmong = { words -> words.map { WordRepository.key(it.first, it.second) }.filterTo(HashSet()) { it in saved } },
        )
        val group = LookupGroups.from(LookupResult(listOf(entry("食べる", "taberu")))).single()

        search.showSearched(group)
        val panel = search.panel.value as LookupPanelState.Results
        assertEquals("食べる", panel.groups.single().expression)
        assertFalse(panel.canShorten)
        assertFalse(panel.canLengthen)
        assertTrue(panel.saved.isEmpty())
        // A tap in the panel's text (as from the lookup screen) saves nothing either.
        search.onTap(tap("食べる"))
        pending.getValue("食べる").complete(LookupResult(listOf(entry("食べる", "食べる"))))
        assertTrue(recorded.isEmpty())

        search.learn((search.panel.value as LookupPanelState.Results).groups.single())

        val word = recorded.single()
        assertEquals("食べる", word.expression)
        assertEquals("食べる", word.surface)
        assertEquals(LookupOrigin.SEARCH, word.origin)
        assertEquals(setOf(WordRepository.key("食べる", "たべる")), (search.panel.value as LookupPanelState.Results).saved)
        // A tap on it later, as in a review card's sentence, offers it no more.
        search.dismiss()
        search.onTap(tap("食べる"))
        assertEquals(setOf(WordRepository.key("食べる", "たべる")), (search.panel.value as LookupPanelState.Results).saved)
        assertEquals(1, recorded.size)
    }

    @Test
    fun aLongPressRecordsNothing_untilTheReaderSavesTheWord() {
        viewModel.onTap(tap("猫").copy(bySelection = true))
        pending.getValue("猫").complete(LookupResult(listOf(entry("猫", "猫"))))
        val panel = viewModel.panel.value as LookupPanelState.Results
        assertEquals("猫", panel.groups.single().expression)
        assertTrue(recorded.isEmpty())
        assertEquals(null, viewModel.countedTap.value)

        // A star saves the word, as for any match but the best one of a tap.
        viewModel.setStarred(panel.groups.single(), true)
        assertEquals(listOf("猫"), recorded.map { it.expression })

        // A plain tap on another word records as before.
        viewModel.onTap(tap("犬"))
        pending.getValue("犬").complete(LookupResult(listOf(entry("犬", "犬"))))
        assertEquals(listOf("猫", "犬"), recorded.map { it.expression })
    }

    /** Exceptions nobody caught in a launched coroutine (they would crash the app) while [block] runs. */
    private fun uncaughtDuring(block: () -> Unit): List<Throwable> {
        val caught = mutableListOf<Throwable>()
        val before = Thread.getDefaultUncaughtExceptionHandler()
        val thread = Thread.currentThread()
        val own = thread.uncaughtExceptionHandler
        thread.uncaughtExceptionHandler = Thread.UncaughtExceptionHandler { _, e -> caught += e }
        try {
            block()
        } finally {
            thread.uncaughtExceptionHandler = own
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
        return caught
    }

    private fun damagedAfterTheFirstLookup(broken: MutableSet<String>) = ReaderViewModel(
        lookup = { text, _ ->
            if (text in broken) error("damaged glossary")
            LookupResult(listOf(entry("食べる", text)).takeIf { text.startsWith("食べ") }.orEmpty())
        },
        compute = Dispatchers.Unconfined,
    )

    @Test
    fun aDamagedRowOnLongerOrShorter_leavesThePanelAsItWas() {
        val broken = mutableSetOf<String>()
        val model = damagedAfterTheFirstLookup(broken)
        model.onTap(tap("食べました。"))
        val before = model.panel.value as LookupPanelState.Results
        broken += setOf("食べ", "食べま", "食べまし", "食べました", "食べました。")

        val uncaught = uncaughtDuring {
            model.changeMatch(longer = true)
            model.changeMatch(longer = false)
        }

        assertEquals(emptyList<Throwable>(), uncaught)
        assertEquals(before, model.panel.value)
    }

    @Test
    fun aDamagedRowOnAReferencedWord_leavesThePanelAsItWas() {
        val broken = mutableSetOf<String>()
        val model = damagedAfterTheFirstLookup(broken)
        model.onTap(tap("食べる"))
        val before = model.panel.value
        broken += "食べ物"

        val uncaught = uncaughtDuring { model.lookupWord("食べ物") }

        assertEquals(emptyList<Throwable>(), uncaught)
        assertEquals(before, model.panel.value)
    }

    @Test
    fun aDamagedRowOnASearchedWord_showsNothingFound() {
        val model = damagedAfterTheFirstLookup(mutableSetOf("食べる"))

        model.showSearched("食べる", "たべる")

        assertEquals(
            LookupPanelState.NothingFound(TapLookup(text = "食べる", sentence = "", sentenceOffset = 0)),
            model.panel.value,
        )
    }

    @Test
    fun twoFailingStarsLeaveTheMarkAsSaved() {
        val gates = ArrayDeque<CompletableDeferred<Unit>>()
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べました"))) },
            compute = Dispatchers.Unconfined,
            saveStar = { _, _, _ -> CompletableDeferred<Unit>().also { gates += it }.await() },
        )
        model.onTap(tap("食べました。"))
        val group = (model.panel.value as LookupPanelState.Results).groups.single()
        val key = WordRepository.key("食べる", "たべる")

        model.setStarred(group, true)
        model.setStarred(group, false)
        gates.removeFirst().completeExceptionally(IllegalStateException("disk full"))
        gates.removeFirst().completeExceptionally(IllegalStateException("disk full"))

        // Nothing was saved, so the word is not starred.
        assertFalse(key in (model.panel.value as LookupPanelState.Results).starred)
    }

    @Test
    fun aFailingIgnoreIsTakenBackToTheSavedValue() {
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べました"))) },
            compute = Dispatchers.Unconfined,
            ignoredAmong = { words -> words.map { WordRepository.key(it.first, it.second) }.toSet() },
            saveIgnored = { _, _, _ -> error("disk full") },
        )
        model.onTap(tap("食べました。"))
        val group = (model.panel.value as LookupPanelState.Results).groups.single()
        val key = WordRepository.key("食べる", "たべる")
        assertTrue(key in (model.panel.value as LookupPanelState.Results).ignored)

        model.setIgnored(group, false)

        assertTrue(key in (model.panel.value as LookupPanelState.Results).ignored)
    }

    @Test
    fun aDueWord_offersItsReview_gradesWithTheTapsLookup_andUndoOffersItAgain() = runTest {
        val card = ReviewCardEntity(wordId = 1, due = 0, addedAt = 0)
        val tapLookup = LookupUndo(null, null, card)
        val asked = mutableListOf<LookupUndo?>()
        val graded = mutableListOf<Pair<Boolean, LookupUndo?>>()
        val undone = mutableListOf<PanelReviewUndo>()
        val review = PanelReviewUndo(1, ReviewUndo(card, 7), markedLearned = false, nextInDays = 3)
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べる"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = { tapLookup },
            dueInReview = { _, _, lookup -> asked += lookup; true },
            gradeReview = { _, _, gotIt, lookup -> graded += gotIt to lookup; review },
            undoReview = { undone += it },
        )
        model.onTap(tap("食べる"))
        val state = model.panel.value as LookupPanelState.Results
        val key = state.groups.single().let { WordRepository.key(it.expression, it.reading) }
        assertEquals("the check waits for the tap's own recording", listOf<LookupUndo?>(tapLookup), asked)
        assertEquals(key, state.due)

        model.reviewWord(state.groups.single(), gotIt = true)

        assertEquals(listOf<Pair<Boolean, LookupUndo?>>(true to tapLookup), graded)
        assertNull((model.panel.value as LookupPanelState.Results).due)
        val change = model.changes.first() as PanelChange.Reviewed
        assertEquals(3, change.undo.nextInDays)
        // Answered once: a second press does nothing.
        model.reviewWord(state.groups.single(), gotIt = false)
        assertEquals(1, graded.size)

        model.undo(change)
        assertEquals(listOf(review), undone)
        assertEquals(key, (model.panel.value as LookupPanelState.Results).due)
    }

    @Test
    fun markLearned_savesTheWordFirst_thenMovesItToKnown_andTellsTheReader() = runTest {
        val steps = mutableListOf<String>()
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べる"), entry("食べ物", "食べ"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = { steps += "record ${it.expression}"; null },
            saveLearned = { expression, _ -> steps += "learned $expression" },
        )
        model.onTap(tap("食べる"))
        steps.clear()
        val other = (model.panel.value as LookupPanelState.Results).groups[1]

        model.markLearned(other)

        assertEquals(listOf("record 食べ物", "learned 食べ物"), steps)
        assertTrue(WordRepository.key("食べ物", "たべもの") in (model.panel.value as LookupPanelState.Results).learned)
        assertEquals(PanelChange.Learned("食べ物", "たべもの"), model.changes.first())
        // Once known, the menu offers it no more: a second tap on it changes nothing.
        model.markLearned(other)
        assertEquals(2, steps.size)
    }

    @Test
    fun theTappedWordIsNotKnown_sinceItsLookupMovesItBackToLearning() {
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べる"), entry("食べ物", "食べ"))) },
            compute = Dispatchers.Unconfined,
            learnedAmong = { words -> words.map { WordRepository.key(it.first, it.second) }.toSet() },
        )

        model.onTap(tap("食べる"))

        assertEquals(setOf(WordRepository.key("食べ物", "たべもの")), (model.panel.value as LookupPanelState.Results).learned)
    }

    @Test
    fun aFailingMarkLearnedIsTakenBack() {
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べました"))) },
            compute = Dispatchers.Unconfined,
            saveLearned = { _, _ -> error("disk full") },
        )
        model.onTap(tap("食べました。"))
        val group = (model.panel.value as LookupPanelState.Results).groups.single()

        model.markLearned(group)

        assertTrue((model.panel.value as LookupPanelState.Results).learned.isEmpty())
    }

    @Test
    fun undoingMarkLearned_movesTheWordBackToLearning() = runTest {
        val steps = mutableListOf<String>()
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べる"), entry("食べ物", "食べ"))) },
            compute = Dispatchers.Unconfined,
            saveLearned = { expression, _ -> steps += "learned $expression" },
            saveLearning = { expression, reading -> steps += "learning $expression $reading" },
        )
        model.onTap(tap("食べる"))
        val other = (model.panel.value as LookupPanelState.Results).groups[1]
        val key = WordRepository.key("食べ物", "たべもの")
        model.markLearned(other)
        val change = model.changes.first()

        model.undo(change)

        assertEquals(listOf("learned 食べ物", "learning 食べ物 たべもの"), steps)
        assertFalse(key in (model.panel.value as LookupPanelState.Results).learned)
        // The menu offers it again.
        model.markLearned(other)
        assertEquals("learned 食べ物", steps.last())
    }

    @Test
    fun markLearned_ofTheTappedWord_waitsForTheTapsOwnRecording_soUndoKeepsTheWord() = runTest {
        // The first recording of a word in a sentence saves it; a second is the repeat and saves nothing.
        var saved = false
        val tapWritten = CompletableDeferred<Unit>()
        var calls = 0
        fun write(word: LookedUpWord): LookupUndo? {
            val created = !saved
            saved = true
            return if (created) LookupUndo(WordUndo(9, WordRepository.key(word.expression, word.reading), null, 1, 1, emptyList()), null, null) else null
        }
        val steps = mutableListOf<String>()
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("狐", "狐"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = {
                // The tap's own recording is slow (the book is still being found), as on a fresh book.
                if (++calls == 1) tapWritten.await()
                write(it)
            },
            undoLookup = { steps += "undo lookup ${it.key}" },
            saveLearned = { expression, _ -> steps += "learned $expression" },
            saveLearning = { expression, _ -> steps += "learning $expression" },
        )
        model.onTap(tap("狐"))
        val group = (model.panel.value as LookupPanelState.Results).groups.single()

        model.markLearned(group)
        tapWritten.complete(Unit)
        val change = model.changes.first() as PanelChange.Learned
        model.undo(change)

        // The tap saved the word; Undo moves it back to Learning and keeps it.
        assertNull(change.lookup)
        assertEquals(listOf("learned 狐", "learning 狐"), steps)
    }

    @Test
    fun undoingMarkLearned_ofAWordTheActionSaved_takesBackItsRecording_soTheWordIsGoneAgain() = runTest {
        val steps = mutableListOf<String>()
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べる"), entry("食べ物", "食べ"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = { LookupUndo(WordUndo(9, WordRepository.key(it.expression, it.reading), null, 1, 1, emptyList()), null, null) },
            undoLookup = { steps += "undo lookup ${it.key}" },
            saveLearned = { expression, _ -> steps += "learned $expression" },
            saveLearning = { expression, _ -> steps += "learning $expression" },
        )
        model.onTap(tap("食べる"))
        steps.clear()
        val other = (model.panel.value as LookupPanelState.Results).groups[1]
        val key = WordRepository.key("食べ物", "たべもの")
        model.markLearned(other)

        model.undo(model.changes.first())

        // The word had no row: undoing the action's own recording deletes it, nothing moves it to Learning.
        assertEquals(listOf("learned 食べ物", "undo lookup $key"), steps)
        val panel = model.panel.value as LookupPanelState.Results
        assertFalse(key in panel.learned)
        assertFalse(key in panel.saved)
    }

    @Test
    fun removeFromWords_deletesTheWord_andUndoPutsItBackAsItWas() = runTest {
        val key = WordRepository.key("食べる", "たべる")
        val saved = mutableSetOf(key)
        val word = WordEntity(id = 7, expression = "食べる", reading = "たべる", gloss = "eat", starred = true,
            lookupCount = 2, firstLookedUpAt = 1, lastLookedUpAt = 2, rankKey = 0.0, lastSentence = "", lastSurfaceStart = 0, lastSurfaceEnd = 0,
        )
        val deleted = DeletedWord(word, emptyList())
        var restored: DeletedWord? = null
        val search = ReaderViewModel(
            lookup = { _, _ -> LookupResult(emptyList()) },
            compute = Dispatchers.Unconfined,
            origin = LookupOrigin.SEARCH,
            savedAmong = { words -> words.map { WordRepository.key(it.first, it.second) }.filterTo(HashSet()) { it in saved } },
            starredAmong = { words -> words.map { WordRepository.key(it.first, it.second) }.filterTo(HashSet()) { it in saved } },
            deleteWord = { expression, reading -> deleted.takeIf { saved.remove(WordRepository.key(expression, reading)) } },
            restoreWord = { restored = it; saved += WordRepository.key(it.word.expression, it.word.reading) },
        )
        search.showSearched(LookupGroups.from(LookupResult(listOf(entry("食べる", "taberu")))).single())
        val group = (search.panel.value as LookupPanelState.Results).groups.single()
        assertTrue(key in (search.panel.value as LookupPanelState.Results).saved)

        search.removeWord(group)

        val panel = search.panel.value as LookupPanelState.Results
        assertFalse(key in panel.saved)
        assertFalse(key in panel.starred)
        assertTrue(saved.isEmpty())
        val change = search.changes.first()
        assertEquals("食べる", change.expression)

        search.undo(change)

        assertTrue(restored === deleted)
        val after = search.panel.value as LookupPanelState.Results
        assertTrue(key in after.saved)
        assertTrue(key in after.starred)
    }

    @Test
    fun removeFromWords_offersNothingForAWordNotSaved() {
        var deletes = 0
        val search = ReaderViewModel(
            lookup = { _, _ -> LookupResult(emptyList()) },
            compute = Dispatchers.Unconfined,
            origin = LookupOrigin.SEARCH,
            deleteWord = { _, _ -> deletes++; null },
        )
        search.showSearched(LookupGroups.from(LookupResult(listOf(entry("食べる", "taberu")))).single())

        search.removeWord((search.panel.value as LookupPanelState.Results).groups.single())

        assertEquals(0, deletes)
    }

    // A tap on 京 of 東京 under one reading, とうきょう: the bridge sends the text from 京 and the base.
    private val tapOnSecondKanji = TapLookup(
        text = "京へ行く。",
        sentence = "東京へ行く。",
        sentenceOffset = 1,
        tapNumber = 3,
        position = 101,
        rubyBase = TapLookup.RubyBase(before = "東", end = 1, reading = "とうきょう"),
    )

    private fun rubyModel(lookups: MutableList<Pair<String, List<RubySpan>>>, found: (String, List<RubySpan>) -> LookupResult) =
        ReaderViewModel(
            lookup = { text, ruby -> lookups += text to ruby; found(text, ruby) },
            compute = Dispatchers.Unconfined,
        )

    @Test
    fun aTapInsideARubyBaseLooksUpTheWholeBase_whenAWordMatchesItWithItsReading() {
        val lookups = mutableListOf<Pair<String, List<RubySpan>>>()
        val model = rubyModel(lookups) { text, _ ->
            if (text.startsWith("東京")) LookupResult(listOf(entry("東京", "東京").copy(matchesFurigana = true)))
            else LookupResult(listOf(entry("京", "京")))
        }
        model.onTap(tapOnSecondKanji)

        assertEquals(listOf("東京へ行く。" to listOf(RubySpan(0, 2, "とうきょう"))), lookups)
        val panel = model.panel.value as LookupPanelState.Results
        assertEquals("東京", panel.groups.first().expression)
        assertEquals(Highlight(panel.highlight.lookupId, 2, 3, fromRubyBase = true, learning = true), panel.highlight)
        assertEquals("東京へ行く。", panel.tap.text)
        assertEquals(0, panel.tap.sentenceOffset)
        assertEquals(100L, panel.tap.position)
    }

    @Test
    fun aTapInsideARubyBaseKeepsTheTappedCharacter_whenNoWordMatchesTheWholeBase() {
        val lookups = mutableListOf<Pair<String, List<RubySpan>>>()
        val model = rubyModel(lookups) { text, _ ->
            // Only 東 matches from the base start: shorter than the base.
            if (text.startsWith("東")) LookupResult(listOf(entry("東", "東").copy(matchesFurigana = true)))
            else LookupResult(listOf(entry("京", "京")))
        }
        model.onTap(tapOnSecondKanji)

        assertEquals(listOf("東京へ行く。", "京へ行く。"), lookups.map { it.first })
        val panel = model.panel.value as LookupPanelState.Results
        assertEquals("京", panel.groups.first().expression)
        assertFalse(panel.highlight.fromRubyBase)
        assertEquals(tapOnSecondKanji, panel.tap)
    }

    @Test
    fun aTapInsideARubyBaseKeepsTheTappedCharacter_whenTheReadingDisagrees() {
        val lookups = mutableListOf<Pair<String, List<RubySpan>>>()
        val model = rubyModel(lookups) { text, _ ->
            if (text.startsWith("東京")) LookupResult(listOf(entry("東京", "東京")))
            else LookupResult(listOf(entry("京", "京")))
        }
        model.onTap(tapOnSecondKanji)

        val panel = model.panel.value as LookupPanelState.Results
        assertEquals("京", panel.groups.first().expression)
        assertEquals(1, panel.highlight.length)
        assertFalse(panel.highlight.fromRubyBase)
    }

    /** A model that takes a word to begin at [start], with a dictionary of [words]. */
    private fun wordModel(start: Int?, vararg words: String) = ReaderViewModel(
        lookup = { text, _ -> LookupResult(words.filter(text::startsWith).sortedByDescending { it.length }.map { entry(it, it) }) },
        wordStart = { _, _ -> start },
        compute = Dispatchers.Unconfined,
    )

    private fun ReaderViewModel.found(): Pair<String, Highlight> =
        (panel.value as LookupPanelState.Results).let { it.groups.first().expression to it.highlight }

    @Test
    fun aTapInTheMiddleOfAWordLooksUpTheWord() {
        val model = wordModel(2, "はいりこんで", "りこん")
        model.onTap(TapLookup(text = "りこんで、", sentence = "下へはいりこんで、", sentenceOffset = 4, tapNumber = 3))

        val (word, mark) = model.found()
        assertEquals("はいりこんで", word)
        assertEquals(listOf(6, 2, 3), listOf(mark.length, mark.back, mark.tapNumber))
        assertEquals(2, (model.panel.value as LookupPanelState.Results).tap.sentenceOffset)
    }

    @Test
    fun aNameNobodyKnowsIsNamedFromItsStart() {
        val model = wordModel(0)
        model.onTap(TapLookup(text = "ョウフクインの", sentence = "ジョウフクインの", sentenceOffset = 1))
        assertEquals("ジョウフクインの", (model.panel.value as LookupPanelState.NothingFound).tap.text)
    }

    @Test
    fun aWordThatEndsBeforeTheTapIsPassedOver() {
        val model = wordModel(0, "はい", "りこん")
        model.onTap(TapLookup(text = "りこんで", sentence = "はいりこんで", sentenceOffset = 2))
        assertEquals("りこん" to 0, model.found().let { (word, mark) -> word to mark.back })
    }

    @Test
    fun theLastWordOfAPhraseIsMeantByItself() {
        val phrase = wordModel(0, "空の旅", "旅人")
        phrase.onTap(TapLookup(text = "旅人を", sentence = "空の旅人を", sentenceOffset = 2))
        assertEquals("旅人", phrase.found().first)
        // But 気 alone is not what 気にかける is about.
        val idiom = wordModel(0, "気にかける", "かけ")
        idiom.onTap(TapLookup(text = "かける", sentence = "気にかける", sentenceOffset = 2))
        assertEquals("気にかける", idiom.found().first)
    }

    @Test
    fun aLongPressTakesWhatItMarks() {
        val model = wordModel(0, "大学", "学")
        model.onTap(TapLookup(text = "学", sentence = "大学", sentenceOffset = 1, bySelection = true))
        assertEquals("学", model.found().first)
    }

    @Test
    fun aTapOnTheFirstCharacterOfARubyBaseIsLookedUpOnce() {
        val lookups = mutableListOf<Pair<String, List<RubySpan>>>()
        val model = rubyModel(lookups) { text, _ -> LookupResult(listOf(entry("東京", text.take(2)).copy(matchesFurigana = true))) }
        val ruby = listOf(RubySpan(0, 2, "とうきょう"))
        model.onTap(TapLookup(text = "東京へ", sentence = "東京へ", sentenceOffset = 0, ruby = ruby))

        assertEquals(listOf("東京へ" to ruby), lookups)
        assertFalse((model.panel.value as LookupPanelState.Results).highlight.fromRubyBase)
    }

    @Test
    fun listenUsesCorrectedFuriganaReadingWhenPresent() {
        val spoken = mutableListOf<String>()
        val model = ReaderViewModel(
            lookup = { _, _ ->
                LookupResult(
                    listOf(
                        entry("雨宮", "雨宮").let {
                            it.copy(term = it.term.copy(reading = "あめみや"))
                        },
                    ),
                )
            },
            compute = Dispatchers.Unconfined,
            furiganaAmong = { mapOf(WordRepository.key("雨宮", "あめみや") to "雨宮[あまみや]") },
            say = { _, reading -> spoken += reading; null },
        )
        model.onTap(tap("雨宮"))
        val group = (model.panel.value as LookupPanelState.Results).groups.single()

        model.listen(group)
        assertEquals(listOf("あまみや"), spoken)

        // Removing the correction falls back to the dictionary reading.
        model.setFurigana(group, "")
        model.listen(group)
        assertEquals(listOf("あまみや", "あめみや"), spoken)
    }

    @Test
    fun highlightMarksLearningOnlyForRecordedNonIgnoredWords() {
        var ignoredKeys = emptySet<String>()
        val model = ReaderViewModel(
            lookup = { text, _ ->
                if (text == "の") {
                    val particle = entry("の", "の")
                    LookupResult(listOf(particle.copy(term = particle.term.copy(definitionTags = "prt"))))
                } else {
                    LookupResult(listOf(entry("猫", "猫")))
                }
            },
            compute = Dispatchers.Unconfined,
            ignoredAmong = { ignoredKeys },
        )

        // Normal tap on a content word marks Learning immediately.
        model.onTap(tap("猫"))
        assertTrue(model.highlight.value!!.learning)

        // Long-press selection does not record or mark Learning.
        model.onTap(tap("猫").copy(bySelection = true))
        assertFalse(model.highlight.value!!.learning)

        // Grammar word does not record or mark Learning.
        model.onTap(tap("の"))
        assertFalse(model.highlight.value!!.learning)

        // Already-ignored word does not mark Learning.
        ignoredKeys = setOf(WordRepository.key("猫", "ねこ"))
        model.onTap(tap("猫"))
        assertFalse(model.highlight.value!!.learning)
    }

    @Test
    fun dismissingOldTapWhileNewTapLoads_doesNotCancelNewTap() = runTest {
        val secondReady = CompletableDeferred<LookupResult>()
        val model = ReaderViewModel(
            lookup = { text, _ ->
                if (text == "猫") LookupResult(listOf(entry("猫", "猫"))) else secondReady.await()
            },
            compute = Dispatchers.Unconfined,
        )
        val first = tap("猫").copy(tapNumber = 1)
        val second = tap("犬").copy(tapNumber = 2)
        model.onTap(first)
        assertEquals(first, model.panel.value?.tap)

        // Tap B starts loading while panel A is still shown; panel A's swipe-close finishes mid-load.
        model.onTap(second)
        model.dismiss(first)

        secondReady.complete(LookupResult(listOf(entry("犬", "犬"))))
        assertEquals(second, model.panel.value?.tap)
    }

    @Test
    fun openingReferencedWordBeforeEnrichmentFinishes_stillPopulatesRootMarks() = runTest {
        val ankiReady = CompletableDeferred<Set<String>>()
        val catKey = WordRepository.key("猫", "ねこ")
        val model = ReaderViewModel(
            lookup = { text, _ -> LookupResult(listOf(entry(text, text))) },
            compute = Dispatchers.Unconfined,
            inAnki = { words -> if ("猫" in words) ankiReady.await() else emptySet() },
            starredAmong = { words -> if (words.any { it.first == "猫" }) setOf(catKey) else emptySet() },
        )
        model.onTap(tap("猫"))
        // Immediately open a referenced word before the slow Anki check finishes.
        model.lookupWord("犬")
        assertEquals("犬", (model.panel.value as LookupPanelState.Results).groups.single().expression)

        ankiReady.complete(setOf(catKey))
        assertTrue(model.back())
        val root = model.panel.value as LookupPanelState.Results
        assertEquals("猫", root.groups.single().expression)
        assertTrue(catKey in root.inAnki)
        assertTrue(catKey in root.starred)
    }

    @Test
    fun rootEnrichmentLandingWhileReferencedWordIsLoading_isPreservedOnBack() = runTest {
        val rootAnkiReady = CompletableDeferred<Set<String>>()
        val refAnkiReady = CompletableDeferred<Set<String>>()
        val catKey = WordRepository.key("猫", "ねこ")
        val model = ReaderViewModel(
            lookup = { text, _ -> LookupResult(listOf(entry(text, text))) },
            compute = Dispatchers.Unconfined,
            inAnki = { words -> if ("猫" in words) rootAnkiReady.await() else refAnkiReady.await() },
            starredAmong = { words -> if (words.any { it.first == "猫" }) setOf(catKey) else emptySet() },
        )
        model.onTap(tap("猫"))
        model.lookupWord("犬")
        // Root enrichment finishes BEFORE the referenced word finishes loading.
        rootAnkiReady.complete(setOf(catKey))
        refAnkiReady.complete(emptySet())

        assertEquals("犬", (model.panel.value as LookupPanelState.Results).groups.single().expression)
        assertTrue(model.back())
        val root = model.panel.value as LookupPanelState.Results
        assertEquals("猫", root.groups.single().expression)
        assertTrue(catKey in root.inAnki)
        assertTrue(catKey in root.starred)
    }

    @Test
    fun multiWordSelectionAppendsLaterWordsRankedLower() = runTest {
        val model = ReaderViewModel(
            lookup = { text, _ ->
                when {
                    text.startsWith("今度") -> LookupResult(listOf(entry("今度", "今度")))
                    text.startsWith("学校") -> LookupResult(listOf(entry("学校", "学校")))
                    else -> LookupResult(emptyList())
                }
            },
            compute = Dispatchers.Unconfined,
        )
        model.onTap(tap("今度学校").copy(bySelection = true))
        val results = model.panel.value as LookupPanelState.Results
        assertEquals(listOf("今度", "学校"), results.groups.map { it.expression })
        assertEquals(2, results.highlight.length)
        assertEquals(2, results.longestMatch)
    }

    @Test
    fun panelActionsEmitExpectedTactileSounds() = runTest {
        val card = ReviewCardEntity(wordId = 1, due = 0, addedAt = 0)
        val tapLookup = LookupUndo(null, null, card)
        val review = PanelReviewUndo(1, ReviewUndo(card, 7), markedLearned = false, nextInDays = 3)
        val model = ReaderViewModel(
            lookup = { _, _ -> LookupResult(listOf(entry("食べる", "食べる"))) },
            compute = Dispatchers.Unconfined,
            recordLookup = { tapLookup },
            dueInReview = { _, _, _ -> true },
            gradeReview = { _, _, _, _ -> review },
            addCard = { AnkiResult.Added(1L) },
        )
        val sounds = mutableListOf<UiSound>()
        val collector = backgroundScope.launch(Dispatchers.Unconfined) { model.sounds.collect { sounds += it } }
        try {
            model.onTap(tap("食べる"))
            val group = (model.panel.value as LookupPanelState.Results).groups.single()

            model.setStarred(group, true)
            model.setStarred(group, false)
            model.addToAnki(group)
            model.markLearned(group)
            model.reviewWord(group, gotIt = true)

            assertEquals(
                listOf(UiSound.CONFIRM, UiSound.CONFIRM, UiSound.CONFIRM, UiSound.GOT_IT),
                sounds,
            )
        } finally {
            collector.cancel()
        }
    }
}

private val READINGS = mapOf("猫" to "ねこ", "食べ物" to "たべもの", "犬" to "いぬ", "食べる" to "たべる")
