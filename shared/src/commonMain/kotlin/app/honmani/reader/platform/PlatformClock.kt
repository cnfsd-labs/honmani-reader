package app.honmani.reader.platform

/** Monotonic clock for measuring elapsed durations independent of wall-clock changes. */
expect object PlatformClock {
    fun monotonicMillis(): Long
}
