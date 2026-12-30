package app.honmani.reader.ui.reader

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.highlight_list_empty
import app.honmani.reader.ui.PullDownSheet
import org.jetbrains.compose.resources.stringResource

/** The open book's highlights ([HighlightList]), from the reader menu; [onShare] opens the share sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HighlightsSheet(
    highlights: List<HighlightEntity>,
    onOpen: (HighlightEntity) -> Unit,
    onDelete: (HighlightEntity) -> Unit,
    onUndoDelete: (HighlightEntity) -> Unit,
    onNote: (HighlightEntity, String) -> Unit,
    onShare: (List<HighlightEntity>) -> Unit,
    onDismiss: () -> Unit,
    /** Back (not a tap outside): returns to the reader menu; null closes like a tap outside. */
    onBack: (() -> Unit)? = null,
    /** The reading position: the list starts scrolled to the highlight last passed. */
    here: Long? = null,
    book: BookEntity? = null,
) {
    PullDownSheet(onDismiss = onDismiss, properties = menuReturnSheetProperties(onBack)) {
        MenuReturnBack(onBack)
        HighlightList(
            highlights, onOpen, onDelete, onUndoDelete, onNote, onShare,
            emptyText = stringResource(Res.string.highlight_list_empty),
            modifier = Modifier.navigationBarsPadding(),
            here = here,
            book = book,
        )
    }
}
