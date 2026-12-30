package app.honmani.reader.ui.reader

import app.honmani.reader.sharedui.resources.review_edit_note
import app.honmani.reader.sharedui.resources.highlight_note_add
import app.honmani.reader.sharedui.reader.CoverPage
import androidx.compose.material.icons.filled.Edit
import app.honmani.reader.sharedui.resources.lookup_choose_meaning
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.HighlightEntity
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.rememberMessages
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_ignore_word
import app.honmani.reader.sharedui.resources.action_mark_learned
import app.honmani.reader.sharedui.resources.action_more_options
import app.honmani.reader.sharedui.resources.action_star_word
import app.honmani.reader.sharedui.resources.action_unignore_word
import app.honmani.reader.sharedui.resources.action_unstar_word
import app.honmani.reader.sharedui.resources.furigana_correct
import app.honmani.reader.sharedui.resources.highlight_add
import app.honmani.reader.sharedui.resources.highlight_extent_paragraph
import app.honmani.reader.sharedui.resources.highlight_extent_selection
import app.honmani.reader.sharedui.resources.highlight_extent_sentence
import app.honmani.reader.sharedui.resources.highlight_remove
import app.honmani.reader.sharedui.resources.highlight_share
import app.honmani.reader.sharedui.resources.ic_copy
import app.honmani.reader.sharedui.resources.ic_minus
import app.honmani.reader.sharedui.resources.lookup_copied
import app.honmani.reader.sharedui.resources.lookup_copy_sentence
import app.honmani.reader.sharedui.resources.lookup_copy_word
import app.honmani.reader.sharedui.resources.lookup_dont_count
import app.honmani.reader.sharedui.resources.lookup_dont_count_note
import app.honmani.reader.sharedui.resources.lookup_mark_known_note
import app.honmani.reader.sharedui.resources.lookup_match_hint
import app.honmani.reader.sharedui.resources.lookup_match_longer
import app.honmani.reader.sharedui.resources.lookup_match_shorter
import app.honmani.reader.sharedui.resources.lookup_read_aloud_from_here
import app.honmani.reader.sharedui.resources.lookup_read_sentence
import app.honmani.reader.sharedui.resources.lookup_star_note
import app.honmani.reader.sharedui.resources.review_not_a_word_note
import app.honmani.reader.ui.theme.ja
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * What the lookup panel offers for highlighting. [current] is the colour (0-3, see [HIGHLIGHT_SWATCHES])
 * of the highlight a tap landed on, or null for a new selection; [onPick] saves a new highlight in
 * a colour or changes the colour of the tapped one; [onRemove] is only there for a tapped highlight.
 */
data class HighlightControls(
    val current: Int?,
    /** Saves a new highlight in the colour over the extent chosen, or recolours the tapped one (extent unused). */
    val onPick: (Int, HighlightExtent) -> Unit,
    val onRemove: (() -> Unit)?,
    /** For a new highlight: the extents to choose from with their text; empty for a tapped one. */
    val extents: Map<HighlightExtent, String> = emptyMap(),
    /** The extent the reader chose last (see [HighlightExtent.initial]) and what remembers a chip they tap. */
    val rememberedExtent: String? = null,
    val onExtentChosen: (HighlightExtent) -> Unit = {},
    /** The tapped highlight, to share as a picture; null for a new one. */
    val existing: HighlightEntity? = null,
    /** Saves the note of the tapped highlight, or a new highlight over the extent with the note. */
    val onNote: (String, HighlightExtent) -> Unit,
)

/** Whether the colours stand under the first word: who taps a word inside a highlight mostly wants its meaning. */
internal val HighlightControls.underWord: Boolean get() = current != null

/** The four colours in one row, with a label for a new highlight and a bin for one that exists. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HighlightBar(controls: HighlightControls, inset: Dp = 20.dp) {
    val names = HIGHLIGHT_NAMES.map { stringResource(it) }
    // What a new highlight covers: the reader's last choice if offered, else a sentence unless the page found none.
    var extent by remember(controls.extents.keys) {
        mutableStateOf(HighlightExtent.initial(controls.extents.keys, controls.rememberedExtent))
    }
    if (controls.extents.size > 1) {
        FlowRow(
            modifier = Modifier.padding(start = inset, end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (option in controls.extents.keys) {
                FilterChip(
                    selected = extent == option,
                    onClick = {
                        extent = option
                        controls.onExtentChosen(option)
                    },
                    label = {
                        Text(
                            stringResource(
                                when (option) {
                                    HighlightExtent.Selection -> Res.string.highlight_extent_selection
                                    HighlightExtent.Sentence -> Res.string.highlight_extent_sentence
                                    HighlightExtent.Paragraph -> Res.string.highlight_extent_paragraph
                                },
                            ),
                        )
                    },
                )
            }
        }
        Text(
            text = controls.extents[extent].orEmpty(),
            style = MaterialTheme.typography.bodySmall.ja(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = inset),
        )
    }
    var noting by rememberSaveable(controls.existing?.id) { mutableStateOf(false) }
    val note = controls.existing?.note.orEmpty()
    if (noting) {
        CoverPage()
        HighlightNoteDialog(
            passage = controls.existing?.text ?: controls.extents[extent].orEmpty(),
            initial = note,
            onSave = {
                noting = false
                controls.onNote(it, extent)
            },
            onDismiss = { noting = false },
        )
    }
    FlowRow(
        modifier = Modifier.padding(start = inset, end = 12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        // A highlight that exists speaks for itself: its colour is ticked.
        if (controls.current == null) {
            Text(
                text = stringResource(Res.string.highlight_add),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 4.dp),
            )
        }
        HIGHLIGHT_SWATCHES.forEachIndexed { index, color ->
            // 48 dp to touch, a smaller dot to look at.
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(48.dp)
                    // A radio button each, so TalkBack also says which colour is the current one.
                    .selectable(selected = controls.current == index, role = Role.RadioButton) { controls.onPick(index, extent) }
                    .semantics { contentDescription = names[index] },
            ) {
                val chosen = controls.current == index
                Box(
                    modifier = Modifier
                        .size(if (chosen) 36.dp else 28.dp)
                        .then(
                            if (chosen) {
                                Modifier
                                    .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                                    .padding(4.dp)
                                    .background(color, CircleShape)
                            } else {
                                Modifier
                                    .background(color, CircleShape)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (chosen) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
        if (controls.existing == null) {
            IconButton(onClick = { noting = true }) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = stringResource(Res.string.highlight_note_add),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        controls.existing?.let { highlight ->
            var picturing by rememberSaveable(highlight.id) { mutableStateOf(false) }
            IconButton(onClick = { picturing = true }) {
                Icon(
                    Icons.Filled.Share,
                    contentDescription = stringResource(Res.string.highlight_share),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (picturing) {
                CoverPage()
                val container = LocalHonmaniContainer.current
                val book by produceState<BookEntity?>(null, highlight.contentHash) { value = container.bookDao.findByHash(highlight.contentHash) }
                QuoteDialog(highlight.text, book, onDismiss = { picturing = false })
            }
        }
        if (controls.onRemove != null) {
            IconButton(onClick = controls.onRemove) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = stringResource(Res.string.highlight_remove),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    // Its note, or the way to one: a line of its own, as the colours, share and bin fill theirs.
    if (controls.existing != null) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = stringResource(Res.string.review_edit_note)) { noting = true }
                .heightIn(min = 48.dp)
                .padding(start = inset, end = 16.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Icon(
                Icons.Filled.Edit,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 14.dp).size(20.dp),
            )
            if (note.isBlank()) {
                Text(stringResource(Res.string.highlight_note_add), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                HighlightNote(note, Modifier.weight(1f))
            }
        }
    }
}

/** Copies a text to the clipboard, with a message where the system doesn't confirm it itself. */
@Composable
internal fun rememberCopy(): (String) -> Unit {
    val actions = LocalPlatformActions.current
    val messages = rememberMessages()
    return { text ->
        actions.copyToClipboard(text)
        if (!actions.confirmsCopies) messages.show(textOf(Res.string.lookup_copied))
    }
}

/**
 * The tinted pill above the panel, see [SelectionBubble]: unlike a result's headword on purpose. − and + take a
 * character off the match or add one. A button that can't do anything is dimmed, so the bubble keeps its shape while the match changes.
 */
@Composable
internal fun SelectionBubbleRow(
    bubble: SelectionBubble,
    onShorter: () -> Unit,
    onLonger: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    /** The panel is on screen. */
    visible: Boolean = true,
) {
    // The first time ever it says what its buttons are for.
    val container = LocalHonmaniContainer.current
    // Not while the panel is only drawn in advance, unseen.
    val explains = remember(visible) { visible && bubble.hasArrows && container.matchHint.take() }
    // The pill is BUBBLE_HEIGHT tall; its buttons take touches over the full BUBBLE_TOUCH_HEIGHT.
    Box(modifier = modifier.height(BUBBLE_TOUCH_HEIGHT)) {
        Box(
            Modifier
                .matchParentSize()
                .padding(vertical = BUBBLE_INSET)
                .shadow(3.dp, CircleShape)
                .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
        )
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSecondaryContainer) {
            Row(
                modifier = Modifier.height(BUBBLE_TOUCH_HEIGHT).padding(horizontal = if (bubble.hasArrows) 0.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (bubble.hasArrows) {
                    BubbleButton(
                        label = stringResource(Res.string.lookup_match_shorter),
                        enabled = bubble.canShorten,
                        onClick = onShorter,
                    ) { Icon(painterResource(Res.drawable.ic_minus), contentDescription = null, modifier = Modifier.size(20.dp)) }
                }
                Text(
                    text = bubble.text,
                    style = MaterialTheme.typography.titleMedium.ja(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .widthIn(min = 32.dp)
                        .padding(horizontal = if (bubble.hasArrows) 0.dp else 8.dp),
                )
                if (bubble.hasArrows) {
                    BubbleButton(
                        label = stringResource(Res.string.lookup_match_longer),
                        enabled = bubble.canLengthen,
                        onClick = onLonger,
                    ) { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp)) }
                }
                if (explains) {
                    Text(
                        stringResource(Res.string.lookup_match_hint),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 2,
                        modifier = Modifier.weight(1f, fill = false).padding(end = 16.dp),
                    )
                }
                if (bubble.canCopy) {
                    BubbleButton(label = stringResource(Res.string.lookup_copy_word), onClick = onCopy) {
                        Icon(painterResource(Res.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

/** A button of the bubble: a full touch target, over the bubble's height and a little beyond. */
@Composable
private fun BubbleButton(label: String, onClick: () -> Unit, enabled: Boolean = true, icon: @Composable () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = 48.dp, height = BUBBLE_TOUCH_HEIGHT)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label }
            .alpha(if (enabled) 1f else 0.3f),
    ) {
        icon()
    }
}

/**
 * The actions on one entry of the results, shown first in [PanelMenu]; a null action leaves its item out.
 * [word] names the entry above its items, set only when it is unclear which entry they act on.
 */
internal class WordActions(
    val word: String?,
    val starred: Boolean,
    val onSetStarred: ((Boolean) -> Unit)?,
    val onMarkLearned: (() -> Unit)?,
    val onCorrectFurigana: (() -> Unit)?,
    val onChooseMeaning: (() -> Unit)?,
    val ignored: Boolean,
    val onSetIgnored: ((Boolean) -> Unit)?,
)

/**
 * Which entry the panel menu's word actions act on: the one last opened while it stays open, else the
 * first open one, else the first. [detailOf] gives each entry's detail by position.
 */
fun currentEntry(count: Int, lastOpened: Int?, detailOf: (Int) -> Detail): Int {
    if (lastOpened != null && lastOpened < count && detailOf(lastOpened) != Detail.FOLDED) return lastOpened
    return (0 until count).firstOrNull { detailOf(it) != Detail.FOLDED } ?: 0
}

/**
 * How the panel menu names an entry: spelling and reading ("生 なま"), so readings of one spelling are
 * told apart; the spelling alone when the reading is empty or the same (kana words).
 */
fun menuWordLabel(expression: String, reading: String): String =
    if (reading.isEmpty() || reading == expression) expression else "$expression $reading"

/** Whether the menu must name the entry its word actions act on: more than one entry, and not exactly one open. */
fun currentEntryAmbiguous(count: Int, detailOf: (Int) -> Detail): Boolean =
    count > 1 && (0 until count).count { detailOf(it) != Detail.FOLDED } != 1

/**
 * The panel's overflow menu: [word]'s actions, a divider, then the panel's. A null action leaves its
 * entry out, and without any there is no menu.
 */
@Composable
internal fun PanelMenu(
    onReadSentence: (() -> Unit)?,
    onReadAloudHere: (() -> Unit)?,
    onDontCount: (() -> Unit)?,
    onCopyWord: (() -> Unit)?,
    onCopySentence: (() -> Unit)?,
    word: WordActions? = null,
) {
    val entries = listOfNotNull(
        onReadSentence?.let { Res.string.lookup_read_sentence to it },
        onReadAloudHere?.let { Res.string.lookup_read_aloud_from_here to it },
        onDontCount?.let { Res.string.lookup_dont_count to it },
        onCopyWord?.let { Res.string.lookup_copy_word to it },
        onCopySentence?.let { Res.string.lookup_copy_sentence to it },
    )
    val markLearned = word?.onMarkLearned
    val wordEntries = if (word == null) {
        emptyList()
    } else {
        listOfNotNull(
            word.onSetStarred?.let { set ->
                (if (word.starred) Res.string.action_unstar_word else Res.string.action_star_word) to { set(!word.starred) }
            },
            markLearned?.let { Res.string.action_mark_learned to it },
            word.onChooseMeaning?.let { Res.string.lookup_choose_meaning to it },
            word.onCorrectFurigana?.let { Res.string.furigana_correct to it },
            word.onSetIgnored?.let { set ->
                (if (word.ignored) Res.string.action_unignore_word else Res.string.action_ignore_word) to { set(!word.ignored) }
            },
        )
    }
    if (entries.isEmpty() && wordEntries.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = stringResource(Res.string.action_more_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (open) {
            DropdownMenu(expanded = true, onDismissRequest = { open = false }) {
                if (wordEntries.isNotEmpty() && word?.word != null) {
                    Text(
                        text = word.word,
                        style = MaterialTheme.typography.labelLarge.ja(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
                for ((label, action) in wordEntries) {
                    DropdownMenuItem(
                        text = { MenuLabel(label) },
                        onClick = {
                            open = false
                            action()
                        },
                    )
                }
                if (wordEntries.isNotEmpty() && entries.isNotEmpty()) HorizontalDivider()
                for ((label, action) in entries) {
                    DropdownMenuItem(
                        text = { MenuLabel(label) },
                        onClick = {
                            open = false
                            action()
                        },
                    )
                }
            }
        }
    }
}

/** A menu entry's name, with a line under the ones whose effect the name doesn't tell. */
@Composable
private fun MenuLabel(label: StringResource) {
    val note = when (label) {
        Res.string.action_mark_learned -> Res.string.lookup_mark_known_note
        Res.string.action_ignore_word -> Res.string.review_not_a_word_note
        Res.string.action_star_word -> Res.string.lookup_star_note
        Res.string.lookup_dont_count -> Res.string.lookup_dont_count_note
        else -> null
    }
    Column {
        Text(stringResource(label))
        if (note != null) Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val BUBBLE_HEIGHT = 40.dp

internal val BUBBLE_TOUCH_HEIGHT = 48.dp

internal val BUBBLE_INSET = (BUBBLE_TOUCH_HEIGHT - BUBBLE_HEIGHT) / 2

internal val BUBBLE_GAP = 6.dp
