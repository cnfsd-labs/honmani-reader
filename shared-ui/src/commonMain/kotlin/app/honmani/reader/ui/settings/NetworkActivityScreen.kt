package app.honmani.reader.ui.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.diagnostics.NetworkEntry
import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkOutcome
import app.honmani.reader.diagnostics.NetworkPurpose
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.dateTimeText
import app.honmani.reader.sharedui.platform.fileSizeText
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.network_activity_clear
import app.honmani.reader.sharedui.resources.network_activity_details
import app.honmani.reader.sharedui.resources.network_activity_empty
import app.honmani.reader.sharedui.resources.network_activity_title
import app.honmani.reader.sharedui.resources.network_purpose_ai_explain
import app.honmani.reader.sharedui.resources.network_purpose_audiobook
import app.honmani.reader.sharedui.resources.network_purpose_book_server
import app.honmani.reader.sharedui.resources.network_purpose_dictionary
import app.honmani.reader.sharedui.resources.network_purpose_examples
import app.honmani.reader.sharedui.resources.network_purpose_font
import app.honmani.reader.sharedui.resources.network_purpose_free_books_book
import app.honmani.reader.sharedui.resources.network_purpose_free_books_list
import app.honmani.reader.sharedui.resources.network_purpose_manga_covers
import app.honmani.reader.sharedui.resources.network_purpose_manga_ocr_models
import app.honmani.reader.sharedui.resources.network_purpose_manga_tracking
import app.honmani.reader.sharedui.resources.network_purpose_ocr_models
import app.honmani.reader.sharedui.resources.network_purpose_sync
import app.honmani.reader.sharedui.resources.network_purpose_voice
import app.honmani.reader.sharedui.resources.network_purpose_wanikani
import app.honmani.reader.sharedui.resources.network_purpose_word_recordings
import app.honmani.reader.sharedui.resources.network_result_answered
import app.honmani.reader.sharedui.resources.network_result_no_connection
import app.honmani.reader.sharedui.resources.network_result_not_found
import app.honmani.reader.sharedui.resources.network_result_refused
import app.honmani.reader.sharedui.resources.network_result_secure_connection
import app.honmani.reader.sharedui.resources.network_result_server_error
import app.honmani.reader.sharedui.resources.network_result_server_not_found
import app.honmani.reader.sharedui.resources.network_result_sign_in_refused
import app.honmani.reader.sharedui.resources.network_result_timed_out
import app.honmani.reader.ui.HonmaniTopAppBar
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

private fun NetworkPurpose.title(): StringResource = when (this) {
    NetworkPurpose.DICTIONARY -> Res.string.network_purpose_dictionary
    NetworkPurpose.BOOK_SERVER -> Res.string.network_purpose_book_server
    NetworkPurpose.PROGRESS_SYNC -> Res.string.network_purpose_sync
    NetworkPurpose.GOOGLE_VOICE -> Res.string.network_purpose_voice
    NetworkPurpose.GOOGLE_AUDIOBOOK -> Res.string.network_purpose_audiobook
    NetworkPurpose.WANIKANI -> Res.string.network_purpose_wanikani
    NetworkPurpose.FREE_BOOKS_LIST -> Res.string.network_purpose_free_books_list
    NetworkPurpose.FREE_BOOKS_BOOK -> Res.string.network_purpose_free_books_book
    NetworkPurpose.FONT -> Res.string.network_purpose_font
    NetworkPurpose.EXAMPLES -> Res.string.network_purpose_examples
    NetworkPurpose.WORD_RECORDINGS -> Res.string.network_purpose_word_recordings
    NetworkPurpose.OCR_MODELS -> Res.string.network_purpose_ocr_models
    NetworkPurpose.MANGA_OCR_MODELS -> Res.string.network_purpose_manga_ocr_models
    NetworkPurpose.MANGA_COVERS -> Res.string.network_purpose_manga_covers
    NetworkPurpose.MANGA_TRACKING -> Res.string.network_purpose_manga_tracking
    NetworkPurpose.AI_EXPLAIN -> Res.string.network_purpose_ai_explain
}

private fun NetworkOutcome.phrase(): StringResource? = when (this) {
    NetworkOutcome.ANSWERED -> Res.string.network_result_answered
    NetworkOutcome.SIGN_IN_REFUSED -> Res.string.network_result_sign_in_refused
    NetworkOutcome.NOT_FOUND -> Res.string.network_result_not_found
    NetworkOutcome.REFUSED -> Res.string.network_result_refused
    NetworkOutcome.SERVER_ERROR -> Res.string.network_result_server_error
    NetworkOutcome.SERVER_NOT_FOUND -> Res.string.network_result_server_not_found
    NetworkOutcome.NO_CONNECTION -> Res.string.network_result_no_connection
    NetworkOutcome.TIMED_OUT -> Res.string.network_result_timed_out
    NetworkOutcome.SECURE_CONNECTION_FAILED -> Res.string.network_result_secure_connection
    NetworkOutcome.OTHER -> null
}

/** "Sign-in refused (HTTP 401)", "Server not found", or the raw result if there is no phrase for it. */
@Composable
private fun NetworkEntry.readableResult(): String {
    val phrase = outcome.phrase()?.let { stringResource(it) } ?: return result
    return if (status != null) "$phrase ($result)" else phrase
}

/**
 * The latest requests Honmani made to the network: when, what for, which server (only its
 * host), and how it went. The list lives in memory and is never sent anywhere.
 */
@Composable
fun NetworkActivityScreen(onBack: () -> Unit, log: NetworkLog = NetworkLog.shared) {
    PlatformBackHandler(onBack = onBack)
    val entries by log.flow.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            HonmaniTopAppBar(
                title = stringResource(Res.string.network_activity_title),
                onBack = onBack,
                actions = {
                    TextButton(
                        onClick = log::clear,
                        enabled = entries.isNotEmpty(),
                    ) { Text(stringResource(Res.string.network_activity_clear)) }
                },
            )
        },
    ) { padding ->
        LazyColumn(modifier = Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    text = stringResource(Res.string.network_activity_details),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            if (entries.isEmpty()) {
                item {
                    Text(
                        text = stringResource(Res.string.network_activity_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            itemsIndexed(entries) { _, entry ->
                ListItem(
                    overlineContent = {
                        Text(
                            dateTimeText(entry.time)
                        )
                    },
                    headlineContent = { Text(stringResource(entry.purpose.title())) },
                    supportingContent = {
                        val size = entry.bytes?.let { "  ·  " + fileSizeText(it) }.orEmpty()
                        Text(entry.host + "  ·  " + entry.readableResult() + size)
                    },
                )
                HorizontalDivider()
            }
        }
    }
}
