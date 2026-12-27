package app.honmani.reader.ui.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.words.Ahead
import app.honmani.reader.data.words.UnknownWords
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.pluralOf
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_clear
import app.honmani.reader.sharedui.resources.book_coverage_all
import app.honmani.reader.sharedui.resources.prepare_button
import app.honmani.reader.sharedui.resources.prepare_done
import app.honmani.reader.sharedui.resources.prepare_top
import app.honmani.reader.sharedui.resources.unknown_words_all
import app.honmani.reader.sharedui.resources.unknown_words_capped
import app.honmani.reader.sharedui.resources.unknown_words_chapter_all
import app.honmani.reader.sharedui.resources.unknown_words_chapter_capped
import app.honmani.reader.sharedui.resources.unknown_words_chapter_none
import app.honmani.reader.sharedui.resources.unknown_words_end_of_book
import app.honmani.reader.sharedui.resources.unknown_words_look_up
import app.honmani.reader.sharedui.resources.unknown_words_next_chapter
import app.honmani.reader.sharedui.resources.unknown_words_rest_all
import app.honmani.reader.sharedui.resources.unknown_words_rest_capped
import app.honmani.reader.sharedui.resources.unknown_words_rest_none
import app.honmani.reader.sharedui.resources.unknown_words_title
import app.honmani.reader.sharedui.resources.unknown_words_uses
import app.honmani.reader.sharedui.resources.unknown_words_whole_book
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.stats.StatisticsViewModel
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.MotionSpinner
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** "Top 20" ticks this many words. */
private const val PREPARE_TOP = 20

/**
 * The words of a book the reader does not know yet, the most used first (at most
 * [UnknownWords.LIMIT]), to choose from before reading it. A tap on a word ticks it, the
 * magnifier beside it takes a look in the dictionary without making it a word being learned.
 * "Next chapter" narrows the list to the chapter ahead of the reading point.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UnknownWordsSheet(contentHash: String, viewModel: StatisticsViewModel, onDismiss: () -> Unit) {
    val messages = rememberMessages()
    val actions = LocalPlatformActions.current
    val ofChapter = viewModel.unknownWordsOfChapter
    val flow = remember(contentHash, ofChapter) {
        if (ofChapter) viewModel.unknownWordsAhead(contentHash) else viewModel.unknownWords(contentHash)
    }
    val unknown: UnknownWords? by flow.collectAsStateWithLifecycle(null)
    // Words ticked to learn before reading ("Prepare"), most used first like the list.
    val chosen = remember(contentHash) { mutableStateListOf<String>() }
    var preparing by remember { mutableStateOf(false) }
    LaunchedEffect(unknown?.words) {
        val visible = unknown?.words?.mapTo(HashSet()) { it.key } ?: return@LaunchedEffect
        chosen.removeAll { it !in visible }
    }
    PullDownSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.navigationBarsPadding()) {
            Text(
                text = stringResource(Res.string.unknown_words_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            RangePicker(ofChapter) { chapter ->
                // Ticks of the other list would be learned unseen.
                chosen.clear()
                viewModel.unknownWordsOfChapter = chapter
            }
            val found = unknown
            when {
                found == null -> MotionSpinner(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(32.dp),
                )
                found.words.isEmpty() -> Text(
                    text = stringResource(
                        when (found.ahead) {
                            null -> Res.string.book_coverage_all
                            Ahead.CHAPTER -> Res.string.unknown_words_chapter_none
                            Ahead.REST_OF_BOOK -> Res.string.unknown_words_rest_none
                            Ahead.END_OF_BOOK -> Res.string.unknown_words_end_of_book
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                )
                else -> {
                    val selectedKeys = found.words.map { it.key }.filter { it in chosen }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 24.dp, end = 16.dp),
                    ) {
                        Text(
                            text = when {
                                found.total > found.words.size -> stringResource(
                                    when (found.ahead) {
                                        null -> Res.string.unknown_words_capped
                                        Ahead.CHAPTER -> Res.string.unknown_words_chapter_capped
                                        else -> Res.string.unknown_words_rest_capped
                                    },
                                    number(found.words.size.toLong()),
                                    number(found.total.toLong()),
                                )
                                else -> pluralStringResource(
                                    when (found.ahead) {
                                        null -> Res.plurals.unknown_words_all
                                        Ahead.CHAPTER -> Res.plurals.unknown_words_chapter_all
                                        else -> Res.plurals.unknown_words_rest_all
                                    },
                                    found.total,
                                    number(found.total.toLong()),
                                )
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .weight(1f)
                                .padding(vertical = 4.dp),
                        )
                        if (selectedKeys.isNotEmpty()) {
                            TextButton(onClick = { chosen.clear() }) { Text(stringResource(Res.string.action_clear)) }
                        }
                        TextButton(onClick = {
                            chosen.clear()
                            chosen.addAll(found.words.take(PREPARE_TOP).map { it.key })
                        }) { Text(stringResource(Res.string.prepare_top, PREPARE_TOP)) }
                    }
                    LazyColumn(modifier = Modifier.weight(1f, fill = false), overscrollEffect = null) {
                        itemsIndexed(found.words, key = { _, word -> word.key }) { _, word ->
                            val selected = word.key in chosen
                            ListItem(
                                headlineContent = { Text(word.key) },
                                leadingContent = { Checkbox(checked = selected, onCheckedChange = null) },
                                trailingContent = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = pluralStringResource(Res.plurals.unknown_words_uses, word.uses, number(word.uses.toLong())),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        IconButton(onClick = { actions.openInDictionary(word.key, preview = true) }) {
                                            Icon(
                                                Icons.Filled.Search,
                                                contentDescription = stringResource(Res.string.unknown_words_look_up, word.key),
                                            )
                                        }
                                    }
                                },
                                colors = ListItemDefaults.colors(
                                    containerColor = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = SELECTED_ALPHA)
                                    } else {
                                        Color.Transparent
                                    },
                                ),
                                modifier = Modifier.toggleable(value = selected, role = Role.Checkbox) { checked ->
                                    if (checked) chosen += word.key else chosen -= word.key
                                },
                            )
                            HorizontalDivider()
                        }
                    }
                    if (selectedKeys.isNotEmpty()) {
                        Button(
                            enabled = !preparing,
                            onClick = {
                                preparing = true
                                viewModel.prepare(contentHash, selectedKeys) { added ->
                                    preparing = false
                                    chosen.clear()
                                    messages.show(pluralOf(Res.plurals.prepare_done, added, added))
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 12.dp),
                        ) { Text(pluralStringResource(Res.plurals.prepare_button, selectedKeys.size, selectedKeys.size)) }
                    }
                }
            }
        }
    }
}

/** "Whole book" or "Next chapter" (from the reading point, see `ChapterAhead`). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RangePicker(ofChapter: Boolean, onPick: (Boolean) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 8.dp)
            .height(IntrinsicSize.Min),
    ) {
        listOf(false, true).forEachIndexed { index, chapter ->
            SegmentedButton(
                selected = chapter == ofChapter,
                onClick = { onPick(chapter) },
                modifier = Modifier.fillMaxHeight(),
                shape = SegmentedButtonDefaults.itemShape(index, 2),
                icon = {},
                label = {
                    Text(stringResource(if (chapter) Res.string.unknown_words_next_chapter else Res.string.unknown_words_whole_book))
                },
            )
        }
    }
}

private const val SELECTED_ALPHA = 0.5f
