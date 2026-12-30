package app.honmani.reader.lookup

import app.honmani.reader.data.dictionary.PREFIX_END
import app.honmani.reader.data.dictionary.TermDao
import app.honmani.reader.data.dictionary.TermKey

/**
 * Words written partly in kana where dictionaries have kanji, as children's books do: 日よう日 for 日曜日, 気もち for 気持ち,
 * きょ年 for 去年. The kana has to be what the replaced kanji are read as, and the kanji left has to be read as it is by itself.
 */
internal class MixedSpelling(private val terms: TermDao) {
    class Match(val id: Long, val length: Int)

    /** The words [text] begins with that are spelled so. [readings] are those of the kanji [text] begins with, if it begins with one. */
    suspend fun at(text: String, readings: Set<String>): List<Match> =
        if (kanji(text, 0)) afterKanji(text, readings) else beforeKanji(text)

    /** 日よう日, 気もち. */
    private suspend fun afterKanji(text: String, readings: Set<String>): List<Match> {
        val head = text.indices.firstOrNull { !kanji(text, it) } ?: return emptyList()
        if (!couldBe(text)) return emptyList()
        val kana = text.substring(head).takeWhile(JapaneseText::isHiragana)
        val start = text.take(head)
        val tail = text.substring(head + kana.length).takeWhile { JapaneseText.isKanji(it.code) }
        return readings.filter { it.isNotEmpty() }.take(MAX_READINGS).flatMap { own ->
            val from = own + kana.take(2)
            terms.keysByReadingStartAndExpression(from, from + PREFIX_END, "$start*", LIMIT).map { it to it.reading.removePrefix(own) }
        }.distinctBy { (term, _) -> term.id }.mapNotNull { (term, rest) ->
            val written = term.expression.removePrefix(start)
            if (!replaces(written)) return@mapNotNull null
            // 日よう日: what follows the kana is written with the word's own kanji.
            if (tail.isNotEmpty() && rest.startsWith(kana) && rest.length > kana.length && kanji(written, 0)) {
                val end = (1..tail.length).lastOrNull { written.endsWith(tail.take(it)) && written.length > it }
                if (end != null) return@mapNotNull Match(term.id, head + kana.length + end)
            }
            // 気もち, 百しょう
            if (rest.length < 2 || !kana.startsWith(rest) || term.score < COMMON) null else Match(term.id, head + rest.length)
        }
    }

    /** きょ年, ほし草. */
    private suspend fun beforeKanji(text: String): List<Match> {
        val kana = text.takeWhile(JapaneseText::isHiragana)
        if (kana.length !in 1..MAX_KANA || kana.length == text.length || kana.length == 1 && kana[0] in PARTICLES || kana in WORDS) return emptyList()
        val tail = text.substring(kana.length).takeWhile { JapaneseText.isKanji(it.code) }
        if (tail.isEmpty()) return emptyList()
        val own = terms.ruleKeysByExpression(listOf(tail)).flatMapTo(HashSet()) { listOf(it.reading, voiced(it.reading)) }
        return terms.keysByReadingStartAndExpression(kana, kana + PREFIX_END, "?*$tail", LIMIT).mapNotNull { term ->
            val written = term.expression.removeSuffix(tail)
            if (term.score < COMMON || !replaces(written) || !kanji(written, 0) || written[0] in FUNCTION_KANJI || term.reading.removePrefix(kana) !in own) null else Match(term.id, kana.length + tail.length)
        }
    }

    private fun replaces(written: String) = written.isNotEmpty() && written.any { JapaneseText.isKanji(it.code) }

    private fun voiced(reading: String): String {
        val at = PLAIN.indexOf(reading.firstOrNull() ?: return reading)
        return if (at < 0) reading else VOICED[at] + reading.drop(1)
    }

    companion object {
        /** Whether kana that could belong to the kanji before it follows the kanji [text] begins with: not 猫が, 人は. */
        fun couldBe(text: String): Boolean {
            val head = text.indices.firstOrNull { !kanji(text, it) } ?: return false
            return head in 1..2 && text.length > head + 1 && JapaneseText.isHiragana(text[head]) && JapaneseText.isHiragana(text[head + 1]) && text[head] !in NOT_OF_THE_KANJI
        }

        private fun kanji(text: String, at: Int) = at < text.length && JapaneseText.isKanji(text[at].code)

        private const val NOT_OF_THE_KANJI = "がをはにへでのと"
        private const val PARTICLES = "がをはにへでのとおごやなかもしね"
        private val WORDS = setOf("この", "その", "あの", "どの", "ある", "いる", "いい", "よい", "ない", "する", "した", "また", "もう", "なお", "ただ", "すぐ", "なる", "いう", "より", "から", "まで", "よく", "そう", "こう", "どう", "つい", "なん", "ほか", "まだ", "とき", "こと", "もの")
        private const val FUNCTION_KANJI = "此其彼或何良好善"
        private const val PLAIN = "かきくけこさしすせそたちつてとはひふへほ"
        private const val VOICED = "がぎぐげござじずぜぞだぢづでどばびぶべぼ"
        private const val MAX_KANA = 4
        private const val MAX_READINGS = 8
        private const val LIMIT = 300

        /** The score of a word the dictionary marks as common. */
        private const val COMMON = 100.0
    }
}
