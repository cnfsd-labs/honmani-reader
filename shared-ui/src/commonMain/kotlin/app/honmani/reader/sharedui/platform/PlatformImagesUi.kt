package app.honmani.reader.sharedui.platform

import androidx.compose.ui.graphics.ImageBitmap

/** Decodes encoded JPEG/PNG/WebP bytes into a Compose [ImageBitmap], or null if invalid. */
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?

/** As [decodeImageBitmap], decoded smaller (in steps of two) while its longer side stays [maxSide] or more. */
expect fun decodeThumbnail(bytes: ByteArray, maxSide: Int): ImageBitmap?

/** As [decodeImageBitmap], but no side longer than [maxSide]. */
expect fun decodePictureWithin(bytes: ByteArray, maxSide: Int): ImageBitmap?

/** [this] as a PNG file. */
expect fun ImageBitmap.toPng(): ByteArray
