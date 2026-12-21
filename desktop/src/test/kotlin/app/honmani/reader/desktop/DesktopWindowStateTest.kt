package app.honmani.reader.desktop

import app.honmani.reader.platform.FileKeyValueStore
import java.awt.Rectangle
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DesktopWindowStateTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun returnsDefaultsWhenEmpty() {
        val store = FileKeyValueStore(File(tempFolder.root, "device.json"))
        val state = DesktopWindowState(store)

        val bounds = state.load()

        assertEquals(DesktopWindowState.DEFAULT_WIDTH, bounds.width)
        assertEquals(DesktopWindowState.DEFAULT_HEIGHT, bounds.height)
        assertNull(bounds.x)
        assertNull(bounds.y)
        assertFalse(bounds.maximized)
    }

    @Test
    fun roundTripsSavedBoundsAndMaximizedFlag() {
        val file = File(tempFolder.root, "device-roundtrip.json")
        val saved = SavedWindowBounds(width = 1440, height = 900, x = 120, y = 80, maximized = true)
        DesktopWindowState(FileKeyValueStore(file)).save(saved)

        val reloaded = DesktopWindowState(FileKeyValueStore(file)).load()

        assertEquals(saved, reloaded)
        assertTrue(reloaded.maximized)
    }

    @Test
    fun clampsTinyNegativeAndOversizedDimensions() {
        val store = FileKeyValueStore(File(tempFolder.root, "device-clamp.json"))
        val state = DesktopWindowState(store)

        // Tiny positive sizes clamp to minimum (800x600)
        state.save(SavedWindowBounds(width = 200, height = 100, x = 50, y = 40, maximized = false))
        val tiny = state.load()
        assertEquals(DesktopWindowState.MIN_WIDTH, tiny.width)
        assertEquals(DesktopWindowState.MIN_HEIGHT, tiny.height)
        assertEquals(50, tiny.x)
        assertEquals(40, tiny.y)

        // Negative or zero sizes fall back to defaults (1280x820)
        store.edit {
            putInt("desktop_window_width", -500)
            putInt("desktop_window_height", 0)
        }
        val negative = state.load()
        assertEquals(DesktopWindowState.DEFAULT_WIDTH, negative.width)
        assertEquals(DesktopWindowState.DEFAULT_HEIGHT, negative.height)

        // Absurdly huge sizes clamp to max bounds, and off-screen positions are discarded
        state.save(SavedWindowBounds(width = 99_999, height = 88_888, x = -99_999, y = 99_999, maximized = false))
        val huge = state.load()
        assertEquals(DesktopWindowState.MAX_WIDTH, huge.width)
        assertEquals(DesktopWindowState.MAX_HEIGHT, huge.height)
        assertNull(huge.x)
        assertNull(huge.y)
    }

    @Test
    fun aWindowOnAnUnpluggedMonitorIsNotReachable() {
        val laptop = Rectangle(0, 0, 1920, 1080)
        val left = Rectangle(-1920, 0, 1920, 1080)
        assertTrue(DesktopWindowState.isReachable(-1800, 100, 1280, listOf(laptop, left)))
        assertFalse(DesktopWindowState.isReachable(-1800, 100, 1280, listOf(laptop)))
        // Partly off the edge is where some people put it.
        assertTrue(DesktopWindowState.isReachable(1700, 900, 1280, listOf(laptop)))
        assertTrue(DesktopWindowState.isReachable(-8, -8, 1280, listOf(laptop)))
        assertTrue(DesktopWindowState.isReachable(-1800, 100, 1280, emptyList()))
    }
}
