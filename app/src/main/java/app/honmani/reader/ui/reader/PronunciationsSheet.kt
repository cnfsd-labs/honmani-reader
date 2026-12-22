package app.honmani.reader.ui.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.PRONUNCIATION_READING_MAX
import app.honmani.reader.data.library.PRONUNCIATION_TEXT_MAX
import app.honmani.reader.data.library.PronunciationEntity
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.action_undo
import app.honmani.reader.sharedui.resources.pronunciation_add
import app.honmani.reader.sharedui.resources.pronunciation_delete
import app.honmani.reader.sharedui.resources.pronunciation_explain
import app.honmani.reader.sharedui.resources.pronunciation_reading_label
import app.honmani.reader.sharedui.resources.pronunciation_removed
import app.honmani.reader.sharedui.resources.pronunciation_suggestions
import app.honmani.reader.sharedui.resources.pronunciation_text_label
import app.honmani.reader.sharedui.resources.pronunciation_title
import app.honmani.reader.ui.PullDownSheet
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Read aloud pronunciations of this book: "read this text as that" pairs applied before the voice
 * speaks. A row edits, the bin removes with an Undo; the plus adds one; below, words whose furigana
 * the reader corrected are offered with a tap.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PronunciationsSheet(
    items: List<PronunciationEntity>,
    /** Corrected furigana of the Words list as (text, reading), minus what is already here. */
    suggestions: List<Pair<String, String>>,
    onSave: (text: String, reading: String, replacing: PronunciationEntity?) -> Unit,
    onDelete: (PronunciationEntity) -> Unit,
    onUndoDelete: (PronunciationEntity) -> Unit,
    onDismiss: () -> Unit,
    /** Back (not a tap outside): returns to the reader menu; null closes like a tap outside. */
    onBack: (() -> Unit)? = null,
) {
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val removed = stringResource(Res.string.pronunciation_removed)
    val undo = stringResource(Res.string.action_undo)
    // Kept saveable by id (null = new rule) so an edit in progress survives backgrounding.
    var editingOpen by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    PullDownSheet(onDismiss = onDismiss, properties = menuReturnSheetProperties(onBack)) {
        MenuReturnBack(onBack)
        Box(modifier = Modifier.navigationBarsPadding()) {
            val uniqueSuggestions = remember(suggestions) { suggestions.distinct() }
            LazyColumn(contentPadding = PaddingValues(bottom = 48.dp), overscrollEffect = null) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(Res.string.pronunciation_title), style = MaterialTheme.typography.titleMedium) },
                        supportingContent = { Text(stringResource(Res.string.pronunciation_explain)) },
                        trailingContent = {
                            IconButton(onClick = {
                                editingId = null
                                editingOpen = true
                            }) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.pronunciation_add))
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
                items(items, key = { it.id }) { item ->
                    ListItem(
                        headlineContent = { Text("${item.text} → ${item.reading}", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                        trailingContent = {
                            IconButton(onClick = {
                                onDelete(item)
                                scope.launch {
                                    snackbar.currentSnackbarData?.dismiss()
                                    val result = snackbar.showSnackbar(removed, undo, duration = SnackbarDuration.Long)
                                    if (result == SnackbarResult.ActionPerformed) onUndoDelete(item)
                                }
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = stringResource(Res.string.pronunciation_delete))
                            }
                        },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        modifier = Modifier.clickable {
                            editingId = item.id
                            editingOpen = true
                        },
                    )
                }
                if (uniqueSuggestions.isNotEmpty()) {
                    item {
                        HorizontalDivider()
                        Text(
                            stringResource(Res.string.pronunciation_suggestions),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
                        )
                    }
                    items(uniqueSuggestions, key = { "suggest:${it.first}:${it.second}" }) { (text, reading) ->
                        ListItem(
                            headlineContent = { Text("$text → $reading", maxLines = 2, overflow = TextOverflow.Ellipsis) },
                            trailingContent = {
                                TextButton(onClick = { onSave(text, reading, null) }) { Text(stringResource(Res.string.action_add)) }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                        )
                    }
                }
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }
    if (editingOpen) {
        val existing = editingId?.let { id -> items.find { it.id == id } }
        if (editingId == null || existing != null) {
            PronunciationDialog(
                initialText = existing?.text.orEmpty(),
                initialReading = existing?.reading.orEmpty(),
                onSave = { t, r ->
                    onSave(t, r, existing)
                    editingOpen = false
                    editingId = null
                },
                onDismiss = {
                    editingOpen = false
                    editingId = null
                },
            )
        }
    }
}

@Composable
private fun PronunciationDialog(initialText: String, initialReading: String, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initialText) }
    var reading by rememberSaveable { mutableStateOf(initialReading) }
    val canSave = text.isNotBlank() && reading.isNotBlank()
    val submit = { if (canSave) onSave(text.trim(), reading.trim()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.pronunciation_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(PRONUNCIATION_TEXT_MAX) },
                    label = { Text(stringResource(Res.string.pronunciation_text_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                )
                OutlinedTextField(
                    value = reading,
                    onValueChange = { reading = it.take(PRONUNCIATION_READING_MAX) },
                    label = { Text(stringResource(Res.string.pronunciation_reading_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = submit, enabled = canSave) {
                Text(stringResource(Res.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}
