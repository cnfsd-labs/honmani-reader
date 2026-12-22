package app.honmani.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import app.honmani.reader.data.library.BookmarkEntity
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.bookmark_list_empty
import app.honmani.reader.ui.PullDownSheet
import org.jetbrains.compose.resources.stringResource

/** The open book's bookmarks ([BookmarkList]), from the reader menu. */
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
    PullDownSheet(onDismiss = onDismiss, properties = menuReturnSheetProperties(onBack)) {
        MenuReturnBack(onBack)
        BookmarkList(
            bookmarks, onOpen, onRename, onDelete, onUndoDelete,
            emptyText = stringResource(Res.string.bookmark_list_empty),
            modifier = Modifier.navigationBarsPadding(),
            here = here,
        )
    }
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
