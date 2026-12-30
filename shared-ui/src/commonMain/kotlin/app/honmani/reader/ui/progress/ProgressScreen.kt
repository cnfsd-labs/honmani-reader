package app.honmani.reader.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.review.ReviewSummary
import app.honmani.reader.data.stats.LevelTitles
import app.honmani.reader.data.stats.Milestone
import app.honmani.reader.data.stats.MilestoneKind
import app.honmani.reader.data.stats.Progression
import app.honmani.reader.data.stats.SealText
import app.honmani.reader.data.stats.StatsPeriod
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.localizedDateFormat
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_close
import app.honmani.reader.sharedui.resources.library_progress
import app.honmani.reader.sharedui.resources.milestone_anki
import app.honmani.reader.sharedui.resources.milestone_books
import app.honmani.reader.sharedui.resources.milestone_characters
import app.honmani.reader.sharedui.resources.milestone_days
import app.honmani.reader.sharedui.resources.milestone_hours
import app.honmani.reader.sharedui.resources.milestone_speed
import app.honmani.reader.sharedui.resources.milestone_words
import app.honmani.reader.sharedui.resources.progress_calendar
import app.honmani.reader.sharedui.resources.progress_calendar_day
import app.honmani.reader.sharedui.resources.progress_calendar_legend
import app.honmani.reader.sharedui.resources.progress_calendar_less
import app.honmani.reader.sharedui.resources.progress_calendar_minutes
import app.honmani.reader.sharedui.resources.progress_calendar_more
import app.honmani.reader.sharedui.resources.progress_calendar_newer
import app.honmani.reader.sharedui.resources.progress_calendar_older
import app.honmani.reader.sharedui.resources.progress_calendar_range
import app.honmani.reader.sharedui.resources.progress_calendar_summary
import app.honmani.reader.sharedui.resources.progress_empty
import app.honmani.reader.sharedui.resources.progress_first_card
import app.honmani.reader.sharedui.resources.progress_kind_anki
import app.honmani.reader.sharedui.resources.progress_kind_books
import app.honmani.reader.sharedui.resources.progress_kind_characters
import app.honmani.reader.sharedui.resources.progress_kind_days
import app.honmani.reader.sharedui.resources.progress_kind_hours
import app.honmani.reader.sharedui.resources.progress_kind_speed
import app.honmani.reader.sharedui.resources.progress_kind_words
import app.honmani.reader.sharedui.resources.progress_level_how
import app.honmani.reader.sharedui.resources.progress_level_next_title
import app.honmani.reader.sharedui.resources.progress_level_pace_note
import app.honmani.reader.sharedui.resources.progress_level_title
import app.honmani.reader.sharedui.resources.progress_milestones
import app.honmani.reader.sharedui.resources.progress_milestones_how
import app.honmani.reader.sharedui.resources.progress_next
import app.honmani.reader.sharedui.resources.progress_of_goal
import app.honmani.reader.sharedui.resources.progress_of_goal_best
import app.honmani.reader.sharedui.resources.progress_overview
import app.honmani.reader.sharedui.resources.progress_pace
import app.honmani.reader.sharedui.resources.progress_pace_minutes
import app.honmani.reader.sharedui.resources.progress_reached_on
import app.honmani.reader.sharedui.resources.progress_retention
import app.honmani.reader.sharedui.resources.progress_retention_none
import app.honmani.reader.sharedui.resources.progress_retention_value
import app.honmani.reader.sharedui.resources.progress_reviews
import app.honmani.reader.sharedui.resources.progress_reviews_done
import app.honmani.reader.sharedui.resources.progress_reviews_due
import app.honmani.reader.sharedui.resources.progress_reviews_new
import app.honmani.reader.sharedui.resources.progress_reviews_today
import app.honmani.reader.sharedui.resources.progress_reviews_tomorrow
import app.honmani.reader.sharedui.resources.progress_to_next
import app.honmani.reader.sharedui.resources.progress_words_in_review
import app.honmani.reader.sharedui.resources.stats_title
import app.honmani.reader.sharedui.resources.summary_entry_text
import app.honmani.reader.sharedui.resources.summary_entry_title
import app.honmani.reader.ui.InfoButton
import app.honmani.reader.ui.InfoDialog
import app.honmani.reader.ui.PageTabRow
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.nextPageInCycle
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReadNextButton
import app.honmani.reader.ui.stats.StatisticsContent
import app.honmani.reader.ui.stats.StatisticsViewModel
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionScrollToPage
import app.honmani.reader.ui.theme.motionSpatial
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** Sections of the Progress tab. */
private enum class ProgressSection(val label: StringResource) {
    OVERVIEW(Res.string.progress_overview),
    MILESTONES(Res.string.progress_milestones),
    STATISTICS(Res.string.stats_title),
}

/** The Progress tab: level, goal and skill; the milestones; and the reading statistics. Swipe between them. */
@Composable
fun ProgressTab(
    bottomBar: @Composable () -> Unit,
    onOpenBook: (Long) -> Unit = {},
    pageCycle: Int = 0,
    /** What to read when nothing was read (today), and going there. */
    readNext: ReadNext? = null,
    onReadNext: (ReadNext) -> Unit = {},
    /** Opens a book at a place in it. */
    onOpenPlace: (bookId: Long, position: Long) -> Unit = { id, _ -> onOpenBook(id) },
    /** Starts the review. */
    onReview: () -> Unit = {},
) {
    val pager = rememberPagerState { ProgressSection.entries.size }
    val scope = rememberCoroutineScope()
    val statistics: StatisticsViewModel = viewModel(factory = StatisticsViewModel.factory(LocalHonmaniContainer.current))
    // A tap on the Progress tab while it is open: on to the next section, the first after the last.
    val motion = LocalMotionEnabled.current
    val firstPageCycle = remember { pageCycle }
    LaunchedEffect(pageCycle) {
        if (pageCycle != firstPageCycle) pager.motionScrollToPage(nextPageInCycle(pager.currentPage, ProgressSection.entries.size), motion)
    }
    // Back from Milestones or Statistics goes to the overview first, then on to the Library.
    PlatformBackHandler(enabled = pager.currentPage != 0) { scope.launch { pager.motionScrollToPage(0, motion) } }
    Scaffold(
        topBar = {
            PageTabRow(
                labels = ProgressSection.entries.map { stringResource(it.label) },
                selected = pager.currentPage,
                onSelect = { scope.launch { pager.motionScrollToPage(it, motion) } },
            )
        },
        bottomBar = bottomBar,
    ) { padding ->
        HorizontalPager(
            state = pager,
            flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = motionSpatial()),
            modifier = Modifier
                .padding(padding)
                .fillMaxSize(),
        ) { page ->
            when (ProgressSection.entries[page]) {
                ProgressSection.OVERVIEW -> ProgressContent(onOpenBook = onOpenBook, readNext = readNext, onReadNext = onReadNext, onOpenPlace = onOpenPlace, onReview = onReview, onShowStatistics = {
                    // The card tells of the last 7 days.
                    statistics.setPeriod(StatsPeriod.WEEK)
                    scope.launch { pager.motionScrollToPage(ProgressSection.STATISTICS.ordinal, motion) }
                })
                ProgressSection.MILESTONES -> MilestonesContent()
                ProgressSection.STATISTICS -> StatisticsContent(readNext = readNext, onOpenBook = onOpenBook, onReadNext = onReadNext, calendar = { CalendarAndRecords() }, viewModel = statistics)
            }
        }
    }
}

/** The reading level, the daily goal, the skill and the reviews. */
@Composable
private fun ProgressContent(
    modifier: Modifier = Modifier,
    onOpenBook: (Long) -> Unit = {},
    readNext: ReadNext? = null,
    onReadNext: (ReadNext) -> Unit = {},
    onOpenPlace: (Long, Long) -> Unit = { _, _ -> },
    onReview: () -> Unit = {},
    onShowStatistics: () -> Unit = {},
    viewModel: ProgressViewModel = viewModel(factory = ProgressViewModel.factory(LocalHonmaniContainer.current)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val current = state ?: return
    val shown by rememberUpdatedState(current)
    val next by rememberUpdatedState(readNext)
    val toNext by rememberUpdatedState(onReadNext)
    val toBook by rememberUpdatedState(onOpenBook)
    val toPlace by rememberUpdatedState(onOpenPlace)
    // Moved, not made anew, when a turned phone or a resized window changes the columns: what is open in them stays open.
    val levelCard = remember { movableContentOf { LevelCard(shown, next) { toNext(it) } } }
    val goalCard = remember { movableContentOf { GoalCard(shown.goal) } }
    val skillSection = remember { movableContentOf { SkillSection(shown) { toBook(it) } } }
    val kanjiMap = remember { movableContentOf { KanjiMapEntry() } }
    val highlightCard = remember { movableContentOf { HighlightCard { book, position -> toPlace(book, position) } } }
    val nowReadable = remember { movableContentOf { NowReadableCard { book, position -> toPlace(book, position) } } }
    val summary = remember { movableContentOf { SummaryEntry() } }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val page = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)
        val cards = Arrangement.spacedBy(12.dp)
        if (maxWidth < TWO_COLUMNS) {
            Column(verticalArrangement = cards, modifier = page) {
                levelCard()
                goalCard()
                if (current.anyReading && current.recap.any) RecapCard(current.recap, onShowStatistics)
                if (current.reviews.any) ReviewCard(current.reviews, onReview)
                if (current.skillKnown) skillSection()
                kanjiMap()
                highlightCard()
                nowReadable()
                if (current.anyReading) summary()
            }
        } else {
            // A window or a tablet on its side: how far the reader is on the left, what the reading brought on the right.
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = page) {
                Column(verticalArrangement = cards, modifier = Modifier.weight(1f)) {
                    levelCard()
                    goalCard()
                    if (current.anyReading && current.recap.any) RecapCard(current.recap, onShowStatistics)
                    if (current.reviews.any) ReviewCard(current.reviews, onReview)
                    // Here, not beside its fellow from the books: the columns end at about the same height.
                    nowReadable()
                }
                Column(verticalArrangement = cards, modifier = Modifier.weight(1f)) {
                    if (current.skillKnown) skillSection()
                    kanjiMap()
                    highlightCard()
                    if (current.anyReading) summary()
                }
            }
        }
    }
}

/** Opens the reading summary of a month or year; only on a tap, never by itself. */
@Composable
private fun SummaryEntry() {
    var open by rememberSaveable { mutableStateOf(false) }
    if (open) SummaryDialog(onDismiss = { open = false })
    Card(
        onClick = { open = true },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(20.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(stringResource(Res.string.summary_entry_title), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(Res.string.summary_entry_text),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The next milestones, and all of them as a stamp book. */
@Composable
private fun MilestonesContent(
    modifier: Modifier = Modifier,
    viewModel: ProgressViewModel = viewModel(factory = ProgressViewModel.factory(LocalHonmaniContainer.current)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val current = state ?: return
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        var shown by rememberSaveable { mutableStateOf<String?>(null) }
        current.milestones.firstOrNull { it.id == shown }?.let { StampDialog(it, onDismiss = { shown = null }) }
        var explaining by rememberSaveable { mutableStateOf(false) }
        if (explaining) {
            InfoDialog(stringResource(Res.string.progress_milestones), stringResource(Res.string.progress_milestones_how), onDismiss = { explaining = false })
        }
        current.next.firstOrNull()?.let { NextMilestone(it, onClick = { shown = it.id }, onExplain = { explaining = true }) }
        AllMilestones(current.milestones, onShow = { shown = it.id }, recentSince = current.today.minusDays(RECENT_DAYS))
    }
}

/** For the statistics of all time: the days read over the last year, and the best ones ever. */
@Composable
private fun CalendarAndRecords(viewModel: ProgressViewModel = viewModel(factory = ProgressViewModel.factory(LocalHonmaniContainer.current))) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val current = state ?: return
    ReadingCalendar(current.calendar, current.today)
    RecordsCard(current.records)
}

/** "Level 14" and its title beside a ring that fills towards the next level, with the reading days of the week below. */
@Composable
private fun LevelCard(state: ProgressUiState, readNext: ReadNext?, onReadNext: (ReadNext) -> Unit) {
    val level = state.level
    var explaining by rememberSaveable { mutableStateOf(false) }
    if (explaining) {
        val nextStart = LevelTitles.nextStart(level.level)
        val how = stringResource(Res.string.progress_level_how)
        InfoDialog(
            stringResource(Res.string.progress_level_title),
            listOfNotNull(
                how,
                nextStart?.let { stringResource(Res.string.progress_level_next_title, stringResource(LevelTitles.titleFor(it)), it) },
                stringResource(Res.string.progress_level_pace_note).takeIf { state.paceDays != null },
            ).joinToString(" "),
            onDismiss = { explaining = false },
        )
    }
    val onHero = MaterialTheme.colorScheme.onPrimaryContainer
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = onHero,
        ),
    ) {
        Box {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp),
            ) {
                LevelRing(level)
                Text(
                    stringResource(LevelTitles.titleFor(level.level)),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = onHero,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 10.dp),
                )
                Text(characters(level.characters), style = MaterialTheme.typography.titleMedium, color = onHero)
                val eInk = LocalEInk.current
                Text(
                    stringResource(Res.string.progress_to_next, number(level.nextLevelAt - level.characters), level.level + 1),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (eInk) onHero else onHero.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                )
                if (!state.anyReading) {
                    Text(
                        stringResource(Res.string.progress_empty),
                        style = MaterialTheme.typography.bodyMedium.copy(lineBreak = LineBreak.Heading),
                        color = onHero,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 10.dp, bottom = 6.dp),
                    )
                    readNext?.let { ReadNextButton(it, onReadNext) }
                }
                state.paceDays?.let { days ->
                    val minutes = state.paceMinutes
                    Text(
                        if (minutes != null) {
                            pluralStringResource(Res.plurals.progress_pace_minutes, minutes, minutes)
                        } else {
                            pluralStringResource(Res.plurals.progress_pace, days, days)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (eInk) onHero else onHero.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center,
                    )
                }
            }
            Box(Modifier.align(Alignment.TopEnd)) { InfoButton(stringResource(Res.string.progress_level_title), onClick = { explaining = true }) }
        }
    }
}

/** The review in one card: cards that wait today, or those answered once none do, how many were remembered over the last 30 days, and the words in review. */
@Composable
fun ReviewCard(reviews: ReviewSummary, onReview: () -> Unit) {
    var details by rememberSaveable { mutableStateOf(false) }
    if (details) {
        ReviewDetails(
            reviews,
            onReview = {
                details = false
                onReview()
            },
            onDismiss = { details = false },
        )
    }
    Card(onClick = { details = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.progress_reviews),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val tomorrow = reviews.forecast.getOrElse(1) { 0 }
            val figures = listOfNotNull(
                when {
                    reviews.due > 0 -> number(reviews.due.toLong()) to stringResource(Res.string.progress_reviews_due)
                    // Done for today: what comes next, with today's reviews in the line below.
                    tomorrow > 0 -> number(tomorrow.toLong()) to stringResource(Res.string.progress_reviews_tomorrow)
                    else -> number(reviews.today.toLong()) to stringResource(Res.string.progress_reviews_today)
                },
                reviews.retention?.let {
                    stringResource(Res.string.progress_retention_value, Math.round(it * 100).toInt()) to stringResource(Res.string.progress_retention)
                },
                number(reviews.inReview.toLong()) to stringResource(Res.string.progress_words_in_review),
            )
            // Below each other when large letters would break the words.
            if (LocalDensity.current.fontScale > 1.4f) {
                for ((value, label) in figures) ReviewFigure(value, label, Modifier)
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    for ((value, label) in figures) ReviewFigure(value, label, Modifier.weight(1f))
                }
            }
            val note = when {
                reviews.today > 0 -> listOfNotNull(
                    if (reviews.due > 0 || tomorrow > 0) stringResource(Res.string.progress_reviews_done, reviews.today) else null,
                    pluralStringResource(Res.plurals.progress_reviews_new, reviews.newToday, reviews.newToday),
                    duration(reviews.todayMillis / 1000),
                ).joinToString(" · ")
                reviews.retention == null -> stringResource(Res.string.progress_retention_none)
                else -> null
            }
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ReviewFigure(value: String, label: String, modifier: Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The closest goal: the empty place for its stamp, and how far along it is. */
@Composable
private fun NextMilestone(milestone: Milestone, onClick: () -> Unit, onExplain: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer), modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(start = 20.dp, top = 20.dp, bottom = 20.dp, end = 8.dp)) {
            MilestoneStamp(milestone, fresh = false, modifier = Modifier.size(84.dp).clearAndSetSemantics {})
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(Res.string.progress_next),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(milestoneTitle(milestone), style = MaterialTheme.typography.titleMedium)
                Text(howFar(milestone), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            InfoButton(stringResource(Res.string.progress_milestones), onClick = onExplain)
        }
    }
}

/** "42 of 50"; for the speed the best two weeks count, not the current ones. */
@Composable
private fun howFar(milestone: Milestone): String = stringResource(
    if (milestone.kind == MilestoneKind.SPEED) Res.string.progress_of_goal_best else Res.string.progress_of_goal,
    number(milestone.current),
    number(milestone.goal),
)

/** One stamp, large: what it says, how that is read, and when it was reached or how far it is. A reached one is stamped again. */
@Composable
private fun StampDialog(milestone: Milestone, onDismiss: () -> Unit) {
    val text = SealText.of(milestone.kind, milestone.goal)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_close)) } },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                MilestoneStamp(milestone, fresh = true, modifier = Modifier.padding(16.dp).size(148.dp).clearAndSetSemantics {})
                Text(
                    text,
                    style = MaterialTheme.typography.headlineMedium.ja(),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 8.dp),
                )
                SealText.reading(text)?.let { Text(it, style = MaterialTheme.typography.titleMedium.ja(), textAlign = TextAlign.Center) }
                Text(
                    milestoneTitle(milestone),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 16.dp),
                )
                Text(
                    milestone.reachedOn?.let { stringResource(Res.string.progress_reached_on, it.format(mediumDateFormat())) } ?: howFar(milestone),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        },
    )
}

/**
 * Every milestone by kind: reached ones with their date, the others greyed with their goal. Each
 * kind fills its rows evenly (seven goals as four and three), so none sits alone in a row; where every
 * kind fits one row, the tiles of all stand in the same columns.
 */
@Composable
private fun AllMilestones(milestones: List<Milestone>, onShow: (Milestone) -> Unit, recentSince: LocalDate) {
    // Month and year: a full date is cut off on a narrow tile. TalkBack says the day.
    val locale = LocalLocale.current.platformLocale
    val monthFormat = remember(locale) { localizedDateFormat(locale, "MMMyyyy") }
    val dateFormat = remember { mediumDateFormat() }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BoxWithConstraints {
            // As many tiles in a row as fit a goal and a short date, also with large text.
            val minTile = MIN_TILE_WIDTH * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val maxColumns = ((maxWidth - PAGE_PADDING * 2 + TILE_SPACING) / (minTile + TILE_SPACING)).toInt().coerceAtLeast(2)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val kinds = milestones.groupBy { it.kind }
                val most = kinds.values.maxOfOrNull { it.size } ?: 0
                for ((kind, goals) in kinds) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.medium)
                            .padding(horizontal = PAGE_PADDING, vertical = 16.dp),
                    ) {
                        Text(stringResource(kindName(kind)), style = MaterialTheme.typography.titleSmall)
                        val columns = if (most <= maxColumns) most else Progression.columns(goals.size, maxColumns)
                        for (row in goals.chunked(columns)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(TILE_SPACING)) {
                                for (milestone in row) {
                                    MilestoneTile(
                                        milestone,
                                        dateFormat,
                                        monthFormat,
                                        recent = milestone.reachedOn?.let { it >= recentSince } == true,
                                        onClick = { onShow(milestone) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                // The last row's tiles keep the width of the others.
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The stamp or the place for it, the goal in figures and when it was reached or how far it is. */
@Composable
private fun MilestoneTile(milestone: Milestone, dateFormat: DateTimeFormatter, monthFormat: DateTimeFormatter, recent: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val date = milestone.reachedOn?.format(dateFormat)
    val title = milestoneTitle(milestone)
    val description = date?.let { "$title, ${stringResource(Res.string.progress_reached_on, it)}" } ?: title
    val colors = MaterialTheme.colorScheme
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { onClick(); true }
            }
            .padding(vertical = 4.dp),
    ) {
        MilestoneStamp(milestone, fresh = recent, modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp).widthIn(max = 72.dp).fillMaxWidth())
        Text(
            goalLabel(milestone),
            style = MaterialTheme.typography.titleSmall,
            color = if (milestone.reached) colors.onSurface else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp),
        )
        // How far along an open goal is, instead of an empty line.
        Text(
            milestone.reachedOn?.format(monthFormat) ?: stringResource(Res.string.library_progress, (milestone.fraction * 100).toInt().coerceIn(0, 99)),
            style = MaterialTheme.typography.labelSmall,
            color = if (recent) colors.primary else colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Reading days of the last year, a column per week (Monday on top), stronger the longer the day's
 * reading. As many weeks as fit the width are shown (no sideways scrolling: that would block the
 * page swipe); the arrows step to older and newer weeks.
 */
@Composable
private fun ReadingCalendar(calendar: Map<LocalDate, Long>, today: LocalDate) {
    val thisMonday = today.with(DayOfWeek.MONDAY)
    val firstMonday = thisMonday.minusWeeks(CALENDAR_WEEKS - 1L)
    val look = CalendarLook(
        empty = MaterialTheme.colorScheme.surfaceContainerHighest,
        fill = MaterialTheme.colorScheme.primary,
        surface = MaterialTheme.colorScheme.surface,
        outline = MaterialTheme.colorScheme.outlineVariant,
        eInk = LocalEInk.current,
    )
    val days = calendar.count { (day, seconds) -> day >= firstMonday && seconds >= 60 }
    var chosen by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    // How many weeks the newest shown week is from this one.
    var newerBy by rememberSaveable { mutableIntStateOf(0) }
    val locale = LocalLocale.current.platformLocale
    val monthFormat = remember(locale) {
        localizedDateFormat(locale, "MMMyyyy")
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                pluralStringResource(Res.plurals.progress_calendar, days, days),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val weeks = CalendarWindow.weeks((maxWidth - DAY_NAMES).value, MIN_CELL.value, GAP.value, CALENDAR_WEEKS)
                val offset = newerBy.coerceIn(0, CALENDAR_WEEKS - weeks)
                val lastMonday = thisMonday.minusWeeks(offset.toLong())
                val shownFirst = lastMonday.minusWeeks(weeks - 1L)
                val cellDp = (maxWidth - DAY_NAMES - GAP * (weeks - 1)) / weeks
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { newerBy = (offset + weeks).coerceAtMost(CALENDAR_WEEKS - weeks) }, enabled = offset < CALENDAR_WEEKS - weeks) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(Res.string.progress_calendar_older))
                        }
                        Text(
                            stringResource(
                                Res.string.progress_calendar_range,
                                // The month most of the first column is in, as the labels below have it.
                                shownFirst.plusDays(6).format(monthFormat),
                                minOf(lastMonday.plusDays(6), today).format(monthFormat),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { newerBy = (offset - weeks).coerceAtLeast(0) }, enabled = offset > 0) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(Res.string.progress_calendar_newer))
                        }
                    }
                    // The cells say it only by colour: one sentence for the shown weeks instead.
                    val shownLast = minOf(lastMonday.plusDays(6), today)
                    val shownDays = generateSequence(shownFirst) { it.plusDays(1) }.takeWhile { it <= shownLast }.toList()
                    val readDays = shownDays.count { (calendar[it] ?: 0L) >= 60 }
                    val shownMinutes = shownDays.sumOf { calendar[it] ?: 0L } / 60
                    val minutesText = pluralStringResource(Res.plurals.progress_calendar_minutes, shownMinutes.toInt(), shownMinutes)
                    val summary = pluralStringResource(Res.plurals.progress_calendar_summary, shownDays.size, readDays, shownDays.size, minutesText)
                    MonthLabels(shownFirst, weeks, today, cellDp + GAP, Modifier.padding(start = DAY_NAMES))
                    Row {
                        DayNames(cellDp + GAP)
                        val marked = MaterialTheme.colorScheme.onSurface
                        Canvas(
                            modifier = Modifier.weight(1f).height((cellDp + GAP) * 7 - GAP).semantics { contentDescription = summary }
                                .pointerInput(shownFirst, weeks, today, cellDp) {
                                    detectTapGestures { at ->
                                        val step = (cellDp + GAP).toPx()
                                        val day = shownFirst.plusDays((at.x / step).toInt().coerceIn(0, weeks - 1) * 7L + (at.y / step).toInt().coerceIn(0, 6))
                                        chosen = day.takeIf { it <= today && it != chosen }
                                    }
                                },
                        ) {
                            val cell = cellDp.toPx()
                            val step = (cellDp + GAP).toPx()
                            for (week in 0 until weeks) {
                                for (weekday in 0 until 7) {
                                    val day = shownFirst.plusDays(week * 7L + weekday)
                                    if (day > today) continue
                                    val minutes = (calendar[day] ?: 0L) / 60
                                    val origin = Offset(week * step, weekday * step)
                                    drawDay(minutes, origin, cell, look)
                                    if (day == chosen) {
                                        drawRoundRect(marked, topLeft = origin, size = Size(cell, cell), cornerRadius = CornerRadius(2.dp.toPx()), style = Stroke(1.5.dp.toPx()))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            val legend = stringResource(Res.string.progress_calendar_legend)
            val dateFormat = remember { mediumDateFormat() }
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                  chosen?.let { stringResource(Res.string.progress_calendar_day, it.format(dateFormat), duration(calendar[it] ?: 0L)) }.orEmpty(),
                  style = MaterialTheme.typography.bodyMedium,
                  modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
              )
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.clearAndSetSemantics { contentDescription = legend },
              ) {
                Text(stringResource(Res.string.progress_calendar_less), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Canvas(Modifier.size((MIN_CELL + GAP) * LEGEND_MINUTES.size - GAP, MIN_CELL)) {
                    LEGEND_MINUTES.forEachIndexed { i, minutes -> drawDay(minutes, Offset(i * (MIN_CELL + GAP).toPx(), 0f), MIN_CELL.toPx(), look) }
                }
                Text(stringResource(Res.string.progress_calendar_more), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
        }
    }
}

private class CalendarLook(val empty: Color, val fill: Color, val surface: Color, val outline: Color, val eInk: Boolean)

/** One day's square: stronger the longer the reading; on E-ink a square that fills its frame. */
private fun DrawScope.drawDay(minutes: Long, origin: Offset, cell: Float, look: CalendarLook) {
    val corner = CornerRadius(2.dp.toPx())
    val size = Size(cell, cell)
    if (!look.eInk) {
        val color = when {
            minutes < 1 -> look.empty
            minutes < 15 -> look.fill.copy(alpha = 0.35f)
            minutes < 30 -> look.fill.copy(alpha = 0.55f)
            minutes < 60 -> look.fill.copy(alpha = 0.75f)
            else -> look.fill
        }
        drawRoundRect(color, topLeft = origin, size = size, cornerRadius = corner)
        return
    }
    val fraction = when {
        minutes < 1 -> 0f
        minutes < 15 -> 0.42f
        minutes < 30 -> 0.65f
        minutes < 60 -> 0.82f
        else -> 1f
    }
    if (fraction == 1f) {
        drawRoundRect(look.fill, topLeft = origin, size = size, cornerRadius = corner)
        return
    }
    drawRoundRect(look.surface, topLeft = origin, size = size, cornerRadius = corner)
    drawRoundRect(if (fraction == 0f) look.outline else look.fill, topLeft = origin, size = size, cornerRadius = corner, style = Stroke(1.dp.toPx()))
    val inner = cell * fraction
    val pad = (cell - inner) / 2f
    if (fraction > 0f) {
        drawRoundRect(look.fill, topLeft = Offset(origin.x + pad, origin.y + pad), size = Size(inner, inner), cornerRadius = CornerRadius(1.dp.toPx()))
    }
}

/** The months' short names over the week each one starts in; a name that would run into the one before is left out. */
@Composable
private fun MonthLabels(first: LocalDate, weeks: Int, today: LocalDate, step: Dp, modifier: Modifier) {
    val locale = LocalLocale.current.platformLocale
    val format = remember(locale) { localizedDateFormat(locale, "MMM") }
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val height = with(LocalDensity.current) { style.lineHeight.toDp() }
    Canvas(modifier.fillMaxWidth().height(height)) {
        var free = 0f
        for (week in 0 until weeks) {
            val monday = first.plusWeeks(week.toLong())
            // The month whose first day is in this week; the first column names the one it stands in.
            val start = monday.plusDays(6).withDayOfMonth(1)
            if ((start < monday && week > 0) || start > today) continue
            // The next name is due too soon for this one to fit before it.
            if (week == 0 && start < monday) {
                val next = ChronoUnit.WEEKS.between(monday, start.plusMonths(1)) * step.toPx()
                if (measurer.measure(start.format(format), style).size.width + 6.dp.toPx() > next) continue
            }
            val label = measurer.measure(start.format(format), style)
            val x = week * step.toPx()
            if (x < free || x + label.size.width > size.width) continue
            drawText(label, topLeft = Offset(x, 0f))
            free = x + label.size.width + 6.dp.toPx()
        }
    }
}

/** Every other weekday's initial, in line with its row of squares, [step] apart. */
@Composable
private fun DayNames(step: Dp) {
    val locale = LocalLocale.current.platformLocale
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    Canvas(Modifier.size(DAY_NAMES, step * 7 - GAP)) {
        val cell = (step - GAP).toPx()
        for (day in listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY, DayOfWeek.SUNDAY)) {
            val label = measurer.measure(day.getDisplayName(TextStyle.NARROW_STANDALONE, locale), style)
            drawText(label, topLeft = Offset(0f, (day.value - 1) * step.toPx() + (cell - label.size.height) / 2))
        }
    }
}

/** A day of each strength, for the legend. */
private val LEGEND_MINUTES = listOf(0L, 5L, 20L, 40L, 90L)

/** How much of the calendar fits a width. */
object CalendarWindow {
    /** Weeks (columns) of at least [minCell] plus [gap] that fit [width]; at least 4, at most [max]. All in dp. */
    fun weeks(width: Float, minCell: Float, gap: Float, max: Int): Int =
        ((width + gap) / (minCell + gap)).toInt().coerceIn(4, max)
}

/** From this width on the overview has two columns. */
private val TWO_COLUMNS = 760.dp

private const val RECENT_DAYS = 6L
private const val CALENDAR_WEEKS = 53
private val MIN_CELL = 12.dp
private val GAP = 3.dp

/** The room for the weekdays' initials. */
private val DAY_NAMES = 18.dp

private val MIN_TILE_WIDTH = 66.dp
private val TILE_SPACING = 8.dp
private val PAGE_PADDING = 12.dp

private fun kindName(kind: MilestoneKind): StringResource = when (kind) {
    MilestoneKind.CHARACTERS -> Res.string.progress_kind_characters
    MilestoneKind.HOURS -> Res.string.progress_kind_hours
    MilestoneKind.BOOKS -> Res.string.progress_kind_books
    MilestoneKind.DAYS -> Res.string.progress_kind_days
    MilestoneKind.WORDS_LEARNED -> Res.string.progress_kind_words
    MilestoneKind.ANKI -> Res.string.progress_kind_anki
    MilestoneKind.SPEED -> Res.string.progress_kind_speed
}

/** The goal, short enough for a tile: "250k", "1M", "First card". */
@Composable
private fun goalLabel(milestone: Milestone): String = when {
    milestone.kind == MilestoneKind.ANKI -> stringResource(Res.string.progress_first_card)
    milestone.goal >= 1_000_000 && milestone.goal % 1_000_000 == 0L -> "${milestone.goal / 1_000_000}M"
    (milestone.goal >= 10_000 || milestone.kind == MilestoneKind.SPEED) && milestone.goal % 1_000 == 0L ->
        "${milestone.goal / 1_000}k"
    else -> number(milestone.goal)
}

/** "100,000 characters read", "First Anki card". */
@Composable
fun milestoneTitle(milestone: Milestone): String {
    val goal = number(milestone.goal)
    val quantity = milestone.goal.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    return when (milestone.kind) {
        MilestoneKind.CHARACTERS -> pluralStringResource(Res.plurals.milestone_characters, quantity, goal)
        MilestoneKind.HOURS -> pluralStringResource(Res.plurals.milestone_hours, quantity, goal)
        MilestoneKind.BOOKS -> pluralStringResource(Res.plurals.milestone_books, quantity, goal)
        MilestoneKind.DAYS -> pluralStringResource(Res.plurals.milestone_days, quantity, goal)
        MilestoneKind.WORDS_LEARNED -> pluralStringResource(Res.plurals.milestone_words, quantity, goal)
        MilestoneKind.ANKI -> stringResource(Res.string.milestone_anki)
        MilestoneKind.SPEED -> stringResource(Res.string.milestone_speed, goal)
    }
}
