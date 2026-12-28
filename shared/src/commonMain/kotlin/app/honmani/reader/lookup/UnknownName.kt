package app.honmani.reader.lookup

/**
 * A run of kanji that no dictionary has as a word, nor a part of it longer than one character: 斉藤 gives only 藤,
 * "wisteria". Such a run is probably a name, and its single characters are nothing to learn from it.
 */
object UnknownName {
    private val LENGTHS = 2..4
    private const val NUMBERS = "一二三四五六七八九十百千万億兆〇零何数"

    /** The run around [index] of [text], or null; [matchLength]: how many characters the word at the start of a text has (0: none). */
    suspend fun at(text: String, index: Int, matchLength: suspend (String) -> Int): String? {
        fun isKanji(i: Int) = text[i] == '々' || JapaneseText.isKanji(text[i].code)
        if (index !in text.indices || !isKanji(index)) return null
        val start = (index downTo 0).takeWhile(::isKanji).last()
        val end = (index until text.length).takeWhile(::isKanji).last() + 1
        val run = text.substring(start, end)
        if (run.length !in LENGTHS || run.any { it in NUMBERS }) return null
        return run.takeIf { (start until end).all { matchLength(text.substring(it)) <= 1 } }
    }
}
