package app.honmani.reader.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.anki.AnkiCard
import app.honmani.reader.anki.AnkiNoteTypeInfo
import app.honmani.reader.anki.CardStyle
import app.honmani.reader.data.words.Sentences
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_mark_known_from_anki
import app.honmani.reader.sharedui.resources.anki_connect_connected
import app.honmani.reader.sharedui.resources.anki_connect_test
import app.honmani.reader.sharedui.resources.anki_connect_unreachable
import app.honmani.reader.sharedui.resources.anki_deck
import app.honmani.reader.sharedui.resources.anki_deck_details
import app.honmani.reader.sharedui.resources.anki_deck_honmani
import app.honmani.reader.sharedui.resources.anki_known_summary
import app.honmani.reader.sharedui.resources.anki_list_failed
import app.honmani.reader.sharedui.resources.anki_tags
import app.honmani.reader.sharedui.resources.anki_tags_details
import app.honmani.reader.sharedui.resources.card_preview_back
import app.honmani.reader.sharedui.resources.card_preview_front
import app.honmani.reader.sharedui.resources.card_style
import app.honmani.reader.sharedui.resources.card_style_custom
import app.honmani.reader.sharedui.resources.card_style_details
import app.honmani.reader.sharedui.resources.card_style_honmani
import app.honmani.reader.sharedui.resources.card_style_sentence
import app.honmani.reader.sharedui.resources.card_style_summary
import app.honmani.reader.sharedui.resources.custom_note_type
import app.honmani.reader.sharedui.resources.custom_note_type_current
import app.honmani.reader.sharedui.resources.custom_note_type_none_chosen
import app.honmani.reader.sharedui.resources.onboarding_preview_gloss_en
import app.honmani.reader.sharedui.resources.onboarding_preview_prefix
import app.honmani.reader.sharedui.resources.onboarding_preview_reading
import app.honmani.reader.sharedui.resources.onboarding_preview_suffix
import app.honmani.reader.sharedui.resources.onboarding_preview_word
import app.honmani.reader.sharedui.resources.sentence_ends
import app.honmani.reader.sharedui.resources.sentence_ends_default
import app.honmani.reader.sharedui.resources.sentence_ends_details
import app.honmani.reader.sharedui.resources.sentence_ends_save
import app.honmani.reader.sharedui.resources.settings_anki
import app.honmani.reader.sharedui.resources.settings_anki_details
import app.honmani.reader.sharedui.resources.settings_anki_row
import app.honmani.reader.sharedui.resources.settings_anki_summary
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.InfoAction
import app.honmani.reader.ui.anki.KnownFromAnkiDialogs
import app.honmani.reader.ui.anki.label
import app.honmani.reader.ui.anki.rememberAnkiAccess
import app.honmani.reader.ui.anki.rememberAnkiEnabled
import app.honmani.reader.ui.anki.rememberKnownFromAnki
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** Settings' Anki row: the switch and the deck; a tap opens [AnkiSettingsScreen]. */
@Composable
fun AnkiSettingsRow(onClick: () -> Unit) {
    val messages = rememberMessages()
    val settings = LocalHonmaniContainer.current.ankiSettings
    val deck by settings.deck.collectAsStateWithLifecycle()
    val enabled = rememberAnkiEnabled()
    Column {
        SettingsSwitchRow(SettingsEntry.ANKI_CARDS, checked = enabled, onCheckedChange = settings::setEnabled)
        if (enabled) {
            ListItem(
                headlineContent = { Text(stringResource(Res.string.settings_anki_row)) },
                supportingContent = { Text(stringResource(Res.string.settings_anki_summary, deck)) },
                modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
            )
        }
    }
}

/**
 * Anki settings: the deck and the card type. Where card audio comes from is in [VoiceSettingsScreen].
 */
@Composable
fun AnkiSettingsScreen(onBack: () -> Unit) {
    PlatformBackHandler(onBack = onBack)
    Scaffold(topBar = { HonmaniTopAppBar(title = stringResource(Res.string.settings_anki), onBack = onBack) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
        ) {
            AnkiSettingsContent()
        }
    }
}

@Composable
private fun AnkiSettingsContent() {
    val container = LocalHonmaniContainer.current
    val settings = container.ankiSettings
    val deck by settings.deck.collectAsStateWithLifecycle()
    val audiobookSentences by settings.audiobookSentences.collectAsStateWithLifecycle()
    val cardStyle by settings.cardStyle.collectAsStateWithLifecycle()
    val tags by settings.tags.collectAsStateWithLifecycle()
    val bookTag by settings.bookTag.collectAsStateWithLifecycle()
    val sentenceEnds by settings.sentenceEnds.collectAsStateWithLifecycle()
    val customName by settings.customNoteTypeName.collectAsStateWithLifecycle()
    var customTypes by remember { mutableStateOf<List<AnkiNoteTypeInfo>?>(null) }
    val anki = rememberAnkiAccess()
    val knownFromAnki = rememberKnownFromAnki("anki_settings")
    val scope = rememberCoroutineScope()

    fun showListFailed() {
        container.showMessage(textOf(Res.string.anki_list_failed))
    }

    fun openCustomNoteType() {
        anki.whenReady {
            scope.launch {
                val types = withContext(Dispatchers.IO) {
                    try {
                        container.ankiApi.noteTypes()
                    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        logWarning("Honmani.anki", "Could not list the AnkiDroid note types", e)
                        // Another app's provider: its problems must not close Honmani.
                        null
                    }
                }
                // A collection always has note types: none means AnkiDroid gave no answer.
                if (types.isNullOrEmpty()) showListFailed() else customTypes = types
            }
        }
    }


    Column {
        Text(
            text = stringResource(Res.string.settings_anki_details),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
        )
        if (LocalPlatformActions.current.supportsAnkiConnect) AnkiConnectTest()
        DeckPicker(
            deck = deck,
            onOpen = { show ->
                anki.whenReady {
                    scope.launch {
                        val names = withContext(Dispatchers.IO) {
                            try {
                                container.ankiApi.deckNames()
                            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                logWarning("Honmani.anki", "Could not list the AnkiDroid decks", e)
                                // Another app's provider: its problems must not close Honmani.
                                null
                            }
                        }
                        // A collection always has a deck: none means AnkiDroid gave no answer.
                        if (names.isNullOrEmpty()) showListFailed() else show(names)
                    }
                }
            },
            onSelect = settings::setDeck,
        )
        CardStylePicker(
            cardStyle,
            onSelect = { if (it == CardStyle.CUSTOM) openCustomNoteType() else settings.setCardStyle(it) },
        )
        if (cardStyle == CardStyle.CUSTOM) {
            ListItem(
                headlineContent = { Text(stringResource(Res.string.custom_note_type)) },
                supportingContent = {
                    Text(
                        customName?.let { stringResource(Res.string.custom_note_type_current, it) }
                            ?: stringResource(Res.string.custom_note_type_none_chosen),
                    )
                },
                modifier = Modifier.shownIfSought(Res.string.custom_note_type).clickable(role = Role.Button, onClick = ::openCustomNoteType),
            )
        }
        customTypes?.let { types ->
            CustomNoteTypeDialog(types, settings, onDismiss = { customTypes = null })
        }
        TextRow(
            Res.string.anki_tags, Res.string.anki_tags_details, tags, shown = (listOf(AnkiCard.TAG) + tags).joinToString(" ").trim(),
            default = null, onChange = settings::setTags,
        )
        SettingsSwitchRow(SettingsEntry.ANKI_BOOK_TAG, checked = bookTag, onCheckedChange = settings::setBookTag)
        TextRow(
            Res.string.sentence_ends, Res.string.sentence_ends_details, sentenceEnds, shown = sentenceEnds,
            default = Sentences.DEFAULT_ENDS, onChange = settings::setSentenceEnds,
        )
        ListItem(
            headlineContent = { Text(stringResource(Res.string.action_mark_known_from_anki)) },
            supportingContent = { Text(stringResource(Res.string.anki_known_summary)) },
            modifier = Modifier.shownIfSought(Res.string.action_mark_known_from_anki).clickable(role = Role.Button, onClick = knownFromAnki::start),
        )
        KnownFromAnkiDialogs(knownFromAnki)
        AnkiAnswersSection()
        if (container.audiobooks != null) {
            SettingsSwitchRow(
                SettingsEntry.ANKI_AUDIOBOOK_SENTENCES,
                checked = audiobookSentences,
                onCheckedChange = settings::setAudiobookSentences,
            )
        }
    }
}

/** How Honmani reaches Anki on this computer, and a button that tries it. */
@Composable
private fun AnkiConnectTest() {
    val ankiApi = LocalHonmaniContainer.current.ankiApi
    val scope = rememberCoroutineScope()
    var testing by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf<Boolean?>(null) }
    ListItem(
        modifier = Modifier.shownIfSought(SettingsEntry.ANKI_CONNECT.title),
        headlineContent = { Text(stringResource(SettingsEntry.ANKI_CONNECT.title)) },
        supportingContent = {
            Column {
                Text(stringResource(SettingsEntry.ANKI_CONNECT.summary!!))
                OutlinedButton(
                    enabled = !testing,
                    onClick = {
                        testing = true
                        connected = null
                        scope.launch {
                            try {
                                connected = withContext(Dispatchers.IO) { ankiApi.packageName() != null }
                            } finally {
                                testing = false
                            }
                        }
                    },
                    modifier = Modifier.padding(top = 8.dp),
                ) { Text(stringResource(Res.string.anki_connect_test)) }
                connected?.let {
                    Text(
                        stringResource(if (it) Res.string.anki_connect_connected else Res.string.anki_connect_unreachable),
                        color = if (it) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
    )
}

/**
 * The deck new cards go to: Honmani's own, or one of AnkiDroid's, listed when opened ([onOpen]
 * asks AnkiDroid and calls back with its deck names).
 */
@Composable
private fun DeckPicker(
    deck: String,
    onOpen: (show: (List<String>) -> Unit) -> Unit,
    onSelect: (String) -> Unit,
) {
    var decks by remember { mutableStateOf<List<String>?>(null) }
    ListItem(
        modifier = Modifier.shownIfSought(Res.string.anki_deck),
        headlineContent = { Text(stringResource(Res.string.anki_deck)) },
        // The deck sits under the text: a long name ("Japanese::Core2k::Vocab") beside it squeezes
        // the text at large font sizes.
        supportingContent = {
            Column {
                Text(stringResource(Res.string.anki_deck_details))
                Box(modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedButton(onClick = { onOpen { names -> decks = names } }) {
                        Text(deck, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    DropdownMenu(expanded = decks != null, onDismissRequest = { decks = null }) {
                        val others = (decks.orEmpty() + deck).filter { it != AnkiCard.DECK }.distinct().sorted()
                        for (name in listOf(AnkiCard.DECK) + others) {
                            DropdownMenuItem(
                                text = {
                                    Text(if (name == AnkiCard.DECK) stringResource(Res.string.anki_deck_honmani, name) else name)
                                },
                                onClick = {
                                    onSelect(name)
                                    decks = null
                                },
                            )
                        }
                    }
                }
            }
        },
    )
}

/** Which note type new cards use: Honmani's own, or the sentence-only one. */
@Composable
private fun CardStylePicker(selected: CardStyle, onSelect: (CardStyle) -> Unit) {
    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.shownIfSought(Res.string.card_style)) {
            Text(stringResource(Res.string.card_style), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            InfoAction(stringResource(Res.string.card_style), stringResource(Res.string.card_style_details))
        }
        Text(
            text = stringResource(Res.string.card_style_summary),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(IntrinsicSize.Min)) {
            CardStyle.entries.forEachIndexed { index, style ->
                SegmentedButton(
                    selected = style == selected,
                    onClick = { onSelect(style) },
                    modifier = Modifier.fillMaxHeight(),
                    shape = SegmentedButtonDefaults.itemShape(index, CardStyle.entries.size),
                    label = {
                        val label = when (style) {
                            CardStyle.HONMANI -> Res.string.card_style_honmani
                            CardStyle.SENTENCE -> Res.string.card_style_sentence
                            CardStyle.CUSTOM -> Res.string.card_style_custom
                        }
                        Text(stringResource(label), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    },
                )
            }
        }
        // What the reader's own note type looks like only Anki knows.
        if (selected != CardStyle.CUSTOM) CardPreview(selected)
    }
}

/** Front and back of a new card of [style], small, with a sample word. */
@Composable
private fun CardPreview(style: CardStyle) {
    val word = stringResource(Res.string.onboarding_preview_word)
    val reading = stringResource(Res.string.onboarding_preview_reading)
    val meaning = stringResource(Res.string.onboarding_preview_gloss_en)
    val sentence = buildAnnotatedString {
        append(stringResource(Res.string.onboarding_preview_prefix))
        withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)) { append(word) }
        append(stringResource(Res.string.onboarding_preview_suffix))
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp).height(IntrinsicSize.Min),
    ) {
        PreviewSide(Res.string.card_preview_front) {
            if (style == CardStyle.HONMANI) Text(word, style = MaterialTheme.typography.titleLarge.ja())
            Text(sentence, style = MaterialTheme.typography.bodyMedium.ja(), textAlign = TextAlign.Center)
        }
        PreviewSide(Res.string.card_preview_back) {
            if (style == CardStyle.SENTENCE) Text(word, style = MaterialTheme.typography.titleMedium.ja())
            Text(reading, style = MaterialTheme.typography.bodyMedium.ja())
            Text(meaning, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun RowScope.PreviewSide(label: StringResource, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.weight(1f).fillMaxHeight(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(12.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

/** A short text to set ([value], shown as [shown]); a tap opens a field with Save, Cancel and, if there is one, the [default]. */
@Composable
private fun TextRow(title: StringResource, details: StringResource, value: String, shown: String, default: String?, onChange: (String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    ListItem(
        headlineContent = { Text(stringResource(title)) },
        supportingContent = { Text(shown) },
        modifier = Modifier.shownIfSought(title).clickable(role = Role.Button) { open = true },
    )
    if (open) {
        var draft by rememberSaveable { mutableStateOf(value) }
        val save = {
            onChange(draft)
            open = false
        }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(title)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(stringResource(details), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { save() }),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = save) { Text(stringResource(Res.string.sentence_ends_save)) }
            },
            dismissButton = {
                Row {
                    if (default != null) {
                        TextButton(onClick = { onChange(default); open = false }) { Text(stringResource(Res.string.sentence_ends_default)) }
                    }
                    TextButton(onClick = { open = false }) { Text(stringResource(Res.string.action_cancel)) }
                }
            },
        )
    }
}
