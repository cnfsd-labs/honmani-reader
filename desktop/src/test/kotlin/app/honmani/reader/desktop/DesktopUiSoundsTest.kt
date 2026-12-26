package app.honmani.reader.desktop

import app.honmani.reader.audio.UiSound
import javax.sound.sampled.AudioSystem
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopUiSoundsTest {
    @Test
    fun everySoundIsInTheProgramAndPlayable() {
        for (sound in UiSound.entries) {
            val clip = checkNotNull(DesktopUiSounds.open(sound)) { "$sound has no file" }
            AudioSystem.getAudioInputStream(clip.buffered()).use { assertTrue("$sound is empty", it.frameLength > 0) }
        }
    }
}
