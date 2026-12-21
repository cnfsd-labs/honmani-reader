package app.honmani.reader.sharedui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

/** System animation duration scale (`0f` disables animations; `1f` normal). */
@Composable
expect fun rememberPlatformAnimatorScale(): Float

/** Returns a platform dynamic colour scheme (Material You on Android 12+), or null elsewhere. */
@Composable
expect fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme?
