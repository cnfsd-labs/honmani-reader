package app.honmani.reader.data.review

import app.honmani.reader.data.words.MangaPlace
import app.honmani.reader.data.words.Sentences
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity

/** A sentence a word was met in, with the word's place in it, for the front of a review card. */
data class ReviewSentence(
    val text: String,
    val start: Int,
    val end: Int,
    val bookId: Long?,
    val bookTitle: String?,
    /** ttu's character count of the lookup in [bookId], if known ("Open in book" goes there). */
    val position: Long? = null,
    /** The manga page it is from; null for a book. */
    val manga: MangaPlace? = null,
)

object ReviewSentences {
    /**
     * The sentence for a review of [word]: each review of a word with several sentences shows
     * the next one ([reviews] counts the earlier gradings), newest first. Null when no lookup
     * kept a sentence (a word saved from the dictionary search).
     */
    fun pick(word: WordEntity, lookups: List<WordLookupEntity>, reviews: Int): ReviewSentence? {
        val found = lookups
            .mapNotNull(::shown)
            .distinctBy { it.text }
        if (found.isNotEmpty()) return found[reviews.coerceAtLeast(0) % found.size]
        val latest = ReviewSentence(word.lastSentence, word.lastSurfaceStart, word.lastSurfaceEnd, null, word.lastBookTitle)
        return latest.takeIf(::usable)?.let(::tidied)
    }

    fun of(lookup: WordLookupEntity) =
        ReviewSentence(lookup.sentence, lookup.surfaceStart, lookup.surfaceEnd, lookup.bookId, lookup.bookTitle, lookup.position, lookup.manga)

    /** The sentence of [lookup] as a card shows it; null when it has none to show. */
    fun shown(lookup: WordLookupEntity): ReviewSentence? = shown(of(lookup))

    /** [sentence] as it is shown; null if there is nothing to show. */
    fun shown(sentence: ReviewSentence): ReviewSentence? = sentence.takeIf(::usable)?.let(::tidied)

    /**
     * [old] with its text changed to [text] by the reader, the word found again in it; null when the
     * word is no longer there. Written more than once, it is the place whose surroundings changed least.
     */
    fun edited(old: ReviewSentence, text: String): ReviewSentence? {
        val written = old.text.substring(old.start, old.end)
        val start = generateSequence(text.indexOf(written).takeIf { it >= 0 }) { from -> text.indexOf(written, from + 1).takeIf { it >= 0 } }
            .maxByOrNull { at ->
                val before = old.text.substring(0, old.start).commonSuffixWith(text.substring(0, at)).length
                val after = old.text.substring(old.end).commonPrefixWith(text.substring(at + written.length)).length
                before + after
            } ?: return null
        return old.copy(text = text, start = start, end = start + written.length)
    }

    /** Without the brackets and marks a sentence cut out of a longer one can start or end with: "）ジョバンニは…", "待ってて。」". */
    private fun tidied(sentence: ReviewSentence): ReviewSentence {
        val from = sentence.text.indexOfFirst { it !in STRAY_START && !it.isWhitespace() }.coerceIn(0, sentence.start)
        val text = sentence.text.substring(from)
        val whole = Sentences.withoutHalfQuotes(text, sentence.start - from, sentence.end - from)
        val cut = from + whole.first
        return sentence.copy(text = text.substring(whole), start = sentence.start - cut, end = sentence.end - cut)
    }

    private const val STRAY_START = "）)」』】〉》〕］。、，．！？!?"

    private fun usable(sentence: ReviewSentence) =
        sentence.text.isNotBlank() && sentence.start >= 0 && sentence.end > sentence.start && sentence.end <= sentence.text.length
}
