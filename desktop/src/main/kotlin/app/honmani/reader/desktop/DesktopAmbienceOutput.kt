package app.honmani.reader.desktop

import app.honmani.reader.audio.AmbienceOutput
import app.honmani.reader.audio.AmbienceSound
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine

/** The background sound on the PC, through its default output. */
class DesktopAmbienceOutput private constructor(private val line: SourceDataLine) : AmbienceOutput {
    private var bytes = ByteArray(0)

    override fun write(samples: ShortArray): Boolean {
        if (!line.isOpen) return false
        if (bytes.size != samples.size * 2) bytes = ByteArray(samples.size * 2)
        for (i in samples.indices) {
            val sample = samples[i].toInt()
            bytes[2 * i] = sample.toByte()
            bytes[2 * i + 1] = (sample shr 8).toByte()
        }
        return line.write(bytes, 0, bytes.size) == bytes.size
    }

    override fun close() = line.close()

    companion object {
        fun open(): AmbienceOutput? {
            if (!NativeWin32Loader.isWindows) return null
            val format = AudioFormat(AmbienceSound.RATE.toFloat(), 16, 2, true, false)
            val line = AudioSystem.getSourceDataLine(format)
            line.open(format, AmbienceSound.RATE)
            line.start()
            return DesktopAmbienceOutput(line)
        }
    }
}
