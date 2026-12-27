package app.honmani.reader.data.ocr

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt
import kotlin.math.sqrt

actual object PlatformImages {
    actual fun decode(bytes: ByteArray, maxDimension: Int, maxPixels: Long): RgbImage? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        if (maxDimension > 0) {
            val longest = maxOf(bounds.outWidth, bounds.outHeight)
            while (longest / (sampleSize * 2) >= maxDimension) {
                sampleSize *= 2
            }
        }
        // Halving alone could cost a long screenshot half its sharpness: up to twice too many
        // pixels are scaled by the decoder to the size wanted.
        val pixels = bounds.outWidth.toDouble() * bounds.outHeight
        while (pixels / sampleSize / sampleSize > maxPixels * 2.0) sampleSize *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            if (pixels / sampleSize / sampleSize > maxPixels) {
                val longest = maxOf(bounds.outWidth, bounds.outHeight).toDouble()
                val target = longest * sqrt(maxPixels / pixels)
                inScaled = true
                inDensity = (longest / sampleSize).roundToInt()
                // One less, as the decoder rounds up.
                inTargetDensity = (if (maxDimension > 0) minOf(target, maxDimension.toDouble()) else target).toInt() - 1
            }
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val image = try {
            val w = raw.width
            val h = raw.height
            val pixels = IntArray(w * h)
            raw.getPixels(pixels, 0, w, 0, 0, w, h)
            for (i in pixels.indices) {
                pixels[i] = pixels[i] and 0xFFFFFF
            }
            RgbImage(w, h, pixels)
        } finally {
            raw.recycle()
        }
        return downscaleIfNeeded(image, maxDimension)
    }

    actual fun encodeJpeg(image: RgbImage, quality: Int): ByteArray =
        encode(image, Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100))

    actual fun encodePng(image: RgbImage): ByteArray =
        encode(image, Bitmap.CompressFormat.PNG, 100)

    private fun encode(image: RgbImage, format: Bitmap.CompressFormat, quality: Int): ByteArray {
        val pixels = IntArray(image.rgb.size) { i -> image.rgb[i] or 0xFF000000.toInt() }
        val bitmap = Bitmap.createBitmap(image.width, image.height, Bitmap.Config.ARGB_8888)
        return try {
            bitmap.setPixels(pixels, 0, image.width, 0, 0, image.width, image.height)
            val out = ByteArrayOutputStream()
            check(bitmap.compress(format, quality, out)) { "Bitmap.compress($format) failed" }
            out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    private fun downscaleIfNeeded(image: RgbImage, maxDimension: Int): RgbImage {
        if (maxDimension <= 0) return image
        val longest = maxOf(image.width, image.height)
        if (longest <= maxDimension) return image
        val scale = maxDimension.toFloat() / longest.toFloat()
        val targetW = (image.width * scale).roundToInt().coerceAtLeast(1)
        val targetH = (image.height * scale).roundToInt().coerceAtLeast(1)
        return image.resizeBilinear(targetW, targetH)
    }
}
