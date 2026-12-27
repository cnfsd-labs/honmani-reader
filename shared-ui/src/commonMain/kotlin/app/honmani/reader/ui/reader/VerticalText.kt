package app.honmani.reader.ui.reader

import app.honmani.reader.ui.library.CoverTitle

/** Sets a passage in vertical columns, for the quote picture ([QuoteDialog]); pure, so it can be tested. */
object VerticalText {
    /** One character of a column: [glyph] as it is set, [small] a small kana (it sits up and to the right). */
    data class Cell(val glyph: String, val small: Boolean)

    /** How a passage fills a page: [columns] from the first (rightmost) on, in characters of [size]. */
    data class Page(val size: Float, val columns: List<List<Cell>>)

    /**
     * [text] in columns of [perColumn] characters: a line break starts a new column, and closing
     * punctuation never starts one (it hangs below the column before, 追い込み).
     */
    fun columns(text: String, perColumn: Int): List<List<Cell>> {
        val length = perColumn.coerceAtLeast(1)
        val columns = mutableListOf<List<Cell>>()
        for (line in text.trim().split('\n')) {
            val cells = CoverTitle.glyphs(line.trim { it.isWhitespace() || it == '　' }).map { Cell(CoverTitle.verticalForm(it), it in SMALL) }
            if (cells.isEmpty()) continue
            var column = mutableListOf<Cell>()
            for (cell in cells) {
                if (column.size >= length && (cell.glyph !in HANGING || column.size > length)) {
                    columns += column
                    column = mutableListOf()
                }
                column += cell
            }
            if (column.isNotEmpty()) columns += column
        }
        return columns
    }

    /**
     * The largest of [sizes] (largest first) at which [text] fits into [width] by [height], a
     * column being [COLUMN_PITCH] characters wide; at the smallest one, what does not fit is left out ("︙").
     */
    fun fit(text: String, width: Float, height: Float, sizes: List<Float>): Page {
        var page = Page(sizes.first(), emptyList())
        for (size in sizes) {
            // One character of room for punctuation that hangs.
            val columns = columns(text, (height / size).toInt() - 1)
            page = Page(size, columns)
            if (columns.size * size * COLUMN_PITCH <= width) return page.copy(columns = balanced(text, columns))
        }
        val room = (width / (page.size * COLUMN_PITCH)).toInt().coerceAtLeast(1)
        val last = page.columns[room - 1]
        return page.copy(columns = page.columns.take(room - 1) + listOf(last.dropLast(1) + Cell("︙", small = false)))
    }

    /** A last column of a character or two looks forgotten: the columns get a little shorter then, as long as no new one starts. */
    private fun balanced(text: String, columns: List<List<Cell>>): List<List<Cell>> {
        if (columns.size < 2) return columns
        val longest = columns.maxOf { it.size }
        return generateSequence(longest) { it - 1 }.takeWhile { it >= longest * 2 / 3 }
            .map { columns(text, it) }
            .takeWhile { it.size <= columns.size }
            .firstOrNull { shorter -> shorter.last().count { it.glyph !in HANGING } > FORGOTTEN } ?: columns
    }

    const val COLUMN_PITCH = 1.7f

    private const val FORGOTTEN = 2

    private val SMALL = "ぁぃぅぇぉっゃゅょゎゕゖァィゥェォッャュョヮヵヶ".map { it.toString() }.toSet()

    /** Vertical forms of the punctuation that may not start a column. */
    private val HANGING = setOf("︑", "︒", "﹂", "﹄", "︶", "︕", "︖", "︼", "﹀", "︾")
}
