package app.honmani.reader.lookup

/**
 * Numbers written with digits, where dictionaries have the kanji: 20歳 is 二十歳 (はたち), 2人 is 二人 (ふたり). Without a
 * kanji or counting kana after them the digits are what dictionaries have in full width: ３Ｄ.
 */
internal object NumberWords {
    fun isDigit(c: Char) = c in '0'..'9' || c in '０'..'９'

    /** The digits [text] begins with. */
    fun digits(text: String): Int = text.indexOfFirst { !isDigit(it) }.let { if (it < 0) text.length else it }

    /** [text], which begins with digits, as a dictionary writes it; null if it is only a number or too long a one. */
    fun written(text: String): String? {
        val end = digits(text)
        if (end == 0 || end == text.length || end > MAX_DIGITS) return null
        val number = text.take(end).map { if (it <= '9') it - '0' else it - '０' }
        val rest = text.substring(end)
        if (!JapaneseText.isKanji(rest.codePointAt(0)) && rest[0] !in COUNTING_KANA) return String(CharArray(end) { '０' + number[it] }) + rest
        val value = number.fold(0) { sum, digit -> sum * 10 + digit }
        return if (value == 0) null else kanji(value) + rest
    }

    private fun kanji(value: Int): String = buildString {
        var left = value
        for ((size, sign) in listOf(1000 to '千', 100 to '百', 10 to '十')) {
            val count = left / size
            left %= size
            if (count > 1) append(ONES[count - 1])
            if (count > 0) append(sign)
        }
        if (left > 0) append(ONES[left - 1])
    }

    private const val ONES = "一二三四五六七八九"

    /** 2つ, 1か月, 3ヶ所, 5ヵ国 */
    private const val COUNTING_KANA = "つかカヶヵケ"
    private const val MAX_DIGITS = 4
}
