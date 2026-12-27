package app.honmani.reader.ui.library

import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordStep
import app.honmani.reader.ui.words.isLooseKana

/** What a finished book taught: words looked up in it that the reader has since read on without looking them up. */
object WordsThatStuck {
    private const val SHOWN = 5

    /** Read on so many times since the lookup; a short story offers few more. */
    private const val KEPT = 3

    /** The best kept of a book's looked-up [words], by the reader's [progress]; words with kanji first, the longest first among equals. */
    fun of(words: List<WordEntity>, progress: Map<Long, WordStep>): List<String> = words
        .filter { !it.ignored && !isLooseKana(it) && (progress[it.id]?.steps ?: 0) >= KEPT }
        .sortedWith(compareByDescending<WordEntity> { word -> word.expression.any { it in '一'..'鿿' } }.thenByDescending { progress[it.id]?.steps }.thenByDescending { it.expression.length })
        .map { it.expression }
        .distinct()
        .take(SHOWN)
}
