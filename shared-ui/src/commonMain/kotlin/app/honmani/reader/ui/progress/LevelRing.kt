package app.honmani.reader.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.honmani.reader.data.stats.ReadingLevel
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.progress_level
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.celebrationColors
import app.honmani.reader.ui.theme.motionTween
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.jetbrains.compose.resources.stringResource

/**
 * The level in a ring that fills towards the next one. When it first appears it sweeps in from
 * empty, sparks trailing its tip for a few seconds; then it is still.
 */
@Composable
fun LevelRing(level: ReadingLevel, modifier: Modifier = Modifier) {
    val motion = LocalMotionEnabled.current
    val sweep = remember { Animatable(if (motion) 0f else level.fraction) }
    val spec = motionTween<Float>(RING_SWEEP_MS)
    LaunchedEffect(level.fraction) { sweep.animateTo(level.fraction, spec) }
    // Seconds since it appeared, for the sparks.
    val clock = remember { Animatable(0f) }
    LaunchedEffect(motion) { if (motion) clock.animateTo(SPARKS_S, tween((SPARKS_S * 1_000).toInt(), easing = LinearEasing)) }
    LevelRing(level.level, { sweep.value }, modifier, // An empty ring has no tip to spark.
        sparks = { if (motion && level.fraction > 0.02f) clock.value else SPARKS_S }, target = level.fraction)
}

/** The ring itself, [fraction] full; [numberScale] is for the number's pop when the level changes. */
@Composable
fun LevelRing(
    number: Int,
    fraction: () -> Float,
    modifier: Modifier = Modifier,
    numberScale: () -> Float = { 1f },
    sparks: () -> Float = { SPARKS_S },
    target: Float = 0f,
) {
    val eInk = LocalEInk.current
    val track = if (eInk) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
    val trackBorder = MaterialTheme.colorScheme.outline
    val fill = MaterialTheme.colorScheme.primary
    val colors = celebrationColors()
    val description = stringResource(Res.string.progress_level, number)
    val seeds = remember { Random(SPARK_SEED).let { random -> List(SPARKS) { Spark(random) } } }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.size(144.dp).clearAndSetSemantics { contentDescription = description },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            val shown = fraction()
            fun arc(brush: Brush, width: Float, alpha: Float) = drawArc(
                brush,
                startAngle = -90f,
                sweepAngle = 360f * shown,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                alpha = alpha,
                style = Stroke(width, cap = StrokeCap.Round),
            )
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
                if (shown > 0f) arc(Brush.linearGradient(listOf(fill, fill)), stroke, 1f)
            } else if (shown > 0f) {
                // Three wide faint strokes are the glow: a real blur needs Android 12.
                val glow = Brush.linearGradient(listOf(fill, fill))
                arc(glow, stroke * 3f, 0.06f)
                arc(glow, stroke * 2.3f, 0.09f)
                arc(glow, stroke * 1.6f, 0.13f)
                arc(Brush.linearGradient(listOf(colors[1], fill), start = Offset.Zero, end = Offset(size.width, size.height)), stroke, 1f)
            }
            val clock = sparks()
            if (!eInk && clock < SPARKS_S) drawSparks(seeds, clock, target, arcSize.width / 2, colors)
        }
        Text(
            "$number",
            style = MaterialTheme.typography.displayMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = MaterialTheme.typography.displayMedium.fontSize),
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .graphicsLayer {
                    scaleX = numberScale()
                    scaleY = numberScale()
                },
        )
    }
}

/** A spark off the ring's tip, born at [index] steps into [SPARKS_S]. */
private class Spark(random: Random) {
    val drift = random.nextFloat() - 0.5f
    val rise = 0.5f + 0.7f * random.nextFloat()
    val size = 0.6f + 0.8f * random.nextFloat()
    val colour = random.nextInt(1_000)
}

private fun DrawScope.drawSparks(sparks: List<Spark>, clock: Float, target: Float, radius: Float, colors: List<Color>) {
    sparks.forEachIndexed { index, spark ->
        // Close together while the ring sweeps, then fewer and fewer.
        val share = index / sparks.size.toFloat()
        val born = (SPARKS_S - SPARK_LIFE_S) * share * (0.35f + 0.65f * share)
        val age = (clock - born) / SPARK_LIFE_S
        if (age <= 0f || age >= 1f) return@forEachIndexed
        val tip = target * FastOutSlowInEasing.transform((born * 1_000 / RING_SWEEP_MS).coerceAtMost(1f))
        val angle = (-0.5f + 2f * tip) * PI.toFloat()
        val outwards = 14.dp.toPx() * age
        drawCircle(
            color = colors[spark.colour % colors.size],
            radius = 3.4.dp.toPx() * spark.size * (1f - age),
            center = Offset(
                center.x + cos(angle) * (radius + outwards) + spark.drift * 36.dp.toPx() * age,
                center.y + sin(angle) * (radius + outwards) - spark.rise * 28.dp.toPx() * age,
            ),
            alpha = 1f - age * age,
        )
    }
}

private const val RING_SWEEP_MS = 900
private const val SPARKS_S = 4f
private const val SPARK_LIFE_S = 0.9f
private const val SPARKS = 34
private const val SPARK_SEED = 11
