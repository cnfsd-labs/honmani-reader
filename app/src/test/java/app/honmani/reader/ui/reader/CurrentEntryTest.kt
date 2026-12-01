package app.honmani.reader.ui.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CurrentEntryTest {
    private fun details(vararg d: Detail): (Int) -> Detail = { d[it] }

    @Test
    fun theFirstOpenEntryWhenNoneWasOpenedByHand() {
        assertEquals(0, currentEntry(3, null, details(Detail.BRIEF, Detail.FOLDED, Detail.FOLDED)))
        assertEquals(2, currentEntry(3, null, details(Detail.FOLDED, Detail.FOLDED, Detail.FULL)))
    }

    @Test
    fun theEntryOpenedLastWhileItStaysOpen() {
        assertEquals(2, currentEntry(3, 2, details(Detail.BRIEF, Detail.FOLDED, Detail.BRIEF)))
        // Folded again: back to the first open one.
        assertEquals(0, currentEntry(3, 2, details(Detail.BRIEF, Detail.FOLDED, Detail.FOLDED)))
    }

    @Test
    fun theFirstWhenAllAreFolded() {
        assertEquals(0, currentEntry(2, 1, details(Detail.FOLDED, Detail.FOLDED)))
    }

    @Test
    fun namesTheEntryBySpellingAndReading() {
        assertEquals("生 なま", menuWordLabel("生", "なま"))
        assertEquals("生 せい", menuWordLabel("生", "せい"))
        // Kana words, or no reading: the spelling once.
        assertEquals("もの", menuWordLabel("もの", "もの"))
        assertEquals("生", menuWordLabel("生", ""))
    }

    @Test
    fun namesTheEntryOnlyWhenUnclear() {
        assertFalse(currentEntryAmbiguous(1, details(Detail.FOLDED)))
        assertFalse(currentEntryAmbiguous(3, details(Detail.BRIEF, Detail.FOLDED, Detail.FOLDED)))
        assertTrue(currentEntryAmbiguous(3, details(Detail.BRIEF, Detail.FOLDED, Detail.FULL)))
        assertTrue(currentEntryAmbiguous(2, details(Detail.FOLDED, Detail.FOLDED)))
    }
}
