package app.honmani.reader.anki

import java.io.File
import kotlinx.coroutines.flow.StateFlow

/** Says words and sentences in the lookup panel and in reviews. */
interface WordAudioPlayer {
    /** A recording is playing right now (UI sounds keep quiet meanwhile). */
    val playing: Boolean get() = playingFlow.value

    /** Reactive playing state so UI controls can show a Stop button while speech plays. */
    val playingFlow: StateFlow<Boolean>

    /** How many sounds have started; whoever started one can tell whether another has replaced it since. */
    val plays: Int

    /**
     * Plays [text]; returns why it couldn't, or null once it plays. [phoneOnly] says it with the device's own
     * voice whatever voice the user chose (what plays by itself never costs money or leaves the device).
     */
    suspend fun play(text: String, phoneOnly: Boolean = false): VoiceProblem?

    /** Reads the sentence [text] aloud with the device's voice; returns why it couldn't, or null once it plays. */
    suspend fun playSentence(text: String): VoiceProblem?

    /** Plays a recording that belongs to someone else (it is never deleted); [label] says in the log what it is. */
    suspend fun playFile(file: File, label: String = "clip"): VoiceProblem?

    /** Stops what is playing, if anything (or about to play). Call it on the main thread. */
    fun stop()
}
