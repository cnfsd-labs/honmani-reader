package app.honmani.reader.ui.settings

import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.resources.custom_source_dictionary
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.lookup.LookupGroups
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.anki.AnkiNoteTypeInfo
import app.honmani.reader.anki.AnkiSettings
import app.honmani.reader.anki.CardSource
import app.honmani.reader.anki.CardStyle
import app.honmani.reader.anki.FieldMapping
import app.honmani.reader.anki.MappingPresets
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.action_save
import app.honmani.reader.sharedui.resources.custom_field_row
import app.honmani.reader.sharedui.resources.custom_note_type
import app.honmani.reader.sharedui.resources.custom_note_type_fields
import app.honmani.reader.sharedui.resources.custom_note_type_intro
import app.honmani.reader.sharedui.resources.custom_note_type_looks_like
import app.honmani.reader.sharedui.resources.custom_note_type_needs_word
import app.honmani.reader.sharedui.resources.custom_note_type_none_chosen
import app.honmani.reader.sharedui.resources.custom_note_type_none_found
import app.honmani.reader.sharedui.resources.custom_note_type_pick
import app.honmani.reader.sharedui.resources.custom_source_book
import app.honmani.reader.sharedui.resources.custom_source_empty
import app.honmani.reader.sharedui.resources.custom_source_frequency
import app.honmani.reader.sharedui.resources.custom_source_frequency_rank
import app.honmani.reader.sharedui.resources.custom_source_furigana
import app.honmani.reader.sharedui.resources.custom_source_furigana_plain
import app.honmani.reader.sharedui.resources.custom_source_meaning
import app.honmani.reader.sharedui.resources.custom_source_glossary
import app.honmani.reader.sharedui.resources.custom_source_picture
import app.honmani.reader.sharedui.resources.custom_source_sentence_furigana
import app.honmani.reader.sharedui.resources.custom_source_tick
import app.honmani.reader.sharedui.resources.custom_source_pitch
import app.honmani.reader.sharedui.resources.custom_source_pitch_position
import app.honmani.reader.sharedui.resources.custom_source_pitch_category
import app.honmani.reader.sharedui.resources.custom_source_reading
import app.honmani.reader.sharedui.resources.custom_source_sentence_audio
import app.honmani.reader.sharedui.resources.custom_source_sentence_marked
import app.honmani.reader.sharedui.resources.custom_source_sentence_plain
import app.honmani.reader.sharedui.resources.custom_source_word
import app.honmani.reader.sharedui.resources.custom_source_word_audio
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Settings, Anki, Card type, "My own": the reader picks one of AnkiDroid's note types
 * ([noteTypes]) and says which of Honmani's texts goes into each of its fields. The fields are
 * pre-filled from what was saved for that note type, else from [MappingPresets]. Save needs a
 * field for the word. Nothing here touches the note type in AnkiDroid.
 */
@Composable
fun CustomNoteTypeDialog(noteTypes: List<AnkiNoteTypeInfo>, settings: AnkiSettings, onDismiss: () -> Unit) {
    val savedId = remember { settings.noteTypeId(CardStyle.CUSTOM) }
    val savedName = remember { settings.customNoteTypeName.value }
    var selectedId by rememberSaveable {
        mutableStateOf(
            // Never chosen: one that is known for mining is likely the one.
            (noteTypes.firstOrNull { it.id == savedId } ?: noteTypes.firstOrNull { it.name == savedName }
                ?: MappingPresets.wellKnown(noteTypes)?.first)?.id,
        )
    }
    val selected = noteTypes.firstOrNull { it.id == selectedId }
    // The edits belong to the chosen note type: choosing another starts from its saved mapping or the guess.
    val edits = remember(selected?.id) {
        mutableStateMapOf<String, CardSource>().apply {
            if (selected != null) {
                val saved = settings.fieldMapping(selected.name).restrictedTo(selected.fields)
                putAll(if (saved.sources.isNotEmpty()) saved.sources else MappingPresets.guess(selected.fields).sources)
            }
        }
    }
    val chosenDictionaries = remember(selected?.id) {
        mutableStateMapOf<String, String>().apply { if (selected != null) putAll(settings.fieldMapping(selected.name).restrictedTo(selected.fields).dictionaries) }
    }
    val container = LocalHonmaniContainer.current
    val installed by remember { container.dictionaryRepository.dictionaries }.collectAsStateWithLifecycle(emptyList())
    // One no longer here stays choosable while a field names it.
    val dictionaries = (installed.filter { it.termCount > 0 && !DictionaryCatalog.isNames(it.title) }.map { LookupGroups.shortTitle(it.title) } + chosenDictionaries.values).distinct()
    val guess = selected?.let { MappingPresets.detect(it.fields) }
    val hasWord = selected != null && edits.values.any { it == CardSource.WORD }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.custom_note_type)) },
        text = {
            Column {
                Column(modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    Text(stringResource(Res.string.custom_note_type_intro), style = MaterialTheme.typography.bodySmall)
                    if (noteTypes.isEmpty()) {
                        Text(
                            text = stringResource(Res.string.custom_note_type_none_found),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    } else {
                        Choice(
                            label = stringResource(Res.string.custom_note_type_pick),
                            current = selected?.name ?: stringResource(Res.string.custom_note_type_none_chosen),
                            description = stringResource(
                                Res.string.custom_field_row,
                                stringResource(Res.string.custom_note_type_pick),
                                selected?.name ?: stringResource(Res.string.custom_note_type_none_chosen),
                            ),
                            options = noteTypes.map { it.name },
                            onSelect = { index -> selectedId = noteTypes[index].id },
                        )
                    }
                    if (selected != null) {
                        guess?.preset?.let {
                            Text(
                                text = stringResource(Res.string.custom_note_type_looks_like, it.label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                        Text(
                            text = stringResource(Res.string.custom_note_type_fields),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        val emptyLabel = stringResource(Res.string.custom_source_empty)
                        // Each dictionary after "every dictionary".
                        val sources = CardSource.entries.flatMap { source ->
                            if (source == CardSource.DICTIONARY) dictionaries.map { source to it } else listOf(source to null)
                        }
                        for (field in selected.fields) {
                            val current = edits[field]?.let { stringResource(it.label(), chosenDictionaries[field].orEmpty()) } ?: emptyLabel
                            Choice(
                                label = field,
                                current = current,
                                description = stringResource(Res.string.custom_field_row, field, current),
                                options = listOf(emptyLabel) + sources.map { (source, dictionary) -> stringResource(source.label(), dictionary.orEmpty()) },
                                onSelect = { index ->
                                    chosenDictionaries.remove(field)
                                    if (index == 0) {
                                        edits.remove(field)
                                    } else {
                                        val (source, dictionary) = sources[index - 1]
                                        if (dictionary != null) chosenDictionaries[field] = dictionary
                                        edits[field] = source
                                    }
                                },
                            )
                        }
                    }
                }
                if (selected != null && !hasWord) {
                    Text(
                        text = stringResource(Res.string.custom_note_type_needs_word),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 12.dp),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = hasWord,
                onClick = {
                    if (selected != null) {
                        settings.setCustomNoteType(selected.name, selected.id, FieldMapping(edits.toMap(), chosenDictionaries.toMap()))
                    }
                    onDismiss()
                },
            ) { Text(stringResource(Res.string.action_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        },
    )
}

/** A name above a full-width button that opens a menu of [options]; [onSelect] gets the option's index. */
@Composable
private fun Choice(label: String, current: String, description: String, options: List<String>, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column(modifier = Modifier.padding(top = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Box {
            OutlinedButton(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
            ) { Text(current, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEachIndexed { index, option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            onSelect(index)
                            open = false
                        },
                    )
                }
            }
        }
    }
}

private fun CardSource.label(): StringResource = when (this) {
    CardSource.WORD -> Res.string.custom_source_word
    CardSource.READING -> Res.string.custom_source_reading
    CardSource.FURIGANA -> Res.string.custom_source_furigana
    CardSource.FURIGANA_PLAIN -> Res.string.custom_source_furigana_plain
    CardSource.MEANING -> Res.string.custom_source_meaning
    CardSource.GLOSSARY -> Res.string.custom_source_glossary
    CardSource.DICTIONARY -> Res.string.custom_source_dictionary
    CardSource.SENTENCE_MARKED -> Res.string.custom_source_sentence_marked
    CardSource.SENTENCE_PLAIN -> Res.string.custom_source_sentence_plain
    CardSource.SENTENCE_FURIGANA -> Res.string.custom_source_sentence_furigana
    CardSource.BOOK -> Res.string.custom_source_book
    CardSource.WORD_AUDIO -> Res.string.custom_source_word_audio
    CardSource.SENTENCE_AUDIO -> Res.string.custom_source_sentence_audio
    CardSource.PITCH -> Res.string.custom_source_pitch
    CardSource.PITCH_POSITION -> Res.string.custom_source_pitch_position
    CardSource.PITCH_CATEGORY -> Res.string.custom_source_pitch_category
    CardSource.FREQUENCY -> Res.string.custom_source_frequency
    CardSource.FREQUENCY_RANK -> Res.string.custom_source_frequency_rank
    CardSource.PICTURE -> Res.string.custom_source_picture
    CardSource.TICK -> Res.string.custom_source_tick
}
