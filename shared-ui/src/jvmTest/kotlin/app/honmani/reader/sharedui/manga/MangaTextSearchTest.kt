package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.MangaBox
import app.honmani.reader.data.manga.MangaBubble
import app.honmani.reader.data.manga.MangaOcrSource
import app.honmani.reader.data.manga.MangaPageOcr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaTextSearchTest {
    private fun page(index: Int, vararg texts: String) = MangaPageOcr(
        index, 100, 100, texts.mapIndexed { i, text -> MangaBubble("$i", MangaBox(0f, 0f, 1f, 1f), text) }, MangaOcrSource.LOCAL_MANGA_OCR,
    )

    private val pages = listOf(page(0, "遅いぞ\n研修医", "ナースを呼べ"), page(3, "ＩＣＵだ", "研\n修は終わった"))

    @Test
    fun aWordIsFoundAcrossLines_onEveryPage() {
        val hits = MangaTextSearch.find(pages, "研修")
        assertEquals(listOf(0, 3), hits.map { it.pageIndex })
        assertEquals("研修", hits[1].text.substring(hits[1].start, hits[1].end))
    }

    @Test
    fun kanaAndWidthDoNotMatter() {
        assertEquals("ナース", MangaTextSearch.find(pages, "なーす").single().run { text.substring(start, end) })
        assertEquals(3, MangaTextSearch.find(pages, "icu").single().pageIndex)
    }

    @Test
    fun romajiIsReadAsKana() {
        assertEquals("ナース", MangaTextSearch.find(pages, "na-su").single().run { text.substring(start, end) })
        assertTrue("written 呼べ", MangaTextSearch.find(pages, "yobe").isEmpty())
    }

    @Test
    fun nothingAskedFor_nothingFound() {
        assertTrue(MangaTextSearch.find(pages, "  ").isEmpty())
        assertTrue(MangaTextSearch.find(pages, "猫").isEmpty())
    }
}
