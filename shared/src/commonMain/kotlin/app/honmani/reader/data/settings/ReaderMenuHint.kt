package app.honmani.reader.data.settings

import app.honmani.reader.platform.KeyValueStore

/**
 * A one-time hint: on the first book that opens, how to turn pages and where the reader menu is; after the first
 * lookup, that the word was saved ([SAVED_WORDS]). Kept in the "device" preferences: it is about this phone's first use
 * and is never backed up.
 */
class ReaderMenuHint(private val preferences: KeyValueStore, private val key: String = MENU) {
    /** True the first time it is asked, ever; the hint counts as shown from then on. */
    @Synchronized
    fun take(): Boolean {
        if (preferences.getBoolean(key, false)) return false
        preferences.edit { putBoolean(key, true) }
        return true
    }

    companion object {
        const val SAVED_WORDS = "saved_words_hint_shown"

        /** What − and + beside the looked-up word do. */
        const val MATCH = "match_hint_shown"
        private const val MENU = "reader_menu_hint_shown"
    }
}
