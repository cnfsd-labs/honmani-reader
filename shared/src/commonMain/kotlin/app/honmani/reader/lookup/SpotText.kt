package app.honmani.reader.lookup

/**
 * Text found where the reader tapped a place of a page without a known bubble. Slanted Latin letters and patterns are
 * read as a few kana (ビブジ), so kana alone counts only if a word begins it: such a tap is mostly meant for the menu.
 */
object SpotText {
    /** [matchLength]: how many characters the word at the start of a text has (0: none). */
    suspend fun isWorthShowing(text: String, matchLength: suspend (String) -> Int): Boolean {
        val letters = text.dropWhile { !it.isLetter() }
        if (letters.isEmpty()) return false
        if (letters.any { JapaneseText.isKanji(it.code) }) return true
        return matchLength(letters) >= 2
    }

    /**
     * Whether a bubble of [text] in a box of [area] (its share of the page) is a pattern or slanted Latin sign misread as
     * a few kana: far larger than its letters would need, no word, and no drawn sound either.
     */
    suspend fun isMisread(text: String, area: Float, matchLength: suspend (String) -> Int): Boolean =
        text.length <= FEW && area / text.length.coerceAtLeast(1) > LARGE &&
            !SoundEffect.mayBeSound(text) && !SoundEffect.isSound(text) && !SoundEffect.repeats(text) &&
            !isWorthShowing(text, matchLength)

    private const val FEW = 5

    /** Of the page for each character; those in bubbles take about 0.002. */
    private const val LARGE = 0.03f
}
