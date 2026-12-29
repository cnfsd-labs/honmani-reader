package app.honmani.reader.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import kotlinx.coroutines.flow.distinctUntilChanged

/** Takes the focus from a search field when the reader puts the keyboard away with Back: without it a cursor went on blinking. */
@Composable
fun ClearFocusWithKeyboard() {
    val focusManager = LocalFocusManager.current
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    LaunchedEffect(keyboard, density, focusManager) {
        var shown = false
        snapshotFlow { keyboard.getBottom(density) > 0 }.distinctUntilChanged().collect {
            if (shown && !it) focusManager.clearFocus()
            shown = it
        }
    }
}
