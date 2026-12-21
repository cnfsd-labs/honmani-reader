package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable

/** Intercepts the system back button on Android; no-op on desktop. */
@Composable
expect fun PlatformBackHandler(enabled: Boolean = true, onBack: () -> Unit)
