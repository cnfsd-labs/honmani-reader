package app.honmani.reader.ui.reader

import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.R
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.GlossLine
import app.honmani.reader.lookup.KanjiInfo
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.Sense
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionSpring

/** How much of a result the panel shows. */
internal enum class Detail {
    /** The word and its first meaning on one line. */
    FOLDED,

    /** The first meanings of the first dictionary, without examples. */
    BRIEF,

    /** Everything. */
    FULL,
}

@Composable
internal fun LookupGroupItem(
    group: LookupGroup,
    detail: Detail,
    onDetail: (Detail) -> Unit,
    inAnki: Boolean,
    adding: Boolean,
    onAddToAnki: () -> Unit,
    starred: Boolean,
    onSetStarred: ((Boolean) -> Unit)?,
    onLookupWord: (String) -> Unit,
    showAnki: Boolean = true,
    ignored: Boolean = false,
    onSetIgnored: ((Boolean) -> Unit)? = null,
    /** Whether the word is known already: then it offers no "Mark as learned". */
    learned: Boolean = false,
    onMarkLearned: (() -> Unit)? = null,
    onListen: () -> Unit = {},
    onLearn: (() -> Unit)? = null,
    /** Removes the saved word from Words; offered from the "In Words" label. */
    onRemove: (() -> Unit)? = null,
    saved: Boolean = false,
    /** The word is due for review: Forgot / Got it under its header ([onReview] with true for Got it). */
    due: Boolean = false,
    onReview: (Boolean) -> Unit = {},
    kanji: Map<String, KanjiInfo> = emptyMap(),
    onShowKanji: (String) -> Unit = {},
    /** The reader's furigana correction of this word (see [FuriganaOverride]); empty if none. */
    furigana: String = "",
    /** Opens the furigana editor; null (a word reached from a reference, or kana only) shows no such entry. */
    onCorrectFurigana: (() -> Unit)? = null,
) {
    val folded = detail == Detail.FOLDED
    val expandLabel = stringResource(R.string.lookup_expand)
    val foldLabel = stringResource(R.string.lookup_fold)
    val collapsedState = stringResource(R.string.lookup_examples_collapsed)
    val expandedState = stringResource(R.string.lookup_examples_expanded)
    Column(
        // A folded entry opens from a tap anywhere on its row, not only on its text. It has no
        // other targets: its kanji, star and menu come when it is opened.
        modifier = if (folded) {
            Modifier
                .fillMaxWidth()
                .semantics { stateDescription = collapsedState }
                .clickable(onClickLabel = expandLabel) { onDetail(Detail.BRIEF) }
        } else {
            Modifier
        },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (folded) {
            // A line to scan: the word only. Its pitch, frequency and buttons come when it is opened.
            HeadwordWithPitch(group, furigana, starred = starred, plain = true)
        } else {
            Row(
                // Tapping the word of an open result folds it again.
                modifier = Modifier
                    .semantics { stateDescription = expandedState }
                    .clickable(onClickLabel = foldLabel) { onDetail(Detail.FOLDED) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HeadwordWithPitch(group, furigana, kanji.keys, onShowKanji, starred = starred)
                    group.frequencies.firstOrNull()?.let { FrequencyBadge(it, quiet = true) }
                }
                IconButton(onClick = onListen) {
                    Icon(
                        painter = painterResource(R.drawable.ic_listen),
                        contentDescription = stringResource(R.string.action_listen),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showAnki) {
                    IconButton(onClick = onAddToAnki, enabled = !adding) {
                        if (adding) {
                            // Making the card (with audio) takes a few seconds.
                            val addingText = stringResource(R.string.anki_adding)
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp).semantics { contentDescription = addingText },
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Icon(
                                painter = painterResource(if (inAnki) R.drawable.ic_in_anki else R.drawable.ic_add_card),
                                contentDescription = stringResource(
                                    if (inAnki) R.string.word_in_anki else R.string.action_add_to_anki,
                                ),
                                tint = if (inAnki) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                val markLearned = onMarkLearned?.takeUnless { learned }
                if (onSetStarred != null || onSetIgnored != null || onCorrectFurigana != null || markLearned != null) {
                    // Used now and then, so out of the way: the star shows beside the word once set.
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(
                                Icons.Filled.MoreVert,
                                contentDescription = stringResource(R.string.action_more_options),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (onSetStarred != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (starred) R.string.action_unstar_word else R.string.action_star_word)) },
                                    onClick = {
                                        menu = false
                                        onSetStarred(!starred)
                                    },
                                )
                            }
                            if (markLearned != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_mark_learned)) },
                                    onClick = {
                                        menu = false
                                        markLearned()
                                    },
                                )
                            }
                            if (onCorrectFurigana != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.furigana_correct)) },
                                    onClick = {
                                        menu = false
                                        onCorrectFurigana()
                                    },
                                )
                            }
                            if (onSetIgnored != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(if (ignored) R.string.action_unignore_word else R.string.action_ignore_word)) },
                                    onClick = {
                                        menu = false
                                        onSetIgnored(!ignored)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
        if (folded) {
            FoldedMeaning(group)
            return@Column
        }
        if (LocalMotionEnabled.current) {
            AnimatedVisibility(
                visible = due,
                enter = expandVertically(motionSpring()) + fadeIn(motionSpring()),
                exit = shrinkVertically(motionSpring()) + fadeOut(motionSpring()),
            ) { DueReview(group, onReview) }
        } else if (due) {
            DueReview(group, onReview)
        }
        if (onLearn != null) LearnButton(saved, onLearn, onRemove)
        val brief = detail == Detail.BRIEF
        // Grammar ("te-form · teiru") and dictionary names only in the full view.
        if (!brief) InflectionLabels(group)
        val sections = if (brief) group.sections.take(1) else group.sections
        var hidden = brief && (group.sections.size > 1 || LookupGroups.visibleInflections(group.inflections).isNotEmpty())
        sections.forEach { section ->
            val lines = if (detail == Detail.BRIEF) LookupGroups.brief(section.lines) else section.lines
            val senses = if (detail == Detail.BRIEF) section.senses.take(LookupGroups.BRIEF_SENSES) else section.senses
            // Lines are drawn when there are any; plain senses otherwise.
            val cut = if (section.lines.isNotEmpty()) lines.size < section.lines.size else senses.size < section.senses.size
            if (cut) hidden = true
            DictionarySectionItem(
                title = section.dictionaryTitle.takeUnless { brief },
                lines = lines,
                senses = senses,
                senseCount = section.senses.size,
                onLookupWord = onLookupWord,
            )
        }
        if (!brief) KanjiOfWord(group.expression, kanji, onShowKanji)
        when {
            brief && hidden -> DetailLink(stringResource(R.string.lookup_show_more)) { onDetail(Detail.FULL) }
            detail == Detail.FULL -> DetailLink(stringResource(R.string.lookup_show_less)) { onDetail(Detail.BRIEF) }
        }
        BookCountRow(group.expression)
        ExamplesRow(group.expression, group.reading, onLookupWord)
    }
}

/**
 * "N× in this book": how often the word occurs in the open book ([LocalBookOccurrences]); a tap
 * opens the in-book search for it. Comes when counted; nothing for 0, an ungraded book or no book.
 */
@Composable
private fun BookCountRow(expression: String) {
    val occurrences = LocalBookOccurrences.current ?: return
    val count by produceState<Int?>(null, occurrences, expression) { value = occurrences.count(expression) }
    val uses = count?.takeIf { it > 0 } ?: return
    DetailLink(
        text = pluralStringResource(R.plurals.lookup_book_count, uses, uses),
        clickLabel = stringResource(R.string.lookup_book_count_search),
    ) { occurrences.onSearch(expression) }
}

/**
 * A word due for review offers its review here, in a quiet line: Forgot or Got it, graded as on
 * the review screen; ignoring it leaves the word due.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DueReview(group: LookupGroup, onReview: (Boolean) -> Unit) {
    val forgotLabel = stringResource(R.string.panel_review_forgot_description, group.expression)
    val gotItLabel = stringResource(R.string.panel_review_got_it_description, group.expression)
    // A FlowRow so that at a large font scale the buttons wrap below the label instead of squeezing
    // it. The label keeps its own width (a weighted item would be broken at its longest word) and a
    // weighted spacer pushes the buttons, kept together in one Row, to the end of the line.
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.panel_review_due),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp),
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onReview(false) }, modifier = Modifier.semantics { contentDescription = forgotLabel }) {
                Text(stringResource(R.string.panel_review_forgot))
            }
            FilledTonalButton(onClick = { onReview(true) }, modifier = Modifier.semantics { contentDescription = gotItLabel }) {
                Text(stringResource(R.string.panel_review_got_it))
            }
        }
    }
}

/**
 * "+ Learn" for a word found by a search, or that it is in Words already; that label opens a small
 * menu to remove the word again ([onRemove]), for one saved by mistake.
 */
@Composable
private fun LearnButton(saved: Boolean, onLearn: () -> Unit, onRemove: (() -> Unit)?) {
    if (saved) {
        var menu by remember { mutableStateOf(false) }
        Box {
            Row(
                modifier = if (onRemove != null) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClickLabel = stringResource(R.string.lookup_in_words_options)) { menu = true }
                        .padding(vertical = 6.dp, horizontal = 4.dp)
                } else {
                    Modifier
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    stringResource(R.string.lookup_in_words),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (onRemove != null) {
                    // Shows that the label opens a menu.
                    Icon(
                        Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            if (onRemove != null) {
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_remove_from_words)) },
                        onClick = {
                            menu = false
                            onRemove()
                        },
                    )
                }
            }
        }
    } else {
        FilledTonalButton(onClick = onLearn) {
            Text(stringResource(R.string.lookup_learn))
        }
    }
}

@Composable
private fun DetailLink(text: String, clickLabel: String = text, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clickable(onClickLabel = clickLabel, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/** A folded result: its first meaning on one line. */
@Composable
private fun FoldedMeaning(group: LookupGroup) {
    val meaning = group.sections.firstNotNullOfOrNull { section ->
        section.senses.firstOrNull()?.glosses?.joinToString("; ")
    }.orEmpty()
    Text(
        text = meaning,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun DictionarySectionItem(
    /** Null in the short view. */
    title: String?,
    lines: List<GlossLine>,
    senses: List<Sense>,
    senseCount: Int,
    onLookupWord: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (title != null) {
            Text(
                text = LookupGroups.shortTitle(title),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary,
            )
        }
        if (lines.isNotEmpty()) {
            GlossLines(lines, onLookup = onLookupWord)
            return@Column
        }
        senses.forEachIndexed { i, sense ->
            val glosses = sense.glosses.joinToString("; ")
            ScanText(
                text = AnnotatedString(if (senseCount > 1) "${i + 1}. $glosses" else glosses),
                style = MaterialTheme.typography.bodyMedium,
                onScan = onLookupWord,
            )
        }
    }
}
