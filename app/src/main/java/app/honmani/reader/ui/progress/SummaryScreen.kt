package app.honmani.reader.ui.progress

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.R
import app.honmani.reader.data.export.writeSharePng
import app.honmani.reader.data.stats.ReadingSummary
import app.honmani.reader.data.stats.SummaryPeriod
import app.honmani.reader.data.stats.SummarySpan
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import android.text.format.DateFormat
import androidx.compose.ui.platform.LocalConfiguration
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.time.format.FormatStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** The reading summary of a month or a year, full screen, with a share button that sends it as a picture. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SummaryDialog(
    onDismiss: () -> Unit,
    viewModel: SummaryViewModel = viewModel(factory = SummaryViewModel.Factory),
) {
    val period by viewModel.period.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val shareTitle = stringResource(R.string.summary_share_title)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(stringResource(R.string.summary_title)) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.summary_close))
                        }
                    },
                    actions = {
                        IconButton(
                            enabled = canShare(summary, period),
                            onClick = {
                                scope.launch {
                                    try {
                                        val bitmap = layer.toImageBitmap().asAndroidBitmap()
                                        val uri = Uri.parse(writeSharePng(context, "summary", "honmani-summary.png", bitmap))
                                        val send = Intent(Intent.ACTION_SEND)
                                            .setType("image/png")
                                            .putExtra(Intent.EXTRA_STREAM, uri)
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        // ClipData lets the share sheet show the picture as its preview.
                                        send.clipData = ClipData.newRawUri(null, uri)
                                        context.startActivity(Intent.createChooser(send, shareTitle))
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        Toast.makeText(context, R.string.summary_share_failed, Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = stringResource(R.string.summary_share))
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
                            Text(stringResource(if (span == SummarySpan.MONTH) R.string.summary_month else R.string.summary_year))
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    IconButton(onClick = viewModel::previous) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.summary_previous))
                    }
                    Text(
                        periodName(period),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                    IconButton(onClick = viewModel::next, enabled = period.hasNext(viewModel.today)) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.summary_next))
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
internal fun canShare(summary: ReadingSummary?, shown: SummaryPeriod): Boolean =
    summary != null && summary.period == shown && summary.anyReading

@Composable
private fun periodName(period: SummaryPeriod): String = when (period.span) {
    SummarySpan.MONTH -> monthName(period.start, LocalConfiguration.current.locales[0])
    SummarySpan.YEAR -> period.start.year.toString()
}

/** "December 2026" on an English phone, "2026年12月" on a Japanese one: the locale's own month-and-year pattern. */
internal fun monthName(day: LocalDate, locale: Locale): String =
    day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "MMMMyyyy"), locale))

/** The figures of [summary]; also the picture that is shared, so it names the period and the app. */
@Composable
private fun SummaryCard(summary: ReadingSummary) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(20.dp)) {
        Text(stringResource(R.string.summary_title), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(periodName(summary.period), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        HorizontalDivider()
        if (!summary.anyReading) {
            Text(stringResource(R.string.summary_nothing), style = MaterialTheme.typography.bodyMedium)
        } else {
            Figure(R.string.summary_time, duration(summary.seconds))
            Figure(R.string.summary_characters, characters(summary.characters))
            Figure(R.string.summary_books, number(summary.booksFinished.toLong()))
            Figure(R.string.summary_new_words, number(summary.newWords.toLong()))
            Figure(R.string.summary_words_learned, number(summary.wordsLearned.toLong()))
            summary.topLookup?.let { top ->
                val word = if (top.reading.isEmpty() || top.reading == top.expression) top.expression else "${top.expression}【${top.reading}】"
                Figure(R.string.summary_top_word, pluralStringResource(R.plurals.summary_lookups, top.count, word, top.count))
            }
            if (summary.bestStreak > 0) {
                Figure(R.string.summary_streak, pluralStringResource(R.plurals.summary_streak_days, summary.bestStreak, summary.bestStreak))
            }
            Figure(
                R.string.summary_level,
                if (summary.levelAfter != summary.levelBefore) {
                    stringResource(R.string.summary_level_change, summary.levelBefore, summary.levelAfter)
                } else {
                    summary.levelAfter.toString()
                },
            )
            summary.busiestDay?.let { day ->
                Figure(
                    R.string.summary_busiest,
                    stringResource(R.string.summary_busiest_value, day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)), duration(summary.busiestSeconds)),
                )
            }
        }
        HorizontalDivider()
        Text(stringResource(R.string.summary_footer), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Figure(label: Int, value: String) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f, fill = false),
        )
    }
}
