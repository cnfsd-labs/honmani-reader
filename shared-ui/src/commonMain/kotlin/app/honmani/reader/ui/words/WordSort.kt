package app.honmani.reader.ui.words

import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.sortWords as sortWordList
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.words_sort_newest
import app.honmani.reader.sharedui.resources.words_sort_next_review
import app.honmani.reader.sharedui.resources.words_sort_oldest
import app.honmani.reader.sharedui.resources.words_sort_priority
import app.honmani.reader.sharedui.resources.words_sort_reading
import app.honmani.reader.sharedui.resources.words_sort_recent
import org.jetbrains.compose.resources.StringResource

typealias WordSort = app.honmani.reader.data.words.WordSort

val WordSort.label: StringResource
    get() = when (this) {
        WordSort.PRIORITY -> Res.string.words_sort_priority
        WordSort.NEWEST -> Res.string.words_sort_newest
        WordSort.OLDEST -> Res.string.words_sort_oldest
        WordSort.NEXT_REVIEW -> Res.string.words_sort_next_review
        WordSort.READING -> Res.string.words_sort_reading
        WordSort.RECENT -> Res.string.words_sort_recent
    }

fun app.honmani.reader.data.words.WordSort.Companion.options(filter: WordFilter): List<WordSort> = when (filter) {
    WordFilter.LEARNING -> listOf(WordSort.PRIORITY, WordSort.NEWEST, WordSort.OLDEST, WordSort.NEXT_REVIEW, WordSort.READING)
    WordFilter.KNOWN -> listOf(WordSort.READING, WordSort.RECENT)
}

fun app.honmani.reader.data.words.WordSort.Companion.default(filter: WordFilter): WordSort = options(filter).first()

/** The stored order [name] for the list [filter]; null if it is unknown or not one of that list's [options]. */
fun app.honmani.reader.data.words.WordSort.Companion.stored(filter: WordFilter, name: String?): WordSort? =
    WordSort.entries.firstOrNull { it.name == name }?.takeIf { it in options(filter) }

fun sortWords(words: List<WordEntity>, sort: WordSort, nextReview: (WordEntity) -> Long? = { null }): List<WordEntity> = sortWordList(words, sort, nextReview)
