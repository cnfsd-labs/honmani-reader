package app.honmani.reader.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.anki.CardAudio
import app.honmani.reader.anki.CloudVoiceInfo
import app.honmani.reader.anki.GoogleCloudVoice
import app.honmani.reader.anki.SentenceSpeed
import app.honmani.reader.anki.WordRecordings
import app.honmani.reader.readaloud.generate.GeneratedAudiobook
import app.honmani.reader.sharedui.ocr.OcrBundleRow
import app.honmani.reader.sharedui.ocr.bytesToMbInt
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.audiobook_make_price
import app.honmani.reader.sharedui.resources.audiobook_make_price_unknown
import app.honmani.reader.sharedui.resources.card_audio_google
import app.honmani.reader.sharedui.resources.card_audio_google_details
import app.honmani.reader.sharedui.resources.card_audio_off
import app.honmani.reader.sharedui.resources.card_audio_off_details
import app.honmani.reader.sharedui.resources.card_audio_phone
import app.honmani.reader.sharedui.resources.card_audio_phone_details
import app.honmani.reader.sharedui.resources.catalog_password_kept
import app.honmani.reader.sharedui.resources.google_key
import app.honmani.reader.sharedui.resources.google_key_check_again
import app.honmani.reader.sharedui.resources.google_key_checking
import app.honmani.reader.sharedui.resources.google_key_help
import app.honmani.reader.sharedui.resources.google_key_help_title
import app.honmani.reader.sharedui.resources.google_key_ok
import app.honmani.reader.sharedui.resources.google_key_remove
import app.honmani.reader.sharedui.resources.google_key_remove_text
import app.honmani.reader.sharedui.resources.google_key_remove_title
import app.honmani.reader.sharedui.resources.google_key_saved
import app.honmani.reader.sharedui.resources.google_key_summary
import app.honmani.reader.sharedui.resources.google_voice
import app.honmani.reader.sharedui.resources.google_voice_price_note
import app.honmani.reader.sharedui.resources.recordings_address
import app.honmani.reader.sharedui.resources.recordings_address_details
import app.honmani.reader.sharedui.resources.recordings_address_silent
import app.honmani.reader.sharedui.resources.recordings_address_trying
import app.honmani.reader.sharedui.resources.recordings_address_works
import app.honmani.reader.sharedui.resources.recordings_address_wrong
import app.honmani.reader.sharedui.resources.recordings_pack_details
import app.honmani.reader.sharedui.resources.recordings_pack_title
import app.honmani.reader.sharedui.resources.recordings_title
import app.honmani.reader.sharedui.resources.sentence_speed
import app.honmani.reader.sharedui.resources.sentence_speed_details
import app.honmani.reader.sharedui.resources.sentence_speed_normal
import app.honmani.reader.sharedui.resources.sentence_speed_slow
import app.honmani.reader.sharedui.resources.sentence_speed_slower
import app.honmani.reader.sharedui.resources.settings_card_audio
import app.honmani.reader.sharedui.resources.settings_voice
import app.honmani.reader.sharedui.resources.settings_voice_details
import app.honmani.reader.sharedui.resources.voice_sample_text
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.InfoAction
import app.honmani.reader.ui.VoiceSampleButton
import app.honmani.reader.ui.onboarding.messageRes
import app.honmani.reader.ui.rememberVoiceSamplePlayer
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Settings' Voice row: where spoken audio comes from; a tap opens [VoiceSettingsScreen]. */
@Composable
fun VoiceSettingsRow(onClick: () -> Unit) {
    val settings = LocalHonmaniContainer.current.ankiSettings
    val audio by settings.audio.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text(stringResource(Res.string.settings_voice)) },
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
    PlatformBackHandler(onBack = onBack)
    Scaffold(topBar = { HonmaniTopAppBar(title = stringResource(Res.string.settings_voice), onBack = onBack) }) { padding ->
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
    val container = LocalHonmaniContainer.current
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

    val sampleText = stringResource(Res.string.voice_sample_text)
    fun listen() {
        val cardVoice = settings.voice { container.deviceVoice } ?: return
        // The sample is a sentence, so it plays at the sentence speed.
        sample.play(cardVoice, sampleText, sentenceSpeed.rate)
    }
    val listenEnabled = !sample.playing && (audio != CardAudio.GOOGLE || hasKey)
    Column {
        Text(
            text = stringResource(Res.string.settings_voice_details),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        Text(
            text = stringResource(Res.string.settings_card_audio),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.shownIfSought(Res.string.settings_card_audio).padding(start = 16.dp, end = 16.dp, top = 12.dp),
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
                    label = { Text(stringResource(Res.string.google_key)) },
                    placeholder = { if (hasKey) Text(stringResource(Res.string.catalog_password_kept)) },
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
                        ) { Text(stringResource(Res.string.action_save)) }
                    },
                    modifier = Modifier.shownIfSought(Res.string.google_key).fillMaxWidth(),
                )
                val status = when (val current = check) {
                    null -> if (hasKey) stringResource(Res.string.google_key_saved) else null
                    KeyCheck.Checking -> stringResource(Res.string.google_key_checking)
                    is KeyCheck.Works -> pluralStringResource(Res.plurals.google_key_ok, current.voices.size, current.voices.size)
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
                                Text(stringResource(Res.string.google_key_check_again))
                            }
                        }
                        if (hasKey) {
                            TextButton(onClick = { confirmRemove = true }) {
                                Text(stringResource(Res.string.google_key_remove))
                            }
                        }
                    }
                    if (confirmRemove) {
                        AlertDialog(
                            onDismissRequest = { confirmRemove = false },
                            title = { Text(stringResource(Res.string.google_key_remove_title)) },
                            text = { Text(stringResource(Res.string.google_key_remove_text)) },
                            confirmButton = {
                                TextButton(onClick = {
                                    confirmRemove = false
                                    keyCheck.remove()
                                }) { Text(stringResource(Res.string.google_key_remove)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { confirmRemove = false }) {
                                    Text(stringResource(Res.string.action_cancel))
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
                    text = stringResource(Res.string.google_voice_price_note, allowances),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(Res.string.google_key_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    InfoAction(stringResource(Res.string.google_key_help_title), stringResource(Res.string.google_key_help))
                }
            }
        }
        RecordingsSection()
        if (audio != CardAudio.OFF) {
            SentenceSpeedPicker(sentenceSpeed, onSelect = settings::setSentenceSpeed)
        }
    }
}

/** Recordings of words by people, which go before the voice: a download, and an address of the reader's own. */
@Composable
private fun RecordingsSection() {
    val container = LocalHonmaniContainer.current
    val recordings = container.wordRecordings
    val installed by recordings.isInstalled.collectAsStateWithLifecycle()
    val download by container.wordRecordingsDownload.state.collectAsStateWithLifecycle()
    val address by container.ankiSettings.recordingsAddress.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var input by rememberSaveable(address) { mutableStateOf(address.orEmpty()) }
    // null: not tried; else whether a recording came.
    var tried by remember { mutableStateOf<Boolean?>(null) }
    var trying by remember { mutableStateOf(false) }
    val changed = input.trim() != address.orEmpty()
    val fits = input.isBlank() || WordRecordings.isAddress(input)
    fun save() {
        if (!fits || trying) return
        val wanted = input.trim()
        container.ankiSettings.setRecordingsAddress(wanted)
        tried = null
        if (wanted.isNotEmpty()) {
            trying = true
            scope.launch {
                try {
                    tried = recordings.tryAddress(wanted)
                } finally {
                    trying = false
                }
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
        Text(stringResource(Res.string.recordings_title), modifier = Modifier.shownIfSought(Res.string.recordings_title), style = MaterialTheme.typography.bodyLarge)
        OcrBundleRow(
            title = stringResource(Res.string.recordings_pack_title),
            description = stringResource(Res.string.recordings_pack_details),
            installed = installed,
            installedBytes = recordings.sizeBytes,
            catalogSizeMb = bytesToMbInt(recordings.sizeBytes),
            downloading = download.running,
            fraction = download.fraction,
            error = download.error?.let { stringResource(it.messageRes()) },
            onDownload = container.wordRecordingsDownload::start,
            onDelete = { scope.launch { recordings.delete() } },
        )
        OutlinedTextField(
            value = input,
            onValueChange = {
                input = it
                tried = null
            },
            singleLine = true,
            label = { Text(stringResource(Res.string.recordings_address)) },
            placeholder = { Text("https://…?term={term}&reading={reading}") },
            isError = !fits || tried == false,
            supportingText = {
                Text(
                    stringResource(
                        when {
                            !fits -> Res.string.recordings_address_wrong
                            trying -> Res.string.recordings_address_trying
                            tried == true -> Res.string.recordings_address_works
                            tried == false -> Res.string.recordings_address_silent
                            else -> Res.string.recordings_address_details
                        },
                    ),
                )
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { save() }),
            trailingIcon = { TextButton(enabled = changed && fits, onClick = ::save) { Text(stringResource(Res.string.action_save)) } },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** How fast example sentences are spoken; the word itself always at normal speed. */
@Composable
private fun SentenceSpeedPicker(selected: SentenceSpeed, onSelect: (SentenceSpeed) -> Unit) {
    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Text(stringResource(Res.string.sentence_speed), modifier = Modifier.shownIfSought(Res.string.sentence_speed), style = MaterialTheme.typography.bodyLarge)
        Text(
            text = stringResource(Res.string.sentence_speed_details),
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

private fun SentenceSpeed.label(): StringResource = when (this) {
    SentenceSpeed.NORMAL -> Res.string.sentence_speed_normal
    SentenceSpeed.SLOWER -> Res.string.sentence_speed_slower
    SentenceSpeed.SLOW -> Res.string.sentence_speed_slow
}

/** Picks a Google voice; listed as "Aoede · Chirp3-HD · female · $30 per 1M characters". */
@Composable
private fun VoicePicker(voices: List<CloudVoiceInfo>, selected: String?, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = voices.firstOrNull { it.name == selected } ?: voices.first()
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text(stringResource(Res.string.google_voice) + ": " + voiceLabel(current))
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
        ?.let { stringResource(Res.string.audiobook_make_price, if (it == Math.floor(it)) it.toLong().toString() else it.toString()) }
        ?: stringResource(Res.string.audiobook_make_price_unknown)
    return listOfNotNull(voice.shortName, voice.model, voice.gender?.lowercase(), price).joinToString(" · ")
}

private fun CardAudio.label(): StringResource = when (this) {
    CardAudio.OFF -> Res.string.card_audio_off
    CardAudio.PHONE -> Res.string.card_audio_phone
    CardAudio.GOOGLE -> Res.string.card_audio_google
}

private fun CardAudio.details(): StringResource = when (this) {
    CardAudio.OFF -> Res.string.card_audio_off_details
    CardAudio.PHONE -> Res.string.card_audio_phone_details
    CardAudio.GOOGLE -> Res.string.card_audio_google_details
}
