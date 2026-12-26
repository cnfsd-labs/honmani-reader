package app.honmani.reader.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** One petal's way: where it flies, how big it is and how it turns. */
private class Petal(random: Random) {
    val angle = random.nextFloat() * 2f * PI.toFloat()
    val distance = 0.35f + 0.65f * random.nextFloat()
    val size = 0.7f + 0.6f * random.nextFloat()
    val turn = random.nextFloat() * 360f
    val spin = (random.nextFloat() - 0.5f) * 540f
    val flutter = 5f + 6f * random.nextFloat()
    val sway = random.nextFloat() * 2f * PI.toFloat()
    val colour = random.nextInt(1_000)
}

/** A cherry petal, 2 units high around the origin, with its notch on top. */
private val PETAL = Path().apply {
    moveTo(0f, 1f)
    cubicTo(-0.85f, 0.45f, -0.95f, -0.55f, -0.36f, -1f)
    lineTo(0f, -0.72f)
    lineTo(0.36f, -1f)
    cubicTo(0.95f, -0.55f, 0.85f, 0.45f, 0f, 1f)
    close()
}

/** The celebration's colours: the accent, two paler steps of it and gold. */
@Composable
fun celebrationColors(): List<Color> {
    val accent = MaterialTheme.colorScheme.primary
    return remember(accent) { listOf(accent, lerp(accent, Color.White, 0.35f), lerp(accent, Color.White, 0.65f), GOLD) }
}

/**
 * Plays [durationMs] of celebration once, from [start] on: 0 to 1, and 1 (nothing to draw) at
 * once when animations are off. It survives a rotation without playing again.
 */
@Composable
fun rememberCelebration(start: Boolean, durationMs: Int = PETALS_MS): () -> Float {
    val motion = LocalMotionEnabled.current
    var played by rememberSaveable { mutableStateOf(false) }
    val progress = remember { Animatable(if (motion && !played) 0f else 1f) }
    LaunchedEffect(start) {
        if (!start || played) return@LaunchedEffect
        played = true
        if (motion) progress.animateTo(1f, tween(durationMs, easing = LinearEasing))
    }
    return { progress.value }
}

/**
 * Petals that burst from [from] (a share of this element's size), slow down and drift to the
 * ground, drawn over the element ([behind]: under what is in it) and beyond its edges. [progress] 0
 * and 1 draw nothing. In this element from [faintBelow] of its height down, where its words are, they are faint.
 */
@Composable
fun Modifier.petals(progress: () -> Float, reach: Dp, count: Int = 36, size: Dp = 6.dp, from: Offset = Offset(0.5f, 0.5f), behind: Boolean = false, faintBelow: Float = 1f): Modifier {
    if (!LocalMotionEnabled.current) return this
    val colors = celebrationColors()
    val petals = remember(count) { Random(PETAL_SEED).let { random -> List(count) { Petal(random) } } }
    return drawWithContent {
        if (!behind) drawContent()
        val t = progress()
        if (t > 0f && t < 1f) drawPetals(petals, t, Offset(this.size.width * from.x, this.size.height * from.y), reach.toPx(), size.toPx(), colors, words = Rect(0f, this.size.height * faintBelow, this.size.width, this.size.height))
        if (behind) drawContent()
    }
}

private fun DrawScope.drawPetals(petals: List<Petal>, t: Float, origin: Offset, reach: Float, size: Float, colors: List<Color>, words: Rect) {
    // Out fast and slowing down (air), falling ever quicker to a steady drift.
    val out = 1f - exp(-5f * t)
    val fall = reach * 0.9f * t * t
    val alpha = ((1f - t) / 0.35f).coerceIn(0f, 1f)
    for (petal in petals) {
        val far = reach * petal.distance * out
        val x = origin.x + cos(petal.angle) * far + sin(petal.sway + t * 7f) * size * 1.6f * t
        val y = origin.y + sin(petal.angle) * far + fall
        withTransform({
            translate(x, y)
            rotate(petal.turn + petal.spin * t, Offset.Zero)
            // Turning over in the air: seen from the side it is narrow.
            scale(size * petal.size * (0.35f + 0.65f * abs(cos(petal.sway + petal.flutter * t))), size * petal.size, Offset.Zero)
        }) {
            drawPath(PETAL, colors[petal.colour % colors.size], alpha = if (words.contains(Offset(x, y))) alpha * 0.16f else alpha)
        }
    }
}

/**
 * A card in the middle of the screen with petals around it, for a level or a finished book. A
 * tap beside the card closes it. [start]: when the petals fly.
 */
@Composable
fun CelebrationDialog(onDismiss: () -> Unit, start: Boolean = true, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxSize()
                // The dialog fills the screen for the petals, so the space beside the card is part of it.
                .pointerInput(onDismiss) { detectTapGestures { onDismiss() } }
                .safeDrawingPadding()
                .padding(24.dp),
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    // Taps on the card itself don't close it.
                    .pointerInput(Unit) { detectTapGestures {} }
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.extraLarge)
                    // Over the card but under its words and buttons, which stay readable.
                    .petals(rememberCelebration(start), reach = 320.dp, count = 64, size = 7.dp, from = Offset(0.5f, 0.3f), behind = true, faintBelow = 0.42f),
            ) {
                CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface, content = content)
            }
        }
    }
}

private val GOLD = Color(0xFFFFD479)
private const val PETALS_MS = 2_600
private const val PETAL_SEED = 7
