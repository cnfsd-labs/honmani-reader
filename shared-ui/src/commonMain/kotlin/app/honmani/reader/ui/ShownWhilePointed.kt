package app.honmani.reader.ui

import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha

/**
 * With a mouse: visible only while the pointer or the keyboard is on the card [of] belongs to, so a shelf is not
 * full of menu buttons. It keeps its place, and a screen reader still finds it.
 */
@Composable
internal fun Modifier.shownWhilePointed(of: InteractionSource): Modifier {
    val hovered by of.collectIsHoveredAsState()
    val focused by of.collectIsFocusedAsState()
    return alpha(if (hovered || focused) 1f else 0f)
}
