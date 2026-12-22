package app.honmani.reader.data.ocr

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RgbImageTest {
    /** The manga model was trained on pictures resized by Pillow: the expected values are Pillow's own. */
    @Test
    fun bicubicResizeMatchesPillow() {
        val image = RgbImage(7, 9, IntArray(63) { i ->
            fun channel(c: Int) = (i % 7 * 37 + i / 7 * 61 + c * 13) % 256
            (channel(0) shl 16) or (channel(1) shl 8) or channel(2)
        })
        val smaller = intArrayOf(0x4C5C69, 0x99A098, 0x987380, 0x958A97, 0x5F6D58, 0x767C87, 0x706273, 0x8C97A2, 0x798763, 0x9D947A, 0x645262, 0x728391)
        val larger = intArrayOf(0x000815, 0x0E1B28, 0x2B3845, 0x45525F, 0x5F6C79, 0x798592, 0x93A0AD, 0xACC4D1, 0xD0E5F2, 0xEBF7FF, 0x212D3A, 0x33404D)

        assertClose(smaller, image.resizeBicubic(3, 4).rgb)
        val grown = image.resizeBicubic(10, 12)
        assertEquals(10 to 12, grown.width to grown.height)
        assertClose(larger, grown.rgb)
    }

    /** Against the plain formula, also with a black canvas around the picture as the page layout model wants it. */
    @Test
    fun bilinearResizeIsExact() {
        val image = RgbImage(13, 9, IntArray(13 * 9) { (it * 7919 * 31) and 0xFFFFFF })
        for ((canvasWidth, canvasHeight) in listOf(13 to 9, 13 to 13)) for ((w, h) in listOf(5 to 4, 30 to 40, 1 to 1, 13 to 2)) {
            fun sample(x: Int, y: Int, shift: Int) =
                if (x < image.width && y < image.height) (image.rgb[y * image.width + x] ushr shift) and 0xFF else 0
            val expected = IntArray(w * h) { i ->
                val sx = if (w > 1) (i % w) * (canvasWidth - 1.0) / (w - 1) else 0.0
                val sy = if (h > 1) (i / w) * (canvasHeight - 1.0) / (h - 1) else 0.0
                val x = sx.toInt()
                val y = sy.toInt()
                fun channel(shift: Int): Int {
                    val upper = sample(x, y, shift) * (1 - sx + x) + sample(minOf(x + 1, canvasWidth - 1), y, shift) * (sx - x)
                    val bottom = minOf(y + 1, canvasHeight - 1)
                    val lower = sample(x, bottom, shift) * (1 - sx + x) + sample(minOf(x + 1, canvasWidth - 1), bottom, shift) * (sx - x)
                    return Math.round(upper * (1 - sy + y) + lower * (sy - y)).toInt()
                }
                (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
            }
            assertClose(expected, image.resizeBilinear(w, h, canvasWidth, canvasHeight).rgb)
        }
    }

    private fun assertClose(expected: IntArray, actual: IntArray) {
        for ((i, want) in expected.withIndex()) {
            for (shift in listOf(16, 8, 0)) {
                val difference = abs(((want ushr shift) and 0xFF) - ((actual[i] ushr shift) and 0xFF))
                assertTrue("pixel $i: ${want.toString(16)} and ${actual[i].toString(16)}", difference <= 1)
            }
        }
    }
}
