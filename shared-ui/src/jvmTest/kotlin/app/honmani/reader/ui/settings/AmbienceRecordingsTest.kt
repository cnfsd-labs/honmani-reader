package app.honmani.reader.ui.settings

import app.honmani.reader.audio.AmbienceRecording
import app.honmani.reader.audio.AmbienceScene
import app.honmani.reader.audio.AmbienceSound
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The background sounds the app ships (`scripts/sounds/ambience.sh`). */
class AmbienceRecordingsTest {
    /** Loud enough to hear, quiet enough to read by, about as loud as each other, and never cut off at the top. */
    @Test
    fun everySceneHasARecordingThatIsQuietAndAboutAsLoudAsTheOthers() {
        for (scene in AmbienceScene.entries - AmbienceScene.OFF) {
            val recording = runBlocking { ambienceRecording(scene) }?.let(AmbienceRecording::of)
            assertNotNull("$scene", recording)
            val samples = FloatArray(AmbienceSound.RATE * 2 * 90).also { AmbienceSound(recording!!, Random(2)).fill(it) }
            val decibels = 20 * log10(sqrt(samples.sumOf { (it * it).toDouble() } / samples.size))
            assertTrue("$scene $decibels", decibels in -40.0..-30.0)
            assertTrue("$scene peak", samples.maxOf(::abs) < 0.6f)
        }
    }

    @Test
    fun offHasNone() = assertNull(runBlocking { ambienceRecording(AmbienceScene.OFF) })
}
