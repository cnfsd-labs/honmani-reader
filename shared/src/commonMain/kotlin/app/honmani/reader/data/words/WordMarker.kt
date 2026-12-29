package app.honmani.reader.data.words

import app.honmani.reader.data.difficulty.Lexicon
import app.honmani.reader.data.difficulty.LexiconSources
import app.honmani.reader.data.difficulty.Segmenter
import app.honmani.reader.data.difficulty.Token
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Finds the words to mark in the paragraphs the reader is about to read ([WordMarks]). The
 * splitter's lexicon is built from the dictionaries when first needed (a few seconds, as for
 * grading) and kept while they stay the same.
 */
class WordMarker(
    private val sources: suspend () -> LexiconSources?,
    private val lexicon: suspend (LexiconSources) -> Lexicon,
    private val knowledge: suspend () -> WordKnowledge,
    /** Dictionary forms of the words whose review cards are due today. */
    private val due: suspend () -> Set<String> = { emptySet() },
    /** The words that get a mark while being learned; null: all of them. */
    private val picked: suspend () -> Set<String>? = { null },
    /** The characters that end a sentence ([Sentences]). */
    private val sentenceEnds: () -> String = { Sentences.DEFAULT_ENDS },
) {
    private val lock = Mutex()
    private var segmenter: Pair<String, Segmenter>? = null

    /**
     * The marks in each of [texts]; null without a word dictionary and a frequency list, or when
     * [isStale] says so once this request gets its turn (requests queue behind the lexicon build).
     */
    suspend fun mark(
        texts: List<String>,
        mode: WordMarksMode,
        knownWords: Boolean = false,
        sentences: Boolean = false,
        dueMarks: Boolean = false,
        isStale: () -> Boolean = { false },
    ): List<List<WordMark>>? = withContext(Dispatchers.Default) {
        lock.withLock {
            if (isStale()) return@withLock null
            val wanted = sources() ?: return@withLock null
            val split = segmenter?.takeIf { it.first == wanted.signature }?.second
                ?: Segmenter(lexicon(wanted)).also { segmenter = wanted.signature to it }
            val known = knowledge()
            val dueWords = if (dueMarks) due() else emptySet()
            val only = picked()
            val ends = sentenceEnds()
            texts.map { WordMarks.of(it, split, known, mode, knownWords, sentences, dueWords, ends, only) }
        }
    }

    /**
     * Where the word of [text] begins that the character at [index] is inside. Null if a word begins at [index], if no
     * dictionary knows the word (but for a run of katakana, such as a name), or if the splitter isn't ready at once: a tap doesn't wait for it.
     */
    suspend fun wordStart(text: String, index: Int): Int? = withContext(Dispatchers.Default) {
        withTimeoutOrNull(PATIENCE_MS) {
            lock.withLock {
                val split = segmenter?.second ?: return@withLock null
                var start: Int? = null
                split.segment(text, sentence = true) { 
                    // An unknown run of katakana is most likely a name: looked up, and named, as a whole.
                    val word = it.rank != Token.UNKNOWN || it.length > 1
                    if (word && index > it.start && index < it.start + it.length) start = it.start
                }
                start
            }
        }
    }

    /** Where the words at the start of [text] end; empty if the splitter isn't ready at once ([wordStart]). */
    suspend fun wordEnds(text: String): List<Int> = withContext(Dispatchers.Default) {
        withTimeoutOrNull(PATIENCE_MS) {
            lock.withLock {
                buildList { segmenter?.second?.segment(text) { add(it.start + it.length) } }
            }
        }
    }.orEmpty()

    /** Loads the splitter, for a place that marks no words itself (a manga). */
    suspend fun prepare() {
        mark(emptyList(), WordMarksMode.LEARNING)
    }

    private companion object {
        const val PATIENCE_MS = 80L
    }
}
