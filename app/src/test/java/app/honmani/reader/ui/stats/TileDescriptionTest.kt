package app.honmani.reader.ui.stats

import org.junit.Assert.assertEquals
import org.junit.Test

class TileDescriptionTest {
    @Test
    fun labelValueAndDetailAreOneSentence() {
        assertEquals("Speed, 3,000, per hour", tileDescription("Speed", "3,000", "per hour", "No data yet"))
    }

    @Test
    fun missingDetailIsLeftOut() {
        assertEquals("Lookups, 12", tileDescription("Lookups", "12", null, "No data yet"))
    }

    @Test
    fun placeholderIsSpokenAsWords() {
        assertEquals("Speed, No data yet", tileDescription("Speed", NO_VALUE, null, "No data yet"))
    }
}
