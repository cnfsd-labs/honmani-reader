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
}
