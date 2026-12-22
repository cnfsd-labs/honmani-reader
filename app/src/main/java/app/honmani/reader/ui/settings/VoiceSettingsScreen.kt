package app.honmani.reader.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.R
import app.honmani.reader.ui.InfoAction
import app.honmani.reader.anki.CardAudio
import app.honmani.reader.anki.CloudVoiceInfo
import app.honmani.reader.anki.GoogleCloudVoice
import app.honmani.reader.anki.SentenceSpeed
import app.honmani.reader.readaloud.generate.GeneratedAudiobook
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.VoiceSampleButton
import app.honmani.reader.ui.rememberVoiceSamplePlayer


/** Settings' Voice row: where spoken audio comes from; a tap opens [VoiceSettingsScreen]. */
@Composable
fun VoiceSettingsRow(onClick: () -> Unit) {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as HonmaniApplication).container.ankiSettings }
    val audio by settings.audio.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_voice)) },
        supportingContent = { Text(stringResource(audio.label())) },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
    )
}

/**
 * Voice settings: where spoken audio comes from (none, the phone's voice, Google Cloud), the
 * Google API key and voice, and a sample to listen to before choosing. The lookup panel's listen
 * button, flashcards, Anki cards and generated audiobooks all use it.
 */
@Composable
fun VoiceSettingsScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    Scaffold(topBar = { HonmaniTopAppBar(title = stringResource(R.string.settings_voice), onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            VoiceSettingsContent()
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun VoiceSettingsContent() {
    val context = LocalContext.current
    val container = remember { (context.applicationContext as HonmaniApplication).container }
    val settings = container.ankiSettings
    val audio by settings.audio.collectAsStateWithLifecycle()
    val hasKey by settings.hasGoogleKey.collectAsStateWithLifecycle()
    val voice by settings.googleVoice.collectAsStateWithLifecycle()
    val sentenceSpeed by settings.sentenceSpeed.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var keyInput by remember { mutableStateOf("") }
    val keyCheck = remember { GoogleKeyCheck(settings, scope) }
    val check = keyCheck.state
    val sample = rememberVoiceSamplePlayer()
    LaunchedEffect(audio) { sample.reset() }

    LaunchedEffect(audio, hasKey) {
        if (audio == CardAudio.GOOGLE && hasKey && keyCheck.state == null) keyCheck.check()
    }

    val sampleText = stringResource(R.string.voice_sample_text)
    fun listen() {
        val cardVoice = settings.voice { container.deviceVoice } ?: return
        // The sample is a sentence, so it plays at the sentence speed.
        sample.play(cardVoice, sampleText, sentenceSpeed.rate)
    }
    val listenEnabled = !sample.playing && (audio != CardAudio.GOOGLE || hasKey)
    Column {
        Text(
            text = stringResource(R.string.settings_voice_details),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        Text(
            text = stringResource(R.string.settings_card_audio),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
        for (option in CardAudio.entries) {
            ListItem(
                headlineContent = { Text(stringResource(option.label())) },
                supportingContent = { Text(stringResource(option.details())) },
                leadingContent = { RadioButton(selected = audio == option, onClick = null) },
                modifier = Modifier.selectable(
                    selected = audio == option,
                    role = Role.RadioButton,
                    onClick = { settings.setAudio(option) },
                ),
            )
        }
        if (audio == CardAudio.PHONE) VoiceSampleButton(sample, listenEnabled, ::listen)
        if (audio == CardAudio.GOOGLE) {
            val keyboard = LocalSoftwareKeyboardController.current
            val focusManager = LocalFocusManager.current
            val saveKey = {
                if (keyInput.isNotBlank() && keyCheck.save(keyInput)) {
                    keyInput = ""
                    keyboard?.hide()
                    focusManager.clearFocus()
                }
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.google_key)) },
                    placeholder = { if (hasKey) Text(stringResource(R.string.catalog_password_kept)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { saveKey() }),
                    trailingIcon = {
                        TextButton(
                            enabled = keyInput.isNotBlank(),
                            onClick = saveKey,
                        ) { Text(stringResource(R.string.action_save)) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                val status = when (val current = check) {
                    null -> if (hasKey) stringResource(R.string.google_key_saved) else null
                    KeyCheck.Checking -> stringResource(R.string.google_key_checking)
                    is KeyCheck.Works -> pluralStringResource(R.plurals.google_key_ok, current.voices.size, current.voices.size)
                    is KeyCheck.Failed -> stringResource(current.message)
                }
                status?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (check is KeyCheck.Failed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
                if ((check as? KeyCheck.Failed)?.canRetry == true || hasKey) {
                    var confirmRemove by remember { mutableStateOf(false) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if ((check as? KeyCheck.Failed)?.canRetry == true) {
                            OutlinedButton(onClick = keyCheck::check) {
                                Text(stringResource(R.string.google_key_check_again))
                            }
                        }
                        if (hasKey) {
                            TextButton(onClick = { confirmRemove = true }) {
                                Text(stringResource(R.string.google_key_remove))
                            }
                        }
                    }
                    if (confirmRemove) {
                        AlertDialog(
                            onDismissRequest = { confirmRemove = false },
                            title = { Text(stringResource(R.string.google_key_remove_title)) },
                            text = { Text(stringResource(R.string.google_key_remove_text)) },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmRemove = false
                                    keyCheck.remove()
                                }) { Text(stringResource(R.string.google_key_remove)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmRemove = false }) {
                                    Text(stringResource(R.string.action_cancel))
                                }
                            },
                        )
                    }
                }
                (check as? KeyCheck.Works)?.voices?.takeIf { it.isNotEmpty() }?.let { voices ->
                    VoicePicker(
                        voices = voices,
                        selected = voice ?: GoogleCloudVoice.defaultVoice(voices)?.name,
                        onSelect = { settings.setGoogleVoice(it) },
                    )
                }
                VoiceSampleButton(sample, listenEnabled, ::listen, horizontalPadding = 0.dp)
                val allowances = GeneratedAudiobook.FREE_MONTHLY_MILLIONS.joinToString(", ") { (model, millions) -> "$model ${millions}M" }
                Text(
                    text = stringResource(R.string.google_voice_price_note, allowances),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.google_key_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    InfoAction(stringResource(R.string.google_key_help_title), stringResource(R.string.google_key_help))
                }
            }
        }
        if (audio != CardAudio.OFF) {
            SentenceSpeedPicker(sentenceSpeed, onSelect = settings::setSentenceSpeed)
        }
    }
}

/** How fast example sentences are spoken; the word itself always at normal speed. */
@Composable
private fun SentenceSpeedPicker(selected: SentenceSpeed, onSelect: (SentenceSpeed) -> Unit) {
    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Text(stringResource(R.string.sentence_speed), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(R.string.sentence_speed_details),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            SentenceSpeed.entries.forEachIndexed { index, speed ->
                SegmentedButton(
                    selected = speed == selected,
                    onClick = { onSelect(speed) },
                    shape = SegmentedButtonDefaults.itemShape(index, SentenceSpeed.entries.size),
                    label = { Text(stringResource(speed.label()), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
            }
        }
    }
}

private fun SentenceSpeed.label(): Int = when (this) {
    SentenceSpeed.NORMAL -> R.string.sentence_speed_normal
    SentenceSpeed.SLOWER -> R.string.sentence_speed_slower
    SentenceSpeed.SLOW -> R.string.sentence_speed_slow
}

/** Picks a Google voice; listed as "Aoede · Chirp3-HD · female · $30 per 1M characters". */
@Composable
private fun VoicePicker(voices: List<CloudVoiceInfo>, selected: String?, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = voices.firstOrNull { it.name == selected } ?: voices.first()
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(stringResource(R.string.google_voice) + ": " + voiceLabel(current))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for (voice in voices) {
                DropdownMenuItem(
                    text = { Text(voiceLabel(voice)) },
                    onClick = {
                        onSelect(voice.name)
                        open = false
                    },
                )
            }
        }
    }
}

@Composable
private fun voiceLabel(voice: CloudVoiceInfo): String {
    val price = GeneratedAudiobook.pricePerMillion(voice.name)
        ?.let { stringResource(R.string.audiobook_make_price, if (it == Math.floor(it)) it.toLong().toString() else it.toString()) }
        ?: stringResource(R.string.audiobook_make_price_unknown)
    return listOfNotNull(voice.shortName, voice.model, voice.gender?.lowercase(), price).joinToString(" · ")
}

private fun CardAudio.label(): Int = when (this) {
    CardAudio.OFF -> R.string.card_audio_off
    CardAudio.PHONE -> R.string.card_audio_phone
    CardAudio.GOOGLE -> R.string.card_audio_google
}

private fun CardAudio.details(): Int = when (this) {
    CardAudio.OFF -> R.string.card_audio_off_details
    CardAudio.PHONE -> R.string.card_audio_phone_details
    CardAudio.GOOGLE -> R.string.card_audio_google_details
}
