package app.honmani.reader.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import app.honmani.reader.ui.theme.motionBounce
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * A small picture above an empty page's title: it tilts into place with a little bounce. Left out
 * at large font sizes, where the words and buttons need the room.
 */
@Composable
fun EmptyArt(modifier: Modifier = Modifier, tilt: Float = -4f, content: @Composable () -> Unit) {
    if (LocalDensity.current.fontScale > 1.3f) return
    var arrived by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { arrived = true }
    val settle by animateFloatAsState(if (arrived) 1f else 0f, motionBounce(), label = "empty page's picture")
    Box(
        modifier
            .padding(bottom = 24.dp)
            .graphicsLayer {
                rotationZ = tilt - 10f * (1f - settle)
                scaleX = 0.85f + 0.15f * settle
                scaleY = scaleX
                alpha = settle.coerceIn(0f, 1f)
            }
            .clearAndSetSemantics {},
    ) { content() }
}

/** Two flashcards with [kanji] on the front one. */
@Composable
fun CardArt(kanji: String, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    val colors = MaterialTheme.colorScheme
    val eInk = LocalEInk.current
    val card = Modifier.size(96.dp, 124.dp)
    EmptyArt(modifier) {
        Box(card.rotate(10f).background(colors.surfaceContainerHigh, shape).border(1.dp, colors.outlineVariant, shape))
        Box(
            contentAlignment = Alignment.Center,
            modifier = card
                .then(if (eInk) Modifier else Modifier.shadow(4.dp, shape))
                .background(colors.surfaceContainerHighest, shape)
                .border(1.dp, if (eInk) colors.outline else colors.outlineVariant, shape),
        ) {
            Text(kanji, style = MaterialTheme.typography.displayMedium.ja(), color = colors.primary)
        }
    }
}

/** A manga page: slanted panels, speed lines around a face-off and a speech bubble. */
@Composable
fun MangaArt(modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    val accent = MaterialTheme.colorScheme.primary
    val eInk = LocalEInk.current
    EmptyArt(modifier) {
        Box(Modifier.size(104.dp, 148.dp).then(if (eInk) Modifier.border(1.dp, INK, shape) else Modifier.shadow(4.dp, shape)).clip(shape).background(PAPER)) {
            Canvas(Modifier.fillMaxSize().padding(8.dp)) { page(if (eInk) INK else accent) }
        }
    }
}

private fun DrawScope.page(accent: Color) {
    val w = size.width
    val h = size.height
    val gap = 4.dp.toPx()
    val line = Stroke(1.6.dp.toPx())
    fun panel(corners: List<Offset>) = Path().apply {
        moveTo(corners[0].x, corners[0].y)
        for (corner in corners.drop(1)) lineTo(corner.x, corner.y)
        close()
    }
    // The top panel, wide, with a slanted foot: speed lines run to its middle.
    val top = panel(listOf(Offset(0f, 0f), Offset(w, 0f), Offset(w, h * 0.36f), Offset(0f, h * 0.46f)))
    clipPath(top) {
        val center = Offset(w * 0.36f, h * 0.22f)
        for (i in 0 until 40) {
            val angle = i / 40f * 2 * PI.toFloat()
            val near = w * (0.26f + 0.05f * (i * 7 % 5))
            val way = Offset(cos(angle), sin(angle))
            drawLine(accent, center + way * near, center + way * (w * 1.2f), (0.6f + 0.5f * (i % 3)).dp.toPx())
        }
    }
    drawPath(top, INK, style = line)
    // Below to the right, read next: the bubble.
    val right = panel(listOf(Offset(w * 0.46f + gap, h * 0.415f + gap), Offset(w, h * 0.36f + gap), Offset(w, h), Offset(w * 0.40f + gap, h)))
    drawPath(right, INK, style = line)
    val bubble = Size(w * 0.32f, h * 0.34f)
    val at = Offset(w * 0.58f, h * 0.50f)
    drawOval(Color.White, at, bubble)
    drawOval(INK, at, bubble, style = line)
    for (i in 0..1) for (j in 0..3 - i) {
        // Two columns of writing.
        val sign = 3.2.dp.toPx()
        drawRect(INK, Offset(at.x + bubble.width * (0.65f - 0.32f * i) - sign / 2, at.y + bubble.height * (0.24f + 0.15f * j)), Size(sign, sign * 0.75f))
    }
    // To the left, last: a hill under a moon.
    val left = panel(listOf(Offset(0f, h * 0.46f + gap), Offset(w * 0.46f, h * 0.415f + gap), Offset(w * 0.40f, h), Offset(0f, h)))
    clipPath(left) {
        drawCircle(accent, w * 0.10f, Offset(w * 0.24f, h * 0.62f))
        drawOval(INK, Offset(-w * 0.25f, h * 0.84f), Size(w * 0.95f, h * 0.5f))
    }
    drawPath(left, INK, style = line)
}

private val PAPER = Color(0xFFF6F1E6)
private val INK = Color(0xFF1C1B20)
