package app.honmani.reader.ui.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.words.BookRoad
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.book_road
import app.honmani.reader.sharedui.resources.book_road_even
import app.honmani.reader.sharedui.resources.book_road_hard_start
import app.honmani.reader.sharedui.resources.book_road_note
import app.honmani.reader.sharedui.resources.book_road_over_it
import app.honmani.reader.sharedui.resources.book_road_steepest
import app.honmani.reader.ui.theme.LocalEInk
import org.jetbrains.compose.resources.stringResource

/**
 * The book as a mountain range, start to end: high where it is full of uncommon words the reader
 * does not know. The part already walked is filled; a post stands at the reading point.
 */
@Composable
internal fun BookRoadChart(road: BookRoad, progress: Float, showNote: Boolean, modifier: Modifier = Modifier) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        Text(
            stringResource(Res.string.book_road),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val walked = MaterialTheme.colorScheme.primary
        val post = MaterialTheme.colorScheme.onSurface
        val eInk = LocalEInk.current
        val ridge = remember(road) { ridgeOf(road.heights) }
        Canvas(Modifier.fillMaxWidth().height(56.dp).clearAndSetSemantics {}) {
            val foot = 2.dp.toPx()
            val line = ridgeLine(ridge, Size(size.width, size.height - foot))
            val land = Path().apply {
                addPath(line)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            }
            val here = size.width * progress.coerceIn(0f, 1f)
            // Ahead: only its shape, so what is done stands out.
            if (!eInk) drawPath(land, walked.copy(alpha = 0.2f))
            drawPath(line, walked.copy(alpha = if (eInk) 1f else 0.6f), style = Stroke(1.5.dp.toPx()))
            clipRect(right = here) { drawPath(land, walked) }
            if (progress > 0f && progress < 1f) {
                val x = here.coerceIn(foot, size.width - foot)
                drawLine(post, Offset(x, 0f), Offset(x, size.height), strokeWidth = 2.dp.toPx())
            }
        }
        Text(
            when {
                road.even -> stringResource(Res.string.book_road_even)
                road.hardStart && progress < BookRoad.START -> stringResource(Res.string.book_road_hard_start)
                road.steepest < progress -> stringResource(Res.string.book_road_over_it)
                else -> stringResource(Res.string.book_road_steepest, (road.steepest * 100).toInt())
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (showNote) {
            Text(
                stringResource(Res.string.book_road_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** [heights] as shares of the picture's height: the highest peak at the top, the lowest valley still on some land. */
internal fun ridgeOf(heights: List<Float>): List<Float> {
    val top = heights.max()
    if (top <= 0f) return heights.map { LOWEST }
    // Never stretched so far that small differences look like cliffs.
    val bottom = minOf(heights.min(), top * 0.6f)
    return heights.map { LOWEST + (1f - LOWEST) * (it - bottom) / (top - bottom) }
}

private const val LOWEST = 0.15f

private fun DrawScope.ridgeLine(ridge: List<Float>, size: Size): Path = Path().apply {
    val stroke = 1.dp.toPx()
    fun x(index: Int) = size.width * index / (ridge.size - 1)
    fun y(index: Int) = stroke + (size.height - stroke) * (1f - ridge[index])
    moveTo(0f, y(0))
    for (i in 1 until ridge.size) {
        val middle = (x(i - 1) + x(i)) / 2
        cubicTo(middle, y(i - 1), middle, y(i), x(i), y(i))
    }
}
