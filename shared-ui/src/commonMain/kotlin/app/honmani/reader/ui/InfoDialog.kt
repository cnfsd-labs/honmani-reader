package app.honmani.reader.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.honmani.reader.sharedui.reader.CoverPage
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_ok
import app.honmani.reader.sharedui.resources.info_description
import app.honmani.reader.ui.theme.LocalEInk
import org.jetbrains.compose.resources.stringResource

/**
 * A small info icon; the explanation it stands for opens in an [InfoDialog] instead of taking room on the screen.
 * [topic] names what it explains, so a screen reader tells several info icons on one screen apart ("About Level").
 */
@Composable
fun InfoButton(topic: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            Icons.Outlined.Info,
            contentDescription = stringResource(Res.string.info_description, topic),
            tint = LocalContentColor.current.copy(alpha = if (LocalEInk.current) 1f else 0.7f),
        )
    }
}

/** An explanation in plain words, closed with OK. */
@Composable
fun InfoDialog(title: String, text: String, onDismiss: () -> Unit) {
    CoverPage()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Column(modifier = Modifier.verticalScroll(rememberScrollState())) { Text(text) } },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_ok)) } },
    )
}

/** An [InfoButton] that opens its own [InfoDialog]: the info slot of a settings row. */
@Composable
fun InfoAction(title: String, text: String, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    InfoButton(topic = title, onClick = { open = true }, modifier = modifier)
    if (open) InfoDialog(title = title, text = text, onDismiss = { open = false })
}
