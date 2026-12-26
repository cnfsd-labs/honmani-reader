package app.honmani.reader.ui.library

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.stats.Milestone
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_dismiss
import app.honmani.reader.ui.progress.MilestoneStamp
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionBounce
import app.honmani.reader.ui.theme.motionTween
import app.honmani.reader.ui.theme.petals
import app.honmani.reader.ui.theme.rememberCelebration
import org.jetbrains.compose.resources.stringResource

/**
 * A milestone or level-up, as a card sliding in at the top of the screen. It takes no focus and
 * has no scrim, so the screen below stays usable; the owner hides it after a few seconds. A tap
 * calls [onOpen]; a swipe sideways calls [onDismiss].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MomentBanner(
    text: String?,
    /** The milestone whose stamp is set beside [text], as if stamped just now. */
    milestone: Milestone?,
    actionLabel: String,
    onOpen: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val motionOn = LocalMotionEnabled.current
    val dismissLabel = stringResource(Res.string.action_dismiss)
    // The text stays while the banner slides out; a fresh id resets swipe state whenever a banner appears.
    var lastText by remember { mutableStateOf(text.orEmpty()) }
    var lastMilestone by remember { mutableStateOf(milestone) }
    var wasVisible by remember { mutableStateOf(false) }
    var bannerId by remember { mutableIntStateOf(0) }
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    if (text != null) {
        if (!wasVisible || text != lastText) bannerId++
        lastText = text
        lastMilestone = milestone
        wasVisible = true
    } else {
        wasVisible = false
    }
    AnimatedVisibility(
        visible = text != null,
        modifier = modifier,
        enter = if (motionOn) {
            slideInVertically(motionBounce()) { -it } + fadeIn(motionTween(120))
        } else {
            EnterTransition.None
        },
        exit = if (motionOn) slideOutVertically(motionTween(180)) { -it } + fadeOut(motionTween(180)) else ExitTransition.None,
    ) {
        androidx.compose.runtime.key(bannerId) {
            val swipe = rememberSwipeToDismissBoxState(
                confirmValueChange = { value ->
                    if (value != SwipeToDismissBoxValue.Settled) currentOnDismiss()
                    true
                },
            )
            SwipeToDismissBox(
                state = swipe,
                backgroundContent = {},
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .petals(rememberCelebration(start = true), reach = 180.dp, count = 28, from = Offset(0.08f, 0.5f)),
            ) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = actionLabel, onClick = onOpen)
                        // Swiping away has no equivalent for screen readers and switch access.
                        .semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(dismissLabel) {
                                    onDismiss()
                                    true
                                },
                            )
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    ) {
                        lastMilestone?.let { MilestoneStamp(it, fresh = true, modifier = Modifier.clearAndSetSemantics {}.size(52.dp)) }
                        Text(
                            lastText,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        }
    }
}
