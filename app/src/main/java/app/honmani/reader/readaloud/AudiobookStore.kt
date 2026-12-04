package app.honmani.reader.readaloud

import android.content.SharedPreferences
import app.honmani.reader.data.library.TextEncoding
import java.io.File
import java.security.MessageDigest
import kotlin.math.roundToLong

/** The audio and subtitles a book is paired with. [srtHash] names the subtitle copy the matching was made from. */
data class AudiobookPairing(val audio: String, val srtHash: String)

/**
 * What the reader chose for each book's audiobook, on this phone only: the audio file (its content
 * URI; the app holds read permission for it), a copy of the subtitle file kept in app storage, and
 * where the audio was last. The three go in the "device" preferences (never backed up) under the
 * book's content hash; the subtitle copy and the matching worked out from it
 * ([AudiobookAlignment], a cache) are files in [directory]. Call the file functions off the main thread.
 */
class AudiobookStore(
    private val preferences: SharedPreferences,
    private val directory: File,
) {
    fun pairing(bookHash: String): AudiobookPairing? {
        val audio = preferences.getString(key(bookHash, AUDIO), null) ?: return null
        val srt = preferences.getString(key(bookHash, SRT), null) ?: return null
        return AudiobookPairing(audio, srt)
    }

    /** Whether a book is still paired with [audio]: its permission must stay. */
    fun isPaired(audio: String): Boolean =
        preferences.all.any { (key, value) -> key.startsWith("audiobook.") && key.endsWith(".$AUDIO") && value == audio }

    /** Pairs the book with [audio] and the subtitles in [srtBytes]; the position starts over. */
    fun pair(bookHash: String, audio: String, srtBytes: ByteArray): AudiobookPairing {
        val hash = sha256(srtBytes)
        directory.mkdirs()
        deleteFiles(bookHash)
        deleteClips(bookHash)
        File(directory, "${name(bookHash)}.srt").writeBytes(srtBytes)
        preferences.edit()
            .putString(key(bookHash, AUDIO), audio)
            .putString(key(bookHash, SRT), hash)
            .remove(key(bookHash, POSITION))
            .remove(key(bookHash, OFFSET))
            .apply()
        return AudiobookPairing(audio, hash)
    }

    /** The subtitle copy as text (UTF-8, Shift_JIS, EUC-JP or UTF-16: [TextEncoding]), or null if it is gone. */
    fun subtitles(bookHash: String): String? {
        val file = File(directory, "${name(bookHash)}.srt").takeIf { it.isFile } ?: return null
        val bytes = file.readBytes()
        val start = TextEncoding.bomLength(bytes)
        return String(bytes, start, bytes.size - start, TextEncoding.detect(bytes))
    }

    fun alignment(bookHash: String, srtHash: String): AudiobookAlignment? =
        File(directory, "${name(bookHash)}-$srtHash.align").takeIf { it.isFile }?.let { AudiobookAlignment.parse(it.readText()) }

    fun saveAlignment(bookHash: String, srtHash: String, alignment: AudiobookAlignment) {
        directory.mkdirs()
        File(directory, "${name(bookHash)}-$srtHash.align").writeText(alignment.serialize())
    }

    fun position(bookHash: String): Long = preferences.getLong(key(bookHash, POSITION), 0L).coerceAtLeast(0)

    fun savePosition(bookHash: String, ms: Long) {
        // Only for a book that is paired: a late save must not bring a removed pairing's position back.
        if (preferences.contains(key(bookHash, AUDIO))) preferences.edit().putLong(key(bookHash, POSITION), ms).apply()
    }

    /** The raw name of how the book was last used ([SessionMode]); null if never recorded. Kept apart from the pairing. */
    fun lastMode(bookHash: String): String? = preferences.getString(key(bookHash, MODE), null)

    fun saveLastMode(bookHash: String, mode: String) {
        preferences.edit().putString(key(bookHash, MODE), mode).apply()
    }

    /** The playing speed, kept for all books (snapped within [app.honmani.reader.data.settings.ReadAloudSettings.MIN_RATE]..[app.honmani.reader.data.settings.ReadAloudSettings.MAX_RATE]). */
    fun rate(): Float = app.honmani.reader.data.settings.ReadAloudSettings.parseRate(preferences.getFloat(RATE, 1f))

    fun saveRate(rate: Float) {
        preferences.edit().putFloat(RATE, app.honmani.reader.data.settings.ReadAloudSettings.snapRate(rate)).apply()
    }

    /** Per-book subtitle sync offset in ms ([MIN_OFFSET_MS]..[MAX_OFFSET_MS], [OFFSET_STEP_MS] steps). Positive delays highlights. */
    fun offsetMs(bookHash: String): Long = snapOffsetMs(preferences.getLong(key(bookHash, OFFSET), 0L))

    fun saveOffsetMs(bookHash: String, ms: Long) {
        if (preferences.contains(key(bookHash, AUDIO))) {
            preferences.edit().putLong(key(bookHash, OFFSET), snapOffsetMs(ms)).apply()
        }
    }

    /** Removes the pairing and everything kept for it. */
    fun forget(bookHash: String) {
        preferences.edit()
            .remove(key(bookHash, AUDIO))
            .remove(key(bookHash, SRT))
            .remove(key(bookHash, POSITION))
            .remove(key(bookHash, OFFSET))
            .remove(key(bookHash, MODE))
            .apply()
        deleteFiles(bookHash)
        deleteClips(bookHash)
    }

    private fun deleteClips(bookHash: String) {
        val prefix = name(bookHash) + "-"
        clipDirectory.listFiles { file -> file.name.startsWith(prefix) }?.forEach { it.delete() }
    }

    private fun deleteFiles(bookHash: String) {
        val prefix = name(bookHash)
        directory.listFiles { file -> file.name == "$prefix.srt" || file.name.startsWith("$prefix-") }?.forEach { it.delete() }
    }

    /** Where [app.honmani.reader.readaloud.SentenceClips] keeps the sentence clips cut from the audio; its own folder, never backed up. */
    val clipDirectory: File get() = File(directory, "clips")

    /** The book's hash as it starts the names of its files here. */
    fun fileName(bookHash: String): String = name(bookHash)

    private fun key(bookHash: String, field: String) = "audiobook.${name(bookHash)}.$field"

    /** The hash as a file name part. */
    private fun name(bookHash: String) = bookHash.filter { it.isLetterOrDigit() }

    companion object {
        private const val AUDIO = "audio"
        private const val SRT = "srt"
        private const val POSITION = "position"
        private const val OFFSET = "offset"
        private const val MODE = "mode"
        private const val RATE = "audiobook.rate"

        const val MIN_OFFSET_MS = -4_000L
        const val MAX_OFFSET_MS = 4_000L
        const val OFFSET_STEP_MS = 100L

        /** Snaps [ms] to the nearest [OFFSET_STEP_MS] within [MIN_OFFSET_MS]..[MAX_OFFSET_MS]. */
        fun snapOffsetMs(ms: Long): Long {
            val clamped = ms.coerceIn(MIN_OFFSET_MS, MAX_OFFSET_MS)
            return (clamped.toDouble() / OFFSET_STEP_MS).roundToLong() * OFFSET_STEP_MS
        }

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).take(16).joinToString("") { "%02x".format(it) }
    }
}
