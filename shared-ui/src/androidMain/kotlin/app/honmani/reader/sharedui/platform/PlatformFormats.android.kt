package app.honmani.reader.sharedui.platform

import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

actual fun localizedDateFormat(locale: Locale, skeleton: String): DateTimeFormatter =
    DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)

actual fun relativeTimeText(at: Long, now: Long): String =
    DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()

actual fun dateTimeText(at: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()))

actual fun fileSizeText(bytes: Long): String {
    val (value, unit) = scaledSize(bytes)
    val measure = when (unit) {
        "B" -> MeasureUnit.BYTE
        "kB" -> MeasureUnit.KILOBYTE
        "MB" -> MeasureUnit.MEGABYTE
        else -> MeasureUnit.GIGABYTE
    }
    val locale = Locale.getDefault()
    val numbers = android.icu.text.NumberFormat.getInstance(locale).apply { maximumFractionDigits = sizeDecimals(value, unit) }
    return MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.SHORT, numbers).format(Measure(value, measure))
}

@Composable
actual fun hourText(hour: Int): String {
    // The phone's 12/24-hour setting counts, not only its language.
    val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hm")
    return LocalTime.of(hour, 0).format(DateTimeFormatter.ofPattern(pattern))
}
