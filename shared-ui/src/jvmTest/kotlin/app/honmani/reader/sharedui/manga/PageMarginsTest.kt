package app.honmani.reader.sharedui.manga

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.honmani.reader.data.manga.MangaBox
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PageMarginsTest {
    private val width = 400
    private val height = 600

    /** A page of [paper] with a drawing over the pixels given, and a speck of dust. */
    private fun content(left: Int, top: Int, right: Int, bottom: Int, paper: Int = 0xFFFFFF, ink: Int = 0x202020): MangaBox? {
        fun pixel(x: Int, y: Int) = if (x in left until right && y in top until bottom || x == 5 && y == 5) ink else paper
        return PageMargins.content(
            width, height,
            row = { y -> IntArray(width) { pixel(it, y) } },
            column = { x -> IntArray(height) { pixel(x, it) } },
        )
    }

    @Test
    fun theEmptyEdgeIsCut_withALittleRoomLeft() {
        val box = content(40, 60, 370, 560)!!
        assertEquals(0.09f, box.x, 0.006f)
        assertEquals(0.09f, box.y, 0.006f)
        assertEquals(0.935f, box.right, 0.008f)
        assertEquals(0.943f, box.bottom, 0.008f)
    }

    @Test
    fun blackEdgesAreCutToo() {
        assertEquals(0.09f, content(40, 0, 400, 600, paper = 0x080808, ink = 0xE0E0E0)!!.x, 0.006f)
    }

    @Test
    fun aDrawingToTheEdge_orASmallOneOnAnEmptyPage_isShownAsItIs() {
        assertNull(content(0, 0, 400, 600))
        assertNull(content(180, 280, 220, 320))
        assertNull(content(0, 0, 0, 0))
    }

    @Test
    fun theWholePageLiesAroundItsPart() {
        val part = MangaBox(0.1f, 0.2f, 0.8f, 0.5f)
        val whole = MangaGestureMath.wholePage(Rect(0f, 100f, 800f, 600f), part)
        assertEquals(Rect(-100f, -100f, 900f, 900f), whole)
        // A bubble of the page is found where it is seen: the middle of the part is the middle of the screen.
        val seen = MangaGestureMath.imageToViewportInRect(
            Offset(0.5f, 0.45f), whole, 1f, Offset.Zero, Size(800f, 700f),
        )
        assertEquals(400f, seen.x, 0.01f)
        assertEquals(350f, seen.y, 0.01f)
    }
}
