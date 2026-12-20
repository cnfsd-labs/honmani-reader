package app.honmani.reader.platform

actual object PlatformClock {
    actual fun monotonicMillis(): Long = System.nanoTime() / 1_000_000L
}
