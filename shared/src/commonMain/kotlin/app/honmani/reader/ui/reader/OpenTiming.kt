package app.honmani.reader.ui.reader

import app.honmani.reader.platform.HonmaniLog

/** Logs how long a book takes from the tap in the library until it is on screen, step by step (`Honmani.open`). */
object OpenTiming {
    @Volatile
    private var tappedAt = 0L

    fun tapped() {
        tappedAt = System.nanoTime()
    }

    fun step(name: String) {
        val from = tappedAt
        if (from != 0L) HonmaniLog.d(TAG, "$name after ${(System.nanoTime() - from) / 1_000_000} ms")
    }

    /** The reader is uncovered: the opening is over. */
    fun onScreen() {
        step("on screen")
        tappedAt = 0L
    }

    private const val TAG = "Honmani.open"
}
