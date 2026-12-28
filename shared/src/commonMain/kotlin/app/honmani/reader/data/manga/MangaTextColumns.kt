package app.honmani.reader.data.manga

import kotlin.math.abs

/**
 * What the places of the characters tell about the text of one found area, in pixels of the page: the finder now and
 * then takes two bubbles standing close together for one, and the reader loses a digit of the small numbers standing
 * upright in a column.
 */
internal class MangaTextColumns(val text: String, val places: List<Place>) {
    /** A character's place in pixels. */
    data class Place(val left: Float, val top: Float, val right: Float, val bottom: Float) {
        val middle: Float get() = (left + right) / 2
    }

    private class Column(var middle: Float, var top: Float, var count: Int, val first: Int)

    private val known = text.isNotEmpty() && text.length == places.size

    /** The usual width of a character. */
    val size: Float = if (known) places.map { it.right - it.left }.sorted()[places.size / 2] else 0f

    /** Whether the text runs downwards: most characters stand below the one before. Null for too few to tell. */
    val vertical: Boolean? = if (!known || places.size < 2) null else {
        val steps = places.zipWithNext()
        val down = steps.count { (a, b) -> abs(b.top - a.top) > abs(b.left - a.left) }
        if (2 * down == steps.size) null else 2 * down > steps.size
    }

    /**
     * The parts of the text that stand in bubbles of their own. The columns of one bubble begin at the same height
     * and are evenly close together; a column beginning elsewhere or far away belongs to the next one. Checked on 39
     * pages: within a bubble at most 0.5 and 2.6 characters, between two at least 1.1 and 4.8 at once.
     */
    fun bubbles(): List<IntRange> {
        if (vertical != true || size <= 0f) return listOf(text.indices)
        val columns = ArrayList<Column>()
        for ((i, place) in places.withIndex()) {
            val last = columns.lastOrNull()
            when {
                last == null || last.middle - place.middle >= COLUMN * size -> columns += Column(place.middle, place.top, 1, i)
                // Back to the right: signs and noises all over the place, not columns.
                place.middle - last.middle > COLUMN * size -> return listOf(text.indices)
                else -> {
                    last.count++
                    last.middle += (place.middle - last.middle) / last.count
                    last.top = minOf(last.top, place.top)
                }
            }
        }
        val starts = listOf(0) + columns.zipWithNext().filter { (a, b) ->
            abs(b.top - a.top) > OTHER_HEIGHT * size || a.middle - b.middle > FAR * size
        }.map { (_, b) -> b.first }
        return starts.mapIndexed { i, start -> start until (starts.getOrNull(i + 1) ?: text.length) }
    }

    /** The digits standing side by side within a column. */
    fun numbers(): List<IntRange> {
        if (vertical != true || size <= 0f) return emptyList()
        val found = ArrayList<IntRange>()
        var i = 0
        while (i < text.length) {
            var end = i
            if (text[i].isDigit()) {
                while (end + 1 < text.length && text[end + 1].isDigit() && abs(places[end + 1].top - places[i].top) < size / 2) end++
                if (end > i) found += i..end
            }
            i = end + 1
        }
        return found
    }

    /**
     * The same text after each number was read once more by itself, from a larger picture: taken if that has more
     * digits. (On 39 pages this set every number in upright text right and none wrong.)
     */
    fun withNumbers(read: (Place) -> String): MangaTextColumns {
        val better = numbers().mapNotNull { range ->
            val place = around(range)
            val side = maxOf(LOOK_ASIDE * size, (place.right - place.left) / 2)
            val again = read(Place(place.middle - side, place.top - LOOK_BEYOND * size, place.middle + side, place.bottom + LOOK_BEYOND * size))
            if (again.length > range.count() && again.all { it.isDigit() }) range to again else null
        }
        if (better.isEmpty()) return this
        val newText = StringBuilder(text)
        val newPlaces = places.toMutableList()
        for ((range, digits) in better.asReversed()) {
            newText.replace(range.first, range.last + 1, digits)
            val place = around(range)
            val width = (place.right - place.left) / digits.length
            repeat(range.count()) { newPlaces.removeAt(range.first) }
            newPlaces.addAll(range.first, digits.indices.map { place.copy(left = place.left + it * width, right = place.left + (it + 1) * width) })
        }
        return MangaTextColumns(newText.toString(), newPlaces)
    }

    /** The place around the characters in [range]. */
    fun around(range: IntRange): Place = places.subList(range.first, range.last + 1).let { part ->
        Place(part.minOf { it.left }, part.minOf { it.top }, part.maxOf { it.right }, part.maxOf { it.bottom })
    }

    private companion object {
        const val COLUMN = 0.9f
        const val OTHER_HEIGHT = 1.2f
        const val FAR = 3.2f
        const val LOOK_ASIDE = 0.95f
        const val LOOK_BEYOND = 0.3f
    }
}
