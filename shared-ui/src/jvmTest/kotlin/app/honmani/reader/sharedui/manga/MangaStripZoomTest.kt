package app.honmani.reader.sharedui.manga

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class MangaStripZoomTest {
    private val width = 1000f

    @Test
    fun thePointUnderTheFingersStaysThere() {
        val anchor = Offset(700f, 600f)
        val start = StripView(scale = 1.5f, left = -200f)
        val (view, scroll) = start.zoomedTo(3f, anchor, width)
        assertEquals((anchor.x - start.left) / start.scale, (anchor.x - view.left) / view.scale, 0.01f)
        // The list scrolls on by what is no longer above the finger.
        assertEquals(anchor.y / 1.5f, scroll + anchor.y / 3f, 0.01f)
    }

    @Test
    fun neverLeavesAGapAtTheSides() {
        assertEquals(StripView(1f, 0f), StripView(3f, -900f).zoomedTo(0.4f, Offset(900f, 0f), width).first)
        assertEquals(0f, StripView(2f).movedTo(50f, width).left)
        assertEquals(-1000f, StripView(2f).movedTo(-5000f, width).left)
        assertEquals(MangaGestureMath.MAX_SCALE, StripView().zoomedTo(9f, Offset.Zero, width).first.scale)
    }
}
