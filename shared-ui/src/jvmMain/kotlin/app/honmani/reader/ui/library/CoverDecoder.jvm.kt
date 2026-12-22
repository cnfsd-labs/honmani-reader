package app.honmani.reader.ui.library

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import java.io.File
import kotlin.math.roundToInt
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode

actual fun decodeCover(file: File, target: Int): ImageBitmap? = runCatching {
    Image.makeFromEncoded(file.readBytes()).use { image ->
        val width = minOf(image.width, target)
        val height = (image.height.toDouble() * width / image.width).roundToInt().coerceAtLeast(1)
        val bitmap = Bitmap()
        bitmap.allocN32Pixels(width, height)
        val scaled = bitmap.peekPixels()?.let { image.scalePixels(it, FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), false) }
        if (scaled == true) bitmap.asComposeImageBitmap() else null
    }
}.getOrNull()
