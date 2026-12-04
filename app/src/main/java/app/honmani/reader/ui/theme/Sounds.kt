package app.honmani.reader.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.audio.UiSound
import kotlinx.coroutines.flow.Flow

/** Collects [flow] only while the screen is resumed, so backgrounded or returning screens never play. */
@Composable
fun CollectSounds(flow: Flow<UiSound>) {
    val appContext = LocalContext.current.applicationContext
    val uiSounds = remember(appContext) { (appContext as HonmaniApplication).container.uiSounds }
    val lifecycle = LocalLifecycleOwner.current
    LaunchedEffect(flow, lifecycle, uiSounds) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            flow.collect(uiSounds::play)
        }
    }
}
