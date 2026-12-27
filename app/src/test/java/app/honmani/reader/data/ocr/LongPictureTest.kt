package app.honmani.reader.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LongPictureTest {
    private fun decoded(width: Int, height: Int, maxDimension: Int, maxPixels: Long): RgbImage {
        // Light above, dark below, to see that it is the whole picture.
        val picture = RgbImage(width, height, IntArray(width * height) { if (it / width < height / 2) 0xFFFFFF else 0x202020 })
        val image = PlatformImages.decode(PlatformImages.encodePng(picture), maxDimension, maxPixels)!!
        fun row(y: Int) = image.rgb[y * image.width + image.width / 2] and 0xFF
        val rows = listOf(0, image.height / 3, image.height * 2 / 3, image.height - 1).map(::row)
        assertTrue("$rows", rows[0] > 200 && rows[1] > 200 && rows[2] < 80 && rows[3] < 80)
        return image
    }

    @Test
    fun aPictureJustTooLargeLosesNoMoreThanItMust() {
        // A tenth too many pixels: a little smaller, not half as wide.
        val image = decoded(200, 1_100, maxDimension = 1_200, maxPixels = 200_000)
        assertTrue("${image.width} x ${image.height}", image.width in 185..191 && image.height in 1_035..1_049)
        assertTrue(image.width * image.height <= 200_000)
    }

    @Test
    fun theLongestSideCountsToo() {
        val image = decoded(200, 1_100, maxDimension = 800, maxPixels = 200_000)
        assertTrue("${image.width} x ${image.height}", image.height in 797..800 && image.width in 144..146)
    }

    @Test
    fun aGiantPictureIsMadeSmallerWhileItIsRead() {
        val image = decoded(400, 2_400, maxDimension = 2_400, maxPixels = 200_000)
        assertTrue("${image.width} x ${image.height}", image.width * image.height in 180_000..200_000)
    }

    @Test
    fun aPictureThatFitsStaysAsItIs() {
        val image = decoded(200, 900, maxDimension = 1_200, maxPixels = 200_000)
        assertEquals(200 to 900, image.width to image.height)
    }
}
