package app.honmani.reader.ui.review

import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.action_cancel
import app.honmani.reader.sharedui.resources.review_ask_on_confirm
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.jetbrains.compose.resources.stringResource

/** "Ask again on…": the day a word comes back, from tomorrow on. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AskOnDialog(onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The calendar counts its days in UTC.
    val clock = LocalHonmaniContainer.current.dayClock
    val tomorrow = remember { clock.today().plusDays(1) }
    val from = remember(tomorrow) { tomorrow.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }
    val state = rememberDatePickerState(
        initialSelectedDateMillis = from,
        yearRange = tomorrow.year..tomorrow.year + YEARS,
        selectableDates = remember(from) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= from
            }
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = state.selectedDateMillis != null,
                onClick = { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
            ) { Text(stringResource(Res.string.review_ask_on_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } },
    ) { DatePicker(state) }
}

private const val YEARS = 5
