package app.honmani.reader.lookup

/**
 * Where the word begins that a tap on one character of a speech bubble means. A finger hides several of a manga's small
 * characters, so a tap in the middle of 大学 is meant for the word, not for 学.
 */
object WordAtTap {
    /** How far back a word is looked for. */
    private const val REACH = 12

    /**
     * The start of the word of [text] that covers the character at [index]. Goes word by word, as reading does, from an
     * earlier place where one is sure to begin; [matchLength] is how many characters the word at the start of a text has
     * (0: none).
     */
    suspend fun start(text: String, index: Int, matchLength: suspend (String) -> Int): Int {
        val near = letterNear(text, index) ?: return 0
        val tapped = JapaneseText.letterBeforeMark(text, near) ?: near
        var at = safeStart(text, tapped)
        while (at < tapped) {
            val next = at + matchLength(text.substring(at)).coerceAtLeast(Character.charCount(text.codePointAt(at)))
            if (next > tapped) return at
            at = next
        }
        return tapped
    }

    /** The letter or digit at [index], else the next one, else the one before. */
    private fun letterNear(text: String, index: Int): Int? {
        fun isLetter(i: Int) = Character.isLetterOrDigit(text.codePointAt(i)) && !Character.isLowSurrogate(text[i])
        val from = index.coerceIn(0, maxOf(0, text.length - 1))
        return (from until text.length).firstOrNull(::isLetter) ?: (from - 1 downTo 0).firstOrNull(::isLetter)
    }

    /**
     * After a mark or at the start of the text; in a long run without one at the second change from kana to kanji before
     * the tap: a single one can be inside a word (取り寄せる).
     */
    private fun safeStart(text: String, tapped: Int): Int {
        var changes = 0
        var i = tapped
        while (i > 0) {
            val before = text[i - 1]
            if (!Character.isLetterOrDigit(before) && !Character.isSurrogate(before)) return i
            if (isHiragana(before) && !isHiragana(text[i]) && ++changes == 2) return i
            if (tapped - i >= REACH && !Character.isLowSurrogate(text[i])) return i
            i--
        }
        return 0
    }

    private fun isHiragana(ch: Char) = ch in '\u3041'..'\u309F'
}
