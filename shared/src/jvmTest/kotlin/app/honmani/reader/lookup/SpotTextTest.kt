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
}
