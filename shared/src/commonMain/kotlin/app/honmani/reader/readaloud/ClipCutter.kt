package app.honmani.reader.readaloud

import java.io.File

/** Cuts a stretch out of an audiobook into a small file. */
fun interface ClipCutter {
    /**
     * Cuts [range] of [audio] (a file path or content URI) into a file named [target] plus the
     * extension that fits the audio. Returns the file, or null if the audio can't be cut (an
     * unknown format, the file is gone, nothing in the range); the caller then goes without a
     * clip. Call off the main thread.
     */
    fun cut(audio: String, range: ClipRange, target: File): File?
}
