package app.honmani.reader.data.manga

import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/**
 * Normalized (`0f..1f`) bounding box relative to a manga page image's width and height.
 */
@Serializable
data class MangaBox(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    val right: Float get() = x + width
    val bottom: Float get() = y + height
    val isEmpty: Boolean get() = width <= 0f || height <= 0f

    /** Converts this normalized box to integer pixel coordinates clamped to [imageWidth] x [imageHeight]. */
    fun toPixelBox(imageWidth: Int, imageHeight: Int): MangaPixelBox {
        require(imageWidth > 0 && imageHeight > 0) { "Image dimensions must be positive: ${imageWidth}x$imageHeight" }
        val x1 = floor(x.coerceIn(0f, 1f) * imageWidth).toInt().coerceIn(0, imageWidth - 1)
        val y1 = floor(y.coerceIn(0f, 1f) * imageHeight).toInt().coerceIn(0, imageHeight - 1)
        val x2 = (right.coerceIn(0f, 1f) * imageWidth).roundToInt().coerceIn(x1 + 1, imageWidth)
        val y2 = (bottom.coerceIn(0f, 1f) * imageHeight).roundToInt().coerceIn(y1 + 1, imageHeight)
        return MangaPixelBox(x = x1, y = y1, width = x2 - x1, height = y2 - y1)
    }

    /**
     * Adjusts all four edges by [marginFraction] of this box's width/height (positive expands,
     * negative contracts) while clamping cleanly to `0f..1f`.
     */
    fun adjusted(marginFraction: Float): MangaBox {
        if (marginFraction == 0f) return this
        val dx = width * marginFraction
        val dy = height * marginFraction
        val nx1 = (x - dx).coerceIn(0f, 1f)
        val ny1 = (y - dy).coerceIn(0f, 1f)
        val nx2 = (right + dx).coerceIn(nx1, 1f)
        val ny2 = (bottom + dy).coerceIn(ny1, 1f)
        if (nx2 <= nx1 || ny2 <= ny1) return this
        return MangaBox(x = nx1, y = ny1, width = nx2 - nx1, height = ny2 - ny1)
    }

    companion object {
        /** Builds a normalized box clamped to `0f..1f` from pixel rectangle coordinates. */
        fun fromPixelRect(
            x1: Float,
            y1: Float,
            x2: Float,
            y2: Float,
            imageWidth: Int,
            imageHeight: Int,
        ): MangaBox {
            if (imageWidth <= 0 || imageHeight <= 0) return MangaBox(0f, 0f, 0f, 0f)
            val left = (minOf(x1, x2) / imageWidth.toFloat()).coerceIn(0f, 1f)
            val top = (minOf(y1, y2) / imageHeight.toFloat()).coerceIn(0f, 1f)
            val right = (maxOf(x1, x2) / imageWidth.toFloat()).coerceIn(left, 1f)
            val bottom = (maxOf(y1, y2) / imageHeight.toFloat()).coerceIn(top, 1f)
            return MangaBox(x = left, y = top, width = right - left, height = bottom - top)
        }
    }

    /** How far the point is from the box, in widths of the page, which is [tall] times as high as wide; 0 inside. */
    fun distanceTo(px: Float, py: Float, tall: Float = 1f): Float =
        hypot(maxOf(x - px, px - right, 0f), maxOf(y - py, py - bottom, 0f) * tall)
}

/** Integer pixel bounding box within a decoded manga page image. */
@Serializable
data class MangaPixelBox(
    val x: Int,
    val y: Int,
    val width: Int,
    val height: Int,
) {
    fun toNormalized(imageWidth: Int, imageHeight: Int): MangaBox =
        MangaBox.fromPixelRect(
            x1 = x.toFloat(),
            y1 = y.toFloat(),
            x2 = (x + width).toFloat(),
            y2 = (y + height).toFloat(),
            imageWidth = imageWidth,
            imageHeight = imageHeight,
        )
}

/** Engine or sidecar that produced OCR text for a manga page or speech bubble. */
@Serializable
enum class MangaOcrSource {
    MOKURO,
    LOCAL_MANGA_OCR,
    LOCAL_NDL_OCR,
    AI_VISION,
}

/** Page layout and navigation direction for the manga viewer. */
@Serializable
enum class MangaReadingMode {
    RTL_PAGED,
    LTR_PAGED,
    DOUBLE_SPREAD,
    CONTINUOUS_VERTICAL,
    VERTICAL_SNAP,
}

/** Reading completion state of a manga chapter. */
@Serializable
enum class MangaReadStatus {
    UNREAD,
    IN_PROGRESS,
    COMPLETED,
}

/** One detected text bubble on a manga page, with normalized bounds and recognized text. */
@Serializable
data class MangaBubble(
    val id: String,
    val box: MangaBox,
    val text: String,
    val lines: List<String> = emptyList(),
    val vertical: Boolean = true,
    val confidence: Float = 1f,
    val engine: MangaOcrSource = MangaOcrSource.LOCAL_MANGA_OCR,
    /**
     * Where each character of [text] is on the page: left, top, right and bottom in 1/[CHARACTER_SCALE] of its
     * width and height, four numbers for each. Empty if not known (an AI's text, pages read by an earlier version).
     */
    val characters: List<Int> = emptyList(),
) {
    private val hasCharacters: Boolean get() = text.isNotEmpty() && characters.size == 4 * text.length

    /** Whether the point is on the bubble's text; its characters can reach a little out of [box]. */
    fun contains(x: Float, y: Float): Boolean {
        if (x in box.x..box.right && y in box.y..box.bottom) return true
        return hasCharacters && text.indices.any { distance(it, x * CHARACTER_SCALE, y * CHARACTER_SCALE) == 0f }
    }

    /** The character of [text] nearest to the point of the page, or null if their places are not known. */
    fun characterAt(x: Float, y: Float): Int? =
        if (!hasCharacters) null else text.indices.minByOrNull { distance(it, x * CHARACTER_SCALE, y * CHARACTER_SCALE) }

    /** The boxes around the characters in [range]: one for each column (or row) they are in. */
    fun boxesOf(range: IntRange): List<MangaBox> {
        if (!hasCharacters) return emptyList()
        val runs = ArrayList<IntArray>()
        for (i in range) {
            if (i !in text.indices) continue
            val next = IntArray(4) { characters[4 * i + it] }
            val last = runs.lastOrNull()
            val sameLine = last != null &&
                if (vertical) next[0] < last[2] && next[2] > last[0] else next[1] < last[3] && next[3] > last[1]
            if (last != null && sameLine) {
                for (side in 0..1) last[side] = minOf(last[side], next[side])
                for (side in 2..3) last[side] = maxOf(last[side], next[side])
            } else {
                runs += next
            }
        }
        return runs.map { (left, top, right, bottom) ->
            MangaBox(
                left / CHARACTER_SCALE, top / CHARACTER_SCALE,
                (right - left) / CHARACTER_SCALE, (bottom - top) / CHARACTER_SCALE,
            )
        }
    }

    private fun distance(index: Int, x: Float, y: Float): Float {
        val at = 4 * index
        val dx = maxOf(characters[at] - x, x - characters[at + 2], 0f)
        val dy = maxOf(characters[at + 1] - y, y - characters[at + 3], 0f)
        return dx * dx + dy * dy
    }

    companion object {
        const val CHARACTER_SCALE = 10_000f

        /** [boxes], one for each character, as [characters]. */
        fun packCharacters(boxes: List<MangaBox>): List<Int> = boxes.flatMap { box ->
            listOf(box.x, box.y, box.right, box.bottom).map { (it.coerceIn(0f, 1f) * CHARACTER_SCALE).roundToInt() }
        }
    }
}

/**
 * The bubble at a point of the page (0 to 1): the smallest if several overlap there, else the nearest one at most [near]
 * (a share of the page's width) away. A finger is wider than the letters.
 */
fun MangaPageOcr.bubbleAt(x: Float, y: Float, near: Float = 0f): MangaBubble? {
    bubbles.filter { it.contains(x, y) }.minByOrNull { it.box.width * it.box.height }?.let { return it }
    if (near <= 0f) return null
    val tall = if (imageWidth > 0) imageHeight.toFloat() / imageWidth else 1f
    return bubbles.map { it to it.box.distanceTo(x, y, tall) }.filter { it.second <= near }.minByOrNull { it.second }?.first
}

/** All OCR bubbles for a single manga page. */
@Serializable
data class MangaPageOcr(
    val pageIndex: Int,
    val imageWidth: Int,
    val imageHeight: Int,
    val bubbles: List<MangaBubble>,
    val source: MangaOcrSource,
) {
    /**
     * Read by a version of the app that did not keep where the characters are: a tap could only mean a bubble's first
     * word. Worth reading again, but not over what an AI read since.
     */
    val isOutdated: Boolean
        get() = source == MangaOcrSource.LOCAL_MANGA_OCR && bubbles.isNotEmpty() &&
            bubbles.all { it.engine == MangaOcrSource.LOCAL_MANGA_OCR && it.characters.isEmpty() }
}
