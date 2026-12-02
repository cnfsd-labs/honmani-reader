package app.honmani.reader.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.R
import app.honmani.reader.ui.ProgressBar

/** Progress of a folder import or the library export, with a way to stop it. */
@Composable
internal fun BatchRow(batch: BatchProgress, onCancel: () -> Unit) {
    val total = batch.total
    val text = when {
        total == null -> stringResource(if (batch.exporting) R.string.library_exporting_start else R.string.library_folder_searching)
        batch.exporting -> stringResource(R.string.library_exporting, batch.done + 1, total, batch.current)
        else -> stringResource(R.string.library_folder_importing, batch.done + 1, total, batch.current)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        if (total != null && total > 0) {
            ProgressBar(progress = { batch.done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
        }
    }
}

@Composable
internal fun AddingRow(text: String, progress: Float? = null, detail: String? = null, onCancel: (() -> Unit)? = null) {
    Column(modifier = Modifier.fillMaxWidth()) {
        if (progress != null) {
            ProgressBar(progress = { progress }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
            onCancel?.let { TextButton(onClick = it) { Text(stringResource(R.string.action_cancel)) } }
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
internal fun EmptyLibrary(onAdd: () -> Unit, onFreeBooks: () -> Unit, onSample: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.library_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.library_empty_message),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        Button(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(R.string.action_add_book), modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(onClick = onSample, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(R.string.library_empty_sample))
        }
        TextButton(onClick = onFreeBooks) {
            Text(stringResource(R.string.library_empty_aozora))
        }
    }
}
