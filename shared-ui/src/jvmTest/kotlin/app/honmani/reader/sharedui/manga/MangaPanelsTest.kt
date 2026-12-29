package app.honmani.reader.sharedui.manga

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import app.honmani.reader.data.manga.MangaBox
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.Polygon
import java.awt.image.BufferedImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaPanelsTest {
    private val width = 700
    private val height = 1000

    private fun find(rightToLeft: Boolean = true, paper: Color = Color.WHITE, draw: Graphics2D.() -> Unit): List<MangaBox> {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        image.createGraphics().apply {
            color = paper
            fillRect(0, 0, width, height)
            draw()
            dispose()
        }
        val grey = IntArray(width * height) { image.getRGB(it % width, it / width) and 0xFF }
        return MangaPanels.find(grey, width, height, rightToLeft)
    }

    /** A framed picture with a grey drawing in it. */
    private fun Graphics2D.panel(vararg corners: Pair<Int, Int>) {
        val shape = Polygon(corners.map { it.first }.toIntArray(), corners.map { it.second }.toIntArray(), corners.size)
        color = Color(150, 150, 150)
        fill(shape)
        color = Color.BLACK
        stroke = BasicStroke(3f)
        draw(shape)
    }

    private fun Graphics2D.panel(x: Int, y: Int, w: Int, h: Int) = panel(x to y, x + w to y, x + w to y + h, x to y + h)

    private fun List<MangaBox>.corners() = map { (it.x * width).toInt() / 50 to (it.y * height).toInt() / 50 }

    @Test
    fun `rows are read from the top, and each from the right`() {
        val draw: Graphics2D.() -> Unit = {
            panel(20, 20, 660, 300)
            panel(20, 335, 320, 300)
            panel(360, 335, 320, 300)
            panel(20, 650, 660, 320)
        }
        assertEquals(listOf(0 to 0, 7 to 6, 0 to 6, 0 to 12), find(draw = draw).corners())
        assertEquals(listOf(0 to 0, 0 to 6, 7 to 6, 0 to 12), find(rightToLeft = false, draw = draw).corners())
    }

    @Test
    fun `a tall panel beside two small ones is read as one`() {
        val found = find {
            panel(360, 20, 320, 950)
            panel(20, 20, 320, 400)
            panel(20, 435, 320, 535)
        }
        assertEquals(listOf(7 to 0, 0 to 0, 0 to 8), found.corners())
    }

    @Test
    fun `slanted and black gutters are found`() {
        assertEquals(2, find {
            panel(20 to 20, 680 to 20, 680 to 380, 20 to 560)
            panel(20 to 580, 680 to 400, 680 to 970, 20 to 970)
        }.size)
        assertEquals(3, find(paper = Color.BLACK) {
            panel(20, 20, 660, 300)
            panel(20, 340, 660, 300)
            panel(20, 660, 660, 300)
        }.size)
    }

    @Test
    fun `a speech bubble over a gutter does not hide it`() {
        val found = find {
            panel(20, 20, 660, 450)
            panel(20, 490, 660, 480)
            color = Color.WHITE
            fillOval(450, 400, 110, 180)
            color = Color.BLACK
            stroke = BasicStroke(3f)
            drawOval(450, 400, 110, 180)
        }
        assertEquals(2, found.size)
    }

    @Test
    fun `a drawing over the whole page is one panel and an empty page none`() {
        assertEquals(1, find { panel(0, 0, 699, 999) }.size)
        assertEquals(emptyList<MangaBox>(), find { })
    }

    @Test
    fun `a page number is no panel`() {
        val found = find {
            panel(20, 20, 660, 450)
            panel(20, 490, 660, 440)
            color = Color.BLACK
            fillRect(340, 960, 20, 12)
        }
        assertEquals(2, found.size)
    }

    @Test
    fun `a panel fills the view, with the bubble that reaches out of it`() {
        val view = Size(1000f, 2000f)
        val page = Rect(0f, 300f, 1000f, 1700f)
        val panel = MangaBox(0.5f, 0.2f, 0.5f, 0.2f)
        val target = MangaGestureMath.panelTarget(panel, page, page, view)
        assertEquals(1000f / (500f * 1.04f), target.scale, 0.01f)
        val bubble = MangaBox(0.4f, 0.25f, 0.3f, 0.1f)
        val wider = MangaGestureMath.panelTarget(MangaGestureMath.withItsBubbles(panel, listOf(bubble)), page, page, view)
        assertTrue(wider.scale < target.scale)
        val shown = MangaGestureMath.boxToViewportRectInRect(bubble, page, wider.scale, wider.panOffset, view)
        assertTrue("$shown", shown.left >= 0f && shown.right <= view.width)
    }

    @Test
    fun `a tap beside the panels means the nearest one`() {
        val panels = listOf(MangaBox(0.5f, 0f, 0.5f, 0.4f), MangaBox(0f, 0f, 0.45f, 0.4f), MangaBox(0f, 0.5f, 1f, 0.5f))
        assertEquals(1, MangaGestureMath.panelAt(panels, Offset(0.2f, 0.2f)))
        assertEquals(2, MangaGestureMath.panelAt(panels, Offset(0.9f, 0.48f)))
        val withWhole = MangaGestureMath.wholeFirst(panels)
        assertTrue(MangaGestureMath.isWholePage(withWhole.first()))
        assertEquals("not the page itself", 2, MangaGestureMath.panelAt(withWhole, Offset(0.2f, 0.2f)))
        assertEquals("one panel is the whole page already", panels.take(1), MangaGestureMath.wholeFirst(panels.take(1)))
    }

    @Test
    fun `panels are gone through one by one until the page ends`() {
        val zoom = MangaZoomController()
        assertTrue("a page without panels is turned", !zoom.stepPanel(forward = true))
        zoom.panels = List(3) { MangaBox(0f, it / 3f, 1f, 0.3f) }
        assertTrue(zoom.stepPanel(forward = true) && zoom.stepPanel(forward = true))
        assertTrue(!zoom.stepPanel(forward = true))
        zoom.showPanel(LAST_PANEL)
        assertEquals(zoom.panels[2], zoom.shownPanel)
        assertTrue(zoom.stepPanel(forward = false))
        assertEquals(zoom.panels[1], zoom.shownPanel)
        zoom.leavePanel()
        assertTrue("the whole page is turned at once", !zoom.stepPanel(forward = true))
    }
}
