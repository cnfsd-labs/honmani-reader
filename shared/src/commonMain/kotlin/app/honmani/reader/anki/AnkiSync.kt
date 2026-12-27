package app.honmani.reader.anki

import app.honmani.reader.data.review.ReviewRules
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.diagnostics.logWarning
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The outcome of [AnkiSync.check]. */
sealed interface AnkiCheck {
    /** [cleared] words no longer have a card in AnkiDroid; [marked] words got a mark for a card found there. */
    data class Done(val cleared: Int, val marked: Int) : AnkiCheck

    data object NotInstalled : AnkiCheck

    data object NoPermission : AnkiCheck

    /** The reader's own note type can't be read ([problem]); see [AnkiResult.CustomUnusable]. */
    data class CustomUnusable(val name: String, val problem: CustomProblem) : AnkiCheck

    /** [reason] is for the log and tests, never shown: the reader gets a sentence of their own. */
    data class Failed(val reason: String) : AnkiCheck
}

/** The word on the note [note]: as written, with its reading if the note has one in kana. */
data class DeckWord(val note: Long, val form: String, val reading: String? = null)

/** The outcome of [AnkiSync.deckWords]. */
sealed interface DeckWords {
    /**
     * The deck has [notes] notes; [words] are the words on them, [skipped] notes had no word to take.
     * [progress] is how far the reader got with them, null if Anki did not tell.
     */
    data class Found(
        val deck: String,
        val notes: Int,
        val words: List<DeckWord>,
        val skipped: Int,
        val progress: DeckProgress? = null,
    ) : DeckWords

    data object NotInstalled : DeckWords

    data object NoPermission : DeckWords

    /** [reason] is for the log and tests, never shown. */
    data class Failed(val reason: String) : DeckWords
}

/**
 * Compares the saved words with what AnkiDroid holds, on request only (nothing runs in the
 * background): [check] fixes the "in Anki" marks, [deckWords] reads the words of an Anki deck
 * (to mark them as known, see KnownWords).
 */
class AnkiSync(
    private val anki: AnkiApi,
    private val settings: AnkiSettings,
    private val words: WordRepository,
) {
    /**
     * Clears the mark of words whose card was deleted in AnkiDroid and marks words that have a
     * Honmani card there but no mark (for example after a restore). A card counts when it is a
     * note of Honmani's note type with the word and reading as its first two fields (as when
     * adding finds an existing card); a marked word's card is found by its id in any note type.
     */
    suspend fun check(): AnkiCheck = guarded({ AnkiCheck.Failed(it) }) {
        if (anki.packageName() == null) return@guarded AnkiCheck.NotInstalled
        if (!anki.hasPermission()) return@guarded AnkiCheck.NoPermission
        // A working AnkiDroid always lists a deck; without one its answers mean nothing.
        if (anki.deckNames().isEmpty()) return@guarded AnkiCheck.Failed("AnkiDroid has no collection")
        val all = words.all.first()
        val markedIds = all.mapNotNull { it.ankiNoteId }
        val existing = anki.existingNotes(markedIds) ?: return@guarded AnkiCheck.Failed("AnkiDroid gave no answer")
        val style = settings.cardStyle.value
        val custom = if (style == CardStyle.CUSTOM) {
            when (val found = resolveCustomNoteType(anki, settings)) {
                is CustomResolution.Ready -> found.type
                is CustomResolution.Unusable -> return@guarded AnkiCheck.CustomUnusable(found.name, found.problem)
            }
        } else {
            null
        }
        val noteType = custom?.id ?: settings.noteTypeId(style)?.takeIf { anki.noteTypeExists(it) }
            ?: anki.findNoteType(style.model)
        val byWord = noteType?.let { type ->
            (anki.notes(type) ?: return@guarded AnkiCheck.Failed("AnkiDroid gave no answer"))
                .associate { (custom?.key(it.fields) ?: (it.fields.getOrNull(0).orEmpty() to it.fields.getOrNull(1).orEmpty())) to it.id }
        }.orEmpty()
        var cleared = 0
        var marked = 0
        for (word in all) {
            val current = word.ankiNoteId
            if (current != null && current in existing) continue
            val found = byWord[
                custom?.key(word.expression, word.reading)
                    ?: (AnkiCard.escape(word.expression) to AnkiCard.escape(word.reading.ifEmpty { word.expression })),
            ]
            when {
                found != null -> {
                    words.setAnkiNote(word.id, found)
                    if (current == null) marked++
                }
                current != null -> {
                    words.setAnkiNote(word.id, null)
                    cleared++
                }
            }
        }
        AnkiCheck.Done(cleared, marked)
    }

    /**
     * Reads the notes of [deck], the word on each and how far the reader got with it. The word of a
     * note is found by the names of its fields and by what they hold, cleaned of markup and readings
     * ([AnkiWords]). A word with an interval of [knownAfterDays] or more counts as known.
     */
    suspend fun deckWords(deck: String, knownAfterDays: Int = ReviewRules.DEFAULT_KNOWN_AFTER_DAYS): DeckWords = guarded({ DeckWords.Failed(it) }) {
        if (anki.packageName() == null) return@guarded DeckWords.NotInstalled
        if (!anki.hasPermission()) return@guarded DeckWords.NoPermission
        val notes = anki.deckNotes(deck) ?: return@guarded DeckWords.Failed("AnkiDroid gave no answer")
        val fields = notes.groupBy { it.noteType }.mapValues { (type, ofType) ->
            val names = anki.fieldNames(type)
            AnkiWords.wordField(names, ofType.map { it.fields }) to AnkiWords.readingField(names)
        }
        val words = notes.mapNotNull { note ->
            val (word, reading) = fields.getValue(note.noteType)
            val form = AnkiWords.extract(note.fields.getOrNull(word).orEmpty()) ?: return@mapNotNull null
            DeckWord(note.id, form, reading?.let { AnkiWords.kana(note.fields.getOrNull(it).orEmpty()) })
        }
        DeckWords.Found(deck, notes.size, words, notes.size - words.size, progress(deck, knownAfterDays))
    }

    /** Null when this Anki can't be searched for it: the words can still be marked without. */
    private fun progress(deck: String, knownAfterDays: Int): DeckProgress? = try {
        DeckProgressReader.read(anki, deck, knownAfterDays)
    } catch (e: Exception) {
        logWarning("Honmani.anki", "Anki did not tell the progress of a deck", e)
        null
    }

    /** Records that a deck was imported as known, so the Words list stops offering it. */
    fun deckImported() = settings.setKnownFromAnkiOffered(true)

    private suspend fun <T> guarded(failed: (String) -> T, block: suspend () -> T): T =
        withContext(Dispatchers.IO) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // AnkiDroid's provider throws for problems on its side; never let that close the app.
                logWarning("Honmani.anki", "Reading AnkiDroid failed", e)
                failed(e.message ?: e.javaClass.simpleName)
            }
        }
}

/** Finds the Japanese word on an Anki note. */
object AnkiWords {
    private val NAMES = listOf(
        "vocabularykanji", "vocabkanji", "wordkanji", "wordexpression", "targetword",
        "expression", "word", "front", "vocab", "vocabulary", "kanji", "japanese", "term",
        "単語", "表現", "語", "言葉", "漢字", "表",
    )

    private val READING_NAMES = listOf(
        "vocabularykana", "vocabkana", "wordkana", "wordreading", "expressionreading", "vocabularyreading", "vocabreading",
        "reading", "kana", "hiragana", "読み", "読み方", "よみ", "かな",
    )

    /** Notes looked at to tell a field of words from one of sentences, and the longest text that is a word. */
    private const val SAMPLE = 60
    private const val WORD_LENGTH = 10

    private fun plain(name: String) = name.lowercase().filterNot { it.isWhitespace() || it == '-' || it == '_' }

    /** The field of a note type to take the word from: one named like [NAMES], else the first. */
    fun fieldIndex(fieldNames: List<String>): Int {
        val names = fieldNames.map(::plain)
        return NAMES.firstNotNullOfOrNull { name -> names.indexOf(name).takeIf { it >= 0 } } ?: 0
    }

    /** The field of a note type with the reading of the word, if one is named like that. */
    fun readingField(fieldNames: List<String>): Int? {
        val names = fieldNames.map(::plain)
        return READING_NAMES.firstNotNullOfOrNull { name -> names.indexOf(name).takeIf { it >= 0 } }
    }

    /**
     * The field to take the word from, for [notes] of one note type: the one [fieldIndex] names,
     * unless it mostly holds something else (many decks call the sentence "Expression"); then the
     * field that holds a word most often, the first of equals.
     */
    fun wordField(fieldNames: List<String>, notes: List<List<String>>): Int {
        val named = fieldIndex(fieldNames)
        val sample = notes.take(SAMPLE)
        fun words(field: Int) = sample.count { note -> extract(note.getOrNull(field).orEmpty())?.let(::isWord) == true }
        if (sample.isEmpty() || words(named) * 2 >= sample.size) return named
        val best = (0 until (sample.maxOf { it.size })).maxByOrNull(::words) ?: return named
        return if (words(best) > words(named)) best else named
    }

    private fun isWord(text: String) = text.length <= WORD_LENGTH && text.none { it in "。、！？!?「」" }

    /** The reading in a field's [html], if it is one word in kana. */
    fun kana(html: String): String? = extract(html)?.takeIf { text -> text.all { it in 'ぁ'..'ゖ' || it in 'ァ'..'ヶ' || it == 'ー' } }

    private val READING_RUBY = Regex("<rt>.*?</rt>|<rp>.*?</rp>", RegexOption.IGNORE_CASE)
    private val LINE_BREAK = Regex("<br\\s*/?>|</div>|</p>", RegexOption.IGNORE_CASE)
    private val TAG = Regex("<[^>]*>")
    private val SOUND = Regex("\\[sound:[^\\]]*]")
    private val BRACKETS = Regex("\\[[^\\]]*]")

    /**
     * The word in a field's [html]: markup, `[sound:…]`, ruby readings and Anki's furigana
     * brackets (`漢字[かんじ]`) removed, the first line only. Null if no Japanese is left.
     */
    fun extract(html: String): String? {
        val text = html
            .replace(READING_RUBY, "")
            .replace(LINE_BREAK, "\n")
            .replace(TAG, "")
            .replace(SOUND, "")
            .replace(BRACKETS, "")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&amp;", "&")
        val line = text.lineSequence().map { it.replace(" ", "").replace(" ", "").replace("　", "").trim() }
            .firstOrNull { it.isNotEmpty() } ?: return null
        return line.takeIf { l -> l.any(::isJapanese) }
    }

    private fun isJapanese(c: Char) = c in 'ぁ'..'ヿ' || c in '一'..'鿿' || c in '々'..'〇'
}
