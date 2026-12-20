package app.honmani.reader.platform

import android.os.SystemClock

actual object PlatformClock {
    actual fun monotonicMillis(): Long =
        try {
            SystemClock.elapsedRealtime()
        } catch (_: RuntimeException) {
            System.nanoTime() / 1_000_000L
        }
}
