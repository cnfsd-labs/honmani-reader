package app.honmani.reader.ui.library

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.difficulty.GradingState
import app.honmani.reader.data.library.FolderResult
import app.honmani.reader.data.words.BookCoverage
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_hide_book
import app.honmani.reader.sharedui.resources.action_hide_details
import app.honmani.reader.sharedui.resources.action_mark_finished
import app.honmani.reader.sharedui.resources.action_remove
import app.honmani.reader.sharedui.resources.action_reset_progress
import app.honmani.reader.sharedui.resources.action_save_copy
import app.honmani.reader.sharedui.resources.action_show_details
import app.honmani.reader.sharedui.resources.action_unhide_book
import app.honmani.reader.sharedui.resources.audiobook_export
import app.honmani.reader.sharedui.resources.book_characters_unit
import app.honmani.reader.sharedui.resources.book_difficulty
import app.honmani.reader.sharedui.resources.book_difficulty_detail
import app.honmani.reader.sharedui.resources.book_difficulty_grading
import app.honmani.reader.sharedui.resources.book_difficulty_no_dictionaries
import app.honmani.reader.sharedui.resources.book_finished_on
import app.honmani.reader.sharedui.resources.book_first_read
import app.honmani.reader.sharedui.resources.book_fit_challenge
import app.honmani.reader.sharedui.resources.book_fit_easy
import app.honmani.reader.sharedui.resources.book_fit_fits
import app.honmani.reader.sharedui.resources.book_fit_hard
import app.honmani.reader.sharedui.resources.book_folder_add
import app.honmani.reader.sharedui.resources.book_hidden
import app.honmani.reader.sharedui.resources.book_known_words
import app.honmani.reader.sharedui.resources.book_known_words_tell
import app.honmani.reader.sharedui.resources.book_learned_since
import app.honmani.reader.sharedui.resources.book_new_words
import app.honmani.reader.sharedui.resources.book_new_words_choose
import app.honmani.reader.sharedui.resources.book_new_words_gain
import app.honmani.reader.sharedui.resources.book_new_words_unknown
import app.honmani.reader.sharedui.resources.book_nothing_counted
import app.honmani.reader.sharedui.resources.book_of_characters
import app.honmani.reader.sharedui.resources.book_on_days
import app.honmani.reader.sharedui.resources.book_open_again
import app.honmani.reader.sharedui.resources.book_per_hour
import app.honmani.reader.sharedui.resources.book_read_so_far
import app.honmani.reader.sharedui.resources.book_select_multiple
import app.honmani.reader.sharedui.resources.book_start_reading
import app.honmani.reader.sharedui.resources.book_time_left
import app.honmani.reader.sharedui.resources.book_time_whole
import app.honmani.reader.sharedui.resources.folder_create
import app.honmani.reader.sharedui.resources.folder_new_title
import app.honmani.reader.sharedui.resources.ic_audiobook
import app.honmani.reader.sharedui.resources.ic_download
import app.honmani.reader.sharedui.resources.ic_folder
import app.honmani.reader.sharedui.resources.ic_hidden
import app.honmani.reader.sharedui.resources.ic_select_all
import app.honmani.reader.sharedui.resources.ic_visible
import app.honmani.reader.sharedui.resources.library_continue_reading
import app.honmani.reader.sharedui.resources.library_progress
import app.honmani.reader.sharedui.resources.lookup_open_dictionaries
import app.honmani.reader.sharedui.resources.no_value_description
import app.honmani.reader.sharedui.resources.stats_book_time
import app.honmani.reader.sharedui.resources.stats_lookups
import app.honmani.reader.sharedui.resources.stats_speed
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.PullDownSheet
import app.honmani.reader.ui.difficultyBand
import app.honmani.reader.ui.known.KnownWordsSheet
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.progress.ProgressViewModel
import app.honmani.reader.ui.reader.BookPlace
import app.honmani.reader.ui.stats.BookStatistics
import app.honmani.reader.ui.stats.NO_VALUE
import app.honmani.reader.ui.stats.StatisticsViewModel
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.stats.tileDescription
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Everything about one book, from a long press on its cover: the cover and progress, a button
 * into the book, its statistics, then what can be done with it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BookSheet(
    book: LibraryBook,
    onDismiss: () -> Unit,
    onOpen: () -> Unit,
    onMarkFinished: () -> Unit,
    onResetProgress: () -> Unit,
    onSetHidden: (Boolean) -> Unit,
    onRemove: () -> Unit,
    /** Saves a copy of the book's file on the phone (an OPDS download, say). */
    onSaveCopy: () -> Unit = {},
    /** Whether the book has an audiobook to export; the button shows only then. */
    canExportAudiobook: Boolean = false,
    /** Saves the audiobook's audio and subtitles into a folder the reader picks. */
    onExportAudiobook: () -> Unit = {},
    folders: List<LibraryFolder> = emptyList(),
    onMoveToFolder: (Long?) -> Unit = {},
    /** Makes a folder with this name and moves the book in; the second argument gets what came of the name. */
    onCreateFolder: (String, (FolderResult) -> Unit) -> Unit = { _, _ -> },
    /** Opens Settings → Dictionaries, when the difficulty needs one. */
    onOpenDictionaries: () -> Unit = {},
    /** Closes the sheet and enters multi-select mode with this book selected. */
    onSelect: (() -> Unit)? = null,
    viewModel: StatisticsViewModel = viewModel(factory = StatisticsViewModel.factory(LocalHonmaniContainer.current)),
    progress: ProgressViewModel = viewModel(factory = ProgressViewModel.factory(LocalHonmaniContainer.current)),
) {
    val flow = remember(book.id) { viewModel.book(book.id) }
    val stats by flow.collectAsStateWithLifecycle(null)
    val progressState by progress.uiState.collectAsStateWithLifecycle()
    val skill = progressState?.skill?.current
    var showUnknown by rememberSaveable(book.id) { mutableStateOf(false) }
    var pickingFolder by rememberSaveable(book.id) { mutableStateOf(false) }
    var namingFolder by rememberSaveable(book.id) { mutableStateOf(false) }
    // Pulling the sheet down and its scroll without a bounce: see PullDownSheet.
    PullDownSheet(
        onDismiss = onDismiss,
        // The handle is drawn inside the header, so the cover's colour reaches the sheet's top.
        dragHandle = null,
    ) {
        Box {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState(), overscrollEffect = null)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Header(book, stats?.let { timeToRead(it, book) }, onSelect)
                Button(
                    onClick = onOpen,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .heightIn(min = 52.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null)
                    Text(
                        text = stringResource(
                            when (book.status) {
                                ReadingStatus.NOT_STARTED -> Res.string.book_start_reading
                                ReadingStatus.READING -> Res.string.library_continue_reading
                                ReadingStatus.FINISHED -> Res.string.book_open_again
                            },
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
                // Before the reader's vocabulary is estimated, a graded book's list assumes a beginner's (to prepare it).
                val coverage = stats?.coverage
                val hasNewWords = if (coverage != null) coverage.newWords > 0 else (stats?.difficulty?.score ?: 0) > 0
                stats?.let {
                    DifficultyCard(
                        stats = it,
                        book = book,
                        skill = skill,
                        onLearn = if (hasNewWords && book.contentHash.isNotEmpty()) ({ showUnknown = true }) else null,
                        onOpenDictionaries = onOpenDictionaries,
                    )
                }
                stats?.let { Statistics(it) }
                FolderAndCopy(
                    folder = folders.firstOrNull { it.id == book.folderId }?.name,
                    onFolder = { pickingFolder = true },
                    onSaveCopy = onSaveCopy,
                    onExportAudiobook = if (canExportAudiobook) onExportAudiobook else null,
                )
                Actions(
                    book = book,
                    onMarkFinished = onMarkFinished,
                    onResetProgress = onResetProgress,
                    onSetHidden = onSetHidden,
                    onRemove = onRemove,
                )
            }
        }
    }
    if (pickingFolder) {
        FolderPickerDialog(
            folders = folders,
            chosen = book.folderId,
            onPick = {
                pickingFolder = false
                onMoveToFolder(it)
            },
            onNew = {
                pickingFolder = false
                namingFolder = true
            },
            onDismiss = { pickingFolder = false },
        )
    }
    if (namingFolder) {
        FolderNameDialog(
            title = stringResource(Res.string.folder_new_title),
            initial = "",
            confirm = stringResource(Res.string.folder_create),
            onSave = { name, done -> onCreateFolder(name, done) },
            onDismiss = { namingFolder = false },
        )
    }
    // After the book's sheet, so it opens above it.
    if (showUnknown) UnknownWordsSheet(book.contentHash, viewModel, onDismiss = { showUnknown = false })
}

/**
 * Reading time left (or for the whole book), as text: at the speed this book is read once that is known
 * well enough, else at the reader's recent speed; null without one.
 */
@Composable
private fun timeToRead(stats: BookStatistics, book: LibraryBook): String? {
    val speed = stats.readerSpeed ?: return null
    val characters = stats.difficulty?.characters?.takeIf { it > 0 } ?: return null
    val reading = book.status == ReadingStatus.READING
    if (!reading && book.status != ReadingStatus.NOT_STARTED) return null
    val share = if (reading) (1f - book.progress).coerceIn(0f, 1f) else 1f
    return stringResource(
        if (reading) Res.string.book_time_left else Res.string.book_time_whole,
        // At least a minute: "About under a minute left" reads badly.
        duration((characters * share * 3_600 / speed).toLong().coerceAtLeast(60)),
    )
}

/**
 * The cover, large, on a soft wash of its own colour, beside the title, author, status and
 * progress.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Header(book: LibraryBook, timeToRead: String?, onSelect: (() -> Unit)?) {
    val eInk = LocalEInk.current
    val tint by produceState<Color?>(null, book.cover, eInk) {
        value = if (eInk) null else CoverCache.averageColor(book.cover)
    }
    // Without a cover, the placeholder's binding; with one, nothing until it is loaded.
    val wash = tint ?: if (!eInk && book.cover == null) CoverTitle.binding(book.title) else Color.Transparent
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (eInk) Modifier
                else Modifier.background(Brush.verticalGradient(listOf(wash.copy(alpha = 0.32f), Color.Transparent))),
            ),
    ) {
        Box(Modifier.fillMaxWidth()) {
            BottomSheetDefaults.DragHandle(Modifier.align(Alignment.Center))
            if (onSelect != null) {
                Box(Modifier.align(Alignment.CenterEnd).padding(end = 12.dp)) {
                    ActionTooltip(stringResource(Res.string.book_select_multiple)) {
                        IconButton(onClick = onSelect) {
                            Icon(painterResource(Res.drawable.ic_select_all), contentDescription = stringResource(Res.string.book_select_multiple))
                        }
                    }
                }
            }
        }
        HeaderRow(book, timeToRead)
    }
}

@Composable
private fun HeaderRow(book: LibraryBook, timeToRead: String?) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 24.dp, bottom = 4.dp),
    ) {
        val eInk = LocalEInk.current
        Box(
            modifier = Modifier
                .width(112.dp)
                .then(if (eInk) Modifier else Modifier.shadow(10.dp, RoundedCornerShape(10.dp))),
        ) {
            Cover(book)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 4.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = book.title,
                style = MaterialTheme.typography.titleLarge.ja(),
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
            book.author?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium.ja(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(book)
            if (book.status != ReadingStatus.NOT_STARTED) {
                val progress = if (book.status == ReadingStatus.FINISHED) 1f else book.progress
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ProgressBar(progress = { progress }, modifier = Modifier.weight(1f))
                    Text(
                        text = stringResource(Res.string.library_progress, BookPlace.percent(progress)),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            timeToRead?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (book.hidden) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_hidden),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(Res.string.book_hidden),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusPill(book: LibraryBook) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 8.dp, end = 12.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Icon(painter = statusIcon(book.status), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(stringResource(statusLabel(book.status)), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * How hard the book is: the score, how it fits the reader's skill, its band with about which
 * JLPT level that is, and how much of its words the reader knows. A tap shows the measures behind the score. Without a grade: that it is being worked out, or what is missing.
 */
@Composable
private fun DifficultyCard(
    stats: BookStatistics,
    book: LibraryBook,
    skill: Int?,
    onLearn: (() -> Unit)?,
    onOpenDictionaries: () -> Unit,
) {
    val difficulty = stats.difficulty
    if (difficulty == null) {
        val hint = when (stats.grading) {
            GradingState.GRADING -> Res.string.book_difficulty_grading
            GradingState.NO_DICTIONARIES -> Res.string.book_difficulty_no_dictionaries
            GradingState.IDLE -> return
        }
        Text(
            text = stringResource(hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        if (stats.grading == GradingState.NO_DICTIONARIES) {
            TextButton(onClick = onOpenDictionaries, modifier = Modifier.padding(start = 12.dp)) {
                Text(stringResource(Res.string.lookup_open_dictionaries))
            }
        }
        return
    }
    var expanded by rememberSaveable(book.id) { mutableStateOf(false) }
    Surface(
        onClick = { expanded = !expanded },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    itemVerticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = stringResource(Res.string.book_difficulty, difficulty.score),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    skill?.let { FitLabel(BookFit.of(difficulty.score, it)) }
                }
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = stringResource(if (expanded) Res.string.action_hide_details else Res.string.action_show_details),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Text(
                text = difficultyBand(difficulty.score),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            stats.coverage?.let { coverage ->
                // Rounded down: 99.6% isn't all of them.
                val percent = (coverage.known * 100).toInt()
                Text(
                    text = stringResource(Res.string.book_known_words, percent),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ProgressBar(progress = { coverage.known.toFloat() }, modifier = Modifier.fillMaxWidth())
                if (percent < TOLD_LITTLE_PERCENT) TellKnownWords()
            }
            stats.coverage?.road?.let { BookRoadChart(it, stats.progress) }
            onLearn?.let { NewWordsRow(stats.coverage, it) }
            if (expanded) {
                Text(
                    text = stringResource(
                        Res.string.book_difficulty_detail,
                        (difficulty.rareShare * 100).roundToInt(),
                        (difficulty.kanjiShare * 100).roundToInt(),
                        difficulty.sentenceLength.roundToInt(),
                        number(difficulty.distinctWords.toLong()),
                        number(difficulty.words.toLong()),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** How a book of some difficulty fits a reader of some skill. */
enum class BookFit {
    EASY,
    FITS,
    CHALLENGE,
    HARD,
    ;

    companion object {
        /** "Fits" is the range of "Books that fit you" in Progress: a little easier to a little harder. */
        fun of(score: Int, skill: Int): BookFit = when (score - skill) {
            in Int.MIN_VALUE..-6 -> EASY
            in -5..8 -> FITS
            in 9..15 -> CHALLENGE
            else -> HARD
        }
    }
}

@Composable
private fun FitLabel(fit: BookFit) {
    val eInk = LocalEInk.current
    val fits = fit == BookFit.FITS
    Surface(
        shape = RoundedCornerShape(50),
        color = if (fits) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (fits) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (eInk && !fits) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
    ) {
        Text(
            text = stringResource(
                when (fit) {
                    BookFit.EASY -> Res.string.book_fit_easy
                    BookFit.FITS -> Res.string.book_fit_fits
                    BookFit.CHALLENGE -> Res.string.book_fit_challenge
                    BookFit.HARD -> Res.string.book_fit_hard
                },
            ),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Four numbers in two rows, then when the book was read. */
@Composable
private fun Statistics(stats: BookStatistics) {
    val reading = stats.reading
    Column(
        modifier = Modifier.padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (reading.seconds == 0L && stats.lookups == 0) {
            Text(
                text = stringResource(Res.string.book_nothing_counted),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            Fact(
                label = stringResource(Res.string.stats_book_time),
                value = duration(reading.seconds),
                detail = pluralStringResource(Res.plurals.book_on_days, reading.daysRead, reading.daysRead),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            Fact(
                label = stringResource(Res.string.book_read_so_far),
                value = number(stats.position),
                // Characters read: the book's length when known, else the unit alone.
                // The reader counts them when the book is first opened; until then as its difficulty was measured.
                detail = (stats.bookCharacters ?: stats.difficulty?.characters?.takeIf { it > 0 })?.let { stringResource(Res.string.book_of_characters, number(it)) }
                    ?: pluralStringResource(Res.plurals.book_characters_unit, stats.position.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
            Fact(
                label = stringResource(Res.string.stats_speed),
                value = reading.charactersPerHour?.let { number(it) } ?: NO_VALUE,
                detail = reading.charactersPerHour?.let { stringResource(Res.string.book_per_hour) },
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            Fact(
                label = stringResource(Res.string.stats_lookups),
                value = number(stats.lookups.toLong()),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
        val dateFormat = remember { mediumDateFormat() }
        val dayClock = LocalHonmaniContainer.current.dayClock
        val dates = listOfNotNull(
            reading.firstDay?.let { stringResource(Res.string.book_first_read, it.format(dateFormat)) },
            stats.finishedAt?.let {
                val day = dayClock.date(it)
                stringResource(Res.string.book_finished_on, day.format(dateFormat))
            },
        )
        if (dates.isNotEmpty()) {
            Text(
                text = dates.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        // Then and now: a reason to open an old book again.
        stats.coverage?.learnedSince?.takeIf { it > 0 }?.let {
            Text(
                text = pluralStringResource(Res.plurals.book_learned_since, it, it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier = Modifier, detail: String? = null) {
    val description = tileDescription(label, value, detail, stringResource(Res.string.no_value_description))
    Surface(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(
                    minFontSize = 10.sp,
                    maxFontSize = MaterialTheme.typography.titleLarge.fontSize,
                ),
            )
            if (detail != null) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** What to learn first: the count of the book's new words, opening the list to choose from. */
@Composable
private fun NewWordsRow(coverage: BookCoverage?, onClick: () -> Unit) {
    val count = coverage?.newWords
    // What the first list is worth: "Known words 25% → 44%", if it is worth a percent.
    val gain = coverage?.withTop?.let { (coverage.known * 100).toInt() to (it * 100).toInt() }?.takeIf { (now, then) -> then > now }
    val eInk = LocalEInk.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = if (eInk) BorderStroke(1.dp, MaterialTheme.colorScheme.outline) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (count != null) {
                        pluralStringResource(Res.plurals.book_new_words, count, number(count.toLong()))
                    } else {
                        stringResource(Res.string.book_new_words_unknown)
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    if (gain != null) {
                        stringResource(Res.string.book_new_words_gain, BookCoverage.TOP, gain.first, gain.second)
                    } else {
                        stringResource(Res.string.book_new_words_choose)
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

/** Two equal pills: the book's folder (opening the picker) and "Save a copy"; below them "Export audiobook" if there is one. Long names are cut. */
@Composable
private fun FolderAndCopy(folder: String?, onFolder: () -> Unit, onSaveCopy: () -> Unit, onExportAudiobook: (() -> Unit)?) {
    val stacked = LocalDensity.current.fontScale >= 1.25f
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp),
    ) {
        if (stacked) {
            PillButton(Res.drawable.ic_folder, folder ?: stringResource(Res.string.book_folder_add), onFolder, Modifier.fillMaxWidth())
            PillButton(Res.drawable.ic_download, stringResource(Res.string.action_save_copy), onSaveCopy, Modifier.fillMaxWidth())
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                PillButton(Res.drawable.ic_folder, folder ?: stringResource(Res.string.book_folder_add), onFolder, Modifier.weight(1f))
                PillButton(Res.drawable.ic_download, stringResource(Res.string.action_save_copy), onSaveCopy, Modifier.weight(1f))
            }
        }
        if (onExportAudiobook != null) {
            PillButton(Res.drawable.ic_audiobook, stringResource(Res.string.audiobook_export), onExportAudiobook, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PillButton(icon: DrawableResource, label: String, onClick: () -> Unit, modifier: Modifier) {
    FilledTonalButton(onClick = onClick, modifier = modifier, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
        Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
        Text(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp).weight(1f, fill = false),
        )
    }
}

/** The book's actions as a row of tiles (two rows with large text), removing last and in the error colour. */
@Composable
private fun Actions(
    book: LibraryBook,
    onMarkFinished: () -> Unit,
    onResetProgress: () -> Unit,
    onSetHidden: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    val tiles = buildList<@Composable (Modifier) -> Unit> {
        if (book.status != ReadingStatus.FINISHED) {
            add { ActionTile(rememberVectorPainter(Icons.Filled.CheckCircle), stringResource(Res.string.action_mark_finished), onMarkFinished, it) }
        }
        if (book.status != ReadingStatus.NOT_STARTED) {
            add { ActionTile(rememberVectorPainter(Icons.Filled.Refresh), stringResource(Res.string.action_reset_progress), onResetProgress, it) }
        }
        add {
            ActionTile(
                icon = painterResource(if (book.hidden) Res.drawable.ic_visible else Res.drawable.ic_hidden),
                label = stringResource(if (book.hidden) Res.string.action_unhide_book else Res.string.action_hide_book),
                onClick = { onSetHidden(!book.hidden) },
                modifier = it,
            )
        }
        add {
            ActionTile(
                icon = rememberVectorPainter(Icons.Filled.Delete),
                label = stringResource(Res.string.action_remove),
                onClick = onRemove,
                modifier = it,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
    // Wrap to two per row whenever four tiles don't each get enough horizontal room.
    val minTileWidth = 84.dp * LocalDensity.current.fontScale
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        val perRow = if (tiles.size > 2 && maxWidth / tiles.size < minTileWidth) 2 else tiles.size
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tiles.chunked(perRow).forEach { row ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(IntrinsicSize.Min),
                ) {
                    row.forEach { it(Modifier.weight(1f).fillMaxHeight()) }
                    // A short last row keeps its tiles the width of the others.
                    repeat(perRow - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun ActionTile(
    icon: Painter,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 14.dp),
        ) {
            Icon(painter = icon, contentDescription = null, tint = color)
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Below this share of known words the reader has most likely told Honmani nothing yet. */
private const val TOLD_LITTLE_PERCENT = 20

/** "0% known" is wrong for nearly everybody who starts: the way to put it right. */
@Composable
internal fun TellKnownWords() {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) KnownWordsSheet(onDismiss = { open = false }, onOpenDictionaries = null)
    TextButton(onClick = { open = true }) { Text(stringResource(Res.string.book_known_words_tell)) }
}
