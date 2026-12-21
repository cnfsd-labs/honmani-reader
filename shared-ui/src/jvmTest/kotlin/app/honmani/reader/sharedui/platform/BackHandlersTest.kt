package app.honmani.reader.sharedui.platform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackHandlersTest {
    @Test
    fun theLastEnabledHandlerGetsIt() {
        val calls = mutableListOf<String>()
        val book = BackHandlers.Handler(true) { calls += "book" }
        val panel = BackHandlers.Handler(true) { calls += "panel" }
        BackHandlers.add(book)
        BackHandlers.add(panel)
        try {
            assertTrue(BackHandlers.back())
            panel.enabled = false
            assertTrue(BackHandlers.back())
            BackHandlers.remove(panel)
            assertTrue(BackHandlers.back())
        } finally {
            BackHandlers.remove(book)
            BackHandlers.remove(panel)
        }
        assertEquals(listOf("panel", "book", "book"), calls)
        assertFalse(BackHandlers.back())
    }
}
