package app.honmani.reader.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ShowOpenedTest {
    @Test
    fun aRowIsShownWhole_andItsHeadCountsMost() {
        assertEquals("in view", 0, scrollToShow(offset = 100, size = 200, start = 0, end = 1000))
        assertEquals("its foot is below the edge", 150, scrollToShow(offset = 900, size = 250, start = 0, end = 1000))
        assertEquals("longer than the page: its head goes to the top", 900, scrollToShow(offset = 900, size = 1500, start = 0, end = 1000))
        assertEquals("its head is above", -40, scrollToShow(offset = -40, size = 200, start = 0, end = 1000))
    }
}
