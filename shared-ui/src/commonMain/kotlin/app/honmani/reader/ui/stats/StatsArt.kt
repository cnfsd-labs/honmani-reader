package app.honmani.reader.ui.stats

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.honmani.reader.data.stats.DayTotal
import app.honmani.reader.data.stats.PrintedAmount
import app.honmani.reader.data.stats.ReadingStats
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.stats_best_day
import app.honmani.reader.sharedui.resources.stats_in_print_books
import app.honmani.reader.sharedui.resources.stats_in_print_pages
import app.honmani.reader.sharedui.resources.stats_stamp_card
import app.honmani.reader.ui.progress.SealStamp
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionTween
import java.time.format.DateTimeFormatter
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/** 0 to 1 once whenever [key] is new, for what grows in; 1 at once when animations are off. Read it while drawing only. */
@Composable
internal fun rememberGrowth(key: Any?, durationMs: Int = 700): () -> Float {
    val motion = LocalMotionEnabled.current
    val growth = remember(key) { Animatable(if (motion) 0f else 1f) }
    val spec = motionTween<Float>(durationMs)
    LaunchedEffect(growth) { growth.animateTo(1f, spec) }
    return { growth.value }
}

/** A large, faint character in the corner of a card, like a watermark. */
@Composable
internal fun BoxScope.KanjiMark(character: String, color: Color, size: TextUnit = 64.sp, alpha: Float = 0.10f) {
    // On e-ink a faint character is a smudge.
    if (LocalEInk.current) return
    Text(
        character,
        color = color.copy(alpha = alpha),
        fontSize = size,
        lineHeight = size,
        fontFamily = FontFamily.Serif,
        fontWeight = FontWeight.Bold,
        style = MaterialTheme.typography.displayLarge.ja(),
        maxLines = 1,
        // Never what decides the card's height.
        modifier = Modifier
            .matchParentSize()
            .wrapContentSize(Alignment.BottomEnd, unbounded = true)
            .offset(x = (-6).dp, y = 8.dp)
            .clearAndSetSemantics {},
    )
}

/** What was read as paper: a stack of pages, or paperbacks on a shelf, the last one as full as it was read. */
@Composable
internal fun InPrint(characters: Long, color: Color, growthKey: Any?) {
    val amount = PrintedAmount.of(characters) ?: return
    val growth = rememberGrowth(growthKey, durationMs = 1_100)
    val eInk = LocalEInk.current
    val accent = MaterialTheme.colorScheme.primary
    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 10.dp)) {
        Canvas(Modifier.fillMaxWidth().height(46.dp).clearAndSetSemantics {}) {
            when (amount) {
                is PrintedAmount.Pages -> pages(amount.count, growth(), color)
                is PrintedAmount.Books -> shelf(amount.tenths / 10f, growth(), color, accent, eInk)
            }
            drawLine(color.copy(alpha = if (eInk) 1f else 0.5f), Offset(0f, size.height), Offset(size.width, size.height), 1.5.dp.toPx())
        }
        Text(
            when (amount) {
                is PrintedAmount.Pages -> pluralStringResource(Res.plurals.stats_in_print_pages, amount.count, amount.count)
                is PrintedAmount.Books -> stringResource(Res.string.stats_in_print_books, tenths(amount.tenths))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = color,
        )
    }
}

/** Sheets with a few lines of text: side by side while there is room, fanned out like cards when there are more. */
private fun DrawScope.pages(count: Int, growth: Float, color: Color) {
    val height = size.height - 5.dp.toPx()
    val sheet = Size(height * 0.72f, height)
    val step = minOf(sheet.width + 5.dp.toPx(), (size.width - sheet.width) / (count - 1).coerceAtLeast(1))
    val corner = CornerRadius(1.5.dp.toPx())
    val ink = Color.Black.copy(alpha = 0.35f)
    for (i in 0 until count) {
        val shown = (growth * count - i).coerceIn(0f, 1f)
        if (shown == 0f) return
        // No pile of paper is quite even.
        val at = Offset(i * step, UNEVEN[i % UNEVEN.size].dp.toPx() - (1 - shown) * 8.dp.toPx())
        drawRoundRect(color, at, sheet, corner, alpha = shown)
        // The edge that tells a sheet from the one under it.
        if (step < sheet.width) drawLine(ink.copy(alpha = 0.45f * shown), at, at.copy(y = at.y + sheet.height), minOf(1.dp.toPx(), step * 0.4f))
        // Only the last one shows its text once they overlap.
        if (step < sheet.width && i < count - 1) continue
        for (line in 1..4) {
            val y = at.y + sheet.height * line / 5f
            drawLine(ink.copy(alpha = 0.35f * shown), Offset(at.x + sheet.width * 0.2f, y), Offset(at.x + sheet.width * (if (line == 4) 0.55f else 0.8f), y), sheet.height * 0.04f)
        }
    }
}

private val UNEVEN = floatArrayOf(2f, 0.5f, 3f, 1.5f, 0f, 2.5f, 1f)

private val HEIGHTS = floatArrayOf(0.86f, 0.96f, 0.80f, 0.90f, 1f, 0.84f, 0.93f)

private fun DrawScope.shelf(books: Float, growth: Float, color: Color, accent: Color, eInk: Boolean) {
    val whole = books.toInt()
    val part = books - whole
    val total = whole + if (part > 0f) 1 else 0
    val step = minOf(19.dp.toPx(), size.width / total)
    val gap = minOf(2.dp.toPx(), step * 0.15f)
    val covers = listOf(accent, SEAL_RED, lerp(accent, Color.White, 0.45f), GOLD, lerp(accent, Color.Black, 0.35f))
    for (i in 0 until total) {
        // One after the other, each sinking onto the shelf.
        val shown = (growth * (total + 1) - i).coerceIn(0f, 1f)
        if (shown == 0f) return
        val height = size.height * HEIGHTS[i % HEIGHTS.size]
        val top = size.height - height - (1 - shown) * 10.dp.toPx()
        val cover = if (eInk) color else covers[i % covers.size]
        val left = i * step
        val width = step - gap
        val corner = CornerRadius(1.5.dp.toPx())
        if (i < whole) {
            drawRoundRect(cover, Offset(left, top), Size(width, height), corner, alpha = shown)
            // The title slip on the spine.
            drawRect(Color.White, Offset(left + width * 0.3f, top + height * 0.16f), Size(width * 0.4f, height * 0.42f), alpha = 0.75f * shown)
        } else {
            val line = 1.2.dp.toPx()
            drawRoundRect(color.copy(alpha = 0.6f), Offset(left + line / 2, top + line / 2), Size(width - line, height - line), corner, style = Stroke(line, pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx()))))
            drawRoundRect(cover, Offset(left, top + height * (1 - part)), Size(width, height * part), corner, alpha = shown)
        }
    }
}

private val SEAL_RED = Color(0xFFD8452E)
private val GOLD = Color(0xFFE0B04C)

/** The week as a stamp card: a red 読 (read) for every day with reading, stamped one after the other. */
@Composable
internal fun WeekStamps(days: List<DayTotal>, weekday: DateTimeFormatter) {
    val read = days.count(ReadingStats::isReadingDay)
    val title = stringResource(Res.string.stats_stamp_card, read)
    Card(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = title },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            WeekStampRow(days, weekday, fresh = true)
        }
    }
}

/** A stamp or the empty place for it for each of [days]; [fresh]: stamped before the reader's eyes. For the eye only. */
@Composable
internal fun WeekStampRow(days: List<DayTotal>, weekday: DateTimeFormatter, fresh: Boolean) {
    val eInk = LocalEInk.current
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val today = MaterialTheme.colorScheme.primary
    val empty = MaterialTheme.colorScheme.outline
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        days.forEachIndexed { i, day ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.widthIn(max = 52.dp).fillMaxWidth().aspectRatio(1f)) {
                    if (ReadingStats.isReadingDay(day)) {
                        SealStamp(listOf("読"), round = true, seed = day.day.hashCode(), fresh = fresh, delayMillis = i * 80L, modifier = Modifier.fillMaxWidth())
                    } else {
                        Canvas(Modifier.fillMaxWidth().aspectRatio(1f)) {
                            drawCircle(
                                empty.copy(alpha = if (eInk) 1f else 0.6f),
                                radius = size.width / 2 - 1.dp.toPx(),
                                style = Stroke(1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))),
                            )
                        }
                    }
                }
                val last = i == days.lastIndex
                Text(
                    day.day.format(weekday),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (last) today else muted,
                    fontWeight = if (last) FontWeight.Bold else null,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The best day of a week or month, as a certificate: a red seal and what was read. */
@Composable
internal fun BestDay(day: String, time: String, characters: String?) {
    Card(
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.5.dp, if (LocalEInk.current) MaterialTheme.colorScheme.outline else SEAL_RED.copy(alpha = 0.7f)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(16.dp)) {
            SealStamp(listOf("高", "最"), round = false, seed = day.hashCode(), fresh = true, delayMillis = 300L, modifier = Modifier.width(56.dp).clearAndSetSemantics {})
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.stats_best_day), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(day, style = MaterialTheme.typography.titleLarge)
                Text(listOfNotNull(time, characters).joinToString(" \u00B7 "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A bar's or curve's colour: strong at the top, fading to the baseline. */
internal fun fading(color: Color, top: Float, bottom: Float, foot: Float): Brush =
    Brush.verticalGradient(listOf(color, color.copy(alpha = color.alpha * foot)), startY = top, endY = bottom)
