package app.honmani.reader.data.library

import app.honmani.reader.data.sync.EpubPositions

/** A match in a book: [characters] is ttu's reading position of its first letter (see [BookText]). */
data class SearchHit(
    val characters: Int,
    /** Where in the book it is, 0 to 100. */
    val percent: Int,
    /** The text in front of the match on the same line, at most [BookText.CONTEXT] characters. */
    val before: String,
    val match: String,
    val after: String,
) {
    /** The last few letters before the match, without blanks: the reader finds the match on its page by them. */
    val hint: String get() = before.filterNot { it.isWhitespace() }.takeLast(BookText.HINT)
}

/** The text next to a reading position: [before] and [after] it on the same line. */
data class Around(val before: String, val after: String) {
    /** The last letters before the place, without blanks: the reader finds the place on its page by them. */
    val hint: String get() = before.filterNot { it.isWhitespace() }.takeLast(BookText.HINT)

    /** The first letters after the place, without blanks. */
    val match: String get() = after.filterNot { it.isWhitespace() }.take(BookText.HINT)
}

/** The hits of a search; [more] if the book has further ones past the [BookText.MAX_HITS] listed. */
data class SearchResults(val hits: List<SearchHit>, val more: Boolean)

/**
 * A book's text for searching: one string per document (chapter), furigana left out, lines
 * separated by a line break so a match never runs from one paragraph into the next. Every hit
 * comes with ttu's character count before it (`EpubPositions`: only Japanese letters, digits and
 * Latin letters count), which is the reading position ttu opens the book at.
 */
class BookText(private val documents: List<String>) {
    /** Characters before each document, as ttu counts them. */
    private val starts: IntArray
    /** Characters in the whole book, as ttu counts them. */
    val total: Int

    init {
        var sum = 0
        starts = IntArray(documents.size) { i ->
            sum.also { sum += EpubPositions.count(documents[i]) }
        }
        total = sum
    }

    /**
     * Where each chapter begins, in reading order, the first at 0: the book's documents, without those too short
     * to be a chapter (a cover, a title page), which count to the chapter after them.
     */
    val chapters: List<Int> by lazy {
        val long = documents.indices.filter { (if (it + 1 < starts.size) starts[it + 1] else total) - starts[it] >= MIN_CHAPTER }
        // A chapter begins where the one before it ends, so what is short in between belongs to the next one.
        listOf(0) + long.drop(1).map { index ->
            var first = index
            while (first - 1 !in long) first--
            starts[first]
        }
    }

    /**
     * Where [query] (blanks around it ignored; upper and lower case, full and half width alike) is in the book, in
     * reading order: at most [maxHits] hits, matches never overlap.
     */
    fun find(query: String, maxHits: Int = MAX_HITS): SearchResults = find(listOf(query), maxHits)

    /** Where any of [queries] is, as [find]; where several begin, the longest. */
    fun find(queries: List<String>, maxHits: Int = MAX_HITS): SearchResults {
        val needles = queries.map { plain(it.trim()) }.filter { it.isNotEmpty() }.distinct().sortedByDescending { it.length }
        if (needles.isEmpty()) return SearchResults(emptyList(), more = false)
        val hits = ArrayList<SearchHit>()
        for ((index, text) in documents.withIndex()) {
            var counted = starts[index]
            var countedTo = 0
            var from = 0
            val searched = plain(text)
            // Where each needle is next, or the end of the text; found again only once passed.
            val next = IntArray(needles.size) { -1 }
            while (true) {
                for (i in needles.indices) {
                    if (next[i] < from) next[i] = searched.indexOf(needles[i], from).let { if (it < 0) Int.MAX_VALUE else it }
                }
                val at = next.min()
                if (at == Int.MAX_VALUE) break
                val needle = needles[next.indexOf(at)]
                if (hits.size == maxHits) return SearchResults(hits, more = true)
                counted += EpubPositions.count(text.substring(countedTo, at))
                countedTo = at
                val end = at + needle.length
                hits += SearchHit(
                    characters = counted,
                    percent = if (total == 0) 0 else (counted * 100L / total).toInt(),
                    before = text.substring(lineStart(text, at), at),
                    match = text.substring(at, end),
                    after = text.substring(end, lineEnd(text, end)),
                )
                from = end
            }
        }
        return SearchResults(hits, more = false)
    }

    /**
     * The line of the book at ttu's character count [characters]: the text before that place
     * (at most [CONTEXT] characters, same line) and after it (likewise). Null for an empty book.
     */
    fun around(characters: Int): Around? {
        if (documents.isEmpty()) return null
        val position = characters.coerceIn(0, total)
        // A position at the end of a document is also the start of the next, which is the better place.
        val index = starts.indexOfLast { it <= position }.coerceAtLeast(0)
        var rest = position - starts[index]
        val text = documents[index]
        var at = 0
        while (at < text.length) {
            val cp = text.codePointAt(at)
            if (EpubPositions.isCounted(cp)) {
                if (rest == 0) break
                rest--
            }
            at += Character.charCount(cp)
        }
        return Around(text.substring(lineStart(text, at), at), text.substring(at, lineEnd(text, at)))
    }

    /**
     * The text for finding the page that starts at [characters] (a saved reading position): a
     * little way in, as the letters right at the start can run over the page break and never
     * show in one piece.
     */
    fun aroundPageStart(characters: Int): Around? = around(characters + PAGE_START_SLACK)

    /** [text] letter for letter, small and in half width, as it is compared: Ｋ, ｋ and K are the same. */
    private fun plain(text: String): String {
        val letters = CharArray(text.length) { i ->
            val c = text[i]
            (if (c in '\uFF01'..'\uFF5E') c - 0xFEE0 else c).lowercaseChar()
        }
        return String(letters)
    }

    private fun lineStart(text: String, at: Int): Int {
        var start = maxOf(text.lastIndexOf('\n', at - 1) + 1, at - CONTEXT)
        // Not half a surrogate pair.
        if (start in 1 until at && text[start].isLowSurrogate()) start++
        return start
    }

    private fun lineEnd(text: String, from: Int): Int {
        val newline = text.indexOf('\n', from).let { if (it < 0) text.length else it }
        var end = minOf(newline, from + CONTEXT)
        if (end in (from + 1) until text.length && text[end - 1].isHighSurrogate()) end--
        return end
    }

    companion object {
        /** A document of fewer characters than this (a cover, a title page) is no chapter of its own. */
        const val MIN_CHAPTER = 200

        /** Characters of context on each side of a match. */
        const val CONTEXT = 20

        /** The context letters the reader matches on its page to mark the hit. */
        const val HINT = 6

        /** How far into a page its text is taken from, see [aroundPageStart]. */
        const val PAGE_START_SLACK = 8

        /** A search of a very common letter stops here; the list stays quick. */
        const val MAX_HITS = 300
    }
}
