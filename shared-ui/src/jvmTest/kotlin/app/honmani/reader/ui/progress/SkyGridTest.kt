package app.honmani.reader.ui.progress

import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.KanjiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyGridTest {
    @Test
    fun everyMetKanjiLightsUpOnceAtItsPlace() {
        val states = List(200) { KanjiState.entries[it % 4] }
        val order = SkyGrid.lightOrder(states)
        assertEquals(listOf(KanjiState.MET, KanjiState.LEARNING, KanjiState.KNOWN), order.map { it.first })
        for ((state, places) in order) assertEquals(states.indices.filter { states[it] == state }, places.sorted())
        assertEquals("the same sky each time", order, SkyGrid.lightOrder(states))
        assertTrue(SkyGrid.lightOrder(List(5) { KanjiState.UNSEEN }).isEmpty())
    }

    @Test
    fun itFitsNarrowAndWideCards() {
        for (width in listOf(100, 280, 320, 360, 600, 1_200)) {
            val columns = SkyGrid.columns(width.dp, 2_136)
            assertTrue("$width: $columns", columns in 27..123)
            assertTrue("$width: the last row is nearly full", (2_136 - 1) % columns + 1 > columns * 0.7)
        }
    }
}
