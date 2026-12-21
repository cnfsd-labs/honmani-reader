package app.honmani.reader.desktop

import java.util.Locale
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Lightweight synthesized UI feedback tones for desktop when Settings -> Appearance -> Sounds
 * is enabled. Silent no-op when disabled, while speech is playing, or on headless/non-Windows
 * environments without audio output.
 */
class DesktopUiSounds(
    private val enabled: StateFlow<Boolean>,
    private val wordAudio: WindowsWordAudio,
    private val scope: CoroutineScope,
    private val allowAudio: Boolean = NativeWin32Loader.isWindows,
) {
    @Volatile
    var readerSpeaking: Boolean = false

    fun play(kind: String) {
        if (!allowAudio || !enabled.value || readerSpeaking || wordAudio.playing) return
        val tone = toneFor(kind) ?: return
        scope.launch(Dispatchers.IO) {
            playToneQuietly(tone.first, tone.second)
        }
    }

    private fun toneFor(kind: String): Pair<Double, Int>? = when (kind.lowercase(Locale.ROOT)) {
        "got_it", "confirm" -> 660.0 to 55
        "forgot" -> 330.0 to 70
        "session_done", "milestone" -> 880.0 to 90
        "mark" -> 520.0 to 40
        else -> null
    }

    private fun playToneQuietly(frequencyHz: Double, durationMs: Int) {
        runCatching {
            val sampleRate = 22_050f
            val format = AudioFormat(sampleRate, 16, 1, true, false)
            val sampleCount = ((sampleRate * durationMs) / 1_000f).toInt().coerceAtLeast(1)
            val pcm = ByteArray(sampleCount * 2)
            for (i in 0 until sampleCount) {
                val env = 1.0 - (i.toDouble() / sampleCount)
                val angle = 2.0 * PI * frequencyHz * i / sampleRate
                val sample = (sin(angle) * env * 6_000.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                pcm[i * 2] = (sample and 0xFF).toByte()
                pcm[i * 2 + 1] = ((sample ushr 8) and 0xFF).toByte()
            }
            AudioSystem.getSourceDataLine(format).use { line ->
                line.open(format)
                line.start()
                line.write(pcm, 0, pcm.size)
                line.drain()
                line.stop()
            }
        }
    }
}
