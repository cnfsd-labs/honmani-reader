package app.honmani.reader.desktop

import app.honmani.reader.readaloud.AudiobookPlayer
import app.honmani.reader.readaloud.AudiobookProblem
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Windows Media Foundation (`IMFMediaEngine`) implementation of [AudiobookPlayer].
 *
 * Dispatches all [AudiobookPlayer.Listener] callbacks on the Swing Event Dispatch Thread.
 * Degrades cleanly on non-Windows platforms ([open] reports [AudiobookProblem.UNSUPPORTED]).
 */
class WindowsAudiobookPlayer : AudiobookPlayer {
    private val lock = Any()
    private var handle: Long = 0L
    private var prepared: Boolean = false
    private var rate: Float = 1f

    override var listener: AudiobookPlayer.Listener? = null

    override fun open(source: String, onResult: (AudiobookProblem?) -> Unit) {
        release()
        if (!NativeWin32Bridge.isAvailable) {
            onEdt { onResult(AudiobookProblem.UNSUPPORTED) }
            return
        }
        val trimmed = source.trim()
        if (trimmed.isEmpty()) {
            onEdt { onResult(AudiobookProblem.AUDIO_GONE) }
            return
        }
        if (!trimmed.startsWith("file://", ignoreCase = true) && !File(trimmed).isFile) {
            onEdt { onResult(AudiobookProblem.AUDIO_GONE) }
            return
        }

        val answered = AtomicBoolean(false)
        fun answer(problem: AudiobookProblem?) {
            if (!answered.compareAndSet(false, true)) return
            if (problem != null) {
                release()
            }
            onEdt { onResult(problem) }
        }

        val created = NativeWin32Bridge.createAudioPlayer(
            object : NativeAudioCallbacks {
                override fun onReady() {
                    val isCurrent = synchronized(lock) {
                        if (handle > 0L) {
                            prepared = true
                            true
                        } else {
                            false
                        }
                    }
                    if (isCurrent) {
                        NativeWin32Bridge.setAudioRate(handle, rate.toDouble())
                        answer(null)
                    }
                }

                override fun onEnded() {
                    onEdt { listener?.onCompleted() }
                }

                override fun onError(code: Int) {
                    if (!answered.get()) {
                        answer(AudiobookProblem.UNSUPPORTED)
                    } else {
                        onEdt { listener?.onError() }
                    }
                }
            },
        )
        if (created <= 0L) {
            answer(AudiobookProblem.UNSUPPORTED)
            return
        }
        synchronized(lock) {
            handle = created
            prepared = false
        }
        if (!NativeWin32Bridge.loadAudio(created, trimmed)) {
            answer(AudiobookProblem.AUDIO_GONE)
        }
    }

    override val positionMs: Long
        get() {
            val h = synchronized(lock) { if (prepared) handle else 0L }
            return if (h > 0L) NativeWin32Bridge.getAudioPositionMs(h) else 0L
        }

    override fun seekTo(ms: Long) {
        val h = synchronized(lock) { if (prepared) handle else 0L }
        if (h > 0L) {
            NativeWin32Bridge.seekAudio(h, ms.coerceAtLeast(0L))
        }
    }

    override fun play(): Boolean {
        val h = synchronized(lock) { if (prepared) handle else 0L }
        if (h <= 0L) return false
        NativeWin32Bridge.setAudioRate(h, rate.toDouble())
        return NativeWin32Bridge.playAudio(h)
    }

    override fun pause() {
        val h = synchronized(lock) { if (prepared) handle else 0L }
        if (h > 0L) {
            NativeWin32Bridge.pauseAudio(h)
        }
    }

    override fun setRate(rate: Float) {
        val clamped = rate.coerceIn(0.25f, 4.0f)
        val h = synchronized(lock) {
            this.rate = clamped
            if (prepared) handle else 0L
        }
        if (h > 0L) {
            NativeWin32Bridge.setAudioRate(h, clamped.toDouble())
        }
    }

    override fun release() {
        val old = synchronized(lock) {
            val prev = handle
            handle = 0L
            prepared = false
            prev
        }
        if (old > 0L) {
            NativeWin32Bridge.destroyAudioPlayer(old)
        }
    }

    private fun onEdt(action: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) {
            action()
        } else {
            SwingUtilities.invokeLater(action)
        }
    }
}
