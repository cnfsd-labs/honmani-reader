package app.honmani.reader.data.words

/** Where a word was met before the lookup on screen: the sentence, with the word at [start] until [end]. */
data class EarlierMeeting(
    val sentence: String,
    val start: Int,
    val end: Int,
    val bookTitle: String?,
    val metAt: Long,
) {
    companion object {
        /** A sentence is shown cut to about this many characters, around the word. */
        const val MAX_SHOWN = 60
        private const val BEFORE_WORD = 24

        /**
         * The latest of [lookups] (newest first) in a book or manga that was in another sentence than
         * [now], the one on screen; null when there is none.
         */
        fun of(lookups: List<WordLookupEntity>, now: String): EarlierMeeting? {
            val shown = now.trim()
            val lookup = lookups.firstOrNull {
                val sentence = it.sentence.trim()
                it.origin == LookupOrigin.READER && sentence.isNotEmpty() &&
                    // The saved sentence may be cut short.
                    !(shown.isNotEmpty() && (shown.startsWith(sentence) || sentence.startsWith(shown))) &&
                    0 <= it.surfaceStart && it.surfaceStart < it.surfaceEnd && it.surfaceEnd <= it.sentence.length &&
                    // The word alone (a sentence cut around it) reminds nobody of anything.
                    sentence.length > it.surfaceEnd - it.surfaceStart
            } ?: return null
            return cut(lookup)
        }

        private fun cut(lookup: WordLookupEntity): EarlierMeeting {
            val text = lookup.sentence.replace('\n', ' ')
            var from = 0
            var until = text.length
            if (text.length > MAX_SHOWN) {
                from = (lookup.surfaceStart - BEFORE_WORD).coerceIn(0, text.length - MAX_SHOWN)
                until = maxOf(from + MAX_SHOWN, lookup.surfaceEnd)
                if (from > 0 && text[from].isLowSurrogate()) from--
                if (until < text.length && text[until].isLowSurrogate()) until++
            }
            val lead = if (from > 0) "…" else ""
            val tail = if (until < text.length) "…" else ""
            return EarlierMeeting(
                sentence = lead + text.substring(from, until) + tail,
                start = lookup.surfaceStart - from + lead.length,
                end = lookup.surfaceEnd - from + lead.length,
                bookTitle = lookup.bookTitle?.takeIf { it.isNotBlank() },
                metAt = lookup.lookedUpAt,
            )
        }
    }
}
