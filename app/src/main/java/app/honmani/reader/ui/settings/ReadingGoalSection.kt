package app.honmani.reader.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.widget.HonmaniWidget

/** Settings → Goal and time: the daily reading goal, off until switched on; its progress shows in Progress. */
@Composable
fun ReadingGoalSection() {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as HonmaniApplication).container.readingGoalSettings }
    val enabled by settings.enabled.collectAsStateWithLifecycle()
    val minutes by settings.minutes.collectAsStateWithLifecycle()
    SettingsSwitchRow(SettingsEntry.DAILY_GOAL, checked = enabled, onCheckedChange = {
        settings.setEnabled(it)
        HonmaniWidget.refresh(context)
    })
    if (enabled) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            GoalMinutesChips(selected = minutes, onChosen = {
                settings.setMinutes(it)
                HonmaniWidget.refresh(context)
            })
        }
    }
}
