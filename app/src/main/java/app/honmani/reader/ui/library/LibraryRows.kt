package app.honmani.reader.ui.library

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add_book
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.library_empty_aozora
import app.honmani.reader.sharedui.resources.library_empty_message
import app.honmani.reader.sharedui.resources.library_empty_sample
import app.honmani.reader.sharedui.resources.library_empty_title
import app.honmani.reader.sharedui.resources.library_exporting
import app.honmani.reader.sharedui.resources.library_exporting_start
import app.honmani.reader.sharedui.resources.library_folder_importing
import app.honmani.reader.sharedui.resources.library_folder_searching
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.motionBounce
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
internal fun EmptyLibrary(onAdd: () -> Unit, onFreeBooks: () -> Unit, onSample: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // A stitched cover tilts into place, as the first book to come; left out at large font sizes,
        // where the buttons need the room.
        if (LocalDensity.current.fontScale <= 1.3f) EmptyShelfCover()
        Text(
            text = stringResource(Res.string.library_empty_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(Res.string.library_empty_message),
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
        )
        Button(onClick = onAdd) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Text(stringResource(Res.string.action_add_book), modifier = Modifier.padding(start = 8.dp))
        }
        OutlinedButton(onClick = onSample, modifier = Modifier.padding(top = 8.dp)) {
            Text(stringResource(Res.string.library_empty_sample))
        }
        TextButton(onClick = onFreeBooks) {
            Text(stringResource(Res.string.library_empty_aozora))
        }
    }
}

/** A book-shaped invitation above the empty library's title: it drops in with a little bounce. */
@Composable
private fun EmptyShelfCover() {
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { arrived = true }
    val settle by animateFloatAsState(if (arrived) 1f else 0f, motionBounce(), label = "first cover")
    val shape = RoundedCornerShape(10.dp)
    val eInk = LocalEInk.current
    PlaceholderCover(
        title = "はじめての本", // "a first book": decoration, not UI text
        modifier = Modifier
            .padding(bottom = 24.dp)
            .width(96.dp)
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                rotationZ = -4f - 10f * (1f - settle)
                val scale = 0.85f + 0.15f * settle
                scaleX = scale
                scaleY = scale
                alpha = settle.coerceIn(0f, 1f)
            }
            .then(if (eInk) Modifier else Modifier.shadow(3.dp, shape))
            .clip(shape)
            .then(if (eInk) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier),
    )
}
