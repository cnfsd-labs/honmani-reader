package app.honmani.reader.data.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaBubbleTest {
    /** Two columns from right to left: 大学 | の人. */
    private val bubble = MangaBubble(
        id = "b",
        box = MangaBox(0.4f, 0.2f, 0.2f, 0.2f),
        text = "大学の人",
        characters = MangaBubble.packCharacters(
            listOf(
                MangaBox(0.51f, 0.2f, 0.08f, 0.09f), MangaBox(0.51f, 0.31f, 0.08f, 0.12f),
                MangaBox(0.41f, 0.2f, 0.08f, 0.09f), MangaBox(0.41f, 0.31f, 0.08f, 0.09f),
            ),
        ),
    )

    @Test
    fun aTapFindsTheNearestCharacter() {
        assertEquals(0, bubble.characterAt(0.55f, 0.25f))
        assertEquals(1, bubble.characterAt(0.6f, 0.4f))
        assertEquals(2, bubble.characterAt(0.42f, 0.21f))
        assertEquals(3, bubble.characterAt(0.45f, 0.305f))
        assertNull(bubble.copy(text = "大学").characterAt(0.5f, 0.3f))
        assertNull(bubble.copy(characters = emptyList()).characterAt(0.5f, 0.3f))
    }

    @Test
    fun aCharacterReachingOutOfTheBoxCanBeTapped() {
        assertTrue(bubble.contains(0.55f, 0.42f))
        assertFalse(bubble.contains(0.45f, 0.42f))
    }

    @Test
    fun aWordIsMarkedColumnByColumn() {
        val boxes = bubble.boxesOf(1..2)
        assertEquals(2, boxes.size)
        val whole = bubble.boxesOf(0..1).single()
        assertEquals(0.2f, whole.y, 0.001f)
        assertEquals(0.23f, whole.height, 0.001f)
        assertEquals(emptyList<MangaBox>(), bubble.boxesOf(4..6))
    }

    @Test
    fun aMokuroLineIsSharedByItsCharacters() {
        val page = MokuroParser.parse(
            """{"pages":[{"img_width":1000,"img_height":1000,"blocks":[{"box":[100,100,200,500],"vertical":true,
               "lines":["大学"," ","の"],"lines_coords":[[[150,100],[200,100],[200,500],[150,500]],[[0,0],[1,0],[1,1],[0,1]],
               [[100,100],[150,100],[150,300],[100,300]]]}]}]}""",
        ).single()
        val read = page.bubbles.single()
        assertEquals("大学の", read.text)
        assertEquals(1, read.characterAt(0.17f, 0.45f))
        assertEquals(2, read.characterAt(0.12f, 0.25f))
        assertEquals(read, page.bubbleAt(0.17f, 0.45f))
    }

    @Test
    fun aTapJustBesideATextMeansIt() {
        val page = MangaPageOcr(0, 1000, 2000, listOf(MangaBubble("a", MangaBox(0.2f, 0.2f, 0.1f, 0.1f), "大学")), MangaOcrSource.LOCAL_MANGA_OCR)
        assertEquals(null, page.bubbleAt(0.31f, 0.25f))
        assertEquals("a", page.bubbleAt(0.31f, 0.25f, near = 0.02f)?.id)
        assertEquals(null, page.bubbleAt(0.33f, 0.25f, near = 0.02f))
        // The page is twice as high as wide: the same share of it is twice as far.
        assertEquals(null, page.bubbleAt(0.25f, 0.315f, near = 0.02f))
    }
}
