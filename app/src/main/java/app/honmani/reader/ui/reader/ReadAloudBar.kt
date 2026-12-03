package app.honmani.reader.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.honmani.reader.R
import app.honmani.reader.data.settings.ReadAloudSettings
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.rememberHaptics
import java.text.DecimalFormat
import kotlin.math.abs

/**
 * The control bar over the bottom of the reader while the book is followed aloud: close, the
 * sentence before and after around play or pause (in the middle), and the speed (tapping opens a
 * slider above the bar without resizing the page). It knows nothing about speech: the caller says
 * whether it [playing], what speed to show and an optional [message] (with an optional
 * [onMessageAction] button), so other readers of the text, such as an audiobook, can use it.
 * Every button has a content description; the row fits 360 dp wide at the largest font size.
 */
@Composable
fun ReadAloudBar(
    playing: Boolean,
    rate: Float,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onRateChange: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onMainBarHeightPx: (Int) -> Unit = {},
    controlsEnabled: Boolean = true,
    message: String? = null,
    messageAction: String? = null,
    onMessageAction: () -> Unit = {},
    previousDescription: String = stringResource(R.string.read_aloud_previous),
    nextDescription: String = stringResource(R.string.read_aloud_next),
    closeDescription: String = stringResource(R.string.read_aloud_close),
) {
    var speedOpen by remember { mutableStateOf(false) }
    var draftRate by remember { mutableFloatStateOf(ReadAloudSettings.snapRate(rate)) }
    LaunchedEffect(rate) { draftRate = ReadAloudSettings.snapRate(rate) }
    val motion = LocalMotionEnabled.current
    val haptics = rememberHaptics()
    val horizontalInsets = WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)
        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))

    Column(modifier = modifier.fillMaxWidth()) {
        // Floats above the bar (not counted in onMainBarHeightPx) so adjusting speed never resizes or jumps the page.
        AnimatedVisibility(
            visible = speedOpen,
            enter = if (motion) fadeIn(motionEffects()) + expandVertically(motionSpatial()) else EnterTransition.None,
            exit = if (motion) fadeOut(motionEffects()) + shrinkVertically(motionSpatial()) else ExitTransition.None,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(horizontalInsets)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                ) {
                    val draftLabel = stringResource(R.string.read_aloud_speed_label, RATE_FORMAT.format(draftRate))
                    val sliderDesc = stringResource(R.string.read_aloud_speed, draftLabel)
                    Text(
                        text = draftLabel,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.widthIn(min = 44.dp),
                    )
                    Slider(
                        value = draftRate,
                        onValueChange = { raw ->
                            val snapped = ReadAloudSettings.snapRate(raw)
                            if (snapped != draftRate) {
                                if (abs(snapped - 1f) < 0.001f) haptics.perform(Haptic.Tick)
                                draftRate = snapped
                            }
                        },
                        onValueChangeFinished = { onRateChange(draftRate) },
                        valueRange = ReadAloudSettings.MIN_RATE..ReadAloudSettings.MAX_RATE,
                        steps = ReadAloudSettings.RATE_STEPS,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { contentDescription = sliderDesc },
                    )
                    TextButton(
                        onClick = {
                            draftRate = 1f
                            haptics.perform(Haptic.Tick)
                            onRateChange(1f)
                        },
                        enabled = abs(draftRate - 1f) > 0.001f,
                        contentPadding = PaddingValues(horizontal = 8.dp),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(stringResource(R.string.read_aloud_speed_label, RATE_FORMAT.format(1f)))
                    }
                }
            }
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .onSizeChanged { onMainBarHeightPx(it.height) },
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 3.dp,
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.windowInsetsPadding(
                    WindowInsets.navigationBars.union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal)),
                ),
            ) {
                if (message != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 8.dp),
                    ) {
                        Text(
                            message,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (messageAction != null) TextButton(onClick = onMessageAction) { Text(messageAction) }
                    }
                }
                // Five equal cells, so Pause sits exactly in the middle whatever the speed label is.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                ) {
                    Cell {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Filled.Close, contentDescription = closeDescription)
                        }
                    }
                    Cell {
                        IconButton(onClick = onPrevious, enabled = controlsEnabled) {
                            Icon(painterResource(R.drawable.ic_skip_previous), contentDescription = previousDescription)
                        }
                    }
                    Cell {
                        FilledTonalIconButton(
                            onClick = onPlayPause,
                            enabled = controlsEnabled,
                            modifier = Modifier.size(52.dp),
                        ) {
                            if (playing) {
                                Icon(
                                    painterResource(R.drawable.ic_pause),
                                    contentDescription = stringResource(R.string.read_aloud_pause),
                                    modifier = Modifier.size(28.dp),
                                )
                            } else {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(R.string.read_aloud_play),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                    Cell {
                        IconButton(onClick = onNext, enabled = controlsEnabled) {
                            Icon(painterResource(R.drawable.ic_skip_next), contentDescription = nextDescription)
                        }
                    }
                    Cell {
                        val shown = stringResource(R.string.read_aloud_speed_label, RATE_FORMAT.format(draftRate))
                        val described = stringResource(R.string.read_aloud_speed, shown)
                        val density = LocalDensity.current
                        // A speed label that grows with the font would not fit its cell on a narrow screen.
                        CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(MAX_LABEL_FONT_SCALE))) {
                            TextButton(
                                onClick = { speedOpen = !speedOpen },
                                colors = if (speedOpen) {
                                    ButtonDefaults.textButtonColors(
                                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                } else {
                                    ButtonDefaults.textButtonColors()
                                },
                                contentPadding = PaddingValues(horizontal = 4.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 48.dp)
                                    .semantics { contentDescription = described },
                            ) {
                                Text(shown, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.Cell(content: @Composable () -> Unit) {
    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) { content() }
}

/** Shown over the bar while the reader has taken control of the page: brings the view back to what is read. */
@Composable
fun FollowButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.read_aloud_follow)
    FilledTonalButton(onClick = onClick, modifier = modifier.semantics { contentDescription = label }) {
        Icon(painterResource(R.drawable.ic_my_location), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

private val RATE_FORMAT = DecimalFormat("0.##")
private const val MAX_LABEL_FONT_SCALE = 1.3f
