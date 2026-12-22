package app.honmani.reader.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.data.settings.DaySettings
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.platform.hourText
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.settings_day_start_details
import app.honmani.reader.sharedui.resources.settings_day_start_midnight
import org.jetbrains.compose.resources.stringResource

/** Settings → Goal and time: the hour after midnight when a reading and review day starts (midnight by default). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayStartSection() {
    val settings = LocalHonmaniContainer.current.daySettings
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
                            if (hour == 0) stringResource(Res.string.settings_day_start_midnight) else hourText(hour),
                        )
                    },
                )
            }
        }
    }
}
