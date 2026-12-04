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
import app.honmani.reader.widget.WidgetRefreshWorker

/** Settings → Goal and time: "Refresh the widget every hour" (off by default; also asked as a widget is placed). */
@Composable
fun WidgetRefreshSection() {
    val context = LocalContext.current
    val settings = remember { (context.applicationContext as HonmaniApplication).container.widgetSettings }
    val on by settings.hourly.collectAsStateWithLifecycle()
    ListItem(
        headlineContent = { Text(stringResource(R.string.settings_widget_hourly)) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfoAction(stringResource(R.string.settings_widget_hourly), stringResource(R.string.settings_widget_hourly_details))
                Switch(checked = on, onCheckedChange = null)
            }
        },
        modifier = Modifier.toggleable(on, role = Role.Switch, onValueChange = {
            settings.setHourly(it)
            WidgetRefreshWorker.sync(context)
        }),
    )
}
