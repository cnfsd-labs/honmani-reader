package app.honmani.reader.ui

import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier

/** A [SnackbarHost] whose banners can also be dismissed by swiping left or right. */
@Composable
fun SwipeableSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    SnackbarHost(hostState = hostState, modifier = modifier) { data ->
        key(data) {
            val state = rememberSwipeToDismissBoxState()
            LaunchedEffect(state.currentValue) {
                if (state.currentValue != SwipeToDismissBoxValue.Settled) data.dismiss()
            }
            SwipeToDismissBox(
                state = state,
                backgroundContent = {},
            ) {
                // Beside a long text the button leaves it a column of three words.
                Snackbar(snackbarData = data, actionOnNewLine = data.visuals.actionLabel != null && data.visuals.message.length > LONG_TEXT)
            }
        }
    }
}

/** About two lines on a phone. */
private const val LONG_TEXT = 80
