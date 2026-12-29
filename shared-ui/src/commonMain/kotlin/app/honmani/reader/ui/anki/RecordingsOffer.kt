package app.honmani.reader.ui.anki

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.ocr.bytesToMbInt
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.recordings_offer_download
import app.honmani.reader.sharedui.resources.recordings_offer_keep
import app.honmani.reader.sharedui.resources.recordings_offer_text
import app.honmani.reader.sharedui.resources.recordings_offer_title
import org.jetbrains.compose.resources.stringResource

/** Asks once, when the device's voice has said its first word, whether to download people's recordings instead. */
@Composable
internal fun RecordingsOffer() {
    val container = LocalHonmaniContainer.current
    val asked by container.offerRecordings.collectAsStateWithLifecycle()
    if (!asked) return
    AlertDialog(
        onDismissRequest = { container.answerRecordings(download = false) },
        title = { Text(stringResource(Res.string.recordings_offer_title)) },
        text = { Text(stringResource(Res.string.recordings_offer_text)) },
        confirmButton = {
            TextButton(onClick = { container.answerRecordings(download = true) }) {
                Text(stringResource(Res.string.recordings_offer_download, bytesToMbInt(container.wordRecordings.sizeBytes)))
            }
        },
        dismissButton = {
            TextButton(onClick = { container.answerRecordings(download = false) }) { Text(stringResource(Res.string.recordings_offer_keep)) }
        },
    )
}
