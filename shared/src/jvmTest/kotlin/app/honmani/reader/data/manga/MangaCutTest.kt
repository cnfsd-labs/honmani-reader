package app.honmani.reader.data.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaCutTest {
    /** A bubble with one column of writing down its middle. */
    private fun bubble(text: String, box: MangaBox) = MangaBubble(
        id = text,
        text = text,
        box = box,
        characters = MangaBubble.packCharacters(
            text.indices.map { MangaBox(box.x, box.y + box.height * it / text.length, box.width, box.height / text.length) },
        ),
    )

    private fun page(vararg bubbles: MangaBubble, width: Int = 1_000, height: Int = 1_500) =
        MangaPageOcr(0, width, height, bubbles.toList(), MangaOcrSource.LOCAL_MANGA_OCR)

    private val box = MangaBox(0.7f, 0.1f, 0.1f, 0.2f)

    @Test
    fun theBubbleIsInThePartShown_withTheWordMarked() {
        val cut = MangaCut.find(page(bubble("事故です", MangaBox(0.1f, 0.8f, 0.1f, 0.1f)), bubble("患者は胸を打った。早く！", box)), "患者は胸を打った。", 3, 4)!!
        with(cut.part) {
            assertTrue(x <= box.x && right >= box.right && y <= box.y && bottom >= box.bottom)
            assertTrue(x >= 0f && y >= 0f && right <= 1.0001f && bottom <= 1.0001f)
            assertEquals("one and a half times as wide as high", 1.5f, width * 1_000 / (height * 1_500), 0.01f)
        }
        val word = cut.word.single()
        assertEquals(box.y + box.height * 3 / 12, word.y, 0.001f)
        assertEquals(box.height / 12, word.height, 0.001f)
    }

    @Test
    fun thePanelIsShown_withABubbleThatReachesOutOfIt() {
        val shape = 1_000f / 1_500
        val panels = listOf(MangaBox(0.1f, 0.05f, 0.4f, 0.3f), MangaBox(0.55f, 0.15f, 0.4f, 0.2f))
        val part = MangaCut.scene(box, panels, shape)
        assertEquals(0.55f, part.x, 0.001f)
        assertEquals("up to the bubble's top", 0.09f, part.y, 0.001f)
        assertEquals(0.35f, part.bottom, 0.001f)
        val whole = MangaCut.scene(box, listOf(MangaBox(0f, 0f, 1f, 1f)), shape)
        assertEquals("a panel as large as the page is no scene", MangaCut.scene(box, emptyList(), shape), whole)
    }

    @Test
    fun lineBreaksDoNotMatter() {
        val cut = MangaCut.find(page(bubble("患者は\n胸を", box)), "患者は胸を", 3, 4)!!
        assertEquals(box.y + box.height * 4 / 6, cut.word.single().y, 0.001f)
    }

    @Test
    fun theBubbleThatSaysJustThis_notALongerOne() {
        val long = bubble("うん、そうだね", MangaBox(0.1f, 0.8f, 0.1f, 0.1f))
        val cut = MangaCut.find(page(long, bubble("うん", box)), "うん", 0, 2)!!
        assertEquals(box.y, cut.word.single().y, 0.001f)
    }

    @Test
    fun ofASentenceOverTwoBubblesTheOneWithTheWord() {
        val second = MangaBox(0.2f, 0.7f, 0.1f, 0.2f)
        val page = page(bubble("患者は", box), bubble("胸を打った", second))
        assertEquals(second.y, MangaCut.find(page, "患者は胸を打った", 3, 4)!!.word.single().y, 0.001f)
        assertEquals(box.y, MangaCut.find(page, "患者は胸を打った", 0, 2)!!.word.single().y, 0.001f)
    }

    @Test
    fun aLargeBubbleIsShownWhole() {
        val tall = MangaBox(0.1f, 0.05f, 0.85f, 0.7f)
        val part = MangaCut.find(page(bubble("長い話", tall)), "長い話", 0, 2)!!.part
        assertTrue(part.height >= tall.height && part.width >= tall.width && part.right <= 1.0001f)
    }

    @Test
    fun withoutTheSentenceThereIsNoPicture() {
        assertNull(MangaCut.find(page(bubble("事故です", box)), "患者は", 0, 2))
        assertNull(MangaCut.find(page(), "患者は", 0, 2))
        assertNull(MangaCut.find(page(bubble("事故です", box)), " ", 0, 1))
        assertNotNull("older pages without the places of characters", MangaCut.find(page(MangaBubble("b", box, "事故です")), "事故です", 0, 2)?.takeIf { it.word.isEmpty() })
    }
}
