package app.honmani.reader.sharedui.manga

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MangaEdgeRhythmTest {
    private val rhythm = MangaEdgeRhythm()

    private fun taps(vararg at: Long, y: Float = 0.5f) = at.map { rhythm.tap(it, 0.9f, y) }

    @Test
    fun twoQuickTapsAtOnePlaceAreADoubleTap() {
        assertEquals(listOf(EdgeTap.TURN, EdgeTap.ZOOM), taps(5_000, 5_180))
        assertEquals(listOf(EdgeTap.TURN, EdgeTap.ZOOM), taps(9_000, 9_200))
    }

    @Test
    fun aThirdQuickTapMeansLeafingOn() {
        assertEquals(listOf(EdgeTap.TURN, EdgeTap.ZOOM, EdgeTap.LEAF_ON, EdgeTap.TURN), taps(5_000, 5_200, 5_400, 5_600))
    }

    @Test
    fun whoIsLeafingAlreadyGoesOnTurning() {
        assertEquals(listOf(EdgeTap.TURN, EdgeTap.TURN, EdgeTap.TURN), taps(5_000, 5_500, 5_700))
    }

    @Test
    fun tapsApartAreNoDoubleTap() {
        rhythm.tap(5_000, 0.9f, 0.2f)
        assertEquals(EdgeTap.TURN, rhythm.tap(5_150, 0.9f, 0.6f))
    }

    @Test
    fun theSecondTapIsAwaitedOnlyShortly() {
        rhythm.tap(5_000, 0.9f, 0.2f)
        assertTrue(rhythm.isOpen(5_200))
        assertFalse(rhythm.isOpen(5_400))
    }
}
