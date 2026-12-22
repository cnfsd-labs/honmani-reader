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
import app.honmani.reader.data.settings.AccentRandom
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.settings_accent_random_daily
import app.honmani.reader.sharedui.resources.settings_accent_random_launch
import app.honmani.reader.sharedui.resources.settings_accent_random_off
import org.jetbrains.compose.resources.stringResource

/** Settings → Appearance: Off / Every day / Every launch for a random accent colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RandomAccentSection() {
    val container = LocalHonmaniContainer.current
    val mode by container.appearanceSettings.randomAccent.collectAsStateWithLifecycle()
    SettingsTextRow(SettingsEntry.RANDOM_ACCENT)
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (choice in AccentRandom.entries) {
                FilterChip(
                    selected = choice == mode,
                    onClick = { container.appearanceSettings.setRandomAccent(choice, container.dayClock.today().toEpochDay()) },
                    label = {
                        Text(
                            stringResource(
                                when (choice) {
                                    AccentRandom.OFF -> Res.string.settings_accent_random_off
                                    AccentRandom.DAILY -> Res.string.settings_accent_random_daily
                                    AccentRandom.LAUNCH -> Res.string.settings_accent_random_launch
                                },
                            ),
                        )
                    },
                )
            }
        }
    }
}
