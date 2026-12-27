package app.honmani.reader.data.ocr

/**
 * Numbers set upright in vertical text (縦中横: 25 in the room of one character). The model for lines
 * sees a column turned on its side and reads such a number as some kanji or leaves it out: 2 in 10 were
 * right. Found by their shape and read on their own, upright, nearly all are.
 */
object UprightNumbers {
    /** The rows of [column] a number stands in, and how many separate digits it shows (narrow ones may touch). */
    data class Place(val rows: IntRange, val digits: Int)

    /** A line of vertical text: how large its characters are, where numbers may stand, and which rows have ink. */
    class Column(val size: Int, val places: List<Place>, private val rowHasInk: BooleanArray) {
        /** The first to the last of [rows] with ink; null if there is no more than a speck. */
        fun inked(rows: IntRange): IntRange? {
            val with = rows.filter { rowHasInk[it] }
            return if (with.size < maxOf(2f, size * 0.04f)) null else with.first()..with.last()
        }
    }

    /**
     * How much room each character of [text] takes along a vertical line: a number of two or three digits stands in
     * that of one character, other Latin letters and longer numbers lie on their side.
     */
    fun shares(text: String): FloatArray {
        val shares = FloatArray(text.length) { if (text[it].code < 0x100) 0.5f else 1f }
        for (number in NUMBER.findAll(text)) if (number.value.length <= 3) shares.fill(1f / number.value.length, number.range.first, number.range.last + 1)
        return shares
    }

    private val NUMBER = Regex("[0-9]+")

    /** Where [column], one line of vertical text, may hold upright numbers. */
    fun find(column: RgbImage): Column {
        val ink = inkOf(column)
        val width = column.width
        val columns = (0 until width).filter { x -> (0 until column.height).any { y -> ink[y * width + x] } }
        if (columns.isEmpty()) return Column(width, emptyList(), BooleanArray(column.height))
        val left = columns.first()
        val size = columns.last() - left + 1
        val rowHasInk = BooleanArray(column.height) { y -> (0 until width).any { x -> ink[y * width + x] } }
        val places = runs(rowHasInk).mapNotNull { rows ->
            digits(ink, width, rows, left, size).takeIf { it > 0 }?.let { Place(rows, it) }
        }
        return Column(size, places, rowHasInk)
    }

    /**
     * How many digits stand side by side in [rows], 0 if it isn't a number: 2 to 4 pieces next to each other, each in
     * one piece from the top of the row to its bottom, none wider than half a character, together in the middle.
     */
    private fun digits(ink: BooleanArray, width: Int, rows: IntRange, left: Int, size: Int): Int {
        val height = rows.count()
        if (height < size * 0.55f || height > size * 0.95f) return 0
        val pieces = runs(BooleanArray(width) { x -> rows.any { y -> ink[y * width + x] } })
        if (pieces.size !in 2..4) return 0
        val from = pieces.first().first
        val to = pieces.last().last + 1
        if (to - from < size * 0.5f || kotlin.math.abs((from + to) / 2f - (left + size / 2f)) > size * 0.12f) return 0
        for (piece in pieces) {
            if (piece.count() > size * 0.54f) return 0
            val inked = rows.filter { y -> piece.any { x -> ink[y * width + x] } }
            val top = inked.first() - rows.first
            val bottom = inked.last() - rows.first
            // A gap inside, as in the right part of に.
            if (inked.size < bottom - top + 1) return 0
            if (top > height * 0.09f + 1 || bottom < height * 0.91f - 2) return 0
        }
        return pieces.size
    }

    /** Dark letters on light ground or the reverse, split where the two differ most (Otsu's method). */
    private fun inkOf(image: RgbImage): BooleanArray {
        val light = IntArray(image.rgb.size) { i ->
            val color = image.rgb[i]
            ((color shr 16 and 0xFF) * 299 + (color shr 8 and 0xFF) * 587 + (color and 0xFF) * 114) / 1000
        }
        val counts = IntArray(256)
        for (value in light) counts[value]++
        var total = 0L
        for (value in 0..255) total += value.toLong() * counts[value]
        var below = 0
        var sum = 0L
        var best = -1.0
        var threshold = 0
        for (value in 0..254) {
            below += counts[value]
            sum += value.toLong() * counts[value]
            val above = light.size - below
            if (below == 0 || above == 0) continue
            val difference = sum.toDouble() / below - (total - sum).toDouble() / above
            val split = below.toDouble() * above * difference * difference
            if (split > best) {
                best = split
                threshold = value
            }
        }
        val dark = light.count { it <= threshold }
        val lightOnDark = dark * 2 > light.size
        return BooleanArray(light.size) { (light[it] <= threshold) != lightOnDark }
    }

    private fun runs(set: BooleanArray): List<IntRange> {
        val found = ArrayList<IntRange>()
        var start = -1
        for (i in 0..set.size) {
            val on = i < set.size && set[i]
            if (on && start < 0) start = i
            if (!on && start >= 0) {
                found += start until i
                start = -1
            }
        }
        return found
    }
}
