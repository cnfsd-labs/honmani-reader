package app.honmani.reader.data.difficulty

import app.honmani.reader.lookup.JapaneseText
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How often a word occurs in a book ([count]) and the form it is written in most there ([searchForm]). */
data class BookUses(val count: Int, val searchForm: String)

/**
 * How often a word occurs in a book, for the lookup panel's "N× in this book". Read from the
 * words kept when the book was graded ([BookWords], [DifficultyStore.words]), so nothing is
 * counted anew. The kept words are the Segmenter's written forms, deinflected (食べた and
 * 食べない count for 食べる), names left out as in grading; so a word counts under its headword
 * and under its reading in hiragana and katakana (事 also as こと and コト). The in-book search the
 * line opens looks for the form used most, and finds the written form only, so an inflecting word
 * can have fewer hits than its count.
 *
 * Keeps the counts of one book (the open one) until [version] changes (the book was graded
 * again); null for a book not graded yet.
 */
class BookWordCounts(
    private val load: (contentHash: String) -> BookWords?,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val version: () -> Long = { 0L },
) {
    private val lock = Mutex()
    private var cached: Triple<String, Long, Map<String, Int>>? = null

    /**
     * How often [expression] (or its [reading] written in kana) occurs in the book [contentHash]:
     * 0 if never, null if the book has no words kept.
     */
    suspend fun count(contentHash: String, expression: String, reading: String = ""): BookUses? = lock.withLock {
        val stamp = version()
        val counts = cached?.takeIf { it.first == contentHash && it.second == stamp }?.third
            ?: withContext(dispatcher) { load(contentHash)?.let(::countsOf) }
                ?.also { cached = Triple(contentHash, stamp, it) }
            ?: return@withLock null
        val forms = listOf(expression, JapaneseText.toHiragana(reading), JapaneseText.toKatakana(reading))
            .filter { it.isNotEmpty() }
            .distinct()
        val uses = forms.map { it to (counts[it] ?: 0) }
        BookUses(uses.sumOf { it.second }, uses.maxBy { it.second }.first)
    }

    private fun countsOf(words: BookWords): Map<String, Int> {
        val counts = HashMap<String, Int>(words.size * 2)
        for (i in 0 until words.size) counts[words.keys[i]] = words.positions[i].size
        return counts
    }
}
