package app.honmani.reader.audio

/** The short interface sounds (Settings → Appearance → Sounds). */
enum class UiSound { GOT_IT, FORGOT, SESSION_DONE, MILESTONE, LEVEL_UP, MARK, CONFIRM }

/** Plays [UiSound]s while they are switched on and nothing else is heard. */
interface UiSoundPlayer {
    /** Read aloud or the audiobook is running in the reader; set by the reader screen. */
    var readerSpeaking: Boolean

    /** Main thread only. */
    fun play(sound: UiSound)
}
