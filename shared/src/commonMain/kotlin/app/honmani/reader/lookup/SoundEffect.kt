package app.honmani.reader.lookup

/**
 * Drawn sounds of a manga (プルルルル, あああ): kana alone with one of them three times in a row. A dictionary
 * still finds a word in them (縷々 in るるる), which only misleads. ドキドキ is a word and stays one.
 */
object SoundEffect {
    /** Katakana cut short at the end (ポタッ, ガシャンッ): most likely a sound too, if no dictionary knows it. */
    fun mayBeSound(text: String): Boolean {
        val letters = text.filter { it.isLetter() || it == 'ー' }
        return letters.length in 2..8 && letters.last() == 'ッ' && letters.all { it in 'ァ'..'ヶ' || it == 'ー' }
    }

    /** ゴシ beside something being scrubbed is half of ゴシゴシ, which dictionaries have; null if [text] is no such half. */
    fun doubled(text: String): String? =
        text.takeIf { it.length in 2..3 && it.all { c -> c in 'ァ'..'ヶ' || c == 'ー' } && it.toSet().size > 1 }?.let { it + it }

    /** ルルル, プルルル, ガタガタ, ドドドッ: katakana no dictionary knows that repeats itself as drawn sounds do, and names don't. */
    fun repeats(katakana: String): Boolean = REPEATED.containsMatchIn(katakana.trimEnd('ッ', 'ー', 'ァ', 'ィ', 'ゥ', 'ェ', 'ォ'))

    /**
     * A bubble that is one sound drawn twice or more and nothing else (チューチュー, ドキドキ). A dictionary may well
     * explain it, but nobody wants a flashcard of each: it is only saved if the reader says so.
     */
    fun isDrawnSound(text: String): Boolean {
        val letters = text.filter { it.isLetter() || it == 'ー' }
        return letters.all { it in 'ァ'..'ヶ' || it == 'ー' } && TWICE.matches(letters.trimEnd('ッ'))
    }

    fun isSound(text: String): Boolean {
        val letters = text.filter { it.isLetter() || it == 'ー' }
        if (letters.length < 3 || !letters.all(JapaneseText::isKana)) return false
        val kana = letters.map(::plain)
        return (2 until kana.size).any { kana[it] != 'ー' && kana[it] == kana[it - 1] && kana[it] == kana[it - 2] }
    }

    /** Katakana as hiragana, small kana as large ones: recognition mixes them up in drawn letters. */
    private fun plain(c: Char): Char {
        val hiragana = if (c in 'ァ'..'ヶ') c - ('ァ' - 'ぁ') else c
        return SMALL[hiragana] ?: hiragana
    }

    private val REPEATED = Regex("(.)\\1\\1$|(..)\\2$")
    private val TWICE = Regex("(.{2,4}?)\\1+")
    private val SMALL = "ぁあぃいぅうぇえぉおゃやゅゆょよっつゎわ".chunked(2).associate { it[0] to it[1] }
}
