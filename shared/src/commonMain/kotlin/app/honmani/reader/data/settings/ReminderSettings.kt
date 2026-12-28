package app.honmani.reader.data.settings

import app.honmani.reader.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The daily reminder of due reviews (off by default). About this phone's notifications, so in the device preferences, never backed up. */
class ReminderSettings(private val preferences: KeyValueStore) {
    private val _hour = MutableStateFlow(preferences.getInt(KEY_HOUR, OFF).takeIf { it in 0..23 })

    /** The hour of the day to remind at; null: no reminder. */
    val hour: StateFlow<Int?> = _hour.asStateFlow()

    fun setHour(hour: Int?) {
        _hour.value = hour
        preferences.edit { putInt(KEY_HOUR, hour ?: OFF) }
    }

    companion object {
        const val KEY_HOUR = "review_reminder_hour"
        private const val OFF = -1
        val CHOICES = listOf(7, 9, 12, 15, 18, 20, 22)
    }
}
