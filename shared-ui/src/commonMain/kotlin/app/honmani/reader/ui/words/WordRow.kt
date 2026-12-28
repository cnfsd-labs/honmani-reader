package app.honmani.reader.ui.words

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.review.ReviewSentences
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordProgress
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.lookup.Frequency
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.sharedui.manga.MangaPictureView
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.relativeTimeText
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add_to_anki
import app.honmani.reader.sharedui.resources.action_add_to_anki_with_sentence
import app.honmani.reader.sharedui.resources.action_delete
import app.honmani.reader.sharedui.resources.action_ignore_word
import app.honmani.reader.sharedui.resources.action_mark_learned
import app.honmani.reader.sharedui.resources.action_mark_learning
import app.honmani.reader.sharedui.resources.action_star_word
import app.honmani.reader.sharedui.resources.action_unstar_word
import app.honmani.reader.sharedui.resources.ic_add_card
import app.honmani.reader.sharedui.resources.ic_hidden
import app.honmani.reader.sharedui.resources.ic_in_anki
import app.honmani.reader.sharedui.resources.ic_star_border
import app.honmani.reader.sharedui.resources.library_select_toggle
import app.honmani.reader.sharedui.resources.lookup_examples_collapsed
import app.honmani.reader.sharedui.resources.lookup_examples_expanded
import app.honmani.reader.sharedui.resources.review_open_in_book
import app.honmani.reader.sharedui.resources.review_open_in_manga
import app.honmani.reader.sharedui.resources.word_due
import app.honmani.reader.sharedui.resources.word_due_short
import app.honmani.reader.sharedui.resources.word_in_anki
import app.honmani.reader.sharedui.resources.word_known_by_reading
import app.honmani.reader.sharedui.resources.word_label_anki
import app.honmani.reader.sharedui.resources.word_label_ignore
import app.honmani.reader.sharedui.resources.word_label_learned
import app.honmani.reader.sharedui.resources.word_label_learning
import app.honmani.reader.sharedui.resources.word_label_star
import app.honmani.reader.sharedui.resources.word_not_selected
import app.honmani.reader.sharedui.resources.word_note_line
import app.honmani.reader.sharedui.resources.word_progress
import app.honmani.reader.sharedui.resources.word_progress_how
import app.honmani.reader.sharedui.resources.word_read_times
import app.honmani.reader.sharedui.resources.word_selected
import app.honmani.reader.sharedui.resources.word_starred
import app.honmani.reader.sharedui.resources.words_just_now
import app.honmani.reader.sharedui.resources.words_lookup_count
import app.honmani.reader.sharedui.resources.words_read_no_entry
import app.honmani.reader.sharedui.resources.words_saved_at
import app.honmani.reader.sharedui.resources.words_select_start
import app.honmani.reader.ui.InfoDialog
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.onSecondaryClick
import app.honmani.reader.ui.reader.FrequencyBadge
import app.honmani.reader.ui.reader.GlossLines
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.rememberHaptics
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * A word known from reading alone, with how often it was read. It was never looked up, so no
 * reading or meaning is saved: a tap asks the dictionaries ([details], null while closed).
 */
@Composable
internal fun ReadWordRow(expression: String, reads: Int, details: ReadWordDetails?, onToggle: () -> Unit) {
    val state = stringResource(if (details != null) Res.string.lookup_examples_expanded else Res.string.lookup_examples_collapsed)
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(expression, style = MaterialTheme.typography.titleLarge.ja(), modifier = Modifier.weight(1f))
            Text(
                text = pluralStringResource(Res.plurals.word_read_times, reads, reads),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val entry = details?.entry
        when {
            details == null -> Unit
            details.loading -> MotionSpinner(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            entry == null -> Text(
                text = stringResource(Res.string.words_read_no_entry),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                if (entry.reading.isNotEmpty() && entry.reading != expression) {
                    Text(entry.reading, style = MaterialTheme.typography.bodyMedium.ja(), color = MaterialTheme.colorScheme.primary)
                }
                // The short meaning, as a lookup in the reader first shows it.
                entry.sections.firstOrNull()?.let { section ->
                    if (section.lines.isNotEmpty()) {
                        GlossLines(LookupGroups.brief(section.lines), onLookup = {}, scanTaps = false)
                    } else {
                        val senses = section.senses.take(LookupGroups.BRIEF_SENSES)
                        val bodyStyle = MaterialTheme.typography.bodyMedium.ja()
                        senses.forEachIndexed { i, sense ->
                            val glosses = sense.glosses.joinToString("; ")
                            if (section.senses.size > 1) {
                                Row {
                                    Text(
                                        text = "${i + 1}.",
                                        style = bodyStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.widthIn(min = 24.dp).padding(end = 6.dp),
                                    )
                                    Text(text = glosses, style = bodyStyle)
                                }
                            } else {
                                Text(text = glosses, style = bodyStyle)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Progress towards known ([WordProgress.shown]) as a short bar, with "72% known" in the open row. */
@Composable
private fun WordProgressBar(progress: Float, inWords: Boolean) {
    val percent = WordProgress.shownPercent(progress)
    val spoken = if (percent == 100) stringResource(Res.string.word_known_by_reading) else stringResource(Res.string.word_progress, percent)
    var explaining by rememberSaveable { mutableStateOf(false) }
    if (explaining) InfoDialog(spoken, stringResource(Res.string.word_progress_how), onDismiss = { explaining = false })
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .then(if (inWords) Modifier.clickable(role = Role.Button) { explaining = true } else Modifier)
            .clearAndSetSemantics {
                contentDescription = spoken
                if (inWords) onClick { explaining = true; true }
            },
    ) {
        ProgressBar(progress = { progress }, modifier = Modifier.width(48.dp), growIn = false)
        if (inWords) {
            Text(spoken, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * One saved word. Collapsed: the word, its reading and one line of the first meaning, with a star
 * if starred and "Due" if it waits for review, and a line of how often, when and where it was looked
 * up, with how well it is known. A tap opens the rest (sentences, progress) and the row of actions. While words are being
 * picked ([selecting]) a tap picks or unpicks instead, and a long press starts picking.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
internal fun WordRow(
    word: WordEntity,
    now: Long,
    /** The row tells when the word was first saved instead of last looked up (the list is ordered by it). */
    savedDate: Boolean = false,
    expanded: Boolean,
    lookups: List<WordLookupEntity>,
    /** Progress towards known, shown in the learning list. */
    steps: Int?,
    /** Memory towards known (0 to 1) of a word in review; it fills what [steps] left open. */
    memory: Float? = null,
    /** How common the word is, if the setting is on and a frequency dictionary knows it. */
    frequency: Frequency? = null,
    /** The word's card is due today. */
    due: Boolean = false,
    onToggleExpanded: () -> Unit,
    onSetStarred: (Boolean) -> Unit,
    onMarkLearned: () -> Unit,
    onMarkLearning: () -> Unit,
    onDelete: () -> Unit,
    onAddToAnki: (WordLookupEntity?) -> Unit,
    ankiEnabled: Boolean = true,
    adding: Boolean = false,
    onIgnore: () -> Unit = {},
    /** Opens the book of the word's latest sentence; null when that book is not in the library. */
    onOpenPlace: (() -> Unit)? = null,
    placeIsManga: Boolean = false,
    /** Words are being picked for a bulk action: the row shows whether it is [selected]. */
    selecting: Boolean = false,
    selected: Boolean = false,
    onLongPress: () -> Unit = {},
) {
    val highlight = MaterialTheme.colorScheme.primary
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val state = when {
        selecting -> stringResource(if (selected) Res.string.word_selected else Res.string.word_not_selected)
        else -> stringResource(if (expanded) Res.string.lookup_examples_expanded else Res.string.lookup_examples_collapsed)
    }
    val eInk = LocalEInk.current
    val haptics = rememberHaptics()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer) else Modifier),
    ) {
        // Only the word header + gloss toggle expansion; expanded sentences (with per-sentence Anki
        // buttons) and bottom actions sit outside so missing an icon never folds the row.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = if (selecting) stringResource(Res.string.library_select_toggle) else null,
                    onClick = onToggleExpanded,
                    onLongClickLabel = stringResource(if (selecting) Res.string.library_select_toggle else Res.string.words_select_start),
                    onLongClick = {
                        haptics.perform(Haptic.LongPress)
                        onLongPress()
                    },
                )
                .onSecondaryClick(onLongPress)
                .semantics {
                    stateDescription = state
                    if (selecting) this.selected = selected
                }
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = if (expanded) 4.dp else 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Colour alone is too faint on E-ink and for some eyes: a tick marks a picked word.
                if (selected) {
                    Icon(
                        Icons.Filled.Check,
                        contentDescription = null,
                        tint = highlight,
                        modifier = Modifier.padding(end = 8.dp).size(20.dp),
                    )
                }
                // The reading follows the word on its baseline, or moves below it when both don't fit.
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(word.expression, style = MaterialTheme.typography.titleLarge.ja(), modifier = Modifier.alignByBaseline())
                        val reading = FuriganaOverride.reading(word.expression, word.reading, word.furigana)
                        if (reading.isNotEmpty() && reading != word.expression) {
                            Text(
                                text = reading,
                                style = MaterialTheme.typography.bodyMedium.ja(),
                                color = muted,
                                modifier = Modifier.alignByBaseline(),
                            )
                        }
                    }
                    if (expanded) frequency?.let { FrequencyBadge(it) }
                }
                if (due) {
                    val description = stringResource(Res.string.word_due)
                    Text(
                        stringResource(Res.string.word_due_short),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                            .clearAndSetSemantics { contentDescription = description },
                    )
                }
                // Last, so the stars stand below each other.
                if (word.starred) {
                    Icon(
                        Icons.Filled.Star,
                        contentDescription = stringResource(Res.string.word_starred),
                        tint = highlight,
                        modifier = Modifier
                            .padding(start = 8.dp)
                            .size(16.dp),
                    )
                }
            }
            if (word.gloss.isNotEmpty()) {
                Text(
                    text = word.gloss,
                    style = MaterialTheme.typography.bodyMedium.ja(),
                    maxLines = if (expanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // How often, when and where it was met, without opening the row; the sentences below name the books.
            val meta = details(word, now, withBook = !(expanded && lookups.isNotEmpty()), savedDate = savedDate, withTime = expanded || savedDate)
            val known = if (steps != null || memory != null) WordProgress.shown(steps ?: 0, memory) else null
            if (meta.isNotEmpty() || known != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall.ja(),
                        color = muted,
                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (known != null) WordProgressBar(known, inWords = expanded)
                }
            }
        }
        if (expanded) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                if (word.note.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.word_note_line, word.note),
                        style = MaterialTheme.typography.bodySmall,
                        color = muted,
                    )
                }
                if (lookups.isNotEmpty()) {
                    val drawn = lookups.firstOrNull { it.manga != null }
                    for (lookup in lookups) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.weight(1f)) {
                                Sentence(
                                    sentence = sentenceText(
                                        lookup.sentence,
                                        lookup.surfaceStart,
                                        lookup.surfaceEnd,
                                        highlight,
                                        underline = eInk,
                                    ),
                                    source = lookup.bookTitle,
                                    maxLines = Int.MAX_VALUE,
                                )
                            }
                            // A card with this sentence instead of the latest one.
                            if (ankiEnabled && word.ankiNoteId == null && lookups.size > 1) {
                                IconButton(
                                    onClick = { onAddToAnki(lookup) },
                                    enabled = !adding,
                                    modifier = Modifier.size(ACTION_SIZE),
                                ) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_add_card),
                                        contentDescription = stringResource(Res.string.action_add_to_anki_with_sentence),
                                        tint = muted,
                                    )
                                }
                            }
                        }
                        // One is enough to remember the scene; more would push the actions away.
                        if (lookup === drawn) LookupPicture(lookup)
                    }
                } else if (word.lastSentence.isNotBlank()) {
                    Sentence(
                        sentence = sentenceText(word.lastSentence, word.lastSurfaceStart, word.lastSurfaceEnd, highlight, underline = eInk),
                        source = null,
                        maxLines = Int.MAX_VALUE,
                    )
                }
            }
            if (onOpenPlace != null) {
                TextButton(
                    onClick = onOpenPlace,
                    modifier = Modifier.padding(horizontal = 8.dp),
                ) { Text(stringResource(if (placeIsManga) Res.string.review_open_in_manga else Res.string.review_open_in_book)) }
            }
            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            ) {
                if (ankiEnabled) {
                    Labelled(Res.string.word_label_anki) { AnkiButton(inAnki = word.ankiNoteId != null, adding = adding, onClick = { onAddToAnki(null) }) }
                }
                Labelled(Res.string.word_label_star) {
                    IconToggleButton(
                        checked = word.starred,
                        onCheckedChange = onSetStarred,
                        modifier = Modifier.size(ACTION_SIZE),
                    ) {
                        if (word.starred) {
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = stringResource(Res.string.action_unstar_word),
                                tint = highlight,
                            )
                        } else {
                            Icon(
                                painter = painterResource(Res.drawable.ic_star_border),
                                contentDescription = stringResource(Res.string.action_star_word),
                                tint = muted,
                            )
                        }
                    }
                }
                Labelled(if (word.status == WordStatus.LEARNED) Res.string.word_label_learning else Res.string.word_label_learned) {
                    if (word.status == WordStatus.LEARNED) {
                        IconButton(onClick = onMarkLearning, modifier = Modifier.size(ACTION_SIZE)) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = stringResource(Res.string.action_mark_learning),
                                tint = muted,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                haptics.perform(Haptic.Confirm)
                                onMarkLearned()
                            },
                            modifier = Modifier.size(ACTION_SIZE),
                        ) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = stringResource(Res.string.action_mark_learned),
                                tint = muted,
                            )
                        }
                    }
                }
                // Names and wrong splits: no marks, no counts, no review (see WordEntity.ignored).
                Labelled(Res.string.word_label_ignore) {
                    IconButton(onClick = onIgnore, modifier = Modifier.size(ACTION_SIZE)) {
                        Icon(
                            painterResource(Res.drawable.ic_hidden),
                            contentDescription = stringResource(Res.string.action_ignore_word),
                            tint = muted,
                        )
                    }
                }
                Labelled(Res.string.action_delete) {
                    IconButton(onClick = onDelete, modifier = Modifier.size(ACTION_SIZE)) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = stringResource(Res.string.action_delete),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Adds the word to Anki: a spinner while the card is made (audio takes a few seconds), then a
 * check once it is there (tapping again says so).
 */
@Composable
private fun AnkiButton(inAnki: Boolean, adding: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = !adding, modifier = Modifier.size(ACTION_SIZE)) {
        if (adding) {
            MotionSpinner(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else {
            Icon(
                painter = painterResource(if (inAnki) Res.drawable.ic_in_anki else Res.drawable.ic_add_card),
                contentDescription = stringResource(if (inAnki) Res.string.word_in_anki else Res.string.action_add_to_anki),
                tint = if (inAnki) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The drawing a word was read in, while the manga is on this device. */
@Composable
private fun LookupPicture(lookup: WordLookupEntity) {
    val pictures = LocalHonmaniContainer.current.mangaPictures
    val sentence = remember(lookup) { ReviewSentences.of(lookup) }
    val picture by produceState(pictures.loaded(sentence), sentence) { value = pictures.load(sentence) }
    picture?.let { MangaPictureView(it, Modifier.padding(vertical = 8.dp).widthIn(max = 420.dp).heightIn(max = 260.dp)) }
}

/** The word actions' touch size. */
private val ACTION_SIZE = 48.dp

/** An icon button with its one-word name under it: a crossed-out eye alone tells nobody "ignore". TalkBack has the button's own label. */
@Composable
private fun Labelled(label: StringResource, button: @Composable () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        button()
        Text(
            stringResource(label),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

@Composable
private fun Sentence(sentence: AnnotatedString, source: String?, maxLines: Int) {
    Column(modifier = Modifier.padding(top = 6.dp)) {
        Text(
            text = sentence,
            style = MaterialTheme.typography.bodyMedium.ja(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
        source?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall.ja(),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * [lookups] (latest first) with each sentence once: a word looked up again in the same sentence of
 * the same book (rereading, a second tap) is the same example, shown at its latest lookup.
 */
fun distinctSentences(lookups: List<WordLookupEntity>): List<WordLookupEntity> =
    lookups.distinctBy { Triple(it.sentence, it.surfaceStart, it.bookTitle) }

/** "3 lookups · 2 days ago · 吾輩は猫である" */
@Composable
fun details(word: WordEntity, now: Long, withBook: Boolean = true, savedDate: Boolean = false, withTime: Boolean = true): String {
    // Words marked as known without a lookup (word lists, Anki decks) were never looked up.
    if (word.lookupCount == 0) return word.lastBookTitle.orEmpty()
    val count = pluralStringResource(Res.plurals.words_lookup_count, word.lookupCount, word.lookupCount)
    val at = if (savedDate) word.firstLookedUpAt else word.lastLookedUpAt
    // Android says "0 minutes ago" for the first minute.
    val time = if (now - at < MINUTE_MS) {
        stringResource(Res.string.words_just_now)
    } else {
        relativeTimeText(at, now)
    }
    val shown = if (savedDate) stringResource(Res.string.words_saved_at, time) else time
    return listOfNotNull(count, shown.takeIf { withTime }, word.lastBookTitle?.takeIf { withBook }).joinToString(" · ")
}

private const val MINUTE_MS = 60_000L

/** The sentence with the looked-up text emphasised. */
private fun sentenceText(sentence: String, start: Int, end: Int, color: Color, underline: Boolean = false): AnnotatedString {
    val from = start.coerceIn(0, sentence.length)
    val to = end.coerceIn(from, sentence.length)
    return buildAnnotatedString {
        append(sentence.substring(0, from))
        withStyle(
            SpanStyle(
                color = color,
                fontWeight = FontWeight.Bold,
                textDecoration = if (underline) TextDecoration.Underline else TextDecoration.None,
            ),
        ) {
            append(sentence.substring(from, to))
        }
        append(sentence.substring(to))
    }
}
