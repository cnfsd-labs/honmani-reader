package app.honmani.reader.ui.aozora

import org.junit.Assert.assertEquals
import org.junit.Test

class RoundedLengthTest {
    @Test
    fun aLengthKeepsTwoFigures() {
        assertEquals(listOf(7L, 99L, 550L, 2_000L, 12_000L, 350_000L), listOf(7, 99, 547, 1_974, 12_334, 346_000).map(::roundedLength))
    }
}
