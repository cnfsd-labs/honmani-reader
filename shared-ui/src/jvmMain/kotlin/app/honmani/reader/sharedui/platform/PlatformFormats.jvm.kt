package app.honmani.reader.sharedui.platform

import androidx.compose.runtime.Composable
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** The order `DateTimeFormatter.ofLocalizedPattern` wants its letters in. */
private const val SKELETON_ORDER = "GyQMwEdBhHmsv"

actual fun localizedDateFormat(locale: Locale, skeleton: String): DateTimeFormatter {
    val ordered = skeleton.toList().sortedBy { SKELETON_ORDER.indexOf(it) }.joinToString("").replace("yyyy", "y")
    return DateTimeFormatter.ofLocalizedPattern(ordered).withLocale(locale)
}

actual fun relativeTimeText(at: Long, now: Long): String {
    val minutes = (now - at).coerceAtLeast(0) / 60_000
    fun ago(count: Long, unit: String) = "$count $unit${if (count == 1L) "" else "s"} ago"
    return when {
        minutes < 60 -> ago(minutes, "minute")
        minutes < 24 * 60 -> ago(minutes / 60, "hour")
        minutes < 7 * 24 * 60 -> ago(minutes / (24 * 60), "day")
        else -> DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))
    }
}

actual fun dateTimeText(at: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

actual fun fileSizeText(bytes: Long): String {
    val (value, unit) = scaledSize(bytes)
    return NumberFormat.getInstance().apply { maximumFractionDigits = sizeDecimals(value, unit) }.format(value) + " " + unit
}

@Composable
actual fun hourText(hour: Int): String = LocalTime.of(hour, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
