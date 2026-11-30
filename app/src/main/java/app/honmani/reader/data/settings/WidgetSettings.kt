package app.honmani.reader.data.settings

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The home-screen widget's "Refresh every hour" (off by default). Widgets belong to this phone's
 * launcher, so the choice is in the device preferences, never backed up.
 */
class WidgetSettings(private val preferences: SharedPreferences) {
    private val _hourly = MutableStateFlow(preferences.getBoolean(KEY_HOURLY, false))
    val hourly: StateFlow<Boolean> = _hourly.asStateFlow()

    fun setHourly(on: Boolean) {
        _hourly.value = on
        preferences.edit().putBoolean(KEY_HOURLY, on).apply()
    }

    companion object {
        const val KEY_HOURLY = "widget_hourly_refresh"
    }
}
