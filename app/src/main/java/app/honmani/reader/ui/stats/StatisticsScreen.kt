package app.honmani.reader.ui.stats

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.TextAutoSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.R
import app.honmani.reader.data.stats.ReadingStats
import app.honmani.reader.data.stats.DayTotal
import app.honmani.reader.data.stats.PeriodSummary
import app.honmani.reader.data.stats.StatsPeriod
import app.honmani.reader.data.stats.StreakNote
import app.honmani.reader.data.stats.TodayHint
import app.honmani.reader.data.stats.WeekSpeed
import app.honmani.reader.ui.InfoButton
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.rememberHaptics
import app.honmani.reader.ui.InfoDialog
import app.honmani.reader.ui.mediumDateFormat

import java.text.NumberFormat
import android.text.format.DateFormat
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Reading statistics over all books, for the period picked at the top: today (per book), the
 * last 7 days (per day) or all time (per week, with the reading speed's trend). In the Progress
 * tab.
 */
@Composable
fun StatisticsContent(
    modifier: Modifier = Modifier,
    onOpenLibrary: () -> Unit = {},
    viewModel: StatisticsViewModel = viewModel(factory = StatisticsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val period by viewModel.period.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val csvFileName = stringResource(R.string.csv_stats_file_name)
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportCsv(uri.toString())
    }
    LaunchedEffect(viewModel) {
        viewModel.exported.collect { worked ->
            Toast.makeText(
                context,
                if (worked) R.string.csv_stats_exported else R.string.csv_stats_failed,
                Toast.LENGTH_LONG,
            ).show()
        }
    }
    val shareTitle = stringResource(R.string.refold_share)
    var refoldDialog by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.refold.collect { event ->
            when (event) {
                is StatisticsViewModel.RefoldEvent.Ready -> {
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("text/csv")
                        .putExtra(Intent.EXTRA_STREAM, Uri.parse(event.uri))
                        .putExtra(Intent.EXTRA_TITLE, event.name)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    context.startActivity(Intent.createChooser(send, shareTitle))
                }
                StatisticsViewModel.RefoldEvent.NoReading ->
                    Toast.makeText(context, R.string.refold_nothing, Toast.LENGTH_LONG).show()
                StatisticsViewModel.RefoldEvent.Failed ->
                    Toast.makeText(context, R.string.refold_failed, Toast.LENGTH_LONG).show()
            }
        }
    }
    var explaining by rememberSaveable { mutableStateOf(false) }
    if (explaining) {
        InfoDialog(stringResource(R.string.stats_title), stringResource(R.string.stats_how), onDismiss = { explaining = false })
    }
    if (refoldDialog) {
        RefoldDialog(viewModel, onDismiss = { refoldDialog = false })
    }
    Column(modifier = modifier.fillMaxSize()) {
        PeriodPicker(period, viewModel::setPeriod)
        val current = state ?: return@Column
        val summary = current.summary
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            if (!summary.anyReading) {
                Text(
                    text = stringResource(R.string.stats_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = onOpenLibrary) { Text(stringResource(R.string.stats_open_library)) }
            }
            Headline(summary, onInfo = { explaining = true })
            Tiles(current)
            when (summary.period) {
                StatsPeriod.TODAY -> BooksToday(summary.books, current.titles)
                StatsPeriod.WEEK -> {
                    // The order of day and month is the language's, not a fixed European one.
                    val locale = LocalLocale.current.platformLocale
                    val dayFormat = remember(locale) {
                        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale)
                    }
                    val weekdayFormat = remember(locale) { DateTimeFormatter.ofPattern("EEE", locale) }
                    BarChart(
                        title = stringResource(R.string.stats_day_chart),
                        bars = summary.chart,
                        label = { it.day.format(dayFormat) },
                        axis = ChartAxis.EveryBar { it.day.format(weekdayFormat) },
                    )
                }
                StatsPeriod.ALL -> {
                    val locale = LocalLocale.current.platformLocale
                    val shortDate = remember(locale) {
                        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMd"), locale)
                    }
                    SpeedTrend(summary.speedTrend, shortDate)
                    val dateFormat = remember { mediumDateFormat() }
                    BarChart(
                        title = stringResource(R.string.stats_week_chart, ReadingStats.TREND_WEEKS),
                        bars = summary.chart,
                        label = { stringResource(R.string.stats_week_of, it.day.format(dateFormat)) },
                        axis = ChartAxis.Ends { it.day.format(shortDate) },
                    )
                }
            }
            ExportSection(onCsv = { exportCsv.launch(csvFileName) }, onRefold = { refoldDialog = true })
        }
    }
}

/** "Export for Refold": what the file holds and the two ways to export (reading not exported before, or everything again). */
@Composable
private fun RefoldDialog(viewModel: StatisticsViewModel, onDismiss: () -> Unit) {
    var info by remember { mutableStateOf<StatisticsViewModel.RefoldInfo?>(null) }
    LaunchedEffect(viewModel) { info = viewModel.refoldInfo() }
    val dateFormat = remember { mediumDateFormat() }
    val current = info
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.refold_export)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(stringResource(R.string.refold_detail))
                Text(stringResource(R.string.refold_again_warning), style = MaterialTheme.typography.bodySmall)
                if (current != null) {
                    val last = current.lastExport
                    val status = buildList {
                        add(if (last == null) stringResource(R.string.refold_never) else stringResource(R.string.refold_last, last.format(dateFormat)))
                        if (current.newRows == 0) add(stringResource(R.string.refold_nothing))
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
                    onClick = {
                        viewModel.exportRefold(again = false)
                        onDismiss()
                    },
                ) {
                    val rows = current?.newRows ?: 0
                    Text(pluralStringResource(R.plurals.refold_new, rows, rows))
                }
                TextButton(
                    enabled = current != null,
                    onClick = {
                        viewModel.exportRefold(again = true)
                        onDismiss()
                    },
                ) { Text(stringResource(R.string.refold_all)) }
                TextButton(onClick = onDismiss) { Text(stringResource(android.R.string.cancel)) }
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
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        StatsPeriod.entries.forEachIndexed { index, entry ->
            SegmentedButton(
                selected = entry == period,
                onClick = { onPick(entry) },
                shape = SegmentedButtonDefaults.itemShape(index, StatsPeriod.entries.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primary,
                    activeContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                // No check mark (the fill shows the choice) and two lines at a large font, not "Last 7 d…".
                icon = {},
                label = { Text(periodName(entry), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center) },
            )
        }
    }
}

@Composable
private fun periodName(period: StatsPeriod) = stringResource(
    when (period) {
        StatsPeriod.TODAY -> R.string.stats_today
        StatsPeriod.WEEK -> R.string.stats_week
        StatsPeriod.ALL -> R.string.stats_total
    },
)

/** The period's reading time, large (the info icon explains how time and characters are counted), with the characters read. */
@Composable
private fun Headline(summary: PeriodSummary, onInfo: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                InfoButton(stringResource(R.string.stats_title), onClick = onInfo)
            }
            Text(duration(summary.seconds), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Text(characters(summary.characters), style = MaterialTheme.typography.titleMedium)
            when (val hint = TodayHint.of(summary)) {
                is TodayHint.KeepStreak -> stringResource(R.string.stats_keep_streak, hint.days)
                is TodayHint.Yesterday -> stringResource(R.string.stats_yesterday, duration(hint.seconds))
                null -> null
            }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (summary.listenSeconds > 0) {
                Text(
                    stringResource(R.string.stats_with_audio, duration(summary.listenSeconds)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "Export": two equal cards, reading per day as a spreadsheet file and the Refold export. */
@Composable
private fun ExportSection(onCsv: () -> Unit, onRefold: () -> Unit) {
    Text(
        stringResource(R.string.stats_export),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
        ExportCard(
            R.drawable.ic_table,
            stringResource(R.string.csv_stats_export_card),
            stringResource(R.string.stats_export_csv_note),
            onCsv,
            Modifier.weight(1f).fillMaxHeight(),
        )
        ExportCard(
            R.drawable.ic_refold,
            stringResource(R.string.refold_export_card),
            stringResource(R.string.stats_export_refold_note),
            onRefold,
            Modifier.weight(1f).fillMaxHeight(),
        )
    }
}

@Composable
private fun ExportCard(icon: Int, title: String, note: String, onClick: () -> Unit, modifier: Modifier) {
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
    val speedLabel = stringResource(if (summary.period == StatsPeriod.ALL) R.string.stats_speed_recent else R.string.stats_speed)
    val speedTile: @Composable (Modifier) -> Unit = { modifier ->
        val speedValue = summary.charactersPerHour
        val speedDetail = if (speedValue != null) {
            listOfNotNull(stringResource(R.string.book_per_hour), comparison(summary)).joinToString("\n")
        } else {
            null
        }
        StatTile(
            label = speedLabel,
            value = speedValue?.let { number(it) } ?: NO_VALUE,
            detail = speedDetail,
            modifier = modifier,
        )
    }
    val second: @Composable (Modifier) -> Unit = { modifier ->
        if (summary.period == StatsPeriod.TODAY) {
            val note = when (val streakNote = StreakNote.of(summary.streak, summary.bestStreak)) {
                is StreakNote.Longest -> pluralStringResource(R.plurals.stats_best_streak, streakNote.days, streakNote.days)
                StreakNote.OnRecord -> stringResource(R.string.stats_best_streak_now)
                null -> null
            }
            StatTile(
                label = stringResource(R.string.stats_streak),
                value = pluralStringResource(R.plurals.stats_days, summary.streak, summary.streak),
                detail = note,
                modifier = modifier,
            )
        } else {
            StatTile(
                label = stringResource(R.string.stats_days_read),
                value = if (summary.period == StatsPeriod.WEEK) {
                    stringResource(R.string.stats_days_of_week, summary.daysRead)
                } else {
                    number(summary.daysRead.toLong())
                },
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
            label = stringResource(R.string.stats_lookups),
            value = number(state.lookups.toLong()),
            modifier = Modifier.weight(1f).fillMaxHeight(),
        )
        StatTile(
            label = stringResource(R.string.stats_books_finished),
            value = number(state.booksFinished.toLong()),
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
            StatsPeriod.TODAY -> R.string.stats_vs_last_week
            StatsPeriod.WEEK -> R.string.stats_vs_week_before
            StatsPeriod.ALL -> R.string.stats_vs_start
        },
    )
    val percent = ((now - before) * 100.0 / before).roundToInt()
    return when {
        percent > 0 -> stringResource(R.string.stats_faster, percent, span)
        percent < 0 -> stringResource(R.string.stats_slower, -percent, span)
        else -> stringResource(R.string.stats_same_speed, span)
    }
}

/** A headline number with its label and an optional second line; [compact] is smaller and drops the second line. */
@Composable
internal fun StatTile(label: String, value: String, modifier: Modifier = Modifier, detail: String? = null, compact: Boolean = false) {
    val description = tileDescription(label, value, detail.takeIf { !compact }, stringResource(R.string.no_value_description))
    Card(
        modifier = modifier.clearAndSetSemantics { contentDescription = description },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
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

/** Today's reading per book. */
@Composable
private fun BooksToday(books: List<Pair<Long, DayTotal>>, titles: Map<Long, String>) {
    if (books.isEmpty()) return
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Text(
                stringResource(R.string.stats_books_today),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            for ((bookId, total) in books) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Text(
                        titles[bookId] ?: stringResource(R.string.stats_removed_book),
                        style = MaterialTheme.typography.bodyLarge.ja(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${duration(total.seconds)} · ${characters(total.characters)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Minutes read per bar: thin bars in the accent colour from a quiet baseline; tapping a bar
 * shows its [label] and values above the chart (the latest bar's by default).
 */
@Composable
private fun BarChart(title: String, bars: List<DayTotal>, label: @Composable (DayTotal) -> String, axis: ChartAxis) {
    if (bars.isEmpty()) return
    var selected by rememberSaveable(bars.size) { mutableStateOf(bars.lastIndex) }
    val bar = bars[selected.coerceIn(bars.indices)]
    val color = MaterialTheme.colorScheme.primary
    val baseline = MaterialTheme.colorScheme.outlineVariant
    val readout = "${label(bar)} · ${duration(bar.seconds)} · ${characters(bar.characters)}"
    val description = pluralStringResource(R.plurals.stats_chart_description, bars.size, title, bars.size)
    val previousLabel = stringResource(R.string.stats_chart_previous)
    val nextLabel = stringResource(R.string.stats_chart_next)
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
            val maxMinutes = bars.maxOf { it.seconds / 60f }.coerceAtLeast(1f)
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
                    val height = size.height * (total.seconds / 60f) / maxMinutes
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
                        val barColor = if (i == selected) color else color.copy(alpha = 0.55f)
                        roundedTopBar(left, width, barHeight, barColor)
                    }
                }
                drawLine(baseline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
            }
            // The bars say nothing about which day or week they are: the labels do, and the line below the totals.
            AxisLabels(bars, axis)
            val summary = barSummary(bars)
            val highest = summary.highest
            val totals = listOfNotNull(
                stringResource(R.string.stats_chart_total, duration(summary.totalSeconds)),
                highest?.let { stringResource(R.string.stats_chart_highest, label(it), duration(it.seconds)) },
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
private fun AxisLabels(bars: List<DayTotal>, axis: ChartAxis) {
    val style = MaterialTheme.typography.labelSmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    when (axis) {
        is ChartAxis.EveryBar -> Row(modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            for (bar in bars) {
                // One line that shrinks at a large font rather than wrapping a day name.
                Text(
                    axis.label(bar),
                    style = style,
                    color = color,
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
 * Reading speed per week as a line, so improvement shows; weeks with too little reading are
 * gaps. Tapping a point shows its week and speed (the latest by default).
 */
@Composable
private fun SpeedTrend(weeks: List<WeekSpeed>, shortDate: DateTimeFormatter) {
    val measured = weeks.withIndex().filter { it.value.charactersPerHour != null }
    var selected by rememberSaveable(weeks.size) { mutableStateOf(measured.lastOrNull()?.index ?: -1) }
    // A saved choice that has no speed (none measured when it was saved) falls back to the latest.
    val shown = speedSelection(weeks, selected)
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val dateFormat = remember { mediumDateFormat() }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.stats_speed_trend, ReadingStats.TREND_WEEKS),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val week = weeks.getOrNull(shown)
            val weekSpeed = week?.charactersPerHour
            if (week == null || weekSpeed == null) {
                Text(
                    stringResource(R.string.stats_speed_trend_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            val readout = "${stringResource(R.string.stats_week_of, week.start.format(dateFormat))} · ${speed(weekSpeed)}"
            val description = pluralStringResource(
                R.plurals.stats_chart_description,
                measured.size,
                stringResource(R.string.stats_speed_trend, ReadingStats.TREND_WEEKS),
                measured.size,
            )
            val previousLabel = stringResource(R.string.stats_chart_previous)
            val nextLabel = stringResource(R.string.stats_chart_next)
            Text(
                readout,
                style = MaterialTheme.typography.bodyMedium,
                // The chart below says it (its state); TalkBack would read it twice.
                modifier = Modifier.clearAndSetSemantics {},
            )
            val haptics = rememberHaptics()
            val values = measured.map { it.value.charactersPerHour!!.toFloat() }
            // Some room above and below, so a flat line sits in the middle.
            val low = values.min() * 0.9f
            val high = (values.max() * 1.1f).coerceAtLeast(low + 1f)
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
                    y = size.height * (1 - (value - low) / (high - low)),
                )
                drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 1.dp.toPx())
                var previous: Offset? = null
                var previousIndex = -2
                for ((index, value) in measured) {
                    val here = point(index, value.charactersPerHour!!.toFloat())
                    // Consecutive weeks are joined; a gap stays a gap.
                    if (previous != null && index == previousIndex + 1) {
                        drawLine(color, previous, here, strokeWidth = 2.dp.toPx())
                    }
                    previous = here
                    previousIndex = index
                }
                for ((index, value) in measured) {
                    val here = point(index, value.charactersPerHour!!.toFloat())
                    drawCircle(color, radius = if (index == shown) 5.dp.toPx() else 3.dp.toPx(), center = here)
                }
            }
            val labelStyle = MaterialTheme.typography.labelSmall
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().clearAndSetSemantics {}) {
                Text(weeks.first().start.format(shortDate), style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(weeks.last().start.format(shortDate), style = labelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            fastestWeek(weeks)?.let { fastest ->
                Text(
                    stringResource(
                        R.string.stats_chart_highest,
                        stringResource(R.string.stats_week_of, fastest.start.format(dateFormat)),
                        speed(fastest.charactersPerHour ?: 0L),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** The week [SpeedTrend] shows: [selected] if it has a speed, else the latest week with one; -1 if none has. */
internal fun speedSelection(weeks: List<WeekSpeed>, selected: Int): Int =
    if (weeks.getOrNull(selected)?.charactersPerHour != null) selected else weeks.indexOfLast { it.charactersPerHour != null }

/** A bar standing on the baseline, its top corners rounded by 4 dp. */
private fun DrawScope.roundedTopBar(left: Float, width: Float, height: Float, color: Color) {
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
internal fun duration(seconds: Long): String {
    val minutes = seconds / 60
    return when {
        seconds == 0L -> stringResource(R.string.stats_no_time)
        minutes == 0L -> stringResource(R.string.stats_under_a_minute)
        minutes < 60 -> stringResource(R.string.stats_minutes, minutes)
        else -> stringResource(R.string.stats_hours_minutes, minutes / 60, minutes % 60)
    }
}

@Composable
internal fun characters(count: Long): String =
    pluralStringResource(R.plurals.stats_characters, count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), number(count))

@Composable
internal fun speed(charactersPerHour: Long): String = stringResource(R.string.stats_speed_value, number(charactersPerHour))

internal fun number(value: Long): String = NumberFormat.getIntegerInstance().format(value)

/** Shown for a figure that has no value yet (no speed before any reading); [spokenValue] reads it as words. */
internal const val NO_VALUE = "\u2013"

/**
 * What a screen reader says for a figure tile, as one stop: "Speed, 3,000, per hour"; [none] ("No data yet")
 * for [NO_VALUE] instead of "en dash".
 */
internal fun tileDescription(label: String, value: String, detail: String?, none: String): String =
    listOfNotNull(label, if (value == NO_VALUE) none else value, detail).joinToString(", ")
