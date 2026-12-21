package app.honmani.reader.data.ocr

import kotlin.math.floor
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
        val out = IntArray(dstW * dstH)
        val scaleX = if (dstW > 1) (width - 1).toFloat() / (dstW - 1).toFloat() else 0f
        val scaleY = if (dstH > 1) (height - 1).toFloat() / (dstH - 1).toFloat() else 0f
        for (dy in 0 until dstH) {
            val sy = dy * scaleY
            val y0 = floor(sy).toInt().coerceIn(0, height - 1)
            val y1 = (y0 + 1).coerceAtMost(height - 1)
            val fy = sy - y0
            val oneMinusFy = 1f - fy
            val row0 = y0 * width
            val row1 = y1 * width
            val dstRow = dy * dstW
            for (dx in 0 until dstW) {
                val sx = dx * scaleX
                val x0 = floor(sx).toInt().coerceIn(0, width - 1)
                val x1 = (x0 + 1).coerceAtMost(width - 1)
                val fx = sx - x0
                val oneMinusFx = 1f - fx

                val c00 = rgb[row0 + x0]
                val c10 = rgb[row0 + x1]
                val c01 = rgb[row1 + x0]
                val c11 = rgb[row1 + x1]

                val w00 = oneMinusFx * oneMinusFy
                val w10 = fx * oneMinusFy
                val w01 = oneMinusFx * fy
                val w11 = fx * fy

                val r = (
                    ((c00 ushr 16) and 0xFF) * w00 +
                        ((c10 ushr 16) and 0xFF) * w10 +
                        ((c01 ushr 16) and 0xFF) * w01 +
                        ((c11 ushr 16) and 0xFF) * w11
                    ).roundToInt().coerceIn(0, 255)
                val g = (
                    ((c00 ushr 8) and 0xFF) * w00 +
                        ((c10 ushr 8) and 0xFF) * w10 +
                        ((c01 ushr 8) and 0xFF) * w01 +
                        ((c11 ushr 8) and 0xFF) * w11
                    ).roundToInt().coerceIn(0, 255)
                val b = (
                    (c00 and 0xFF) * w00 +
                        (c10 and 0xFF) * w10 +
                        (c01 and 0xFF) * w01 +
                        (c11 and 0xFF) * w11
                    ).roundToInt().coerceIn(0, 255)

                out[dstRow + dx] = (r shl 16) or (g shl 8) or b
            }
        }
        return RgbImage(dstW, dstH, out)
    }

    /** Converts to luminance grayscale (`0.299R + 0.587G + 0.114B`) replicated across R, G, and B. */
    fun toGrayscaleRgb(): RgbImage {
        val out = IntArray(rgb.size)
        for (i in rgb.indices) {
            val c = rgb[i]
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            val gray = (0.299f * r + 0.587f * g + 0.114f * b).roundToInt().coerceIn(0, 255)
            out[i] = (gray shl 16) or (gray shl 8) or gray
        }
        return RgbImage(width, height, out)
    }
}

/** Platform image decoding and encoding backed by BitmapFactory on Android and ImageIO on JVM. */
expect object PlatformImages {
    /** Decodes image bytes into an [RgbImage], optionally downscaling so the longest side <= [maxDimension]. */
    fun decode(bytes: ByteArray, maxDimension: Int = 0): RgbImage?

    fun encodeJpeg(image: RgbImage, quality: Int = 85): ByteArray

    fun encodePng(image: RgbImage): ByteArray
}
