package app.honmani.reader.ui.library

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DecodeCoverTest {
    @get:Rule
    val folder = TemporaryFolder()

    private fun picture(width: Int, height: Int): File = folder.newFile().also {
        ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "png", it)
    }

    @Test
    fun aLargeCoverIsScaledDown_aSmallOneKeepsItsSize() {
        val large = decodeCover(picture(800, 1200), 200)!!
        assertEquals(200 to 300, large.width to large.height)
        val small = decodeCover(picture(100, 150), 200)!!
        assertEquals(100 to 150, small.width to small.height)
    }

    @Test
    fun aDamagedCoverIsNone() {
        assertNull(decodeCover(folder.newFile().apply { writeText("not a picture") }, 200))
    }
}
