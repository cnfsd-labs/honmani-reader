package app.honmani.reader.data.manga

import kotlin.math.floor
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
)

/** All OCR bubbles for a single manga page. */
@Serializable
data class MangaPageOcr(
    val pageIndex: Int,
    val imageWidth: Int,
    val imageHeight: Int,
    val bubbles: List<MangaBubble>,
    val source: MangaOcrSource,
)
