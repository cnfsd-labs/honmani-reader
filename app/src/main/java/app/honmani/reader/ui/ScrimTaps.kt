package app.honmani.reader.ui

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput

/**
 * A tap on this backdrop calls [onTap] (closes the lookup panel in front of it, as one beside a dialog does).
 * Plain pointer input rather than `clickable`: a clickable backdrop would be one big button to a screen
 * reader that swallows the panel's text; screen-reader users close the panel with its close button or back.
 */
fun Modifier.dismissOnTap(onTap: () -> Unit): Modifier = pointerInput(onTap) { detectTapGestures { onTap() } }

/** Keeps taps on a panel from reaching the [dismissOnTap] backdrop behind it, without click semantics. */
fun Modifier.keepTaps(): Modifier = pointerInput(Unit) { detectTapGestures { } }
