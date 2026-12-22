package app.honmani.reader.sharedui.platform

import androidx.compose.ui.graphics.ImageBitmap

/** Decodes encoded JPEG/PNG/WebP bytes into a Compose [ImageBitmap], or null if invalid. */
expect fun decodeImageBitmap(bytes: ByteArray): ImageBitmap?

/** [this] as a PNG file. */
expect fun ImageBitmap.toPng(): ByteArray
