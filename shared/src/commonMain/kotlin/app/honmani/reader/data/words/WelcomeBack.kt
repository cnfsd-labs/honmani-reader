package app.honmani.reader.data.words

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What helps back into a book left lying for days: how long it was, and what the last reading was about. */
data class WelcomeBack(
    val days: Int,
    /** The last sentence a word was looked up in; empty if none was kept. */
    val sentence: String,
    /** The words looked up last, the latest first. */
    val words: List<WordEntity>,
) {
    companion object {
        /** A weekend away needs no reminder. */
        const val MIN_DAYS = 3
        const val MAX_WORDS = 4

        /**
         * Null unless the book was last read [MIN_DAYS] or more before [today] and something was looked up in it.
         * [readOn]: the days it was read on, ascending.
         */
        fun of(readOn: List<LocalDate>, today: LocalDate, sentence: String, words: List<WordEntity>): WelcomeBack? {
            val days = readOn.lastOrNull()?.let { ChronoUnit.DAYS.between(it, today).toInt() } ?: return null
            if (days < MIN_DAYS || words.isEmpty()) return null
            return WelcomeBack(days, sentence.replace('\n', ' ').trim(), words.take(MAX_WORDS))
        }
    }
}
