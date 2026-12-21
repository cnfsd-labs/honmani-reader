package app.honmani.reader.desktop

import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.WindowState
import app.honmani.reader.platform.KeyValueStore
import java.awt.GraphicsEnvironment
import java.awt.Rectangle

/** Persisted desktop window dimensions, position, and maximization state (in dp). */
data class SavedWindowBounds(
    val width: Int = DesktopWindowState.DEFAULT_WIDTH,
    val height: Int = DesktopWindowState.DEFAULT_HEIGHT,
    val x: Int? = null,
    val y: Int? = null,
    val maximized: Boolean = false,
)

/**
 * Persists and restores the main desktop window geometry via `deviceStore` ([KeyValueStore]).
 *
 * Clamps restored dimensions to sane bounds (`800x600` minimum, `1280x820` default) so a
 * corrupt or off-screen preference never traps the window outside visible monitors.
 */
class DesktopWindowState(
    private val store: KeyValueStore,
) {
    fun load(): SavedWindowBounds {
        val rawWidth = if (store.contains(KEY_WIDTH)) store.getInt(KEY_WIDTH, DEFAULT_WIDTH) else DEFAULT_WIDTH
        val rawHeight = if (store.contains(KEY_HEIGHT)) store.getInt(KEY_HEIGHT, DEFAULT_HEIGHT) else DEFAULT_HEIGHT
        val width = clampWidth(rawWidth)
        val height = clampHeight(rawHeight)

        val hasPos = store.contains(KEY_X) && store.contains(KEY_Y)
        val rawX = if (hasPos) store.getInt(KEY_X, 0) else null
        val rawY = if (hasPos) store.getInt(KEY_Y, 0) else null
        val validPos = rawX != null && rawY != null &&
            rawX in MIN_COORD..MAX_COORD &&
            rawY in MIN_COORD..MAX_COORD

        val maximized = store.getBoolean(KEY_MAXIMIZED, false)
        return SavedWindowBounds(
            width = width,
            height = height,
            x = if (validPos) rawX else null,
            y = if (validPos) rawY else null,
            maximized = maximized,
        )
    }

    fun save(bounds: SavedWindowBounds) {
        val width = clampWidth(bounds.width)
        val height = clampHeight(bounds.height)
        val validPos = bounds.x != null && bounds.y != null &&
            bounds.x in MIN_COORD..MAX_COORD &&
            bounds.y in MIN_COORD..MAX_COORD
        store.edit {
            putInt(KEY_WIDTH, width)
            putInt(KEY_HEIGHT, height)
            putBoolean(KEY_MAXIMIZED, bounds.maximized)
            if (validPos) {
                putInt(KEY_X, bounds.x!!)
                putInt(KEY_Y, bounds.y!!)
            } else {
                remove(KEY_X)
                remove(KEY_Y)
            }
        }
    }

    fun saveFromCompose(state: WindowState) {
        val isMaximized = state.placement == WindowPlacement.Maximized
        val prev = load()
        val width = if (isMaximized) prev.width else state.size.width.value.toInt()
        val height = if (isMaximized) prev.height else state.size.height.value.toInt()
        val pos = state.position
        val (x, y) = if (!isMaximized && pos is WindowPosition.Absolute) {
            pos.x.value.toInt() to pos.y.value.toInt()
        } else {
            prev.x to prev.y
        }
        save(SavedWindowBounds(width = width, height = height, x = x, y = y, maximized = isMaximized))
    }

    fun toComposeWindowState(screens: List<Rectangle> = currentScreens()): WindowState {
        val saved = load()
        val position = if (saved.x != null && saved.y != null && isReachable(saved.x, saved.y, saved.width, screens)) {
            WindowPosition.Absolute(x = saved.x.dp, y = saved.y.dp)
        } else {
            WindowPosition.Aligned(Alignment.Center)
        }
        return WindowState(
            placement = if (saved.maximized) WindowPlacement.Maximized else WindowPlacement.Floating,
            position = position,
            size = DpSize(saved.width.dp, saved.height.dp),
        )
    }

    companion object {
        const val DEFAULT_WIDTH = 1280
        const val DEFAULT_HEIGHT = 820
        const val MIN_WIDTH = 800
        const val MIN_HEIGHT = 600
        const val MAX_WIDTH = 7680
        const val MAX_HEIGHT = 4320
        const val MIN_COORD = -4000
        const val MAX_COORD = 16000

        private const val KEY_WIDTH = "desktop_window_width"
        private const val KEY_HEIGHT = "desktop_window_height"
        private const val KEY_X = "desktop_window_x"
        private const val KEY_Y = "desktop_window_y"
        private const val KEY_MAXIMIZED = "desktop_window_maximized"

        /**
         * Whether enough of the title bar is on a screen to grab the window: the monitor it was last
         * on may be unplugged. True without any known [screens].
         */
        fun isReachable(x: Int, y: Int, width: Int, screens: List<Rectangle>): Boolean {
            val titleBar = Rectangle(x, y, width, TITLE_BAR_HEIGHT)
            return screens.isEmpty() || screens.any { screen ->
                val shown = screen.intersection(titleBar)
                shown.width >= MIN_TITLE_BAR_SHOWN && shown.height >= TITLE_BAR_HEIGHT / 2
            }
        }

        private fun currentScreens(): List<Rectangle> = runCatching {
            GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
        }.getOrDefault(emptyList())

        private const val TITLE_BAR_HEIGHT = 30
        private const val MIN_TITLE_BAR_SHOWN = 120

        fun clampWidth(raw: Int): Int =
            if (raw <= 0) DEFAULT_WIDTH else raw.coerceIn(MIN_WIDTH, MAX_WIDTH)

        fun clampHeight(raw: Int): Int =
            if (raw <= 0) DEFAULT_HEIGHT else raw.coerceIn(MIN_HEIGHT, MAX_HEIGHT)
    }
}
