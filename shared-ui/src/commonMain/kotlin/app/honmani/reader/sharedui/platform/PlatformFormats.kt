package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A date in [locale]'s own order for the parts in [skeleton], such as "MMMd" or "MMMMyyyy" (letters of `DateTimeFormatter`). */
expect fun localizedDateFormat(locale: Locale, skeleton: String): DateTimeFormatter

/** How long ago [at] was, in minutes, hours or days, both in epoch milliseconds: "5 minutes ago". */
expect fun relativeTimeText(at: Long, now: Long = System.currentTimeMillis()): String

/** The date and time [at] (epoch milliseconds), short: "Dec 22, 2026, 3:04 PM". */
expect fun dateTimeText(at: Long): String

/** [bytes] as "12.3 MB", in units of 1,000. */
expect fun fileSizeText(bytes: Long): String

internal fun scaledSize(bytes: Long): Pair<Double, String> = when {
    bytes < 1_000 -> bytes.toDouble() to "B"
    bytes < 1_000_000 -> bytes / 1e3 to "kB"
    bytes < 1_000_000_000 -> bytes / 1e6 to "MB"
    else -> bytes / 1e9 to "GB"
}

/** Digits behind the point: "1.25 GB", "12.3 MB", "340 kB". */
internal fun sizeDecimals(value: Double, unit: String): Int = when {
    unit == "B" || value >= 100 -> 0
    value >= 10 -> 1
    else -> 2
}

/** [hour] o'clock the way this device writes times: "4:00 AM" or "04:00". */
@Composable
expect fun hourText(hour: Int): String
