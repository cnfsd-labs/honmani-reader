@file:OptIn(ExperimentalMaterial3Api::class)

package app.honmani.reader.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.audio.AmbiencePlayer
import app.honmani.reader.audio.AmbienceScene
import app.honmani.reader.data.settings.AmbienceSettings
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.ambience_close
import app.honmani.reader.sharedui.resources.ambience_off
import app.honmani.reader.sharedui.resources.ambience_rain
import app.honmani.reader.sharedui.resources.ambience_sea
import app.honmani.reader.sharedui.resources.ambience_stream
import app.honmani.reader.sharedui.resources.ambience_timer
import app.honmani.reader.sharedui.resources.ambience_timer_off
import app.honmani.reader.sharedui.resources.ambience_volume
import app.honmani.reader.sharedui.resources.ambience_volume_value
import app.honmani.reader.sharedui.resources.settings_ambience
import app.honmani.reader.sharedui.resources.settings_ambience_details
import app.honmani.reader.ui.PlainSlider
import app.honmani.reader.ui.theme.LocalEInk
import app.honmani.reader.ui.theme.ja
import kotlin.math.roundToInt
import kotlin.random.Random
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** The name of a background sound. */
val AmbienceScene.label: StringResource
    get() = when (this) {
        AmbienceScene.OFF -> Res.string.ambience_off
        AmbienceScene.RAIN -> Res.string.ambience_rain
        AmbienceScene.STREAM -> Res.string.ambience_stream
        AmbienceScene.SEA -> Res.string.ambience_sea
    }

/** The kanji on a scene's tile, as the tabs of the app wear theirs. */
private val AmbienceScene.kanji: String
    get() = when (this) {
        AmbienceScene.OFF -> "無"
        AmbienceScene.RAIN -> "雨"
        AmbienceScene.STREAM -> "川"
        AmbienceScene.SEA -> "海"
    }

/** [scene]'s recording (`scripts/sounds/ambience.sh`), null for silence. */
suspend fun ambienceRecording(scene: AmbienceScene): ByteArray? =
    if (scene == AmbienceScene.OFF) null else Res.readBytes("files/ambience/${scene.name.lowercase()}.wav")

/** Plays the chosen background sound while this is on screen (a book, a manga) and the app in front. */
@Composable
fun AmbienceWhileReading(reading: Boolean = true) {
    val player = LocalHonmaniContainer.current.ambience
    // One for each opening of a book: a turned or unlocked phone is still the same.
    val holder = rememberSaveable(reading) { Random.nextLong() }
    LifecycleStartEffect(player, reading) {
        if (reading) player.hold(holder)
        onStopOrDispose { player.release(holder) }
    }
}

/** Settings → Reading: which sound, and how loud. */
@Composable
fun AmbienceSection() {
    ListItem(
        headlineContent = { Text(stringResource(Res.string.settings_ambience)) },
        supportingContent = {
            Column {
                Text(stringResource(Res.string.settings_ambience_details))
                AmbienceChoice(Modifier.padding(top = 12.dp))
            }
        },
    )
}

/** The same choice over an open book or manga. */
@Composable
fun AmbienceDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.settings_ambience)) },
        text = { AmbienceChoice(Modifier.verticalScroll(rememberScrollState()), timer = true) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.ambience_close)) } },
    )
}

@Composable
private fun AmbienceChoice(modifier: Modifier = Modifier, timer: Boolean = false) {
    val container = LocalHonmaniContainer.current
    val settings = container.ambienceSettings
    val scene by settings.scene.collectAsStateWithLifecycle()
    val volume by settings.volume.collectAsStateWithLifecycle()
    // Heard here once one is chosen, not already when the settings are opened.
    var trying by remember { mutableStateOf(false) }
    AmbienceWhileReading(trying)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = modifier) {
        // All in one row; two rows when large text needs the room.
        val perRow = if (LocalDensity.current.fontScale > 1.4f) 2 else AmbienceScene.entries.size
        for (row in AmbienceScene.entries.chunked(perRow)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().selectableGroup()) {
                for (option in row) {
                    SceneTile(option, selected = option == scene, Modifier.weight(1f)) {
                        trying = true
                        container.ambience.choose(option)
                    }
                }
            }
        }
        // Always there, so the dialog keeps its size.
        val name = stringResource(Res.string.ambience_volume)
        val value = stringResource(Res.string.ambience_volume_value, volume)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 4.dp)) {
            Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.clearAndSetSemantics {})
            PlainSlider(
                value = volume.toFloat(),
                onValueChange = {
                    trying = true
                    settings.setVolume(it.roundToInt())
                    container.ambience.choose(scene)
                },
                enabled = scene != AmbienceScene.OFF,
                valueRange = AmbienceSettings.MIN_VOLUME.toFloat()..AmbienceSettings.MAX_VOLUME.toFloat(),
                modifier = Modifier.weight(1f).semantics {
                    contentDescription = name
                    stateDescription = value
                },
            )
        }
        if (timer) TimerChoice(enabled = scene != AmbienceScene.OFF)
    }
}

/** For reading in bed: the sound fades out by itself after a while. */
@Composable
private fun TimerChoice(enabled: Boolean) {
    val player = LocalHonmaniContainer.current.ambience
    val timer by player.timer.collectAsStateWithLifecycle()
    Column {
        Text(
            stringResource(Res.string.ambience_timer),
            style = MaterialTheme.typography.labelLarge,
            color = LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.38f),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
            for (minutes in listOf(null) + AmbiencePlayer.TIMERS) {
                FilterChip(
                    selected = timer?.minutes == minutes,
                    enabled = enabled,
                    onClick = { player.stopAfter(minutes) },
                    label = { Text(if (minutes == null) stringResource(Res.string.ambience_timer_off) else minutes.toString()) },
                )
            }
        }
    }
}

@Composable
private fun SceneTile(scene: AmbienceScene, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val eInk = LocalEInk.current
    val colors = MaterialTheme.colorScheme
    Surface(
        selected = selected,
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = when {
            eInk -> colors.surface
            selected -> colors.primaryContainer
            else -> colors.surfaceContainerHighest
        },
        contentColor = if (selected && !eInk) colors.onPrimaryContainer else colors.onSurface,
        border = when {
            selected -> BorderStroke(2.dp, colors.primary)
            eInk -> BorderStroke(1.dp, colors.outline)
            else -> null
        },
        modifier = modifier.semantics { role = Role.RadioButton },
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp, vertical = 10.dp)) {
            Text(scene.kanji, style = MaterialTheme.typography.headlineSmall.ja(), modifier = Modifier.clearAndSetSemantics {})
            Text(
                stringResource(scene.label),
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}
