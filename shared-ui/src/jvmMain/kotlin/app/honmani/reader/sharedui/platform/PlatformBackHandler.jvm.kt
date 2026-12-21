package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable

@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) {
    // Desktop handles Escape and window navigation explicitly via keyboard shortcuts.
}
