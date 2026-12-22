package app.honmani.reader.ui.settings

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.data.settings.DaySettings
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.settings_day_start_details
import app.honmani.reader.sharedui.resources.settings_day_start_midnight
import java.util.Calendar
import org.jetbrains.compose.resources.stringResource

/** Settings → Goal and time: the hour after midnight when a reading and review day starts (midnight by default). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayStartSection() {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as HonmaniApplication).container.daySettings }
    val startHour by settings.startHour.collectAsStateWithLifecycle()
    SettingsTextRow(SettingsEntry.DAY_START, info = Res.string.settings_day_start_details)
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (hour in DaySettings.CHOICES) {
                FilterChip(
                    selected = hour == startHour,
                    onClick = { settings.setStartHour(hour) },
                    label = {
                        Text(
                            if (hour == 0) stringResource(Res.string.settings_day_start_midnight) else hourText(context, hour),
                        )
                    },
                )
            }
        }
    }
}

/** [hour] o'clock in the phone's time format: "4:00 AM" or "04:00" as the 12/24-hour setting has it. */
private fun hourText(context: Context, hour: Int): String {
    val time = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour)
        set(Calendar.MINUTE, 0)
    }
    return DateFormat.getTimeFormat(context).format(time.time)
}
