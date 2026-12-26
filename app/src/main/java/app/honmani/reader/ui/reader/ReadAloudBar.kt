package app.honmani.reader.ui.reader

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.honmani.reader.data.settings.ReadAloudSettings
import app.honmani.reader.readaloud.AudiobookStore
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.audiobook_delay_decrease
import app.honmani.reader.sharedui.resources.audiobook_delay_increase
import app.honmani.reader.sharedui.resources.audiobook_delay_reset
import app.honmani.reader.sharedui.resources.audiobook_delay_title
import app.honmani.reader.sharedui.resources.audiobook_delay_value
import app.honmani.reader.sharedui.resources.audiobook_delay_zero
import app.honmani.reader.sharedui.resources.ic_my_location
import app.honmani.reader.sharedui.resources.ic_pause
import app.honmani.reader.sharedui.resources.ic_skip_next
import app.honmani.reader.sharedui.resources.ic_skip_previous
import app.honmani.reader.sharedui.resources.read_aloud_close
import app.honmani.reader.sharedui.resources.read_aloud_follow
import app.honmani.reader.sharedui.resources.read_aloud_next
import app.honmani.reader.sharedui.resources.read_aloud_pause
import app.honmani.reader.sharedui.resources.read_aloud_play
import app.honmani.reader.sharedui.resources.read_aloud_previous
import app.honmani.reader.sharedui.resources.read_aloud_speed
import app.honmani.reader.sharedui.resources.read_aloud_speed_label
import app.honmani.reader.ui.PlainTrack
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.LocalMotionEnabled
import app.honmani.reader.ui.theme.motionEffects
import app.honmani.reader.ui.theme.motionSpatial
import app.honmani.reader.ui.theme.rememberHaptics
import java.text.DecimalFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * The control bar over the bottom of the reader while the book is followed aloud: close, the
 * sentence before and after around play or pause (in the middle), and the speed (tapping opens a
 * slider above the bar without resizing the page). It knows nothing about speech: the caller says
 * whether it [playing], what speed to show and an optional [message] (with an optional
 * [onMessageAction] button), so other readers of the text, such as an audiobook, can use it.
 * Every button has a content description; the row fits 360 dp wide at the largest font size.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    /** Optional audiobook sync delay in ms (-4000..+4000); shown in the floating card when [onOffsetChange] is set. */
    offsetMs: Long = 0L,
    onOffsetChange: ((Long) -> Unit)? = null,
    onMainBarHeightPx: (Int) -> Unit = {},
    controlsEnabled: Boolean = true,
    message: String? = null,
    messageAction: String? = null,
    onMessageAction: () -> Unit = {},
    previousDescription: String = stringResource(Res.string.read_aloud_previous),
    nextDescription: String = stringResource(Res.string.read_aloud_next),
    closeDescription: String = stringResource(Res.string.read_aloud_close),
) {
    var speedOpen by remember { mutableStateOf(false) }
    // Back closes the speed card first, before it ends reading (the caller's handler, registered earlier).
    BackHandler(enabled = speedOpen) { speedOpen = false }
    // The sliders' own states hold the values being chosen: with onValueChange set, the slider leaves updating them to us.
    val rateSlider = remember {
        SliderState(ReadAloudSettings.snapRate(rate), ReadAloudSettings.RATE_STEPS, ReadAloudSettings.MIN_RATE..ReadAloudSettings.MAX_RATE)
    }
    LaunchedEffect(rate) { rateSlider.value = ReadAloudSettings.snapRate(rate) }
    val draftRate = ReadAloudSettings.snapRate(rateSlider.value)
    val offsetSlider = remember {
        SliderState(offsetSeconds(offsetMs), 0, (AudiobookStore.MIN_OFFSET_MS / 1_000f)..(AudiobookStore.MAX_OFFSET_MS / 1_000f))
    }
    LaunchedEffect(offsetMs) { offsetSlider.value = offsetSeconds(offsetMs) }
    val draftOffsetMs = offsetMsOf(offsetSlider.value)
    val motion = LocalMotionEnabled.current
    val haptics = rememberHaptics()
    val horizontalInsets = WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)
        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))

    Column(modifier = modifier.fillMaxWidth()) {
        // Floats above the bar (not counted in onMainBarHeightPx) so adjusting speed or sync never resizes or jumps the page.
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
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        val draftLabel = stringResource(Res.string.read_aloud_speed_label, RATE_FORMAT.format(draftRate))
                        val sliderDesc = stringResource(Res.string.read_aloud_speed, draftLabel)
                        Text(
                            text = draftLabel,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.widthIn(min = 44.dp),
                        )
                        Slider(
                            state = rateSlider,
                            onValueChange = { raw ->
                                val snapped = ReadAloudSettings.snapRate(raw)
                                if (snapped != ReadAloudSettings.snapRate(rateSlider.value)) {
                                    if (abs(snapped - 1f) < 0.001f) haptics.perform(Haptic.Tick)
                                    rateSlider.value = snapped
                                }
                            },
                            track = { PlainTrack(it) },
                            onValueChangeFinished = { onRateChange(ReadAloudSettings.snapRate(rateSlider.value)) },
                            modifier = Modifier
                                .weight(1f)
                                .semantics { contentDescription = sliderDesc },
                        )
                        TextButton(
                            onClick = {
                                rateSlider.value = 1f
                                haptics.perform(Haptic.Tick)
                                onRateChange(1f)
                            },
                            enabled = abs(draftRate - 1f) > 0.001f,
                            contentPadding = PaddingValues(horizontal = 8.dp),
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(stringResource(Res.string.read_aloud_speed_label, RATE_FORMAT.format(1f)))
                        }
                    }
                    if (onOffsetChange != null) {
                        HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        val formattedOffset = formatOffsetSeconds(draftOffsetMs)
                        val delayDesc = stringResource(Res.string.audiobook_delay_value, formattedOffset)
                        val decreaseDesc = stringResource(Res.string.audiobook_delay_decrease)
                        val increaseDesc = stringResource(Res.string.audiobook_delay_increase)
                        val resetDesc = stringResource(Res.string.audiobook_delay_reset)
                        val applyOffset = { nextMs: Long ->
                            val snapped = AudiobookStore.snapOffsetMs(nextMs)
                            offsetSlider.value = offsetSeconds(snapped)
                            haptics.perform(Haptic.Tick)
                            onOffsetChange(snapped)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(Res.string.audiobook_delay_title),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = formattedOffset,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Spacer(Modifier.weight(1f))
                                TextButton(
                                    onClick = { applyOffset(0L) },
                                    enabled = draftOffsetMs != 0L,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .semantics { contentDescription = resetDesc },
                                ) {
                                    Text(stringResource(Res.string.audiobook_delay_zero))
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                TextButton(
                                    onClick = { applyOffset(draftOffsetMs - AudiobookStore.OFFSET_STEP_MS) },
                                    enabled = draftOffsetMs > AudiobookStore.MIN_OFFSET_MS,
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier
                                        .widthIn(min = 44.dp)
                                        .heightIn(min = 48.dp)
                                        .semantics { contentDescription = decreaseDesc },
                                ) {
                                    Text("−", style = MaterialTheme.typography.titleMedium)
                                }
                                Slider(
                                    state = offsetSlider,
                                    onValueChange = { seconds ->
                                        val snapped = offsetMsOf(seconds)
                                        if (snapped != offsetMsOf(offsetSlider.value)) {
                                            if (snapped == 0L) haptics.perform(Haptic.Tick)
                                            offsetSlider.value = offsetSeconds(snapped)
                                        }
                                    },
                                    track = { PlainTrack(it) },
                                    onValueChangeFinished = {
                                        onOffsetChange(offsetMsOf(offsetSlider.value))
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .semantics { contentDescription = delayDesc },
                                )
                                TextButton(
                                    onClick = { applyOffset(draftOffsetMs + AudiobookStore.OFFSET_STEP_MS) },
                                    enabled = draftOffsetMs < AudiobookStore.MAX_OFFSET_MS,
                                    contentPadding = PaddingValues(horizontal = 6.dp),
                                    modifier = Modifier
                                        .widthIn(min = 44.dp)
                                        .heightIn(min = 48.dp)
                                        .semantics { contentDescription = increaseDesc },
                                ) {
                                    Text("+", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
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
                            Icon(painterResource(Res.drawable.ic_skip_previous), contentDescription = previousDescription)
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
                                    painterResource(Res.drawable.ic_pause),
                                    contentDescription = stringResource(Res.string.read_aloud_pause),
                                    modifier = Modifier.size(28.dp),
                                )
                            } else {
                                Icon(
                                    Icons.Filled.PlayArrow,
                                    contentDescription = stringResource(Res.string.read_aloud_play),
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                    }
                    Cell {
                        IconButton(onClick = onNext, enabled = controlsEnabled) {
                            Icon(painterResource(Res.drawable.ic_skip_next), contentDescription = nextDescription)
                        }
                    }
                    Cell {
                        val shown = stringResource(Res.string.read_aloud_speed_label, RATE_FORMAT.format(draftRate))
                        val hasOffset = onOffsetChange != null && draftOffsetMs != 0L
                        val offsetLabel = if (hasOffset) formatOffsetSeconds(draftOffsetMs) else null
                        val described = if (offsetLabel != null) {
                            stringResource(Res.string.read_aloud_speed, shown) + ", " + stringResource(Res.string.audiobook_delay_value, offsetLabel)
                        } else {
                            stringResource(Res.string.read_aloud_speed, shown)
                        }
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
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(shown, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
                                    if (offsetLabel != null) {
                                        Text(
                                            offsetLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            softWrap = false,
                                            overflow = TextOverflow.Clip,
                                        )
                                    }
                                }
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
    val label = stringResource(Res.string.read_aloud_follow)
    FilledTonalButton(onClick = onClick, modifier = modifier.semantics { contentDescription = label }) {
        Icon(painterResource(Res.drawable.ic_my_location), contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

private val RATE_FORMAT = DecimalFormat("0.##")
private const val MAX_LABEL_FONT_SCALE = 1.3f

/** A sync delay in ms as the delay slider's seconds, snapped to its steps. */
internal fun offsetSeconds(offsetMs: Long): Float = AudiobookStore.snapOffsetMs(offsetMs) / 1_000f

/** The delay slider's [seconds] as a sync delay in ms, snapped to its steps; the inverse of [offsetSeconds]. */
internal fun offsetMsOf(seconds: Float): Long = AudiobookStore.snapOffsetMs((seconds * 1_000.0).roundToLong())

internal fun formatOffsetSeconds(offsetMs: Long): String {
    val tenths = AudiobookStore.snapOffsetMs(offsetMs) / AudiobookStore.OFFSET_STEP_MS
    val whole = abs(tenths) / 10
    val frac = abs(tenths) % 10
    val sign = when {
        tenths > 0 -> "+"
        tenths < 0 -> "−"
        else -> ""
    }
    return String.format(Locale.US, "%s%d.%ds", sign, whole, frac)
}
