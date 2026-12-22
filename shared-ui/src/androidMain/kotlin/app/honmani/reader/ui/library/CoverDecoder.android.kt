package app.honmani.reader.ui.library

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

actual fun decodeCover(file: File, target: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val sample = CoverCache.sampleSize(bounds.outWidth, target)
    val sampled = bounds.outWidth / sample
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        if (sampled > target) {
            // The decoder scales by target / density: the rest of the way, in the same pass.
            inScaled = true
            inDensity = sampled
            inTargetDensity = target
        }
    }
    return BitmapFactory.decodeFile(file.path, options)?.apply {
        // Pixels, not a density: the decoder set the scaling's target density.
        density = Bitmap.DENSITY_NONE
        // Starts the upload to the GPU now, not on the frame that first draws it.
        prepareToDraw()
    }?.asImageBitmap()
}
