package app.honmani.reader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionSpring

/**
 * A progress bar without Material's dot at the end of the track (distracting next to the text).
 * It glides to its value when that changes, and grows from empty when it appears, unless [growIn]
 * is off (rows of a long list, which appear again with every scroll). Jumps when animations are off.
 */
@Composable
fun ProgressBar(progress: () -> Float, modifier: Modifier = Modifier, growIn: Boolean = true) {
    val motion = LocalMotionEnabled.current
    var appeared by remember { mutableStateOf(!growIn || !motion) }
    LaunchedEffect(Unit) { appeared = true }
    val shown by animateFloatAsState(
        targetValue = if (appeared) progress() else 0f,
        animationSpec = motionSpring(),
        label = "progress",
    )
    LinearProgressIndicator(progress = { shown }, modifier = modifier, drawStopIndicator = {})
}

/** A slider with [PlainTrack]; its value is the caller's, as with Material's own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlainSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
) {
    val state = remember(valueRange) { SliderState(value, 0, valueRange) }
    state.value = value
    Slider(
        state = state,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        track = { PlainTrack(it, enabled) },
    )
}

/** A slider's track without Material's dot at its end, which looks like a value of its own. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlainTrack(state: SliderState, enabled: Boolean = true) {
    SliderDefaults.Track(sliderState = state, enabled = enabled, drawStopIndicator = null)
}
