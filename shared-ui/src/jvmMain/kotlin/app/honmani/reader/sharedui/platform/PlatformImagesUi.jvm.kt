package app.honmani.reader.sharedui.platform

import androidx.compose.ui.graphics.ImageBitmap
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
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    return runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()
}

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
