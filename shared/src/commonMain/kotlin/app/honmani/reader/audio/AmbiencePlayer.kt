package app.honmani.reader.audio

import app.honmani.reader.data.settings.AmbienceSettings
import kotlin.concurrent.thread

/** Where the background sound goes: 16-bit stereo at [AmbienceSound.RATE]. */
interface AmbienceOutput : AutoCloseable {
    /** Plays [samples], waiting for room; false when the device takes no more (unplugged, taken away). */
    fun write(samples: ShortArray): Boolean
}

/**
 * Plays the chosen background sound while someone holds it (a book or manga on screen, the choice
 * itself while it is being made). It fades in and out, gets out of the way of speech, and runs
 * nothing at all while no scene is chosen or nobody holds it.
 */
class AmbiencePlayer(
    private val settings: AmbienceSettings,
    /** Opens the device's output; null when there is none. */
    private val open: () -> AmbienceOutput?,
    /** Read aloud, an audiobook or a word is being said: the background sound goes down. */
    private val speaking: () -> Boolean = { false },
) {
    private val lock = Any()
    private val holders = HashSet<Any>()
    private var worker: Thread? = null

    /** Whether it is heard now. */
    @Volatile
    var playing = false
        private set

    /** [holder] wants the sound until it lets go ([release]). */
    fun hold(holder: Any) {
        synchronized(lock) { holders += holder }
        wake()
    }

    fun release(holder: Any) {
        synchronized(lock) { holders -= holder }
    }

    fun choose(scene: AmbienceScene) {
        settings.setScene(scene)
        wake()
    }

    private fun wanted(): AmbienceScene =
        if (synchronized(lock) { holders.isEmpty() }) AmbienceScene.OFF else settings.scene.value

    private fun wake() {
        if (wanted() == AmbienceScene.OFF) return
        synchronized(lock) {
            if (worker == null) worker = thread(name = "ambience", isDaemon = true) { run() }
        }
    }

    private fun run() {
        val output = runCatching { open() }.getOrNull()
        try {
            if (output != null) play(output)
        } catch (_: Exception) {
            // The sound stops; reading goes on.
        } finally {
            playing = false
            runCatching { output?.close() }
            synchronized(lock) { worker = null }
        }
        // Asked for again while the last fade was ending.
        if (output != null && restart) wake()
    }

    @Volatile
    private var restart = false

    private fun play(output: AmbienceOutput) {
        restart = false
        var scene = wanted()
        if (scene == AmbienceScene.OFF) return
        var sound = AmbienceSound(scene)
        val block = FloatArray(BLOCK * 2)
        val samples = ShortArray(BLOCK * 2)
        var gain = 0f
        playing = true
        while (true) {
            val wish = wanted()
            val target = when {
                wish != scene -> 0f
                speaking() -> loudness(settings.volume.value) * WHILE_SPEAKING
                else -> loudness(settings.volume.value)
            }
            if (gain <= SILENT && wish != scene) {
                if (wish == AmbienceScene.OFF) break
                scene = wish
                sound = AmbienceSound(scene)
                continue
            }
            sound.fill(block)
            // In over about two seconds, out in less than one.
            val step = if (target > gain) FADE_IN else FADE_OUT
            for (i in 0 until BLOCK) {
                gain += (target - gain) * step
                samples[2 * i] = pcm(block[2 * i] * gain)
                samples[2 * i + 1] = pcm(block[2 * i + 1] * gain)
            }
            if (!output.write(samples)) return
        }
        restart = true
    }

    companion object {
        private const val BLOCK = 1_024
        private const val SILENT = 0.002f
        private const val WHILE_SPEAKING = 0.35f
        private const val FADE_IN = 1f / (0.7f * AmbienceSound.RATE)
        private const val FADE_OUT = 1f / (0.12f * AmbienceSound.RATE)

        private fun pcm(sample: Float): Short = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()

        /** The slider's [percent] as a gain: squared, as ears hear steps, and up to twice the computed level. */
        fun loudness(percent: Int): Float = (percent / 100f).let { it * it * 2.2f }
    }
}
