package app.honmani.reader.widget

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.R
import app.honmani.reader.ui.theme.HonmaniTheme

/**
 * Shown by the launcher as the widget is placed: asks whether it should also refresh every hour.
 * The widget is added either way (also when the question is dismissed); the answer is the
 * Settings switch "Refresh the widget every hour".
 */
class WidgetConfigActivity : ComponentActivity() {
    private var widgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetId = intent?.extras?.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
            ?: AppWidgetManager.INVALID_APPWIDGET_ID
        // OK from the start: backing out of the question still adds the widget.
        setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
        val container = (application as HonmaniApplication).container
        val appearance = container.appearanceSettings
        setContent {
            val accent by appearance.accent.collectAsStateWithLifecycle()
            val customHue by appearance.customHue.collectAsStateWithLifecycle()
            val eInk by appearance.eInk.collectAsStateWithLifecycle()
            val animations by appearance.animations.collectAsStateWithLifecycle()
            HonmaniTheme(accent = accent, customHue = customHue, eInk = eInk, animations = animations) {
                AlertDialog(
                    onDismissRequest = { answer(null) },
                    title = { Text(stringResource(R.string.widget_config_title)) },
                    text = {
                        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                            Text(stringResource(R.string.widget_config_text))
                        }
                    },
                    confirmButton = { TextButton(onClick = { answer(true) }) { Text(stringResource(R.string.widget_config_hourly)) } },
                    dismissButton = { TextButton(onClick = { answer(false) }) { Text(stringResource(R.string.widget_config_on_use)) } },
                )
            }
        }
    }

    /** [hourly] null: dismissed, the switch stays as it was. */
    private fun answer(hourly: Boolean?) {
        val container = (application as HonmaniApplication).container
        if (hourly != null) container.widgetSettings.setHourly(hourly)
        WidgetRefreshWorker.sync(this)
        HonmaniWidget.refresh(this)
        finish()
    }
}
