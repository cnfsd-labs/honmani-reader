package app.honmani.reader.sharedui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.export.CsvExports
import app.honmani.reader.data.export.RefoldExport
import app.honmani.reader.data.stats.ReadingGoal
import app.honmani.reader.data.stats.ReadingStats
import app.honmani.reader.data.stats.StatsPeriod
import app.honmani.reader.data.stats.dayTotals
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.csv_stats_export_card
import app.honmani.reader.sharedui.resources.nav_progress
import app.honmani.reader.sharedui.resources.refold_export_card
import app.honmani.reader.sharedui.resources.stats_export
import app.honmani.reader.sharedui.resources.stats_export_csv_note
import app.honmani.reader.sharedui.resources.stats_export_refold_note
import app.honmani.reader.sharedui.resources.stats_goal_title
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource

/**
 * Shared Progress & Reading Statistics screen.
 *
 * Reads all rows from `ReadingDao` (automatically including manga reading recorded via negative
 * `mangaStatsBookId`), computes streaks, daily goal progress, speed, and provides CSV/Refold export.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SharedProgressScreen(
    modifier: Modifier = Modifier,
) {
    val container = LocalHonmaniContainer.current
    val actions = LocalPlatformActions.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var period by rememberSaveable { mutableStateOf(StatsPeriod.TODAY) }

    val readingRows by container.readingDao.observeAll().collectAsState(initial = emptyList())
    val books by container.bookDao.observeAll().collectAsState(initial = emptyList())
    val today by container.dayClock.days().collectAsState(initial = container.dayClock.today())
    val goalEnabled by container.readingGoalSettings.enabled.collectAsState()
    val goalMinutes by container.readingGoalSettings.minutes.collectAsState()

    val summary = remember(readingRows, today, period) {
        ReadingStats.period(readingRows, today, period)
    }
    val todaySummary = remember(readingRows, today) {
        ReadingStats.period(readingRows, today, StatsPeriod.TODAY)
    }
    val allSummary = remember(readingRows, today) {
        ReadingStats.period(readingRows, today, StatsPeriod.ALL)
    }
    val goalProgress = remember(readingRows, today, goalMinutes, goalEnabled) {
        if (goalEnabled) ReadingGoal.progress(readingRows, today, goalMinutes) else null
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(title = { Text(stringResource(Res.string.nav_progress)) })
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "period_selector") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf(
                        StatsPeriod.TODAY to "Today",
                        StatsPeriod.WEEK to "7 days",
                        StatsPeriod.ALL to "All time",
                    ).forEachIndexed { idx, (p, label) ->
                        SegmentedButton(
                            selected = period == p,
                            onClick = { period = p },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                        ) {
                            Text(label)
                        }
                    }
                }
            }

            item(key = "streak_and_today") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatCard(
                        title = "Reading streak",
                        value = "${summary.streak}d",
                        subtitle = "Best: ${summary.bestStreak}d",
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        title = "Today",
                        value = formatDuration(todaySummary.seconds),
                        subtitle = "${formatCount(todaySummary.characters)} chars",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item(key = "period_totals") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    StatCard(
                        title = when (period) {
                            StatsPeriod.TODAY -> "Time today"
                            StatsPeriod.WEEK -> "Last 7 days"
                            StatsPeriod.ALL -> "Total time"
                        },
                        value = formatDuration(summary.seconds),
                        subtitle = if (summary.daysRead == 1) "1 reading day" else "${summary.daysRead} reading days",
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        title = "Characters",
                        value = formatCount(summary.characters),
                        subtitle = summary.charactersPerHour?.let { "${formatCount(it)} / hr" } ?: "All time: ${formatCount(allSummary.characters)}",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            item(key = "daily_goal") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(Res.string.stats_goal_title),
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Switch(
                                checked = goalEnabled,
                                onCheckedChange = { container.readingGoalSettings.setEnabled(it) },
                            )
                        }
                        if (goalProgress != null) {
                            val minsToday = (goalProgress.secondsToday / 60L).toInt()
                            Text(
                                text = if (goalProgress.met) {
                                    "Goal met · $minsToday of ${goalProgress.goalMinutes} min"
                                } else {
                                    "$minsToday of ${goalProgress.goalMinutes} min today"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            LinearProgressIndicator(
                                progress = { goalProgress.fraction },
                                modifier = Modifier.fillMaxWidth(),
                                drawStopIndicator = {},
                            )
                            Text(
                                text = "Goal streak: ${goalProgress.streak}d (best ${goalProgress.bestStreak}d)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ReadingGoal.PRESETS.forEach { preset ->
                                    FilterChip(
                                        selected = goalMinutes == preset,
                                        onClick = { container.readingGoalSettings.setMinutes(preset) },
                                        label = { Text("${preset}m") },
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (summary.chart.isNotEmpty()) {
                item(key = "recent_bars") {
                    val maxSeconds = (summary.chart.maxOfOrNull { it.seconds } ?: 1L).coerceAtLeast(1L)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Activity", style = MaterialTheme.typography.titleSmall)
                            summary.chart.takeLast(7).forEach { bar ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = bar.day.toString().takeLast(5),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    LinearProgressIndicator(
                                        progress = { (bar.seconds.toFloat() / maxSeconds.toFloat()).coerceIn(0f, 1f) },
                                        modifier = Modifier.weight(1f),
                                        drawStopIndicator = {},
                                    )
                                    Text(
                                        text = formatDuration(bar.seconds),
                                        style = MaterialTheme.typography.labelSmall,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item(key = "exports") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = stringResource(Res.string.stats_export),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = stringResource(Res.string.stats_export_csv_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val file = withContext(Dispatchers.IO) {
                                        val csv = CsvExports.reading(readingRows.dayTotals().values.toList())
                                        File.createTempFile("honmani-reading-", ".csv").apply { writeText(csv) }
                                    }
                                    actions.shareOrSaveFile(file, "text/csv", "honmani-reading.csv")
                                }
                            },
                            enabled = readingRows.isNotEmpty(),
                        ) {
                            Text(stringResource(Res.string.csv_stats_export_card))
                        }

                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(Res.string.stats_export_refold_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    val result = withContext(Dispatchers.IO) {
                                        val titles = books.associate { it.id to it.title }
                                        RefoldExport.build(readingRows, titles)
                                    }
                                    if (result.rows == 0) {
                                        snackbarHostState.showSnackbar("No new reading time to export for Refold.")
                                    } else {
                                        val file = withContext(Dispatchers.IO) {
                                            File.createTempFile("honmani-refold-", ".csv").apply { writeText(result.csv) }
                                        }
                                        // Cancelled: the time stays in the next export.
                                        if (actions.shareOrSaveFile(file, "text/csv", "honmani-refold.csv")) {
                                            withContext(Dispatchers.IO) {
                                                container.readingDao.markRefoldExported(result.marks)
                                            }
                                        }
                                    }
                                }
                            },
                            enabled = readingRows.isNotEmpty(),
                        ) {
                            Text(stringResource(Res.string.refold_export_card))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatDuration(seconds: Long): String {
    val totalMins = (seconds / 60L).coerceAtLeast(0L)
    val hours = totalMins / 60L
    val mins = totalMins % 60L
    return when {
        hours > 0L -> "${hours}h ${mins}m"
        totalMins > 0L -> "${totalMins}m"
        seconds > 0L -> "<1m"
        else -> "0m"
    }
}

private fun formatCount(count: Long): String = "%,d".format(count)
