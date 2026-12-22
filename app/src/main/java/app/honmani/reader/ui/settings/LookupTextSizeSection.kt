package app.honmani.reader.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItem
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.data.settings.AppearanceSettings
import app.honmani.reader.sharedui.resources.Res
import app.honmani.reader.sharedui.resources.settings_lookup_text_size
import app.honmani.reader.sharedui.resources.settings_lookup_text_size_details
import app.honmani.reader.sharedui.resources.settings_lookup_text_size_label
import app.honmani.reader.sharedui.resources.settings_lookup_text_size_value
import app.honmani.reader.ui.theme.Haptic
import app.honmani.reader.ui.theme.rememberHaptics
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** Settings → Reading: the size of the lookup panel's text, 85% to 150% in steps of 5 (100% by default). */
@Composable
fun LookupTextSizeSection() {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as HonmaniApplication).container.appearanceSettings }
    val percent by settings.lookupTextPercent.collectAsStateWithLifecycle()
    val min = AppearanceSettings.LOOKUP_TEXT_MIN
    val max = AppearanceSettings.LOOKUP_TEXT_MAX
    ListItem(
        headlineContent = { Text(stringResource(Res.string.settings_lookup_text_size, percent)) },
        supportingContent = {
            Column {
                Text(stringResource(Res.string.settings_lookup_text_size_details))
                val label = stringResource(Res.string.settings_lookup_text_size_label)
                val value = stringResource(Res.string.settings_lookup_text_size_value, percent)
                val haptics = rememberHaptics()
                Slider(
                    // Named, and read as the size rather than the slider's position in its range.
                    modifier = Modifier.semantics {
                        contentDescription = label
                        stateDescription = value
                    },
                    value = percent.toFloat(),
                    onValueChange = {
                        val next = it.roundToInt()
                        if (next != percent) haptics.perform(Haptic.Tick)
                        settings.setLookupTextPercent(next)
                    },
                    valueRange = min.toFloat()..max.toFloat(),
                    steps = (max - min) / AppearanceSettings.LOOKUP_TEXT_STEP - 1,
                )
            }
        },
    )
}
