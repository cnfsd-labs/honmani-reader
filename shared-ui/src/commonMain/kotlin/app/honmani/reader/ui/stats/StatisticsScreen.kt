package app.honmani.reader.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.review.ReviewTotals
import app.honmani.reader.data.stats.DayTotal
import app.honmani.reader.data.stats.PeriodSummary
import app.honmani.reader.data.stats.ReadingStats
import app.honmani.reader.data.stats.StatsPeriod
import app.honmani.reader.data.stats.StreakNote
import app.honmani.reader.data.stats.TodayHint
import app.honmani.reader.data.stats.WeekValue
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.localizedDateFormat
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.book_per_hour
import app.honmani.reader.sharedui.resources.csv_stats_export_card
import app.honmani.reader.sharedui.resources.csv_stats_exported
import app.honmani.reader.sharedui.resources.csv_stats_failed
import app.honmani.reader.sharedui.resources.csv_stats_file_name
import app.honmani.reader.sharedui.resources.ic_export
import app.honmani.reader.sharedui.resources.ic_table
import app.honmani.reader.sharedui.resources.no_value_description
import app.honmani.reader.sharedui.resources.refold_again_warning
import app.honmani.reader.sharedui.resources.refold_all
import app.honmani.reader.sharedui.resources.refold_detail
import app.honmani.reader.sharedui.resources.refold_export
import app.honmani.reader.sharedui.resources.refold_export_card
import app.honmani.reader.sharedui.resources.refold_failed
import app.honmani.reader.sharedui.resources.refold_last
import app.honmani.reader.sharedui.resources.refold_never
import app.honmani.reader.sharedui.resources.refold_new
import app.honmani.reader.sharedui.resources.refold_nothing
import app.honmani.reader.sharedui.resources.stats_and_chapters
import app.honmani.reader.sharedui.resources.stats_best_streak
import app.honmani.reader.sharedui.resources.stats_best_streak_now
import app.honmani.reader.sharedui.resources.stats_books_finished
import app.honmani.reader.sharedui.resources.stats_first_day
import app.honmani.reader.sharedui.resources.stats_first_day_words
import app.honmani.reader.sharedui.resources.stats_words_saved
import app.honmani.reader.sharedui.resources.stats_books_read
import app.honmani.reader.sharedui.resources.stats_books_today
import app.honmani.reader.sharedui.resources.stats_cards
import app.honmani.reader.sharedui.resources.stats_chapters_finished
import app.honmani.reader.sharedui.resources.stats_characters
import app.honmani.reader.sharedui.resources.stats_chart_description
import app.honmani.reader.sharedui.resources.stats_chart_highest
import app.honmani.reader.sharedui.resources.stats_chart_lowest
import app.honmani.reader.sharedui.resources.stats_chart_next
import app.honmani.reader.sharedui.resources.stats_chart_previous
import app.honmani.reader.sharedui.resources.stats_chart_total
import app.honmani.reader.sharedui.resources.stats_day_chart
import app.honmani.reader.sharedui.resources.stats_days
import app.honmani.reader.sharedui.resources.stats_days_read
import app.honmani.reader.sharedui.resources.stats_empty
import app.honmani.reader.sharedui.resources.stats_export
import app.honmani.reader.sharedui.resources.stats_export_csv_note
import app.honmani.reader.sharedui.resources.stats_export_refold_note
import app.honmani.reader.sharedui.resources.stats_faster
import app.honmani.reader.sharedui.resources.stats_hours_minutes
import app.honmani.reader.sharedui.resources.stats_how
import app.honmani.reader.sharedui.resources.stats_keep_streak
import app.honmani.reader.sharedui.resources.stats_lookup_rate
import app.honmani.reader.sharedui.resources.stats_lookup_trend
import app.honmani.reader.sharedui.resources.stats_lookups_reading
import app.honmani.reader.sharedui.resources.stats_minutes
import app.honmani.reader.sharedui.resources.stats_month
import app.honmani.reader.sharedui.resources.stats_month_short
import app.honmani.reader.sharedui.resources.stats_no_time
import app.honmani.reader.sharedui.resources.stats_removed_book
import app.honmani.reader.sharedui.resources.stats_review_chart
import app.honmani.reader.sharedui.resources.stats_review_time
import app.honmani.reader.sharedui.resources.stats_reviews
import app.honmani.reader.sharedui.resources.stats_reviews_remembered
import app.honmani.reader.sharedui.resources.stats_reviews_remembered_wait
import app.honmani.reader.sharedui.resources.stats_same_speed
import app.honmani.reader.sharedui.resources.stats_slower
import app.honmani.reader.sharedui.resources.stats_speed
import app.honmani.reader.sharedui.resources.stats_speed_recent
import app.honmani.reader.sharedui.resources.stats_speed_trend
import app.honmani.reader.sharedui.resources.stats_speed_trend_empty
import app.honmani.reader.sharedui.resources.stats_speed_value
import app.honmani.reader.sharedui.resources.stats_speed_wait
import app.honmani.reader.sharedui.resources.stats_speed_wait_minutes
import app.honmani.reader.sharedui.resources.stats_streak
import app.honmani.reader.sharedui.resources.stats_this_week
import app.honmani.reader.sharedui.resources.stats_title
import app.honmani.reader.sharedui.resources.stats_today
import app.honmani.reader.sharedui.resources.stats_today_none
import app.honmani.reader.sharedui.resources.stats_total
import app.honmani.reader.sharedui.resources.stats_under_a_minute
import app.honmani.reader.sharedui.resources.stats_under_a_minute_short
import app.honmani.reader.sharedui.resources.stats_vs_last_week
import app.honmani.reader.sharedui.resources.stats_vs_month_before
import app.honmani.reader.sharedui.resources.stats_vs_week_before
import app.honmani.reader.sharedui.resources.stats_week
import app.honmani.reader.sharedui.resources.stats_week_chart
import app.honmani.reader.sharedui.resources.stats_week_of
import app.honmani.reader.sharedui.resources.stats_week_short
import app.honmani.reader.sharedui.resources.stats_with_audio
import app.honmani.reader.sharedui.resources.stats_yesterday
import app.honmani.reader.ui.InfoButton
import app.honmani.reader.ui.InfoDialog
import app.honmani.reader.ui.library.Cover
import app.honmani.reader.ui.mediumDateFormat
import app.honmani.reader.ui.review.ReadNext
import app.honmani.reader.ui.review.ReadNextButton
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.rememberHaptics
import java.io.File
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Reading statistics over all books, for the period picked at the top: today (per book), the
 * last 7 days (per day) or all time (per week, with the reading speed's trend). In the Progress
 * tab.
 */
@Composable
fun StatisticsContent(
    modifier: Modifier = Modifier,
    /** What to read when nothing was read (today), and going there. */
    readNext: ReadNext? = null,
    onReadNext: (ReadNext) -> Unit = {},
    onOpenBook: (Long) -> Unit = {},
    /** The reading calendar and the records, shown with all time. */
    calendar: @Composable () -> Unit = {},
    viewModel: StatisticsViewModel = viewModel(factory = StatisticsViewModel.factory(LocalHonmaniContainer.current)),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    val actions = LocalPlatformActions.current
    val container = LocalHonmaniContainer.current
    val csvFileName = stringResource(Res.string.csv_stats_file_name)
    LaunchedEffect(viewModel) {
        viewModel.exported.collect { worked ->
            container.showMessage(getString(if (worked) Res.string.csv_stats_exported else Res.string.csv_stats_failed))
        }
    }
    var refoldDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.refold.collect { event ->
            container.showMessage(
                getString(
                    when (event) {
                        StatisticsViewModel.RefoldEvent.NoReading -> Res.string.refold_nothing
                        StatisticsViewModel.RefoldEvent.Failed -> Res.string.refold_failed
                    },
                ),
            )
        }
    }
    var explaining by rememberSaveable { mutableStateOf(false) }
    if (explaining) {
        InfoDialog(stringResource(Res.string.stats_title), stringResource(Res.string.stats_how), onDismiss = { explaining = false })
    }
    if (refoldDialog) {
        RefoldDialog(viewModel, onDismiss = { refoldDialog = false })
    }
    Column(modifier = modifier.fillMaxSize()) {
        // Within the thumb's reach on a phone; with a mouse on top, as usual.
        if (actions.isDesktop) PeriodPicker(period, viewModel::setPeriod)
        val current = state
        if (current == null) Spacer(Modifier.weight(1f)) else Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            val summary = current.summary
            if (!summary.anyReading) {
                Text(
                    text = stringResource(Res.string.stats_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                readNext?.let { ReadNextButton(it, onReadNext) }
            }
            Headline(summary, saved = current.words.learning + current.words.learned, onInfo = { explaining = true })
            if (summary.period == StatsPeriod.TODAY && summary.seconds == 0L && summary.anyReading) {
                // Nothing to count yet today: the way to change that instead of a page of zeros.
                readNext?.let { ReadNextButton(it, onReadNext, Modifier.fillMaxWidth().heightIn(min = 56.dp)) }
            } else {
                Tiles(current)
            }
            if (summary.anyReading && (summary.period == StatsPeriod.TODAY || summary.period == StatsPeriod.WEEK)) {
                val locale = LocalLocale.current.platformLocale
                WeekStamps(summary.chart, remember(locale) { DateTimeFormatter.ofPattern("EEE", locale) })
            }
            BooksRead(
                summary.books.filter { (id, total) -> total.worthShowing && (id in current.titles || summary.period == StatsPeriod.TODAY) },
                current,
                summary.period,
                onOpenBook,
            )
            // Also on a day with reviews and no reading.
            if (current.reviews.count > 0) ReviewTiles(current.reviews)
            if (current.outlook.words > 0) OutlookCard(current.outlook)
            when (summary.period) {
                // The stamps say how the week goes; its chart is under "7 days".
                StatsPeriod.TODAY -> Unit
                StatsPeriod.WEEK, StatsPeriod.MONTH -> {
                    // The order of day and month is the language's, not a fixed European one.
                    val locale = LocalLocale.current.platformLocale
                    val dayFormat = remember(locale) {
                        localizedDateFormat(locale, "EEEMMMd")
                    }
                    val monthFormat = remember(locale) { localizedDateFormat(locale, "MMMd") }
                    val weekdayFormat = remember(locale) { DateTimeFormatter.ofPattern("EEE", locale) }
                    summary.bestDay?.let { best ->
                        BestDay(best.day.format(remember(locale) { localizedDateFormat(locale, "EEEEMMMd") }), duration(best.seconds), characters(best.characters).takeIf { best.characters > 0 })
                    }
                    BarChart(
                        title = stringResource(Res.string.stats_day_chart),
                        bars = summary.chart,
                        label = { it.day.format(dayFormat) },
                        axis = if (summary.period == StatsPeriod.MONTH) ChartAxis.Ends { it.day.format(monthFormat) } else ChartAxis.EveryBar { it.day.format(weekdayFormat) },
                        // Told above, as the best day.
                        nameHighest = summary.bestDay == null,
                    )
                    if (current.reviews.count > 0) {
                        BarChart(
                            title = stringResource(Res.string.stats_review_chart),
                            // A bar's height is its cards.
                            bars = summary.chart.map { DayTotal(it.day, seconds = (current.reviews.perDay[it.day] ?: 0).toLong(), characters = 0) },
                            label = { it.day.format(dayFormat) },
                            axis = if (summary.period == StatsPeriod.MONTH) ChartAxis.Ends { it.day.format(monthFormat) } else ChartAxis.EveryBar { it.day.format(weekdayFormat) },
                            amount = { cards(it) },
                            least = 1f,
                        )
                    }
                }
                StatsPeriod.ALL -> {
                    val locale = LocalLocale.current.platformLocale
                    val shortDate = remember(locale) {
                        localizedDateFormat(locale, "MMMd")
                    }
                    calendar()
                    SpeedTrend(summary.speedTrend, shortDate, current.today)
                    LookupTrend(current.lookupTrend, shortDate, current.today)
                    val dateFormat = remember { mediumDateFormat() }
                    BarChart(
                        title = stringResource(Res.string.stats_week_chart, ReadingStats.TREND_WEEKS),
                        bars = summary.chart,
                        label = { weekName(it.day, current.today, dateFormat) },
                        axis = ChartAxis.Ends { it.day.format(shortDate) },
                    )
                }
            }
            // It covers all reading, so it stands with all time.
            if (summary.period == StatsPeriod.ALL) ExportSection(onCsv = { viewModel.exportCsv { csv -> actions.saveFile(csvFileName, "text/csv") { it.write(csv.toByteArray()) } } }, onRefold = { refoldDialog = true })
        }
        if (!actions.isDesktop) PeriodPicker(period, viewModel::setPeriod)
    }
}

/** "Export for Refold": what the file holds and the two ways to export (reading not exported before, or everything again). */
@Composable
private fun RefoldDialog(viewModel: StatisticsViewModel, onDismiss: () -> Unit) {
    var info by remember { mutableStateOf<StatisticsViewModel.RefoldInfo?>(null) }
    LaunchedEffect(viewModel) { info = viewModel.refoldInfo() }
    val dateFormat = remember { mediumDateFormat() }
    val current = info
    val actions = LocalPlatformActions.current
    val export = { again: Boolean ->
        viewModel.exportRefold(again) { name, csv ->
            val file = withContext(Dispatchers.IO) { File.createTempFile("honmani-refold-", ".csv").apply { writeText(csv) } }
            actions.shareOrSaveFile(file, "text/csv", name)
        }
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.refold_export)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(stringResource(Res.string.refold_detail))
                Text(stringResource(Res.string.refold_again_warning), style = MaterialTheme.typography.bodySmall)
                if (current != null) {
                    val last = current.lastExport
                    val status = buildList {
                        add(if (last == null) stringResource(Res.string.refold_never) else stringResource(Res.string.refold_last, last.format(dateFormat)))
                        if (current.newRows == 0) add(stringResource(Res.string.refold_nothing))
                    }
                    Text(
                        text = status.joinToString(" "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            Column(horizontalAlignment = Alignment.End) {
                TextButton(
                    enabled = current != null && current.newRows > 0,
                    onClick = { export(false) },
                ) {
                    val rows = current?.newRows ?: 0
                    Text(pluralStringResource(Res.plurals.refold_new, rows, rows))
                }
                TextButton(
                    enabled = current != null,
                    onClick = { export(true) },
                ) { Text(stringResource(Res.string.refold_all)) }
                TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PeriodPicker(period: StatsPeriod, onPick: (StatsPeriod) -> Unit) {
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            // One with two lines at a large font makes the others as high.
            .height(IntrinsicSize.Min),
    ) {
        StatsPeriod.entries.forEachIndexed { index, entry ->
            SegmentedButton(
                selected = entry == period,
                onClick = { onPick(entry) },
                modifier = Modifier.fillMaxHeight(),
                shape = SegmentedButtonDefaults.itemShape(index, StatsPeriod.entries.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primary,
                    activeContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                // No check mark (the fill shows the choice) and two lines at a large font, not "Last 7 d…".
                icon = {},
                label = { Text(periodName(entry, short = true), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) },
            )
        }
    }
}

@Composable
private fun periodName(period: StatsPeriod, short: Boolean = false) = stringResource(
    when (period) {
        StatsPeriod.TODAY -> Res.string.stats_today
        StatsPeriod.WEEK -> if (short) Res.string.stats_week_short else Res.string.stats_week
        StatsPeriod.MONTH -> if (short) Res.string.stats_month_short else Res.string.stats_month
        StatsPeriod.ALL -> Res.string.stats_total
    },
)

private fun PeriodSummary.nothingToday() = period == StatsPeriod.TODAY && seconds == 0L && characters == 0L

/** The period's reading time, large (the info icon explains how time and characters are counted), with the characters read. */
@Composable
private fun Headline(summary: PeriodSummary, saved: Int, onInfo: () -> Unit) {
    val onHero = MaterialTheme.colorScheme.onPrimaryContainer
    // Counts up when it comes on screen; another period's numbers stand at once.
    val growth = rememberGrowth(Unit)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer, contentColor = onHero)) {
      Box {
        // Smaller on the low card of a day without reading, where a large one would be cut off.
        KanjiMark("読", onHero, size = if (summary.nothingToday()) 72.sp else 150.sp, alpha = 0.08f)
        // One stop for the period, its time and characters; the info icon stays a stop of its own.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .semantics(mergeDescendants = true) {}
                .padding(start = 20.dp, top = 8.dp, end = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    periodName(summary.period),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                InfoButton(stringResource(Res.string.stats_title), onClick = onInfo)
            }
            if (summary.nothingToday()) {
                Text(stringResource(Res.string.stats_today_none), style = MaterialTheme.typography.headlineSmall)
            } else {
                val full = duration(summary.seconds)
                Text(
                    // In whole minutes, so the words don't jump.
                    when (summary.seconds) {
                        0L -> full
                        in 1L..59L -> stringResource(Res.string.stats_under_a_minute_short)
                        else -> duration((summary.seconds * growth()).toLong().coerceAtLeast(60))
                    },
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = MaterialTheme.typography.displayMedium.fontSize),
                    modifier = Modifier.clearAndSetSemantics { contentDescription = full },
                )
                val read = characters(summary.characters)
                Text(
                    characters((summary.characters * growth()).toLong()),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = read },
                )
            }
            when (val hint = TodayHint.of(summary)) {
                is TodayHint.KeepStreak -> stringResource(Res.string.stats_keep_streak, hint.days)
                is TodayHint.Yesterday -> stringResource(Res.string.stats_yesterday, duration(hint.seconds))
                TodayHint.FirstDay -> if (saved > 0) pluralStringResource(Res.plurals.stats_first_day_words, saved, saved) else stringResource(Res.string.stats_first_day)
                null -> null
            }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            }
            if (summary.listenSeconds > 0) {
                Text(
                    stringResource(Res.string.stats_with_audio, duration(summary.listenSeconds)),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Box(Modifier.padding(end = 16.dp)) { InPrint(summary.characters, onHero, summary.period) }
        }
      }
    }
}

/** "Export": two equal cards, reading per day as a spreadsheet file and the Refold export. */
@Composable
private fun ExportSection(onCsv: () -> Unit, onRefold: () -> Unit) {
    Text(
        stringResource(Res.string.stats_export),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        ExportCard(
            Res.drawable.ic_table,
            stringResource(Res.string.csv_stats_export_card),
            stringResource(Res.string.stats_export_csv_note),
            onCsv,
            Modifier.weight(1f).fillMaxHeight(),
        )
        ExportCard(
            Res.drawable.ic_export,
            stringResource(Res.string.refold_export_card),
            stringResource(Res.string.stats_export_refold_note),
            onRefold,
            Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun ExportCard(icon: DrawableResource, title: String, note: String, onClick: () -> Unit, modifier: Modifier) {
    Card(
        onClick = onClick,
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(painterResource(icon), contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                note,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Four numbers for the period: speed first, then what fits the period. */
@Composable
private fun Tiles(state: StatisticsUiState) {
    val summary = state.summary
    val allTime = summary.period == StatsPeriod.ALL
    val speedTile: @Composable (Modifier) -> Unit = { modifier ->
        val speedValue = if (allTime) summary.averageCharactersPerHour else summary.charactersPerHour
        val speedDetail = if (speedValue == null) {
            val minutes = ((ReadingStats.MIN_SPEED_SECONDS - summary.seconds + 59) / 60).toInt()
            if (summary.seconds >= 60 && minutes > 0) pluralStringResource(Res.plurals.stats_speed_wait_minutes, minutes, minutes) else stringResource(Res.string.stats_speed_wait)
        } else {
            listOfNotNull(
                stringResource(Res.string.book_per_hour),
                if (allTime) summary.charactersPerHour?.let { stringResource(Res.string.stats_speed_recent, number(it)) } else comparison(summary),
            ).joinToString("\n")
        }
        StatTile(
            label = stringResource(Res.string.stats_speed),
            value = speedValue?.let { number(it) } ?: NO_VALUE,
            detail = speedDetail,
            mark = "速",
            modifier = modifier,
        )
    }
    val second: @Composable (Modifier) -> Unit = { modifier ->
        // The stamp card counts the days of the week.
        if (summary.period == StatsPeriod.TODAY || summary.period == StatsPeriod.WEEK) {
            val note = when (val streakNote = StreakNote.of(summary.streak, summary.bestStreak)) {
                is StreakNote.Longest -> pluralStringResource(Res.plurals.stats_best_streak, streakNote.days, streakNote.days)
                StreakNote.OnRecord -> stringResource(Res.string.stats_best_streak_now)
                null -> null
            }
            StatTile(
                label = stringResource(Res.string.stats_streak),
                value = pluralStringResource(Res.plurals.stats_days, summary.streak, summary.streak),
                detail = note,
                mark = "連",
                modifier = modifier,
            )
        } else {
            StatTile(
                label = stringResource(Res.string.stats_days_read),
                value = number(summary.daysRead.toLong()),
                mark = "日",
                modifier = modifier,
            )
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        speedTile(Modifier.weight(1f).fillMaxHeight())
        second(Modifier.weight(1f).fillMaxHeight())
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        StatTile(
            label = stringResource(Res.string.stats_lookups_reading),
            value = number(state.lookups.toLong()),
            mark = "調",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        // Who only reads manga is not told of no books.
        val onlyChapters = state.booksFinished == 0 && state.chaptersFinished > 0
        val saved = state.words.learning + state.words.learned
        // Nothing finished yet: what there is to be proud of.
        if (state.booksFinished + state.chaptersFinished == 0 && saved > 0) StatTile(
            label = stringResource(Res.string.stats_words_saved),
            value = number(saved.toLong()),
            mark = "語",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) else StatTile(
            label = stringResource(if (onlyChapters) Res.string.stats_chapters_finished else Res.string.stats_books_finished),
            value = number((if (onlyChapters) state.chaptersFinished else state.booksFinished).toLong()),
            detail = if (onlyChapters || state.chaptersFinished == 0) null
            else pluralStringResource(Res.plurals.stats_and_chapters, state.chaptersFinished, number(state.chaptersFinished.toLong())),
            mark = "了",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

/** Reviews of the period and the time on them. */
@Composable
private fun ReviewTiles(reviews: ReviewTotals) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        StatTile(
            label = stringResource(Res.string.stats_reviews),
            value = number(reviews.count.toLong()),
            mark = "覚",
            detail = reviews.retention?.let { stringResource(Res.string.stats_reviews_remembered, (it * 100).roundToInt()) }
                // First answers say nothing about remembering.
                ?: stringResource(Res.string.stats_reviews_remembered_wait).takeIf { reviews.count > 0 },
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            label = stringResource(Res.string.stats_review_time),
            value = (reviews.millis / 1000).let { if (it in 1L..59L) stringResource(Res.string.stats_under_a_minute_short) else duration(it) },
            mark = "時",
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

/** How the speed compares with an earlier span: "▲ 12% vs. the 7 days before". */
@Composable
private fun comparison(summary: PeriodSummary): String? {
    val now = summary.charactersPerHour ?: return null
    val before = summary.earlierCharactersPerHour?.takeIf { it > 0 } ?: return null
    val span = stringResource(
        when (summary.period) {
            StatsPeriod.TODAY -> Res.string.stats_vs_last_week
            StatsPeriod.WEEK -> Res.string.stats_vs_week_before
            StatsPeriod.MONTH -> Res.string.stats_vs_month_before
            StatsPeriod.ALL -> return null
        },
    )
    val percent = ((now - before) * 100.0 / before).roundToInt()
    return when {
        percent > 0 -> stringResource(Res.string.stats_faster, percent, span)
        percent < 0 -> stringResource(Res.string.stats_slower, -percent, span)
        else -> stringResource(Res.string.stats_same_speed, span)
    }
}

/** A headline number with its label and an optional second line; [compact] is smaller and drops the second line. [mark]: a kanji faint behind it. */
@Composable
fun StatTile(label: String, value: String, modifier: Modifier = Modifier, detail: String? = null, compact: Boolean = false, mark: String? = null) {
    val description = tileDescription(label, value, detail.takeIf { !compact }, stringResource(Res.string.no_value_description))
    Card(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
      Box(Modifier.fillMaxSize()) {
        // Fainter where a line of small text runs across it.
        // Not behind a line of text.
        if (mark != null && detail == null) KanjiMark(mark, MaterialTheme.colorScheme.primary, size = 48.sp, alpha = 0.14f)
        Column(
            modifier = Modifier.padding(horizontal = if (compact) 12.dp else 16.dp, vertical = if (compact) 8.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                label,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // One line that shrinks at a large font rather than cutting the number.
            val valueStyle = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge
            Text(
                value,
                style = valueStyle,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = valueStyle.fontSize),
            )
            if (detail != null && !compact) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
      }
    }
}

/** A book only glanced into (under half a minute, nothing read) is no reading of today. */
internal val DayTotal.worthShowing: Boolean get() = seconds >= 30 || characters > 0

/** The books read in the period, as their covers on a shelf with the time spent in each; a tap opens one. */
@Composable
private fun BooksRead(books: List<Pair<Long, DayTotal>>, state: StatisticsUiState, period: StatsPeriod, onOpen: (Long) -> Unit) {
    if (books.isEmpty()) return
    val minutes = remember(books, state.summary.seconds) { ReadingStats.minutesOfParts(state.summary.seconds, books.map { it.second.seconds }) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                stringResource(if (period == StatsPeriod.TODAY) Res.string.stats_books_today else Res.string.stats_books_read),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp).semantics { heading() },
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
                itemsIndexed(books.take(BOOKS_SHOWN), key = { _, book -> book.first }) { index, (id, total) ->
                    val title = state.titles[id] ?: stringResource(Res.string.stats_removed_book)
                    Column(
                        modifier = Modifier
                            .width(84.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(if (id in state.openable) Modifier.clickable(role = Role.Button) { onOpen(id) } else Modifier)
                            .semantics(mergeDescendants = true) {},
                    ) {
                        Cover(title, state.covers[id], corner = 6.dp)
                        Text(
                            title,
                            style = MaterialTheme.typography.labelMedium.ja(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                        Text(
                            if (total.seconds < 60) stringResource(Res.string.stats_under_a_minute_short) else duration(minutes[index] * 60),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** More than this many covers are no overview any more: the ones read longest. */
private const val BOOKS_SHOWN = 24

/**
 * Minutes read per bar: thin bars in the accent colour from a quiet baseline; tapping a bar
 * shows its [label] and values above the chart (the latest bar's by default).
 */
@Composable
private fun BarChart(title: String, bars: List<DayTotal>, label: @Composable (DayTotal) -> String, axis: ChartAxis, nameHighest: Boolean = true,
    /** What a bar's height says, in words, and the height of the smallest full scale. */
    amount: @Composable (Long) -> String = { duration(it) },
    least: Float = 60f,
) {
    if (bars.isEmpty()) return
    var selected by rememberSaveable(bars.size) { mutableStateOf(bars.indexOfLast { it.seconds > 0 }.takeIf { it >= 0 } ?: bars.lastIndex) }
    val bar = bars[selected.coerceIn(bars.indices)]
    val growth = rememberGrowth(bars)
    val color = MaterialTheme.colorScheme.primary
    val baseline = MaterialTheme.colorScheme.outlineVariant
    val readout = "${label(bar)} · ${amount(bar.seconds)}" + if (bar.characters > 0) " · ${characters(bar.characters)}" else ""
    val description = pluralStringResource(Res.plurals.stats_chart_description, bars.size, title, bars.size)
    val previousLabel = stringResource(Res.string.stats_chart_previous)
    val nextLabel = stringResource(Res.string.stats_chart_next)
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = readout,
                style = MaterialTheme.typography.bodyMedium,
                // The chart below says it (its state); TalkBack would read it twice.
                modifier = Modifier.clearAndSetSemantics {},
            )
            val haptics = rememberHaptics()
            val eInk = LocalEInk.current
            val full = bars.maxOf { it.seconds.toFloat() }.coerceAtLeast(least)
            // What the full height stands for.
            Text(
                amount(full.toLong()),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.fillMaxWidth().clearAndSetSemantics {},
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .semantics {
                        contentDescription = description
                        stateDescription = readout
                        liveRegion = LiveRegionMode.Polite
                        customActions = listOf(
                            CustomAccessibilityAction(previousLabel) {
                                selected = (selected - 1).coerceIn(bars.indices)
                                true
                            },
                            CustomAccessibilityAction(nextLabel) {
                                selected = (selected + 1).coerceIn(bars.indices)
                                true
                            },
                        )
                    }
                    .pointerInput(bars) {
                        detectTapGestures { offset ->
                            val slot = size.width.toFloat() / bars.size
                            val next = (offset.x / slot).toInt().coerceIn(bars.indices)
                            if (next != selected) {
                                selected = next
                                haptics.perform(Haptic.Tick)
                            }
                        }
                    }
                    .pointerInput(bars) {
                        // Long-press drag scrubs bars without hijacking HorizontalPager swipes between Progress tabs.
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                val slot = size.width.toFloat() / bars.size
                                val next = (offset.x / slot).toInt().coerceIn(bars.indices)
                                if (next != selected) {
                                    selected = next
                                    haptics.perform(Haptic.Tick)
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val slot = size.width.toFloat() / bars.size
                                val next = (change.position.x / slot).toInt().coerceIn(bars.indices)
                                if (next != selected) {
                                    selected = next
                                    haptics.perform(Haptic.Tick)
                                }
                            },
                        )
                    },
            ) {
                val slot = size.width / bars.size
                val gap = 2.dp.toPx()
                // Thin bars, at least 2 dp apart.
                val width = minOf(slot * 0.6f, slot - gap, 24.dp.toPx())
                bars.forEachIndexed { i, total ->
                    val height = size.height * total.seconds / full * growth()
                    if (height <= 0f) return@forEachIndexed
                    val left = i * slot + (slot - width) / 2
                    val barHeight = height.coerceAtLeast(2.dp.toPx())
                    if (eInk && i != selected) {
                        val path = Path().apply {
                            val r = minOf(3.dp.toPx(), width / 2f, barHeight)
                            addRoundRect(
                                RoundRect(
                                    left = left,
                                    top = size.height - barHeight,
                                    right = left + width,
                                    bottom = size.height,
                                    topLeftCornerRadius = CornerRadius(r),
                                    topRightCornerRadius = CornerRadius(r),
                                ),
                            )
                        }
                        drawPath(path, color, style = Stroke(1.5.dp.toPx()))
                    } else {
                        roundedTopBar(left, width, barHeight, if (eInk) SolidColor(color) else fading(color.copy(alpha = if (i == selected) 1f else 0.6f), size.height - barHeight, size.height, foot = 0.35f))
                    }
                }
                drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                drawLine(baseline.copy(alpha = baseline.alpha * 0.6f), Offset.Zero, Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            }
            // The bars say nothing about which day or week they are: the labels do, and the line below the totals.
            AxisLabels(bars, axis, selected)
            val summary = barSummary(bars)
            val highest = summary.highest
            val totals = listOfNotNull(
                stringResource(Res.string.stats_chart_total, amount(summary.totalSeconds)),
                highest?.takeIf { nameHighest && it != bars.getOrNull(selected) }?.let { stringResource(Res.string.stats_chart_highest, label(it), amount(it.seconds)) },
            ).joinToString(" \u00B7 ")
            Text(totals, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** How a bar chart names its bars: under each one, or only the first and the last. */
private sealed interface ChartAxis {
    class EveryBar(val label: (DayTotal) -> String) : ChartAxis

    class Ends(val label: (DayTotal) -> String) : ChartAxis
}

/** The labels under a bar chart, in line with its bars. Hidden from a screen reader: the chart says its values. */
@Composable
private fun AxisLabels(bars: List<DayTotal>, axis: ChartAxis, selected: Int) {
    val style = MaterialTheme.typography.labelSmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    when (axis) {
        is ChartAxis.EveryBar -> Row(modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            bars.forEachIndexed { index, bar ->
                // One line that shrinks at a large font rather than wrapping a day name.
                Text(
                    axis.label(bar),
                    style = style,
                    // The day the line above the chart tells of.
                    color = if (index == selected) MaterialTheme.colorScheme.primary else color,
                    fontWeight = if (index == selected) FontWeight.Bold else null,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = style.fontSize),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        is ChartAxis.Ends -> Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            Text(axis.label(bars.first()), style = style, color = color, maxLines = 1)
            if (bars.size > 1) Text(axis.label(bars.last()), style = style, color = color, maxLines = 1)
        }
    }
}

/**
 * A figure per week as a line, so a change over the weeks shows; weeks with too little reading are
 * gaps. Tapping a point shows its week and value (the latest by default).
 */
@Composable
private fun WeekTrend(
    title: String,
    /** Shown while no week has a value. */
    empty: String,
    weeks: List<WeekValue>,
    shortDate: DateTimeFormatter,
    /** A value with its unit, and by itself for the scale. */
    full: @Composable (Long) -> String,
    short: (Long) -> String,
    /** The line under the chart. */
    note: @Composable (DateTimeFormatter) -> String?,
    today: LocalDate,
) {
    val measured = weeks.withIndex().filter { it.value.value != null }
    var selected by rememberSaveable(weeks.size) { mutableStateOf(measured.lastOrNull()?.index ?: -1) }
    // A saved choice that has no speed (none measured when it was saved) falls back to the latest.
    val shown = speedSelection(weeks, selected)
    val growth = rememberGrowth(weeks, durationMs = 900)
    val eInk = LocalEInk.current
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val dateFormat = remember { mediumDateFormat() }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val week = weeks.getOrNull(shown)
            val weekValue = week?.value
            if (week == null || weekValue == null) {
                Text(
                    empty,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            val readout = "${weekName(week.start, today, dateFormat)} · ${full(weekValue)}"
            val description = pluralStringResource(
                Res.plurals.stats_chart_description,
                measured.size,
                title,
                measured.size,
            )
            val previousLabel = stringResource(Res.string.stats_chart_previous)
            val nextLabel = stringResource(Res.string.stats_chart_next)
            Text(
                readout,
                style = MaterialTheme.typography.bodyMedium,
                // The chart below says it (its state); TalkBack would read it twice.
                modifier = Modifier.clearAndSetSemantics {},
            )
            val haptics = rememberHaptics()
            val values = measured.map { it.value.value!!.toFloat() }
            val low = values.min()
            val high = values.max()
            Row(verticalAlignment = Alignment.CenterVertically) {
              Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(120.dp)
                    .semantics {
                        contentDescription = description
                        stateDescription = readout
                        liveRegion = LiveRegionMode.Polite
                        customActions = listOf(
                            CustomAccessibilityAction(previousLabel) {
                                measured.lastOrNull { it.index < shown }?.let { selected = it.index }
                                true
                            },
                            CustomAccessibilityAction(nextLabel) {
                                measured.firstOrNull { it.index > shown }?.let { selected = it.index }
                                true
                            },
                        )
                    }
                    .pointerInput(weeks) {
                        detectTapGestures { offset ->
                            val slot = size.width.toFloat() / weeks.size
                            val tapped = (offset.x / slot).toInt().coerceIn(weeks.indices)
                            measured.minByOrNull { abs(it.index - tapped) }?.let { next ->
                                if (next.index != speedSelection(weeks, selected)) {
                                    selected = next.index
                                    haptics.perform(Haptic.Tick)
                                }
                            }
                        }
                    }
                    .pointerInput(weeks) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { offset ->
                                val slot = size.width.toFloat() / weeks.size
                                val dragged = (offset.x / slot).toInt().coerceIn(weeks.indices)
                                measured.minByOrNull { abs(it.index - dragged) }?.let { next ->
                                    if (next.index != speedSelection(weeks, selected)) {
                                        selected = next.index
                                        haptics.perform(Haptic.Tick)
                                    }
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                val slot = size.width.toFloat() / weeks.size
                                val dragged = (change.position.x / slot).toInt().coerceIn(weeks.indices)
                                measured.minByOrNull { abs(it.index - dragged) }?.let { next ->
                                    if (next.index != speedSelection(weeks, selected)) {
                                        selected = next.index
                                        haptics.perform(Haptic.Tick)
                                    }
                                }
                            },
                        )
                    },
            ) {
                val slot = size.width / weeks.size
                fun point(index: Int, value: Float) = Offset(
                    x = index * slot + slot / 2,
                    // The lowest and highest week stand level with their labels; a flat line sits in the middle.
                    y = SCALE_INSET.toPx() + (size.height - 2 * SCALE_INSET.toPx()) * (if (high > low) 1 - (value - low) / (high - low) else 0.5f),
                )
                drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                var previous: Offset? = null
                var previousIndex = -2
                // Drawn from the left as it comes on screen.
                clipRect(right = size.width * growth()) {
                for ((index, value) in measured) {
                    val here = point(index, value.value!!.toFloat())
                    // Consecutive weeks are joined; over weeks without reading the line is only hinted at.
                    if (previous != null && index == previousIndex + 1) {
                        val from = previous
                        val middle = (from.x + here.x) / 2
                        val curve = Path().apply {
                            moveTo(from.x, from.y)
                            cubicTo(middle, from.y, middle, here.y, here.x, here.y)
                        }
                        if (!eInk) {
                            val under = Path().apply {
                                addPath(curve)
                                lineTo(here.x, size.height)
                                lineTo(from.x, size.height)
                                close()
                            }
                            drawPath(under, fading(color.copy(alpha = 0.35f), 0f, size.height, foot = 0f))
                        }
                        drawPath(curve, color, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                    } else if (previous != null) {
                        val dashes = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 5.dp.toPx()))
                        drawLine(color.copy(alpha = 0.5f), previous, here, strokeWidth = 1.5.dp.toPx(), pathEffect = dashes)
                    }
                    previous = here
                    previousIndex = index
                }
                for ((index, value) in measured) {
                    val here = point(index, value.value!!.toFloat())
                    if (index == shown && !eInk) drawCircle(color.copy(alpha = 0.25f), radius = 9.dp.toPx(), center = here)
                    drawCircle(color, radius = if (index == shown) 5.dp.toPx() else 2.5.dp.toPx(), center = here)
                }
                }
              }
              // The scale: the line starts at its lowest week, not at zero.
              Column(
                verticalArrangement = if (high > low) Arrangement.SpaceBetween else Arrangement.Center,
                horizontalAlignment = Alignment.End,
                modifier = Modifier.height(120.dp).padding(start = 8.dp).clearAndSetSemantics {},
              ) {
                Text(short(high.toLong()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (high > low) Text(short(low.toLong()), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
              }
            }
            val labelStyle = MaterialTheme.typography.labelSmall
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                Text(weeks.first().start.format(shortDate), style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(weeks.last().start.format(shortDate), style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            note(dateFormat)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** "Week of Dec 7, 2026"; the one that is not over: "This week so far". */
@Composable
private fun weekName(monday: LocalDate, today: LocalDate, format: DateTimeFormatter): String =
    if (ReadingStats.isThisWeek(monday, today)) stringResource(Res.string.stats_this_week) else stringResource(Res.string.stats_week_of, monday.format(format))

@Composable
private fun cards(count: Long): String = pluralStringResource(Res.plurals.stats_cards, count.toInt(), count.toInt())

/** Half a line of the scale's labels. */
private val SCALE_INSET = 8.dp

/** Reading speed per week. */
@Composable
private fun SpeedTrend(weeks: List<WeekValue>, shortDate: DateTimeFormatter, today: LocalDate) = WeekTrend(
    today = today,
    title = stringResource(Res.string.stats_speed_trend, ReadingStats.TREND_WEEKS),
    empty = stringResource(Res.string.stats_speed_trend_empty),
    weeks = weeks,
    shortDate = shortDate,
    full = { speed(it) },
    short = ::number,
    note = { dateFormat ->
        highestWeek(weeks)?.let {
            stringResource(Res.string.stats_chart_highest, weekName(it.start, today, dateFormat), speed(it.value ?: 0L))
        }
    },
)

/** How often words are looked up, per week: what falls as reading gets easier. */
@Composable
private fun LookupTrend(weeks: List<WeekValue>, shortDate: DateTimeFormatter, today: LocalDate) {
    if (weeks.count { it.value != null } < 2) return
    WeekTrend(
        today = today,
        title = stringResource(Res.string.stats_lookup_trend, ReadingStats.TREND_WEEKS),
        empty = "",
        weeks = weeks,
        shortDate = shortDate,
        full = { stringResource(Res.string.stats_lookup_rate, tenths(it)) },
        short = ::tenths,
        note = { dateFormat ->
            lowestWeek(weeks)?.let {
                stringResource(Res.string.stats_chart_lowest, weekName(it.start, today, dateFormat), tenths(it.value ?: 0L))
            }
        },
    )
}

/** Tenths as a number with one decimal place: 22 is "2.2". */
internal fun tenths(value: Long): String = NumberFormat.getNumberInstance().apply { minimumFractionDigits = 1; maximumFractionDigits = 1 }.format(value / 10.0)

/** The week [WeekTrend] shows: [selected] if it has a value, else the latest week with one; -1 if none has. */
fun speedSelection(weeks: List<WeekValue>, selected: Int): Int =
    if (weeks.getOrNull(selected)?.value != null) selected else weeks.indexOfLast { it.value != null }

/** A bar standing on the baseline, its top corners rounded by 4 dp. */
private fun DrawScope.roundedTopBar(left: Float, width: Float, height: Float, color: Brush) {
    val radius = minOf(4.dp.toPx(), width / 2, height)
    val top = size.height - height
    val path = Path().apply {
        addRoundRect(
            RoundRect(
                left = left,
                top = top,
                right = left + width,
                bottom = size.height,
                topLeftCornerRadius = CornerRadius(radius),
                topRightCornerRadius = CornerRadius(radius),
                bottomLeftCornerRadius = CornerRadius.Zero,
                bottomRightCornerRadius = CornerRadius.Zero,
            ),
        )
    }
    drawPath(path, color)
}

/** "2 h 15 min", "45 min", "under a minute". */
@Composable
fun duration(seconds: Long): String {
    val minutes = seconds / 60
    return when {
        seconds == 0L -> stringResource(Res.string.stats_no_time)
        minutes == 0L -> stringResource(Res.string.stats_under_a_minute)
        minutes < 60 -> stringResource(Res.string.stats_minutes, minutes)
        else -> stringResource(Res.string.stats_hours_minutes, minutes / 60, minutes % 60)
    }
}

/** [duration] outside of a composition, for a message. */
suspend fun durationOf(seconds: Long): String {
    val minutes = seconds / 60
    return when {
        minutes == 0L -> getString(Res.string.stats_under_a_minute)
        minutes < 60 -> getString(Res.string.stats_minutes, minutes)
        else -> getString(Res.string.stats_hours_minutes, minutes / 60, minutes % 60)
    }
}

@Composable
fun characters(count: Long): String =
    pluralStringResource(Res.plurals.stats_characters, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), number(count))

@Composable
fun speed(charactersPerHour: Long): String = stringResource(Res.string.stats_speed_value, number(charactersPerHour))

fun number(value: Long): String = NumberFormat.getIntegerInstance().format(value)

/** Shown for a figure that has no value yet (no speed before any reading); [spokenValue] reads it as words. */
const val NO_VALUE = "\u2013"

/**
 * What a screen reader says for a figure tile, as one stop: "Speed, 3,000, per hour"; [none] ("No data yet")
 * for [NO_VALUE] instead of "en dash".
 */
fun tileDescription(label: String, value: String, detail: String?, none: String): String =
    listOfNotNull(label, if (value == NO_VALUE) none else value, detail).joinToString(", ")
