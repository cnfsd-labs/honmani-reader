package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable

/** Intercepts the system back button on Android and Escape on desktop ([BackHandlers]). */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)
