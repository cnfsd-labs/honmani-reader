package app.honmani.reader.lookup

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class WordAtTapTest {
    private val words = setOf(
        "大学", "医学部", "卒業", "取り寄せろ", "寄せ", "手術", "後", "で", "うまそうに", "メシ", "を", "食って", "る", "自分", "が", "嫌", "だ",
        "濃厚", "赤血球", "オレ", "は", "このまま", "人", "の", "心", "本日", "君", "に", "当院", "当直",
    )

    private fun wordAt(text: String, index: Int): Int = runBlocking {
        WordAtTap.start(text, index) { rest -> words.filter { rest.startsWith(it) }.maxOfOrNull { it.length } ?: 0 }
    }

    @Test
    fun aTapInsideAWordFindsItsStart() {
        assertEquals(0, wordAt("本日は君に当院の当直", 1))
        assertEquals(2, wordAt("大学医学部卒業", 3))
        assertEquals(5, wordAt("大学医学部卒業", 6))
        assertEquals(6, wordAt("濃厚赤血球を取り寄せろ", 8))
        assertEquals(4, wordAt("手術の後でうまそうにメシを食ってる自分が嫌だ", 4))
        assertEquals(5, wordAt("手術の後でうまそうにメシを食ってる自分が嫌だ", 8))
        assertEquals(13, wordAt("手術の後でうまそうにメシを食ってる自分が嫌だ", 15))
    }

    @Test
    fun aTapOnAMarkMeansTheWordBesideIt() {
        assertEquals(2, wordAt("…「本日", 3))
        assertEquals(2, wordAt("…「本日", 0))
        assertEquals(0, wordAt("本日…！", 3))
        assertEquals(0, wordAt("", 0))
    }

    @Test
    fun aTapOnASignThatDrawsOutAWordMeansTheWord() {
        assertEquals(0, wordAt("自分ーー", 3))
        assertEquals(0, wordAt("メシー", 2))
        assertEquals(3, wordAt("手術…メシ〜", 5))
        assertEquals("nothing before it", 0, wordAt("ー", 0))
    }

    @Test
    fun unknownTextIsStillTappedCharacterByCharacter() {
        assertEquals(2, wordAt("䨺䨻䨼", 2))
        assertEquals(2, wordAt("𠮷𠮷", 3))
    }
}
