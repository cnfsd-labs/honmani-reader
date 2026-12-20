package app.honmani.reader.data.words

/**
 * The chapter lengths of books ([ChapterAhead]), kept in memory by content hash so reopening the
 * "Next chapter" list doesn't read the book again. A changed book has another hash, so it is measured
 * anew; at most [capacity] books are kept, the least recently used dropped first. Thread-safe.
 */
class ChapterLengths(private val capacity: Int = 8) {
    private val cache = object : LinkedHashMap<String, List<Int>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Int>>?): Boolean = size > capacity
    }

    /** The lengths for [contentHash], from [measure] on the first call; a null result (no book file) isn't kept. */
    fun get(contentHash: String, measure: () -> List<Int>?): List<Int>? {
        synchronized(cache) { cache[contentHash]?.let { return it } }
        val lengths = measure() ?: return null
        synchronized(cache) { cache[contentHash] = lengths }
        return lengths
    }
}
