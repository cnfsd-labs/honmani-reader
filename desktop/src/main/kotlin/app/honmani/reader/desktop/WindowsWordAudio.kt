package app.honmani.reader.desktop

import app.honmani.reader.anki.CardVoice
import app.honmani.reader.anki.VoiceException
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.anki.WordAudioPlayer
import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Desktop word and sentence audio player for lookup panels and reviews.
 *
 * Uses [CardVoice] (Google Cloud TTS when configured, otherwise [WindowsCardVoice]) to synthesize
 * and cache recordings in [cacheDir], playing them via Windows Media Foundation (`IMFMediaEngine`).
 * Falls back gracefully to a silent no-op on non-Windows platforms.
 */
class WindowsWordAudio(
    private val voice: () -> CardVoice,
    private val cacheDir: File,
    private val sentenceVoice: () -> CardVoice = voice,
    private val sentenceRate: () -> Double = { 1.0 },
) : WordAudioPlayer, AutoCloseable {
    private val recordMutex = Mutex()
    private val playerLock = Any()
    private var audioHandle: Long = 0L

    private val _playingFlow = MutableStateFlow(false)
    override val playingFlow: StateFlow<Boolean> = _playingFlow.asStateFlow()

    @Volatile
    override var plays = 0
        private set

    /** Counts [stop] calls: a recording still being made when it is stopped is not played once ready. */
    @Volatile
    private var stops = 0

    /** Whether what is being loaded still is to play: Windows loads a file in its own time, and it may be stopped before. */
    @Volatile
    private var wanted = false

    override suspend fun play(text: String, phoneOnly: Boolean): VoiceProblem? {
        if (text.isBlank()) return null
        return playInternal(text.trim(), if (phoneOnly) sentenceVoice() else voice(), keep = true, rate = 1.0)
    }

    override suspend fun playSentence(text: String): VoiceProblem? {
        if (text.isBlank()) return null
        stop()
        return playInternal(text.trim(), sentenceVoice(), keep = false, rate = sentenceRate())
    }

    override suspend fun playFile(file: File, label: String): VoiceProblem? =
        if (NativeWin32Bridge.isAvailable) playMediaFile(file) else null

    override fun stop() {
        stops++
        wanted = false
        NativeWin32Bridge.stopSpeaking()
        val handle = synchronized(playerLock) { audioHandle }
        if (handle > 0L) {
            NativeWin32Bridge.stopAudio(handle)
        }
        _playingFlow.value = false
    }

    override fun close() {
        val old = synchronized(playerLock) {
            val prev = audioHandle
            audioHandle = 0L
            prev
        }
        if (old > 0L) {
            NativeWin32Bridge.destroyAudioPlayer(old)
        }
        _playingFlow.value = false
    }

    private suspend fun playInternal(
        text: String,
        chosenVoice: CardVoice,
        keep: Boolean,
        rate: Double,
    ): VoiceProblem? {
        if (!NativeWin32Bridge.isAvailable) return null
        val stopsBefore = stops
        val file = try {
            recordMutex.withLock { recordToCache(chosenVoice, text, keep, rate) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: VoiceException) {
            return e.problem
        } catch (e: Exception) {
            HonmaniLog.w(TAG, "Desktop word audio synthesis failed", e)
            return VoiceProblem.FAILED
        }
        // Stopped while it was being made (the panel closed): it stays for next time but does not play.
        return if (stops == stopsBefore) playMediaFile(file) else null
    }

    private suspend fun recordToCache(
        chosenVoice: CardVoice,
        text: String,
        keep: Boolean,
        rate: Double,
    ): File = withContext(Dispatchers.IO) {
        cacheDir.mkdirs()
        // A file name per sentence: Windows keeps the one last played locked, so it can be neither
        // deleted nor replaced, and the next sentence would play the previous one's recording.
        val baseName = cacheKey(chosenVoice, text, rate).let { if (keep) it else "$SENTENCE_FILE_NAME-$it" }
        val file = File(cacheDir, "$baseName.${chosenVoice.extension}")
        if (!keep) {
            cacheDir.listFiles { old -> old.name.startsWith(SENTENCE_FILE_NAME) && old.name != file.name }
                ?.forEach { it.delete() }
        }
        if (!file.isFile || file.length() == 0L) {
            val partial = File(cacheDir, "${file.name}.part")
            try {
                chosenVoice.speak(text, partial, rate)
                if (file.exists()) file.delete()
                if (!partial.renameTo(file)) {
                    partial.copyTo(file, overwrite = true)
                    partial.delete()
                }
            } catch (e: Exception) {
                partial.delete()
                throw e
            }
            if (keep) trimCache()
        }
        file.setLastModified(System.currentTimeMillis())
        file
    }

    private fun playMediaFile(file: File): VoiceProblem? {
        val handle = ensurePlayer()
        if (handle <= 0L) return VoiceProblem.FAILED
        wanted = true
        if (!NativeWin32Bridge.loadAudio(handle, file.absolutePath)) {
            _playingFlow.value = false
            return VoiceProblem.FAILED
        }
        plays++
        _playingFlow.value = true
        return null
    }

    private fun ensurePlayer(): Long = synchronized(playerLock) {
        if (audioHandle > 0L) return audioHandle
        val created = NativeWin32Bridge.createAudioPlayer(
            object : NativeAudioCallbacks {
                override fun onReady() {
                    val h = synchronized(playerLock) { audioHandle }
                    if (h > 0L && wanted) {
                        NativeWin32Bridge.playAudio(h)
                    }
                }

                override fun onEnded() {
                    _playingFlow.value = false
                }

                override fun onError(code: Int) {
                    HonmaniLog.w(TAG, "Desktop audio playback error code=$code")
                    _playingFlow.value = false
                }
            },
        )
        audioHandle = created
        created
    }

    private fun trimCache() {
        val files = cacheDir.listFiles()
            ?.filter { !it.name.endsWith(".part") && !it.name.startsWith(SENTENCE_FILE_NAME) }
            ?: return
        files.sortedByDescending { it.lastModified() }.drop(MAX_CACHED_FILES).forEach { it.delete() }
    }

    companion object {
        private const val TAG = "Honmani.audio"
        private const val SENTENCE_FILE_NAME = "sentence"
        private const val MAX_CACHED_FILES = 200

        private fun cacheKey(voice: CardVoice, text: String, rate: Double): String {
            val raw = if (rate == 1.0) "${voice.id}:$text" else "${voice.id}@$rate:$text"
            val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(20)
        }
    }
}
