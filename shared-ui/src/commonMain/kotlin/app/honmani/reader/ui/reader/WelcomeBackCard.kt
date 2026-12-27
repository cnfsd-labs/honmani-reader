package app.honmani.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.WelcomeBack
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.welcome_back
import app.honmani.reader.sharedui.resources.welcome_back_days
import app.honmani.reader.sharedui.resources.welcome_back_words
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Over a book opened again after days: the last sentence something was looked up in, and the last
 * words. Goes with a tap, with the first page turned ([position] changes, or is told
 * for the first time and is not where the book was left, [stored]), or when [hidden].
 */
@Composable
fun WelcomeBackCard(bookId: Long?, shown: Boolean, position: Long?, stored: Long?, hidden: Boolean, modifier: Modifier = Modifier) {
    val container = LocalHonmaniContainer.current
    var recall by remember(bookId) { mutableStateOf<WelcomeBack?>(null) }
    var open by remember(bookId) { mutableStateOf(false) }
    var openedAt by remember(bookId) { mutableStateOf<Long?>(null) }
    LaunchedEffect(bookId, shown) {
        if (!shown || bookId == null) {
            open = false
            return@LaunchedEffect
        }
        recall = container.welcomeBack(bookId)
        // The page first, then what was on it.
        delay(500)
        open = recall != null
    }
    LaunchedEffect(position, open) {
        if (!open) return@LaunchedEffect
        val from = openedAt
        if (from == null) openedAt = position ?: stored else if (position != null && position != from) open = false
    }
    val motion = LocalMotionEnabled.current
    AnimatedVisibility(
        visible = open && !hidden,
        enter = if (motion) fadeIn() + slideInVertically { it / 3 } else EnterTransition.None,
        exit = if (motion) fadeOut() + slideOutVertically { it / 3 } else ExitTransition.None,
        modifier = modifier,
    ) {
        recall?.let { Recall(it, onClose = { open = false }) }
    }
}

@Composable
internal fun Recall(recall: WelcomeBack, onClose: () -> Unit) {
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        onClick = onClose,
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (LocalEInk.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        shadowElevation = if (LocalEInk.current) 0.dp else 6.dp,
        modifier = Modifier.padding(16.dp).widthIn(max = 480.dp).fillMaxWidth(),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(Res.string.welcome_back), style = MaterialTheme.typography.titleMedium)
                    Text(
                        pluralStringResource(Res.plurals.welcome_back_days, recall.days, recall.days),
                        style = MaterialTheme.typography.bodySmall,
                        color = soft,
                    )
                }
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_close), tint = soft)
            }
            if (recall.sentence.isNotEmpty()) {
                Text(
                    recall.sentence,
                    style = MaterialTheme.typography.bodyLarge.ja(),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(Res.string.welcome_back_words), style = MaterialTheme.typography.labelMedium, color = soft)
                for (word in recall.words) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            word.expression,
                            style = MaterialTheme.typography.bodyLarge.ja(),
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            modifier = Modifier.alignByBaseline(),
                        )
                        Text(
                            word.gloss,
                            style = MaterialTheme.typography.bodySmall,
                            color = soft,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.alignByBaseline().weight(1f),
                        )
                    }
                }
            }
        }
    }
}
