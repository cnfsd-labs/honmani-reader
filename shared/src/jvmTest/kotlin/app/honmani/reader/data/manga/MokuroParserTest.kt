package app.honmani.reader.data.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MokuroParserTest {
    private val sampleMokuro = """
        {
          "version": "0.2.0",
          "title": "よつばと！",
          "volume": "Vol. 01",
          "pages": [
            {
              "img_width": 1000,
              "img_height": 1500,
              "img_path": "002.jpg",
              "blocks": [
                {
                  "box": [700, 150, 900, 450],
                  "vertical": true,
                  "font_size": 26,
                  "lines": ["おはよう", "ございます！"]
                },
                {
                  "box": [100, 900, 400, 1050],
                  "vertical": false,
                  "font_size": 22,
                  "lines": ["   "]
                },
                {
                  "box": [100, 1200, 500, 1350],
                  "vertical": false,
                  "font_size": 24,
                  "lines": ["今日は晴れだ"]
                }
              ]
            }
          ]
        }
    """.trimIndent()

    @Test
    fun parsesMokuroJsonIntoNormalizedMangaPageOcr() {
        val pages = MokuroParser.parse(sampleMokuro)
        assertEquals(1, pages.size)

        val page = pages[0]
        assertEquals(0, page.pageIndex)
        assertEquals(1000, page.imageWidth)
        assertEquals(1500, page.imageHeight)
        assertEquals(MangaOcrSource.MOKURO, page.source)
        // Blank block was skipped cleanly.
        assertEquals(2, page.bubbles.size)

        val b0 = page.bubbles[0]
        assertEquals("おはようございます！", b0.text)
        assertEquals(listOf("おはよう", "ございます！"), b0.lines)
        assertTrue(b0.vertical)
        assertEquals(MangaOcrSource.MOKURO, b0.engine)
        assertEquals(0.7f, b0.box.x, 1e-4f)
        assertEquals(0.1f, b0.box.y, 1e-4f)
        assertEquals(0.2f, b0.box.width, 1e-4f)
        assertEquals(0.2f, b0.box.height, 1e-4f)

        val b1 = page.bubbles[1]
        assertEquals("今日は晴れだ", b1.text)
        assertFalse(b1.vertical)
        assertEquals(0.1f, b1.box.x, 1e-4f)
        assertEquals(0.8f, b1.box.y, 1e-4f)
        assertEquals(0.4f, b1.box.width, 1e-4f)
        assertEquals(0.1f, b1.box.height, 1e-4f)
    }

    @Test
    fun parseMappedAlignsMokuroPagesByImgPathAgainstArchivePages() {
        val mapped = MokuroParser.parseMapped(
            jsonText = sampleMokuro,
            pageNames = listOf("001.jpg", "pages/002.jpg", "003.jpg"),
        )
        assertEquals(setOf(1), mapped.keys)
        val page1 = mapped.getValue(1)
        assertEquals(1, page1.pageIndex)
        assertEquals("おはようございます！", page1.bubbles[0].text)
    }

    @Test
    fun aPageMatchedByNameKeepsItsPlaceBeforeOneGuessedByPosition() {
        fun page(path: String, text: String) =
            """{"img_width":10,"img_height":10,"img_path":"$path","blocks":[{"box":[1,1,5,9],"lines":["$text"]}]}"""
        val mapped = MokuroParser.parseMapped(
            jsonText = """{"pages":[${page("cover-missing.jpg", "表紙")},${page("001.jpg", "一")},${page("002.jpg", "二")}]}""",
            pageNames = listOf("001.jpg", "002.jpg"),
        )
        assertEquals(mapOf(0 to "一", 1 to "二"), mapped.mapValues { it.value.bubbles.single().text })
    }
}
