package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MangaBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureFrameTest {
    private val frame = MangaBox(0.2f, 0.2f, 0.4f, 0.4f)

    private fun grip(x: Float, y: Float) = PictureFrame.grip(frame, x, y, 0.05f, 0.05f)

    private fun assertBox(left: Float, top: Float, right: Float, bottom: Float, box: MangaBox) {
        for ((wanted, found) in listOf(left to box.x, top to box.y, right to box.right, bottom to box.bottom)) assertEquals("$box", wanted, found, 0.001f)
    }

    @Test
    fun aDragInsideMovesTheFrame_andItStaysOnThePage() {
        assertTrue(grip(0.4f, 0.4f).moves)
        assertBox(0.3f, 0.1f, 0.7f, 0.5f, PictureFrame.dragged(frame, grip(0.4f, 0.4f), 0.1f, -0.1f))
        assertBox(0.6f, 0f, 1f, 0.4f, PictureFrame.dragged(frame, grip(0.4f, 0.4f), 3f, -3f))
    }

    @Test
    fun aDragOnAnEdgeOrCorner_movesOnlyThat() {
        assertBox(0.1f, 0.2f, 0.6f, 0.6f, PictureFrame.dragged(frame, grip(0.21f, 0.4f), -0.1f, 0.3f))
        assertBox(0.2f, 0.2f, 0.8f, 0.9f, PictureFrame.dragged(frame, grip(0.61f, 0.58f), 0.2f, 0.3f))
        assertBox("never turned inside out".let { 0.55f }, 0.2f, 0.6f, 0.6f, PictureFrame.dragged(frame, grip(0.2f, 0.4f), 0.9f, 0f))
    }

    @Test
    fun aDragBesideTheFrame_drawsANewOne() {
        val grip = grip(0.8f, 0.7f)
        assertTrue(grip.fresh)
        assertFalse(grip.moves)
        assertBox(0.8f, 0.7f, 0.95f, 0.9f, PictureFrame.dragged(PictureFrame.begun(0.8f, 0.7f), grip, 0.1f, 0.15f))
        assertBox(0.95f, 0.95f, 1f, 1f, PictureFrame.begun(1f, 1f))
    }
}
