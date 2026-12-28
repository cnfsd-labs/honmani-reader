package app.honmani.reader.ui.stats

import app.honmani.reader.data.stats.DayTotal
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BooksTodayTest {
    private fun total(seconds: Long, characters: Long) = DayTotal(LocalDate.of(2026, 12, 26), seconds, characters)

    @Test
    fun aBookOnlyGlancedIntoIsLeftOut() {
        assertFalse(total(seconds = 29, characters = 0).worthShowing)
    }

    @Test
    fun halfAMinuteOrAnythingReadCounts() {
        assertTrue(total(seconds = 30, characters = 0).worthShowing)
        assertTrue(total(seconds = 5, characters = 1).worthShowing)
    }
}
