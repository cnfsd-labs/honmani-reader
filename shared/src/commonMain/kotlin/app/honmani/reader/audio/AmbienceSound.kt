package app.honmani.reader.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The quiet background sounds to read to (reader menu and Settings → Reading). The names are stored. */
enum class AmbienceScene { OFF, RAIN, STREAM, SEA }

/**
 * Turns a recording of a minute or two into a sound without an end: it plays to its end and melts into
 * a place near its beginning, another one each time, so nothing repeats on a beat. Not thread safe.
 */
class AmbienceSound(private val recording: AmbienceRecording, private val random: Random = Random.Default) {
    private val melt = minOf(MELT, recording.frames / 4)
    private var reader = recording.reader()
    private var nextReader = recording.reader()

    // Begins anywhere in the first half: a book opened every day does not always sound the same.
    private var at = random.nextInt(recording.frames / 2)
    private var next = 0
    private val sample = FloatArray(2)

    /** Fills [out] with stereo samples (left, right, left, …), about -1 to 1. */
    fun fill(out: FloatArray) {
        val meltFrom = recording.frames - melt
        var i = 0
        while (i + 1 < out.size) {
            if (at == meltFrom) next = random.nextInt(maxOf(1, recording.frames / 4 - melt / 2))
            reader.read(at, sample)
            var l = sample[0]
            var r = sample[1]
            if (at >= meltFrom) {
                // Two different noises: their power adds up, so the squares have to.
                val turn = PI.toFloat() / 2 * (at - meltFrom) / melt
                nextReader.read(next++, sample)
                l = l * cos(turn) + sample[0] * sin(turn)
                r = r * cos(turn) + sample[1] * sin(turn)
            }
            if (++at == recording.frames) {
                at = next
                reader = nextReader.also { nextReader = reader }
            }
            out[i++] = l * LEVEL
            out[i++] = r * LEVEL
        }
    }

    companion object {
        const val RATE = 24_000

        /** The recordings are stored loud, as that keeps them clean; this makes them quiet. */
        private const val LEVEL = 0.3f
        private const val MELT = 5 * RATE
    }
}

/**
 * A stereo WAV file at [AmbienceSound.RATE] in IMA ADPCM (four bits a sample), which every audio
 * program reads and a few lines decode, the same on the phone and the PC. It stays compressed in
 * memory; only the block being played is unpacked.
 */
class AmbienceRecording private constructor(
    private val bytes: ByteArray,
    private val data: Int,
    private val blockBytes: Int,
    blocks: Int,
) {
    private val framesPerBlock = (blockBytes - 8) + 1
    val frames: Int = blocks * framesPerBlock

    fun reader() = Reader()

    inner class Reader internal constructor() {
        private var block = -1
        private val unpacked = ShortArray(framesPerBlock * 2)

        fun read(frame: Int, out: FloatArray) {
            val wanted = frame / framesPerBlock
            if (wanted != block) {
                unpack(wanted)
                block = wanted
            }
            val i = frame % framesPerBlock * 2
            out[0] = unpacked[i] / 32_768f
            out[1] = unpacked[i + 1] / 32_768f
        }

        private fun unpack(number: Int) {
            val start = data + number * blockBytes
            for (channel in 0..1) {
                var value = short(bytes, start + channel * 4)
                var step = bytes[start + channel * 4 + 2].toInt().coerceIn(0, STEPS.size - 1)
                unpacked[channel] = value.toShort()
                for (i in 0 until framesPerBlock - 1) {
                    // Eight samples of the left side in four bytes, then eight of the right.
                    val packed = bytes[start + 8 + i / 8 * 8 + channel * 4 + i % 8 / 2].toInt()
                    val code = if (i % 2 == 0) packed and 15 else packed shr 4 and 15
                    val size = STEPS[step]
                    var change = size shr 3
                    if (code and 1 != 0) change += size shr 2
                    if (code and 2 != 0) change += size shr 1
                    if (code and 4 != 0) change += size
                    value = (if (code and 8 != 0) value - change else value + change).coerceIn(-32_768, 32_767)
                    step = (step + if (code and 7 < 4) -1 else (code and 3) * 2 + 2).coerceIn(0, STEPS.size - 1)
                    unpacked[(i + 1) * 2 + channel] = value.toShort()
                }
            }
        }
    }

    companion object {
        private const val IMA_ADPCM = 0x11

        /** The step sizes of the IMA ADPCM standard. */
        val STEPS: IntArray = intArrayOf(
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107, 118,
            130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963, 1060,
            1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894, 6484,
            7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794, 32767,
        )

        private fun short(bytes: ByteArray, at: Int): Int = (bytes[at].toInt() and 255) or (bytes[at + 1].toInt() shl 8)

        private fun int(bytes: ByteArray, at: Int): Int = (short(bytes, at) and 0xFFFF) or (short(bytes, at + 2) shl 16)

        /** The recording in [wav]; null when it is something else than described above. */
        fun of(wav: ByteArray): AmbienceRecording? {
            if (wav.size < 12 || wav.decodeToString(0, 4) != "RIFF" || wav.decodeToString(8, 12) != "WAVE") return null
            var at = 12
            var blockBytes = 0
            while (at + 8 <= wav.size) {
                val size = int(wav, at + 4)
                val body = at + 8
                if (size < 0 || size > wav.size - body) return null
                when (wav.decodeToString(at, at + 4)) {
                    "fmt " -> {
                        if (size < 16 || short(wav, body) != IMA_ADPCM || short(wav, body + 2) != 2 || int(wav, body + 4) != AmbienceSound.RATE) return null
                        blockBytes = short(wav, body + 12)
                    }
                    "data" -> {
                        if (blockBytes < 16 || blockBytes % 8 != 0 || size < blockBytes) return null
                        return AmbienceRecording(wav, body, blockBytes, size / blockBytes)
                    }
                }
                at = body + size + size % 2
            }
            return null
        }
    }
}
