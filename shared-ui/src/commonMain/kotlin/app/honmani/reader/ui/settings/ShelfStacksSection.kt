package app.honmani.reader.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.sharedui.platform.LocalHonmaniContainer
import app.honmani.reader.ui.library.StackChips

/** Settings → Appearance: what the library shows as one cover (also in its Order menu). */
@Composable
fun ShelfStacksSection() {
    val settings = LocalHonmaniContainer.current.appearanceSettings
    val chosen by settings.shelfStacks.collectAsStateWithLifecycle()
    SettingsTextRow(SettingsEntry.SHELF_STACKS)
    Box(Modifier.padding(horizontal = 16.dp)) { StackChips(chosen, settings::setShelfStacks) }
}
