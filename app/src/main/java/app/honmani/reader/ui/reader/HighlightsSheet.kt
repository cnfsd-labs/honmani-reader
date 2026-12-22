package app.honmani.reader.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.book_search_position
import app.honmani.reader.sharedui.resources.bookmark_go_there
import app.honmani.reader.sharedui.resources.highlight_delete
import app.honmani.reader.sharedui.resources.highlight_list_empty
import app.honmani.reader.sharedui.resources.highlight_removed
import app.honmani.reader.sharedui.resources.highlight_share
import app.honmani.reader.sharedui.resources.highlight_share_all
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * The reader's highlights in this book, in reading order: a tap jumps there, the bin removes one
 * with an Undo. Each row shows the passage (two lines at most), its colour and where it is.
 * [onShare] sends one highlight, or all of them, to the share sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HighlightsSheet(
    highlights: List<HighlightEntity>,
    onOpen: (HighlightEntity) -> Unit,
    onDelete: (HighlightEntity) -> Unit,
    onUndoDelete: (HighlightEntity) -> Unit,
    onShare: (List<HighlightEntity>) -> Unit,
    onDismiss: () -> Unit,
    /** Back (not a tap outside): returns to the reader menu; null closes like a tap outside. */
    onBack: (() -> Unit)? = null,
    /** The reading position: the list starts scrolled to the highlight last passed. */
    here: Long? = null,
) {
    // Item 0 is "Share all", which stays in view when the reader has passed no highlight yet.
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = BookPlace.lastPassed(highlights.map { it.start }, here)?.plus(1) ?: 0,
    )
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val goThere = stringResource(Res.string.bookmark_go_there)
    val removed = stringResource(Res.string.highlight_removed)
    val undo = stringResource(Res.string.action_undo)
    PullDownSheet(onDismiss = onDismiss, properties = menuReturnSheetProperties(onBack)) {
        MenuReturnBack(onBack)
        Box(modifier = Modifier.navigationBarsPadding()) {
            if (highlights.isEmpty()) {
                Text(
                    stringResource(Res.string.highlight_list_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 64.dp),
                )
            } else {
                LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 48.dp), overscrollEffect = null) {
                    item(key = "share-all") {
                        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onShare(highlights) }) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(Res.string.highlight_share_all))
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
                            supportingContent = { Text(stringResource(Res.string.book_search_position, highlight.percent)) },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { onShare(listOf(highlight)) }) {
                                        Icon(Icons.Filled.Share, contentDescription = stringResource(Res.string.highlight_share))
                                    }
                                    IconButton(onClick = {
                                        onDelete(highlight)
                                        scope.launch {
                                            snackbar.currentSnackbarData?.dismiss()
                                            val result = snackbar.showSnackbar(removed, undo, duration = SnackbarDuration.Long)
                                            if (result == SnackbarResult.ActionPerformed) onUndoDelete(highlight)
                                        }
                                    }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = stringResource(Res.string.highlight_delete),
                                            tint = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier.clickable(onClickLabel = goThere) { onOpen(highlight) },
                        )
                    }
                }
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
}
