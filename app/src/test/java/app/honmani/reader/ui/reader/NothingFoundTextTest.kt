package app.honmani.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NothingFoundTextTest {
    @Test
    fun cutsAtTheFirstPunctuation() {
        assertEquals("だと思っていた", nothingFoundText("だと思っていた。"))
        assertEquals("彼は", nothingFoundText("彼は、言った"))
        assertEquals("ほん", nothingFoundText("ほん 本"))
    }

    @Test
    fun keepsAtMostEightCharacters() {
        assertEquals("し長く書いてあり", nothingFoundText("し長く書いてありました"))
    }

    @Test
    fun aRunOfKatakanaIsProbablyAName() {
        assertEquals("トム", katakanaName("トムは"))
        assertEquals("ジョン・スミス", katakanaName("ジョン・スミスさん"))
        assertEquals("メアリー", katakanaName("メアリー・"))
        assertNull(katakanaName("ア"))
        assertNull(katakanaName("とむは"))
        assertNull(katakanaName("ーー"))
    }

    @Test
    fun leavesTextThatStartsWithPunctuation() {
        assertEquals("。。", nothingFoundText("。。"))
    }

    @Test
    fun aSelectionWithHighlightActionsSkipsTheMessage_aTapKeepsIt() {
        val tap = TapLookup(text = "彼は言った", sentence = "彼は言った", sentenceOffset = 0)
        val selection = tap.copy(bySelection = true)
        assertFalse(showsNothingFound(selection, highlightBar = true))
        assertTrue(showsNothingFound(selection, highlightBar = false))
        assertTrue(showsNothingFound(tap, highlightBar = false))
        assertTrue(showsNothingFound(tap, highlightBar = true))
    }

    @Test
    fun editLookupTextCutsAtSentenceAndClauseBoundaries() {
        assertEquals("未知語", editLookupText("未知語。次の文が始まる"))
        assertEquals("未知語", editLookupText("未知語、それから"))
        assertEquals("未知語", editLookupText("未知語」と言った"))
        assertEquals("未知語", editLookupText("未知語\n次の段落"))
        assertEquals("未知語", editLookupText("  未知語 次の語  "))
        assertEquals("ハリー・ポッター", editLookupText("ハリー・ポッター。次"))
        assertEquals("「未知語", editLookupText("「未知語」と言った"))
        assertEquals("漢字だけ続く長い言葉そのまま", editLookupText("漢字だけ続く長い言葉そのまま"))
    }
}
