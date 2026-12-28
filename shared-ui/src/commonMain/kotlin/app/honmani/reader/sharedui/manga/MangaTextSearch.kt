package app.honmani.reader.sharedui.manga

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.manga.MangaPageOcr
import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.lookup.Romaji
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.manga_find
import app.honmani.reader.sharedui.resources.manga_find_hint
import app.honmani.reader.sharedui.resources.manga_find_none
import app.honmani.reader.sharedui.resources.manga_find_ready
import app.honmani.reader.sharedui.resources.manga_page
import app.honmani.reader.ui.PullDownSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/** Finds what is said in a chapter, in the text already read from its pages. */
internal object MangaTextSearch {
    /** [text] is the speech bubble's, found from [start] until [end]. */
    data class Hit(val pageIndex: Int, val text: String, val start: Int, val end: Int)

    private const val MOST = 200

    /** Hiragana and katakana, upper and lower case, full and half width alike. */
    private fun plain(text: String): String =
        JapaneseText.toHiragana(text.map { if (it in '！'..'～') it - 0xFEE0 else it }.joinToString("").lowercase())

    fun find(pages: List<MangaPageOcr>, query: String): List<Hit> {
        val typed = query.filterNot { it.isWhitespace() }
        if (typed.isEmpty()) return emptyList()
        // Without a Japanese keyboard "na-su" finds ナース; "icu" stays what it is.
        val kana = if (Romaji.isRomaji(typed)) Romaji.toKana(typed).takeIf { it.pending.isEmpty() }?.kana else null
        val ways = listOfNotNull(plain(typed), kana?.let(::plain)).distinct()
        return buildList {
            for (page in pages) for (bubble in page.bubbles) {
                val text = bubble.text.filterNot { it.isWhitespace() }
                val searched = plain(text)
                // Lower case can be longer than what it was made from: then the places would not match.
                if (searched.length != text.length) continue
                val wanted = ways.firstOrNull { it in searched } ?: continue
                val at = searched.indexOf(wanted)
                add(Hit(page.pageIndex, text, at, at + wanted.length))
                if (size == MOST) return@buildList
            }
        }
    }
}

/** Looks for a word in the open chapter; [pages] are those whose text is read, out of [pageCount]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MangaTextSearchSheet(pages: suspend () -> List<MangaPageOcr>, pageCount: Int, onOpen: (Int) -> Unit, onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var read by remember { mutableStateOf<List<MangaPageOcr>?>(null) }
    var hits by remember { mutableStateOf<List<MangaTextSearch.Hit>>(emptyList()) }
    // Read again with each word: more pages may have been read since.
    LaunchedEffect(query) {
        val now = withContext(Dispatchers.IO) { pages() }
        hits = withContext(Dispatchers.Default) { MangaTextSearch.find(now, query) }
        read = now
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) { focus.requestFocus() }
    PullDownSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(Res.string.manga_find)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).focusRequester(focus),
            )
            val ready = read
            val note = when {
                ready == null -> null
                ready.size < pageCount -> stringResource(Res.string.manga_find_ready, ready.size, pageCount)
                query.isBlank() -> stringResource(Res.string.manga_find_hint)
                else -> null
            }
            for (line in listOfNotNull(if (ready != null && query.isNotBlank() && hits.isEmpty()) stringResource(Res.string.manga_find_none) else null, note)) {
                Text(
                    line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), modifier = Modifier.weight(1f, fill = false)) {
                items(hits) { hit ->
                    ListItem(
                        headlineContent = {
                            Text(
                                buildAnnotatedString {
                                    append(hit.text.substring(0, hit.start))
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)) {
                                        append(hit.text.substring(hit.start, hit.end))
                                    }
                                    append(hit.text.substring(hit.end))
                                },
                            )
                        },
                        supportingContent = { Text(stringResource(Res.string.manga_page, hit.pageIndex + 1)) },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable(role = Role.Button) { onOpen(hit.pageIndex) },
                    )
                }
            }
        }
    }
}
