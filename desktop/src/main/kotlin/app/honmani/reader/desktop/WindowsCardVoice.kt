package app.honmani.reader.desktop

import app.honmani.reader.anki.CardVoice
import app.honmani.reader.anki.VoiceException
import app.honmani.reader.anki.VoiceProblem
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Desktop [CardVoice] backed by Windows OneCore / SAPI5 (`ISpStream` WAV synthesis at
 * 22 kHz 16-bit mono PCM).
 *
 * Used for offline Anki card audio and desktop word/sentence playback when Google Cloud TTS
 * is not configured.
 */
class WindowsCardVoice(
    private val preferredVoiceId: () -> String? = { null },
) : CardVoice {
    override val extension: String = "wav"

    override val id: String
        get() = "win-tts:" + (preferredVoiceId()?.ifBlank { null } ?: "default")

    override val maxInputLength: Int = 4_000

    override suspend fun speak(text: String, out: File, rate: Double) {
        if (!NativeWin32Bridge.isAvailable) {
            throw VoiceException(VoiceProblem.NO_ENGINE)
        }
        withContext(Dispatchers.IO) {
            val voices = NativeWin32Bridge.listJapaneseVoices()
            if (voices.isEmpty()) {
                throw VoiceException(VoiceProblem.NO_JAPANESE)
            }
            val voiceId = preferredVoiceId()?.takeIf { req -> voices.any { it.id == req } }
                ?: voices.first().id
            out.parentFile?.mkdirs()
            val ok = NativeWin32Bridge.synthesizeWav(
                voiceId = voiceId,
                text = text,
                rate = rate.coerceIn(0.35, 3.0),
                outputPath = out.absolutePath,
            )
            if (!ok || !out.isFile || out.length() == 0L) {
                if (out.exists()) out.delete()
                throw VoiceException(VoiceProblem.FAILED)
            }
        }
    }
}
