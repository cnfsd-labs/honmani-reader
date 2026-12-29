package app.honmani.reader.data.decks

import app.honmani.reader.anki.AnkiProgress
import app.honmani.reader.anki.AnkiWords
import app.honmani.reader.data.review.ReviewCardEntity
import app.honmani.reader.data.words.KnownBatchRepository
import app.honmani.reader.data.words.KnownCandidate
import app.honmani.reader.data.words.KnownSource
import app.honmani.reader.data.words.LearningCandidate
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.known.KnownWordResolver
import app.honmani.reader.known.WantedWord
import app.honmani.reader.lookup.JapaneseText
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** What a deck's note becomes as a card; its media still under the deck's names. */
data class DeckSample(
    val word: String,
    val reading: String?,
    val meaning: String,
    val sentence: MarkedText,
    val sentenceMeaning: String,
    val wordAudio: String?,
    val sentenceAudio: String?,
    val picture: String?,
    val note: String = "",
    val pitch: Int? = null,
)

/**
 * What came of an import: [skipped] notes held no word; [known] and [learning] words came with the deck's reviews;
 * [added]: the words that a deck of the same name did not have before, null if there was none.
 */
class DeckImport(val deck: StudyDeck, val skipped: Int, val known: Int, val learning: Int, val added: Int? = null)

/** The phone has no room for the deck. */
class NoSpaceForDeckException : IOException("Not enough free space")

/** Turns a deck file's notes into a [StudyDeck]. */
class DeckImporter(
    private val store: DeckStore,
    private val resolver: KnownWordResolver,
    private val batches: KnownBatchRepository,
    /** The review card of a word that was studied in Anki ([app.honmani.reader.data.review.ReviewRepository.carriedOver]). */
    private val carriedOver: (AnkiProgress) -> ReviewCardEntity,
    private val freeSpace: () -> Long,
) {
    /**
     * Adds the notes of [type] as the deck [name], their fields read by [roles]. [withProgress]: words studied in Anki
     * become known ([knownAfterDays] or more) or go on where they are. [onProgress] gets 0 to 1.
     */
    suspend fun import(
        source: AnkiPackage,
        type: PackageNoteType,
        roles: Map<DeckRole, Int>,
        name: String,
        withProgress: Boolean,
        knownAfterDays: Int,
        onProgress: (Float) -> Unit = {},
    ): DeckImport {
        val samples = withContext(Dispatchers.Default) { type.notes.map { it to sample(source, it, roles) } }
        val usable = samples.mapNotNull { (note, sample) -> sample?.let { note to it } }
        val wanted = usable.map { (_, sample) -> WantedWord(sample.word, sample.reading) }
        val found = resolve(wanted.distinct()) { onProgress(RESOLVE_SHARE * it) }
        val cards = LinkedHashMap<String, DeckCard>()
        val progress = LinkedHashMap<String, NoteProgress>()
        /** A media file of the deck to its name here. */
        val media = LinkedHashMap<String, String>()
        fun file(original: String?): String = original?.let { media.getOrPut(it) { "${media.size}${extension(it)}" } }.orEmpty()
        for ((i, noted) in usable.withIndex()) {
            val (note, sample) = noted
            val word = found[wanted[i]]
            val card = DeckCard(
                expression = word?.expression ?: sample.word,
                reading = word?.reading ?: sample.reading ?: sample.word.takeIf { it.all(JapaneseText::isKana) }.orEmpty(),
                gloss = sample.meaning.ifEmpty { word?.gloss.orEmpty() },
            )
            // The same word twice in a deck is one word to learn: the first, with what the second adds (高い "tall" and "expensive").
            val first = cards[card.key]
            if (first != null) {
                if (sample.meaning.isNotEmpty() && !first.gloss.contains(sample.meaning, ignoreCase = true)) {
                    cards[card.key] = first.copy(gloss = (first.gloss + "; " + sample.meaning).take(MAX_MEANING))
                }
                continue
            }
            cards[card.key] = card.copy(
                sentence = sample.sentence.text, start = sample.sentence.start, end = sample.sentence.end, sentenceMeaning = sample.sentenceMeaning, note = sample.note, pitch = sample.pitch, ankiNote = note.id,
                picture = file(sample.picture), wordAudio = file(sample.wordAudio), sentenceAudio = file(sample.sentenceAudio),
            )
            note.progress?.let { progress[card.key] = it }
        }
        val before = store.all().firstOrNull { it.name == name }
        val added = before?.let { old -> cards.keys.count { old.card(it) == null } }
        val deck = store.add(name) { dir ->
            withContext(Dispatchers.IO) {
                val missing = HashSet<String>()
                var done = 0
                for ((original, target) in media) {
                    currentCoroutineContext().ensureActive()
                    if (freeSpace() < AnkiPackage.MAX_MEDIA_BYTES + SPARE_BYTES) throw NoSpaceForDeckException()
                    if (!source.copyMedia(original, File(dir, target))) missing += target
                    onProgress(RESOLVE_SHARE + (1 - RESOLVE_SHARE) * ++done / media.size)
                }
                fun kept(file: String) = file.takeIf { it !in missing }.orEmpty()
                cards.values.map { it.copy(picture = kept(it.picture), wordAudio = kept(it.wordAudio), sentenceAudio = kept(it.sentenceAudio)) }
            }
        }
        val skipped = type.notes.size - usable.size
        if (!withProgress || progress.isEmpty()) return DeckImport(deck, skipped, 0, 0, added)
        val (known, learning) = deck.cards.filter { it.key in progress }.partition { progress.getValue(it.key).interval >= knownAfterDays }
        val (_, change) = batches.apply(
            KnownSource.ANKI_DECK, name, known.map { it.candidate() },
            learning.map { card -> LearningCandidate(card.candidate(), note = null, text = card.note, card = progress.getValue(card.key).let { carriedOver(AnkiProgress(it.interval.toDouble(), it.dueInDays)) }) },
        )
        store.markStarted(deck.id, progress.keys)
        return DeckImport(deck, skipped, change.changed, change.learning, added)
    }

    private fun DeckCard.candidate() = KnownCandidate(expression, reading, gloss)

    /** The dictionary's word for each, so that a deck's word is the same one as when it is looked up in a book; as written if unknown. */
    private suspend fun resolve(wanted: List<WantedWord>, onProgress: (Float) -> Unit): Map<WantedWord, KnownCandidate> {
        // A word written in kana stays that: books that write it so are matched by it, and the deck teaches it so.
        val asked = wanted.filterNot { it.text.all(JapaneseText::isKana) }
        val resolved = resolver.resolve(asked, deinflect = true) { onProgress(it.toFloat() / asked.size) }
        val found = HashMap<WantedWord, KnownCandidate>()
        for (word in resolved.words) for (origin in resolved.asked[word].orEmpty()) found.putIfAbsent(origin, word)
        return found
    }

    companion object {
        private const val RESOLVE_SHARE = 0.2f
        private const val SPARE_BYTES = 200L * 1024 * 1024
        private const val MAX_WORD = 20
        private const val MAX_SENTENCE = 400
        private const val MAX_MEANING = 400

        /** The card [note] makes; null if it holds no word. */
        fun sample(source: AnkiPackage, note: PackageNote, roles: Map<DeckRole, Int>): DeckSample? {
            fun field(role: DeckRole) = roles[role]?.let(note.fields::getOrNull).orEmpty()
            val word = AnkiWords.extract(field(DeckRole.WORD))?.takeIf { it.length <= MAX_WORD } ?: return null
            val reading = DeckText.reading(field(DeckRole.READING)) ?: DeckText.reading(field(DeckRole.WORD))
            val sentence = DeckText.sentence(field(DeckRole.SENTENCE), listOfNotNull(word, reading))
            return DeckSample(
                word = word,
                reading = reading,
                meaning = DeckText.plain(field(DeckRole.MEANING)).replace("\n", "; ").take(MAX_MEANING),
                sentence = if (sentence.text.length <= MAX_SENTENCE) sentence else MarkedText("", 0, 0),
                sentenceMeaning = DeckText.plain(field(DeckRole.SENTENCE_MEANING)).replace("\n", " ").take(MAX_MEANING),
                wordAudio = DeckText.sound(field(DeckRole.WORD_AUDIO))?.takeIf(source::hasMedia),
                sentenceAudio = DeckText.sound(field(DeckRole.SENTENCE_AUDIO))?.takeIf(source::hasMedia),
                picture = DeckText.image(field(DeckRole.PICTURE)).firstOrNull(source::hasMedia),
                note = listOf(DeckRole.NOTE, DeckRole.MORE_NOTES).map { DeckText.plain(field(it)) }.filter { it.isNotEmpty() }.joinToString("\n").take(WordRepository.MAX_NOTE_LENGTH),
                pitch = DeckText.downstep(field(DeckRole.PITCH), reading ?: word),
            )
        }

        private fun extension(name: String): String {
            val ending = name.substringAfterLast('.', "").lowercase()
            return if (ending.length in 1..5 && ending.all { it in 'a'..'z' || it in '0'..'9' }) ".$ending" else ""
        }
    }
}
