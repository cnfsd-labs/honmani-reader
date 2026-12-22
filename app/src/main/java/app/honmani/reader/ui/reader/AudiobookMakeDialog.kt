package app.honmani.reader.ui.reader

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.audiobook_make_cap
import app.honmani.reader.sharedui.resources.audiobook_make_cap_help
import app.honmani.reader.sharedui.resources.audiobook_make_chars
import app.honmani.reader.sharedui.resources.audiobook_make_checking
import app.honmani.reader.sharedui.resources.audiobook_make_costs
import app.honmani.reader.sharedui.resources.audiobook_make_estimate
import app.honmani.reader.sharedui.resources.audiobook_make_free_tier
import app.honmani.reader.sharedui.resources.audiobook_make_hours
import app.honmani.reader.sharedui.resources.audiobook_make_key_problem
import app.honmani.reader.sharedui.resources.audiobook_make_listen_busy
import app.honmani.reader.sharedui.resources.audiobook_make_listen_note
import app.honmani.reader.sharedui.resources.audiobook_make_minutes
import app.honmani.reader.sharedui.resources.audiobook_make_mobile
import app.honmani.reader.sharedui.resources.audiobook_make_no_space
import app.honmani.reader.sharedui.resources.audiobook_make_over_cap
import app.honmani.reader.sharedui.resources.audiobook_make_price
import app.honmani.reader.sharedui.resources.audiobook_make_price_field
import app.honmani.reader.sharedui.resources.audiobook_make_price_help
import app.honmani.reader.sharedui.resources.audiobook_make_price_unknown
import app.honmani.reader.sharedui.resources.audiobook_make_sent
import app.honmani.reader.sharedui.resources.audiobook_make_start
import app.honmani.reader.sharedui.resources.audiobook_make_title
import app.honmani.reader.sharedui.resources.audiobook_make_unreadable
import app.honmani.reader.sharedui.resources.audiobook_make_voice
import app.honmani.reader.sharedui.resources.audiobook_make_voice_line
import app.honmani.reader.sharedui.resources.voice_sample_text
import app.honmani.reader.ui.VoiceSampleButton
import app.honmani.reader.ui.anki.label
import app.honmani.reader.ui.rememberVoiceSamplePlayer
import app.honmani.reader.ui.rememberWithNotifications
import java.util.Locale
import org.jetbrains.compose.resources.stringResource

/**
 * The confirmation before a book's text is sent to Google: what it costs, what is sent, the cap.
 * Start asks for the notification permission first (the work shows its progress there).
 */
@Composable
fun AudiobookMakeDialog(
    title: String,
    state: MakeState,
    model: GeneratedAudiobookModel,
    /** Read aloud or the audiobook is playing: a sample would talk over it. */
    readerSpeaking: Boolean,
    onStarted: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val withNotifications = rememberWithNotifications()
    Dialog(onDismissRequest = onDismiss, properties = DropdownDialogProperties) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(Res.string.audiobook_make_title), style = MaterialTheme.typography.headlineSmall)
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    when {
                        state.loading -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CircularProgressIndicator()
                            Text(stringResource(Res.string.audiobook_make_checking))
                        }
                        state.problem != null ->
                            Text(stringResource(Res.string.audiobook_make_key_problem, stringResource(state.problem.label())), color = MaterialTheme.colorScheme.error)
                        state.unreadable -> Text(stringResource(Res.string.audiobook_make_unreadable), color = MaterialTheme.colorScheme.error)
                        else -> Details(state, model, readerSpeaking, Formatter.formatShortFileSize(context, state.bytes))
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
                    Button(
                        onClick = { withNotifications { if (model.start()) onStarted() } },
                        enabled = state.canStart,
                    ) { Text(stringResource(Res.string.audiobook_make_start)) }
                }
            }
        }
    }
}

private val DropdownDialogProperties = DialogProperties(usePlatformDefaultWidth = false)

@Composable
private fun Details(state: MakeState, model: GeneratedAudiobookModel, readerSpeaking: Boolean, sizeText: String) {
    val context = LocalContext.current
    val minutes = state.seconds / 60
    val length = if (minutes >= 60) stringResource(Res.string.audiobook_make_hours, minutes / 60, minutes % 60) else stringResource(Res.string.audiobook_make_minutes, minutes)
    Text(stringResource(Res.string.audiobook_make_chars, java.text.NumberFormat.getIntegerInstance(Locale.forLanguageTag(androidx.compose.ui.text.intl.Locale.current.toLanguageTag())).format(state.chars), length))
    VoicePicker(state, model)
    // Closing the dialog leaves the composition, which stops a sample.
    val sample = rememberVoiceSamplePlayer()
    val sampleText = stringResource(Res.string.voice_sample_text)
    VoiceSampleButton(
        sample = sample,
        enabled = !sample.playing && !readerSpeaking && state.voice != null,
        onClick = { model.sampleVoice()?.let { sample.play(it, sampleText, 1.0) } },
        horizontalPadding = 0.dp,
    )
    Text(
        stringResource(if (readerSpeaking) Res.string.audiobook_make_listen_busy else Res.string.audiobook_make_listen_note),
        style = MaterialTheme.typography.bodySmall,
    )
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    if (state.needsPrice) {
        Text(stringResource(Res.string.audiobook_make_price_help), style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(
            value = state.typedPrice,
            onValueChange = model::typePrice,
            label = { Text(stringResource(Res.string.audiobook_make_price_field)) },
            isError = state.typedPrice.isNotBlank() && state.price == null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    state.estimateUsd?.let {
        Text(stringResource(Res.string.audiobook_make_estimate, length, sizeText, usd(it)))
    }
    Text(stringResource(Res.string.audiobook_make_costs), fontWeight = FontWeight.Bold)
    Text(stringResource(Res.string.audiobook_make_free_tier), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(Res.string.audiobook_make_sent), style = MaterialTheme.typography.bodyMedium)
    OutlinedTextField(
        value = state.capText,
        onValueChange = model::typeCap,
        label = { Text(stringResource(Res.string.audiobook_make_cap)) },
        supportingText = { Text(stringResource(Res.string.audiobook_make_cap_help)) },
        isError = state.overCap || (state.capText.isNotBlank() && state.cap == null),
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Decimal,
            autoCorrectEnabled = false,
            imeAction = ImeAction.Done,
        ),
        keyboardActions = KeyboardActions(onDone = {
            keyboard?.hide()
            focusManager.clearFocus()
        }),
        modifier = Modifier.fillMaxWidth(),
    )
    if (state.overCap) Text(stringResource(Res.string.audiobook_make_over_cap), color = MaterialTheme.colorScheme.error)
    if (state.spaceShort) {
        Text(stringResource(Res.string.audiobook_make_no_space, Formatter.formatShortFileSize(context, state.spaceNeededBytes)), color = MaterialTheme.colorScheme.error)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(state.mobileData, role = Role.Checkbox, onValueChange = model::setMobileData),
    ) {
        Checkbox(checked = state.mobileData, onCheckedChange = null)
        Text(stringResource(Res.string.audiobook_make_mobile), modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun VoicePicker(state: MakeState, model: GeneratedAudiobookModel) {
    var open by remember { mutableStateOf(false) }
    Text(stringResource(Res.string.audiobook_make_voice), style = MaterialTheme.typography.labelLarge)
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(state.voiceChoice?.let { voiceLine(it) }.orEmpty())
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (voice in state.voices) {
                DropdownMenuItem(text = { Text(voiceLine(voice)) }, onClick = { open = false; model.chooseVoice(voice.name) })
            }
        }
    }
}

@Composable
private fun voiceLine(voice: VoiceChoice): String {
    val price = voice.pricePerMillion?.let { stringResource(Res.string.audiobook_make_price, trimmed(it)) }
        ?: stringResource(Res.string.audiobook_make_price_unknown)
    return stringResource(Res.string.audiobook_make_voice_line, voice.label, price)
}

private fun trimmed(value: Double): String = if (value == Math.floor(value)) value.toLong().toString() else value.toString()
