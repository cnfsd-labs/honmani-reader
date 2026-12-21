package app.honmani.reader.ui.library

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.honmani.reader.R
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.LibraryExporter

@Composable
internal fun noticeText(notice: LibraryNotice): String = when (notice) {
    is LibraryNotice.AlreadyInLibrary -> stringResource(R.string.library_already_added, notice.title)
    is LibraryNotice.Unsupported -> stringResource(R.string.library_unsupported, notice.fileName)
    is LibraryNotice.Unreadable -> stringResource(R.string.library_unreadable, notice.fileName)
    is LibraryNotice.CopyProtected -> stringResource(R.string.library_copy_protected, notice.fileName)
    is LibraryNotice.TooLarge -> stringResource(R.string.library_too_large, notice.fileName, BookImporter.MAX_BOOK_BYTES / (1024 * 1024))
    is LibraryNotice.NoSpace -> stringResource(R.string.library_no_space, notice.fileName)
    is LibraryNotice.ReaderFailed -> stringResource(R.string.library_reader_failed, notice.title)
    is LibraryNotice.ResetFailed -> stringResource(R.string.library_reset_failed, notice.title)
    is LibraryNotice.BooksAdded ->
        if (notice.count == 1) {
            stringResource(R.string.library_book_added, notice.lastTitle)
        } else {
            pluralStringResource(R.plurals.library_books_added, notice.count, notice.count)
        }
    is LibraryNotice.CopySaved -> stringResource(R.string.library_copy_saved, notice.title)
    is LibraryNotice.CopyFailed -> stringResource(R.string.library_copy_failed, notice.title)
    is LibraryNotice.AudiobookExport -> notice.result.message(LocalContext.current, notice.title)
    is LibraryNotice.MarkedFinished -> stringResource(R.string.marked_finished, notice.title)
    is LibraryNotice.MarkedFinishedBooks ->
        pluralStringResource(R.plurals.marked_finished_books, notice.previous.size, notice.previous.size)
    is LibraryNotice.PassedWhileReading -> pluralStringResource(R.plurals.passed_while_reading, notice.count, notice.count)
    is LibraryNotice.FolderImported -> {
        val resources = LocalContext.current.resources
        val sentence = BatchSummary.sentence(
            listOf(
                notice.imported to { n -> resources.getQuantityString(R.plurals.library_folder_imported, n, n) },
                notice.duplicates to { n -> resources.getString(R.string.library_folder_duplicates, n) },
                notice.failed to { n -> resources.getString(R.string.library_folder_failed, n) },
            ),
        ).ifEmpty { resources.getString(R.string.library_folder_nothing_new) }
        batchSentence(sentence, notice.stopped, notice.incomplete)
    }
    is LibraryNotice.LibraryExported -> exportedText(notice.exported, notice.failed, notice.stopped)
    is LibraryNotice.WatchedFolderAdded -> {
        val resources = LocalContext.current.resources
        BatchSummary.sentence(
            listOf(
                notice.imported to { n -> resources.getQuantityString(R.plurals.library_watched_added, n, n) },
                notice.failed to { n -> resources.getString(R.string.library_folder_failed, n) },
            ),
        )
    }
    LibraryNotice.TextEmpty -> stringResource(R.string.library_text_empty)
    LibraryNotice.TextTooLarge -> stringResource(R.string.library_text_too_large, SharedText.MAX_BYTES / (1024 * 1024))
    LibraryNotice.NoBooksInFolder -> stringResource(R.string.library_folder_no_books)
    LibraryNotice.NothingToExport -> stringResource(R.string.library_export_empty)
    LibraryNotice.FolderUnusable -> stringResource(R.string.library_folder_unusable)
    is LibraryNotice.MangaImported -> stringResource(R.string.library_manga_imported, notice.title)
}

/** How "Export library" ended, for the Library's snackbar and Settings → Back up and restore. */
@Composable
internal fun exportResultText(result: LibraryExporter.Result): String = when (result) {
    is LibraryExporter.Result.Exported -> exportedText(result.exported, result.failed, result.stopped)
    LibraryExporter.Result.NothingToExport -> stringResource(R.string.library_export_empty)
    LibraryExporter.Result.FolderUnusable -> stringResource(R.string.library_folder_unusable)
}

@Composable
private fun exportedText(exported: Int, failed: Int, stopped: Boolean): String {
    val resources = LocalContext.current.resources
    val sentence = BatchSummary.sentence(
        listOf(
            exported to { n -> resources.getQuantityString(R.plurals.library_exported, n, n) },
            failed to { n -> resources.getString(R.string.library_folder_failed, n) },
        ),
    ).ifEmpty { resources.getString(R.string.library_folder_nothing_new) }
    return batchSentence(sentence, stopped, false)
}

@Composable
private fun batchSentence(sentence: String, stopped: Boolean, incomplete: Boolean): String = buildString {
    if (stopped) append(stringResource(R.string.library_batch_stopped)).append(' ')
    append(sentence)
    if (incomplete) append(' ').append(stringResource(R.string.library_folder_incomplete))
}

@Composable
internal fun statusIcon(status: ReadingStatus): Painter = when (status) {
    ReadingStatus.NOT_STARTED -> painterResource(R.drawable.ic_not_started)
    ReadingStatus.READING -> painterResource(R.drawable.ic_reading)
    ReadingStatus.FINISHED -> rememberVectorPainter(Icons.Filled.CheckCircle)
}

/** Whether a search looks at fewer books than the whole library: a status filter, a folder or the hidden shelf. */
internal val LibraryUiState.searchNarrowed: Boolean
    get() = query.isNotBlank() && (filter != null || folderId != null || showHidden)

/** What an empty shelf says: a search that found nothing (and whether it looked at only some books), or why the shelf is empty. */
internal fun emptyShelfText(state: LibraryUiState): Int {
    val status = state.filter
    return when {
        state.searchNarrowed -> R.string.library_search_empty_narrowed
        state.query.isNotBlank() -> R.string.library_search_empty
        status != null -> statusEmptyText(status)
        state.folderId != null && !state.showHidden -> R.string.library_folder_empty
        else -> R.string.library_filter_empty
    }
}

private fun statusEmptyText(status: ReadingStatus): Int = when (status) {
    ReadingStatus.NOT_STARTED -> R.string.library_empty_not_started
    ReadingStatus.READING -> R.string.library_empty_reading
    ReadingStatus.FINISHED -> R.string.library_empty_finished
}

internal fun statusLabel(status: ReadingStatus): Int = when (status) {
    ReadingStatus.NOT_STARTED -> R.string.library_filter_not_started
    ReadingStatus.READING -> R.string.library_filter_reading
    ReadingStatus.FINISHED -> R.string.library_filter_finished
}
