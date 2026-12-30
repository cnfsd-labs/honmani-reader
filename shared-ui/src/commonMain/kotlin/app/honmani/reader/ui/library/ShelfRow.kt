package app.honmani.reader.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.ic_not_started
import app.honmani.reader.sharedui.resources.library_book_not_selected
import app.honmani.reader.sharedui.resources.library_book_selected
import app.honmani.reader.sharedui.resources.library_filter_finished
import app.honmani.reader.sharedui.resources.library_opening
import app.honmani.reader.sharedui.resources.library_progress
import app.honmani.reader.sharedui.resources.library_select_toggle
import app.honmani.reader.sharedui.resources.library_selection_details
import app.honmani.reader.ui.DifficultyBadge
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.onSecondaryClick
import app.honmani.reader.ui.reader.BookPlace
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** The shelf as a list: one column on a phone, more where long titles still fit. */
internal val ListColumns = GridCells.Adaptive(320.dp)

/** One line of the shelf shown as a list, for a book or a manga: a small cover, the whole title and how far it is read. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ShelfRow(
    title: String,
    detail: String?,
    /** 0 to 1 while it is being read; null before and after. */
    progress: Float?,
    finished: Boolean,
    difficulty: Int?,
    skill: Int?,
    onOpen: () -> Unit,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    opening: Boolean = false,
    selecting: Boolean = false,
    selected: Boolean = false,
    /** Marked for a moment: the one "Show" took the reader to. */
    highlighted: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
    cover: @Composable () -> Unit,
) {
    val state = when {
        selecting -> stringResource(if (selected) Res.string.library_book_selected else Res.string.library_book_not_selected)
        opening -> stringResource(Res.string.library_opening)
        progress != null -> stringResource(Res.string.library_progress, BookPlace.percent(progress).coerceIn(1, 99))
        else -> null
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (selected || highlighted) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (selecting) stringResource(Res.string.library_select_toggle) else null,
                onClick = onOpen,
                onLongClickLabel = stringResource(if (selecting) Res.string.library_select_toggle else Res.string.library_selection_details),
                onLongClick = onLongPress,
            )
            .onSecondaryClick(onLongPress)
            .semantics {
                if (selecting) this.selected = selected
                if (state != null) stateDescription = state
            }
            .padding(6.dp),
    ) {
        Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
            cover()
            if (opening) MotionSpinner()
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BookTitle(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            if (!detail.isNullOrEmpty()) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall.ja(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (progress != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProgressBar(progress = { progress }, modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(Res.string.library_progress, BookPlace.percent(progress).coerceIn(1, 99)),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        // The row's state says it already.
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
            }
        }
        if (difficulty != null) DifficultyBadge(difficulty, skill = skill)
        if (selecting && !selected) {
            // An empty circle to fill, whether finished or not: a finished one's tick would look chosen.
            Icon(
                painterResource(Res.drawable.ic_not_started),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        } else if (selected || finished) {
            Icon(
                Icons.Filled.CheckCircle,
                contentDescription = if (finished && !selected) stringResource(Res.string.library_filter_finished) else null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        }
        trailing()
    }
}
