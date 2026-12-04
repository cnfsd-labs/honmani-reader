package app.honmani.reader.ui.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.R
import app.honmani.reader.ui.InfoAction

/** Settings → Reading: whether the lookup panel animates open (on by default; off opens it instantly). */
@Composable
fun LookupAnimationSection() {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as HonmaniApplication).container.appearanceSettings }
    val on by settings.lookupAnimation.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_lookup_animation)) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoAction(stringResource(R.string.settings_lookup_animation), stringResource(R.string.settings_lookup_animation_details))
                Switch(checked = on, onCheckedChange = null)
            }
        },
        modifier = Modifier.toggleable(on, role = Role.Switch, onValueChange = settings::setLookupAnimation),
    )
}
