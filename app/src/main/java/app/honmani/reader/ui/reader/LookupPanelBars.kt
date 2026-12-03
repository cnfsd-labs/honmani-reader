package app.honmani.reader.ui.reader

import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.R
import app.honmani.reader.ui.theme.ja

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
)

/** A label, the four colours and (for a highlight that exists) "Remove highlight". */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HighlightBar(controls: HighlightControls) {
    val names = HIGHLIGHT_NAMES.map { stringResource(it) }
    // What a new highlight covers: the reader's last choice if offered, else a sentence unless the page found none.
    var extent by remember(controls.extents.keys) {
        mutableStateOf(HighlightExtent.initial(controls.extents.keys, controls.rememberedExtent))
    }
    if (controls.extents.size > 1) {
        FlowRow(
            modifier = Modifier.padding(start = 20.dp, end = 12.dp),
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
                                    HighlightExtent.Selection -> R.string.highlight_extent_selection
                                    HighlightExtent.Sentence -> R.string.highlight_extent_sentence
                                    HighlightExtent.Paragraph -> R.string.highlight_extent_paragraph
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
            modifier = Modifier.padding(start = 20.dp, end = 20.dp),
        )
    }
    FlowRow(
        modifier = Modifier.padding(start = 20.dp, end = 12.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(if (controls.current == null) R.string.highlight_add else R.string.highlight_change),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp),
        )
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
        if (controls.onRemove != null) {
            TextButton(onClick = controls.onRemove) { Text(stringResource(R.string.highlight_remove)) }
        }
    }
}

/** Copies a text to the clipboard, with a toast where Android doesn't confirm it itself. */
@Composable
internal fun rememberCopy(): (String) -> Unit {
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { text ->
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText(null, text)))
            // Android 13 and later confirm a copy themselves.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(context, R.string.lookup_copied, Toast.LENGTH_SHORT).show()
            }
        }
    }
}

/**
 * The tinted pill above the panel, see [SelectionBubble]: unlike a result's headword on purpose. An
 * arrow that can't do anything is dimmed, so the bubble keeps its shape while the match changes.
 */
@Composable
internal fun SelectionBubbleRow(
    bubble: SelectionBubble,
    onShorter: () -> Unit,
    onLonger: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
    verticalText: Boolean = false,
) {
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
                        label = stringResource(R.string.lookup_match_shorter),
                        enabled = bubble.canShorten,
                        onClick = onShorter,
                    ) { Icon(matchArrows(verticalText).first, contentDescription = null) }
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
                        label = stringResource(R.string.lookup_match_longer),
                        enabled = bubble.canLengthen,
                        onClick = onLonger,
                    ) { Icon(matchArrows(verticalText).second, contentDescription = null) }
                }
                if (bubble.canCopy) {
                    BubbleButton(label = stringResource(R.string.lookup_copy_word), onClick = onCopy) {
                        Icon(painterResource(R.drawable.ic_copy), contentDescription = null, modifier = Modifier.size(18.dp))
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
    val ignored: Boolean,
    val onSetIgnored: ((Boolean) -> Unit)?,
)

/**
 * Which entry the panel menu's word actions act on: the one last opened while it stays open, else the
 * first open one, else the first. [detailOf] gives each entry's detail by position.
 */
internal fun currentEntry(count: Int, lastOpened: Int?, detailOf: (Int) -> Detail): Int {
    if (lastOpened != null && lastOpened < count && detailOf(lastOpened) != Detail.FOLDED) return lastOpened
    return (0 until count).firstOrNull { detailOf(it) != Detail.FOLDED } ?: 0
}

/**
 * How the panel menu names an entry: spelling and reading ("生 なま"), so readings of one spelling are
 * told apart; the spelling alone when the reading is empty or the same (kana words).
 */
internal fun menuWordLabel(expression: String, reading: String): String =
    if (reading.isEmpty() || reading == expression) expression else "$expression $reading"

/** Whether the menu must name the entry its word actions act on: more than one entry, and not exactly one open. */
internal fun currentEntryAmbiguous(count: Int, detailOf: (Int) -> Detail): Boolean =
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
        onReadSentence?.let { R.string.lookup_read_sentence to it },
        onReadAloudHere?.let { R.string.lookup_read_aloud_from_here to it },
        onDontCount?.let { R.string.lookup_dont_count to it },
        onCopyWord?.let { R.string.lookup_copy_word to it },
        onCopySentence?.let { R.string.lookup_copy_sentence to it },
    )
    val markLearned = word?.onMarkLearned
    val wordEntries = if (word == null) {
        emptyList()
    } else {
        listOfNotNull(
            word.onSetStarred?.let { set ->
                (if (word.starred) R.string.action_unstar_word else R.string.action_star_word) to { set(!word.starred) }
            },
            markLearned?.let { R.string.action_mark_learned to it },
            word.onCorrectFurigana?.let { R.string.furigana_correct to it },
            word.onSetIgnored?.let { set ->
                (if (word.ignored) R.string.action_unignore_word else R.string.action_ignore_word) to { set(!word.ignored) }
            },
        )
    }
    if (entries.isEmpty() && wordEntries.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(
                Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.action_more_options),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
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
                    text = { Text(stringResource(label)) },
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
            if (wordEntries.isNotEmpty() && entries.isNotEmpty()) HorizontalDivider()
            for ((label, action) in entries) {
                DropdownMenuItem(
                    text = { Text(stringResource(label)) },
                    onClick = {
                        open = false
                        action()
                    },
                )
            }
        }
    }
}

private val BUBBLE_HEIGHT = 40.dp

internal val BUBBLE_TOUCH_HEIGHT = 48.dp

internal val BUBBLE_INSET = (BUBBLE_TOUCH_HEIGHT - BUBBLE_HEIGHT) / 2

internal val BUBBLE_GAP = 6.dp
