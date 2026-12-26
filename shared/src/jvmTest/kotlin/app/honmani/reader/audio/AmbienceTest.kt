package app.honmani.reader.audio

import app.honmani.reader.data.settings.AmbienceSettings
import app.honmani.reader.data.ai.InMemoryKeyValueStore
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbienceTest {
    private val scenes = AmbienceScene.entries - AmbienceScene.OFF

    private fun seconds(scene: AmbienceScene, count: Int, seed: Long = 5): FloatArray =
        FloatArray(AmbienceSound.RATE * 2 * count).also { AmbienceSound(scene, seed).fill(it) }

    private fun decibels(samples: FloatArray): Double = 20 * log10(sqrt(samples.sumOf { (it * it).toDouble() } / samples.size))

    /** Loud enough to hear, quiet enough to read by, and never cut off at the top. */
    @Test
    fun everySceneIsQuietAndAboutAsLoudAsTheOthers() {
        for (scene in scenes) {
            val samples = seconds(scene, 30)
            assertTrue("$scene ${decibels(samples)}", decibels(samples) in -42.0..-26.0)
            assertTrue("$scene peak", samples.maxOf(::abs) < 0.6f)
        }
    }

    @Test
    fun offIsSilent() = assertArrayEquals(FloatArray(AmbienceSound.RATE * 2), seconds(AmbienceScene.OFF, 1), 0f)

    @Test
    fun aSeedRepeatsARunAndAnotherOneDoesNot() {
        assertArrayEquals(seconds(AmbienceScene.RAIN, 1, seed = 3), seconds(AmbienceScene.RAIN, 1, seed = 3), 0f)
        assertFalse(seconds(AmbienceScene.RAIN, 1, seed = 3).contentEquals(seconds(AmbienceScene.RAIN, 1, seed = 4)))
    }

    private class Recorder : AmbienceOutput {
        val blocks = CopyOnWriteArrayList<ShortArray>()

        @Volatile
        var closed = false

        override fun write(samples: ShortArray): Boolean {
            blocks += samples.copyOf()
            Thread.sleep(1)
            return true
        }

        override fun close() {
            closed = true
        }
    }

    private fun eventually(what: String, condition: () -> Boolean) {
        val until = System.nanoTime() + 10_000_000_000
        while (!condition()) {
            assertTrue(what, System.nanoTime() < until)
            Thread.sleep(5)
        }
    }

    @Test
    fun itPlaysWhileABookIsOpenAndFadesOutAfterwards() {
        val settings = AmbienceSettings(InMemoryKeyValueStore())
        val outputs = CopyOnWriteArrayList<Recorder>()
        val player = AmbiencePlayer(settings, open = { Recorder().also(outputs::add) })
        player.hold("book")
        assertTrue("nothing runs while off", outputs.isEmpty())
        player.choose(AmbienceScene.STREAM)
        eventually("plays") { outputs.size == 1 && outputs[0].blocks.size > 60 }
        assertTrue(player.playing)
        player.release("book")
        eventually("stops") { outputs[0].closed && !player.playing }
        val blocks = outputs[0].blocks
        assertTrue("starts silent", blocks.first().take(40).all { abs(it.toInt()) < 40 })
        assertTrue("ends silent", blocks.last().takeLast(200).all { abs(it.toInt()) < 100 })
        player.hold("manga")
        eventually("plays again") { outputs.size == 2 && outputs[1].blocks.isNotEmpty() }
        player.release("manga")
        eventually("stops again") { outputs[1].closed }
    }

    @Test
    fun speechMakesItQuieter() {
        val settings = AmbienceSettings(InMemoryKeyValueStore()).apply { setScene(AmbienceScene.RAIN) }
        val output = Recorder()
        var speaking = false
        val player = AmbiencePlayer(settings, open = { output }, speaking = { speaking })
        fun level(blocks: List<ShortArray>) = blocks.sumOf { block -> block.sumOf { abs(it.toInt()) } } / blocks.size
        player.hold("book")
        eventually("plays") { output.blocks.size > 150 }
        val before = level(output.blocks.takeLast(30))
        speaking = true
        val at = output.blocks.size
        eventually("goes on") { output.blocks.size > at + 80 }
        assertTrue(level(output.blocks.takeLast(30)) < before * 0.6)
        player.release("book")
        eventually("stops") { output.closed }
    }

    @Test
    fun aDeviceWithoutSoundIsNoProblem() {
        val settings = AmbienceSettings(InMemoryKeyValueStore()).apply { setScene(AmbienceScene.FIRE) }
        var asked = 0
        val player = AmbiencePlayer(settings, open = { asked++; null })
        player.hold("book")
        eventually("asks once") { asked == 1 }
        Thread.sleep(50)
        assertEquals(1, asked)
        assertFalse(player.playing)
    }
}
