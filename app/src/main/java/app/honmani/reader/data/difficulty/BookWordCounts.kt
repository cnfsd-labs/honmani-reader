package app.honmani.reader.data.difficulty

import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.lookup.WordClass
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * How often a word occurs in a book ([count]), what the in-book search looks for ([searchForm]:
 * the form written most there, for an inflecting word its stem) and whether [count] takes in
 * inflected forms ([allForms]: a verb or adjective).
 */
data class BookUses(val count: Int, val searchForm: String, val allForms: Boolean = false)

/**
 * How often a word occurs in a book, for the lookup panel's "N× in this book". Read from the
 * words kept when the book was graded ([BookWords], [DifficultyStore.words]), so nothing is
 * counted anew. The kept words are the Segmenter's written forms, deinflected (食べた and
 * 食べない count for 食べる), names left out as in grading. A word counts under its headword, and
 * under its reading in hiragana and katakana only when the headword is kana or the word is
 * usually written in kana (事 also as こと and コト; 橋 not as はし, which is mostly 箸 or 端).
 * The in-book search the line opens looks for the form used most; for a verb or adjective, whose
 * count takes in its inflected forms, it looks for the stem (食べ for 食べる), which finds those
 * too (and the odd compound, 食べ物).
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
     * How often [expression] (or its [reading] written in kana, if [expression] is kana or
     * [usuallyKana]) occurs in the book [contentHash]: 0 if never, null if the book has no words
     * kept. [wordClasses] ([WordClass] flags) tell an inflecting word.
     */
    suspend fun count(
        contentHash: String,
        expression: String,
        reading: String = "",
        usuallyKana: Boolean = false,
        wordClasses: Int = 0,
    ): BookUses? = lock.withLock {
        val stamp = version()
        val counts = cached?.takeIf { it.first == contentHash && it.second == stamp }?.third
            ?: withContext(dispatcher) { load(contentHash)?.let(::countsOf) }
                ?.also { cached = Triple(contentHash, stamp, it) }
            ?: return@withLock null
        val withKana = usuallyKana || expression.all(JapaneseText::isKana)
        val forms = (if (withKana) listOf(expression, JapaneseText.toHiragana(reading), JapaneseText.toKatakana(reading)) else listOf(expression))
            .filter { it.isNotEmpty() }
            .distinct()
        val uses = forms.map { it to (counts[it] ?: 0) }
        val form = uses.maxBy { it.second }.first
        val ending = endingOf(form, wordClasses)
        BookUses(uses.sumOf { it.second }, if (ending > 0) stemOrForm(form, ending) else form, allForms = ending > 0)
    }

    private fun countsOf(words: BookWords): Map<String, Int> {
        val counts = HashMap<String, Int>(words.size * 2)
        for (i in 0 until words.size) counts[words.keys[i]] = words.positions[i].size
        return counts
    }

    companion object {
        /** How many letters of [form] inflect ([wordClasses]: 2 for する, 1 for 食べる or 高い), 0 if none. */
        internal fun endingOf(form: String, wordClasses: Int): Int = when {
            wordClasses and (WordClass.VS or WordClass.VZ) != 0 && (form.endsWith("する") || form.endsWith("ずる")) -> 2
            wordClasses and (WordClass.V1 or WordClass.VK) != 0 && form.endsWith('る') -> 1
            wordClasses and WordClass.V5 != 0 && form.isNotEmpty() && form.last() in "うくぐすつぬぶむる" -> 1
            wordClasses and WordClass.ADJ_I != 0 && form.endsWith('い') -> 1
            else -> 0
        }

        /**
         * [form] without its [ending], which every inflected form starts with (食べ, 書, 高); [form]
         * itself when that would leave nothing or a single kana (する, ある), which is in too many words.
         */
        internal fun stemOrForm(form: String, ending: Int): String {
            val stem = form.dropLast(ending)
            return if (stem.length >= 2 || JapaneseText.kanjiIn(stem).isNotEmpty()) stem else form
        }
    }
}
