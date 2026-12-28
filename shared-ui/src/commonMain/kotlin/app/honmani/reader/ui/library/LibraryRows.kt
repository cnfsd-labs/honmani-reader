package app.honmani.reader.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add_book
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.library_empty_aozora
import app.honmani.reader.sharedui.resources.library_empty_dictionaries
import app.honmani.reader.sharedui.resources.library_empty_dictionaries_get
import app.honmani.reader.sharedui.resources.library_empty_dictionaries_loading
import app.honmani.reader.sharedui.resources.library_empty_message
import app.honmani.reader.sharedui.resources.library_empty_sample
import app.honmani.reader.sharedui.resources.library_empty_title
import app.honmani.reader.sharedui.resources.library_exporting
import app.honmani.reader.sharedui.resources.library_exporting_start
import app.honmani.reader.sharedui.resources.library_folder_importing
import app.honmani.reader.sharedui.resources.library_folder_searching
import app.honmani.reader.sharedui.resources.library_sample_dictionary_message
import app.honmani.reader.sharedui.resources.library_sample_dictionary_title
import app.honmani.reader.sharedui.resources.library_sample_just_read
import app.honmani.reader.sharedui.resources.lookup_open_dictionaries
import app.honmani.reader.ui.EmptyArt
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.MotionLinearProgress
import org.jetbrains.compose.resources.stringResource

/** Progress of a folder import or the library export, with a way to stop it. */
@Composable
internal fun BatchRow(batch: BatchProgress, onCancel: () -> Unit) {
    val total = batch.total
    val text = when {
        total == null -> stringResource(if (batch.exporting) Res.string.library_exporting_start else Res.string.library_folder_searching)
        batch.exporting -> stringResource(Res.string.library_exporting, batch.done + 1, total, batch.current)
        else -> stringResource(Res.string.library_folder_importing, batch.done + 1, total, batch.current)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (total != null && total > 0) {
            ProgressBar(progress = { batch.done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
        } else {
            MotionLinearProgress(modifier = Modifier.fillMaxWidth())
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = 8.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(vertical = 8.dp),
            )
            TextButton(onClick = onCancel) { Text(stringResource(Res.string.action_cancel)) }
        }
    }
}

@Composable
internal fun AddingRow(text: String, progress: Float? = null, detail: String? = null, onCancel: (() -> Unit)? = null) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (progress != null) {
            ProgressBar(progress = { progress }, modifier = Modifier.fillMaxWidth())
        } else {
            MotionLinearProgress(modifier = Modifier.fillMaxWidth())
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 16.dp, end = if (onCancel == null) 16.dp else 8.dp),
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(top = 8.dp, bottom = if (detail == null) 8.dp else 0.dp),
            )
            onCancel?.let { TextButton(onClick = it) { Text(stringResource(Res.string.action_cancel)) } }
        }
        detail?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
        }
    }
}

@Composable
internal fun EmptyLibrary(
    onAdd: () -> Unit,
    onFreeBooks: () -> Unit,
    onSample: () -> Unit,
    dictionaries: DictionaryNeed = DictionaryNeed.NONE,
    onOpenDictionaries: () -> Unit = {},
) {
    // Asked before the first book opens: in it, a tap on a word would find nothing.
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(Res.string.library_sample_dictionary_title)) },
            text = { Text(stringResource(Res.string.library_sample_dictionary_message)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    onOpenDictionaries()
                }) { Text(stringResource(Res.string.library_empty_dictionaries_get)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    asking = false
                    onSample()
                }) { Text(stringResource(Res.string.library_sample_just_read)) }
            },
        )
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EmptyShelfCover()
        Text(
            text = stringResource(Res.string.library_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(Res.string.library_empty_message),
            style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        // The introduction offered the sample book first: whoever comes here without it has books to bring.
        Button(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(Res.string.action_add_book), modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(
            onClick = { if (dictionaries == DictionaryNeed.MISSING) asking = true else onSample() },
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text(stringResource(Res.string.library_empty_sample))
        }
        TextButton(onClick = onFreeBooks) {
            Text(stringResource(Res.string.library_empty_aozora))
        }
        if (dictionaries != DictionaryNeed.NONE) DictionaryHint(dictionaries, onOpenDictionaries)
    }
}

/** Whether tapping a word can answer yet. */
internal enum class DictionaryNeed {
    NONE,
    MISSING,
    DOWNLOADING,
}

/** Said before the first tap on a word goes nowhere. */
@Composable
private fun DictionaryHint(need: DictionaryNeed, onOpen: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = if (LocalEInk.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = Modifier.padding(top = 24.dp).widthIn(max = 420.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 4.dp),
        ) {
            val missing = need == DictionaryNeed.MISSING
            Text(
                stringResource(if (missing) Res.string.library_empty_dictionaries else Res.string.library_empty_dictionaries_loading),
                style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                textAlign = TextAlign.Center,
            )
            TextButton(onClick = onOpen) {
                Text(stringResource(if (missing) Res.string.library_empty_dictionaries_get else Res.string.lookup_open_dictionaries))
            }
        }
    }
}

/** The first book to come, as a stitched cover. */
@Composable
private fun EmptyShelfCover() {
    val shape = RoundedCornerShape(10.dp)
    val eInk = LocalEInk.current
    EmptyArt {
        PlaceholderCover(
            title = "はじめての本", // "a first book": decoration, not UI text
            modifier = Modifier
                .width(96.dp)
                .aspectRatio(2f / 3f)
                .then(if (eInk) Modifier else Modifier.shadow(3.dp, shape))
                .clip(shape)
                .then(if (eInk) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier),
        )
    }
}
