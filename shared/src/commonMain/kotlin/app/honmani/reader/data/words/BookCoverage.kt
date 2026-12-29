package app.honmani.reader.data.words

import app.honmani.reader.data.difficulty.BookWords

/**
 * How much of a book's text the reader really knows: the share of its running words (names left
 * out, as in grading, and ignored words) that [WordKnowledge.isKnown], the same state that marks a word Known in the
 * text, and how many distinct words are neither known nor in Learning. Not an estimate: a new
 * reader knows 0%, and words in Learning are not known yet.
 */
data class BookCoverage(
    val known: Float,
    val newWords: Int,
    /** What [known] becomes once the [TOP] new words the book uses most are known; null when it has fewer. */
    val withTop: Float? = null,
    /** Where the book is hard; null for a short text, or where nobody asked. */
    val road: BookRoad? = null,
    /** For a finished book, how many of its words the reader has learned since. */
    val learnedSince: Int = 0,
) {
    companion object {
        /** A first list to learn: an evening or two. */
        const val TOP = 20

        /** How many of the book's [words] are among the [saved] ones marked known after [since]. */
        fun learnedSince(words: BookWords, saved: List<WordEntity>, since: Long): Int {
            val learned = saved.mapNotNullTo(HashSet()) { word -> word.expression.takeIf { !word.ignored && (word.learnedAt ?: 0L) > since } }
            return if (learned.isEmpty()) 0 else words.keys.count { it in learned }
        }

        fun of(words: BookWords, knowledge: WordKnowledge): BookCoverage? {
            var all = 0L
            var known = 0L
            var newWords = 0
            val newUses = ArrayList<Int>()
            for (i in 0 until words.size) {
                val uses = words.positions[i].size
                val key = words.keys[i]
                // Ignored words (names, wrong splits) count neither as known nor as text to know.
                if (knowledge.isIgnored(key)) continue
                all += uses
                if (knowledge.isKnown(key)) {
                    known += uses
                } else if (!knowledge.isLearning(key)) {
                    newWords++
                    newUses += uses
                }
            }
            if (all == 0L) return null
            val withTop = if (newWords < TOP) null else (known + newUses.sortedDescending().take(TOP).sum()).toFloat() / all
            return BookCoverage(known.toFloat() / all, newWords, withTop)
        }
    }
}

/** A word of a book that the reader does not know yet, and how often the book uses it. */
data class UnknownWord(val key: String, val uses: Int)

/**
 * The words of a book that are neither known nor in Learning (as [BookCoverage.newWords] counts
 * them): the [words] used most often first (at most [LIMIT]), and how many there are in all
 * ([total]). With a [range] (of [BookWords.POSITIONS] steps, such as [ChapterAhead]) only the
 * words used there, counted by their uses there.
 */
data class UnknownWords(
    val words: List<UnknownWord>,
    val total: Int,
    /** Which part of the book ahead the list is of; null for the whole book. */
    val ahead: Ahead? = null,
) {
    companion object {
        /** A list this long is read before a book; more only slows the sheet down. */
        const val LIMIT = 200

        /** The words that hold sentences together: at the top of every list, and nobody learns them from a card. */
        private val GRAMMAR = setOf(
            "は", "が", "を", "に", "で", "と", "も", "の", "へ", "から", "まで", "より", "ほど", "だけ", "しか", "ばかり", "くらい", "ぐらい", "など", "や", "か",
            "ね", "よ", "な", "ぞ", "ぜ", "さ", "わ", "て", "ば", "し", "けど", "けれど", "けれども", "のに", "ので", "には", "では", "とは", "でも", "ても",
            "だ", "です", "ます", "た", "ない", "ん", "のだ", "んだ", "だろう", "でしょう", "という", "って", "ながら", "たり", "ず", "ぬ", "う", "よう",
        )

        fun of(words: BookWords, knowledge: WordKnowledge, limit: Int = LIMIT, range: IntRange? = null): UnknownWords {
            val unknown = ArrayList<Int>()
            val uses = IntArray(words.size)
            for (i in 0 until words.size) {
                val key = words.keys[i]
                if (knowledge.isKnown(key) || knowledge.isLearning(key) || knowledge.isIgnored(key)) continue
                val positions = words.positions[i]
                uses[i] = if (range == null) {
                    positions.size
                } else {
                    BookWords.countUpTo(positions, range.last) - BookWords.countUpTo(positions, range.first - 1)
                }
                if (uses[i] > 0) unknown += i
            }
            // Most used first; of equally used words the more common one (a lower rank) first.
            val top = unknown
                .filter { words.keys[it].substringBefore('\u0000') !in GRAMMAR }
                .sortedWith(
                    compareByDescending<Int> { uses[it] }
                        .thenBy { words.ranks[it] }
                        .thenBy { words.keys[it] },
                )
                .take(limit)
                .map { UnknownWord(words.keys[it], uses[it]) }
            return UnknownWords(top, unknown.size)
        }
    }
}

/**
 * The part of a book a reader reads next, for "Next chapter" in the list of unknown words: from
 * the reading point to the end of its chapter (a document of an EPUB; a TXT is one), as a range of
 * [BookWords.POSITIONS] steps. When less than [MIN_CHARACTERS] of that chapter is left (its last
 * page, or a title page), the chapters after it are added until that much is ahead.
 */
object ChapterAhead {
    /** About three pages. */
    const val MIN_CHARACTERS = 2_000

    /**
     * What [of] gives for these [lengths] and [step]: the chapter ahead, the rest of the book when
     * its chapters are unknown, or nothing when the book is finished.
     */
    fun kind(lengths: List<Int>, step: Int): Ahead = when {
        step >= BookWords.POSITIONS -> Ahead.END_OF_BOOK
        lengths.sumOf { it.toLong() } == 0L -> Ahead.REST_OF_BOOK
        else -> Ahead.CHAPTER
    }

    /**
     * [lengths]: the chapters' lengths as the grader counts them (`Difficulty.measure`, whose
     * word positions are shares of their sum); [step]: the reading point.
     */
    fun of(lengths: List<Int>, step: Int): IntRange {
        val total = lengths.sumOf { it.toLong() }
        if (total == 0L) return step..BookWords.POSITIONS
        val at = step.toLong() * total / BookWords.POSITIONS
        var end = 0L
        var next = 0
        // The chapter the reading point is in.
        while (next < lengths.size && end <= at) end += lengths[next++]
        while (end - at < MIN_CHARACTERS && next < lengths.size) end += lengths[next++]
        // The step of the chapter's last character, rounded down like the word positions.
        val last = if (end >= total) BookWords.POSITIONS else ((end - 1) * BookWords.POSITIONS / total).toInt()
        return step..maxOf(step, last)
    }
}

/** The part ahead of the reading point a list of unknown words is of (see [ChapterAhead]). */
enum class Ahead { CHAPTER, REST_OF_BOOK, END_OF_BOOK }
