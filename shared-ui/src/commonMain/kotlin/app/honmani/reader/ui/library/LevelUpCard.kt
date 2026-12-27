package app.honmani.reader.ui.library

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.stats.LevelMoment
import app.honmani.reader.data.stats.LevelTitles
import app.honmani.reader.data.stats.ReadingLevel
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.level_up_continue
import app.honmani.reader.sharedui.resources.level_up_new_title
import app.honmani.reader.sharedui.resources.level_up_progress
import app.honmani.reader.sharedui.resources.level_up_title
import app.honmani.reader.sharedui.resources.progress_level
import app.honmani.reader.sharedui.resources.progress_to_next
import app.honmani.reader.ui.progress.LevelRing
import app.honmani.reader.ui.stats.number
import app.honmani.reader.ui.theme.CelebrationDialog
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.HapticSteps
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.rememberHaptics
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * A level reached: the ring fills up, the number turns to the new one amid petals and the ring
 * starts over. Without animations the card is simply there. [onReached] is the moment the number
 * turns, for a sound.
 */
@Composable
fun LevelUpDialog(moment: LevelMoment, level: ReadingLevel, onReached: () -> Unit, onShowProgress: () -> Unit, onDismiss: () -> Unit) {
    val motion = LocalMotionEnabled.current
    // Once per level, also when the screen is rotated meanwhile.
    var reached by rememberSaveable { mutableStateOf(false) }
    val playing = remember { motion && !reached }
    val ring = remember { Animatable(if (playing) RING_FROM else level.fraction) }
    val pop = remember { Animatable(1f) }
    val ripple = remember { Animatable(1f) }
    val currentOnReached by rememberUpdatedState(onReached)
    val haptics = rememberHaptics()
    LaunchedEffect(Unit) {
        if (reached) return@LaunchedEffect
        if (playing) {
            val ticks = HapticSteps(RING_FROM, RING_TICKS)
            ring.animateTo(1f, tween(FILL_MS, delayMillis = FILL_DELAY_MS, easing = FastOutSlowInEasing)) {
                ticks.update(value)?.let(haptics::perform)
            }
        }
        reached = true
        haptics.perform(Haptic.Confirm)
        currentOnReached()
        if (!playing) return@LaunchedEffect
        launch {
            pop.snapTo(1.6f)
            pop.animateTo(1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow))
        }
        launch {
            ripple.snapTo(0f)
            ripple.animateTo(1f, tween(RIPPLE_MS))
        }
        ring.snapTo(0f)
        ring.animateTo(level.fraction, tween(FILL_MS, delayMillis = FILL_DELAY_MS, easing = FastOutSlowInEasing))
    }
    val accent = MaterialTheme.colorScheme.primary
    // How far the next one is comes with the number, not before it.
    val told by animateFloatAsState(if (reached) 1f else 0f, motionEffects(), label = "level told")
    val telling = Modifier.graphicsLayer { alpha = told }
    CelebrationDialog(onDismiss = onDismiss, start = reached) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 24.dp, end = 24.dp, top = 32.dp, bottom = 16.dp),
        ) {
            Box(
                modifier = Modifier.drawBehind {
                    val t = ripple.value
                    if (t < 1f) drawCircle(accent, radius = size.minDimension * (0.5f + 0.35f * t), alpha = 0.7f * (1f - t), style = Stroke(3.dp.toPx() * (1f - t)))
                },
            ) {
                LevelRing(if (reached) moment.level else moment.level - 1, { ring.value }, numberScale = { pop.value })
            }
            Text(
                if (reached) stringResource(Res.string.level_up_title, moment.level) else stringResource(Res.string.progress_level, moment.level - 1),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp).semantics { heading() },
            )
            val title = stringResource(LevelTitles.titleFor(if (reached) moment.level else moment.level - 1))
            Text(
                if (moment.newTitle && reached) stringResource(Res.string.level_up_new_title, title) else title,
                style = MaterialTheme.typography.titleMedium,
                color = if (moment.newTitle && reached) accent else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(Res.string.progress_to_next, number(level.nextLevelAt - level.characters), level.level + 1),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = telling,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 12.dp),
            ) {
                TextButton(onClick = onShowProgress) { Text(stringResource(Res.string.level_up_progress)) }
                Button(onClick = onDismiss) { Text(stringResource(Res.string.level_up_continue)) }
            }
        }
    }
}

/** The ring is nearly full when the card opens: the level was reached moments ago. */
private const val RING_FROM = 0.7f

/** Ticks in a whole ring: five on the way from [RING_FROM] to the full one. */
private const val RING_TICKS = 20
private const val FILL_MS = 700
private const val FILL_DELAY_MS = 250
private const val RIPPLE_MS = 700
