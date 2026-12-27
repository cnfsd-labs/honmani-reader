package app.honmani.reader.audio

import app.honmani.reader.data.settings.AmbienceSettings
import app.honmani.reader.data.ai.InMemoryKeyValueStore
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbienceTest {
    private val rate = AmbienceSound.RATE

    /** Soft noise that differs everywhere, as a recording of rain does; the real ones are checked in shared-ui. */
    private fun recording(seconds: Int = 45, frame: (Int) -> Pair<Int, Int> = noise()): ByteArray = wav(seconds * rate, frame)

    private fun noise(): (Int) -> Pair<Int, Int> {
        val random = Random(1)
        return { random.nextInt(-6_000, 6_000) to random.nextInt(-6_000, 6_000) }
    }

    private fun decibels(samples: FloatArray): Double = 20 * log10(sqrt(samples.sumOf { (it * it).toDouble() } / samples.size))

    @Test
    fun aRecordingIsUnpackedAsItWas() {
        fun left(i: Int) = (9_000 * sin(i * 0.05)).toInt()
        fun right(i: Int) = (5_000 * sin(i * 0.013)).toInt()
        val recording = AmbienceRecording.of(recording(2) { left(it) to right(it) })!!
        assertTrue(recording.frames >= 2 * rate)
        val reader = recording.reader()
        val out = FloatArray(2)
        // The format needs a few samples to get from its smallest steps to a loud sound's.
        for (i in 50 until 2 * rate step 7) {
            reader.read(i, out)
            assertEquals("left $i", left(i) / 32_768f, out[0], 0.012f)
            assertEquals("right $i", right(i) / 32_768f, out[1], 0.012f)
        }
    }

    @Test
    fun anythingElseIsNoRecording() {
        assertNull(AmbienceRecording.of(ByteArray(0)))
        assertNull(AmbienceRecording.of(ByteArray(4_000)))
        val wav = recording(1)
        assertNull(AmbienceRecording.of(wav.copyOf(wav.size / 2)))
        assertNull("another rate", AmbienceRecording.of(wav.copyOf().also { it[24] = 0 }))
    }

    /** Ten minutes from 45 seconds: no gap, no jump in loudness where two stretches meet, never past the end. */
    @Test
    fun itGoesOnWithoutAnEndOrAGap() {
        val sound = AmbienceSound(AmbienceRecording.of(recording())!!, Random(4))
        val second = FloatArray(rate * 2)
        sound.fill(second)
        val usual = decibels(second)
        repeat(600) {
            sound.fill(second)
            assertEquals("second $it", usual, decibels(second), 0.8)
        }
    }

    @Test
    fun aShortRecordingPlaysToo() {
        val sound = AmbienceSound(AmbienceRecording.of(recording(5))!!, Random(4))
        sound.fill(FloatArray(rate * 2 * 60))
    }

    private class Recorder : AmbienceOutput {
        val blocks = CopyOnWriteArrayList<ShortArray>()

        @Volatile
        var closed = false

        @Volatile
        var unplugged = false

        override fun write(samples: ShortArray): Boolean {
            if (unplugged) return false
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
        val player = AmbiencePlayer(settings, open = { Recorder().also(outputs::add) }, recording = { recording() })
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
        val player = AmbiencePlayer(settings, open = { output }, recording = { recording() }, speaking = { speaking })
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
    fun theTimerFadesItOut_andTheNextBookPlaysAgain() {
        val settings = AmbienceSettings(InMemoryKeyValueStore()).apply { setScene(AmbienceScene.RAIN) }
        val outputs = java.util.concurrent.CopyOnWriteArrayList<Recorder>()
        var time = 0L
        val player = AmbiencePlayer(settings, open = { Recorder().also(outputs::add) }, recording = { recording() }, now = { time })
        fun level() = outputs[0].blocks.takeLast(30).sumOf { block -> block.sumOf { abs(it.toInt()) } }
        player.hold("book")
        player.stopAfter(15)
        eventually("plays") { outputs.size == 1 && outputs[0].blocks.size > 150 }
        val full = level()
        time = 15 * 60_000L - 15_000
        val at = outputs[0].blocks.size
        eventually("goes on") { outputs[0].blocks.size > at + 80 }
        assertTrue("quieter in the last minute", level() < full * 0.5)
        time = 15 * 60_000L
        eventually("stops") { outputs[0].closed && !player.playing }
        assertEquals(AmbienceScene.RAIN, settings.scene.value)

        player.release("book")
        player.hold("another")
        assertEquals(null, player.timer.value)
        eventually("plays again") { outputs.size == 2 && outputs[1].blocks.isNotEmpty() }

        // Run out with the book still open: choosing a sound is a wish to hear it.
        player.stopAfter(15)
        time += 15 * 60_000L
        eventually("stops with the book open") { outputs[1].closed && !player.playing }
        eventually("the time is no longer marked") { player.timer.value == null }
        // The phone locked and unlocked is still the same evening.
        player.release("another")
        player.hold("another")
        Thread.sleep(50)
        assertEquals(2, outputs.size)
        player.choose(AmbienceScene.RAIN)
        eventually("plays when chosen") { outputs.size == 3 && outputs[2].blocks.isNotEmpty() }
        player.release("another")
        eventually("stops again") { outputs[2].closed }
    }

    @Test
    fun pulledOutHeadphonesKeepItQuiet_untilTheReaderWantsItAgain() {
        val settings = AmbienceSettings(InMemoryKeyValueStore()).apply { setScene(AmbienceScene.RAIN) }
        val outputs = CopyOnWriteArrayList<Recorder>()
        val player = AmbiencePlayer(settings, open = { Recorder().also(outputs::add) }, recording = { recording() })
        player.hold("book")
        eventually("plays") { outputs.size == 1 && outputs[0].blocks.isNotEmpty() }
        outputs[0].unplugged = true
        eventually("stops") { outputs[0].closed && !player.playing }
        player.release("book")
        player.hold("book")
        Thread.sleep(50)
        assertEquals("not from the speaker after unlocking the phone", 1, outputs.size)
        player.choose(AmbienceScene.RAIN)
        eventually("plays when chosen") { outputs.size == 2 && outputs[1].blocks.isNotEmpty() }
        outputs[1].unplugged = true
        eventually("stops again") { outputs[1].closed && !player.playing }
        player.hold("another book")
        eventually("plays with the next book") { outputs.size == 3 && outputs[2].blocks.isNotEmpty() }
        player.release("book")
        player.release("another book")
        eventually("ends") { outputs[2].closed }
    }

    @Test
    fun headphonesPulledOutWhileThePhoneIsLocked_keepItQuiet() {
        val settings = AmbienceSettings(InMemoryKeyValueStore()).apply { setScene(AmbienceScene.RAIN) }
        val outputs = CopyOnWriteArrayList<Recorder>()
        var headphones = true
        val player = AmbiencePlayer(settings, open = { Recorder().also(outputs::add) }, recording = { recording() }, inPrivate = { headphones })
        player.hold("book")
        eventually("plays") { outputs.size == 1 && outputs[0].blocks.isNotEmpty() }
        player.release("book")
        eventually("stops") { outputs[0].closed && !player.playing }
        player.hold("book")
        eventually("goes on with the headphones still in") { outputs.size == 2 && outputs[1].blocks.isNotEmpty() }
        player.release("book")
        eventually("stops again") { outputs[1].closed && !player.playing }
        headphones = false
        player.hold("book")
        Thread.sleep(50)
        assertEquals(2, outputs.size)
        player.release("book")
        player.hold("another book")
        eventually("plays with the next book") { outputs.size == 3 && outputs[2].blocks.isNotEmpty() }
        player.release("another book")
        eventually("ends") { outputs[2].closed }
    }

    @Test
    fun aDeviceWithoutSoundIsNoProblem() {
        val settings = AmbienceSettings(InMemoryKeyValueStore()).apply { setScene(AmbienceScene.SEA) }
        var asked = 0
        val player = AmbiencePlayer(settings, open = { asked++; null }, recording = { recording() })
        player.hold("book")
        eventually("asks once") { asked == 1 }
        Thread.sleep(50)
        assertEquals(1, asked)
        assertFalse(player.playing)
    }

    @Test
    fun aSceneWithoutARecordingIsSilent() {
        val settings = AmbienceSettings(InMemoryKeyValueStore()).apply { setScene(AmbienceScene.SEA) }
        val output = Recorder()
        val player = AmbiencePlayer(settings, open = { output }, recording = { null })
        player.hold("book")
        eventually("closes") { output.closed }
        assertTrue(output.blocks.isEmpty())
    }

    /** What the encoder of any audio program does, in short: IMA ADPCM, stereo. */
    private fun wav(frames: Int, frame: (Int) -> Pair<Int, Int>): ByteArray {
        val blockBytes = 1_024
        val perBlock = blockBytes - 8 + 1
        val blocks = (frames + perBlock - 1) / perBlock
        val out = ByteBuffer.allocate(44 + 4 + blocks * blockBytes).order(ByteOrder.LITTLE_ENDIAN)
        out.put("RIFF".toByteArray()).putInt(out.capacity() - 8).put("WAVEfmt ".toByteArray()).putInt(20)
        out.putShort(0x11).putShort(2).putInt(rate).putInt(rate).putShort(blockBytes.toShort()).putShort(4)
        out.putShort(2).putShort(perBlock.toShort())
        out.put("data".toByteArray()).putInt(blocks * blockBytes)
        val steps = IntArray(2)
        repeat(blocks) { block ->
            val sides = IntArray(perBlock * 2)
            for (i in 0 until perBlock) frame(block * perBlock + i).let { (l, r) -> sides[2 * i] = l; sides[2 * i + 1] = r }
            val start = out.position()
            val values = intArrayOf(sides[0], sides[1])
            for (c in 0..1) out.putShort(values[c].toShort()).put(steps[c].toByte()).put(0)
            for (i in 0 until perBlock - 1) for (c in 0..1) {
                val size = AmbienceRecording.STEPS[steps[c]]
                val difference = sides[(i + 1) * 2 + c] - values[c]
                val code = minOf(abs(difference) * 4 / size, 7)
                val change = (size shr 3) + (if (code and 1 != 0) size shr 2 else 0) + (if (code and 2 != 0) size shr 1 else 0) + if (code and 4 != 0) size else 0
                values[c] = (values[c] + if (difference < 0) -change else change).coerceIn(-32_768, 32_767)
                steps[c] = (steps[c] + if (code < 4) -1 else (code and 3) * 2 + 2).coerceIn(0, 88)
                val place = start + 8 + i / 8 * 8 + c * 4 + i % 8 / 2
                val packed = code or if (difference < 0) 8 else 0
                out.put(place, (out.get(place).toInt() or (packed shl if (i % 2 == 0) 0 else 4)).toByte())
            }
            out.position(start + blockBytes)
        }
        return out.array()
    }
}
