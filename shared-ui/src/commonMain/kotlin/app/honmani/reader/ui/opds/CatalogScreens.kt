package app.honmani.reader.ui.opds

import app.honmani.reader.ui.theme.MotionLinearProgress
import app.honmani.reader.ui.theme.MotionSpinner
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.opds.OpdsEntry
import app.honmani.reader.data.opds.OpdsException
import app.honmani.reader.data.sync.KoSyncException
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_back
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_close_search
import app.honmani.reader.sharedui.resources.action_delete
import app.honmani.reader.sharedui.resources.action_done
import app.honmani.reader.sharedui.resources.action_download
import app.honmani.reader.sharedui.resources.action_download_book
import app.honmani.reader.sharedui.resources.action_retry
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.action_search
import app.honmani.reader.sharedui.resources.catalog_add_message
import app.honmani.reader.sharedui.resources.catalog_add_manga_message
import app.honmani.reader.sharedui.resources.catalog_add_manga_title
import app.honmani.reader.sharedui.resources.catalog_download_failed_unreadable_manga
import app.honmani.reader.sharedui.resources.catalog_series_download
import app.honmani.reader.sharedui.resources.catalog_series_downloading
import app.honmani.reader.sharedui.resources.catalog_series_follow
import app.honmani.reader.sharedui.resources.catalog_series_follow_details
import app.honmani.reader.sharedui.resources.catalog_add_title
import app.honmani.reader.sharedui.resources.catalog_address
import app.honmani.reader.sharedui.resources.catalog_address_hint
import app.honmani.reader.sharedui.resources.catalog_auto_import
import app.honmani.reader.sharedui.resources.catalog_auto_import_details
import app.honmani.reader.sharedui.resources.catalog_change_login
import app.honmani.reader.sharedui.resources.catalog_delete
import app.honmani.reader.sharedui.resources.catalog_delete_message
import app.honmani.reader.sharedui.resources.catalog_delete_title
import app.honmani.reader.sharedui.resources.catalog_download_failed_copy_protected
import app.honmani.reader.sharedui.resources.catalog_download_failed_network
import app.honmani.reader.sharedui.resources.catalog_download_failed_no_space
import app.honmani.reader.sharedui.resources.catalog_download_failed_reader
import app.honmani.reader.sharedui.resources.catalog_download_failed_server
import app.honmani.reader.sharedui.resources.catalog_download_failed_too_large
import app.honmani.reader.sharedui.resources.catalog_download_failed_unreadable
import app.honmani.reader.sharedui.resources.catalog_edit_server
import app.honmani.reader.sharedui.resources.catalog_edit_title
import app.honmani.reader.sharedui.resources.catalog_error_certificate
import app.honmani.reader.sharedui.resources.catalog_error_hotspot
import app.honmani.reader.sharedui.resources.catalog_error_http_only
import app.honmani.reader.sharedui.resources.catalog_error_network
import app.honmani.reader.sharedui.resources.catalog_error_not_a_catalogue
import app.honmani.reader.sharedui.resources.catalog_error_server
import app.honmani.reader.sharedui.resources.catalog_error_too_large
import app.honmani.reader.sharedui.resources.catalog_error_unauthorized
import app.honmani.reader.sharedui.resources.catalog_feed_empty
import app.honmani.reader.sharedui.resources.catalog_import_older
import app.honmani.reader.sharedui.resources.catalog_import_older_details
import app.honmani.reader.sharedui.resources.catalog_import_older_started
import app.honmani.reader.sharedui.resources.catalog_in_library
import app.honmani.reader.sharedui.resources.catalog_insecure_warning
import app.honmani.reader.sharedui.resources.catalog_japanese_books
import app.honmani.reader.sharedui.resources.catalog_japanese_books_details
import app.honmani.reader.sharedui.resources.catalog_japanese_keep_looking
import app.honmani.reader.sharedui.resources.catalog_japanese_none
import app.honmani.reader.sharedui.resources.catalog_japanese_none_yet
import app.honmani.reader.sharedui.resources.catalog_loading
import app.honmani.reader.sharedui.resources.catalog_no_epub
import app.honmani.reader.sharedui.resources.catalog_open_book
import app.honmani.reader.sharedui.resources.catalog_password_kept
import app.honmani.reader.sharedui.resources.catalog_password_optional
import app.honmani.reader.sharedui.resources.catalog_search_hint
import app.honmani.reader.sharedui.resources.catalog_sync
import app.honmani.reader.sharedui.resources.catalog_sync_details
import app.honmani.reader.sharedui.resources.catalog_sync_error_none
import app.honmani.reader.sharedui.resources.catalog_sync_error_unauthorized
import app.honmani.reader.sharedui.resources.catalog_sync_replaces
import app.honmani.reader.sharedui.resources.catalog_username
import app.honmani.reader.sharedui.resources.download_cancel_description
import app.honmani.reader.sharedui.resources.error_password_storage
import app.honmani.reader.sharedui.resources.ic_download
import app.honmani.reader.sharedui.resources.ic_translate
import app.honmani.reader.sharedui.resources.sync_error_server
import app.honmani.reader.sharedui.resources.sync_error_use_https
import app.honmani.reader.ui.HonmaniTopAppBar
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** Browsing a catalogue: its feeds, search, and books to download into the library. */
@Composable
fun CatalogBrowser(
    state: BrowseState,
    downloads: Map<String, DownloadState>,
    inLibrary: Set<String>,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onOpenFeed: (url: String, title: String) -> Unit,
    /** "Japanese books" on the start page, with the page's title. */
    onOpenJapanese: (title: String) -> Unit,
    onDownload: (OpdsEntry) -> Unit,
    onCancelDownload: (OpdsEntry) -> Unit = {},
    /** Opens the library book of an entry already in the library. */
    onOpenBook: (OpdsEntry) -> Unit,
    onSearch: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onChangeLogin: () -> Unit,
    thumbnail: suspend (String) -> ImageBitmap?,
    /** The first automatic import took only the newest books: offer the older ones. */
    offerOlderBooks: Boolean = false,
    onImportOlder: () -> Unit = {},
    /** The page is a manga series. */
    series: SeriesState? = null,
    onDownloadSeries: () -> Unit = {},
    onCancelSeries: () -> Unit = {},
    onFollowSeries: (Boolean) -> Unit = {},
) {
    var searching by rememberSaveable { mutableStateOf(false) }
    var olderRequested by rememberSaveable { mutableStateOf(false) }
    PlatformBackHandler {
        if (searching) searching = false else onBack()
    }
    val page = state.page
    Scaffold(
        topBar = {
            if (searching) {
                SearchBar(
                    onSearch = {
                        searching = false
                        onSearch(it)
                    },
                    onClose = { searching = false },
                )
            } else {
                HonmaniTopAppBar(
                    title = page?.title ?: state.catalog.title,
                    onBack = onBack,
                    actions = {
                        if (state.search != null) {
                            IconButton(onClick = { searching = true }) {
                                Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.action_search))
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            // Back steps through the feeds; Done leaves the catalogue from any depth.
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = onDone,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) { Text(stringResource(Res.string.action_done)) }
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            if (state.loading) MotionLinearProgress(modifier = Modifier.fillMaxWidth())
            val error = state.error
            when {
                error != null -> CatalogError(error, onRetry, onChangeLogin)
                // The first load: more than the thin bar above, or the screen looks empty.
                page == null -> if (state.loading) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                    ) {
                        MotionSpinner()
                        Text(
                            text = stringResource(Res.string.catalog_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                page.entries.isEmpty() && !page.japaneseOnly -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(32.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.catalog_feed_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                    OutlinedButton(onClick = onBack) { Text(stringResource(Res.string.action_back)) }
                }
                else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                    if (state.pages.size == 1 && state.japaneseShortcut) {
                        item(key = "japanese") {
                            val title = stringResource(Res.string.catalog_japanese_books)
                            ListItem(
                                leadingContent = { Icon(painterResource(Res.drawable.ic_translate), contentDescription = null) },
                                headlineContent = { Text(title) },
                                supportingContent = { Text(stringResource(Res.string.catalog_japanese_books_details)) },
                                trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
                                modifier = Modifier.clickable { onOpenJapanese(title) },
                            )
                            HorizontalDivider()
                        }
                    }
                    if (state.pages.size == 1 && (offerOlderBooks || olderRequested)) {
                        item(key = "older") {
                            ListItem(
                                headlineContent = { Text(stringResource(Res.string.catalog_import_older)) },
                                supportingContent = {
                                    Text(
                                        stringResource(
                                            if (olderRequested) Res.string.catalog_import_older_started else Res.string.catalog_import_older_details,
                                        ),
                                    )
                                },
                                modifier = Modifier.clickable(enabled = !olderRequested) {
                                    olderRequested = true
                                    onImportOlder()
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                    if (series != null) {
                        item(key = "series") {
                            SeriesActions(series, onDownloadSeries, onCancelSeries, onFollowSeries)
                            HorizontalDivider()
                        }
                    }
                    items(page.entries, key = { it.id }) { entry ->
                        val feedUrl = entry.feedUrl
                        if (feedUrl != null) {
                            NavigationRow(entry, onClick = { onOpenFeed(feedUrl, entry.title) })
                        } else {
                            BookRow(
                                entry = entry,
                                download = downloads[entry.id],
                                inLibrary = entry.id in inLibrary,
                                onDownload = { onDownload(entry) },
                                onCancelDownload = { onCancelDownload(entry) },
                                onOpen = { onOpenBook(entry) },
                                thumbnail = thumbnail,
                            )
                        }
                        HorizontalDivider()
                    }
                    if (page.japaneseOnly && page.entries.isEmpty()) {
                        item(key = "none") {
                            Text(
                                text = stringResource(
                                    if (page.nextUrl == null) Res.string.catalog_japanese_none else Res.string.catalog_japanese_none_yet,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(32.dp),
                            )
                        }
                    }
                    if (page.nextUrl != null) {
                        item(key = "more") {
                            // Reaching the end of the list loads the next page (keyed by its address: a page
                            // of only known entries adds none but moves on); a failed one waits for a tap, as
                            // does "Japanese books" after many pages without one.
                            val waitForTap = page.loadMoreFailed || page.foundNone
                            if (!waitForTap) LaunchedEffect(page.nextUrl) { onLoadMore() }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                            ) {
                                if (page.loadingMore) {
                                    MotionSpinner(modifier = Modifier.size(24.dp))
                                } else if (page.loadMoreFailed) {
                                    TextButton(onClick = onLoadMore) { Text(stringResource(Res.string.action_retry)) }
                                } else if (page.foundNone) {
                                    TextButton(onClick = onLoadMore) { Text(stringResource(Res.string.catalog_japanese_keep_looking)) }
                                } else {
                                    MotionSpinner(modifier = Modifier.size(24.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchBar(onSearch: (String) -> Unit, onClose: () -> Unit) {
    var terms by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .padding(8.dp),
    ) {
        OutlinedTextField(
            value = terms,
            onValueChange = { terms = it },
            singleLine = true,
            placeholder = { Text(stringResource(Res.string.catalog_search_hint)) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { if (terms.isNotBlank()) onSearch(terms) }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus),
        )
        IconButton(onClick = { onSearch(terms) }, enabled = terms.isNotBlank()) {
            Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.action_search))
        }
        IconButton(onClick = onClose) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.action_close_search))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CatalogError(reason: OpdsException.Reason, onRetry: () -> Unit, onChangeLogin: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
    ) {
        Text(
            text = stringResource(catalogErrorText(reason)),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
        )
        // Wraps the buttons with large text.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            catalogErrorEditAction(reason)?.let { label ->
                OutlinedButton(onClick = onChangeLogin) { Text(stringResource(label)) }
            }
            Button(onClick = onRetry) { Text(stringResource(Res.string.action_retry)) }
        }
    }
}

/** The button that opens the server's settings next to Retry, for errors a changed address or login can fix. */
fun catalogErrorEditAction(reason: OpdsException.Reason): StringResource? = when (reason) {
    OpdsException.Reason.UNAUTHORIZED -> Res.string.catalog_change_login
    OpdsException.Reason.NOT_A_CATALOGUE,
    OpdsException.Reason.CERTIFICATE,
    OpdsException.Reason.HTTP_ONLY,
    -> Res.string.catalog_edit_server
    else -> null
}

fun catalogErrorText(reason: OpdsException.Reason): StringResource = when (reason) {
    OpdsException.Reason.UNAUTHORIZED -> Res.string.catalog_error_unauthorized
    OpdsException.Reason.NOT_A_CATALOGUE -> Res.string.catalog_error_not_a_catalogue
    OpdsException.Reason.SERVER -> Res.string.catalog_error_server
    OpdsException.Reason.NETWORK -> Res.string.catalog_error_network
    OpdsException.Reason.CERTIFICATE -> Res.string.catalog_error_certificate
    OpdsException.Reason.HTTP_ONLY -> Res.string.catalog_error_http_only
    OpdsException.Reason.TOO_LARGE -> Res.string.catalog_error_too_large
    OpdsException.Reason.HOTSPOT -> Res.string.catalog_error_hotspot
    OpdsException.Reason.PASSWORD_STORAGE -> Res.string.error_password_storage
}

@Composable
private fun NavigationRow(entry: OpdsEntry, onClick: () -> Unit) {
    ListItem(
        headlineContent = { Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = entry.summary?.let { summary ->
            { Text(summary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        },
        trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) },
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun BookRow(
    entry: OpdsEntry,
    download: DownloadState?,
    inLibrary: Boolean,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpen: () -> Unit,
    thumbnail: suspend (String) -> ImageBitmap?,
) {
    val offered = entry.book != null || entry.comic != null
    val canDownload = offered && !inLibrary && download !is DownloadState.Running
    ListItem(
        leadingContent = { Thumbnail(entry.thumbnailUrl, thumbnail) },
        headlineContent = { Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Column {
                if (entry.authors.isNotEmpty()) {
                    Text(entry.authors.joinToString(", "), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                val status = when {
                    inLibrary -> stringResource(Res.string.catalog_in_library)
                    download is DownloadState.Failed -> stringResource(downloadFailureText(download.reason))
                    entry.hasOnlyOtherFormats -> stringResource(Res.string.catalog_no_epub)
                    else -> null
                }
                status?.let {
                    Text(
                        it,
                        color = if (download is DownloadState.Failed && !inLibrary) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        trailingContent = {
            when {
                inLibrary -> Icon(
                    Icons.Filled.CheckCircle,
                    // The status text already says "In your library".
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                download is DownloadState.Running -> IconButton(onClick = onCancelDownload) {
                    Box(contentAlignment = Alignment.Center) {
                        val progress = download.progress
                        if (progress == null) {
                            MotionSpinner(modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                        } else {
                            CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(28.dp), strokeWidth = 2.dp)
                        }
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(Res.string.download_cancel_description, entry.title),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                // The row already offers the download to TalkBack: one focus stop, not two.
                offered -> IconButton(onClick = onDownload, modifier = Modifier.clearAndSetSemantics {}) {
                    Icon(
                        painterResource(Res.drawable.ic_download),
                        contentDescription = stringResource(Res.string.action_download_book, entry.title),
                    )
                }
            }
        },
        modifier = if (inLibrary) {
            Modifier.clickable(onClickLabel = stringResource(Res.string.catalog_open_book), onClick = onOpen)
        } else {
            Modifier.clickable(
                enabled = canDownload,
                onClickLabel = stringResource(Res.string.action_download),
                onClick = onDownload,
            )
        },
    )
}

fun downloadFailureText(reason: DownloadFailure): StringResource = when (reason) {
    DownloadFailure.NETWORK -> Res.string.catalog_download_failed_network
    DownloadFailure.UNAUTHORIZED -> Res.string.catalog_error_unauthorized
    DownloadFailure.SERVER -> Res.string.catalog_download_failed_server
    DownloadFailure.UNREADABLE -> Res.string.catalog_download_failed_unreadable
    DownloadFailure.UNREADABLE_MANGA -> Res.string.catalog_download_failed_unreadable_manga
    DownloadFailure.COPY_PROTECTED -> Res.string.catalog_download_failed_copy_protected
    DownloadFailure.TOO_LARGE -> Res.string.catalog_download_failed_too_large
    DownloadFailure.READER -> Res.string.catalog_download_failed_reader
    DownloadFailure.HOTSPOT -> Res.string.catalog_error_hotspot
    DownloadFailure.NO_SPACE -> Res.string.catalog_download_failed_no_space
}

@Composable
private fun SeriesActions(series: SeriesState, onDownload: () -> Unit, onCancel: () -> Unit, onFollow: (Boolean) -> Unit) {
    if (series.downloading) {
        ListItem(
            leadingContent = { MotionSpinner(modifier = Modifier.size(24.dp), strokeWidth = 2.dp) },
            headlineContent = { Text(stringResource(Res.string.catalog_series_downloading)) },
            trailingContent = { TextButton(onClick = onCancel) { Text(stringResource(Res.string.action_cancel)) } },
        )
    } else if (!series.complete) {
        ListItem(
            leadingContent = { Icon(painterResource(Res.drawable.ic_download), contentDescription = null) },
            headlineContent = { Text(stringResource(Res.string.catalog_series_download)) },
            modifier = Modifier.clickable(role = Role.Button, onClick = onDownload),
        )
    }
    ListItem(
        headlineContent = { Text(stringResource(Res.string.catalog_series_follow)) },
        supportingContent = {
            Text(
                stringResource(if (series.failed) Res.string.catalog_error_network else Res.string.catalog_series_follow_details),
                color = if (series.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        trailingContent = { Switch(checked = series.followed, onCheckedChange = null) },
        modifier = Modifier.toggleable(series.followed, role = Role.Switch, onValueChange = onFollow),
    )
}

@Composable
private fun Thumbnail(url: String?, load: suspend (String) -> ImageBitmap?) {
    val image by produceState<ImageBitmap?>(initialValue = null, url) {
        value = url?.let { load(it) }
    }
    val modifier = Modifier
        .size(width = 44.dp, height = 64.dp)
        .clip(MaterialTheme.shapes.extraSmall)
        .background(MaterialTheme.colorScheme.surfaceVariant)
    val bitmap = image
    if (bitmap != null) {
        Image(bitmap, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier)
    } else {
        Box(modifier)
    }
}

private fun catalogSyncErrorText(reason: KoSyncException.Reason) = when (reason) {
    KoSyncException.Reason.UNAUTHORIZED -> Res.string.catalog_sync_error_unauthorized
    KoSyncException.Reason.SERVER -> Res.string.sync_error_server
    KoSyncException.Reason.HOTSPOT -> Res.string.catalog_error_hotspot
    KoSyncException.Reason.PASSWORD_STORAGE -> Res.string.error_password_storage
    KoSyncException.Reason.USE_HTTPS -> Res.string.sync_error_use_https
    else -> Res.string.catalog_sync_error_none
}

/** Adding a catalogue or changing its address and login. */
@Composable
fun CatalogDialog(
    editor: CatalogEditor,
    onSave: (address: String, username: String, password: String, autoImport: Boolean, syncProgress: Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var address by rememberSaveable { mutableStateOf(editor.address) }
    var username by rememberSaveable { mutableStateOf(editor.username) }
    // Not saveable: a typed password stays out of the saved instance state.
    var password by remember { mutableStateOf("") }
    var autoImport by rememberSaveable { mutableStateOf(editor.autoImport) }
    var syncProgress by rememberSaveable { mutableStateOf(editor.syncProgress) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    // Sync needs a login: without a user name the switch is off and hidden.
    val withSync = syncProgress && username.isNotBlank()
    val save = { if (address.isNotBlank()) onSave(address, username, password, autoImport, withSync) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    when {
                        editor.id != null -> Res.string.catalog_edit_title
                        editor.forManga -> Res.string.catalog_add_manga_title
                        else -> Res.string.catalog_add_title
                    },
                ),
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                if (editor.id == null) {
                    Text(stringResource(if (editor.forManga) Res.string.catalog_add_manga_message else Res.string.catalog_add_message), style = MaterialTheme.typography.bodyMedium)
                }
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text(stringResource(Res.string.catalog_address)) },
                    placeholder = { Text(stringResource(Res.string.catalog_address_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
                    enabled = !editor.checking,
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text(stringResource(Res.string.catalog_username)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    enabled = !editor.checking,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(stringResource(Res.string.catalog_password_optional)) },
                    placeholder = if (editor.hasPassword) {
                        { Text(stringResource(Res.string.catalog_password_kept)) }
                    } else {
                        null
                    },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    enabled = !editor.checking,
                )
                if (address.trim().startsWith("http://", ignoreCase = true) &&
                    (username.isNotBlank() || password.isNotEmpty() || editor.hasPassword)
                ) {
                    Text(
                        stringResource(Res.string.catalog_insecure_warning),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                // Only books come by themselves this way; a manga is followed series by series.
                if (!editor.forManga) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(autoImport, enabled = !editor.checking, role = Role.Switch) { autoImport = it },
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(stringResource(Res.string.catalog_auto_import), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                stringResource(Res.string.catalog_auto_import_details),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = autoImport, onCheckedChange = null, enabled = !editor.checking)
                    }
                }
                if (username.isNotBlank() && !editor.forManga) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(syncProgress, enabled = !editor.checking, role = Role.Switch) { syncProgress = it },
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(stringResource(Res.string.catalog_sync), style = MaterialTheme.typography.bodyMedium)
                            val other = editor.otherSyncServer
                            Text(
                                if (syncProgress && other != null) {
                                    stringResource(Res.string.catalog_sync_replaces, other)
                                } else {
                                    stringResource(Res.string.catalog_sync_details)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = syncProgress, onCheckedChange = null, enabled = !editor.checking)
                    }
                }
                editor.error?.let {
                    Text(
                        stringResource(catalogErrorText(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                editor.syncError?.let {
                    Text(
                        stringResource(catalogSyncErrorText(it)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (editor.id != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        enabled = !editor.checking,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(Res.string.catalog_delete))
                    }
                }
            }
        },
        confirmButton = {
            if (editor.checking) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    MotionSpinner(modifier = Modifier.size(24.dp))
                }
            } else {
                TextButton(onClick = save, enabled = address.isNotBlank()) {
                    Text(stringResource(Res.string.action_save))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        },
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(Res.string.catalog_delete_title)) },
            text = { Text(stringResource(Res.string.catalog_delete_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) { Text(stringResource(Res.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(Res.string.action_cancel)) }
            },
        )
    }
}
