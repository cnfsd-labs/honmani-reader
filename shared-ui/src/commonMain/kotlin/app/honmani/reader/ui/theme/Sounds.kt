package app.honmani.reader.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.honmani.reader.audio.UiSound
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import kotlinx.coroutines.flow.Flow

/** Collects [flow] only while the screen is resumed, so backgrounded or returning screens never play. */
@Composable
fun CollectSounds(flow: Flow<UiSound>) {
    val uiSounds = LocalHonmaniContainer.current.uiSounds
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(flow, lifecycle, uiSounds) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            flow.collect(uiSounds::play)
        }
    }
}
