package app.honmani.reader.audio

import app.honmani.reader.data.settings.AmbienceSettings
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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
    /** A scene's recording, as [AmbienceRecording] reads it; null when there is none. */
    private val recording: (AmbienceScene) -> ByteArray?,
    /** Read aloud, an audiobook or a word is being said: the background sound goes down. */
    private val speaking: () -> Boolean = { false },
    /** Whether only the reader hears it (headphones). */
    private val inPrivate: () -> Boolean = { false },
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val lock = Any()
    private val holders = HashSet<Any>()

    /** Everyone who ever held it: one of them coming back (the phone unlocked) is no new book. */
    private val known = HashSet<Any>()

    /** It was heard through headphones when the last one let go. */
    private var wasPrivate = false

    /** Counts the reader's wishes for sound, so one made while the output closes is not lost. */
    private var wishes = 0
    private var worker: Thread? = null

    /** Whether it is heard now. */
    @Volatile
    var playing = false
        private set

    private val _timer = MutableStateFlow<Timer?>(null)

    /** When the sound goes quiet by itself (reading in bed); null: it plays on. */
    val timer: StateFlow<Timer?> = _timer.asStateFlow()

    /** The timer ran out or the headphones were pulled out: quiet until a sound or time is chosen, or the next book. */
    private var over = false

    /** Goes quiet [minutes] from now, slowly over the last one; null plays on. */
    fun stopAfter(minutes: Int?) {
        synchronized(lock) {
            wishes++
            over = false
            _timer.value = minutes?.let { Timer(it, now() + it * 60_000L) }
        }
        wake()
    }

    /** [holder] (one for each opening of a book) wants the sound until it lets go ([release]). A new one ends the quiet after a timer. */
    fun hold(holder: Any) {
        synchronized(lock) {
            // Pulled out while the phone was locked: rather quiet than aloud on the train.
            if (known.add(holder)) startAnew() else if (ranOut() || wasPrivate && !inPrivate()) goQuiet()
            wasPrivate = false
            holders += holder
        }
        wake()
    }

    fun release(holder: Any) {
        synchronized(lock) {
            if (holders.remove(holder) && holders.isEmpty()) wasPrivate = settings.scene.value != AmbienceScene.OFF && inPrivate()
        }
    }

    fun choose(scene: AmbienceScene) {
        synchronized(lock) {
            startAnew()
            settings.setScene(scene)
        }
        wake()
    }

    /** A timer that ran out no longer keeps it quiet; one still running stays. */
    private fun startAnew() {
        wishes++
        over = false
        if (ranOut()) _timer.value = null
    }

    private fun goQuiet() {
        over = true
        if (ranOut()) _timer.value = null
    }

    private fun ranOut() = share() == 0f

    private fun wanted(): AmbienceScene =
        if (synchronized(lock) { holders.isEmpty() || over } || ranOut()) AmbienceScene.OFF else settings.scene.value

    /** How much of the loudness the timer leaves: all of it until the last minute, then less and less. */
    private fun share(): Float = _timer.value?.let { ((it.at - now()) / LAST_MINUTE_MS).coerceIn(0f, 1f) } ?: 1f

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
            synchronized(lock) { leave() }
            runCatching { output?.close() }
        }
    }

    /** This worker is done: from now on a wish for sound starts another. */
    private fun leave() {
        if (worker !== Thread.currentThread()) return
        worker = null
        playing = false
    }

    private fun play(output: AmbienceOutput) {
        var scene = synchronized(lock) { wanted().also { if (it == AmbienceScene.OFF) leave() } }
        if (scene == AmbienceScene.OFF) return
        var sound = sound(scene) ?: return
        val block = FloatArray(BLOCK * 2)
        val samples = ShortArray(BLOCK * 2)
        var gain = 0f
        playing = true
        while (true) {
            val wish = wanted()
            val target = when {
                wish != scene -> 0f
                speaking() -> loudness(settings.volume.value) * WHILE_SPEAKING * share()
                else -> loudness(settings.volume.value) * share()
            }
            if (gain <= SILENT && wish != scene) {
                if (wish == AmbienceScene.OFF) {
                    val done = synchronized(lock) {
                        // Asked for again in this very moment: it goes on.
                        (wanted() == AmbienceScene.OFF).also {
                            if (it && ranOut()) goQuiet()
                            if (it) leave()
                        }
                    }
                    if (done) return
                    continue
                }
                scene = wish
                sound = sound(scene) ?: return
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
            val before = synchronized(lock) { wishes }
            if (!output.write(samples)) {
                val again = synchronized(lock) {
                    if (wishes == before) over = true
                    leave()
                    !over
                }
                if (again) wake()
                return
            }
        }
    }

    private fun sound(scene: AmbienceScene): AmbienceSound? = recording(scene)?.let(AmbienceRecording::of)?.let { AmbienceSound(it) }

    /** [minutes] as chosen, over [at] (epoch milliseconds). */
    data class Timer(val minutes: Int, val at: Long)

    companion object {
        /** The minutes to choose from. */
        val TIMERS = listOf(15, 30, 60)
        private const val LAST_MINUTE_MS = 60_000f
        private const val BLOCK = 1_024
        private const val SILENT = 0.002f
        private const val WHILE_SPEAKING = 0.35f
        private const val FADE_IN = 1f / (0.7f * AmbienceSound.RATE)
        private const val FADE_OUT = 1f / (0.12f * AmbienceSound.RATE)

        private fun pcm(sample: Float): Short = (sample.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()

        /** The slider's [percent] as a gain: squared, as ears hear steps, and up to twice [AmbienceSound]'s level. */
        fun loudness(percent: Int): Float = (percent / 100f).let { it * it * 2.2f }
    }
}
