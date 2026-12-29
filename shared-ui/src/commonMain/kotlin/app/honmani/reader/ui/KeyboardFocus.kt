package app.honmani.reader.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.distinctUntilChanged

/** Takes the focus from a search field when the reader puts the keyboard away with Back: without it a cursor went on blinking. */
@Composable
fun ClearFocusWithKeyboard() {
    val focusManager = LocalFocusManager.current
    OnKeyboardAway { focusManager.clearFocus() }
}

/** Runs [action] when the keyboard goes away over this window: Back takes it away before any screen hears of it. */
@Composable
fun OnKeyboardAway(action: () -> Unit) {
    val current by rememberUpdatedState(action)
    val keyboard = WindowInsets.ime
    val density = LocalDensity.current
    val window = LocalWindowInfo.current
    LaunchedEffect(keyboard, density, window) {
        var shown = false
        snapshotFlow { keyboard.getBottom(density) > 0 }.distinctUntilChanged().collect {
            // Not when a dialog or another app takes the keyboard.
            if (shown && !it && window.isWindowFocused) current()
            shown = it
        }
    }
}
