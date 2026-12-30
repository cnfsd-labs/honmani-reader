package app.honmani.reader.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.KanjiMap
import app.honmani.reader.data.words.KanjiState
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import kotlin.random.Random

/** One dot for each everyday kanji, first school year first: the more of them shine, the better the reader knows them. */
@Composable
internal fun KanjiSky(map: KanjiMap, modifier: Modifier = Modifier) {
    val states = remember(map) { map.groups.filter { it.grade != null }.flatMap { group -> group.kanji.map { it.state } } }
    val colors = KanjiState.entries.associateWith { skyColor(it) }
    val color: (KanjiState) -> Color = colors::getValue
    // They light up once when the page is first seen, not on every way back to it.
    var lit by rememberSaveable { mutableStateOf(false) }
    val motion = LocalMotionEnabled.current
    val shine = remember { Animatable(if (lit || !motion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (shine.value < 1f) shine.animateTo(1f, tween(1_400, delayMillis = 150, easing = LinearOutSlowInEasing))
        lit = true
    }
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics {}) {
        val columns = SkyGrid.columns(maxWidth, states.size)
        val cell = maxWidth / columns
        val rows = (states.size + columns - 1) / columns
        Spacer(
            Modifier.fillMaxWidth().height(cell * rows).drawWithCache {
                val step = size.width / columns
                val sky = SkyGrid.lightOrder(states).map { (state, places) ->
                    state to places.map { Offset((it % columns + 0.5f) * step, (it / columns + 0.5f) * step) }
                }
                val all = states.indices.map { Offset((it % columns + 0.5f) * step, (it / columns + 0.5f) * step) }
                onDrawBehind {
                    val part = shine.value
                    drawPoints(all, PointMode.Points, color(KanjiState.UNSEEN), step * 0.5f, StrokeCap.Round)
                    for ((state, dots) in sky) {
                        // The better known, the bigger: the difference shows without the colour too.
                        val width = step * when (state) { KanjiState.KNOWN -> 0.86f; KanjiState.LEARNING -> 0.74f; else -> 0.62f }
                        val shown = (dots.size * part).toInt()
                        if (shown > 0) drawPoints(dots.subList(0, shown), PointMode.Points, color(state), width, StrokeCap.Round)
                    }
                }
            },
        )
    }
}

internal object SkyGrid {
    /**
     * Small enough that all [count] of them fit on a card, large enough to tell the dots apart. Of
     * the widths that do, the one whose last row is the fullest: no dot is left on its own.
     */
    fun columns(width: Dp, count: Int): Int {
        val ideal = (width / 5.5.dp).toInt().coerceIn(30, 120)
        return (ideal - 3..ideal + 3).maxBy { ((count - 1) % it + 1f) / it }
    }

    /** The places of the kanji met, by state, in the scattered order in which they light up. */
    fun lightOrder(states: List<KanjiState>): List<Pair<KanjiState, List<Int>>> {
        val places = states.indices.groupBy { states[it] }
        return listOf(KanjiState.MET, KanjiState.LEARNING, KanjiState.KNOWN).mapNotNull { state -> places[state]?.let { state to it.shuffled(Random(7)) } }
    }
}

/** The colour of a kanji's dot. */
@Composable
internal fun skyColor(state: KanjiState): Color {
    val colors = MaterialTheme.colorScheme
    val eInk = LocalEInk.current
    return when (state) {
        KanjiState.KNOWN -> if (eInk) colors.onSurface else colors.primary
        KanjiState.LEARNING -> if (eInk) colors.onSurface.copy(alpha = 0.55f) else colors.primary.copy(alpha = 0.6f)
        KanjiState.MET -> if (eInk) colors.onSurface.copy(alpha = 0.35f) else colors.primary.copy(alpha = 0.32f)
        KanjiState.UNSEEN -> colors.surfaceContainerHighest
    }
}
