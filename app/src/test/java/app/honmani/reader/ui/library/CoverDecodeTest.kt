package app.honmani.reader.ui.library

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CoverDecodeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun png(width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFF336699.toInt())
        return folder.newFile("cover-${width}x$height.png").apply {
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test
    fun aLargeCoverIsScaledToTheTargetWidth() {
        val decoded = decodeCover(png(1200, 1800), target = 413)!!.asAndroidBitmap()

        assertEquals(413, decoded.width)
        assertEquals(620f, decoded.height.toFloat(), 1f)
        assertEquals(Bitmap.DENSITY_NONE, decoded.density)
    }

    @Test
    fun aCoverAsWideAsAPowerOfTwoStepIsOnlySampled() {
        val decoded = decodeCover(png(800, 1200), target = 400)!!.asAndroidBitmap()

        assertEquals(400, decoded.width)
        assertEquals(600, decoded.height)
    }

    @Test
    fun aSmallCoverIsNotEnlarged() {
        val decoded = decodeCover(png(200, 300), target = 413)!!.asAndroidBitmap()

        assertEquals(200, decoded.width)
        assertEquals(300, decoded.height)
    }

    @Test
    fun aFileThatIsNoPictureGivesNothing() {
        val file = folder.newFile("cover.jpg").apply { writeText("not a picture") }

        assertNull(decodeCover(file, target = 413))
    }
}
