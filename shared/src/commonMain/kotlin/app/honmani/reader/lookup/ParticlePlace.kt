package app.honmani.reader.lookup

import app.honmani.reader.data.difficulty.Segmenter

/**
 * Where a particle can stand. Children's books in kana put spaces between the parts of a sentence
 * (おかあさんは はなを かいました): a particle follows a word there, so はな after a space is no は + な.
 */
object ParticlePlace {
    private const val PARTICLES = "はがをにへとのもでやし"

    /** What a sentence or a quote starts after. */
    private const val STARTS_AFTER = "。！？!?…「『（("

    fun isParticle(letter: Char): Boolean = letter in PARTICLES

    /**
     * Whether no particle can stand at [at] of [text]: after a space, or where a sentence starts ([sentence]: [text]
     * starts with one). After a quote or a number one can, also with a space between (「はい」 と).
     */
    fun noneAt(text: String, at: Int, sentence: Boolean): Boolean {
        var before = at - 1
        while (before >= 0 && text[before].isWhitespace()) before--
        return when {
            before < 0 -> sentence || at > 0
            before == at - 1 -> text[before] in STARTS_AFTER
            else -> Segmenter.isJapanese(text[before]) || text[before] in STARTS_AFTER || text[before] in "、,"
        }
    }
}
