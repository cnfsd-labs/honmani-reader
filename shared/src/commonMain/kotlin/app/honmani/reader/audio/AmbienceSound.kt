package app.honmani.reader.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** The quiet background sounds to read to (reader menu and Settings → Reading). The names are stored. */
enum class AmbienceScene { OFF, RAIN, STREAM, GARDEN, NIGHT, FIRE }

/**
 * Computes a scene's sound as it plays, so it never repeats and takes no room in the app: noise
 * through soft filters for what flows (rain, water, wind, flames) and many short decaying tones
 * for what drips, bubbles, crackles and chirps. Not thread safe; [seed] makes a run repeatable.
 */
class AmbienceSound(private val scene: AmbienceScene, seed: Long = System.nanoTime()) {
    private var random = if (seed == 0L) 1L else seed
    private val tones = Tones()

    private val filters = FloatArray(FILTERS)
    private val gust = Wander(4f, 9f)
    private val flicker = Wander(0.15f, 0.5f)
    private val glow = Wander(1.5f, 5f)
    private val left = Chirper(4_150f, 0.32f, rest = 3f..8f, chirps = 5..9, chirp = 0.72f, gap = 0.34f, pulse = 31f)
    private val right = Chirper(3_350f, 0.74f, rest = 2f..7f, chirps = 6..14, chirp = 0.2f, gap = 0.16f, pulse = 24f)
    private var frame = 0L
    private var nextKnock = seconds(6f, 14f)
    private var pingsLeft = 0
    private var nextPing = seconds(2f, 5f)

    /** Fills [out] with stereo samples (left, right, left, …), about -1 to 1. */
    fun fill(out: FloatArray) {
        var i = 0
        while (i + 1 < out.size) {
            var l = 0f
            var r = 0f
            // Partly the same on both sides: wide, but not two separate noises.
            val both = noise() * 0.5f
            val nl = both + noise() * 0.8f
            val nr = both + noise() * 0.8f
            when (scene) {
                AmbienceScene.OFF -> Unit
                AmbienceScene.RAIN -> {
                    val wind = 0.78f + 0.3f * gust.next()
                    l = (band(0, nl, 600f, 6_200f) * 0.17f + low(4, nl, 260f) * 0.16f) * wind
                    r = (band(8, nr, 600f, 6_200f) * 0.17f + low(12, nr, 260f) * 0.16f) * wind
                    if (chance(34f)) tones.add(1_900f * 3f.pow(unit()), 0.003f + 0.006f * unit(), 0.09f * unit().pow(3), unit(), 0f)
                    // From the eaves, near by.
                    if (chance(0.9f)) tones.add(520f + 800f * unit(), 0.022f + 0.02f * unit(), 0.02f + 0.05f * unit(), 0.2f + 0.6f * unit(), 0.9f)
                }
                AmbienceScene.STREAM, AmbienceScene.GARDEN -> {
                    val near = if (scene == AmbienceScene.STREAM) 1f else 0.6f
                    val flow = (0.8f + 0.25f * gust.next()) * near
                    l = (low(0, nl, 420f) * 0.34f + band(4, nl, 900f, 3_200f) * 0.045f) * flow
                    r = (low(8, nr, 420f) * 0.34f + band(12, nr, 900f, 3_200f) * 0.045f) * flow
                    if (chance(95f * near)) {
                        val pitch = 340f * 6.5f.pow(unit())
                        // Small bubbles ring higher and shorter; each rises as it nears the surface.
                        tones.add(pitch, 0.05f * (400f / pitch).pow(0.6f) * (0.5f + unit()), 0.11f * unit().pow(4), 0.15f + 0.7f * unit(), 0.25f + unit())
                    }
                    if (scene == AmbienceScene.GARDEN && frame >= nextKnock) {
                        knock()
                        nextKnock = frame + seconds(32f, 70f)
                    }
                }
                AmbienceScene.NIGHT -> {
                    val wind = 0.55f + 0.5f * gust.next()
                    l = low(0, nl, 240f) * 0.17f * wind
                    r = low(8, nr, 240f) * 0.17f * wind
                    val a = left.next() * 0.036f
                    val b = right.next() * 0.026f
                    l += a * (1f - left.pan) + b * (1f - right.pan)
                    r += a * left.pan + b * right.pan
                    ping()
                }
                AmbienceScene.FIRE -> {
                    val flame = 0.6f + 0.5f * flicker.next()
                    l = low(0, nl, 130f) * 0.5f * (0.7f + 0.3f * gust.next()) + band(4, nl, 220f, 900f) * 0.06f * flame
                    r = low(8, nr, 130f) * 0.5f * (0.7f + 0.3f * gust.value) + band(12, nr, 220f, 900f) * 0.06f * flame
                    // Embers crackle in spells.
                    val busy = glow.next()
                    if (chance(0.6f + 13f * busy * busy)) tones.add(1_300f * 4.5f.pow(unit()), 0.0012f + 0.003f * unit(), 0.3f * unit().pow(3), 0.25f + 0.5f * unit(), 0f)
                    if (chance(0.22f)) tones.add(320f + 500f * unit(), 0.012f + 0.01f * unit(), 0.06f + 0.12f * unit(), 0.35f + 0.3f * unit(), 0f)
                }
            }
            tones.next()
            out[i] = (l + tones.left).coerceIn(-1f, 1f)
            out[i + 1] = (r + tones.right).coerceIn(-1f, 1f)
            i += 2
            frame++
        }
    }

    /** The bamboo spout of a garden (鹿威し) falls on its stone: hollow wood, a small bounce and the garden's echo. */
    private fun knock() {
        for ((after, level) in KNOCK_ECHOES) {
            tones.add(505f, 0.055f, 0.15f * level, 0.62f, 0f, after)
            tones.add(1_190f, 0.026f, 0.09f * level, 0.62f, 0f, after)
            tones.add(2_140f, 0.011f, 0.05f * level, 0.62f, 0f, after)
        }
    }

    /** A bell-like cricket (鉦叩) far off: chin, chin, chin. */
    private fun ping() {
        if (frame < nextPing) return
        if (pingsLeft <= 0) pingsLeft = 7 + (unit() * 7).toInt()
        tones.add(4_950f, 0.05f, 0.012f, 0.5f, 0f)
        pingsLeft--
        nextPing = frame + if (pingsLeft > 0) seconds(0.46f, 0.5f) else seconds(6f, 15f)
    }

    /** Four filter states from [at] on: a gentle band between [from] and [to] hertz. */
    private fun band(at: Int, input: Float, from: Float, to: Float): Float {
        val high = low(at, input, to)
        return high - low(at + 2, high, from)
    }

    /** Two filter states from [at] on: what lies below [cutoff] hertz, 12 dB per octave. */
    private fun low(at: Int, input: Float, cutoff: Float): Float {
        val a = 1f - exp(-2f * PI.toFloat() * cutoff / RATE)
        filters[at] += a * (input - filters[at])
        filters[at + 1] += a * (filters[at] - filters[at + 1])
        return filters[at + 1]
    }

    private fun noise(): Float = unit() * 2f - 1f

    /** 0 to 1 (xorshift: this runs for every sample). */
    private fun unit(): Float {
        random = random xor (random shl 13)
        random = random xor (random ushr 7)
        random = random xor (random shl 17)
        return (random ushr 40).toFloat() / (1 shl 24)
    }

    /** Whether something that happens [perSecond] times a second happens now. */
    private fun chance(perSecond: Float): Boolean = unit() * RATE < perSecond

    private fun seconds(from: Float, to: Float): Long = ((from + (to - from) * unit()) * RATE).toLong()

    /** A value that drifts between 0 and 1, turning every [from] to [to] seconds. */
    private inner class Wander(private val from: Float, private val to: Float) {
        var value = 0.5f
            private set
        private var start = 0.5f
        private var target = 0.5f
        private var at = 0L
        private var length = 1L

        fun next(): Float {
            if (at >= length) {
                start = target
                target = unit()
                length = seconds(from, to).coerceAtLeast(1)
                at = 0
            }
            val t = at.toFloat() / length
            at++
            value = start + (target - start) * t * t * (3f - 2f * t)
            return value
        }
    }

    /** A cricket: a high tone trembling [pulse] times a second, in chirps that swell and fade, with rests between its songs. */
    private inner class Chirper(
        private val pitch: Float,
        val pan: Float,
        private val rest: ClosedFloatingPointRange<Float>,
        private val chirps: IntRange,
        private val chirp: Float,
        private val gap: Float,
        private val pulse: Float,
    ) {
        private var phase = 0f
        private var at = 0L
        private var until = 0L
        private var singing = false
        private var left = 0

        fun next(): Float {
            if (at >= until) {
                at = 0
                if (singing) {
                    singing = false
                    left--
                    until = if (left > 0) (gap * RATE).toLong() else seconds(rest.start, rest.endInclusive)
                } else {
                    if (left <= 0) left = chirps.first + (unit() * (chirps.last - chirps.first + 1)).toInt()
                    singing = true
                    until = (chirp * (0.94f + 0.12f * unit()) * RATE).toLong()
                }
            }
            val t = at.toFloat() / until
            val time = at.toFloat() / RATE
            at++
            if (!singing) return 0f
            phase = (phase + pitch / RATE) % 1f
            val swell = sine(t * 0.5f)
            val tremble = 0.5f - 0.5f * sine(time * pulse % 1f + 0.25f)
            return sine(phase) * swell * swell * tremble
        }
    }

    /** Short decaying tones, as many at once as there is room for; the quietest gives way. */
    private class Tones {
        private val phase = FloatArray(VOICES)
        private val step = FloatArray(VOICES)
        private val rise = FloatArray(VOICES)
        private val level = FloatArray(VOICES)
        private val decay = FloatArray(VOICES)
        private val attack = FloatArray(VOICES)
        private val pan = FloatArray(VOICES)
        private val wait = IntArray(VOICES)
        var left = 0f
            private set
        var right = 0f
            private set

        /** [fade]: seconds until it is down to a third; [climb]: how much its pitch rises per [fade]; [after]: starts this many seconds later. */
        fun add(pitch: Float, fade: Float, loudness: Float, where: Float, climb: Float, after: Float = 0f) {
            var at = 0
            for (v in 0 until VOICES) if (level[v] < level[at]) at = v
            phase[at] = 0f
            step[at] = pitch / RATE
            rise[at] = 1f + climb * 0.35f / (fade * RATE)
            level[at] = loudness
            decay[at] = exp(-1f / (fade * RATE))
            attack[at] = 0f
            pan[at] = where
            wait[at] = (after * RATE).toInt()
        }

        fun next() {
            left = 0f
            right = 0f
            for (v in 0 until VOICES) {
                if (level[v] < SILENT) continue
                if (wait[v] > 0) {
                    wait[v]--
                    continue
                }
                // A millisecond in, so a drop is no click.
                if (attack[v] < 1f) attack[v] = minOf(1f, attack[v] + 1_000f / RATE)
                val sample = sine(phase[v]) * level[v] * attack[v]
                left += sample * (1f - pan[v])
                right += sample * pan[v]
                phase[v] = (phase[v] + step[v]) % 1f
                step[v] = minOf(step[v] * rise[v], 0.45f)
                level[v] *= decay[v]
                if (level[v] < SILENT) level[v] = 0f
            }
        }
    }

    companion object {
        /** Samples a second, for each side. */
        const val RATE = 32_000

        private const val FILTERS = 16
        private const val VOICES = 40
        private const val SILENT = 0.0002f
        private val KNOCK_ECHOES = listOf(0f to 1f, 0.115f to 0.32f, 0.19f to 0.12f, 0.31f to 0.06f)
        private val SINE = FloatArray(2_049) { sin(it * 2 * PI / 2_048).toFloat() }

        /** The sine at [turn] (0 to about 1.25 of a full turn), from a table. */
        private fun sine(turn: Float): Float = SINE[(turn * 2_048f).toInt() and 2_047]
    }
}
