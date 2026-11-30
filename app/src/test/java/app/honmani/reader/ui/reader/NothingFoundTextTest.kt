package app.honmani.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
}
