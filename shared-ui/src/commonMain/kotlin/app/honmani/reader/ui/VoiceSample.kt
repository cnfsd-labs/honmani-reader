package app.honmani.reader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.honmani.reader.anki.CardVoice
import app.honmani.reader.anki.VoiceException
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.anki.WordAudioPlayer
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.textOf
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_listen
import app.honmani.reader.sharedui.resources.ic_listen
import app.honmani.reader.sharedui.resources.voice_sample_failed
import app.honmani.reader.ui.anki.label
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/**
 * Plays a sample sentence with a [CardVoice] (Voice settings and the audiobook creator share it).
 * [playing] is true from the request until the sound ends; a failure leaves a readable [error].
 * Main thread only.
 */
class VoiceSamplePlayer(
    private val cacheDir: File,
    private val audio: WordAudioPlayer,
    private val readMessage: (StringResource, StringResource) -> String,
    private val scope: CoroutineScope,
) {
    var playing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var job: Job? = null

    /** Speaks [text] at [rate]; ignored while a sample is already on its way. */
    fun play(voice: CardVoice, text: String, rate: Double) {
        if (playing) return
        playing = true
        error = null
        job = scope.launch {
            try {
                // A new name each time: Windows keeps the file it played last locked.
                cacheDir.listFiles { old -> old.name.startsWith(FILE_NAME) }?.forEach { it.delete() }
                val file = File(cacheDir, "$FILE_NAME-${System.nanoTime()}.${voice.extension}")
                voice.speak(text, file, rate)
                val problem = audio.playFile(file, "voice sample")
                if (problem != null) {
                    fail(problem)
                } else {
                    audio.playingFlow.first { !it }
                    playing = false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: VoiceException) {
                fail(e.problem)
            } catch (e: java.io.IOException) {
                fail(VoiceProblem.FAILED)
            }
        }
    }

    private fun fail(problem: VoiceProblem) {
        error = readMessage(Res.string.voice_sample_failed, problem.label())
        playing = false
    }

    /** Stops the sound and any request still running. */
    fun stop() {
        job?.cancel()
        if (playing) audio.stop()
        playing = false
    }

    /** Stops playback and clears any previous error (e.g. when switching voices). */
    fun reset() {
        stop()
        error = null
    }

    private companion object {
        const val FILE_NAME = "voice-sample"
    }
}

/** A [VoiceSamplePlayer] that stops when the screen or dialog leaves the composition. */
@Composable
fun rememberVoiceSamplePlayer(): VoiceSamplePlayer {
    val container = LocalHonmaniContainer.current
    val scope = rememberCoroutineScope()
    val player = remember {
        VoiceSamplePlayer(
            cacheDir = container.cacheDir,
            audio = container.wordAudio,
            readMessage = { template, problem -> textOf(template, textOf(problem)) },
            scope = scope,
        )
    }
    DisposableEffect(player) { onDispose { player.stop() } }
    return player
}

/** The sample button: filled and with a speaker, so it is seen; its progress and any failure sit under it. */
@Composable
fun VoiceSampleButton(sample: VoiceSamplePlayer, enabled: Boolean, onClick: () -> Unit, horizontalPadding: Dp = 16.dp) {
    Column(modifier = Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            FilledTonalButton(
                enabled = enabled,
                onClick = onClick,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(painter = painterResource(Res.drawable.ic_listen), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.action_listen))
            }
            if (sample.playing) CircularProgressIndicator(modifier = Modifier.size(24.dp))
        }
        sample.error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}
