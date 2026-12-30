package app.honmani.reader.sharedui.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import app.honmani.reader.audio.UiSound
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookText
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.book_places_bookmarks_empty
import app.honmani.reader.sharedui.resources.book_places_highlights_empty
import app.honmani.reader.sharedui.resources.bookmark_default_name
import app.honmani.reader.sharedui.resources.reader_menu_add_bookmark
import app.honmani.reader.sharedui.resources.reader_menu_bookmarks
import app.honmani.reader.sharedui.resources.reader_menu_highlights
import app.honmani.reader.sharedui.resources.reader_menu_remove_bookmark
import app.honmani.reader.ui.reader.BookPlace
import app.honmani.reader.ui.reader.BookmarkList
import app.honmani.reader.ui.reader.HighlightList
import app.honmani.reader.ui.reader.HighlightShareText
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * The bookmarks and highlights of the open [book] as a page of the desktop window (the phone has
 * sheets for them): adding a bookmark at [here], the reading position, and jumping to any of them.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookPlacesScreen(
    book: BookEntity,
    here: Long?,
    onClose: () -> Unit,
    /** The place to open, in characters, with the book's text. */
    onOpen: (characters: Long, text: BookText) -> Unit,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    PlatformBackHandler(enabled = true, onBack = onClose)

    var page by rememberSaveable { mutableIntStateOf(0) }
    val bookmarks by remember(book.contentHash) { container.bookmarkDao.observe(book.contentHash) }.collectAsState(null)
    val highlights by remember(book.contentHash) { container.highlightDao.observe(book.contentHash) }.collectAsState(null)
    // Null until it is read: a place needs the text around it, for its name and to be found on the page.
    var text by remember(book.ttuId) { mutableStateOf<BookText?>(null) }
    LaunchedEffect(book.ttuId) {
        text = try {
            book.ttuId?.let { container.searchableBook(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }
    val markedHere = here?.let { BookPlace.bookmarkAt(bookmarks.orEmpty(), it) }

    fun open(characters: Long) {
        text?.let { onOpen(characters, it) }
    }

    fun toggleBookmark() {
        val bookText = text ?: return
        val characters = here ?: return
        scope.launch {
            if (markedHere != null) {
                container.bookmarkDao.delete(markedHere.id)
                return@launch
            }
            val fallback = getString(Res.string.bookmark_default_name, BookPlace.percent(characters, bookText.total.toLong()))
            container.bookmarkDao.put(BookPlace.newBookmark(book.contentHash, bookText, characters, fallback, System.currentTimeMillis()))
            container.uiSounds.play(UiSound.MARK)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(book.title, style = LocalTextStyle.current.ja(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.action_back))
                    }
                },
                actions = {
                    if (page == 0) {
                        TextButton(onClick = ::toggleBookmark, enabled = text != null && here != null && bookmarks != null) {
                            Text(stringResource(if (markedHere != null) Res.string.reader_menu_remove_bookmark else Res.string.reader_menu_add_bookmark))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            PrimaryTabRow(selectedTabIndex = page) {
                Tab(selected = page == 0, onClick = { page = 0 }, text = { Text(stringResource(Res.string.reader_menu_bookmarks)) })
                Tab(selected = page == 1, onClick = { page = 1 }, text = { Text(stringResource(Res.string.reader_menu_highlights)) })
            }
            if (page == 0) {
                bookmarks?.let { list ->
                    BookmarkList(
                        bookmarks = list,
                        onOpen = { open(it.characters) },
                        onRename = { bookmark, name -> scope.launch { container.bookmarkDao.rename(bookmark.id, name) } },
                        onDelete = { scope.launch { container.bookmarkDao.delete(it.id) } },
                        onUndoDelete = { scope.launch { container.bookmarkDao.put(it) } },
                        emptyText = stringResource(Res.string.book_places_bookmarks_empty),
                        modifier = Modifier.fillMaxSize(),
                        here = here,
                    )
                }
            } else {
                highlights?.let { list ->
                    HighlightList(
                        highlights = list,
                        onOpen = { open(it.start) },
                        onDelete = { scope.launch { container.highlightDao.delete(it.id) } },
                        onUndoDelete = { scope.launch { container.highlightDao.put(it) } },
                        onNote = { highlight, note -> scope.launch { container.highlightDao.setNote(highlight.id, note) } },
                        onShare = { actions.copyToClipboard(HighlightShareText.all(it, book.title)) },
                        copies = true,
                        book = book,
                        emptyText = stringResource(Res.string.book_places_highlights_empty),
                        modifier = Modifier.fillMaxSize(),
                        here = here,
                    )
                }
            }
        }
    }
}
