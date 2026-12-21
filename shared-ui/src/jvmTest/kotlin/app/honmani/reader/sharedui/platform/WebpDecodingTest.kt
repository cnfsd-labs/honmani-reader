/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader.sharedui.platform

import app.honmani.reader.data.ocr.PlatformImages
import org.jetbrains.skia.Color
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Mihon saves many chapters as WebP, which Java itself cannot read. */
class WebpDecodingTest {
    @Test
    fun webpPagesAreReadableForTextRecognitionOnTheDesktop() {
        val surface = Surface.makeRasterN32Premul(60, 40)
        surface.canvas.clear(Color.RED)
        val webp = surface.makeImageSnapshot().encodeToData(EncodedImageFormat.WEBP, 100)!!.bytes

        installSkiaImageDecoding()
        val image = PlatformImages.decode(webp, maxDimension = 4_000)
        assertNotNull(image)
        assertEquals(60 to 40, image!!.width to image.height)
        val pixel = image.rgb[0]
        assertTrue((pixel shr 16 and 0xFF) > 240 && (pixel and 0xFF) < 15)

        assertEquals(30, PlatformImages.decode(webp, maxDimension = 30)!!.width)
        assertNotNull(decodeImageBitmap(webp))
    }
}
