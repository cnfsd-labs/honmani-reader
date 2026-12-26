package app.honmani.reader.desktop

import app.honmani.reader.audio.UiSound
import app.honmani.reader.audio.UiSoundPlayer
import java.io.InputStream
import javax.sound.sampled.AudioSystem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * The interface sounds (Settings → Appearance → Sounds) on the desktop: the phone app's clips,
 * silent while switched off, while speech is playing and where there is no Windows sound.
 */
class DesktopUiSounds(
    private val enabled: StateFlow<Boolean>,
    private val wordAudio: WindowsWordAudio,
    private val scope: CoroutineScope,
    private val allowAudio: Boolean = NativeWin32Loader.isWindows,
) : UiSoundPlayer {
    @Volatile
    override var readerSpeaking: Boolean = false

    override fun play(sound: UiSound) {
        if (!allowAudio || !enabled.value || readerSpeaking || wordAudio.playing) return
        scope.launch(Dispatchers.IO) { runCatching { playClip(sound) } }
    }

    private fun playClip(sound: UiSound) {
        val clip = open(sound) ?: return
        AudioSystem.getAudioInputStream(clip.buffered()).use { audio ->
            AudioSystem.getSourceDataLine(audio.format).use { line ->
                line.open(audio.format)
                line.start()
                val buffer = ByteArray(4_096)
                while (true) {
                    val read = audio.read(buffer)
                    if (read < 0) break
                    line.write(buffer, 0, read)
                }
                line.drain()
            }
        }
    }

    companion object {
        /** [sound]'s WAV file; the build copies them from the Android app. */
        fun open(sound: UiSound): InputStream? =
            DesktopUiSounds::class.java.getResourceAsStream("/sounds/ui_${sound.name.lowercase()}.wav")
    }
}
