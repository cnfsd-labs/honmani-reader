package app.honmani.reader.ui.reader

import app.honmani.reader.sharedui.resources.review_edit_note
import app.honmani.reader.sharedui.resources.highlight_share_picture
import app.honmani.reader.sharedui.resources.highlight_note_add
import app.honmani.reader.sharedui.resources.action_more_options
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import app.honmani.reader.ui.MessageHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.BOOKMARK_NAME_MAX
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookmarkEntity
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.book_search_position
import app.honmani.reader.sharedui.resources.bookmark_delete
import app.honmani.reader.sharedui.resources.bookmark_deleted
import app.honmani.reader.sharedui.resources.bookmark_go_there
import app.honmani.reader.sharedui.resources.bookmark_name_label
import app.honmani.reader.sharedui.resources.bookmark_rename
import app.honmani.reader.sharedui.resources.bookmark_rename_title
import app.honmani.reader.sharedui.resources.highlight_copy
import app.honmani.reader.sharedui.resources.highlight_copy_all
import app.honmani.reader.sharedui.resources.highlight_delete
import app.honmani.reader.sharedui.resources.highlight_removed
import app.honmani.reader.sharedui.resources.highlight_share
import app.honmani.reader.sharedui.resources.highlight_share_all
import app.honmani.reader.sharedui.resources.ic_copy
import app.honmani.reader.sharedui.resources.lookup_copied
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The reader's named bookmarks in a book, in reading order: a tap jumps there, the pencil renames,
 * the bin deletes with an Undo. The phone shows it in a sheet, the desktop as a page.
 */
@Composable
fun BookmarkList(
    bookmarks: List<BookmarkEntity>,
    onOpen: (BookmarkEntity) -> Unit,
    onRename: (BookmarkEntity, String) -> Unit,
    onDelete: (BookmarkEntity) -> Unit,
    onUndoDelete: (BookmarkEntity) -> Unit,
    /** Shown when there are none: how to make one. */
    emptyText: String,
    modifier: Modifier = Modifier,
    /** The reading position: the list starts scrolled to the bookmark last passed. */
    here: Long? = null,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = BookPlace.lastPassed(bookmarks.map { it.characters }, here) ?: 0)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val goThere = stringResource(Res.string.bookmark_go_there)
    // By id, so a rename in progress survives the app being stopped in the background.
    var renamingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val renaming = renamingId?.let { id -> bookmarks.find { it.id == id } }
    val deleted = stringResource(Res.string.bookmark_deleted)
    val undo = stringResource(Res.string.action_undo)
    Box(modifier = modifier) {
        if (bookmarks.isEmpty()) {
            Text(
                emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 64.dp),
            )
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 48.dp), overscrollEffect = null) {
                items(bookmarks, key = { it.id }) { bookmark ->
                    ListItem(
                        headlineContent = { Text(bookmark.name, style = LocalTextStyle.current.ja(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        supportingContent = { Text(stringResource(Res.string.book_search_position, bookmark.percent)) },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { renamingId = bookmark.id }) {
                                    Icon(Icons.Filled.Edit, contentDescription = stringResource(Res.string.bookmark_rename))
                                }
                                IconButton(onClick = {
                                    onDelete(bookmark)
                                    scope.launch {
                                        snackbar.currentSnackbarData?.dismiss()
                                        val result = snackbar.showSnackbar(deleted, undo, duration = SnackbarDuration.Long)
                                        if (result == SnackbarResult.ActionPerformed) onUndoDelete(bookmark)
                                    }
                                }) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = stringResource(Res.string.bookmark_delete),
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(onClickLabel = goThere) { onOpen(bookmark) },
                    )
                }
            }
        }
        MessageHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
    renaming?.let { bookmark ->
        BookmarkNameDialog(
            title = stringResource(Res.string.bookmark_rename_title),
            initial = bookmark.name,
            onSave = {
                onRename(bookmark, it)
                renamingId = null
            },
            onDismiss = { renamingId = null },
        )
    }
}

/** A dialog asking for a bookmark's name, [initial] filled in; Save is off for a blank name. */
@Composable
fun BookmarkNameDialog(title: String, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it.take(BOOKMARK_NAME_MAX) },
                label = { Text(stringResource(Res.string.bookmark_name_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onSave(name.trim()) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(Res.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

/**
 * The reader's highlights in a book, in reading order: a tap jumps there, the pencil writes a note, the
 * menu shares it or removes it with an Undo. Each row shows the passage (two lines at most), its note, its colour and where it is. [onShare]
 * sends one highlight, or all of them, elsewhere: to the share sheet, or with [copies] to the clipboard.
 */
@Composable
fun HighlightList(
    highlights: List<HighlightEntity>,
    onOpen: (HighlightEntity) -> Unit,
    onDelete: (HighlightEntity) -> Unit,
    onUndoDelete: (HighlightEntity) -> Unit,
    onNote: (HighlightEntity, String) -> Unit,
    onShare: (List<HighlightEntity>) -> Unit,
    /** Shown when there are none: how to make one. */
    emptyText: String,
    modifier: Modifier = Modifier,
    /** The reading position: the list starts scrolled to the highlight last passed. */
    here: Long? = null,
    copies: Boolean = false,
    /** The book, for the picture of a passage ([QuoteDialog]). */
    book: BookEntity? = null,
) {
    // By id, so the picture stays open over a rotation.
    var picturedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var notingId by rememberSaveable { mutableStateOf<Long?>(null) }
    // Item 0 is "Share all", which stays in view when the reader has passed no highlight yet.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = BookPlace.lastPassed(highlights.map { it.start }, here)?.plus(1) ?: 0,
    )
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val goThere = stringResource(Res.string.bookmark_go_there)
    val removed = stringResource(Res.string.highlight_removed)
    val undo = stringResource(Res.string.action_undo)
    val copied = stringResource(Res.string.lookup_copied)
    val shareIcon = if (copies) painterResource(Res.drawable.ic_copy) else rememberVectorPainter(Icons.Filled.Share)

    fun share(chosen: List<HighlightEntity>) {
        onShare(chosen)
        if (!copies) return
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(copied)
        }
    }

    Box(modifier = modifier) {
        if (highlights.isEmpty()) {
            Text(
                emptyText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 64.dp),
            )
        } else {
            LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 48.dp), overscrollEffect = null) {
                item(key = "share-all") {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { share(highlights) }) {
                            Icon(shareIcon, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(if (copies) Res.string.highlight_copy_all else Res.string.highlight_share_all))
                        }
                    }
                }
                items(highlights, key = { it.id }) { highlight ->
                    ListItem(
                        leadingContent = {
                            val colour = highlight.color.coerceIn(0, HIGHLIGHT_SWATCHES.lastIndex)
                            val colourName = stringResource(HIGHLIGHT_NAMES[colour])
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .background(HIGHLIGHT_SWATCHES[colour], CircleShape)
                                    .semantics { contentDescription = colourName },
                            )
                        },
                        headlineContent = { Text(highlight.text, style = LocalTextStyle.current.ja(), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        supportingContent = {
                            Column {
                                if (highlight.note.isNotBlank()) HighlightNote(highlight.note, Modifier.padding(vertical = 4.dp), maxLines = 6)
                                Text(stringResource(Res.string.book_search_position, highlight.percent))
                            }
                        },
                        trailingContent = {
                            Row {
                                IconButton(onClick = { notingId = highlight.id }) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = stringResource(if (highlight.note.isBlank()) Res.string.highlight_note_add else Res.string.review_edit_note),
                                    )
                                }
                                var choosing by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { choosing = true }) {
                                        Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.action_more_options))
                                    }
                                    DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(if (copies) Res.string.highlight_copy else Res.string.highlight_share)) },
                                            onClick = {
                                                choosing = false
                                                share(listOf(highlight))
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(Res.string.highlight_share_picture)) },
                                            onClick = {
                                                choosing = false
                                                picturedId = highlight.id
                                            },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(Res.string.highlight_delete)) },
                                            onClick = {
                                                choosing = false
                                                onDelete(highlight)
                                                scope.launch {
                                                    snackbar.currentSnackbarData?.dismiss()
                                                    val result = snackbar.showSnackbar(removed, undo, duration = SnackbarDuration.Long)
                                                    if (result == SnackbarResult.ActionPerformed) onUndoDelete(highlight)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(onClickLabel = goThere) { onOpen(highlight) },
                    )
                }
            }
        }
        MessageHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
    }
    picturedId?.let { id -> highlights.find { it.id == id } }?.let { QuoteDialog(it.text, book, onDismiss = { picturedId = null }) }
    notingId?.let { id -> highlights.find { it.id == id } }?.let { highlight ->
        HighlightNoteDialog(
            passage = highlight.text,
            initial = highlight.note,
            onSave = {
                onNote(highlight, it)
                notingId = null
            },
            onDismiss = { notingId = null },
        )
    }
}
