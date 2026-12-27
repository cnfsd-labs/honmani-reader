package app.honmani.reader.anki

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.opds.CredentialCipher
import app.honmani.reader.platform.AndroidKeyValueStore
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.WordRepository
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AnkiSyncTest {
    private lateinit var database: HonmaniDatabase
    private lateinit var words: WordRepository
    private lateinit var settings: AnkiSettings
    private val anki = FakeAnki()
    private lateinit var sync: AnkiSync

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, HonmaniDatabase::class.java).allowMainThreadQueries().build()
        words = WordRepository(database)
        val cipher = object : CredentialCipher {
            override fun encrypt(plain: String) = plain

            override fun decrypt(encrypted: String) = encrypted
        }
        settings = AnkiSettings(AndroidKeyValueStore(context.getSharedPreferences("anki-sync-test", Context.MODE_PRIVATE)), cipher)
        sync = AnkiSync(anki, settings, words)
    }

    @After
    fun tearDown() {
        database.close()
    }

    private suspend fun save(expression: String, reading: String) {
        words.record(
            LookedUpWord(expression = expression, reading = reading, gloss = "g", surface = expression, sentence = expression, surfaceStart = 0),
        )
    }

    private suspend fun word(expression: String) = words.all.first().single { it.expression == expression }

    /** A Honmani card for the word, as the exporter writes its first two fields. */
    private fun card(expression: String, reading: String): Long {
        val type = anki.honmaniType()
        return anki.addNote(type, listOf(AnkiCard.escape(expression), AnkiCard.escape(reading)))
    }

    @Test
    fun ownNoteType_marksWordsByTheirWordAndReadingFields_andClearsDeletedCards() = runBlocking {
        save("名前", "なまえ")
        save("見当", "けんとう")
        save("猫", "ねこ")
        val fields = listOf("Hint", "Expression", "ExpressionReading", "MainDefinition")
        val type = anki.noteType("Lapis")
        anki.customFields[type] = fields
        settings.setCustomNoteType("Lapis", type, MappingPresets.guess(fields))
        anki.addNote(type, listOf("", "名前", "なまえ", "name"))
        // Same word, another reading: not this word's card.
        anki.addNote(type, listOf("", "猫", "びょう", "x"))
        val gone = anki.addNote(type, listOf("", "見当", "けんとう", "x"))
        words.setAnkiNote(word("見当").id, gone)
        anki.notes.remove(gone)

        val result = sync.check()

        assertEquals(AnkiCheck.Done(cleared = 1, marked = 1), result)
        assertEquals(1L, word("名前").ankiNoteId)
        assertNull(word("見当").ankiNoteId)
        assertNull(word("猫").ankiNoteId)
    }

    @Test
    fun ownNoteType_thatIsGone_isReportedNotCheckedAgainstHonmanisOwn() = runBlocking {
        save("名前", "なまえ")
        card("名前", "なまえ")
        settings.setCustomNoteType("Lapis", 5, FieldMapping(mapOf("Expression" to CardSource.WORD)))

        assertEquals(AnkiCheck.CustomUnusable("Lapis", CustomProblem.MISSING), sync.check())
        assertNull(word("名前").ankiNoteId)
    }

    @Test
    fun ownNoteType_storedIdOfAnotherName_isNotTrusted_afterARestoreChangedTheName() = runBlocking {
        val fieldsA = listOf("Front", "Back")
        val fieldsB = listOf("Expression", "Meaning")
        val a = anki.noteType("A")
        val b = anki.noteType("B")
        anki.customFields[a] = fieldsA
        anki.customFields[b] = fieldsB
        settings.setCustomNoteType("A", a, FieldMapping(mapOf("Front" to CardSource.WORD)))
        // A backup from another phone: name and mappings come back, the id stays.
        settings.setCustomNoteType("B", b, FieldMapping(mapOf("Expression" to CardSource.WORD)))
        settings.setNoteTypeId(CardStyle.CUSTOM, a)

        val found = resolveCustomNoteType(anki, settings)

        val ready = found as CustomResolution.Ready
        assertEquals(b, ready.type.id)
        assertEquals("B", ready.type.name)
        assertEquals(b, settings.noteTypeId(CardStyle.CUSTOM))
    }

    @Test
    fun ownNoteType_storedIdOfAnotherName_andNoNoteTypeOfTheName_isMissing() = runBlocking {
        val a = anki.noteType("A")
        anki.customFields[a] = listOf("Front")
        settings.setCustomNoteType("B", 77, FieldMapping(mapOf("Front" to CardSource.WORD)))
        settings.setNoteTypeId(CardStyle.CUSTOM, a)

        assertEquals(CustomResolution.Unusable("B", CustomProblem.MISSING), resolveCustomNoteType(anki, settings))
    }

    @Test
    fun clearsTheMarkOfACardDeletedInAnki_andKeepsOthers() = runBlocking {
        save("名前", "なまえ")
        save("見当", "けんとう")
        val kept = card("名前", "なまえ")
        val deleted = card("見当", "けんとう")
        words.setAnkiNote(word("名前").id, kept)
        words.setAnkiNote(word("見当").id, deleted)
        anki.notes.remove(deleted)

        val result = sync.check()

        assertEquals(AnkiCheck.Done(cleared = 1, marked = 0), result)
        assertEquals(kept, word("名前").ankiNoteId)
        assertNull(word("見当").ankiNoteId)
    }

    @Test
    fun marksAWordWhoseCardIsInAnkiButWasNotMarked() = runBlocking {
        save("名前", "なまえ")
        save("見当", "けんとう")
        val id = card("名前", "なまえ")

        val result = sync.check()

        assertEquals(AnkiCheck.Done(cleared = 0, marked = 1), result)
        assertEquals(id, word("名前").ankiNoteId)
        assertNull(word("見当").ankiNoteId)
    }

    @Test
    fun checkingFollowsTheChosenCardType() = runBlocking {
        save("名前", "なまえ")
        save("見当", "けんとう")
        val honmaniCard = card("名前", "なまえ")
        val sentenceCard = anki.addNote(
            anki.noteType(SentenceCard.NOTE_TYPE),
            listOf(AnkiCard.escape("見当"), AnkiCard.escape("けんとう")),
        )

        settings.setCardStyle(CardStyle.SENTENCE)
        assertEquals(AnkiCheck.Done(cleared = 0, marked = 1), sync.check())
        assertNull(word("名前").ankiNoteId)
        assertEquals(sentenceCard, word("見当").ankiNoteId)

        settings.setCardStyle(CardStyle.HONMANI)
        assertEquals(AnkiCheck.Done(cleared = 0, marked = 1), sync.check())
        assertEquals(honmaniCard, word("名前").ankiNoteId)
        // The mark of a card in the other note type stays: it is found by its id.
        assertEquals(sentenceCard, word("見当").ankiNoteId)
    }

    @Test
    fun aMarkedCardInAnotherNoteTypeStaysMarked() = runBlocking {
        save("名前", "なまえ")
        val other = anki.addNote(anki.noteType("Older Honmani"), listOf("名前", "なまえ"))
        words.setAnkiNote(word("名前").id, other)

        val result = sync.check()

        assertEquals(AnkiCheck.Done(cleared = 0, marked = 0), result)
        assertEquals(other, word("名前").ankiNoteId)
    }

    @Test
    fun saysWhenAnkiDroidIsMissingOrNotAllowed() = runBlocking {
        anki.installed = false
        assertEquals(AnkiCheck.NotInstalled, sync.check())
        anki.installed = true
        anki.permission = false
        assertEquals(AnkiCheck.NoPermission, sync.check())
    }

    @Test
    fun anAnkiDroidThatThrowsOrHasNoCollectionChangesNothing() = runBlocking {
        save("名前", "なまえ")
        words.setAnkiNote(word("名前").id, 99L)

        anki.decks.clear()
        assertTrue(sync.check() is AnkiCheck.Failed)

        anki.decks += "Default"
        anki.failure = IllegalStateException("provider gone")
        assertEquals(AnkiCheck.Failed("provider gone"), sync.check())
        assertEquals(99L, word("名前").ankiNoteId)
    }

    /** A note in [deck] of a note type with [names] as fields. */
    private fun deckNote(deck: String, type: String, names: List<String>, fields: List<String>) {
        val typeId = anki.noteType(type)
        anki.fieldNamesByType[typeId] = names
        anki.decks += deck
        anki.deckContents.getOrPut(deck) { mutableListOf() } += anki.addNote(typeId, fields)
    }

    @Test
    fun readsTheWordOfEachNoteOfADeck_usingTheExpressionField_andCountsNotesWithoutOne() = runBlocking {
        deckNote("Core", "Basic", listOf("Reading", "Expression"), listOf("なまえ", "名前"))
        deckNote("Core", "Basic", listOf("Reading", "Expression"), listOf("ねこ", "<b>猫</b>[ねこ]"))
        deckNote("Core", "Other", listOf("Back", "Front"), listOf("x", "大きい"))
        deckNote("Core", "Other", listOf("Back", "Front"), listOf("x", "<b>abc</b>"))

        val found = sync.deckWords("Core") as DeckWords.Found

        assertEquals(4, found.notes)
        assertEquals(listOf("名前", "猫", "大きい"), found.words.map { it.form })
        assertEquals(1, found.skipped)
    }

    @Test
    fun tellsHowFarTheReaderGotWithEachNote() = runBlocking {
        for (word in listOf("猫", "犬", "鳥", "魚", "馬", "牛")) deckNote("Core", "Basic", listOf("Word", "Reading"), listOf(word, "よみ"))
        val ids = anki.deckContents.getValue("Core")
        anki.cards!!.putAll(
            mapOf(
                ids[0] to Card(interval = 40, due = 12),
                ids[1] to Card(interval = 10, due = 3),
                ids[2] to Card(interval = 0, due = 0),
                ids[3] to Card(interval = 5, due = -9),
                ids[4] to Card(interval = 5, due = 2, suspended = true),
            ),
        )

        val found = sync.deckWords("Core") as DeckWords.Found

        assertEquals("よみ", found.words.first().reading)
        val progress = found.progress!!
        assertEquals(setOf(ids[0]), progress.known)
        assertEquals(setOf(ids[1], ids[2], ids[3]), progress.learning.keys)
        assertEquals(AnkiProgress(11.0, 3), progress.learning[ids[1]])
        assertEquals(AnkiProgress(1.0, 0), progress.learning[ids[2]])
        assertEquals(0, progress.learning.getValue(ids[3]).dueInDays)

        anki.cards = null
        assertNull((sync.deckWords("Core") as DeckWords.Found).progress)
    }

    @Test
    fun theWordIsFoundWhereExpressionHoldsTheSentence() {
        val names = listOf("Expression", "Meaning", "Vocab", "Reading")
        val notes = listOf(
            listOf("猫が好きです。", "I like cats", "猫", "ねこ"),
            listOf("今日は暑いですね。", "It is hot today", "暑い", "あつい"),
        )
        assertEquals(2, AnkiWords.wordField(names, notes))
        assertEquals(0, AnkiWords.wordField(names, notes.map { listOf(it[2]) + it.drop(1) }))
        assertEquals(1, AnkiWords.wordField(listOf("Expression", "Vocabulary-Kanji"), notes.map { listOf(it[0], it[2]) }))
        assertEquals(3, AnkiWords.readingField(names))
        assertEquals("ねこ", AnkiWords.kana("<b>ねこ</b>"))
        assertNull(AnkiWords.kana("猫"))
    }

    @Test
    fun anImportedDeckIsNoLongerOffered() = runBlocking {
        assertEquals(false, settings.knownFromAnkiOffered.value)

        sync.deckImported()

        assertEquals(true, settings.knownFromAnkiOffered.value)
    }

    @Test
    fun aDeckThatCannotBeReadIsReportedNotFaked() = runBlocking {
        anki.installed = false
        assertEquals(DeckWords.NotInstalled, sync.deckWords("Core"))
        anki.installed = true
        anki.permission = false
        assertEquals(DeckWords.NoPermission, sync.deckWords("Core"))
        anki.permission = true
        assertTrue(sync.deckWords("Missing") is DeckWords.Failed)
        anki.failure = IllegalStateException("denied")
        assertEquals(DeckWords.Failed("denied"), sync.deckWords("Core"))
    }

    @Test
    fun theWordIsTakenFromAFieldNamedLikeExpression_elseTheFirst() {
        assertEquals(1, AnkiWords.fieldIndex(listOf("Reading", "Expression", "Meaning")))
        assertEquals(2, AnkiWords.fieldIndex(listOf("Id", "Meaning", "単語")))
        assertEquals(0, AnkiWords.fieldIndex(listOf("A", "B")))
    }

    @Test
    fun extractsTheWordFromHtmlAndFurigana() {
        assertEquals("食べる", AnkiWords.extract("食[た]べる"))
        assertEquals("日本語", AnkiWords.extract(" 日本語[にほんご]"))
        assertEquals("取り扱う", AnkiWords.extract("<ruby>取<rt>と</rt></ruby>り<ruby>扱<rt>あつか</rt></ruby>う"))
        assertEquals("猫", AnkiWords.extract("<div><b>猫</b></div><div>ねこ</div>[sound:neko.mp3]"))
        assertEquals("猫", AnkiWords.extract("&nbsp;猫&nbsp;"))
        assertNull(AnkiWords.extract("[sound:a.mp3]"))
        assertNull(AnkiWords.extract("hello"))
    }

    private data class Card(val interval: Int, val due: Int, val suspended: Boolean = false)

    private class FakeAnki : AnkiApi {
        var installed = true
        var permission = true
        var failure: Exception? = null
        val decks = mutableListOf("Default")
        val notes = linkedMapOf<Long, AnkiNote>()
        private val types = linkedMapOf<Long, String>()
        private var nextId = 1L

        fun noteType(name: String): Long = types.entries.firstOrNull { it.value == name }?.key
            ?: (500L + types.size).also { types[it] = name }

        fun honmaniType() = noteType(AnkiCard.NOTE_TYPE)

        fun addNote(type: Long, fields: List<String>): Long {
            val id = nextId++
            notes[id] = AnkiNote(id, type, fields)
            return id
        }

        override fun packageName() = if (installed) "com.ichi2.anki" else null

        override fun hasPermission() = permission

        override fun noteTypeExists(id: Long) = id in types

        val customFields = mutableMapOf<Long, List<String>>()

        override fun noteTypes() = types.map { (id, name) -> AnkiNoteTypeInfo(id, name, customFields[id].orEmpty()) }

        override fun findNotes(noteType: Long, index: Int, value: String) =
            notes.values.filter { it.noteType == noteType && it.fields.getOrNull(index) == value }

        override fun findNoteType(name: String, fields: List<String>) = types.entries.firstOrNull { it.value == name }?.key

        override fun addNoteType(name: String, fields: List<String>, cardName: String, front: String, back: String, css: String) =
            noteType(name)

        override fun addField(noteType: Long, name: String) = true

        override fun cardFront(noteType: Long): String? = null

        override fun setCard(noteType: Long, cardName: String, front: String, back: String) = true

        override fun deck(name: String) = 1L

        override fun deckNames(): List<String> = decks

        override fun findNote(noteType: Long, first: String, second: String): Long? = null

        override fun addNote(noteType: Long, deck: Long, fields: List<String>, tags: Set<String>) = addNote(noteType, fields)

        override fun addSound(file: File, preferredName: String): String? = null

        override fun addImage(file: File, preferredName: String): String? = null

        override fun existingNotes(ids: Collection<Long>): Set<Long> {
            failure?.let { throw it }
            return ids.filter { it in notes }.toSet()
        }

        override fun notes(noteType: Long) = notes.values.filter { it.noteType == noteType }

        val deckContents = mutableMapOf<String, MutableList<Long>>()
        val fieldNamesByType = mutableMapOf<Long, List<String>>()

        override fun deckNotes(deck: String): List<AnkiNote>? {
            failure?.let { throw it }
            return deckContents[deck]?.mapNotNull { notes[it] }
        }

        /** Interval, due day and state of the card of a note; a note without one is new. Null: no searches. */
        var cards: MutableMap<Long, Card>? = mutableMapOf()

        /** The few terms of Anki's search that Honmani uses. */
        override fun deckNoteIds(deck: String, search: String): Set<Long>? {
            val known = cards ?: return null
            return deckContents[deck].orEmpty().filter { id ->
                val card = known[id] ?: return@filter false
                search.split(' ').all { term ->
                    val number = term.substringAfterLast('=').substringAfterLast('<').toIntOrNull() ?: 0
                    when {
                        term.startsWith("prop:ivl>=") -> card.interval >= number
                        term.startsWith("prop:ivl<") -> card.interval < number
                        term.startsWith("prop:due<=") -> card.due <= number
                        term.startsWith("prop:due=") -> card.due == number
                        term == "is:learn" -> card.interval == 0
                        term == "-is:suspended" -> !card.suspended
                        else -> error("unknown search $term")
                    }
                }
            }.toSet()
        }

        override fun fieldNames(noteType: Long) = fieldNamesByType[noteType].orEmpty()
    }
}
