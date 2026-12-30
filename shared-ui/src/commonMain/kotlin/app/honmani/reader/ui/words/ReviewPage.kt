package app.honmani.reader.ui.words

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.decks.StudyDeck
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.data.review.ScopeCount
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.deck_about
import app.honmani.reader.sharedui.resources.deck_add
import app.honmani.reader.sharedui.resources.deck_add_hint
import app.honmani.reader.sharedui.resources.library_empty_sample
import app.honmani.reader.sharedui.resources.review_chip_all_learning
import app.honmani.reader.sharedui.resources.review_chip_due
import app.honmani.reader.sharedui.resources.review_chip_due_only
import app.honmani.reader.sharedui.resources.review_chip_starred
import app.honmani.reader.sharedui.resources.review_chip_this_book
import app.honmani.reader.sharedui.resources.review_continue_reading
import app.honmani.reader.sharedui.resources.review_go_to_library
import app.honmani.reader.sharedui.resources.review_lookups_all
import app.honmani.reader.sharedui.resources.review_lookups_note
import app.honmani.reader.sharedui.resources.review_lookups_question
import app.honmani.reader.sharedui.resources.review_lookups_starred
import app.honmani.reader.sharedui.resources.review_page_ahead_body
import app.honmani.reader.sharedui.resources.review_page_ahead_cards
import app.honmani.reader.sharedui.resources.review_page_cards
import app.honmani.reader.sharedui.resources.review_page_deck_body
import app.honmani.reader.sharedui.resources.review_page_deck_cards
import app.honmani.reader.sharedui.resources.review_page_deck_nothing_body
import app.honmani.reader.sharedui.resources.review_page_deck_nothing_title
import app.honmani.reader.sharedui.resources.review_page_held_body
import app.honmani.reader.sharedui.resources.review_page_held_title
import app.honmani.reader.sharedui.resources.review_page_learn_more
import app.honmani.reader.sharedui.resources.review_page_minutes
import app.honmani.reader.sharedui.resources.review_left_again
import app.honmani.reader.sharedui.resources.review_page_new
import app.honmani.reader.sharedui.resources.review_page_no_cards_body
import app.honmani.reader.sharedui.resources.review_page_no_cards_now_body
import app.honmani.reader.sharedui.resources.review_page_no_cards_title
import app.honmani.reader.sharedui.resources.review_page_no_starred_body
import app.honmani.reader.sharedui.resources.review_page_no_starred_title
import app.honmani.reader.sharedui.resources.review_page_no_words_body
import app.honmani.reader.sharedui.resources.review_page_no_words_title
import app.honmani.reader.sharedui.resources.review_page_nothing_body
import app.honmani.reader.sharedui.resources.review_page_nothing_in_days
import app.honmani.reader.sharedui.resources.review_page_nothing_title
import app.honmani.reader.sharedui.resources.review_page_nothing_tomorrow
import app.honmani.reader.sharedui.resources.review_page_reviews
import app.honmani.reader.sharedui.resources.review_page_settings
import app.honmani.reader.sharedui.resources.review_scope_books
import app.honmani.reader.sharedui.resources.review_scope_count
import app.honmani.reader.sharedui.resources.review_scope_deck_count
import app.honmani.reader.sharedui.resources.review_scope_deck_done
import app.honmani.reader.sharedui.resources.review_scope_decks
import app.honmani.reader.sharedui.resources.review_scope_group
import app.honmani.reader.sharedui.resources.review_scope_later
import app.honmani.reader.sharedui.resources.review_scope_none
import app.honmani.reader.sharedui.resources.review_scope_title
import app.honmani.reader.sharedui.resources.review_scope_today
import app.honmani.reader.sharedui.resources.review_start
import app.honmani.reader.sharedui.resources.review_start_description
import app.honmani.reader.ui.CardArt
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.decks.DeckDialog
import app.honmani.reader.ui.decks.ReviewDecks
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReadNextButton
import app.honmani.reader.ui.review.ReviewScopeChoice
import app.honmani.reader.ui.settings.ReviewSettingsSection
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** What the Review page tells and whether Start works. */
enum class ReviewPageMode {
    /** Cards are due, or new words wait ([ReviewScope.Due]). */
    Due,

    /** Nothing due today. */
    Nothing,

    /** Another group of words, reviewed ahead of schedule. */
    Ahead,

    /** The Starred chip while no learning word is starred. */
    NoStarred,

    /** No word saved yet: nothing to start, nothing to choose. */
    NoWords,
}

/** The minutes [cards] take at [millisPerCard], at least one; null without a pace. */
fun reviewMinutes(cards: Int, millisPerCard: Long?): Int? =
    millisPerCard?.let { ((cards * it + 30_000) / 60_000).toInt().coerceAtLeast(1) }

class ReviewPageState(val mode: ReviewPageMode, val canStart: Boolean)

/**
 * The page for the chosen [scope]; [starredLearning] counts the starred words in Learning.
 * [hasWords] is false for a person who has saved no word at all.
 */
fun reviewPageState(
    scope: ReviewScope,
    due: Int,
    newWords: Int,
    starredLearning: Int,
    hasWords: Boolean = true,
): ReviewPageState = when {
    !hasWords -> ReviewPageState(ReviewPageMode.NoWords, false)
    scope == ReviewScope.Due || scope == ReviewScope.DueOnly ->
        if (due + (if (scope == ReviewScope.DueOnly) 0 else newWords) == 0) ReviewPageState(ReviewPageMode.Nothing, false) else ReviewPageState(ReviewPageMode.Due, true)
    scope == ReviewScope.Starred && starredLearning == 0 -> ReviewPageState(ReviewPageMode.NoStarred, false)
    else -> ReviewPageState(ReviewPageMode.Ahead, true)
}

/**
 * The Review page of Words: the cards waiting (due ones and new words) as a stack, what to work on,
 * Start and the review's settings. Start, or a tap on the stack, opens the review screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewPage(
    due: Int,
    newWords: Int,
    starredLearning: Int,
    onStart: () -> Unit,
    choice: ReviewScopeChoice,
    modifier: Modifier = Modifier,
    /** What one card takes this reader; null while too little was reviewed to say. */
    millisPerCard: Long? = null,
    /** False while no word is saved: the page then explains where words come from. */
    hasWords: Boolean = true,
    /** Offered under the message when there is nothing to review: back to reading. */
    readNext: ReadNext? = null,
    onReadNext: (ReadNext) -> Unit = {},
    decks: ReviewDecks = ReviewDecks(),
    /** In how many days the next card is due, for the page with nothing to review; null: not known. */
    daysToNext: suspend () -> Int? = { null },
    /** New words the day's limit keeps for the next days; [onLearnMore] allows some of them today. */
    heldWords: Int = 0,
    /** Of the new words, those passed once today that come a second time. */
    againWords: Int = 0,
    /** Of the [due] ones, those already asked and forgotten today. */
    forgotten: Int = 0,
    onLearnMore: () -> Unit = {},
    /** Emits when a session would hold other cards: the scope's are counted again. */
    cardChanges: Flow<Any> = emptyFlow(),
    /** Asks once which of the words looked up become cards; [onLookupsAnswered] gets true for only the starred ones. */
    askLookups: Boolean = false,
    onLookupsAnswered: (onlyStarred: Boolean) -> Unit = {},
) {
    val state = reviewPageState(choice.scope, due, newWords, starredLearning, hasWords || decks.decks.isNotEmpty())
    // Reviews only starts no new word.
    val newShown = if (choice.scope == ReviewScope.DueOnly) 0 else newWords
    val againShown = minOf(againWords, newShown)
    val forgottenShown = minOf(forgotten, due)
    var choosing by rememberSaveable { mutableStateOf(false) }
    /** The deck whose dialog is open. */
    var about by rememberSaveable { mutableStateOf<String?>(null) }
    val counts = remember { mutableStateMapOf<ReviewScope, ScopeCount>() }
    var changes by remember { mutableIntStateOf(0) }
    LaunchedEffect(cardChanges) {
        // Not after each of a row of changes: the count reads all cards.
        cardChanges.drop(1).collectLatest {
            delay(COUNT_AGAIN_MS)
            changes++
        }
    }
    LaunchedEffect(choice.scope, choosing, due, newWords, heldWords, starredLearning, decks.decks, changes) {
        if (state.mode == ReviewPageMode.NoWords) return@LaunchedEffect
        val chosen = listOfNotNull(choice.scope.takeIf { it != ReviewScope.Due && it != ReviewScope.DueOnly })
        // The books one after another: each has its word list to read.
        val wanted = if (choosing) chosen + decks.decks.map { ReviewScope.Deck(it.id, it.name) } + GROUPS + choice.books.map { ReviewScope.Book(it.id, it.title) } else chosen
        if (wanted.isEmpty()) return@LaunchedEffect
        val count = choice.counter?.invoke() ?: return@LaunchedEffect
        for (scope in wanted.distinct()) counts[scope] = count(scope)
    }
    val ahead = counts[choice.scope]
    var settings by rememberSaveable { mutableStateOf(false) }
    // Under another chip the counts would be wrong: the button reads plain "Start".
    val startDescription =
        if (state.mode == ReviewPageMode.Due) stringResource(Res.string.review_start_description, due, newShown) else null
    // Counts on top (small), what is due in the middle, and what the thumb needs (the scope
    // chips and a big Start) at the bottom, always in sight; what is above scrolls when the screen is too short.
    Column(modifier = modifier.fillMaxSize()) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().weight(1f)) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = 16.dp, vertical = 16.dp),
        ) {
            Spacer(Modifier.weight(1f))
            when (state.mode) {
                ReviewPageMode.Due -> {
                    val motion = LocalMotionEnabled.current
                    val slideSpec = motionSpatial<IntOffset>()
                    val fadeSpec = motionEffects<Float>()
                    CardStack(cards = due + newShown, onClick = onStart, low = askLookups) {
                        AnimatedContent(
                            targetState = due + newShown,
                            transitionSpec = {
                                if (!motion) {
                                    EnterTransition.None togetherWith ExitTransition.None using null
                                } else {
                                    val up = targetState < initialState
                                    (fadeIn(fadeSpec) + slideInVertically(slideSpec) { if (up) it / 2 else -it / 2 }) togetherWith
                                        (fadeOut(fadeSpec) + slideOutVertically(slideSpec) { if (up) -it / 2 else it / 2 })
                                }
                            },
                            label = "card count",
                        ) { count ->
                            Text(count.toString(), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(pluralStringResource(Res.plurals.review_page_cards, due + newShown), style = MaterialTheme.typography.titleMedium)
                    }
                    // What the number is made of: the session counts both.
                    Text(
                        listOfNotNull(
                            (due - forgottenShown).takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.review_page_reviews, it, it) },
                            (newShown - againShown).takeIf { it > 0 }?.let { pluralStringResource(Res.plurals.review_page_new, it, it) },
                            (againShown + forgottenShown).takeIf { it > 0 }?.let { stringResource(Res.string.review_left_again, it) },
                            reviewMinutes(due + newShown, millisPerCard)?.let { stringResource(Res.string.review_page_minutes, it) },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                ReviewPageMode.Nothing -> {
                    val days by produceState<Int?>(null, due, newWords) { value = daysToNext() }
                    val next = days
                    Message(
                        "済",
                        stringResource(Res.string.review_page_nothing_title),
                        when (next) {
                            null -> stringResource(Res.string.review_page_nothing_body)
                            1 -> stringResource(Res.string.review_page_nothing_tomorrow)
                            else -> stringResource(Res.string.review_page_nothing_in_days, next)
                        },
                    )
                    if (heldWords > 0 && choice.scope == ReviewScope.Due) {
                        Text(
                            pluralStringResource(Res.plurals.review_page_held_body, heldWords, heldWords),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        LearnMoreButton(onLearnMore)
                    }
                }
                ReviewPageMode.Ahead -> if (ahead?.total == 0) {
                    if (choice.scope is ReviewScope.Deck) {
                        Message("済", Res.string.review_page_deck_nothing_title, Res.string.review_page_deck_nothing_body)
                        if (ahead.later > 0) LearnMoreButton(onLearnMore)
                    } else if (ahead.later > 0) {
                        Message("済", stringResource(Res.string.review_page_held_title), pluralStringResource(Res.plurals.review_page_held_body, ahead.later, ahead.later))
                        LearnMoreButton(onLearnMore)
                    } else if (choice.scope == ReviewScope.Starred || choice.scope == ReviewScope.AllLearning) {
                        Message("空", Res.string.review_page_no_cards_title, Res.string.review_page_no_cards_now_body)
                    } else {
                        Message("空", Res.string.review_page_no_cards_title, Res.string.review_page_no_cards_body)
                    }
                } else {
                    val total = ahead?.total
                    CardStack(cards = total ?: 1, onClick = onStart) {
                        // Counted in a moment; the card keeps its place until then.
                        Text(total?.toString().orEmpty(), style = MaterialTheme.typography.displayLarge, color = MaterialTheme.colorScheme.primary)
                        Text(pluralStringResource(if (choice.scope is ReviewScope.Deck) Res.plurals.review_page_deck_cards else Res.plurals.review_page_ahead_cards, total ?: 2), style = MaterialTheme.typography.titleMedium)
                    }
                    if (ahead != null) Text(if (choice.scope is ReviewScope.Deck) deckCountText(ahead) else scopeCountText(ahead), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        stringResource(if (choice.scope is ReviewScope.Deck) Res.string.review_page_deck_body else Res.string.review_page_ahead_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                ReviewPageMode.NoStarred -> Message("星", Res.string.review_page_no_starred_title, Res.string.review_page_no_starred_body)
                ReviewPageMode.NoWords -> Message("語", Res.string.review_page_no_words_title, Res.string.review_page_no_words_body)
            }
            if (readNext != null && state.mode in EMPTY_MODES) {
                Spacer(Modifier.height(8.dp))
                ReadNextButton(readNext, onReadNext)
            }
            if (state.mode == ReviewPageMode.NoWords && decks.onAdd != null) {
                OutlinedButton(onClick = decks.onAdd) { Text(stringResource(Res.string.deck_add)) }
            }
            Spacer(Modifier.weight(1f))
            if (askLookups && state.mode != ReviewPageMode.NoWords) LookupsQuestion(onLookupsAnswered)
            // Whoever comes from Anki looks for it here; with a deck there it is under "What to review".
            if (state.mode != ReviewPageMode.NoWords && decks.decks.isEmpty() && decks.onAdd != null) {
                TextButton(onClick = decks.onAdd) { Text(stringResource(Res.string.deck_add)) }
            }
        }
    }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
        ) {
            if (state.mode != ReviewPageMode.NoWords) ScopePicker(choice, onOpen = { choosing = true })
            // Nothing to start: its place goes to what can be done.
            if (state.mode != ReviewPageMode.NoWords && state.mode != ReviewPageMode.Nothing) Button(
                onClick = onStart,
                enabled = state.canStart && !(state.mode == ReviewPageMode.Ahead && ahead?.total == 0),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .then(if (startDescription != null) Modifier.semantics { contentDescription = startDescription } else Modifier),
            ) { Text(stringResource(Res.string.review_start), style = MaterialTheme.typography.titleLarge) }
            if (state.mode != ReviewPageMode.NoWords) TextButton(onClick = { settings = true }) { Text(stringResource(Res.string.review_page_settings)) }
        }
    }
    if (settings) {
        PullDownSheet(onDismiss = { settings = false }) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState(), overscrollEffect = null)
                    .padding(bottom = 24.dp),
            ) {
                ReviewSettingsSection(inSheet = true)
            }
        }
    }
    decks.decks.firstOrNull { it.id == about }?.let { 
        DeckDialog(it, decks, onDismiss = {
            about = null
            // Back to where its (i) is.
            choosing = true
        })
     }
    if (choosing) {
        ScopeSheet(
            choice = choice,
            due = due,
            newWords = newWords,
            counts = counts,
            decks = decks,
            onAbout = {
                choosing = false
                about = it.id
            },
            onPick = {
                choosing = false
                choice.onChange(it)
            },
            onDismiss = { choosing = false },
        )
    }
}

/** Asked once: who made each Anki card by choice wants to know that a look-up is enough here, and may not want that. */
@Composable
internal fun LookupsQuestion(onAnswer: (onlyStarred: Boolean) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = if (LocalEInk.current) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
            Text(stringResource(Res.string.review_lookups_question), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(Res.string.review_lookups_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = { onAnswer(true) }) { Text(stringResource(Res.string.review_lookups_starred)) }
                TextButton(onClick = { onAnswer(false) }) { Text(stringResource(Res.string.review_lookups_all)) }
            }
        }
    }
}

/** The waiting cards as a small stack, as thick as there are cards; a tap starts. */
@Composable
private fun CardStack(cards: Int, onClick: () -> Unit, /** Leaves room for something to answer below. */ low: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val height = if (low) STACK_HEIGHT_LOW else STACK_HEIGHT
    val shape = RoundedCornerShape(24.dp)
    val eInk = LocalEInk.current
    val colors = MaterialTheme.colorScheme
    val border = if (eInk) BorderStroke(1.dp, colors.outline) else null
    Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = if (low) 2.dp else 16.dp)) {
        // The cards behind show at the corners only; one card alone has none.
        if (cards > 2) Surface(shape = shape, color = colors.surfaceContainer, border = border, modifier = Modifier.size(STACK_WIDTH, height).rotate(7f)) {}
        if (cards > 1) Surface(shape = shape, color = colors.surfaceContainerHigh, border = border, modifier = Modifier.size(STACK_WIDTH, height).rotate(-4f)) {}
        Surface(
            onClick = onClick,
            shape = shape,
            color = colors.surfaceContainerHighest,
            border = border,
            shadowElevation = if (eInk) 0.dp else 6.dp,
            // The Start button says the same with its counts.
            modifier = Modifier.widthIn(min = STACK_WIDTH).heightIn(min = height).clearAndSetSemantics {},
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.heightIn(min = height).widthIn(min = STACK_WIDTH).padding(16.dp),
                content = content,
            )
        }
    }
}

private val STACK_WIDTH = 176.dp
private val STACK_HEIGHT = 216.dp
private val STACK_HEIGHT_LOW = 128.dp

/** What to work on: the chosen group of words as one chip that opens all of them with their cards ([ScopeSheet]). */
@Composable
private fun ScopePicker(choice: ReviewScopeChoice, onOpen: () -> Unit) {
    FilterChip(
        // Tinted while it is not the usual review: a choice is never invisible.
        selected = choice.scope != ReviewScope.Due,
        onClick = onOpen,
        label = { Text(scopeName(choice.scope), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp)) },
        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
    )
}

@Composable
private fun scopeName(scope: ReviewScope): String = when (scope) {
    ReviewScope.Due -> stringResource(Res.string.review_chip_due)
    ReviewScope.DueOnly -> stringResource(Res.string.review_chip_due_only)
    ReviewScope.ThisBook -> stringResource(Res.string.review_chip_this_book)
    ReviewScope.Starred -> stringResource(Res.string.review_chip_starred)
    ReviewScope.AllLearning -> stringResource(Res.string.review_chip_all_learning)
    is ReviewScope.Book -> scope.title
    is ReviewScope.Deck -> scope.name
}

@Composable
private fun scopeCountText(count: ScopeCount): String =
    if (count.total == 0 && count.later > 0) pluralStringResource(Res.plurals.review_scope_later, count.later, count.later)
    else if (count.total == 0) stringResource(Res.string.review_scope_none) else stringResource(Res.string.review_scope_count, count.due, count.more)

@Composable
private fun deckCountText(count: ScopeCount): String =
    if (count.more + count.later == 0) stringResource(Res.string.review_scope_deck_done, count.due) else stringResource(Res.string.review_scope_deck_count, number(count.due.toLong()), number(count.more.toLong()), number(count.later.toLong()))

private const val COUNT_AGAIN_MS = 300L

/**
 * Every group of words a review can take, with its cards: today's, the starred ones, and each book like a deck
 * of its own. Books without a word being learned are left out.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScopeSheet(choice: ReviewScopeChoice, due: Int, newWords: Int, counts: Map<ReviewScope, ScopeCount>, decks: ReviewDecks, onAbout: (StudyDeck) -> Unit, onPick: (ReviewScope) -> Unit, onDismiss: () -> Unit) {
    @Composable
    fun heading(text: StringResource) = Text(
        stringResource(text),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
    )

    @Composable
    fun row(scope: ReviewScope, detail: String?, trailing: (@Composable () -> Unit)? = null) {
        val chosen = choice.scope == scope
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .selectable(selected = chosen, role = Role.RadioButton) { onPick(scope) }
                .heightIn(min = 56.dp)
                .padding(horizontal = 24.dp, vertical = 8.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    scopeName(scope),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (chosen) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            trailing?.invoke()
        }
    }
    val books = choice.books.map { ReviewScope.Book(it.id, it.title) }.filter { it == choice.scope || (counts[it]?.total ?: 0) > 0 }
    PullDownSheet(onDismiss = onDismiss) {
        LazyColumn(modifier = Modifier.navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "title") {
                Text(
                    stringResource(Res.string.review_scope_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(horizontal = 24.dp).semantics { heading() },
                )
            }
            item(key = "today") {
                heading(Res.string.review_scope_today)
                val reviews = pluralStringResource(Res.plurals.review_page_reviews, due, due)
                row(ReviewScope.Due, listOf(reviews, pluralStringResource(Res.plurals.review_page_new, newWords, newWords)).joinToString(" · "))
                row(ReviewScope.DueOnly, reviews)
            }
            if (decks.decks.isNotEmpty() || decks.onAdd != null) {
                item(key = "decks") {
                    heading(Res.string.review_scope_decks)
                    for (deck in decks.decks) {
                        val scope = ReviewScope.Deck(deck.id, deck.name)
                        row(scope, counts[scope]?.let { deckCountText(it) }) {
                            IconButton(onClick = { onAbout(deck) }) { Icon(Icons.Outlined.Info, contentDescription = stringResource(Res.string.deck_about, deck.name)) }
                        }
                    }
                    if (decks.onAdd != null) {
                        Column(
                            verticalArrangement = Arrangement.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = Role.Button) {
                                    onDismiss()
                                    decks.onAdd()
                                }
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 24.dp, vertical = 8.dp),
                        ) {
                            Text(stringResource(Res.string.deck_add), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                            if (decks.decks.isEmpty()) {
                                Text(stringResource(Res.string.deck_add_hint), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            item(key = "groups") {
                heading(Res.string.review_scope_group)
                for (scope in GROUPS) row(scope, counts[scope]?.let { scopeCountText(it) })
            }
            if (books.isNotEmpty()) {
                item(key = "books") { heading(Res.string.review_scope_books) }
                items(books, key = { it.id }) { book -> row(book, counts[book]?.let { scopeCountText(it) }) }
            }
        }
    }
}

private val GROUPS = listOf(ReviewScope.ThisBook, ReviewScope.Starred, ReviewScope.AllLearning)

/**
 * Picks one of [books]: the book filter of the Words list. [allLabel],
 * if given, heads the list and picks no book (null).
 */
@Composable
internal fun BookPickerDialog(
    books: List<BookEntity>,
    title: String,
    onPick: (BookEntity?) -> Unit,
    onDismiss: () -> Unit,
    allLabel: String? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            @Composable
            fun row(label: String, onClick: () -> Unit) {
                Text(
                    label,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onClick)
                        .heightIn(min = 48.dp)
                        .padding(vertical = 12.dp),
                )
            }
            LazyColumn {
                if (allLabel != null) item(key = "all") { row(allLabel) { onPick(null) } }
                items(books, key = { it.id }) { book -> row(book.title) { onPick(book) } }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    )
}

/** How many new words [LearnMoreButton] allows beyond the day's limit. */
internal const val LEARN_MORE = 5

@Composable
private fun LearnMoreButton(onClick: () -> Unit) {
    OutlinedButton(onClick = onClick) { Text(stringResource(Res.string.review_page_learn_more, LEARN_MORE)) }
}

/** The page modes with nothing to start: they offer [ReadNext]. */
private val EMPTY_MODES = setOf(ReviewPageMode.Nothing, ReviewPageMode.NoStarred, ReviewPageMode.NoWords)

@Composable
private fun Message(kanji: String, title: StringResource, body: StringResource) = Message(kanji, stringResource(title), stringResource(body))

@Composable
private fun Message(kanji: String, title: String, body: String) {
    CardArt(kanji)
    Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Text(
        body,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
