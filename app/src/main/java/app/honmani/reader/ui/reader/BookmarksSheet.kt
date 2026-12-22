package app.honmani.reader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.BOOKMARK_NAME_MAX
import app.honmani.reader.data.library.BookmarkEntity
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.book_search_position
import app.honmani.reader.sharedui.resources.bookmark_delete
import app.honmani.reader.sharedui.resources.bookmark_deleted
import app.honmani.reader.sharedui.resources.bookmark_go_there
import app.honmani.reader.sharedui.resources.bookmark_list_empty
import app.honmani.reader.sharedui.resources.bookmark_name_label
import app.honmani.reader.sharedui.resources.bookmark_rename
import app.honmani.reader.sharedui.resources.bookmark_rename_title
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The reader's named bookmarks in this book, in reading order: a tap jumps there, the pencil
 * renames, the bin deletes with an Undo.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookmarksSheet(
    bookmarks: List<BookmarkEntity>,
    onOpen: (BookmarkEntity) -> Unit,
    onRename: (BookmarkEntity, String) -> Unit,
    onDelete: (BookmarkEntity) -> Unit,
    onUndoDelete: (BookmarkEntity) -> Unit,
    onDismiss: () -> Unit,
    /** Back (not a tap outside): returns to the reader menu; null closes like a tap outside. */
    onBack: (() -> Unit)? = null,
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
    PullDownSheet(onDismiss = onDismiss, properties = menuReturnSheetProperties(onBack)) {
        MenuReturnBack(onBack)
        Box(modifier = Modifier.navigationBarsPadding()) {
            if (bookmarks.isEmpty()) {
                Text(
                    stringResource(Res.string.bookmark_list_empty),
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
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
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
 * A bookmark being renamed right after "Add bookmark" saved it (its snackbar offers Rename): the
 * place, the name it was saved under (the text found there) and its [id].
 */
data class BookmarkDraft(val characters: Long, val total: Long, val name: String, val id: Long = 0L) {
    companion object {
        /** Keeps a draft being named across the app being stopped in the background. */
        val Saver = listSaver<BookmarkDraft?, Any>(
            save = { draft -> draft?.let { listOf(it.characters, it.total, it.name, it.id) }.orEmpty() },
            restore = { if (it.size == 4) BookmarkDraft(it[0] as Long, it[1] as Long, it[2] as String, it[3] as Long) else null },
        )
    }
}
