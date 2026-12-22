package app.honmani.reader.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.review.ReviewSummary
import app.honmani.reader.data.stats.LevelTitles
import app.honmani.reader.data.stats.Milestone
import app.honmani.reader.data.stats.MilestoneKind
import app.honmani.reader.data.stats.Progression
import app.honmani.reader.data.stats.ReadingLevel
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.PlatformBackHandler
import app.honmani.reader.sharedui.platform.localizedDateFormat
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.milestone_anki
import app.honmani.reader.sharedui.resources.milestone_books
import app.honmani.reader.sharedui.resources.milestone_characters
import app.honmani.reader.sharedui.resources.milestone_days
import app.honmani.reader.sharedui.resources.milestone_hours
import app.honmani.reader.sharedui.resources.milestone_speed
import app.honmani.reader.sharedui.resources.milestone_words
import app.honmani.reader.sharedui.resources.progress_calendar
import app.honmani.reader.sharedui.resources.progress_calendar_legend
import app.honmani.reader.sharedui.resources.progress_calendar_minutes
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
import app.honmani.reader.sharedui.resources.progress_level
import app.honmani.reader.sharedui.resources.progress_level_how
import app.honmani.reader.sharedui.resources.progress_level_next_title
import app.honmani.reader.sharedui.resources.progress_level_pace_note
import app.honmani.reader.sharedui.resources.progress_level_title
import app.honmani.reader.sharedui.resources.progress_milestones
import app.honmani.reader.sharedui.resources.progress_milestones_how
import app.honmani.reader.sharedui.resources.progress_next
import app.honmani.reader.sharedui.resources.progress_of_goal
import app.honmani.reader.sharedui.resources.progress_overview
import app.honmani.reader.sharedui.resources.progress_pace
import app.honmani.reader.sharedui.resources.progress_reached_on
import app.honmani.reader.sharedui.resources.progress_retention
import app.honmani.reader.sharedui.resources.progress_retention_none
import app.honmani.reader.sharedui.resources.progress_retention_note
import app.honmani.reader.sharedui.resources.progress_retention_value
import app.honmani.reader.sharedui.resources.progress_reviews_new
import app.honmani.reader.sharedui.resources.progress_reviews_time
import app.honmani.reader.sharedui.resources.progress_reviews_time_note
import app.honmani.reader.sharedui.resources.progress_reviews_today
import app.honmani.reader.sharedui.resources.progress_to_next
import app.honmani.reader.sharedui.resources.progress_words_in_review
import app.honmani.reader.sharedui.resources.stats_open_library
import app.honmani.reader.sharedui.resources.stats_title
import app.honmani.reader.sharedui.resources.summary_entry_text
import app.honmani.reader.sharedui.resources.summary_entry_title
import app.honmani.reader.ui.InfoButton
import app.honmani.reader.ui.InfoDialog
import app.honmani.reader.ui.ProgressBar
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.nextPageInCycle
import app.honmani.reader.ui.stats.NO_VALUE
import app.honmani.reader.ui.stats.StatTile
import app.honmani.reader.ui.stats.StatisticsContent
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionScrollToPage
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.motionTween
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
    onOpenLibrary: () -> Unit = {},
) {
    val pager = rememberPagerState { ProgressSection.entries.size }
    val scope = rememberCoroutineScope()
    // A tap on the Progress tab while it is open: on to the next section, the first after the last.
    val motion = LocalMotionEnabled.current
    val firstPageCycle = remember { pageCycle }
    LaunchedEffect(pageCycle) {
        if (pageCycle != firstPageCycle) pager.motionScrollToPage(nextPageInCycle(pager.currentPage, ProgressSection.entries.size), motion)
    }
    // Back from Milestones or Statistics goes to the overview first, then on to the Library.
    PlatformBackHandler(enabled = pager.currentPage != 0) { scope.launch { pager.motionScrollToPage(0, motion) } }
    Scaffold(
        // No title: the bottom bar names the tab.
        topBar = {
            Surface(color = TabRowDefaults.primaryContainerColor) {
                PrimaryTabRow(
                    selectedTabIndex = pager.currentPage,
                    modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars),
                ) {
                    ProgressSection.entries.forEachIndexed { index, entry ->
                        Tab(
                            selected = index == pager.currentPage,
                            onClick = { scope.launch { pager.motionScrollToPage(index, motion) } },
                            // One line that shrinks at a large font rather than "Milesto…" (two lines break the word).
                            text = {
                                Text(
                                    stringResource(entry.label),
                                    maxLines = 1,
                                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = LocalTextStyle.current.fontSize),
                                )
                            },
                        )
                    }
                }
            }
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
                ProgressSection.OVERVIEW -> ProgressContent(onOpenBook = onOpenBook, onOpenLibrary = onOpenLibrary)
                ProgressSection.MILESTONES -> MilestonesContent()
                ProgressSection.STATISTICS -> StatisticsContent(onOpenLibrary = onOpenLibrary)
            }
        }
    }
}

/** The reading level, the daily goal, the skill and the reviews. */
@Composable
private fun ProgressContent(
    modifier: Modifier = Modifier,
    onOpenBook: (Long) -> Unit = {},
    onOpenLibrary: () -> Unit = {},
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
        if (!current.anyReading) {
            Text(
                text = stringResource(Res.string.progress_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onOpenLibrary) { Text(stringResource(Res.string.stats_open_library)) }
        }
        LevelCard(current)
        GoalCard(current.goal)
        if (current.anyReading && current.recap.any) RecapCard(current.recap)
        SkillSection(current, onOpenBook)
        if (current.reviews.any) ReviewTiles(current.reviews)
        SummaryEntry()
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
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(16.dp)) {
            Text(stringResource(Res.string.summary_entry_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(Res.string.summary_entry_text),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The next milestones, the reading calendar and all milestones. */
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
        if (current.next.isNotEmpty()) NextMilestones(current.next)
        RecordsCard(current.records)
        ReadingCalendar(current.calendar, current.today)
        AllMilestones(current.milestones, recentSince = current.today.minusDays(RECENT_DAYS))
    }
}

/** "Level 14" and its title beside a ring that fills towards the next level, with the reading days of the week below. */
@Composable
private fun LevelCard(state: ProgressUiState) {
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
                state.paceDays?.let { days ->
                    Text(
                        pluralStringResource(Res.plurals.progress_pace, days, days),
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

/** Reviews today, the time they took, retention over the last 30 days and the words in review. */
@Composable
fun ReviewTiles(reviews: ReviewSummary, compact: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        StatTile(
            label = stringResource(Res.string.progress_reviews_today),
            value = number(reviews.today.toLong()),
            detail = pluralStringResource(Res.plurals.progress_reviews_new, reviews.newToday, reviews.newToday),
            compact = compact,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            label = stringResource(Res.string.progress_reviews_time),
            value = duration(reviews.todayMillis / 1000),
            detail = stringResource(Res.string.progress_reviews_time_note),
            compact = compact,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        StatTile(
            label = stringResource(Res.string.progress_retention),
            value = reviews.retention?.let { stringResource(Res.string.progress_retention_value, Math.round(it * 100).toInt()) } ?: NO_VALUE,
            detail = if (reviews.retention != null) {
                pluralStringResource(Res.plurals.progress_retention_note, reviews.retentionReviews, reviews.retentionReviews)
            } else {
                stringResource(Res.string.progress_retention_none)
            },
            compact = compact,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            label = stringResource(Res.string.progress_words_in_review),
            value = number(reviews.inReview.toLong()),
            compact = compact,
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun LevelRing(level: ReadingLevel) {
    val eInk = LocalEInk.current
    val track = if (eInk) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
    val trackBorder = MaterialTheme.colorScheme.outline
    val fill = MaterialTheme.colorScheme.primary
    // Sweeps in from empty when the card first appears; the number sits still.
    val motion = LocalMotionEnabled.current
    val sweep = remember { Animatable(if (motion) 0f else level.fraction) }
    val spec = motionTween<Float>(RING_SWEEP_MS)
    LaunchedEffect(level.fraction) { sweep.animateTo(level.fraction, spec) }
    val description = stringResource(Res.string.progress_level, level.level)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(144.dp).clearAndSetSemantics { contentDescription = description },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(stroke))
            if (eInk) {
                drawArc(trackBorder, 0f, 360f, useCenter = false, topLeft = Offset.Zero, size = size, style = Stroke(1.dp.toPx()))
                drawArc(
                    trackBorder,
                    0f,
                    360f,
                    useCenter = false,
                    topLeft = Offset(stroke, stroke),
                    size = Size(size.width - stroke * 2, size.height - stroke * 2),
                    style = Stroke(1.dp.toPx()),
                )
            }
            val shown = sweep.value
            if (shown > 0f) {
                drawArc(
                    fill,
                    startAngle = -90f,
                    sweepAngle = 360f * shown,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            "${level.level}",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = MaterialTheme.typography.displayMedium.fontSize),
            modifier = Modifier.padding(horizontal = 20.dp),
        )
    }
}

private const val RING_SWEEP_MS = 900

/** The closest goals, each with how far along it is. */
@Composable
private fun NextMilestones(next: List<Milestone>) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
        ) {
            Text(
                stringResource(Res.string.progress_next),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            for (milestone in next) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(milestoneTitle(milestone), style = MaterialTheme.typography.bodyLarge)
                    ProgressBar(progress = { milestone.fraction }, modifier = Modifier.fillMaxWidth())
                    Text(
                        stringResource(Res.string.progress_of_goal, number(milestone.current), number(milestone.goal)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Every milestone by kind: reached ones with their date, the others greyed with their goal. Each
 * kind fills its rows evenly (seven goals as four and three), so none sits alone in a row.
 */
@Composable
private fun AllMilestones(milestones: List<Milestone>, recentSince: LocalDate) {
    val dateFormat = remember { mediumDateFormat() }
    var explaining by rememberSaveable { mutableStateOf(false) }
    if (explaining) {
        InfoDialog(stringResource(Res.string.progress_milestones), stringResource(Res.string.progress_milestones_how), onDismiss = { explaining = false })
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(Res.string.progress_milestones),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            InfoButton(stringResource(Res.string.progress_milestones), onClick = { explaining = true })
        }
        BoxWithConstraints {
            // As many tiles in a row as fit a goal and a short date, also with large text.
            val minTile = MIN_TILE_WIDTH * LocalDensity.current.fontScale.coerceAtLeast(1f)
            val maxColumns = ((maxWidth + TILE_SPACING) / (minTile + TILE_SPACING)).toInt().coerceAtLeast(2)
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                for ((kind, goals) in milestones.groupBy { it.kind }) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(kindName(kind)), style = MaterialTheme.typography.titleSmall)
                        val columns = Progression.columns(goals.size, maxColumns)
                        for (row in goals.chunked(columns)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(TILE_SPACING)) {
                                for (milestone in row) {
                                    MilestoneTile(
                                        milestone,
                                        dateFormat,
                                        recent = milestone.reachedOn?.let { it >= recentSince } == true,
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

@Composable
private fun MilestoneTile(milestone: Milestone, dateFormat: DateTimeFormatter, recent: Boolean, modifier: Modifier = Modifier) {
    val date = milestone.reachedOn?.format(dateFormat)
    val title = milestoneTitle(milestone)
    val description = date?.let { "$title, ${stringResource(Res.string.progress_reached_on, it)}" } ?: title
    val eInk = LocalEInk.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = when {
            eInk && milestone.reached -> MaterialTheme.colorScheme.primary
            eInk -> MaterialTheme.colorScheme.surface
            milestone.reached -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        contentColor = when {
            eInk && milestone.reached -> MaterialTheme.colorScheme.onPrimary
            eInk -> MaterialTheme.colorScheme.onSurfaceVariant
            milestone.reached -> MaterialTheme.colorScheme.onPrimaryContainer
            else -> MaterialTheme.colorScheme.outline
        },
        border = if (eInk && !milestone.reached) BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant) else null,
        modifier = modifier
            .then(if (recent) Modifier.recentGlow(MaterialTheme.colorScheme.primary) else Modifier)
            .clearAndSetSemantics { contentDescription = description },
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                goalLabel(milestone),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(date ?: "–", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * A border that slowly brightens and fades, for milestones reached in the last days; a still
 * border when the phone's animations are off.
 */
@Composable
private fun Modifier.recentGlow(color: Color): Modifier {
    val animate = LocalMotionEnabled.current
    val alpha: State<Float> = if (animate) {
        rememberInfiniteTransition(label = "milestone glow").animateFloat(
            initialValue = 0.35f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(GLOW_PERIOD_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "milestone glow alpha",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }
    // Read only while drawing, so the glow redraws without recomposing.
    return drawWithContent {
        drawContent()
        drawRoundRect(
            color = color.copy(alpha = alpha.value),
            cornerRadius = CornerRadius(12.dp.toPx()),
            style = Stroke(width = 2.dp.toPx()),
        )
    }
}

/**
 * Reading days of the last year, a column per week (Monday on top), darker the longer the day's
 * reading. As many weeks as fit the width are shown (no sideways scrolling: that would block the
 * page swipe); the arrows step to older and newer weeks.
 */
@Composable
private fun ReadingCalendar(calendar: Map<LocalDate, Long>, today: LocalDate) {
    val thisMonday = today.with(DayOfWeek.MONDAY)
    val firstMonday = thisMonday.minusWeeks(CALENDAR_WEEKS - 1L)
    val empty = MaterialTheme.colorScheme.surfaceContainerHighest
    val fill = MaterialTheme.colorScheme.primary
    val days = calendar.count { (day, seconds) -> day >= firstMonday && seconds >= 60 }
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
                val weeks = CalendarWindow.weeks(maxWidth.value, MIN_CELL.value, GAP.value, CALENDAR_WEEKS)
                val offset = newerBy.coerceIn(0, CALENDAR_WEEKS - weeks)
                val lastMonday = thisMonday.minusWeeks(offset.toLong())
                val shownFirst = lastMonday.minusWeeks(weeks - 1L)
                val cellDp = (maxWidth - GAP * (weeks - 1)) / weeks
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { newerBy = (offset + weeks).coerceAtMost(CALENDAR_WEEKS - weeks) }, enabled = offset < CALENDAR_WEEKS - weeks) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(Res.string.progress_calendar_older))
                        }
                        Text(
                            stringResource(
                                Res.string.progress_calendar_range,
                                shownFirst.format(monthFormat),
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
                    val eInk = LocalEInk.current
                    val surface = MaterialTheme.colorScheme.surface
                    val outline = MaterialTheme.colorScheme.outlineVariant
                    Canvas(modifier = Modifier.fillMaxWidth().height((cellDp + GAP) * 7 - GAP).semantics { contentDescription = summary }) {
                        val cell = cellDp.toPx()
                        val step = (cellDp + GAP).toPx()
                        val corner = CornerRadius(2.dp.toPx())
                        for (week in 0 until weeks) {
                            for (weekday in 0 until 7) {
                                val day = shownFirst.plusDays(week * 7L + weekday)
                                if (day > today) continue
                                val minutes = (calendar[day] ?: 0L) / 60
                                val origin = Offset(week * step, weekday * step)
                                if (eInk) {
                                    if (minutes < 1) {
                                        drawRoundRect(surface, topLeft = origin, size = Size(cell, cell), cornerRadius = corner)
                                        drawRoundRect(outline, topLeft = origin, size = Size(cell, cell), cornerRadius = corner, style = Stroke(1.dp.toPx()))
                                    } else {
                                        val fraction = when {
                                            minutes < 15 -> 0.42f
                                            minutes < 30 -> 0.65f
                                            minutes < 60 -> 0.82f
                                            else -> 1f
                                        }
                                        if (fraction < 1f) {
                                            drawRoundRect(surface, topLeft = origin, size = Size(cell, cell), cornerRadius = corner)
                                            drawRoundRect(fill, topLeft = origin, size = Size(cell, cell), cornerRadius = corner, style = Stroke(1.dp.toPx()))
                                            val inner = cell * fraction
                                            val pad = (cell - inner) / 2f
                                            drawRoundRect(fill, topLeft = Offset(origin.x + pad, origin.y + pad), size = Size(inner, inner), cornerRadius = CornerRadius(1.dp.toPx()))
                                        } else {
                                            drawRoundRect(fill, topLeft = origin, size = Size(cell, cell), cornerRadius = corner)
                                        }
                                    }
                                } else {
                                    val color = when {
                                        minutes < 1 -> empty
                                        minutes < 15 -> fill.copy(alpha = 0.35f)
                                        minutes < 30 -> fill.copy(alpha = 0.55f)
                                        minutes < 60 -> fill.copy(alpha = 0.75f)
                                        else -> fill
                                    }
                                    drawRoundRect(
                                        color = color,
                                        topLeft = origin,
                                        size = Size(cell, cell),
                                        cornerRadius = corner,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Text(
                stringResource(Res.string.progress_calendar_legend),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** How much of the calendar fits a width. */
object CalendarWindow {
    /** Weeks (columns) of at least [minCell] plus [gap] that fit [width]; at least 4, at most [max]. All in dp. */
    fun weeks(width: Float, minCell: Float, gap: Float, max: Int): Int =
        ((width + gap) / (minCell + gap)).toInt().coerceIn(4, max)
}

private const val RECENT_DAYS = 6L
private const val GLOW_PERIOD_MS = 1_600
private const val CALENDAR_WEEKS = 53
private val MIN_CELL = 12.dp
private val GAP = 3.dp

private val MIN_TILE_WIDTH = 84.dp
private val TILE_SPACING = 8.dp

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
