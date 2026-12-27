package app.honmani.reader.data.ocr

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Row-major packed `0x00RRGGBB` image buffer shared by the PDF and manga OCR pipelines.
 */
class RgbImage(
    val width: Int,
    val height: Int,
    val rgb: IntArray,
) {
    init {
        require(width > 0 && height > 0) { "Image dimensions must be positive: ${width}x$height" }
        require(rgb.size == width * height) {
            "Expected ${width * height} pixels for ${width}x$height, got ${rgb.size}"
        }
    }

    /** Returns a copy of the requested rectangle, clamped safely to image bounds (at least 1x1). */
    fun crop(x: Int, y: Int, w: Int, h: Int): RgbImage {
        val left = x.coerceIn(0, width - 1)
        val top = y.coerceIn(0, height - 1)
        val right = (left + w.coerceAtLeast(1)).coerceIn(left + 1, width)
        val bottom = (top + h.coerceAtLeast(1)).coerceIn(top + 1, height)
        val outW = right - left
        val outH = bottom - top
        val out = IntArray(outW * outH)
        for (row in 0 until outH) {
            rgb.copyInto(
                destination = out,
                destinationOffset = row * outW,
                startIndex = (top + row) * width + left,
                endIndex = (top + row) * width + left + outW,
            )
        }
        return RgbImage(outW, outH, out)
    }

    /** Rotates the image 90 degrees counter-clockwise (vertical Japanese text line -> horizontal). */
    fun rotate90Ccw(): RgbImage {
        val outW = height
        val outH = width
        val out = IntArray(outW * outH)
        for (y in 0 until height) {
            val rowOffset = y * width
            for (x in 0 until width) {
                val dstX = y
                val dstY = width - 1 - x
                out[dstY * outW + dstX] = rgb[rowOffset + x] and 0xFFFFFF
            }
        }
        return RgbImage(outW, outH, out)
    }

    /** Bilinear resize to [targetWidth] x [targetHeight]. */
    fun resizeBilinear(targetWidth: Int, targetHeight: Int): RgbImage {
        val dstW = targetWidth.coerceAtLeast(1)
        val dstH = targetHeight.coerceAtLeast(1)
        if (dstW == width && dstH == height) {
            return RgbImage(width, height, rgb.copyOf())
        }
        return resizeBilinear(dstW, dstH, width, height)
    }

    /**
     * Bilinear resize of a [canvasWidth] x [canvasHeight] canvas, black but for this picture in its top left corner.
     *
     * In whole numbers and without calls in the inner loop: a page has millions of pixels, and Android first runs this
     * code uncompiled, where every call counts (a page took over a second).
     */
    internal fun resizeBilinear(dstW: Int, dstH: Int, canvasWidth: Int, canvasHeight: Int): RgbImage {
        val out = IntArray(dstW * dstH)
        val left = IntArray(dstW)
        val rightShare = IntArray(dstW)
        fillSteps(left, rightShare, canvasWidth)
        val top = IntArray(dstH)
        val bottomShare = IntArray(dstH)
        fillSteps(top, bottomShare, canvasHeight)
        val lastX = canvasWidth - 1
        val lastY = canvasHeight - 1
        for (dy in 0 until dstH) {
            val y0 = top[dy]
            if (y0 >= height) break
            val y1 = if (y0 < lastY) y0 + 1 else y0
            val row0 = y0 * width
            val row1 = y1 * width
            val below = y1 < height
            val fy = bottomShare[dy]
            val gy = ONE - fy
            val dstRow = dy * dstW
            for (dx in 0 until dstW) {
                val x0 = left[dx]
                if (x0 >= width) break
                val x1 = if (x0 < lastX) x0 + 1 else x0
                val beside = x1 < width
                val c00 = rgb[row0 + x0]
                val c10 = if (beside) rgb[row0 + x1] else 0
                val c01 = if (below) rgb[row1 + x0] else 0
                val c11 = if (beside && below) rgb[row1 + x1] else 0
                val fx = rightShare[dx]
                val gx = ONE - fx
                val w00 = gx * gy
                val w10 = fx * gy
                val w01 = gx * fy
                val w11 = fx * fy
                val r = ((c00 ushr 16) and 0xFF) * w00 + ((c10 ushr 16) and 0xFF) * w10 +
                    ((c01 ushr 16) and 0xFF) * w01 + ((c11 ushr 16) and 0xFF) * w11 + HALF
                val g = ((c00 ushr 8) and 0xFF) * w00 + ((c10 ushr 8) and 0xFF) * w10 +
                    ((c01 ushr 8) and 0xFF) * w01 + ((c11 ushr 8) and 0xFF) * w11 + HALF
                val b = (c00 and 0xFF) * w00 + (c10 and 0xFF) * w10 + (c01 and 0xFF) * w01 + (c11 and 0xFF) * w11 + HALF
                out[dstRow + dx] = ((r ushr SHIFT) shl 16) or ((g ushr SHIFT) shl 8) or (b ushr SHIFT)
            }
        }
        return RgbImage(dstW, dstH, out)
    }

    /** For each target pixel the source pixel before it, and the share of the one after it (of [ONE]). */
    private fun fillSteps(before: IntArray, share: IntArray, source: Int) {
        val scale = if (before.size > 1) (source - 1).toDouble() / (before.size - 1) else 0.0
        for (i in before.indices) {
            val at = i * scale
            before[i] = at.toInt().coerceIn(0, source - 1)
            share[i] = ((at - before[i]) * ONE).roundToInt()
        }
    }

    /**
     * Bicubic resize that averages when it makes the picture smaller, as Pillow's `Image.BICUBIC` does: models trained
     * on such pictures read small characters worse from a plain resize.
     */
    fun resizeBicubic(targetWidth: Int, targetHeight: Int): RgbImage {
        val dstW = targetWidth.coerceAtLeast(1)
        val dstH = targetHeight.coerceAtLeast(1)
        val across = if (dstW == width) this else resampleRows(dstW)
        return if (dstH == height) across else across.transposed().resampleRows(dstH).transposed()
    }

    private fun transposed(): RgbImage {
        val out = IntArray(rgb.size)
        for (y in 0 until height) for (x in 0 until width) out[x * height + y] = rgb[y * width + x]
        return RgbImage(height, width, out)
    }

    /** Every row brought to [dstW] pixels. */
    private fun resampleRows(dstW: Int): RgbImage {
        val scale = width.toDouble() / dstW
        val stretch = maxOf(scale, 1.0)
        val reach = 2.0 * stretch
        val out = IntArray(dstW * height)
        for (dx in 0 until dstW) {
            val centre = (dx + 0.5) * scale
            val from = (centre - reach + 0.5).toInt().coerceAtLeast(0)
            val until = (centre + reach + 0.5).toInt().coerceAtMost(width)
            val weights = DoubleArray(until - from) { cubic((from + it + 0.5 - centre) / stretch) }
            val sum = weights.sum()
            for (y in 0 until height) {
                var r = 0.0
                var g = 0.0
                var b = 0.0
                for (i in weights.indices) {
                    val pixel = rgb[y * width + from + i]
                    r += ((pixel ushr 16) and 0xFF) * weights[i]
                    g += ((pixel ushr 8) and 0xFF) * weights[i]
                    b += (pixel and 0xFF) * weights[i]
                }
                out[y * dstW + dx] = (channel(r / sum) shl 16) or (channel(g / sum) shl 8) or channel(b / sum)
            }
        }
        return RgbImage(dstW, height, out)
    }

    private fun channel(value: Double): Int = value.roundToInt().coerceIn(0, 255)

    private fun cubic(distance: Double): Double {
        val x = abs(distance)
        return when {
            x < 1.0 -> (1.5 * x - 2.5) * x * x + 1.0
            x < 2.0 -> ((-0.5 * x + 2.5) * x - 4.0) * x + 2.0
            else -> 0.0
        }
    }

    private companion object {
        /** A share of 1 in whole numbers; two of them multiplied and 255 still fit into an Int. */
        const val ONE = 1 shl 11
        const val SHIFT = 22
        const val HALF = 1 shl 21
    }
}

/** Platform image decoding and encoding backed by BitmapFactory on Android and ImageIO on JVM. */
expect object PlatformImages {
    /**
     * Decodes image bytes into an [RgbImage], optionally downscaling so the longest side <= [maxDimension];
     * on Android decoded smaller at once while it has more than [maxPixels] (a phone gives an app little memory).
     */
    fun decode(bytes: ByteArray, maxDimension: Int = 0, maxPixels: Long = Long.MAX_VALUE): RgbImage?

    fun encodeJpeg(image: RgbImage, quality: Int = 85): ByteArray

    fun encodePng(image: RgbImage): ByteArray
}
