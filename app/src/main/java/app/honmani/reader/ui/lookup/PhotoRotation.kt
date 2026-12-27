package app.honmani.reader.ui.lookup

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/** Cameras save a photo as the sensor saw it, with a note how to turn it, which Android's decoder ignores. */
internal object PhotoRotation {
    private const val MAX_PIXELS = 12_000_000L

    /** [picture] itself unless it is a photo to be turned: then a new one, the right way up. */
    fun upright(picture: ByteArray): ByteArray {
        val degrees = when (runCatching { ExifInterface(ByteArrayInputStream(picture)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0) }.getOrDefault(0)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> return picture
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(picture, 0, picture.size, options)
        var sample = 1
        while (options.outWidth.toLong() * options.outHeight / (sample * sample) > MAX_PIXELS) sample *= 2
        val photo = BitmapFactory.decodeByteArray(picture, 0, picture.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return picture
        val turned = Bitmap.createBitmap(photo, 0, 0, photo.width, photo.height, Matrix().apply { postRotate(degrees) }, true)
        photo.recycle()
        return ByteArrayOutputStream().also { turned.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray().also { turned.recycle() }
    }
}
