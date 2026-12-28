package app.honmani.reader.data.words

import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.JapaneseText

/** How a Words list is ordered. */
enum class WordSort {
    /** The database's order: starred words first, then the most looked up (recently). */
    PRIORITY,

    /** The words met for the first time most recently first. */
    NEWEST,

    /** The words met longest ago first: the backlog to clear. */
    OLDEST,

    /** The words whose review comes soonest first; those without one last. */
    NEXT_REVIEW,

    /** By how the word is read (あ to ん), as a dictionary does. */
    READING,

    /** The words that became Known most recently first. */
    RECENT,
    ;

    companion object
}

/**
 * [words] in the order of [sort]. [WordSort.PRIORITY] keeps the order given (the learning list
 * arrives in it). [nextReview] is when a word is due, null if it is not in review. Ties keep the incoming order, so a list never reshuffles for no reason.
 */
fun sortWords(words: List<WordEntity>, sort: WordSort, nextReview: (WordEntity) -> Long? = { null }): List<WordEntity> = when (sort) {
    WordSort.NEXT_REVIEW -> words.sortedBy { nextReview(it) ?: Long.MAX_VALUE }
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
