package app.honmani.reader.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.honmani.reader.data.stats.Milestone
import app.honmani.reader.data.stats.MilestoneKind
import app.honmani.reader.data.stats.SealText
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.ja
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * A milestone as a stamp in a stamp book: a vermilion seal with the goal in kanji once it is reached,
 * before that the empty place for it, its edge filling up. [fresh]: reached in the last days; it is
 * stamped before the reader's eyes when it first comes into view.
 */
@Composable
internal fun MilestoneStamp(milestone: Milestone, fresh: Boolean, modifier: Modifier = Modifier) {
    val columns = remember(milestone.kind, milestone.goal) { SealText.columns(SealText.of(milestone.kind, milestone.goal)) }
    val round = milestone.kind in ROUND
    if (milestone.reached) {
        SealStamp(columns, round, seed = milestone.id.hashCode(), fresh = fresh, modifier = modifier)
        return
    }
    val eInk = LocalEInk.current
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val style = sealStyle()
    Canvas(modifier.aspectRatio(1f)) {
        val edge = outline(round)
        val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))
        withTransform({ scale(0.94f, 0.94f) }) {
            drawPath(edge, colors.outline.copy(alpha = if (eInk) 1f else 0.6f), style = Stroke(1.2.dp.toPx(), pathEffect = dash))
            if (milestone.fraction > 0f) {
                val measure = PathMeasure().apply { setPath(edge, false) }
                val done = Path().also { measure.getSegment(0f, measure.length * milestone.fraction, it) }
                drawPath(done, colors.primary, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round))
            }
        }
        characters(columns, round, measurer, style, colors.onSurfaceVariant.copy(alpha = if (eInk) 1f else 0.5f), BlendMode.SrcOver)
    }
}

/**
 * A vermilion seal with [columns] (from the right) cut out of it, so what it is stamped on shows
 * through; [paper] puts a slip of paper under it. [seed] decides how it sits and where the ink did
 * not take. [fresh]: it comes down on the page, [delayMillis] after it is first seen.
 */
@Composable
internal fun SealStamp(
    columns: List<String>,
    round: Boolean,
    seed: Int,
    fresh: Boolean,
    modifier: Modifier = Modifier,
    paper: Color? = null,
    delayMillis: Long = 0,
) {
    val eInk = LocalEInk.current
    val colors = MaterialTheme.colorScheme
    val ink = when {
        eInk -> colors.onSurface
        paper == null && colors.surface.luminance() < 0.5f -> INK_ON_DARK
        else -> INK_ON_LIGHT
    }
    // Cut out of the ink, a dark card would show through black: there the paper comes in cream.
    val cut = if (!eInk && ink == INK_ON_DARK) SEAL_PAPER to BlendMode.SrcOver else Color.Black to BlendMode.Clear
    val measurer = rememberTextMeasurer()
    val style = sealStyle()
    // By hand: no stamp sits quite straight, and each in its own way.
    val tilt = remember(seed) { Random(seed).nextInt(-9, 10).toFloat() }

    val motion = LocalMotionEnabled.current
    var stamped by rememberSaveable { mutableStateOf(!fresh) }
    var seen by remember { mutableStateOf(false) }
    val press = remember { Animatable(if (stamped || !motion) 1f else 0f) }
    LaunchedEffect(seen) {
        if (!seen || stamped) return@LaunchedEffect
        if (motion) delay(delayMillis)
        press.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow))
        stamped = true
    }
    Box(
        modifier
            .aspectRatio(1f)
            .then(if (stamped) Modifier else Modifier.onVisibilityChanged(minFractionVisible = 1f) { if (it) seen = true })
            .graphicsLayer {
                rotationZ = tilt
                scaleX = 1.9f - 0.9f * press.value
                scaleY = scaleX
                alpha = (press.value * 2.5f).coerceIn(0f, 1f)
            }
            // Within the ink, seen where that is cut out: a rim around it made a sticker of the seal.
            .drawBehind { if (paper != null) scale(0.96f, 0.96f) { drawPath(outline(round), paper) } },
    ) {
        // The seal is cut out of the ink, so it needs a layer of its own.
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            val edge = outline(round)
            drawPath(edge, ink)
            // A fine line inside the edge, as carved.
            withTransform({ scale(0.90f, 0.90f) }) { drawPath(edge, cut.first, style = Stroke(1.1.dp.toPx()), blendMode = cut.second) }
            characters(columns, round, measurer, style, cut.first, cut.second)
            // On a cover it is so small that worn ink looks like dirt.
            if (!eInk && paper == null) wear(Random(seed))
        }
    }
}

@Composable
private fun sealStyle() = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 40.sp).ja()

/** The seal's edge from the middle of the top on, clockwise. */
private fun DrawScope.outline(round: Boolean): Path {
    val w = size.width
    val r = if (round) w / 2 else w * 0.16f
    return Path().apply {
        moveTo(w / 2, 0f)
        lineTo(w - r, 0f)
        arcTo(Rect(w - 2 * r, 0f, w, 2 * r), -90f, 90f, false)
        lineTo(w, w - r)
        arcTo(Rect(w - 2 * r, w - 2 * r, w, w), 0f, 90f, false)
        lineTo(r, w)
        arcTo(Rect(0f, w - 2 * r, 2 * r, w), 90f, 90f, false)
        lineTo(0f, r)
        arcTo(Rect(0f, 0f, 2 * r, 2 * r), 180f, 90f, false)
        close()
    }
}

/** [columns] from the right, the characters stretched a little to fill the seal, as seal carvers do. */
private fun DrawScope.characters(columns: List<String>, round: Boolean, measurer: TextMeasurer, style: TextStyle, color: Color, blend: BlendMode) {
    val side = size.width * if (round) 0.68f else 0.76f
    val from = (size.width - side) / 2
    val cellWidth = side / columns.size
    for ((c, column) in columns.withIndex()) {
        val cellHeight = side / column.length
        for ((r, character) in column.withIndex()) {
            val glyph = measurer.measure(character.toString(), style)
            // A glyph fills its em square; the line around it is taller.
            val em = style.fontSize.toPx()
            val even = min(cellWidth, cellHeight) / em
            val x = min(cellWidth / em, even * STRETCH)
            val y = min(cellHeight / em, even * STRETCH)
            val center = Offset(from + side - cellWidth * (c + 0.5f), from + cellHeight * (r + 0.5f))
            withTransform({
                translate(center.x, center.y)
                scale(x, y, Offset.Zero)
            }) {
                drawText(glyph, color, Offset(-glyph.size.width / 2f, -glyph.size.height / 2f), blendMode = blend)
            }
        }
    }
}

/** Where the ink did not take: a few specks, more of them near the edge. */
private fun DrawScope.wear(random: Random) {
    repeat(SPECKS) {
        val atEdge = random.nextInt(3) > 0
        val along = random.nextFloat() * size.width
        val across = if (atEdge) (if (random.nextBoolean()) random.nextFloat() * 0.1f else 1f - random.nextFloat() * 0.1f) * size.width else random.nextFloat() * size.width
        val at = if (random.nextBoolean()) Offset(along, across) else Offset(across, along)
        drawOval(
            Color.Black,
            at,
            Size((0.6f + 1.6f * random.nextFloat()).dp.toPx(), (0.5f + 1.1f * random.nextFloat()).dp.toPx()),
            alpha = 0.35f + 0.5f * random.nextFloat(),
            blendMode = BlendMode.DstOut,
        )
    }
}

private val ROUND = setOf(MilestoneKind.CHARACTERS, MilestoneKind.DAYS, MilestoneKind.ANKI, MilestoneKind.SPEED)

// Vermilion seal paste, brighter on black.
/** Under a seal on a picture. */
internal val SEAL_PAPER = Color(0xFFFBF6EA)
private val INK_ON_DARK = Color(0xFFD5452D)
private val INK_ON_LIGHT = Color(0xFFC8361E)
private const val STRETCH = 1.3f
private const val SPECKS = 26
