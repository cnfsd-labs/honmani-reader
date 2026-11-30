package app.honmani.reader.data.difficulty

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * How often a word occurs in a book, for the lookup panel's "N× in this book". Read from the
 * words kept when the book was graded ([BookWords], [DifficultyStore.words]), so nothing is
 * counted anew: the count is of the **dictionary form** (an entry's expression, exact spelling),
 * and every inflected use counts (食べた and 食べない count for 食べる), names left out as in
 * grading. The in-book search the line opens finds the written form only, so an inflecting word
 * can have fewer hits than its count.
 *
 * Keeps the counts of one book (the open one); null for a book not graded yet.
 */
class BookWordCounts(
    private val load: (contentHash: String) -> BookWords?,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Mutex()
    private var cached: Pair<String, Map<String, Int>>? = null

    /** How often [expression] occurs in the book [contentHash]: 0 if never, null if the book has no words kept. */
    suspend fun count(contentHash: String, expression: String): Int? = lock.withLock {
        val counts = cached?.takeIf { it.first == contentHash }?.second
            ?: withContext(dispatcher) { load(contentHash)?.let(::countsOf) }
                ?.also { cached = contentHash to it }
            ?: return@withLock null
        counts[expression] ?: 0
    }

    private fun countsOf(words: BookWords): Map<String, Int> {
        val counts = HashMap<String, Int>(words.size * 2)
        for (i in 0 until words.size) counts[words.keys[i]] = words.positions[i].size
        return counts
    }
}
