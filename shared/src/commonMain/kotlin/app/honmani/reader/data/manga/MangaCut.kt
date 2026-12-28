package app.honmani.reader.data.manga

/**
 * The part of a manga page to show for a sentence read on it: the panel its speech bubble is in, or
 * the bubble with some of the drawing around it. Everything in shares of the page (0 to 1).
 */
data class MangaCut(
    val part: MangaBox,
    /** Where the word is on the page: a box for each column it runs through; empty if not known. */
    val word: List<MangaBox>,
) {
    companion object {
        /** The usual shape: this much wider than high. */
        private const val SHAPE = 1.5f

        /** How much of the page's width is shown at least, and of a drawing over two pages. */
        private const val WIDTH = 0.72f
        private const val WIDTH_SPREAD = 0.42f

        /** Kept around a bubble that is larger than the usual part. */
        private const val MARGIN = 0.04f

        /**
         * The part of [page] around the bubble [sentence] was read in; null if no bubble says it (the
         * page was read anew since). [panels] are the page's, if it has any. The word is at [start] until [end] in the sentence.
         */
        fun find(page: MangaPageOcr, sentence: String, start: Int, end: Int, panels: List<MangaBox> = emptyList()): MangaCut? {
            if (page.imageWidth <= 0 || page.imageHeight <= 0) return null
            val wanted = sentence.indices.filterNot { sentence[it].isWhitespace() }
            val text = String(CharArray(wanted.size) { sentence[wanted[it]] })
            if (text.isEmpty()) return null
            val (bubble, places, shift) = page.bubbles.mapNotNull { bubble ->
                val kept = bubble.text.indices.filterNot { bubble.text[it].isWhitespace() }
                val said = String(CharArray(kept.size) { bubble.text[kept[it]] })
                val at = said.indexOf(text)
                val within = if (at < 0 && said.length >= SHORTEST_PART) text.indexOf(said) else -1
                when {
                    at >= 0 -> Found(bubble, kept, at)
                    // A sentence over several bubbles: the one with the word in it.
                    within >= 0 && wanted.indexOf(start) in within until within + said.length -> Found(bubble, kept, -within)
                    else -> null
                }
            }.minByOrNull {
                // The bubble that says just this, before a longer one that says it too; of parts the longest.
                if (it.places.size >= text.length) it.places.size else Int.MAX_VALUE - it.places.size
            } ?: return null
            val letters = (wanted.indices.filter { wanted[it] in start until end }).mapNotNull { places.getOrNull(it + shift) }
            val word = if (letters.isEmpty()) emptyList() else bubble.boxesOf(letters.min()..letters.max())
            return MangaCut(scene(bubble.box, panels, page.imageWidth.toFloat() / page.imageHeight), word)
        }

        private data class Found(val bubble: MangaBubble, val places: List<Int>, val shift: Int)

        /** What to show of a page for the bubble at [box]: its panel, unless that is most of the page. */
        fun scene(box: MangaBox, panels: List<MangaBox>, pageShape: Float): MangaBox {
            val x = box.x + box.width / 2
            val y = box.y + box.height / 2
            val panel = panels.firstOrNull { x in it.x..it.right && y in it.y..it.bottom && it.width * it.height <= LARGEST_PANEL }
                ?: return around(box, pageShape)
            // Bubbles often reach out of their panel.
            val left = minOf(panel.x, box.x - EDGE).coerceAtLeast(0f)
            val top = minOf(panel.y, box.y - EDGE).coerceAtLeast(0f)
            return MangaBox(left, top, maxOf(panel.right, box.right + EDGE).coerceAtMost(1f) - left, maxOf(panel.bottom, box.bottom + EDGE).coerceAtMost(1f) - top)
        }

        /** [pageShape]: the page's width through its height. */
        private fun around(box: MangaBox, pageShape: Float): MangaBox {
            val width = maxOf(if (pageShape > 1f) WIDTH_SPREAD else WIDTH, box.width + 2 * MARGIN).coerceAtMost(1f)
            val height = maxOf(width * pageShape / SHAPE, box.height + 2 * MARGIN * pageShape).coerceAtMost(1f)
            val left = (box.x + box.width / 2 - width / 2).coerceIn(0f, 1f - width)
            val top = (box.y + box.height / 2 - height / 2).coerceIn(0f, 1f - height)
            return MangaBox(left, top, width, height)
        }

        /** A larger one is too small on a card to see anything. */
        private const val LARGEST_PANEL = 0.5f
        private const val EDGE = 0.01f
        private const val SHORTEST_PART = 2
    }
}
