package app.honmani.reader.data.examples

import app.honmani.reader.data.difficulty.BookWords
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.review.FoundSentence
import app.honmani.reader.data.review.Relevance
import app.honmani.reader.lookup.JapaneseText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A book the reader has met a word in: [key] is the word as the book's kept words have it. */
data class BookWithWord(val book: BookEntity, val key: String)

/**
 * Sentences with a word from the parts of the library's books that are read already, for the
 * lookup panel's examples: a word met before is remembered with the place it stood in, and
 * nothing of what is still ahead is given away.
 *
 * Which books have a word is told from the words kept when a book was graded ([words]), of which
 * only each word's first place stays in memory. The sentence itself ([find]) is read from the
 * book's file only when asked for.
 */
class ReadSentences(
    private val books: suspend () -> List<BookEntity>,
    private val words: (contentHash: String) -> BookWords?,
    /** Changes when a book's words are kept anew. */
    private val version: (contentHash: String) -> Long,
    private val enabled: StateFlow<Boolean>,
    private val find: suspend (BookWithWord) -> FoundSentence?,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    /** The first place of each word of a book, by the word's hash (sorted), without the words it is full of. */
    private class FirstPlaces(val hashes: IntArray, val places: ShortArray)

    private val lock = Mutex()
    private var places = emptyMap<String, Pair<Long, FirstPlaces?>>()
    private val found = object : LinkedHashMap<Pair<String, String>, FoundSentence?>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, String>, FoundSentence?>?) = size > 30
    }

    /**
     * The books whose read part has [expression] (or, for a word mostly written in kana, its
     * [reading]), the last opened first, at most [LIMIT]. Hidden books are left out, and words a
     * book uses all the time, which need no example.
     */
    suspend fun booksWith(expression: String, reading: String, usuallyKana: Boolean): List<BookWithWord> {
        if (!enabled.value) return emptyList()
        val keys = buildList {
            add(expression)
            if (usuallyKana || expression.all(JapaneseText::isKana)) {
                add(JapaneseText.toHiragana(reading))
                add(JapaneseText.toKatakana(reading))
            }
        }.filter { it.isNotEmpty() }.distinct()
        return withContext(dispatcher) {
            val read = books().filter { !it.hidden && stepsRead(it) > 0 }.sortedByDescending { it.lastOpenedAt ?: 0 }.take(MAX_BOOKS)
            lock.withLock {
                places = read.associate { book ->
                    val stamp = version(book.contentHash)
                    book.contentHash to (places[book.contentHash]?.takeIf { it.first == stamp } ?: (stamp to firstPlaces(book.contentHash)))
                }
                read.asSequence().mapNotNull { book ->
                    val first = places[book.contentHash]?.second ?: return@mapNotNull null
                    keys.firstOrNull { key ->
                        val at = first.hashes.asList().binarySearch(key.hashCode())
                        at >= 0 && first.places[at] < stepsRead(book)
                    }?.let { BookWithWord(book, it) }
                }.take(LIMIT).toList()
            }
        }
    }

    /** The sentence of [word]'s book where the word first comes up; null if the book can't be read. */
    suspend fun sentence(word: BookWithWord): FoundSentence? {
        val key = word.book.contentHash to word.key
        synchronized(found) { if (key in found) return found[key] }
        return find(word).also { synchronized(found) { found[key] = it } }
    }

    private fun firstPlaces(contentHash: String): FirstPlaces? {
        val book = words(contentHash) ?: return null
        val kept = (0 until book.size).filter { book.positions[it].size in 1..EVERYWHERE }.sortedBy { book.keys[it].hashCode() }
        return FirstPlaces(
            hashes = IntArray(kept.size) { book.keys[kept[it]].hashCode() },
            places = ShortArray(kept.size) { book.positions[kept[it]][0] },
        )
    }

    companion object {
        const val LIMIT = 3

        /** Only the books opened last are looked at. */
        const val MAX_BOOKS = 40

        /** A word used more often than this in a book is no surprise any more. */
        const val EVERYWHERE = 30

        /** The page being read, and a little before it, is not "read before" (in [BookWords.POSITIONS]). */
        private const val JUST_READ = BookWords.POSITIONS / 100

        /** How far [book] counts as read, in [BookWords.POSITIONS] steps: all of a finished one. */
        fun stepsRead(book: BookEntity): Int =
            if (book.finishedAt != null) BookWords.POSITIONS + 1 else Relevance.step(book.progress) - JUST_READ
    }
}
