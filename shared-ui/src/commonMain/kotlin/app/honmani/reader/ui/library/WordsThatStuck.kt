package app.honmani.reader.ui.library

import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordStep
import app.honmani.reader.ui.words.isLooseKana

/** What a finished book taught: words looked up in it that the reader has since read on without looking them up. */
object WordsThatStuck {
    private const val SHOWN = 5

    /** Read on so many times since the lookup; a short story offers few more. */
    private const val KEPT = 3

    /** So many words with kanji say enough; the others only fill up a shorter list. */
    private const val ENOUGH = 3

    /** The best kept of a book's looked-up [words], by the reader's [progress], the longest first among equals. */
    fun of(words: List<WordEntity>, progress: Map<Long, WordStep>): List<String> {
        val (kanji, kana) = words
            .filter { !it.ignored && !isLooseKana(it) && (progress[it.id]?.steps ?: 0) >= KEPT }
            .sortedWith(compareByDescending<WordEntity> { progress[it.id]?.steps }.thenByDescending { it.expression.length })
            .map { it.expression }
            .distinct()
            .partition { word -> word.any { it in '一'..'鿿' } }
        return (if (kanji.size >= ENOUGH) kanji else kanji + kana).take(SHOWN)
    }
}
