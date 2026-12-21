package app.honmani.reader.desktop

import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.readaloud.ReadAloudVoice
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.SwingUtilities

/**
 * Windows OneCore + SAPI5 implementation of [ReadAloudVoice].
 *
 * Queues utterances sequentially onto the native TTS worker and dispatches all [ReadAloudVoice.Listener]
 * callbacks on the Swing Event Dispatch Thread. On non-Windows platforms, [connect] reports
 * [VoiceProblem.NO_ENGINE] and all other methods are safe no-ops.
 */
class WindowsReadAloudVoice(
    private val preferredVoiceId: () -> String? = { null },
) : ReadAloudVoice {
    private val lock = Any()
    private val pending = ArrayDeque<QueuedUtterance>()
    private var active: QueuedUtterance? = null
    private var activeVoiceId: String = ""
    private var rate: Float = 1f
    private var connected: Boolean = false
    private var generation: Long = 0L

    override var listener: ReadAloudVoice.Listener? = null

    override val maxInputLength: Int = 4_000

    override fun connect(onResult: (VoiceProblem?) -> Unit) {
        if (!NativeWin32Bridge.isAvailable) {
            onEdt { onResult(VoiceProblem.NO_ENGINE) }
            return
        }
        val voices = NativeWin32Bridge.listJapaneseVoices()
        if (voices.isEmpty()) {
            onEdt { onResult(VoiceProblem.NO_JAPANESE) }
            return
        }
        val chosen = preferredVoiceId()?.takeIf { id -> voices.any { it.id == id } } ?: voices.first().id
        synchronized(lock) {
            activeVoiceId = chosen
            connected = true
        }
        onEdt { onResult(null) }
    }

    override fun setRate(rate: Float) {
        synchronized(lock) {
            this.rate = rate.coerceIn(0.35f, 3.0f)
        }
    }

    override fun speak(utteranceId: String, text: String) {
        if (text.isBlank()) {
            onEdt { listener?.onDone(utteranceId) }
            return
        }
        val shouldStart: Boolean
        synchronized(lock) {
            if (!connected || !NativeWin32Bridge.isAvailable) {
                onEdt { listener?.onError(utteranceId) }
                return
            }
            pending.addLast(QueuedUtterance(utteranceId, text))
            shouldStart = (active == null)
        }
        if (shouldStart) {
            pumpNext()
        }
    }

    override fun stop() {
        synchronized(lock) {
            generation++
            pending.clear()
            active = null
        }
        NativeWin32Bridge.stopSpeaking()
    }

    override fun shutdown() {
        stop()
        synchronized(lock) {
            connected = false
        }
    }

    private fun pumpNext() {
        val next: QueuedUtterance
        val voiceId: String
        val currentRate: Double
        val gen: Long
        synchronized(lock) {
            if (!connected || active != null || pending.isEmpty()) return
            next = pending.removeFirst()
            active = next
            voiceId = activeVoiceId
            currentRate = rate.toDouble()
            gen = generation
        }

        onEdt {
            if (isCurrentGeneration(gen)) {
                listener?.onStart(next.id)
            }
        }

        val completed = AtomicBoolean(false)
        NativeWin32Bridge.speakAsync(voiceId, next.text, currentRate) { ok ->
            if (!completed.compareAndSet(false, true)) return@speakAsync
            val stillValid: Boolean
            synchronized(lock) {
                stillValid = (generation == gen && active === next)
                if (stillValid) {
                    active = null
                }
            }
            if (!stillValid) return@speakAsync
            onEdt {
                if (isCurrentGeneration(gen)) {
                    if (ok) listener?.onDone(next.id) else listener?.onError(next.id)
                }
            }
            pumpNext()
        }
    }

    private fun isCurrentGeneration(gen: Long): Boolean = synchronized(lock) { generation == gen }

    private fun onEdt(action: () -> Unit) {
        if (SwingUtilities.isEventDispatchThread()) {
            action()
        } else {
            SwingUtilities.invokeLater(action)
        }
    }

    private data class QueuedUtterance(val id: String, val text: String)
}
