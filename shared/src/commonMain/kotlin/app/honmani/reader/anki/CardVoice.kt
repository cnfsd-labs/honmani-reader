package app.honmani.reader.anki

import java.io.File
import java.io.IOException

/** Why audio for a card could not be made. */
enum class VoiceProblem {
    NO_ENGINE,
    NO_JAPANESE,
    FAILED,
    NO_KEY,
    KEY_REJECTED,
    QUOTA,
    NETWORK,

    /** The Google Cloud project of the key has no billing account (a paid voice needs one). */
    BILLING_DISABLED,

    /** The Cloud Text-to-Speech API is not switched on in the key's project. */
    SERVICE_DISABLED,
}

/**
 * [status] is the HTTP status of the answer (0 if there was none), [retryAfterSeconds] what the
 * server's Retry-After header asked for.
 */
class VoiceException(
    val problem: VoiceProblem,
    cause: Throwable? = null,
    val status: Int = 0,
    val retryAfterSeconds: Long? = null,
    /** The service's own explanation of an error answer, such as Google's `error.message`; empty if none. */
    val detail: String = "",
) : IOException(problem.name, cause)

/** Turns Japanese text into an audio file for a card. */
interface CardVoice {
    /** The file extension of what [speak] writes, such as "mp3". */
    val extension: String

    /**
     * What makes this voice's recordings differ from another's (engine, voice name): part of the
     * cache key and the sound file name, so a changed voice doesn't reuse old audio. Production
     * implementations must override this with a fixed prefix so R8 class renaming does not change
     * file names between releases.
     */
    val id: String get() = javaClass.name

    /** The longest text (in characters) the voice takes in one go; longer text isn't spoken. */
    val maxInputLength: Int get() = Int.MAX_VALUE

    /**
     * Writes [text] spoken to [out], at [rate] times the normal speed; throws [VoiceException]
     * on failure.
     */
    suspend fun speak(text: String, out: File, rate: Double = 1.0)
}
