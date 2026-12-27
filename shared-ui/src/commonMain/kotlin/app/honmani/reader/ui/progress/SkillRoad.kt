package app.honmani.reader.ui.progress

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.difficulty.DifficultyBand
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.skill_road_description
import app.honmani.reader.sharedui.resources.skill_road_native
import app.honmani.reader.sharedui.resources.skill_to_next
import app.honmani.reader.ui.difficultyBand
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionTween
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The skill as a road with a stretch per JLPT level, filled up to where the reader is, and how
 * many points the next level is away.
 */
@Composable
fun SkillRoad(skill: Int, modifier: Modifier = Modifier) {
    val here = DifficultyBand.of(skill)
    val eInk = LocalEInk.current
    val fill = MaterialTheme.colorScheme.primary
    val track = if (eInk) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
    val outline = MaterialTheme.colorScheme.outline
    val pin = MaterialTheme.colorScheme.onSurface
    val pinEdge = MaterialTheme.colorScheme.surfaceContainer
    // The road is walked from the start when it appears.
    val walked = remember { Animatable(0f) }
    val spec = motionTween<Float>(WALK_MS)
    val motion = LocalMotionEnabled.current
    LaunchedEffect(skill) { if (motion) walked.animateTo(skill.toFloat(), spec) else walked.snapTo(skill.toFloat()) }
    val description = stringResource(Res.string.skill_road_description, skill, difficultyBand(skill))
    val native = stringResource(Res.string.skill_road_native)
    fun DifficultyBand.label() = if (this == DifficultyBand.BEYOND_N1) native else name
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Column(modifier = Modifier.clearAndSetSemantics { contentDescription = description }) {
            Canvas(modifier = Modifier.fillMaxWidth().height(20.dp)) {
                val bar = 10.dp.toPx()
                val gap = 3.dp.toPx()
                val top = (size.height - bar) / 2
                val radius = CornerRadius(bar / 2)
                val at = walked.value
                for (band in DifficultyBand.entries) {
                    val from = band.lowest / 100f * size.width + if (band.lowest > 0) gap / 2 else 0f
                    val to = band.highest / 100f * size.width - if (band.highest < 100) gap / 2 else 0f
                    val box = Size(to - from, bar)
                    drawRoundRect(track, Offset(from, top), box, radius)
                    if (eInk) drawRoundRect(outline, Offset(from, top), box, radius, style = Stroke(1.dp.toPx()))
                    val share = ((at - band.lowest) / (band.highest - band.lowest)).coerceIn(0f, 1f)
                    if (share > 0f) drawRoundRect(fill, Offset(from, top), Size((box.width * share).coerceAtLeast(bar), bar), radius)
                }
                val x = (at / 100f * size.width).coerceIn(size.height / 2, size.width - size.height / 2)
                drawCircle(pinEdge, size.height / 2, Offset(x, center.y))
                drawCircle(pin, size.height / 2 - 3.dp.toPx(), Offset(x, center.y))
                drawCircle(fill, size.height / 2 - 6.dp.toPx(), Offset(x, center.y))
            }
            // Marks on a drawing with little room each: they grow only a little with a large font, the text around says it all.
            val style = MaterialTheme.typography.labelSmall.let { it.copy(fontSize = it.fontSize * minOf(1f, 1.25f / LocalDensity.current.fontScale)) }
            Row(modifier = Modifier.fillMaxWidth()) {
                for (band in DifficultyBand.entries) {
                    Text(
                        band.label(),
                        style = style,
                        fontWeight = if (band == here) FontWeight.Bold else null,
                        color = if (band == here) fill else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Visible,
                        modifier = Modifier.weight((band.highest - band.lowest).toFloat()),
                    )
                }
            }
        }
        here.next?.let { next ->
            val points = here.highest + 1 - skill
            Text(
                pluralStringResource(Res.plurals.skill_to_next, points, points, next.label()),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

private const val WALK_MS = 1_100
