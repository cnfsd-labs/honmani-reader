package app.honmani.reader.ui.words

import app.honmani.reader.R
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.sortWords as sortWordList

typealias WordSort = app.honmani.reader.data.words.WordSort

val WordSort.label: Int
    get() = when (this) {
        WordSort.PRIORITY -> R.string.words_sort_priority
        WordSort.NEWEST -> R.string.words_sort_newest
        WordSort.OLDEST -> R.string.words_sort_oldest
        WordSort.READING -> R.string.words_sort_reading
        WordSort.RECENT -> R.string.words_sort_recent
    }

fun app.honmani.reader.data.words.WordSort.Companion.options(filter: WordFilter): List<WordSort> = when (filter) {
    WordFilter.LEARNING -> listOf(WordSort.PRIORITY, WordSort.NEWEST, WordSort.OLDEST, WordSort.READING)
    WordFilter.KNOWN -> listOf(WordSort.READING, WordSort.RECENT)
}

fun app.honmani.reader.data.words.WordSort.Companion.default(filter: WordFilter): WordSort = options(filter).first()

/** The stored order [name] for the list [filter]; null if it is unknown or not one of that list's [options]. */
fun app.honmani.reader.data.words.WordSort.Companion.stored(filter: WordFilter, name: String?): WordSort? =
    WordSort.entries.firstOrNull { it.name == name }?.takeIf { it in options(filter) }

fun sortWords(words: List<WordEntity>, sort: WordSort): List<WordEntity> = sortWordList(words, sort)
