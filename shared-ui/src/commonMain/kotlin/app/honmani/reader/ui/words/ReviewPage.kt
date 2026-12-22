package app.honmani.reader.ui.words

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.library_empty_sample
import app.honmani.reader.sharedui.resources.review_card_new
import app.honmani.reader.sharedui.resources.review_chip_a_book
import app.honmani.reader.sharedui.resources.review_chip_all_learning
import app.honmani.reader.sharedui.resources.review_chip_due
import app.honmani.reader.sharedui.resources.review_chip_due_only
import app.honmani.reader.sharedui.resources.review_chip_starred
import app.honmani.reader.sharedui.resources.review_chip_this_book
import app.honmani.reader.sharedui.resources.review_continue_reading
import app.honmani.reader.sharedui.resources.review_go_to_library
import app.honmani.reader.sharedui.resources.review_page_ahead_body
import app.honmani.reader.sharedui.resources.review_page_ahead_title
import app.honmani.reader.sharedui.resources.review_page_due
import app.honmani.reader.sharedui.resources.review_page_no_starred_body
import app.honmani.reader.sharedui.resources.review_page_no_starred_title
import app.honmani.reader.sharedui.resources.review_page_no_words_body
import app.honmani.reader.sharedui.resources.review_page_no_words_title
import app.honmani.reader.sharedui.resources.review_page_nothing_body
import app.honmani.reader.sharedui.resources.review_page_nothing_title
import app.honmani.reader.sharedui.resources.review_page_settings
import app.honmani.reader.sharedui.resources.review_page_stats
import app.honmani.reader.sharedui.resources.review_pick_book
import app.honmani.reader.sharedui.resources.review_start
import app.honmani.reader.sharedui.resources.review_start_description
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReviewScopeChoice
import app.honmani.reader.ui.settings.ReviewSettingsSection
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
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
 * The Review page of Words: how many cards are due and how many new words wait, Start, what to
 * work on, the review's settings and a way to the statistics. Start opens the review screen.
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
    /** False while no word is saved: the page then explains where words come from. */
    hasWords: Boolean = true,
    /** The Stats button: on to the Progress tab. */
    onShowStats: () -> Unit = {},
    /** Offered under the message when there is nothing to review: back to reading. */
    readNext: ReadNext? = null,
    onReadNext: (ReadNext) -> Unit = {},
) {
    val state = reviewPageState(choice.scope, due, newWords, starredLearning, hasWords)
    // Reviews only starts no new word.
    val newShown = if (choice.scope == ReviewScope.DueOnly) 0 else newWords
    var pickBook by rememberSaveable { mutableStateOf(false) }
    var settings by rememberSaveable { mutableStateOf(false) }
    // Under another chip the counts would be wrong: the button reads plain "Start".
    val startDescription =
        if (state.mode == ReviewPageMode.Due) stringResource(Res.string.review_start_description, due, newShown) else null
    // Counts on top (small), what is due in the middle, and what the thumb needs (the scope
    // chips and a big Start) at the bottom; the page scrolls when the screen is too short.
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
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
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        AnimatedContent(
                            targetState = due,
                            transitionSpec = {
                                if (!motion) {
                                    EnterTransition.None togetherWith ExitTransition.None using null
                                } else {
                                    val up = targetState < initialState
                                    (fadeIn(fadeSpec) + slideInVertically(slideSpec) { if (up) it / 2 else -it / 2 }) togetherWith
                                        (fadeOut(fadeSpec) + slideOutVertically(slideSpec) { if (up) -it / 2 else it / 2 })
                                }
                            },
                            label = "due count",
                        ) { count ->
                            Text(count.toString(), style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(pluralStringResource(Res.plurals.review_page_due, due), style = MaterialTheme.typography.titleMedium)
                        Text(
                            pluralStringResource(Res.plurals.review_card_new, newShown, newShown),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                ReviewPageMode.Nothing -> Message(Res.string.review_page_nothing_title, Res.string.review_page_nothing_body)
                ReviewPageMode.Ahead -> Message(Res.string.review_page_ahead_title, Res.string.review_page_ahead_body)
                ReviewPageMode.NoStarred -> Message(Res.string.review_page_no_starred_title, Res.string.review_page_no_starred_body)
                ReviewPageMode.NoWords -> Message(Res.string.review_page_no_words_title, Res.string.review_page_no_words_body)
            }
            if (readNext != null && state.mode in EMPTY_MODES) {
                Spacer(Modifier.height(8.dp))
                Button(onClick = { onReadNext(readNext) }) {
                    Text(
                        when (readNext) {
                            is ReadNext.Continue -> stringResource(Res.string.review_continue_reading, readNext.title)
                            ReadNext.Sample -> stringResource(Res.string.library_empty_sample)
                            ReadNext.Library -> stringResource(Res.string.review_go_to_library)
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (state.mode != ReviewPageMode.NoWords) FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth(),
            ) {
                @Composable
                fun chip(scope: ReviewScope, label: String, onClick: () -> Unit = { choice.onChange(scope) }) {
                    val selected = choice.scope == scope
                    FilterChip(
                        selected = selected,
                        onClick = onClick,
                        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 160.dp)) },
                        // A tick as well as the tint: a selected chip stands out in every theme.
                        leadingIcon = if (selected) {
                            { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                        } else {
                            null
                        },
                        colors = selectedChipColors(),
                    )
                }
                chip(ReviewScope.Due, stringResource(Res.string.review_chip_due))
                chip(ReviewScope.DueOnly, stringResource(Res.string.review_chip_due_only))
                chip(ReviewScope.ThisBook, stringResource(Res.string.review_chip_this_book))
                val book = choice.scope as? ReviewScope.Book
                if (choice.books.isNotEmpty() || book != null) {
                    chip(book ?: ReviewScope.Book(-1, ""), book?.title ?: stringResource(Res.string.review_chip_a_book)) { pickBook = true }
                }
                chip(ReviewScope.Starred, stringResource(Res.string.review_chip_starred))
                chip(ReviewScope.AllLearning, stringResource(Res.string.review_chip_all_learning))
            }
            if (state.mode != ReviewPageMode.NoWords) Button(
                onClick = onStart,
                enabled = state.canStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .then(if (startDescription != null) Modifier.semantics { contentDescription = startDescription } else Modifier),
            ) { Text(stringResource(Res.string.review_start), style = MaterialTheme.typography.titleLarge) }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = { settings = true }) { Text(stringResource(Res.string.review_page_settings)) }
                TextButton(onClick = onShowStats) { Text(stringResource(Res.string.review_page_stats)) }
            }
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
    if (pickBook) {
        BookPickerDialog(
            books = choice.books,
            title = stringResource(Res.string.review_pick_book),
            onPick = { book ->
                pickBook = false
                if (book != null) choice.onChange(ReviewScope.Book(book.id, book.title))
            },
            onDismiss = { pickBook = false },
        )
    }
}

/**
 * Picks one of [books]: "A book…" on the Review page, the book filter of the Words list. [allLabel],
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

/** The page modes with nothing to start: they offer [ReadNext]. */
private val EMPTY_MODES = setOf(ReviewPageMode.Nothing, ReviewPageMode.NoStarred, ReviewPageMode.NoWords)

@Composable
private fun Message(title: StringResource, body: StringResource) {
    Text(stringResource(title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    Text(
        stringResource(body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}
