package app.honmani.reader.ui.progress

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.honmani.reader.data.stats.ReadingSummary
import app.honmani.reader.data.stats.SummaryPeriod
import app.honmani.reader.data.stats.SummarySpan
import app.honmani.reader.data.stats.TopLookup
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.LocalPlatformActions
import app.honmani.reader.sharedui.platform.localizedDateFormat
import app.honmani.reader.sharedui.platform.toPng
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.summary_books
import app.honmani.reader.sharedui.resources.summary_busiest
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
import app.honmani.reader.sharedui.resources.summary_title
import app.honmani.reader.sharedui.resources.summary_top_word
import app.honmani.reader.sharedui.resources.summary_words_learned
import app.honmani.reader.sharedui.resources.summary_year
import app.honmani.reader.ui.HonmaniTopAppBar
import app.honmani.reader.ui.stats.characters
import app.honmani.reader.ui.stats.duration
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import java.io.File
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = MaterialTheme.shapes.extraLarge,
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
    val eInk = LocalEInk.current
    val accent = MaterialTheme.colorScheme.primary
    val soft = LocalContentColor.current.copy(alpha = if (eInk) 1f else 0.8f)
    // A glow of the accent from the top corner, as if light fell on the page.
    val light = if (eInk) Modifier else Modifier.drawBehind {
        drawRect(Brush.radialGradient(listOf(accent.copy(alpha = 0.45f), Color.Transparent), center = Offset(size.width, 0f), radius = size.width))
    }
    Column(modifier = light.padding(24.dp)) {
        Text(stringResource(Res.string.summary_title), style = MaterialTheme.typography.labelLarge, color = soft)
        Text(periodName(summary.period), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        if (!summary.anyReading) {
            Text(stringResource(Res.string.summary_nothing), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
        } else {
            Text(
                duration(summary.seconds),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = MaterialTheme.typography.displayMedium.fontSize),
                modifier = Modifier.padding(top = 20.dp),
            )
            Text(characters(summary.characters), style = MaterialTheme.typography.titleMedium, color = soft)
            if (summary.seconds > 0) Course(summary, soft)
            val tiles = buildList {
                add(number(summary.booksFinished.toLong()) to stringResource(Res.string.summary_books))
                add(pluralStringResource(Res.plurals.summary_streak_days, summary.bestStreak, summary.bestStreak) to stringResource(Res.string.summary_streak))
                add(number(summary.newWords.toLong()) to stringResource(Res.string.summary_new_words))
                add(number(summary.wordsLearned.toLong()) to stringResource(Res.string.summary_words_learned))
                val level = if (summary.levelAfter != summary.levelBefore) {
                    stringResource(Res.string.summary_level_change, summary.levelBefore, summary.levelAfter)
                } else {
                    summary.levelAfter.toString()
                }
                add(level to stringResource(Res.string.summary_level))
                summary.busiestDay?.let { day ->
                    val format = localizedDateFormat(LocalLocale.current.platformLocale, "MMMd")
                    add(duration(summary.busiestSeconds) to stringResource(Res.string.summary_busiest, day.format(format)))
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 24.dp)) {
                for (row in tiles.chunked(2)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        for ((value, label) in row) Figure(value, label, soft, Modifier.weight(1f))
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            summary.topLookup?.let { TopWord(it, soft) }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 24.dp)) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp).background(accent, CircleShape).clearAndSetSemantics {}) {
                Text("本", style = MaterialTheme.typography.labelLarge.ja(), color = MaterialTheme.colorScheme.onPrimary)
            }
            Text(stringResource(Res.string.summary_footer), style = MaterialTheme.typography.labelLarge, color = soft)
        }
    }
}

/** The label under each of [count] bars: some days of a month, the initials of a year's months; empty for the others. */
fun courseLabels(period: SummaryPeriod, count: Int, locale: Locale): List<String> = List(count) { index ->
    when (period.span) {
        SummarySpan.MONTH -> (index + 1).takeIf { it == 1 || it == count || (it % 5 == 0 && count - it > 2) }?.toString().orEmpty()
        SummarySpan.YEAR -> Month.of(index + 1).getDisplayName(TextStyle.NARROW_STANDALONE, locale)
    }
}

/** The period's reading as bars, one per day (month) or month (year); the busiest one bright. */
@Composable
private fun Course(summary: ReadingSummary, soft: Color) {
    val most = summary.course.maxOrNull()?.takeIf { it > 0 } ?: return
    val base = LocalContentColor.current
    val eInk = LocalEInk.current
    Canvas(Modifier.fillMaxWidth().padding(top = 20.dp).height(72.dp).clearAndSetSemantics {}) {
        val gap = if (summary.course.size > 12) 3.dp.toPx() else 8.dp.toPx()
        val width = (size.width - gap * (summary.course.size - 1)) / summary.course.size
        val rest = 3.dp.toPx()
        summary.course.forEachIndexed { index, seconds ->
            val height = if (seconds == 0L) rest else maxOf(size.height * seconds / most, rest * 2)
            drawRoundRect(
                color = base,
                topLeft = Offset(index * (width + gap), size.height - height),
                size = Size(width, height),
                cornerRadius = CornerRadius(minOf(width / 2, 4.dp.toPx())),
                alpha = if (eInk || seconds == most) 1f else if (seconds == 0L) 0.25f else 0.55f,
            )
        }
    }
    // Which days or months the bars are, in line with them.
    val locale = LocalLocale.current.platformLocale
    val names = remember(summary.period, locale) { courseLabels(summary.period, summary.course.size, locale) }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).clearAndSetSemantics {}) {
        for (name in names) {
            Text(
                name,
                style = MaterialTheme.typography.labelSmall,
                color = soft,
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                // Wider than its bar: a number may reach over the bars without one beside it.
                modifier = Modifier.weight(1f).wrapContentWidth(unbounded = true),
            )
        }
    }
}

@Composable
private fun Figure(value: String, label: String, soft: Color, modifier: Modifier) {
    Column(modifier = modifier.semantics(mergeDescendants = true) {}) {
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = soft)
    }
}

/** The word looked up most, as large as it deserves. */
@Composable
private fun TopWord(top: TopLookup, soft: Color) {
    Surface(
        color = LocalContentColor.current.copy(alpha = if (LocalEInk.current) 0f else 0.1f),
        contentColor = LocalContentColor.current,
        border = if (LocalEInk.current) BorderStroke(1.dp, LocalContentColor.current) else null,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(top = 24.dp).fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(16.dp).semantics(mergeDescendants = true) {},
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f, fill = false)) {
                if (top.reading.isNotEmpty() && top.reading != top.expression) {
                    Text(top.reading, style = MaterialTheme.typography.labelMedium.ja(), color = soft)
                }
                Text(top.expression, style = MaterialTheme.typography.headlineMedium.ja(), fontWeight = FontWeight.SemiBold)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(Res.string.summary_top_word), style = MaterialTheme.typography.bodyMedium, color = soft)
                Text(pluralStringResource(Res.plurals.summary_lookups, top.count, top.count), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
