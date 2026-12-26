package app.honmani.reader.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import app.honmani.reader.ui.theme.motionSpatial

/**
 * Follows a shelf's scrolling so what floats over it can move aside: [tucked] while the reader
 * looks further down, false again as soon as they scroll back up a little.
 */
internal class TuckAway(private val slop: Float) : NestedScrollConnection {
    var tucked by mutableStateOf(false)
        private set
    private var moved = 0f

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        scrolled(consumed.y)
        return Offset.Zero
    }

    /** [delta] as nested scrolling tells it: negative while looking further down. */
    fun scrolled(delta: Float) {
        if (delta == 0f) return
        // A change of direction starts counting anew.
        moved = if ((delta < 0) == (moved < 0)) moved + delta else delta
        if (moved <= -slop) tucked = true else if (moved >= slop) tucked = false
    }

    /** Back in view: the shelf changed and may be too short to scroll. */
    fun show() {
        tucked = false
        moved = 0f
    }
}

/** Slides out to the right while [tucked]; the space stays, so nothing under it moves. */
@Composable
internal fun Modifier.tucksAway(tucked: Boolean): Modifier {
    val away = animateFloatAsState(if (tucked) 1f else 0f, motionSpatial(), label = "tuck away")
    return graphicsLayer {
        translationX = size.width * away.value
        alpha = 1f - away.value.coerceIn(0f, 1f)
    }
}

@Composable
internal fun rememberTuckAway(slop: Float): TuckAway = remember(slop) { TuckAway(slop) }
