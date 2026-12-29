package app.honmani.reader.ui.library

import app.honmani.reader.sharedui.resources.library_all_finished
import app.honmani.reader.sharedui.resources.library_refreshed_sync_failed
import app.honmani.reader.sharedui.resources.library_refreshed_folder_failed
import app.honmani.reader.sharedui.resources.library_refreshed_wifi
import app.honmani.reader.sharedui.resources.library_refreshed_server_failed
import app.honmani.reader.sharedui.resources.library_refreshed_nothing
import app.honmani.reader.sharedui.resources.library_refreshed_renamed
import app.honmani.reader.sharedui.resources.library_refreshed_added
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.LibraryExporter
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.ic_not_started
import app.honmani.reader.sharedui.resources.ic_reading
import app.honmani.reader.sharedui.resources.library_already_added
import app.honmani.reader.sharedui.resources.library_batch_stopped
import app.honmani.reader.sharedui.resources.library_book_added
import app.honmani.reader.sharedui.resources.library_books_added
import app.honmani.reader.sharedui.resources.library_copy_failed
import app.honmani.reader.sharedui.resources.library_copy_protected
import app.honmani.reader.sharedui.resources.library_copy_saved
import app.honmani.reader.sharedui.resources.library_empty_finished
import app.honmani.reader.sharedui.resources.library_empty_not_started
import app.honmani.reader.sharedui.resources.library_empty_reading
import app.honmani.reader.sharedui.resources.library_export_empty
import app.honmani.reader.sharedui.resources.library_exported
import app.honmani.reader.sharedui.resources.library_filter_empty
import app.honmani.reader.sharedui.resources.library_filter_finished
import app.honmani.reader.sharedui.resources.library_filter_not_started
import app.honmani.reader.sharedui.resources.library_filter_reading
import app.honmani.reader.sharedui.resources.library_folder_duplicates
import app.honmani.reader.sharedui.resources.library_folder_empty
import app.honmani.reader.sharedui.resources.library_folder_failed
import app.honmani.reader.sharedui.resources.library_folder_imported
import app.honmani.reader.sharedui.resources.library_folder_incomplete
import app.honmani.reader.sharedui.resources.library_folder_no_books
import app.honmani.reader.sharedui.resources.library_folder_nothing_new
import app.honmani.reader.sharedui.resources.library_folder_unusable
import app.honmani.reader.sharedui.resources.library_manga_imported
import app.honmani.reader.sharedui.resources.library_no_space
import app.honmani.reader.sharedui.resources.library_reader_failed
import app.honmani.reader.sharedui.resources.library_reset_failed
import app.honmani.reader.sharedui.resources.library_search_empty
import app.honmani.reader.sharedui.resources.library_search_empty_narrowed
import app.honmani.reader.sharedui.resources.library_text_empty
import app.honmani.reader.sharedui.resources.library_text_too_large
import app.honmani.reader.sharedui.resources.library_too_large
import app.honmani.reader.sharedui.resources.library_unreadable
import app.honmani.reader.sharedui.resources.library_unsupported
import app.honmani.reader.sharedui.resources.library_watched_added
import app.honmani.reader.sharedui.resources.marked_finished
import app.honmani.reader.sharedui.resources.marked_finished_books
import app.honmani.reader.sharedui.resources.passed_while_reading
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun noticeText(notice: LibraryNotice): String = when (notice) {
    is LibraryNotice.AlreadyInLibrary -> stringResource(Res.string.library_already_added, notice.title)
    is LibraryNotice.Unsupported -> stringResource(Res.string.library_unsupported, notice.fileName)
    is LibraryNotice.Unreadable -> stringResource(Res.string.library_unreadable, notice.fileName)
    is LibraryNotice.CopyProtected -> stringResource(Res.string.library_copy_protected, notice.fileName)
    is LibraryNotice.TooLarge -> stringResource(Res.string.library_too_large, notice.fileName, BookImporter.MAX_BOOK_BYTES / (1024 * 1024))
    is LibraryNotice.NoSpace -> stringResource(Res.string.library_no_space, notice.fileName)
    is LibraryNotice.ReaderFailed -> stringResource(Res.string.library_reader_failed, notice.title)
    is LibraryNotice.ResetFailed -> stringResource(Res.string.library_reset_failed, notice.title)
    is LibraryNotice.BooksAdded ->
        if (notice.count == 1) {
            stringResource(Res.string.library_book_added, notice.lastTitle)
        } else {
            pluralStringResource(Res.plurals.library_books_added, notice.count, notice.count)
        }
    is LibraryNotice.CopySaved -> stringResource(Res.string.library_copy_saved, notice.title)
    is LibraryNotice.CopyFailed -> stringResource(Res.string.library_copy_failed, notice.title)
    is LibraryNotice.AudiobookExport -> notice.result.message(notice.title)
    is LibraryNotice.MarkedFinished -> stringResource(Res.string.marked_finished, notice.title)
    is LibraryNotice.MarkedFinishedBooks ->
        pluralStringResource(Res.plurals.marked_finished_books, notice.previous.size, notice.previous.size)
    is LibraryNotice.PassedWhileReading -> pluralStringResource(Res.plurals.passed_while_reading, notice.count, notice.count)
    is LibraryNotice.FolderImported -> {
        val sentence = BatchSummary.sentence(
            listOf(
                notice.imported to { n -> pluralOf(Res.plurals.library_folder_imported, n, n) },
                notice.duplicates to { n -> textOf(Res.string.library_folder_duplicates, n) },
                notice.failed to { n -> textOf(Res.string.library_folder_failed, n) },
            ),
        ).ifEmpty { textOf(Res.string.library_folder_nothing_new) }
        batchSentence(sentence, notice.stopped, notice.incomplete)
    }
    is LibraryNotice.LibraryExported -> exportedText(notice.exported, notice.failed, notice.stopped)
    is LibraryNotice.WatchedFolderAdded -> {
        BatchSummary.sentence(
            listOf(
                notice.imported to { n -> pluralOf(Res.plurals.library_watched_added, n, n) },
                notice.failed to { n -> textOf(Res.string.library_folder_failed, n) },
            ),
        )
    }
    is LibraryNotice.Refreshed -> listOfNotNull(
        BatchSummary.sentence(
            listOf(
                notice.added to { n -> pluralOf(Res.plurals.library_refreshed_added, n, n) },
                notice.renamed to { n -> pluralOf(Res.plurals.library_refreshed_renamed, n, n) },
                notice.unreadable to { n -> textOf(Res.string.library_folder_failed, n) },
            ),
        ).ifEmpty { stringResource(Res.string.library_refreshed_nothing) + "." },
        if (notice.serverFailed) stringResource(Res.string.library_refreshed_server_failed) else null,
        if (notice.waitingForWifi) stringResource(Res.string.library_refreshed_wifi) else null,
        if (notice.folderFailed) stringResource(Res.string.library_refreshed_folder_failed) else null,
        if (notice.syncFailed) stringResource(Res.string.library_refreshed_sync_failed) else null,
    ).joinToString(" ")
    LibraryNotice.TextEmpty -> stringResource(Res.string.library_text_empty)
    LibraryNotice.TextTooLarge -> stringResource(Res.string.library_text_too_large, SharedText.MAX_BYTES / (1024 * 1024))
    LibraryNotice.NoBooksInFolder -> stringResource(Res.string.library_folder_no_books)
    LibraryNotice.NothingToExport -> stringResource(Res.string.library_export_empty)
    LibraryNotice.FolderUnusable -> stringResource(Res.string.library_folder_unusable)
    is LibraryNotice.MangaImported -> stringResource(Res.string.library_manga_imported, notice.title)
}

/** How "Export library" ended, for the Library's snackbar and Settings → Back up and restore. */
@Composable
fun exportResultText(result: LibraryExporter.Result): String = when (result) {
    is LibraryExporter.Result.Exported -> exportedText(result.exported, result.failed, result.stopped)
    LibraryExporter.Result.NothingToExport -> stringResource(Res.string.library_export_empty)
    LibraryExporter.Result.FolderUnusable -> stringResource(Res.string.library_folder_unusable)
}

@Composable
private fun exportedText(exported: Int, failed: Int, stopped: Boolean): String {
    val sentence = BatchSummary.sentence(
        listOf(
            exported to { n -> pluralOf(Res.plurals.library_exported, n, n) },
            failed to { n -> textOf(Res.string.library_folder_failed, n) },
        ),
    ).ifEmpty { textOf(Res.string.library_folder_nothing_new) }
    return batchSentence(sentence, stopped, false)
}

@Composable
private fun batchSentence(sentence: String, stopped: Boolean, incomplete: Boolean): String = buildString {
    if (stopped) append(stringResource(Res.string.library_batch_stopped)).append(' ')
    append(sentence)
    if (incomplete) append(' ').append(stringResource(Res.string.library_folder_incomplete))
}

@Composable
internal fun statusIcon(status: ReadingStatus): Painter = when (status) {
    ReadingStatus.NOT_STARTED -> painterResource(Res.drawable.ic_not_started)
    ReadingStatus.READING -> painterResource(Res.drawable.ic_reading)
    ReadingStatus.FINISHED -> rememberVectorPainter(Icons.Filled.CheckCircle)
}

/** Whether a search looks at fewer books than the whole library: a status filter, a folder or the hidden shelf. */
val LibraryUiState.searchNarrowed: Boolean
    get() = query.isNotBlank() && (filter != null || folderId != null || showHidden)

/** What an empty shelf says: a search that found nothing (and whether it looked at only some books), or why the shelf is empty. */
fun emptyShelfText(state: LibraryUiState): StringResource {
    val status = state.filter
    return when {
        state.searchNarrowed -> Res.string.library_search_empty_narrowed
        state.query.isNotBlank() -> Res.string.library_search_empty
        status != null -> statusEmptyText(status)
        state.finishedLeftOut > 0 -> Res.string.library_all_finished
        state.folderId != null && !state.showHidden -> Res.string.library_folder_empty
        else -> Res.string.library_filter_empty
    }
}

private fun statusEmptyText(status: ReadingStatus): StringResource = when (status) {
    ReadingStatus.NOT_STARTED -> Res.string.library_empty_not_started
    ReadingStatus.READING -> Res.string.library_empty_reading
    ReadingStatus.FINISHED -> Res.string.library_empty_finished
}

internal fun statusLabel(status: ReadingStatus): StringResource = when (status) {
    ReadingStatus.NOT_STARTED -> Res.string.library_filter_not_started
    ReadingStatus.READING -> Res.string.library_filter_reading
    ReadingStatus.FINISHED -> Res.string.library_filter_finished
}
