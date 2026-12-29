package app.honmani.reader.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.settings.ShelfStacks
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.library_book_not_selected
import app.honmani.reader.sharedui.resources.library_book_selected
import app.honmani.reader.sharedui.resources.library_progress
import app.honmani.reader.sharedui.resources.library_select_toggle
import app.honmani.reader.sharedui.resources.library_stack_books
import app.honmani.reader.sharedui.resources.library_stack_finished
import app.honmani.reader.sharedui.resources.library_stack_apart
import app.honmani.reader.sharedui.resources.library_stack_read
import app.honmani.reader.sharedui.resources.library_stack_read_volume
import app.honmani.reader.sharedui.resources.library_stack_volume
import app.honmani.reader.sharedui.resources.library_stacks
import app.honmani.reader.sharedui.resources.library_stacks_all
import app.honmani.reader.sharedui.resources.library_stacks_folders
import app.honmani.reader.sharedui.resources.library_stacks_off
import app.honmani.reader.ui.onSecondaryClick
import app.honmani.reader.ui.reader.BookPlace
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.pressScale
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Several books as one cover, the current one, on the edges of two more: how many there are stands on it, where the reader is below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StackCard(
    stack: ShelfItem.Stack,
    selecting: Boolean,
    /** All its books are selected. */
    selected: Boolean,
    onOpen: () -> Unit,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    val count = pluralStringResource(Res.plurals.library_stack_books, stack.books.size, stack.books.size)
    val picked = stringResource(if (selected) Res.string.library_book_selected else Res.string.library_book_not_selected)
    val percent = stack.percent
    Column(
        modifier = modifier
            .combinedClickable(
                interactionSource = interactions,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = if (selecting) onSelect else onOpen,
                onLongClickLabel = stringResource(Res.string.library_select_toggle),
                onLongClick = onSelect,
            )
            .onSecondaryClick(onSelect)
            .semantics { stateDescription = if (selecting) picked else count },
    ) {
        Box(Modifier.pressScale(interactions)) {
            StackedCover(stack, edge = 5.dp, corner = 10.dp)
            if (percent != null) CoverProgress(stack.current.progress, Modifier.align(Alignment.BottomCenter).padding(horizontal = 5.dp * COVER_ASPECT_RATIO))
            if (selected) SelectedCover()
            StackCount(stack.books.size, Modifier.align(Alignment.TopEnd).padding(top = 15.dp, end = 5.dp))
        }
        Text(
            stack.name,
            style = MaterialTheme.typography.bodyMedium.ja(),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stack.detail(),
                style = MaterialTheme.typography.bodySmall.ja(),
                color = quietText(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (percent != null) {
                Text(
                    stringResource(Res.string.library_progress, percent),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** How far the current book is, while it is being read. */
private val ShelfItem.Stack.percent: Int?
    get() = if (current.progress > 0f && current.status != ReadingStatus.FINISHED) BookPlace.percent(current.progress).coerceIn(1, 99) else null

/** Where the reader is in it: the volume, all of it, or the current book's title in a folder of different books. */
@Composable
internal fun ShelfItem.Stack.detail(): String = when {
    finished == books.size -> stringResource(Res.string.library_stack_finished, finished, books.size)
    volume != null -> stringResource(Res.string.library_stack_volume, volume)
    else -> current.title
}

/** The current book's cover with the edges of two more behind its top; as high as a single cover, so the titles of a row stay in line. */
@Composable
internal fun StackedCover(stack: ShelfItem.Stack, edge: Dp, corner: Dp) = Box(Modifier.padding(horizontal = edge * COVER_ASPECT_RATIO)) {
    val eInk = LocalEInk.current
    val line = MaterialTheme.colorScheme.outline
    for (depth in 2 downTo 1) {
        val shape = RoundedCornerShape(topStart = corner, topEnd = corner)
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = edge * (2 - depth), start = edge * depth, end = edge * depth)
                .fillMaxWidth()
                .height(edge * (depth + 2))
                .background(if (eInk) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary.copy(alpha = if (depth == 2) 0.35f else 0.6f), shape)
                .border(1.dp, if (eInk) line else line.copy(alpha = 0.4f), shape),
        )
    }
    Box(Modifier.padding(top = edge * 2)) { Cover(stack.current, corner = corner, elevation = if (eInk) 0.dp else 3.dp) }
}

@Composable
private fun StackCount(count: Int, modifier: Modifier) {
    val eInk = LocalEInk.current
    val shape = RoundedCornerShape(8.dp)
    Text(
        count.toString(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
        // The card's state says it.
        modifier = modifier
            .clearAndSetSemantics {}
            .background(MaterialTheme.colorScheme.surface.copy(alpha = if (eInk) 1f else 0.85f), shape)
            .then(if (eInk) Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape) else Modifier)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}

/** Above the books of an opened stack: its name, how much of it is read, and the current one to go on with. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StackHeader(stack: ShelfItem.Stack, onRead: () -> Unit, onApart: (() -> Unit)?) = Column {
    Text(stack.name, style = MaterialTheme.typography.titleLarge.ja(), maxLines = 3, overflow = TextOverflow.Ellipsis)
    Text(
        stringResource(Res.string.library_stack_finished, stack.finished, stack.books.size),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        if (stack.finished < stack.books.size) {
            FilledTonalButton(onClick = onRead) {
                Text(stack.volume?.let { stringResource(Res.string.library_stack_read_volume, it) } ?: stringResource(Res.string.library_stack_read, stack.current.title), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onApart != null) TextButton(onClick = onApart) { Text(stringResource(Res.string.library_stack_apart)) }
    }
}

/** What the shelf stacks, chosen in its Order menu and in Settings. */
@Composable
internal fun StackChoice(chosen: ShelfStacks, onChoose: (ShelfStacks) -> Unit) = Column(modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 6.dp)) {
    Text(stringResource(Res.string.library_stacks), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    StackChips(chosen, onChoose)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StackChips(chosen: ShelfStacks, onChoose: (ShelfStacks) -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    for (stacks in ShelfStacks.entries) {
        FilterChip(
            selected = stacks == chosen,
            onClick = { onChoose(stacks) },
            label = {
                Text(
                    stringResource(
                        when (stacks) {
                            ShelfStacks.OFF -> Res.string.library_stacks_off
                            ShelfStacks.FOLDERS -> Res.string.library_stacks_folders
                            ShelfStacks.FOLDERS_AND_SERIES -> Res.string.library_stacks_all
                        },
                    ),
                )
            },
        )
    }
}
