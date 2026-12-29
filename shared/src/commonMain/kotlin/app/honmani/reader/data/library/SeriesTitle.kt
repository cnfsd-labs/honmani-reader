package app.honmani.reader.data.library

/** Which volumes belong to one series, told by their titles and authors alone. */
object SeriesTitle {
    /** A book's place in its series: [key] is the same for all its volumes; [volume] as the title writes it ("5", "下"), null when it has none. */
    data class Part(val key: String, val name: String, val number: Int, val volume: String?)

    /** A book to sort into series; [id] is any number of its own. */
    data class Title(val id: Long, val title: String, val author: String?)

    private class Reading(val name: String, val number: Int, val volume: String)

    /**
     * The series of each book that shares one with another. A number at the end of a title proves little ("ナンバー23"): only two
     * books of one author whose titles differ in the number alone make a series. A first volume without a number ("薬屋のひとりごと")
     * joins the numbered ones.
     */
    fun seriesOf(books: List<Title>): Map<Long, Part> {
        val readings = books.associate { it.id to readings(it.title) }
        val numbers = HashMap<String, MutableSet<Int>>()
        for (book in books) for (reading in readings.getValue(book.id)) numbers.getOrPut(key(reading.name, book.author)) { HashSet() } += reading.number
        // A title that is a numbered one without its number is volume 1; with a volume 1 already there it is something else.
        val firsts = books.filter { book -> numbers[key(book.title, book.author)]?.let { 1 !in it } == true }
        for (book in firsts) numbers.getValue(key(book.title, book.author)) += 1
        val found = LinkedHashMap<Long, Part>()
        for (book in books) {
            val best = readings.getValue(book.id).maxByOrNull { numbers.getValue(key(it.name, book.author)).size } ?: continue
            val key = key(best.name, book.author)
            if (numbers.getValue(key).size >= 2) found[book.id] = Part(key, best.name, best.number, best.volume)
        }
        for (book in firsts) found[book.id] = Part(key(book.title, book.author), book.title.trim(), 1, null)
        val sizes = found.values.groupingBy { it.key }.eachCount()
        return found.filterValues { sizes.getValue(it.key) >= 2 }
    }

    /** Every way to read [title] as a series and a volume number. */
    private fun readings(title: String): List<Reading> {
        val text = title.trim()
        val plain = fold(text)
        val body = LABELS.find(plain)?.takeIf { it.range.first > 0 }?.range?.first ?: plain.length
        return listOfNotNull(
            BRACKETED.find(plain)?.let { reading(text, it) },
            AT_END.find(plain.substring(0, body))?.let { reading(text, it) },
            BEFORE_SUBTITLE.find(plain)?.let { reading(text, it) },
        ).distinctBy { it.name to it.number }
    }

    private fun reading(title: String, match: MatchResult): Reading? {
        val name = title.substring(0, match.groups[1]!!.value.length).trim().trimEnd('・', '-', '–', '—', ':', '：', ',', '、', '，', '　', ' ')
        val written = match.groupValues[2]
        if (name.none { it.isLetter() }) return null
        val number = numberOf(written) ?: return null
        return Reading(name, number, written.removeSuffix("巻"))
    }

    private fun numberOf(written: String): Int? = written.toIntOrNull()?.takeIf { it > 0 }
        ?: PARTS[written.removeSuffix("巻").removeSuffix("編").removeSuffix("篇")]
        ?: roman(written)
        ?: kanji(written)

    private fun roman(written: String): Int? {
        if (written.isEmpty() || written.any { it !in ROMAN }) return null
        var sum = 0
        written.forEachIndexed { i, c ->
            val value = ROMAN.getValue(c)
            sum += if (i + 1 < written.length && ROMAN.getValue(written[i + 1]) > value) -value else value
        }
        return sum
    }

    private fun kanji(written: String): Int? {
        if (written.isEmpty() || written.any { it !in KANJI }) return null
        val ten = written.indexOf('十')
        if (ten < 0) return KANJI.indexOf(written.singleOrNull() ?: return null) + 1
        if (ten > 1 || written.length - ten > 2) return null
        val tens = if (ten == 0) 1 else KANJI.indexOf(written[0]) + 1
        return tens * 10 + (written.getOrNull(ten + 1)?.let { KANJI.indexOf(it) + 1 } ?: 0)
    }

    private fun key(name: String, author: String?): String = squeeze(name) + "\n" + squeeze(author.orEmpty())

    private fun squeeze(text: String): String = fold(text).lowercase().filter { it.isLetterOrDigit() || it == 'ー' }

    /** Wide digits, letters and Roman numerals as plain ones, letter for letter, so places in it are places in the title. */
    private fun fold(text: String): String = buildString {
        for (c in text) append(
            when (c) {
                in '\uFF01'..'\uFF5E' -> c - 0xFEE0
                '\u3000' -> ' '
                else -> c
            },
        )
    }

    private const val KANJI = "一二三四五六七八九十"
    private val ROMAN = mapOf('I' to 1, 'V' to 5, 'X' to 10) + "ⅠⅡⅢⅣⅤⅥⅦⅧⅨⅩ".mapIndexed { i, c -> c to i + 1 }
    private val PARTS = mapOf("上" to 1, "中" to 2, "下" to 3, "前" to 1, "後" to 3)
    private const val NUMBER = "[0-9]{1,3}|[一二三四五六七八九十]{1,3}|[ⅠⅡⅢⅣⅤⅥⅦⅧⅨⅩ]|[IVX]{1,5}|[上中下]巻?|[前中後][編篇]"

    /** "(MFブックス)", "【電子版】" at the end say nothing about the volume. */
    private val LABELS = Regex("""(?:\s*[(\[［【〔][^()\[\]［］【】〔〕]*[)\]］】〕])+\s*$""")
    private val AT_END = Regex("""^(.+?)\s*(?:第|[Vv][Oo][Ll]\.?|#)?\s*($NUMBER)\s*巻?\s*$""")
    private val BRACKETED = Regex("""^(.+?)\s*[(\[［【〔〈<]\s*第?\s*($NUMBER)\s*巻?\s*[)\]］】〕〉>]""")

    /** "ソードアート・オンライン1 アインクラッド": digits only, as a subtitle can begin with any other. */
    private val BEFORE_SUBTITLE = Regex("""^(.+?)\s*(?:第|[Vv][Oo][Ll]\.?|#)?\s*([0-9]{1,3})\s*巻?(?:[\s:]+|(?=[〈<「『【(\[]))\S.*$""")
}
