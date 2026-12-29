package app.honmani.reader.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_retry
import app.honmani.reader.sharedui.resources.lookup_open_dictionaries
import app.honmani.reader.sharedui.resources.radical_search
import app.honmani.reader.sharedui.resources.search_empty_hint
import app.honmani.reader.sharedui.resources.search_english_pending
import app.honmani.reader.sharedui.resources.search_failed
import app.honmani.reader.sharedui.resources.search_hint
import app.honmani.reader.sharedui.resources.search_history
import app.honmani.reader.sharedui.resources.search_history_clear
import app.honmani.reader.sharedui.resources.search_history_remove
import app.honmani.reader.sharedui.resources.search_in_your_words
import app.honmani.reader.sharedui.resources.search_nothing_found
import app.honmani.reader.sharedui.resources.search_recent_words
import app.honmani.reader.sharedui.resources.words_search_clear
import app.honmani.reader.ui.ClearFocusWithKeyboard
import app.honmani.reader.ui.onboarding.noDictionariesText
import app.honmani.reader.ui.text.rememberTypedText
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.stringResource

/**
 * The dictionary search field: results follow every key, so the keyboard's search key only closes it.
 * The button at its end opens the radical picker, which inserts a kanji at the cursor.
 */
@Composable
fun SearchField(
    query: String,
    onQuery: (String) -> Unit,
    focusRequester: FocusRequester,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val typed = rememberTypedText(query)
    val field = typed.field
    fun change(value: TextFieldValue) {
        typed.type(value)?.let(onQuery)
    }
    var picking by rememberSaveable { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    ClearFocusWithKeyboard()
    // A thin pill: the page puts it at the bottom, within the thumb's reach.
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        // As the app's other search fields have it.
        border = if (focused) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp).padding(start = 16.dp)) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            val hint = stringResource(Res.string.search_hint)
            Box(modifier = Modifier.weight(1f).padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                if (field.text.isEmpty()) {
                    // The field below carries the hint as its label: not read twice.
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                }
                BasicTextField(
                    value = field,
                    onValueChange = ::change,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = hint },
                )
            }
            if (field.text.isNotEmpty()) {
                IconButton(onClick = {
                    change(TextFieldValue(""))
                    focusRequester.requestFocus()
                }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.words_search_clear))
                }
            }
            val radicalSearch = stringResource(Res.string.radical_search)
            val keyboard = LocalSoftwareKeyboardController.current
            IconButton(
                onClick = {
                    keyboard?.hide()
                    picking = true
                },
                modifier = Modifier.semantics { contentDescription = radicalSearch },
            ) {
                // "Radical": no icon says it better.
                Text("部首", style = MaterialTheme.typography.titleSmall, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
    if (picking) {
        RadicalPicker(
            onPick = { kanji ->
                val at = field.selection
                val text = field.text.replaceRange(at.min, at.max, kanji)
                change(TextFieldValue(text, TextRange(at.min + kanji.length)))
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/**
 * Above the field while searching: the dictionaries' words, then the saved words that match
 * ([words], "In your words"); with an empty field, the last searches and the words looked up last.
 */
@Composable
fun SearchContent(
    query: String,
    results: SearchResults,
    words: List<WordEntity>,
    history: List<String>,
    /** The words looked up last in books, shown while the field is empty. */
    recentWords: List<WordEntity> = emptyList(),
    onOpenGroup: (LookupGroup) -> Unit,
    onOpenWord: (WordEntity) -> Unit,
    onHistory: (String) -> Unit,
    onForget: (String) -> Unit,
    onForgetAll: () -> Unit,
    /** Runs the failed search again. */
    onRetry: () -> Unit = {},
    /** Opens Settings → Dictionaries (shown while none is installed). */
    onOpenDictionaries: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    // Each query's results get their own list position, starting at the top: one shared state
    // would follow a keyed row of the previous results wherever it moved.
    val listState = rememberSaveable(results.query, saver = LazyListState.Saver) { LazyListState() }
    // From the top: the first result is the most relevant one (the order of [LookupGroups]).
    LazyColumn(modifier = modifier, state = listState) {
        if (!results.dictionariesAvailable) {
            item(key = "none") {
                Column {
                    Message(noDictionariesText())
                    TextButton(onClick = onOpenDictionaries, modifier = Modifier.padding(start = 8.dp)) {
                        Text(stringResource(Res.string.lookup_open_dictionaries))
                    }
                }
            }
            return@LazyColumn
        }
        if (query.isBlank()) {
            if (history.isEmpty() && recentWords.isEmpty()) {
                item(key = "hint") {
                    Message(stringResource(Res.string.search_empty_hint))
                }
            } else if (history.isNotEmpty()) {
                item(key = "history") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 8.dp)) {
                        SectionTitle(stringResource(Res.string.search_history), Modifier.weight(1f))
                        TextButton(onClick = onForgetAll) { Text(stringResource(Res.string.search_history_clear)) }
                    }
                }
                items(history, key = { "h:$it" }) { text ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onHistory(text) }
                            .padding(start = 16.dp),
                    ) {
                        Text(
                            text,
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { onForget(text) }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(Res.string.search_history_remove, text),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (recentWords.isNotEmpty()) {
                item(key = "recent words") {
                    SectionTitle(stringResource(Res.string.search_recent_words), Modifier.padding(horizontal = 16.dp))
                }
                items(recentWords, key = { "r:${it.id}" }) { word ->
                    ResultRow(word.expression, FuriganaOverride.reading(word.expression, word.reading, word.furigana), word.gloss) { onOpenWord(word) }
                }
            }
            return@LazyColumn
        }
        when {
            results.failed && results.query == query -> item(key = "failed") {
                Column {
                    Message(stringResource(Res.string.search_failed))
                    TextButton(onClick = onRetry, modifier = Modifier.padding(start = 8.dp)) {
                        Text(stringResource(Res.string.action_retry))
                    }
                }
            }
            results.groups.isEmpty() && results.query == query ->
                item(key = "empty") { Message(stringResource(Res.string.search_nothing_found, query.trim())) }
        }
        if (results.englishPending && results.query == query) {
            item(key = "english") { Message(stringResource(Res.string.search_english_pending)) }
        }
        // The last results stay until the next ones are ready: no flicker while typing.
        // The most relevant result, the first, is shown larger.
        itemsIndexed(results.groups, key = { _, it -> "d:${it.expression}:${it.reading}" }) { index, group ->
            ResultRow(
                expression = group.expression,
                reading = group.reading,
                meaning = group.sections.firstOrNull()?.senses.orEmpty().take(MEANINGS).joinToString("; ") { it.glosses.joinToString(", ") },
                onClick = { onOpenGroup(group) },
                prominent = index == 0,
            )
        }
        if (words.isNotEmpty()) {
            item(key = "words") {
                Column {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    SectionTitle(stringResource(Res.string.search_in_your_words), Modifier.padding(horizontal = 16.dp))
                }
            }
            items(words, key = { "w:${it.id}" }) { word ->
                ResultRow(
                    word.expression,
                    FuriganaOverride.reading(word.expression, word.reading, word.furigana),
                    word.gloss,
                ) { onOpenWord(word) }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(vertical = 12.dp)
            .semantics { heading() },
    )
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(16.dp),
    )
}

/** A word: written form and reading on one line, its first meanings below; [prominent] for the best match. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultRow(expression: String, reading: String, meaning: String, prominent: Boolean = false, onClick: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.Bottom,
        ) {
            Text(
                expression,
                style = (if (prominent) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleMedium).ja(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (reading.isNotEmpty() && reading != expression) {
                Text(
                    reading,
                    style = (if (prominent) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium).ja(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (meaning.isNotEmpty()) {
            Text(
                meaning,
                style = (if (prominent) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium).ja(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Meanings a result shows on its line. */
private const val MEANINGS = 3
