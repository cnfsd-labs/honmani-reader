package app.honmani.reader.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.padding
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_dismiss
import org.jetbrains.compose.resources.stringResource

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
                MessageBar(data)
            }
        }
    }
}

/** A [SnackbarHost] whose longer messages stand in the middle of their box ([MessageBar]). */
@Composable
fun MessageHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    SnackbarHost(hostState = hostState, modifier = modifier) { MessageBar(it) }
}

/**
 * Material's snackbar with room under a text of three lines and more: it places the first line at a
 * fixed height and ends the box right under the last one, so the text stood too low.
 */
@Composable
private fun MessageBar(data: SnackbarData) {
    val visuals = data.visuals
    // Beside a long text the button leaves it a column of three words.
    val buttonBelow = visuals.actionLabel != null && visuals.message.length > LONG_TEXT
    Snackbar(
        modifier = Modifier.padding(12.dp),
        actionOnNewLine = buttonBelow,
        action = visuals.actionLabel?.let { label ->
            {
                TextButton(onClick = data::performAction, colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)) { Text(label) }
            }
        },
        dismissAction = if (!visuals.withDismissAction) null else {
            { IconButton(onClick = data::dismiss) { Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_dismiss)) } }
        },
    ) {
        Text(
            visuals.message,
            modifier = if (buttonBelow) Modifier else Modifier.layout { measurable, constraints ->
                val text = measurable.measure(constraints)
                val room = if (text.height > TWO_LINES.roundToPx()) UNDER_LONG_TEXT.roundToPx() else 0
                layout(text.width, text.height + room) { text.placeRelative(0, 0) }
            },
        )
    }
}

/** More than two lines of the message's 20 sp, whatever the font size setting. */
private val TWO_LINES = 50.sp

/** What Material leaves above the text beyond what it leaves below. */
private val UNDER_LONG_TEXT = 9.dp

/** About two lines on a phone. */
private const val LONG_TEXT = 80
