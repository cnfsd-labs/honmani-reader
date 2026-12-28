package app.honmani.reader.data.decks

import app.honmani.reader.anki.AnkiWords
import app.honmani.reader.lookup.PitchAccent
import java.net.URLDecoder

/** Japanese text of a deck, and where its word stands in it (0 to 0: not found). */
data class MarkedText(val text: String, val start: Int, val end: Int)

/** Reads the HTML of an Anki field as plain text. */
object DeckText {
    private val RUBY = Regex("<rt[^>]*>.*?</rt>|<rp[^>]*>.*?</rp>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val HIDDEN = Regex("<style.*?</style>|<script.*?</script>|<!--.*?-->", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val LINE_BREAK = Regex("<br\\s*/?>|</div>|</p>|</li>|</tr>", RegexOption.IGNORE_CASE)
    // A quoted attribute may hold a ">".
    private const val ATTRIBUTES = "(?:[^>\"']++|\"[^\"]*+\"|'[^']*+')*+"
    private val TAG = Regex("<$ATTRIBUTES>|<[^>]*>")
    private val SOUND = Regex("\\[sound:([^\\]]*)]", RegexOption.IGNORE_CASE)
    private val IMAGE = Regex("<img\\s$ATTRIBUTES>", RegexOption.IGNORE_CASE)
    private val SOURCE = Regex("\\ssrc\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+))", RegexOption.IGNORE_CASE)
    private val CLOZE = Regex("\\{\\{c\\d+::(.*?)(?:::.*?)?\\}\\}")
    private val FURIGANA = Regex("\\[[^\\]]*]")
    private val KANJI_READING = Regex("[一-鿿々〆ヶ0-9０-９]+\\[([^\\]]*)]")
    private val BOLD = Regex("<(?:b|strong)(?:\\s[^>]*)?>(.*?)</(?:b|strong)>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ENTITY = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);")
    private val SPACES = Regex("[ \\t\\u00a0]+")
    private val ENTITIES = mapOf("nbsp" to " ", "lt" to "<", "gt" to ">", "quot" to "\"", "amp" to "&", "apos" to "'", "hellip" to "…", "mdash" to "—", "ndash" to "–")

    // Marks that no deck text holds, to keep a bold word's place while markup goes.
    private const val OPEN = '\u0001'
    private const val CLOSE = '\u0002'

    /** The first sound of a field, as its file is named. */
    fun sound(html: String): String? = SOUND.find(html)?.groupValues?.get(1)?.let(::entities)?.trim()?.ifEmpty { null }

    /** The names the first picture of a field may have among the media: as written, and with its `%20`s read. */
    fun image(html: String): List<String> {
        val found = IMAGE.find(html)?.let { SOURCE.find(it.value) } ?: return emptyList()
        val name = entities(found.groupValues.drop(1).firstOrNull { it.isNotEmpty() }.orEmpty())
        if (name.isEmpty() || name.startsWith("http") || name.startsWith("data:")) return emptyList()
        val decoded = try {
            URLDecoder.decode(name.replace("+", "%2B"), "UTF-8")
        } catch (e: IllegalArgumentException) {
            name
        }
        return listOf(name, decoded).distinct()
    }

    /** Text in any language, its lines kept. */
    fun plain(html: String): String = strip(html).lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n")

    /**
     * A Japanese sentence on one line, readings in brackets and the spaces before them gone. [words] are the spellings
     * of its word: its place is the bold part, else the first of them found, else its unchanging beginning (食べ of 食べる).
     */
    fun sentence(html: String, words: List<String>): MarkedText {
        val bold = BOLD.findAll(html).toList()
        // A sentence in bold from end to end marks nothing.
        val marked = html.takeIf { bold.isEmpty() } ?: html.replaceRange(bold[0].range, "$OPEN${bold[0].groupValues[1]}$CLOSE")
        val line = strip(marked.replace(FURIGANA, "")).lines().joinToString("") { it.trim() }
        val out = StringBuilder()
        var start = -1
        var end = -1
        for ((i, c) in line.withIndex()) {
            when {
                c == OPEN -> start = out.length
                c == CLOSE -> end = out.length
                c == ' ' || c == '　' -> if (!besideJapanese(line, i)) out.append(c)
                else -> out.append(c)
            }
        }
        val text = out.toString()
        if (start in 0 until end && end - start < text.length) return MarkedText(text, start, end)
        for (word in words.filter { it.isNotEmpty() }) {
            val at = text.indexOf(word)
            if (at >= 0) return MarkedText(text, at, at + word.length)
        }
        for (word in words) {
            val kanji = word.indexOfLast { it in '一'..'鿿' }
            for (length in word.length - 1 downTo maxOf(kanji + 1, if (kanji < 0) 2 else 1)) {
                val at = text.indexOf(word.substring(0, length))
                if (at >= 0) return MarkedText(text, at, at + length)
            }
        }
        return MarkedText(text, 0, 0)
    }

    /** The reading a field gives, in kana: written plainly or as furigana in brackets (` 食[た]べる`); null if it is no reading. */
    fun reading(html: String): String? {
        AnkiWords.kana(html)?.let { return it }
        val line = strip(html).lineSequence().firstOrNull { it.isNotBlank() } ?: return null
        if ('[' !in line) return null
        // Kanji directly before a bracket are what it reads.
        val kana = line.replace(KANJI_READING, "$1").filterNot { it == ' ' || it == '　' }
        return kana.takeIf { text -> text.isNotEmpty() && text.all { it in 'ぁ'..'ゖ' || it in 'ァ'..'ヶ' || it == 'ー' } }
    }

    /**
     * The downstep ([PitchAccent]) an accent field gives: a number (`[2]`), or kana drawn with a line over the high part
     * that steps down (`border-right`) or marked ꜜ or ＼. Null if it gives none, or none that fits [reading].
     */
    fun downstep(html: String, reading: String?): Int? {
        val expected = reading?.let { PitchAccent.morae(it).size }
        // Several accents in one field: the first.
        return (listOf(html) + html.split(SEVERAL)).firstNotNullOfOrNull { part ->
            val count = morae(part)
            if (count == 0) {
                NUMBER.find(plain(part))?.value?.toInt()?.takeIf { it <= (expected ?: MAX_MORAE) }
            } else if (expected != null && count != expected) {
                null
            } else {
                val drop = DROPS.mapNotNull { mark -> part.indexOf(mark).takeIf { it >= 0 } }.minOrNull()
                when {
                    // The step stands in the tag after the kana it follows.
                    drop != null -> morae(part.substring(0, drop).let { if (part.startsWith("border", drop)) it.substringBeforeLast('<') else it }).takeIf { it > 0 }
                    FLAT.any(part::contains) -> 0
                    else -> null
                }
            }
        }
    }

    private fun morae(html: String): Int = PitchAccent.morae(plain(html).filter { it in 'ぁ'..'ゖ' || it in 'ァ'..'ヺ' || it == 'ー' }).size

    private val SEVERAL = Regex("・|、|<br\\s*/?>")
    private val NUMBER = Regex("\\d{1,2}")
    private val DROPS = listOf("border-right", "ꜜ", "＼", "↓")
    private val FLAT = listOf("border-top", "overline", "￣", "‾")
    private const val MAX_MORAE = 12

    fun hasJapanese(text: String) = text.any(::isJapanese)

    private fun besideJapanese(line: String, at: Int): Boolean {
        val before = (at - 1 downTo 0).firstOrNull { line[it] != OPEN && line[it] != CLOSE && line[it] != ' ' }?.let { line[it] }
        val after = (at + 1 until line.length).firstOrNull { line[it] != OPEN && line[it] != CLOSE && line[it] != ' ' }?.let { line[it] }
        return before == null || after == null || isJapanese(before) || isJapanese(after)
    }

    private fun isJapanese(c: Char) = c in 'ぁ'..'ヿ' || c in '一'..'鿿' || c in '々'..'〇' || c in "、。「」『』！？"

    private fun strip(html: String): String = entities(
        html.replace(HIDDEN, "")
            .replace(RUBY, "")
            .replace(Regex("\\r?\\n"), " ")
            .replace(LINE_BREAK, "\n")
            .replace(TAG, "")
            .replace(SOUND, "")
            .replace(CLOZE, "$1"),
    ).replace(SPACES, " ")

    private fun entities(text: String): String = if ('&' !in text) text else ENTITY.replace(text) { match ->
        val name = match.groupValues[1]
        val code = when {
            name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)
            name.startsWith("#") -> name.drop(1).toIntOrNull()
            else -> null
        }
        when {
            code != null && Character.isValidCodePoint(code) && code > 2 -> String(Character.toChars(code))
            else -> ENTITIES[name.lowercase()] ?: match.value
        }
    }
}
