package app.honmani.reader.sharedui.manga

import androidx.compose.ui.graphics.ImageBitmap
import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.ocr.RgbImage
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Finds the panels of a page, in the order they are read, for reading panel by panel.
 *
 * The page is cut along its gutters: straight lines, slanted ones too, that are mostly paper (a speech bubble may lie
 * over them) with something drawn along both sides. Each part is cut again until there is no gutter left in it. A page
 * without gutters is one panel.
 */
internal object MangaPanels {
    /** The page is looked at in this size: a thin gutter is still three pixels wide. */
    private const val LONG_SIDE = 1000

    /** How much of a gutter is paper; the rest is what reaches over it. */
    private const val PAPER = 0.80

    /** Beside a gutter at most this much is paper, and less than [FRAME] a few pixels further, behind a caption's edge. */
    private const val BESIDE = 0.5
    private const val FRAME = 0.2
    private const val CLOSE = 3
    private const val FURTHER = 15

    private const val STEEPEST = 0.45
    private const val WIDEST_GUTTER = 0.08
    private const val SMALLEST_PANEL = 0.07
    private const val MAX_CUTS = 8

    /** A cut across is made before one down, unless that one is this much clearer: rows are read first. */
    private const val ROWS_FIRST = 0.5

    private const val WHITE = 215
    private const val BLACK = 40

    fun find(page: ImageBitmap, rightToLeft: Boolean): List<MangaBox> = find(page.width, page.height, rightToLeft) { rows, y, count ->
        page.readPixels(rows, 0, y, page.width, count)
    }

    fun find(page: RgbImage, rightToLeft: Boolean): List<MangaBox> = find(page.width, page.height, rightToLeft) { rows, y, count ->
        page.rgb.copyInto(rows, 0, y * page.width, (y + count) * page.width)
    }

    private fun find(pageWidth: Int, pageHeight: Int, rightToLeft: Boolean, read: (rows: IntArray, y: Int, count: Int) -> Unit): List<MangaBox> {
        val shrink = max(1, ceil(max(pageWidth, pageHeight) / LONG_SIDE.toDouble()).toInt())
        val width = pageWidth / shrink
        val height = pageHeight / shrink
        if (width < 100 || height < 100) return emptyList()
        val grey = IntArray(width * height)
        val rows = IntArray(pageWidth * shrink)
        for (y in 0 until height) {
            read(rows, y * shrink, shrink)
            for (x in 0 until width) {
                var sum = 0
                for (dy in 0 until shrink) for (dx in 0 until shrink) sum += brightness(rows[dy * pageWidth + x * shrink + dx])
                grey[y * width + x] = sum / (shrink * shrink)
            }
        }
        return find(grey, width, height, rightToLeft)
    }

    internal fun find(grey: IntArray, width: Int, height: Int, rightToLeft: Boolean): List<MangaBox> {
        val onWhite = Page(BooleanArray(grey.size) { grey[it] > WHITE }, width, height, rightToLeft).panels()
        val black = grey.count { it < BLACK }
        // Gutters are black in a flashback, or all through some books.
        val onBlack = if (black * 50 < grey.size) emptyList() else Page(BooleanArray(grey.size) { grey[it] < BLACK }, width, height, rightToLeft).panels()
        return if (onWhite.size >= onBlack.size) onWhite else onBlack
    }

    private fun brightness(color: Int) = ((color shr 16 and 0xFF) * 3 + (color shr 8 and 0xFF) * 6 + (color and 0xFF)) / 10

    private class Point(val x: Double, val y: Double)

    /** The line `across = at + slope * (along - middle)`; [level] ones run from left to right. */
    private class Cut(val level: Boolean, val at: Double, val slope: Double, val middle: Double, val clearness: Double) {
        /** Above 0 on the side of the smaller coordinates: above a level cut, left of the others. */
        fun side(p: Point) = if (level) at + slope * (p.x - middle) - p.y else at + slope * (p.y - middle) - p.x
    }

    private class Page(val paper: BooleanArray, val width: Int, val height: Int, val rightToLeft: Boolean) {
        private val long = max(width, height)
        private val found = mutableListOf<MangaBox>()

        fun panels(): List<MangaBox> {
            val w = width.toDouble()
            val h = height.toDouble()
            divide(listOf(Point(0.0, 0.0), Point(w, 0.0), Point(w, h), Point(0.0, h)), 0)
            return found
        }

        private fun divide(part: List<Point>, depth: Int) {
            val across = if (depth < MAX_CUTS) clearestCut(part, level = true) else null
            val down = if (depth < MAX_CUTS) clearestCut(part, level = false) else null
            val cut = if (across != null && down != null) {
                if (down.clearness > across.clearness + ROWS_FIRST) down else across
            } else {
                across ?: down
            }
            if (cut == null) {
                panelIn(part)?.let(found::add)
                return
            }
            val before = clip(part) { cut.side(it) }
            val after = clip(part) { -cut.side(it) }
            val order = if (cut.level || !rightToLeft) listOf(before, after) else listOf(after, before)
            order.forEach { if (it.size >= 3) divide(it, depth + 1) }
        }

        private fun isPaper(x: Double, y: Double) =
            paper[(y + 0.5).toInt().coerceIn(0, height - 1) * width + (x + 0.5).toInt().coerceIn(0, width - 1)]

        private fun clearestCut(part: List<Point>, level: Boolean): Cut? {
            val acrossMin = part.minOf { if (level) it.y else it.x }
            val acrossMax = part.maxOf { if (level) it.y else it.x }
            val alongMin = part.minOf { if (level) it.x else it.y }
            val alongMax = part.maxOf { if (level) it.x else it.y }
            val length = alongMax - alongMin
            val least = long * SMALLEST_PANEL
            if (acrossMax - acrossMin < 2 * least || length < least) return null
            // Short runs of paper on four lines across the part: a gutter is one on at least two of them.
            val places = PLACES.map { alongMin + length * it }
            val runs = places.map { runsOfPaper(it, level, ceil(acrossMin).toInt(), floor(acrossMax).toInt()) }
            val middle = (alongMin + alongMax) / 2
            val tried = HashSet<Long>()
            var best: Cut? = null
            for ((i, j) in PAIRS) for (first in runs[i]) for (second in runs[j]) for (share in WITHIN_RUN) {
                val from = first.first + (first.last - first.first) * share
                val to = second.first + (second.last - second.first) * share
                val slope = (to - from) / (places[j] - places[i])
                if (abs(slope) > STEEPEST) continue
                val at = from + slope * (middle - places[i])
                if (at - acrossMin < least || acrossMax - at < least) continue
                if (!tried.add(at.roundToInt() * 10_000L + (slope * length / 2).roundToInt())) continue
                val clear = paperAlong(part, level, at, slope, middle, giveUp = true)
                if (clear < PAPER) continue
                val before = beside(part, level, at, slope, middle, -1)
                if (before.paper >= BESIDE) continue
                val after = beside(part, level, at, slope, middle, 1)
                if (after.paper >= BESIDE) continue
                val clearness = clear + min(0.1, (before.distance + after.distance) * 0.007) - (before.paper + after.paper) / 2 - abs(slope) * 0.3
                if (best == null || clearness > best.clearness) best = Cut(level, at, slope, middle, clearness)
            }
            return best
        }

        private fun runsOfPaper(along: Double, level: Boolean, from: Int, to: Int): List<IntRange> = buildList {
            var start = -1
            for (p in from..to + 1) {
                val here = p <= to && if (level) isPaper(along, p.toDouble()) else isPaper(p.toDouble(), along)
                if (here && start < 0) start = p
                if (!here && start >= 0) {
                    if (p - start >= 2 && p - start <= long * WIDEST_GUTTER && start > from) add(start until p)
                    start = -1
                }
            }
        }

        /** How much of a line within the part is paper; -1 if it is hardly in it, 0 at once with [giveUp] when it can't be a gutter. */
        private fun paperAlong(part: List<Point>, level: Boolean, at: Double, slope: Double, middle: Double, giveUp: Boolean = false): Double {
            var low = Double.MAX_VALUE
            var high = -Double.MAX_VALUE
            for (i in part.indices) {
                val a = part[i]
                val b = part[(i + 1) % part.size]
                val sideA = if (level) a.y - at - slope * (a.x - middle) else a.x - at - slope * (a.y - middle)
                val sideB = if (level) b.y - at - slope * (b.x - middle) else b.x - at - slope * (b.y - middle)
                if (sideA * sideB > 0 || sideA == sideB) continue
                val t = sideA / (sideA - sideB)
                val along = if (level) a.x + (b.x - a.x) * t else a.y + (b.y - a.y) * t
                low = min(low, along)
                high = max(high, along)
            }
            if (high - low < 20) return -1.0
            val allowed = if (giveUp) ((high - low - 4) / 2 * (1 - PAPER)).toInt() + 1 else Int.MAX_VALUE
            var seen = 0
            var drawn = 0
            var along = low + 2
            while (along <= high - 2) {
                val across = at + slope * (along - middle)
                if (!(if (level) isPaper(along, across) else isPaper(across, along)) && ++drawn > allowed) return 0.0
                seen++
                along += 2
            }
            return (seen - drawn).toDouble() / seen
        }

        private class Side(val paper: Double, val distance: Int)

        /** What is drawn next to a gutter, towards [step]: a frame, or a picture without one. */
        private fun beside(part: List<Point>, level: Boolean, at: Double, slope: Double, middle: Double, step: Int): Side {
            var least = 1.0
            var end = 0
            for (k in 1 until (long * WIDEST_GUTTER).toInt()) {
                val here = paperAlong(part, level, at + step * k, slope, middle)
                if (here < 0) return Side(1.0, k)
                if (end == 0 && here < PAPER) end = k
                if (end == 0) continue
                if (k <= end + CLOSE || here < FRAME) least = min(least, here)
                if ((k > end + CLOSE && least < BESIDE) || k > end + FURTHER) break
            }
            return Side(least, if (end == 0) LONG_SIDE else end)
        }

        private fun clip(part: List<Point>, side: (Point) -> Double): List<Point> = buildList {
            for (i in part.indices) {
                val a = part[i]
                val b = part[(i + 1) % part.size]
                val sideA = side(a)
                val sideB = side(b)
                if (sideA >= 0) add(a)
                if (sideA * sideB < 0) {
                    val t = sideA / (sideA - sideB)
                    add(Point(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
                }
            }
        }

        /** The box around what is drawn in the part; null for a page number or an empty corner. */
        private fun panelIn(part: List<Point>): MangaBox? {
            var left = part.minOf { it.x }.toInt().coerceIn(0, width)
            var right = part.maxOf { it.x }.roundToInt().coerceIn(0, width)
            var top = part.minOf { it.y }.toInt().coerceIn(0, height)
            var bottom = part.maxOf { it.y }.roundToInt().coerceIn(0, height)
            fun drawn(x: Int, y: Int) = !paper[y * width + x] && isIn(part, x + 0.5, y + 0.5)
            fun rowIsEmpty(y: Int) = (left until right).count { drawn(it, y) } < max(3.0, (right - left) * 0.02)
            fun columnIsEmpty(x: Int) = (top until bottom).count { drawn(x, it) } < max(3.0, (bottom - top) * 0.02)
            while (top < bottom && rowIsEmpty(top)) top++
            while (bottom > top && rowIsEmpty(bottom - 1)) bottom--
            while (left < right && columnIsEmpty(left)) left++
            while (right > left && columnIsEmpty(right - 1)) right--
            val wide = right - left
            val high = bottom - top
            if (wide.toLong() * high < width.toLong() * height * 0.015 || min(wide, high) < long * 0.05) return null
            var seen = 0
            var ink = 0
            for (y in top until bottom step 3) for (x in left until right step 3) {
                seen++
                if (drawn(x, y)) ink++
            }
            if (ink < seen * 0.03) return null
            return MangaBox(left.toFloat() / width, top.toFloat() / height, wide.toFloat() / width, high.toFloat() / height)
        }

        private fun isIn(part: List<Point>, x: Double, y: Double): Boolean {
            var sign = 0
            for (i in part.indices) {
                val a = part[i]
                val b = part[(i + 1) % part.size]
                val turn = (b.x - a.x) * (y - a.y) - (b.y - a.y) * (x - a.x)
                if (abs(turn) < 1e-6) continue
                val here = if (turn > 0) 1 else -1
                if (sign != 0 && here != sign) return false
                sign = here
            }
            return true
        }
    }

    private val PLACES = listOf(0.06, 0.3, 0.62, 0.94)
    private val PAIRS = listOf(0 to 3, 0 to 2, 1 to 3, 1 to 2, 0 to 1, 2 to 3)
    private val WITHIN_RUN = listOf(0.5, 0.2, 0.8)
}
