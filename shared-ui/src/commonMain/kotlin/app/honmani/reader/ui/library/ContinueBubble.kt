package app.honmani.reader.ui.library

import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_dismiss
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.library_continue_listening
import app.honmani.reader.sharedui.resources.library_continue_reading
import app.honmani.reader.sharedui.resources.library_progress
import app.honmani.reader.ui.reader.BookPlace
import app.honmani.reader.ui.theme.motionSpatial
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * One tap back into the book read last, while it is being read: a bubble at the right, under
 * the thumb, as wide as its title needs, up to the screen's width (480 dp at most).
 */
@Composable
internal fun ContinueBubble(book: LibraryBook, listening: Boolean, onOpen: () -> Unit, onDismiss: () -> Unit) {
    ContinueBubble(
        cover = { Cover(book, corner = 4.dp) },
        label = stringResource(if (listening) Res.string.library_continue_listening else Res.string.library_continue_reading),
        title = book.title,
        detail = stringResource(Res.string.library_progress, BookPlace.percent(book.progress).let { if (book.progress > 0f) it.coerceIn(1, 99) else it }),
        listening = listening,
        onOpen = onOpen,
        onDismiss = onDismiss,
    )
}

@Composable
internal fun ContinueBubble(
    cover: @Composable () -> Unit,
    label: String,
    title: String,
    detail: String,
    listening: Boolean = false,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
) {
    // Swiped to the right far enough (or flung), it slides off and stays away; otherwise it springs back.
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    val dismissAt = width * DISMISS_FRACTION
    val drag = rememberDraggableState { delta -> offset = (offset + delta).coerceAtLeast(0f) }
    val settle = motionSpatial<Float>()
    val dismissLabel = stringResource(Res.string.action_dismiss)
    Row(
        horizontalArrangement = Arrangement.End,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 2.dp),
    ) {
        Surface(
            onClick = onOpen,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            shape = CircleShape,
            shadowElevation = 4.dp,
            modifier = Modifier
                .widthIn(max = 480.dp)
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(dismissLabel) {
                            onDismiss()
                            true
                        },
                    )
                }
                .onSizeChanged { width = it.width }
                .offset { IntOffset(offset.roundToInt(), 0) }
                .graphicsLayer { alpha = 1f - (offset / (width.coerceAtLeast(1) * 1.2f)).coerceIn(0f, 1f) }
                .draggable(
                    state = drag,
                    orientation = Orientation.Horizontal,
                    onDragStopped = { velocity ->
                        if (offset > dismissAt || velocity > FLING_VELOCITY) {
                            animate(offset, width * 1.5f, initialVelocity = maxOf(velocity, 0f), animationSpec = settle) { value, _ ->
                                offset = value.coerceAtLeast(0f)
                            }
                            onDismiss()
                        } else if (offset > 0f) {
                            animate(offset, 0f, initialVelocity = velocity.coerceAtLeast(0f), animationSpec = settle) { value, _ ->
                                offset = value.coerceAtLeast(0f)
                            }
                        }
                    },
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 14.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
            ) {
                Box(modifier = Modifier.width(24.dp)) { cover() }
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    BookTitle(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                }
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelMedium,
                )
                if (listening) Icon(painterResource(Res.drawable.ic_listen), contentDescription = null)
                else Icon(Icons.Filled.PlayArrow, contentDescription = null)
            }
        }
    }
}

private const val DISMISS_FRACTION = 0.4f

/** How long a milestone or level banner stays. */
internal const val BANNER_MS = 5_000L

/** After this long a banner has been read, also when the library is left while it shows. */
internal const val BANNER_READ_MS = 1_500L

/** Pixels per second; a quick flick to the right dismisses from any distance. */
private const val FLING_VELOCITY = 1_500f
