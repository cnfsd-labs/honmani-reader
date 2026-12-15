package app.honmani.reader.ui.reader

import app.honmani.reader.readaloud.AudiobookStore
import org.junit.Assert.assertEquals
import org.junit.Test

class ReadAloudBarTest {
    @Test
    fun everySyncDelayStepSurvivesTheSlidersSeconds() {
        for (ms in AudiobookStore.MIN_OFFSET_MS..AudiobookStore.MAX_OFFSET_MS step AudiobookStore.OFFSET_STEP_MS) {
            assertEquals(ms, offsetMsOf(offsetSeconds(ms)))
        }
    }

    @Test
    fun theSlidersSecondsSnapToTheNearestStepWithinRange() {
        assertEquals(300L, offsetMsOf(0.2501f))
        assertEquals(200L, offsetMsOf(0.2449f))
        assertEquals(-1_300L, offsetMsOf(-1.27f))
        assertEquals(AudiobookStore.MAX_OFFSET_MS, offsetMsOf(9f))
        assertEquals(AudiobookStore.MIN_OFFSET_MS, offsetMsOf(-9f))
        assertEquals(0.5f, offsetSeconds(460), 1e-6f)
    }

    @Test
    fun theDelayLabelHasASignAndOneDecimal() {
        assertEquals("+0.3s", formatOffsetSeconds(300))
        assertEquals("−1.2s", formatOffsetSeconds(-1_200))
        assertEquals("0.0s", formatOffsetSeconds(0))
    }
}
