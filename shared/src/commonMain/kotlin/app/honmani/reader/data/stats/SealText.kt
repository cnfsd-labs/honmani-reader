package app.honmani.reader.data.stats

/** What a milestone's stamp says: the goal in kanji with its counter (十万字, 二十五冊), as on a carved seal. */
object SealText {
    fun of(kind: MilestoneKind, goal: Long): String {
        val number = kanji(goal)
        return when (kind) {
            MilestoneKind.CHARACTERS -> number + "字"
            MilestoneKind.HOURS -> number + "時"
            MilestoneKind.BOOKS -> number + "冊"
            MilestoneKind.DAYS -> number + "日"
            MilestoneKind.WORDS_LEARNED -> number + "語"
            MilestoneKind.ANKI -> number + "枚"
            MilestoneKind.SPEED -> "時速$number"
        }
    }

    /** The text in the columns of a seal, to be set from the right: one, or two of the same length or nearly. */
    fun columns(text: String): List<String> = if (text.length <= 2) listOf(text) else text.chunked((text.length + 1) / 2)

    /** [number] (1 to 99,999,999) as it is written in kanji: 250000 is 二十五万. */
    fun kanji(number: Long): String {
        require(number in 1..99_999_999) { "$number has no seal" }
        val tens = number / 10_000
        return (if (tens > 0) below10000(tens.toInt()) + "万" else "") + below10000((number % 10_000).toInt())
    }

    private fun below10000(number: Int): String = buildString {
        var rest = number
        for ((unit, sign) in listOf(1_000 to "千", 100 to "百", 10 to "十")) {
            val digit = rest / unit
            if (digit > 1) append(DIGITS[digit])
            if (digit > 0) append(sign)
            rest %= unit
        }
        if (rest > 0) append(DIGITS[rest])
    }

    private const val DIGITS = "〇一二三四五六七八九"
}
