package app.honmani.reader.data.library

import java.time.LocalDate
import kotlin.random.Random

/** Which of the reader's own highlights comes back today (Progress): every one once, in a mixed order, before any comes again. */
object HighlightOfTheDay {
    /** Shorter than this is a word, not a passage to come back to. */
    private const val MIN_CHARACTERS = 6

    /** [highlights] in any order; [recent]: marked at or after this time, so still fresh and left out while there are others. */
    fun pick(highlights: List<HighlightEntity>, day: LocalDate, recent: Long): HighlightEntity? {
        val passages = highlights.filter { it.text.trim().length >= MIN_CHARACTERS }
        val settled = passages.filter { it.createdAt < recent }.ifEmpty { passages }.sortedBy { it.id }
        if (settled.isEmpty()) return null
        val number = day.toEpochDay()
        return settled.shuffled(Random(number / settled.size))[(number % settled.size).toInt()]
    }
}
