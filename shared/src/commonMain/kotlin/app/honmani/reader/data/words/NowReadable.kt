package app.honmani.reader.data.words

import java.time.LocalDate
import kotlin.random.Random

/** A sentence the reader once needed the dictionary for and whose looked-up words they know by now. */
data class NowReadable(
    val sentence: String,
    /** One lookup of each word, in the order the words stand in the sentence. */
    val lookups: List<WordLookupEntity>,
) {
    /** When it was read: the first of its lookups. */
    val readAt: Long = lookups.minOf { it.lookedUpAt }

    companion object {
        /** One word may be chance; from two on, the sentence was hard. */
        private const val WORDS = 2
        private const val SHORTEST = 6

        /** What still reads at a glance. */
        private const val LONGEST = 90

        /**
         * All of them in [lookups]: every word looked up in the sentence is in [known] (word ids), and the last of those
         * lookups was before [settled] (epoch ms), so it is no longer remembered from then.
         */
        fun all(lookups: List<WordLookupEntity>, known: Set<Long>, settled: Long): List<NowReadable> = lookups
            .filter { it.origin == LookupOrigin.READER && it.sentence.length in SHORTEST..LONGEST && '\n' !in it.sentence.trim() }
            .groupBy { it.sentence }
            .mapNotNull { (sentence, group) ->
                val words = group.groupBy { it.wordId }
                if (words.size < WORDS || words.keys.any { it !in known } || group.any { it.lookedUpAt >= settled }) return@mapNotNull null
                NowReadable(sentence, words.values.map { of -> of.minBy { it.lookedUpAt } }.sortedBy { it.surfaceStart })
            }

        /** One of [sentences] for [day]; each has had its turn before one comes back. */
        fun pick(sentences: List<NowReadable>, day: LocalDate): NowReadable? {
            if (sentences.isEmpty()) return null
            val number = day.toEpochDay()
            return sentences.sortedBy { it.readAt }.shuffled(Random(number / sentences.size))[(number % sentences.size).toInt()]
        }
    }
}
