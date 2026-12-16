package app.honmani.reader.ui.words

import app.honmani.reader.R
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.JapaneseText

/** How a Words list is ordered; each list offers a few ([options]) and starts with its first. */
enum class WordSort(val label: Int) {
    /** The database's order: starred words first, then the most looked up (recently). */
    PRIORITY(R.string.words_sort_priority),

    /** The words met for the first time most recently first. */
    NEWEST(R.string.words_sort_newest),

    /** The words met longest ago first: the backlog to clear. */
    OLDEST(R.string.words_sort_oldest),

    /** By how the word is read (あ to ん), as a dictionary does. */
    READING(R.string.words_sort_reading),

    /** The words that became Known most recently first. */
    RECENT(R.string.words_sort_recent),
    ;

    companion object {
        fun options(filter: WordFilter): List<WordSort> = when (filter) {
            WordFilter.LEARNING -> listOf(PRIORITY, NEWEST, OLDEST, READING)
            WordFilter.KNOWN -> listOf(READING, RECENT)
        }

        fun default(filter: WordFilter): WordSort = options(filter).first()

        /** The stored order [name] for the list [filter]; null if it is unknown or not one of that list's [options]. */
        fun stored(filter: WordFilter, name: String?): WordSort? =
            entries.firstOrNull { it.name == name }?.takeIf { it in options(filter) }
    }
}

/**
 * [words] in the order of [sort]. [WordSort.PRIORITY] keeps the order given (the learning list
 * arrives in it). Ties keep the incoming order, so a list never reshuffles for no reason.
 */
fun sortWords(words: List<WordEntity>, sort: WordSort): List<WordEntity> = when (sort) {
    WordSort.PRIORITY -> words
    WordSort.NEWEST -> words.sortedByDescending { it.firstLookedUpAt }
    WordSort.OLDEST -> words.sortedBy { it.firstLookedUpAt }
    WordSort.READING -> words.sortedWith(compareBy<WordEntity> { readingKey(it) }.thenBy { it.expression })
    // A word marked Known in bulk has no learned date: when it was last looked up stands in.
    WordSort.RECENT -> words.sortedByDescending { it.learnedAt ?: it.lastLookedUpAt }
}

/** The word's reading as hiragana (the reader's own furigana correction counts), or the word itself without one. */
private fun readingKey(word: WordEntity): String {
    val reading = FuriganaOverride.reading(word.expression, word.reading, word.furigana)
    return JapaneseText.toHiragana(reading.ifEmpty { word.expression })
}
