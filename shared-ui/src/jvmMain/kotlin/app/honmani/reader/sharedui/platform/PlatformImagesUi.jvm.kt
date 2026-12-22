package app.honmani.reader.sharedui.platform

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.honmani.reader.data.ocr.PlatformImages
import app.honmani.reader.data.ocr.RgbImage
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.MipmapMode

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
}

actual fun decodeThumbnail(bytes: ByteArray, maxSide: Int): ImageBitmap? =
    decodeSampled(bytes) { side, sample -> side / (sample * 2) >= maxSide }

actual fun decodePictureWithin(bytes: ByteArray, maxSide: Int): ImageBitmap? =
    decodeSampled(bytes) { side, sample -> side / sample > maxSide }

/** Decoded at half the size as often as [halve] says so for its longer side and how much smaller it is already. */
private fun decodeSampled(bytes: ByteArray, halve: (side: Int, sample: Int) -> Boolean): ImageBitmap? = runCatching {
    Image.makeFromEncoded(bytes).use { image ->
        var sample = 1
        while (halve(maxOf(image.width, image.height), sample)) sample *= 2
        val bitmap = Bitmap()
        bitmap.allocN32Pixels((image.width / sample).coerceAtLeast(1), (image.height / sample).coerceAtLeast(1))
        val scaled = bitmap.peekPixels()?.let { image.scalePixels(it, FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), false) }
        if (scaled == true) bitmap.asComposeImageBitmap() else null
    }
}.getOrNull()

actual fun ImageBitmap.toPng(): ByteArray =
    Image.makeFromBitmap(asSkiaBitmap()).use { image ->
        checkNotNull(image.encodeToData(EncodedImageFormat.PNG)) { "PNG encoding failed" }.use { it.bytes }
    }

/** Lets the shared module (manga OCR, covers) read WebP too; see [PlatformImages.fallbackDecoder]. */
fun installSkiaImageDecoding() {
    PlatformImages.fallbackDecoder = ::decodeWithSkia
}

private fun decodeWithSkia(bytes: ByteArray): RgbImage? = runCatching {
    Image.makeFromEncoded(bytes).use { image ->
        Bitmap().use { bitmap ->
            bitmap.allocPixels(ImageInfo(image.width, image.height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE))
            Canvas(bitmap).use { canvas ->
                canvas.clear(Color.WHITE)
                canvas.drawImage(image, 0f, 0f)
            }
            val raw = bitmap.readPixels() ?: return null
            val rgb = IntArray(image.width * image.height) { i ->
                (raw[i * 4 + 2].toInt() and 0xFF shl 16) or
                    (raw[i * 4 + 1].toInt() and 0xFF shl 8) or
                    (raw[i * 4].toInt() and 0xFF)
            }
            RgbImage(image.width, image.height, rgb)
        }
    }
}.getOrNull()
