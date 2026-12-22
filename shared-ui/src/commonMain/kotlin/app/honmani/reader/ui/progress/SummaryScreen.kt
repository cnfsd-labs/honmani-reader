package app.honmani.reader.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.stats.ReadingSummary
import app.honmani.reader.data.stats.SummaryPeriod
import app.honmani.reader.data.stats.SummarySpan
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.localizedDateFormat
import app.honmani.reader.sharedui.platform.toPng
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.summary_books
import app.honmani.reader.sharedui.resources.summary_busiest
import app.honmani.reader.sharedui.resources.summary_busiest_value
import app.honmani.reader.sharedui.resources.summary_characters
import app.honmani.reader.sharedui.resources.summary_close
import app.honmani.reader.sharedui.resources.summary_footer
import app.honmani.reader.sharedui.resources.summary_level
import app.honmani.reader.sharedui.resources.summary_level_change
import app.honmani.reader.sharedui.resources.summary_lookups
import app.honmani.reader.sharedui.resources.summary_month
import app.honmani.reader.sharedui.resources.summary_new_words
import app.honmani.reader.sharedui.resources.summary_next
import app.honmani.reader.sharedui.resources.summary_nothing
import app.honmani.reader.sharedui.resources.summary_previous
import app.honmani.reader.sharedui.resources.summary_share
import app.honmani.reader.sharedui.resources.summary_share_failed
import app.honmani.reader.sharedui.resources.summary_streak
import app.honmani.reader.sharedui.resources.summary_streak_days
import app.honmani.reader.sharedui.resources.summary_time
import app.honmani.reader.sharedui.resources.summary_title
import app.honmani.reader.sharedui.resources.summary_top_word
import app.honmani.reader.sharedui.resources.summary_words_learned
import app.honmani.reader.sharedui.resources.summary_year
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.ja
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** The reading summary of a month or a year, full screen, with a share button that sends it as a picture. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryDialog(
    onDismiss: () -> Unit,
    viewModel: SummaryViewModel = viewModel(factory = SummaryViewModel.factory(LocalHonmaniContainer.current)),
) {
    val period by viewModel.period.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val actions = LocalPlatformActions.current
    val container = LocalHonmaniContainer.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                HonmaniTopAppBar(
                    title = stringResource(Res.string.summary_title),
                    onBack = onDismiss,
                    backDescription = stringResource(Res.string.summary_close),
                    actions = {
                        IconButton(
                            enabled = canShare(summary, period),
                            onClick = {
                                scope.launch {
                                    try {
                                        val picture = layer.toImageBitmap()
                                        val file = withContext(Dispatchers.IO) {
                                            File.createTempFile("honmani-summary-", ".png").apply { writeBytes(picture.toPng()) }
                                        }
                                        actions.shareOrSaveFile(file, "image/png", "honmani-summary.png")
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        container.showMessage(getString(Res.string.summary_share_failed))
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = stringResource(Res.string.summary_share))
                        }
                    },
                )
            },
        ) { padding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SummarySpan.entries.forEachIndexed { index, span ->
                        SegmentedButton(
                            selected = period.span == span,
                            onClick = { viewModel.span(span) },
                            shape = SegmentedButtonDefaults.itemShape(index, SummarySpan.entries.size),
                        ) {
                            Text(stringResource(if (span == SummarySpan.MONTH) Res.string.summary_month else Res.string.summary_year))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = viewModel::previous) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(Res.string.summary_previous))
                    }
                    Text(
                        periodName(period),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                    IconButton(onClick = viewModel::next, enabled = period.hasNext(viewModel.today)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(Res.string.summary_next))
                    }
                }
                val current = summary
                if (current != null && current.period == period) {
                    // What the share button sends: recorded into a layer as it is drawn.
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            },
                    ) {
                        SummaryCard(current)
                    }
                }
            }
        }
    }
}

/** Share only the summary of the period shown, never one still on screen while the next loads. */
fun canShare(summary: ReadingSummary?, shown: SummaryPeriod): Boolean =
    summary != null && summary.period == shown && summary.anyReading

@Composable
private fun periodName(period: SummaryPeriod): String = when (period.span) {
    SummarySpan.MONTH -> monthName(period.start, LocalLocale.current.platformLocale)
    SummarySpan.YEAR -> period.start.year.toString()
}

/** "December 2026" on an English phone, "2026年12月" on a Japanese one: the locale's own month-and-year pattern. */
fun monthName(day: LocalDate, locale: Locale): String =
    day.format(localizedDateFormat(locale, "MMMMyyyy"))

/** The figures of [summary]; also the picture that is shared, so it names the period and the app. */
@Composable
private fun SummaryCard(summary: ReadingSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(20.dp)) {
        Text(stringResource(Res.string.summary_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(periodName(summary.period), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        HorizontalDivider()
        if (!summary.anyReading) {
            Text(stringResource(Res.string.summary_nothing), style = MaterialTheme.typography.bodyMedium)
        } else {
            Figure(Res.string.summary_time, duration(summary.seconds))
            Figure(Res.string.summary_characters, characters(summary.characters))
            Figure(Res.string.summary_books, number(summary.booksFinished.toLong()))
            Figure(Res.string.summary_new_words, number(summary.newWords.toLong()))
            Figure(Res.string.summary_words_learned, number(summary.wordsLearned.toLong()))
            summary.topLookup?.let { top ->
                val word = if (top.reading.isEmpty() || top.reading == top.expression) top.expression else "${top.expression}【${top.reading}】"
                Figure(Res.string.summary_top_word, pluralStringResource(Res.plurals.summary_lookups, top.count, word, top.count))
            }
            if (summary.bestStreak > 0) {
                Figure(Res.string.summary_streak, pluralStringResource(Res.plurals.summary_streak_days, summary.bestStreak, summary.bestStreak))
            }
            Figure(
                Res.string.summary_level,
                if (summary.levelAfter != summary.levelBefore) {
                    stringResource(Res.string.summary_level_change, summary.levelBefore, summary.levelAfter)
                } else {
                    summary.levelAfter.toString()
                },
            )
            summary.busiestDay?.let { day ->
                Figure(
                    Res.string.summary_busiest,
                    stringResource(Res.string.summary_busiest_value, day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), duration(summary.busiestSeconds)),
                )
            }
        }
        HorizontalDivider()
        Text(stringResource(Res.string.summary_footer), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Figure(label: StringResource, value: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.ja(),
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}
