package app.honmani.reader.data.ai

/** Bounded snippet sent to the optional sentence explanation endpoint. */
data class AiSentenceContext(
    val selectedSentence: String,
    val beforeSentences: List<String> = emptyList(),
    val afterSentences: List<String> = emptyList(),
    val targetWord: String? = null,
)

/**
 * Enforces privacy and payload caps on sentence context before any request leaves the device.
 *
 * Works identically for EPUB sentences and manga speech bubbles.
 */
object AiContextBuilder {
    const val MAX_SURROUNDING = 3
    const val MAX_SENTENCE_CHARS = 300
    const val MAX_TOTAL_CHARS = 1200
    private const val MAX_TARGET_WORD_CHARS = 80

    /**
     * Trims inputs, drops blank surrounding sentences, keeps at most [MAX_SURROUNDING] nearest
     * sentences before (last) and after (first), and enforces [MAX_SENTENCE_CHARS] per sentence
     * and [MAX_TOTAL_CHARS] across all sentences while prioritizing [selectedSentence] first.
     */
    fun build(
        selectedSentence: String,
        beforeSentences: List<String> = emptyList(),
        afterSentences: List<String> = emptyList(),
        targetWord: String? = null,
    ): AiSentenceContext {
        val selected = clampStart(selectedSentence.trim(), MAX_SENTENCE_CHARS)
        val trimmedTarget = targetWord?.trim()?.ifEmpty { null }?.let { clampStart(it, MAX_TARGET_WORD_CHARS) }

        val nearestBefore = beforeSentences
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .takeLast(MAX_SURROUNDING)
        val nearestAfter = afterSentences
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .take(MAX_SURROUNDING)

        var remaining = (MAX_TOTAL_CHARS - selected.length).coerceAtLeast(0)
        val keptBefore = arrayOfNulls<String>(nearestBefore.size)
        val keptAfter = arrayOfNulls<String>(nearestAfter.size)

        // Allocate remaining budget from the sentences closest to the selected line outward.
        val maxDistance = maxOf(nearestBefore.size, nearestAfter.size)
        for (distance in 0 until maxDistance) {
            if (remaining <= 0) break
            val beforeIdx = nearestBefore.size - 1 - distance
            if (beforeIdx >= 0) {
                val limit = minOf(MAX_SENTENCE_CHARS, remaining)
                val clamped = clampEnd(nearestBefore[beforeIdx], limit)
                if (clamped.isNotEmpty()) {
                    keptBefore[beforeIdx] = clamped
                    remaining -= clamped.length
                }
            }
            if (remaining <= 0) break
            if (distance < nearestAfter.size) {
                val limit = minOf(MAX_SENTENCE_CHARS, remaining)
                val clamped = clampStart(nearestAfter[distance], limit)
                if (clamped.isNotEmpty()) {
                    keptAfter[distance] = clamped
                    remaining -= clamped.length
                }
            }
        }

        return AiSentenceContext(
            selectedSentence = selected,
            beforeSentences = keptBefore.filterNotNull(),
            afterSentences = keptAfter.filterNotNull(),
            targetWord = trimmedTarget,
        )
    }

    private fun clampStart(text: String, maxChars: Int): String {
        if (maxChars <= 0) return ""
        if (text.length <= maxChars) return text
        var end = maxChars
        if (text[end - 1].isHighSurrogate()) end--
        return text.substring(0, end)
    }

    private fun clampEnd(text: String, maxChars: Int): String {
        if (maxChars <= 0) return ""
        if (text.length <= maxChars) return text
        var start = text.length - maxChars
        if (text[start].isLowSurrogate()) start++
        return text.substring(start)
    }
}
