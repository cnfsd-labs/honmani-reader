package app.honmani.reader.anki

/**
 * Audio focus around a short spoken sound: [request] before it plays, [release] when it
 * ends or is stopped, so other audio that was playing comes back at full volume.
 */
interface PlaybackFocus {
    /** Asks for focus; false if it was refused (the sound plays anyway: it is short). */
    fun request(): Boolean

    fun release()

    companion object {
        /** No focus handling (tests, and callers that don't care). */
        val None = object : PlaybackFocus {
            override fun request() = true
            override fun release() = Unit
        }
    }
}
