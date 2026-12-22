package app.honmani.reader.sharedui.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream

actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth.toLong() * bounds.outHeight / (sample * sample) > MAX_PIXELS) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
    return bitmap.asImageBitmap()
}

actual fun decodeThumbnail(bytes: ByteArray, maxSide: Int): ImageBitmap? =
    decodeSampled(bytes) { side, sample -> side / (sample * 2) >= maxSide }

actual fun decodePictureWithin(bytes: ByteArray, maxSide: Int): ImageBitmap? =
    decodeSampled(bytes) { side, sample -> side / sample > maxSide }

/** Decoded at half the size as often as [halve] says so for its longer side and how much smaller it is already. */
private fun decodeSampled(bytes: ByteArray, halve: (side: Int, sample: Int) -> Boolean): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (halve(maxOf(bounds.outWidth, bounds.outHeight), sample)) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
}

/** 64 MB in memory. Android refuses to draw a bitmap over 100 MB, and a few such scans fill the RAM. */
private const val MAX_PIXELS = 16_000_000L

actual fun ImageBitmap.toPng(): ByteArray =
    ByteArrayOutputStream().also { asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
