package app.honmani.reader.lookup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class SpotTextTest {
    private fun worth(text: String) = runBlocking {
        SpotText.isWorthShowing(text) { rest -> listOf("ドア", "ブジ", "ビ").firstOrNull(rest::startsWith)?.length ?: 0 }
    }

    @Test
    fun `kana that begin with no word are a misreading`() {
        assertEquals(false, worth("ビブジ"))
        assertEquals(false, worth("ヌルポ"))
        assertEquals(false, worth("……！"))
        assertEquals(false, worth(""))
    }

    @Test
    fun `a word or any kanji is worth it`() {
        assertEquals(true, worth("ドア"))
        assertEquals(true, worth("「ドア」"))
        assertEquals(true, worth("斉藤医院"))
    }

    @Test
    fun `only a few senseless kana in a large box are a misreading`() {
        fun misread(text: String, area: Float) = runBlocking { SpotText.isMisread(text, area) { if (it.startsWith("ドア")) 2 else 0 } }
        assertEquals(true, misread("ビブジ", 0.146f))
        assertEquals("a name in a bubble", false, misread("サスケ", 0.012f))
        assertEquals("a sound", false, misread("ドドド", 0.2f))
        assertEquals("a sound cut short", false, misread("ガシャッ", 0.2f))
        assertEquals("a word", false, misread("ドア", 0.2f))
    }
}
