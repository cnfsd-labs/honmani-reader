package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    val handler = remember { BackHandlers.Handler(enabled, onBack) }
    SideEffect {
        handler.enabled = enabled
        handler.onBack = onBack
    }
    DisposableEffect(handler) {
        BackHandlers.add(handler)
        onDispose { BackHandlers.remove(handler) }
    }
}
