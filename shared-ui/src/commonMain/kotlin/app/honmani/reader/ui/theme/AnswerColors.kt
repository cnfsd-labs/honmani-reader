package app.honmani.reader.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs

/** The green of "Got it" where the accent can't tell it from "Forgot". */
private val GOT_IT = Color(0xFF43A047)

/** Closer than this on the colour wheel, in degrees, two colours look alike beside each other. */
private const val ALIKE = 35f

/** Greyer than this, a colour is no red whatever its hue. */
private const val GREY = 0.15f

/** Whether the accent of [colors] looks like its red for mistakes. */
fun accentLooksWrong(colors: ColorScheme): Boolean {
    val accent = colors.primary
    if (maxOf(accent.red, accent.green, accent.blue) - minOf(accent.red, accent.green, accent.blue) < GREY) return false
    val apart = abs(hueOf(accent) - hueOf(colors.error))
    return minOf(apart, 360f - apart) < ALIKE
}

/**
 * The colours of "Got it" where only colour tells it from "Forgot" (the swiped card, the history): the accent's,
 * or with a red accent (also pink and orange) green ones. The buttons differ by shape and keep the accent.
 */
@Composable
fun gotItColors(): ColorScheme {
    val colors = MaterialTheme.colorScheme
    if (LocalEInk.current) return colors
    return remember(colors) { if (accentLooksWrong(colors)) accentColorScheme(GOT_IT, darkTheme = colors.surface.luminance() < 0.5f) else colors }
}
