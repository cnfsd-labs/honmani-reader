package app.honmani.reader.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import app.honmani.reader.readaloud.BecomingNoisy

/**
 * The background sound on the phone: media volume, and no audio focus, so the reader's own music or
 * podcast is neither paused nor made quieter by it.
 */
class AndroidAmbienceOutput private constructor(context: Context, private val track: AudioTrack) : AmbienceOutput {
    /** The headphones are gone: rather quiet than aloud on the train. */
    @Volatile
    private var unplugged = false
    private val noisy = BecomingNoisy(context) {
        unplugged = true
        track.setVolume(0f)
    }.apply { start() }

    override fun write(samples: ShortArray): Boolean = !unplugged && track.write(samples, 0, samples.size) >= 0

    override fun close() {
        noisy.stop()
        track.release()
    }

    companion object {
        /** A quarter of a second ahead, so a busy moment leaves no gap. */
        private const val BUFFER_BYTES = AmbienceSound.RATE

        private val HEADPHONES = setOf(
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID,
        )

        /** Whether sound goes to headphones now. */
        fun inPrivate(context: Context): Boolean =
            context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { it.type in HEADPHONES }

        fun open(context: Context): AmbienceOutput? {
            val smallest = AudioTrack.getMinBufferSize(AmbienceSound.RATE, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT)
            if (smallest <= 0) return null
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder().setSampleRate(AmbienceSound.RATE).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build(),
                )
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(smallest, BUFFER_BYTES))
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return null
            }
            track.play()
            return AndroidAmbienceOutput(context, track)
        }
    }
}
