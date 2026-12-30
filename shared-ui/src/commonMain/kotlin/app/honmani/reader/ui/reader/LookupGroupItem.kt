package app.honmani.reader.ui.reader

import app.honmani.reader.sharedui.resources.lookup_card_meaning
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.difficulty.BookUses
import app.honmani.reader.lookup.FuriganaOverride
import app.honmani.reader.lookup.GlossLine
import app.honmani.reader.lookup.KanjiInfo
import app.honmani.reader.lookup.LookupGroup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.Sense
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.lookup_save_this
import app.honmani.reader.sharedui.resources.lookup_save_instead
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_add_to_anki
import app.honmani.reader.sharedui.resources.action_listen
import app.honmani.reader.sharedui.resources.action_remove_from_words
import app.honmani.reader.sharedui.resources.action_star_word
import app.honmani.reader.sharedui.resources.action_unstar_word
import app.honmani.reader.sharedui.resources.anki_adding
import app.honmani.reader.sharedui.resources.ic_add_card
import app.honmani.reader.sharedui.resources.ic_in_anki
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.ic_star_border
import app.honmani.reader.sharedui.resources.lookup_always_all
import app.honmani.reader.sharedui.resources.lookup_book_count
import app.honmani.reader.sharedui.resources.lookup_book_count_forms
import app.honmani.reader.sharedui.resources.lookup_book_count_search
import app.honmani.reader.sharedui.resources.lookup_examples_collapsed
import app.honmani.reader.sharedui.resources.lookup_examples_expanded
import app.honmani.reader.sharedui.resources.lookup_expand
import app.honmani.reader.sharedui.resources.lookup_fold
import app.honmani.reader.sharedui.resources.lookup_in_words
import app.honmani.reader.sharedui.resources.lookup_in_words_options
import app.honmani.reader.sharedui.resources.lookup_learn
import app.honmani.reader.sharedui.resources.lookup_more_meanings
import app.honmani.reader.sharedui.resources.lookup_saved
import app.honmani.reader.sharedui.resources.lookup_show_less
import app.honmani.reader.sharedui.resources.lookup_show_more
import app.honmani.reader.sharedui.resources.panel_review_due
import app.honmani.reader.sharedui.resources.panel_review_forgot
import app.honmani.reader.sharedui.resources.panel_review_forgot_description
import app.honmani.reader.sharedui.resources.panel_review_got_it
import app.honmani.reader.sharedui.resources.panel_review_got_it_description
import app.honmani.reader.sharedui.resources.word_in_anki
import app.honmani.reader.sharedui.resources.word_label_anki
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.MotionSpinner
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.motionSpring
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** How much of a result the panel shows. */
enum class Detail {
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
    onLookupWord: (String) -> Unit,
    showAnki: Boolean = true,
    /** The star, where the word has no Anki button; null: it is in the panel's menu, or there is none. */
    onSetStarred: ((Boolean) -> Unit)? = null,
    onListen: () -> Unit = {},
    onLearn: (() -> Unit)? = null,
    /** Removes the saved word from Words; offered from the "In Words" label. */
    onRemove: (() -> Unit)? = null,
    saved: Boolean = false,
    /** Saves this word in place of the one the tap saved ([insteadOfSaved]) or, where it saved none, by itself; null: not offered. */
    onSaveThis: (() -> Unit)? = null,
    insteadOfSaved: Boolean = false,
    /** The word is due for review: Forgot / Got it under its header ([onReview] with true for Got it). */
    due: Boolean = false,
    onReview: (Boolean) -> Unit = {},
    kanji: Map<String, KanjiInfo> = emptyMap(),
    onShowKanji: (String) -> Unit = {},
    /** The reader's furigana correction of this word (see [FuriganaOverride]); empty if none. */
    furigana: String = "",
    /** The meaning just chosen for the word's cards, shown under its meanings; null: none. */
    cardMeaning: String? = null,
    /** The sentence the word was tapped in, for "met before" ([MetBefore]); null shows none. */
    metIn: String? = null,
    /** Drawn right under the meanings, before the examples (the bar of a tapped highlight). */
    underMeanings: (@Composable () -> Unit)? = null,
    /** A menu of the word's own, after its buttons. */
    menu: (@Composable () -> Unit)? = null,
) {
    val folded = detail == Detail.FOLDED
    val appearance = LocalHonmaniContainer.current.appearanceSettings
    val allMeanings by appearance.fullMeanings.collectAsState()
    val motion = LocalMotionEnabled.current
    val resizeSpec = motionSpatial<IntSize>()
    val columnModifier = if (folded) {
        val expandLabel = stringResource(Res.string.lookup_expand)
        val collapsedState = stringResource(Res.string.lookup_examples_collapsed)
        Modifier
            .fillMaxWidth()
            .semantics { stateDescription = collapsedState }
            .clickable(onClickLabel = expandLabel) { onDetail(if (allMeanings) Detail.FULL else Detail.BRIEF) }
    } else {
        Modifier
    }
    Column(
        // A folded entry opens from a tap anywhere on its row, not only on its text. It has no
        // other targets: its kanji and buttons come when it is opened.
        modifier = columnModifier.then(if (motion) Modifier.animateContentSize(resizeSpec) else Modifier),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (folded) {
            // A line to scan: the word only. Its pitch, frequency and buttons come when it is opened.
            HeadwordWithPitch(group, furigana, starred = starred, plain = true)
        } else {
            val foldLabel = stringResource(Res.string.lookup_fold)
            val expandedState = stringResource(Res.string.lookup_examples_expanded)
            Row(
                // Tapping the word of an open result folds it again.
                modifier = Modifier
                    .semantics { stateDescription = expandedState }
                    .clickable(onClickLabel = foldLabel) { onDetail(Detail.FOLDED) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    HeadwordWithPitch(group, furigana, kanji.keys, onShowKanji, starred = starred)
                    // Metadata row below the headword so BookCount never crushes the headword on 360 dp
                    // screens and doesn't shift the headword baseline once counting finishes.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        group.frequencies.firstOrNull()?.let { FrequencyBadge(it, quiet = true) }
                        BookCount(group)
                        // Without a button that saves, the word says itself that it was.
                        if (saved && onLearn == null) Text(
                            stringResource(Res.string.lookup_saved),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                IconButton(onClick = onListen) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_listen),
                        contentDescription = stringResource(Res.string.action_listen),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (showAnki) {
                    IconButton(onClick = onAddToAnki, enabled = !adding) {
                        if (adding) {
                            // Making the card (with audio) takes a few seconds.
                            val addingText = stringResource(Res.string.anki_adding)
                            MotionSpinner(
                                modifier = Modifier.size(20.dp).semantics { contentDescription = addingText },
                                strokeWidth = 2.dp,
                            )
                        } else {
                            // Named: the plus alone looks like "save this word".
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    painter = painterResource(if (inAnki) Res.drawable.ic_in_anki else Res.drawable.ic_add_card),
                                    contentDescription = stringResource(
                                        if (inAnki) Res.string.word_in_anki else Res.string.action_add_to_anki,
                                    ),
                                    tint = if (inAnki) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    stringResource(Res.string.word_label_anki),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    modifier = Modifier.clearAndSetSemantics {},
                                )
                            }
                        }
                    }
                }
                if (onSetStarred != null) {
                    IconButton(onClick = { onSetStarred(!starred) }) {
                        Icon(
                            painter = if (starred) rememberVectorPainter(Icons.Filled.Star) else painterResource(Res.drawable.ic_star_border),
                            contentDescription = stringResource(if (starred) Res.string.action_unstar_word else Res.string.action_star_word),
                            tint = if (starred) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                menu?.invoke()
            }
        }
        if (folded) {
            FoldedMeaning(group)
            return@Column
        }
        // Only allocate AnimatedVisibility transition state when the word is (or was) due.
        var hadDue by remember(group) { mutableStateOf(due) }
        if (due) hadDue = true
        if (LocalMotionEnabled.current && hadDue) {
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
        // Grammar ("te-form · teiru") is often why a word was tapped, so it always shows.
        InflectionLabels(group)
        val sections = if (brief) group.sections.take(1) else group.sections
        var hidden = brief && group.sections.size > 1
        var moreMeanings = 0
        sections.forEach { section ->
            val lines = if (detail == Detail.BRIEF) LookupGroups.brief(section.lines) else section.lines
            val senses = if (detail == Detail.BRIEF) section.senses.take(LookupGroups.BRIEF_SENSES) else section.senses
            // Lines are drawn when there are any; plain senses otherwise.
            val cut = if (section.lines.isNotEmpty()) lines.size < section.lines.size else senses.size < section.senses.size
            if (cut) hidden = true
            if (brief) moreMeanings += if (section.lines.isNotEmpty()) LookupGroups.leftOut(section.lines) else section.senses.size - senses.size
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
            // Says so when the meaning looked for may be among the hidden ones.
            brief && hidden -> DetailLink(
                if (moreMeanings > 0) pluralStringResource(Res.plurals.lookup_more_meanings, moreMeanings, moreMeanings) else stringResource(Res.string.lookup_show_more),
            ) { onDetail(Detail.FULL) }
            detail == Detail.FULL -> FlowRow(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                DetailLink(stringResource(Res.string.lookup_show_less)) { onDetail(Detail.BRIEF) }
                // Whoever opens them each time need not look for the setting.
                if (!allMeanings) DetailLink(stringResource(Res.string.lookup_always_all)) { appearance.setFullMeanings(true) }
            }
        }
        if (onSaveThis != null) DetailLink(stringResource(if (insteadOfSaved) Res.string.lookup_save_instead else Res.string.lookup_save_this), onSaveThis)
        if (!cardMeaning.isNullOrBlank()) {
            Text(
                stringResource(Res.string.lookup_card_meaning, cardMeaning),
                style = MaterialTheme.typography.bodySmall.ja(),
                color = MaterialTheme.colorScheme.primary,
            )
        }
        underMeanings?.invoke()
        if (metIn != null) MetBefore(group.expression, group.reading, metIn)
        ExamplesRow(group.expression, group.reading, group.usuallyKana, onLookupWord)
    }
}

/**
 * "N× in this book", small after the headword: how often the word occurs in the open book
 * ([LocalBookOccurrences]; "all forms" for a verb or adjective); a tap opens the in-book search for
 * the form it is written in most (こと for 事), or the stem of an inflecting word. Its space is kept
 * while it is counted, so the line doesn't shift; nothing for 0, an ungraded book or no book.
 */
@Composable
private fun BookCount(group: LookupGroup) {
    val occurrences = LocalBookOccurrences.current ?: return
    val counted by produceState<BookUses?>(COUNTING, occurrences, group) {
        value = COUNTING
        value = occurrences.count(group)
    }
    val uses = counted ?: return
    val style = MaterialTheme.typography.labelMedium
    if (uses === COUNTING) {
        Text(
            pluralStringResource(Res.plurals.lookup_book_count, 0, 0),
            style = style,
            modifier = Modifier.padding(vertical = 6.dp).alpha(0f).clearAndSetSemantics {},
        )
        return
    }
    if (uses.count <= 0) return
    Text(
        text = pluralStringResource(
            if (uses.allForms) Res.plurals.lookup_book_count_forms else Res.plurals.lookup_book_count,
            uses.count,
            uses.count,
        ),
        style = style,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .clickable(onClickLabel = stringResource(Res.string.lookup_book_count_search), role = Role.Button) {
                occurrences.onSearch(uses.searchForm)
            }
            .padding(vertical = 6.dp),
    )
}

/** Stands for a count not known yet. */
private val COUNTING = BookUses(-1, "")

/**
 * A word due for review offers its review here, in a quiet line: Forgot or Got it, graded as on
 * the review screen; ignoring it leaves the word due.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DueReview(group: LookupGroup, onReview: (Boolean) -> Unit) {
    val forgotLabel = stringResource(Res.string.panel_review_forgot_description, group.expression)
    val gotItLabel = stringResource(Res.string.panel_review_got_it_description, group.expression)
    // A FlowRow so that at a large font scale the buttons wrap below the label instead of squeezing
    // it. The label keeps its own width (a weighted item would be broken at its longest word) and a
    // weighted spacer pushes the buttons, kept together in one Row, to the end of the line.
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(Res.string.panel_review_due),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 8.dp),
        )
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { onReview(false) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.semantics { contentDescription = forgotLabel },
            ) {
                Text(stringResource(Res.string.panel_review_forgot))
            }
            FilledTonalButton(onClick = { onReview(true) }, modifier = Modifier.semantics { contentDescription = gotItLabel }) {
                Text(stringResource(Res.string.panel_review_got_it))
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
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClickLabel = stringResource(Res.string.lookup_in_words_options)) { menu = true }
                        .padding(horizontal = 8.dp)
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
                    stringResource(Res.string.lookup_in_words),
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
            if (onRemove != null && menu) {
                DropdownMenu(expanded = true, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(Res.string.action_remove_from_words)) },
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
            Text(stringResource(Res.string.lookup_learn))
        }
    }
}

@Composable
private fun DetailLink(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clickable(onClickLabel = text, role = Role.Button, onClick = onClick)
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
        style = MaterialTheme.typography.bodyMedium.ja(),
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (title != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Text(
                    text = LookupGroups.shortTitle(title),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        if (lines.isNotEmpty()) {
            GlossLines(lines, onLookup = onLookupWord)
            return@Column
        }
        val bodyStyle = MaterialTheme.typography.bodyMedium.ja()
        senses.forEachIndexed { i, sense ->
            val glosses = sense.glosses.joinToString("; ")
            if (senseCount > 1) {
                Row {
                    Text(
                        text = "${i + 1}.",
                        style = bodyStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(min = 24.dp).padding(end = 6.dp),
                    )
                    ScanText(
                        text = AnnotatedString(glosses),
                        style = bodyStyle,
                        onScan = onLookupWord,
                    )
                }
            } else {
                ScanText(
                    text = AnnotatedString(glosses),
                    style = bodyStyle,
                    onScan = onLookupWord,
                )
            }
        }
    }
}
