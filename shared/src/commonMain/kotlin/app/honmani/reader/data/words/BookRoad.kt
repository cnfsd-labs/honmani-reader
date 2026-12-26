package app.honmani.reader.data.words

import app.honmani.reader.data.difficulty.BookWords
import app.honmani.reader.data.difficulty.Difficulty

/**
 * A book as a road: how many of the words in each part of it are uncommon ones the reader does not
 * know yet, so a long climb or an easy stretch can be seen before it comes. The most common words
 * are left out even where not known: every book is full of them, everywhere alike.
 */
data class BookRoad(
    /** [STEPS] parts of equal length, start to end: the share of hard words in each, 0 to 1. */
    val heights: List<Float>,
) {
    /** Where the hardest part is, 0 to 1. */
    val steepest: Float = (heights.indices.maxBy { heights[it] } + 0.5f) / heights.size

    /** Whether no part is much harder than another. */
    val even: Boolean = heights.max() < heights.average() * 1.25f || heights.max() - heights.min() < 0.02f

    /** Whether the first [START] of the book is clearly harder than what follows. */
    val hardStart: Boolean = run {
        val first = (heights.size * START).toInt()
        !even && heights.take(first).average() > heights.drop(first).average() * 1.2
    }

    companion object {
        const val STEPS = 60

        /** What counts as the start of a book. */
        const val START = 0.15f

        /** A part with fewer words than this says nothing. */
        private const val WORDS_PER_STEP = 20

        /** Null for a text too short to have parts. */
        fun of(words: BookWords, knowledge: WordKnowledge): BookRoad? {
            val all = FloatArray(STEPS)
            val hard = FloatArray(STEPS)
            var count = 0
            for (i in 0 until words.size) {
                val key = words.keys[i]
                if (knowledge.isIgnored(key)) continue
                val isHard = words.ranks[i] > Difficulty.COMMON_WORDS && !knowledge.isKnown(key)
                for (position in words.positions[i]) {
                    val step = (position * STEPS / BookWords.POSITIONS).coerceIn(0, STEPS - 1)
                    all[step]++
                    if (isHard) hard[step]++
                    count++
                }
            }
            if (count < STEPS * WORDS_PER_STEP) return null
            // Each part together with its neighbours: a page of one odd word is no mountain.
            return BookRoad(
                List(STEPS) { step ->
                    var ofAll = 0f
                    var ofHard = 0f
                    for (near in -REACH..REACH) {
                        val other = step + near
                        if (other !in 0 until STEPS) continue
                        val weight = REACH + 1f - kotlin.math.abs(near)
                        ofAll += all[other] * weight
                        ofHard += hard[other] * weight
                    }
                    if (ofAll == 0f) 0f else ofHard / ofAll
                },
            )
        }

        private const val REACH = 2
    }
}
