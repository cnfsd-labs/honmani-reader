package app.honmani.reader.ui.decks

import app.honmani.reader.sharedui.resources.deck_share_note
import app.honmani.reader.sharedui.resources.anki_answers
import app.honmani.reader.ui.anki.rememberAnkiAccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import app.honmani.reader.data.review.ReviewScope
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.decks.DeckRole
import app.honmani.reader.data.decks.DeckSample
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.deck_add
import app.honmani.reader.sharedui.resources.deck_add_hint
import app.honmani.reader.sharedui.resources.deck_add_words
import app.honmani.reader.sharedui.resources.deck_again
import app.honmani.reader.sharedui.resources.deck_card_type
import app.honmani.reader.sharedui.resources.deck_copying
import app.honmani.reader.sharedui.resources.deck_example
import app.honmani.reader.sharedui.resources.deck_example_none
import app.honmani.reader.sharedui.resources.deck_example_sound
import app.honmani.reader.sharedui.resources.deck_example_sound_sentence
import app.honmani.reader.sharedui.resources.deck_example_sound_word
import app.honmani.reader.sharedui.resources.deck_field_none
import app.honmani.reader.sharedui.resources.deck_fields
import app.honmani.reader.sharedui.resources.deck_how
import app.honmani.reader.sharedui.resources.deck_left
import app.honmani.reader.sharedui.resources.deck_left_none
import app.honmani.reader.sharedui.resources.deck_left_repeated
import app.honmani.reader.sharedui.resources.deck_left_which
import app.honmani.reader.sharedui.resources.deck_next_example
import app.honmani.reader.sharedui.resources.deck_play_sound
import app.honmani.reader.sharedui.resources.deck_play_sound_note
import app.honmani.reader.sharedui.resources.deck_progress
import app.honmani.reader.sharedui.resources.deck_progress_none
import app.honmani.reader.sharedui.resources.deck_progress_note
import app.honmani.reader.sharedui.resources.deck_schedule
import app.honmani.reader.sharedui.resources.deck_schedule_fitted
import app.honmani.reader.sharedui.resources.deck_schedule_share
import app.honmani.reader.sharedui.resources.deck_reading_file
import app.honmani.reader.sharedui.resources.deck_role_meaning
import app.honmani.reader.sharedui.resources.deck_role_more_notes
import app.honmani.reader.sharedui.resources.deck_role_note
import app.honmani.reader.sharedui.resources.deck_role_picture
import app.honmani.reader.sharedui.resources.deck_role_pitch
import app.honmani.reader.sharedui.resources.deck_role_reading
import app.honmani.reader.sharedui.resources.deck_role_sentence
import app.honmani.reader.sharedui.resources.deck_role_sentence_audio
import app.honmani.reader.sharedui.resources.deck_role_sentence_meaning
import app.honmani.reader.sharedui.resources.deck_role_word
import app.honmani.reader.sharedui.resources.deck_role_word_audio
import app.honmani.reader.sharedui.resources.deck_settings_intro
import app.honmani.reader.sharedui.resources.deck_standing_total
import app.honmani.reader.sharedui.resources.deck_update
import app.honmani.reader.sharedui.resources.review_scope_decks
import app.honmani.reader.sharedui.resources.settings_deck_import_details
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.settings.SettingsEntry
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Settings' way to the same import as the Review page's "What to review". */
@Composable
fun DeckImportRow() {
    val container = LocalHonmaniContainer.current
    val platform = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    val model: DeckImportViewModel = viewModel(key = "deck_settings", factory = DeckImportViewModel.factory(container))
    DeckImportSheet(model)
    var shown by rememberSaveable { mutableStateOf(false) }
    val decks by container.deckStore.decks.collectAsStateWithLifecycle(emptyList())
    ListItem(
        headlineContent = { Text(stringResource(SettingsEntry.ANKI_DECK_IMPORT.title)) },
        // The decks there are, so it shows that they are changed here too.
        supportingContent = { Text(decks.joinToString(", ") { it.name }.ifEmpty { stringResource(Res.string.settings_deck_import_details) }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        modifier = Modifier.clickable(role = Role.Button) { shown = true },
    )
    if (shown) {
        YourDecksSheet(
            ReviewDecks(
                decks = decks,
                standing = container.reviewRepository::observeDeckProgress,
                onAdd = { scope.launch { platform.pickBookFile(listOf("apkg"))?.let(model::open) } },
                onRemove = { deck ->
                    // The next session would draw from a deck that is gone.
                    container.reviewScope.update { if (it is ReviewScope.Deck && (it.id == deck.id || it.name == deck.name)) ReviewScope.Due else it }
                    container.applicationScope.launch { container.deckStore.remove(deck.id) }
                },
                onPause = { deck, paused -> container.applicationScope.launch { container.deckStore.setPaused(deck.id, paused) } },
                onNewPerDay = { deck, count -> container.applicationScope.launch { container.deckStore.setNewPerDay(deck.id, count) } },
                words = container.reviewRepository::observeDeckWords,
                onKnow = { deck, card -> container.applicationScope.launch { container.reviewRepository.knowDeckWord(deck, card, container.reviewSettings.knownAfterDays.value) } },
            ),
            onDismiss = { shown = false },
        )
    }
}

/** Settings: the decks there are, each opening its dialog, and adding another one. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YourDecksSheet(decks: ReviewDecks, onDismiss: () -> Unit) {
    var about by rememberSaveable { mutableStateOf<String?>(null) }
    PullDownSheet(onDismiss = onDismiss) {
        Column(Modifier.navigationBarsPadding().verticalScroll(rememberScrollState(), overscrollEffect = null).padding(bottom = 24.dp)) {
            Text(
                stringResource(Res.string.review_scope_decks),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() },
            )
            Text(
                stringResource(Res.string.deck_settings_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            for (deck in decks.decks) {
                SheetRow(deck.name, pluralStringResource(Res.plurals.deck_standing_total, deck.cards.size, number(deck.cards.size.toLong()))) { about = deck.id }
            }
            SheetRow(stringResource(Res.string.deck_add), stringResource(Res.string.deck_add_hint), accent = true) {
                onDismiss()
                decks.onAdd?.invoke()
            }
        }
    }
    decks.decks.firstOrNull { it.id == about }?.let { DeckDialog(it, decks, onDismiss = { about = null }) }
}

@Composable
private fun SheetRow(title: String, detail: String, accent: Boolean = false, onClick: () -> Unit) {
    Column(
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge.ja(), color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The steps of adding an Anki deck; nothing while none is under way. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckImportSheet(model: DeckImportViewModel) {
    val step = model.step ?: return
    PullDownSheet(onDismiss = model::cancel) {
        Column(
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
        ) {
            val name = when (step) {
                is DeckImportViewModel.Step.Reading -> step.name
                is DeckImportViewModel.Step.Choose -> step.name
                is DeckImportViewModel.Step.Copying -> step.name
            }
            Text(name, style = MaterialTheme.typography.titleLarge.ja(), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
            when (step) {
                is DeckImportViewModel.Step.Reading -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        MotionSpinner()
                        Text(stringResource(Res.string.deck_reading_file))
                    }
                    TextButton(onClick = model::cancel) { Text(stringResource(Res.string.action_cancel)) }
                }
                is DeckImportViewModel.Step.Copying -> {
                    Text(stringResource(Res.string.deck_copying))
                    ProgressBar(progress = { step.progress }, modifier = Modifier.fillMaxWidth())
                    TextButton(onClick = model::cancel) { Text(stringResource(Res.string.action_cancel)) }
                }
                is DeckImportViewModel.Step.Choose -> Choose(step, model)
            }
        }
    }
}

@Composable
private fun ColumnScope.Choose(step: DeckImportViewModel.Step.Choose, model: DeckImportViewModel) {
    val sample = step.samples.getOrNull(step.example)
    var fields by rememberSaveable { mutableStateOf(false) }
    // Below the fields while those are being put right: they need the room.
    val notes: @Composable () -> Unit = {
        // Whoever has years of reviews in Anki must not think them lost.
        if (step.studied == 0 && !step.again) Text(stringResource(Res.string.deck_progress_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (step.left > 0) {
            var which by rememberSaveable { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(Res.string.deck_left_which)) { which = !which }) {
                Text(
                    pluralStringResource(Res.plurals.deck_left, step.left, step.left) + if (which) "" else " " + stringResource(Res.string.deck_left_which),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (which) {
                    // Every note of the deck is read for it.
                    val leftOut by produceState<Pair<List<String>, List<String>>?>(null, step) { value = withContext(Dispatchers.Default) { step.leftOut } }
                    val (repeated, none) = leftOut ?: return@Column
                    @Composable
                    fun Words(label: StringResource, words: List<String>) {
                        if (words.isEmpty()) return
                        val more = if (words.size > LEFT_SHOWN) " …" else ""
                        Text(stringResource(label, words.take(LEFT_SHOWN).joinToString("、") + more), style = MaterialTheme.typography.bodyMedium.ja(), maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                    }
                    Words(Res.string.deck_left_repeated, repeated)
                    Words(Res.string.deck_left_none, none)
                }
            }
        }
    }
    if (!fields) notes()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(Res.string.deck_example),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        if (step.samples.size > 1) TextButton(onClick = model::nextExample) { Text(stringResource(Res.string.deck_next_example)) }
    }
    val example: @Composable () -> Unit = {
        if (sample != null) Example(sample, model, small = fields) else Text(stringResource(Res.string.deck_example_none))
    }
    // While its fields are being put right, the card stays in sight above them.
    if (fields) example()
    Column(
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState(), overscrollEffect = null),
    ) {
    if (!fields) example()
    if (fields) {
        Column {
            if (step.source.noteTypes.size > 1) {
                Picker(stringResource(Res.string.deck_card_type), step.source.noteTypes.map { it.name }, step.type) { model.setType(it) }
            }
            val none = stringResource(Res.string.deck_field_none)
            for (role in DeckRole.entries) {
                val optional = role != DeckRole.WORD
                val names = if (optional) listOf(none) + step.fieldNames else step.fieldNames
                val shift = if (optional) 1 else 0
                Picker(stringResource(role.label), names, step.roles[role]?.plus(shift) ?: 0) { model.setField(role, (it - shift).takeIf { field -> field >= 0 }) }
            }
        }
    } else {
        TextButton(onClick = { fields = true }) { Text(stringResource(Res.string.deck_fields)) }
    }
    if (fields) notes()
    if (step.studied > 0) {
        SwitchRow(
            stringResource(Res.string.deck_progress), pluralStringResource(Res.plurals.deck_progress_note, step.studied, step.studied),
            step.withProgress, model::setWithProgress,
        )
    }
    step.source.schedule?.let { schedule ->
        val percent = schedule.retention ?: ReviewSettings.STANDARD_RETENTION
        SwitchRow(
            stringResource(Res.string.deck_schedule),
            stringResource(if (schedule.parameters != null) Res.string.deck_schedule_fitted else Res.string.deck_schedule_share, percent),
            step.withSchedule, model::setWithSchedule,
        )
    }
    if (model.offersSound(step)) SwitchRow(stringResource(Res.string.deck_play_sound), stringResource(Res.string.deck_play_sound_note), step.playSound, model::setPlaySound)
    if (model.offersSharing) {
        val anki = rememberAnkiAccess()
        SwitchRow(stringResource(Res.string.anki_answers), stringResource(Res.string.deck_share_note), step.share) { on ->
            if (on) anki.whenReady { model.setShare(true) } else model.setShare(false)
        }
    }
    if (step.again) Text(stringResource(Res.string.deck_again), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(Res.string.deck_how), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    // Always in sight, whatever the size of the card above.
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = model::cancel) { Text(stringResource(Res.string.action_cancel)) }
        Button(onClick = model::import, enabled = step.samples.isNotEmpty(), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
            Text(if (step.again) stringResource(Res.string.deck_update) else pluralStringResource(Res.plurals.deck_add_words, step.words, number(step.words.toLong())))
        }
    }
}

/** One note of the deck as Honmani's review will show it, front over back; [small] leaves room for the fields below it. */
@Composable
private fun Example(sample: DeckSample, model: DeckImportViewModel, small: Boolean) {
    val picture by produceState<ImageBitmap?>(null, sample.picture) { value = sample.picture?.let { model.picture(it) } }
    val highlight = SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = if (LocalEInk.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 4.dp else 8.dp), modifier = Modifier.padding(if (small) 12.dp else 16.dp)) {
            val sentence = sample.sentence
            if (sentence.text.isNotEmpty()) {
                Text(
                    remember(sentence, highlight) {
                        buildAnnotatedString {
                            append(sentence.text.substring(0, sentence.start))
                            withStyle(highlight) { append(sentence.text.substring(sentence.start, sentence.end)) }
                            append(sentence.text.substring(sentence.end))
                        }
                    },
                    style = MaterialTheme.typography.titleLarge.ja(),
                    textAlign = TextAlign.Center,
                )
                HorizontalDivider()
            }
            Text(
                listOfNotNull(sample.word, sample.reading?.takeIf { it != sample.word }).joinToString("  "),
                style = MaterialTheme.typography.titleMedium.ja(),
                textAlign = TextAlign.Center,
            )
            if (sample.meaning.isNotEmpty()) Text(sample.meaning, textAlign = TextAlign.Center, maxLines = if (small) 2 else 4, overflow = TextOverflow.Ellipsis)
            if (sample.sentenceMeaning.isNotEmpty()) {
                Text(
                    sample.sentenceMeaning,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    fontStyle = FontStyle.Italic,
                    maxLines = if (small) 1 else 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            picture?.let { Image(it, contentDescription = null, modifier = Modifier.widthIn(max = 240.dp).heightIn(max = if (small) 56.dp else 120.dp).clip(RoundedCornerShape(8.dp))) }
            val sounds = listOfNotNull(
                stringResource(Res.string.deck_example_sound_word).takeIf { sample.wordAudio != null },
                stringResource(Res.string.deck_example_sound_sentence).takeIf { sample.sentenceAudio != null },
            )
            if (sounds.isNotEmpty()) {
                Text(
                    stringResource(Res.string.deck_example_sound, sounds.joinToString(", ")),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(title: String, note: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A labelled choice among [options]. */
@Composable
private fun Picker(label: String, options: List<String>, chosen: Int, onPick: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.DropdownList) { open = true }
            .heightIn(min = 48.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(0.8f))
        Box(Modifier.weight(1.2f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(options.getOrElse(chosen) { "" }, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEachIndexed { index, option ->
                    DropdownMenuItem(text = { Text(option) }, onClick = {
                        open = false
                        onPick(index)
                    })
                }
            }
        }
    }
}

private val DeckRole.label: StringResource
    get() = when (this) {
        DeckRole.WORD -> Res.string.deck_role_word
        DeckRole.READING -> Res.string.deck_role_reading
        DeckRole.MEANING -> Res.string.deck_role_meaning
        DeckRole.SENTENCE -> Res.string.deck_role_sentence
        DeckRole.SENTENCE_MEANING -> Res.string.deck_role_sentence_meaning
        DeckRole.WORD_AUDIO -> Res.string.deck_role_word_audio
        DeckRole.SENTENCE_AUDIO -> Res.string.deck_role_sentence_audio
        DeckRole.PICTURE -> Res.string.deck_role_picture
        DeckRole.PITCH -> Res.string.deck_role_pitch
        DeckRole.NOTE -> Res.string.deck_role_note
        DeckRole.MORE_NOTES -> Res.string.deck_role_more_notes
    }

/** Left-out words named at most. */
private const val LEFT_SHOWN = 60
