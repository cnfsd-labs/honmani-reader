package app.honmani.reader.ui.words

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_clear_selection
import app.honmani.reader.sharedui.resources.action_delete
import app.honmani.reader.sharedui.resources.action_mark_learned
import app.honmani.reader.sharedui.resources.action_mark_learning
import app.honmani.reader.sharedui.resources.action_more_options
import app.honmani.reader.sharedui.resources.ic_hidden
import app.honmani.reader.sharedui.resources.ic_pause
import app.honmani.reader.sharedui.resources.ic_select_all
import app.honmani.reader.sharedui.resources.ic_star_border
import app.honmani.reader.sharedui.resources.library_selected
import app.honmani.reader.sharedui.resources.review_ask_on
import app.honmani.reader.sharedui.resources.review_start_over
import app.honmani.reader.sharedui.resources.review_suspend
import app.honmani.reader.sharedui.resources.word_label_ignore
import app.honmani.reader.sharedui.resources.words_select_all
import app.honmani.reader.sharedui.resources.words_star_many
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Replaces the filter row while words are picked: how many, and what to do with them. Learning
 * words can be moved to Known; Known words back to Learning ([canMoveBack] when a picked one can).
 */
@Composable
internal fun WordsSelectionBar(
    count: Int,
    filter: WordFilter,
    canMoveBack: Boolean,
    onClear: () -> Unit,
    onSelectAll: () -> Unit,
    onMarkLearned: () -> Unit,
    onMarkLearning: () -> Unit,
    onIgnore: () -> Unit,
    /** Null for a list that is not reviewed. */
    onDontReview: (() -> Unit)?,
    onAskOn: () -> Unit,
    onStartOver: () -> Unit,
    onStar: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape)
            .padding(horizontal = 4.dp),
    ) {
        IconButton(onClick = onClear) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_clear_selection))
        }
        val label = pluralStringResource(Res.plurals.library_selected, count, count)
        // The number alone when the words don't fit (large text).
        var compact by remember(label) { mutableStateOf(false) }
        Text(
            text = if (compact) count.toString() else label,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!compact && it.hasVisualOverflow) compact = true },
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp)
                .semantics {
                    contentDescription = label
                    liveRegion = LiveRegionMode.Polite
                },
        )
        if (filter == WordFilter.LEARNING) {
            IconButton(onClick = onMarkLearned) {
                Icon(Icons.Filled.Check, contentDescription = stringResource(Res.string.action_mark_learned))
            }
        } else {
            IconButton(onClick = onMarkLearning, enabled = canMoveBack) {
                Icon(Icons.Filled.Refresh, contentDescription = stringResource(Res.string.action_mark_learning))
            }
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(Res.string.action_delete),
                tint = MaterialTheme.colorScheme.error,
            )
        }
        var more by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { more = true }) { Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.action_more_options)) }
            DropdownMenu(expanded = more, onDismissRequest = { more = false }, shape = RoundedCornerShape(24.dp), containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                @Composable
                fun Item(text: StringResource, icon: Painter, onClick: () -> Unit) = DropdownMenuItem(
                    text = { Text(stringResource(text), style = MaterialTheme.typography.bodyLarge) },
                    leadingIcon = { Icon(icon, contentDescription = null) },
                    onClick = {
                        more = false
                        onClick()
                    },
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                if (onDontReview != null) {
                    Item(Res.string.review_ask_on, rememberVectorPainter(Icons.Filled.DateRange), onAskOn)
                    Item(Res.string.review_start_over, rememberVectorPainter(Icons.Filled.Refresh), onStartOver)
                    Item(Res.string.review_suspend, painterResource(Res.drawable.ic_pause), onDontReview)
                }
                Item(Res.string.words_star_many, painterResource(Res.drawable.ic_star_border), onStar)
                Item(Res.string.word_label_ignore, painterResource(Res.drawable.ic_hidden), onIgnore)
            }
        }
        // Last, where the menu stands until words are picked: a tap meant for that does no harm.
        IconButton(onClick = onSelectAll) {
            Icon(painterResource(Res.drawable.ic_select_all), contentDescription = stringResource(Res.string.words_select_all))
        }
    }
}
