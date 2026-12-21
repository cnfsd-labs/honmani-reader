package app.honmani.reader.sharedui.platform

import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable

@Composable
actual fun rememberPlatformAnimatorScale(): Float = 1f

@Composable
actual fun platformDynamicColorScheme(darkTheme: Boolean): ColorScheme? = null
