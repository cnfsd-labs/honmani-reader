package app.honmani.reader.platform

import android.content.SharedPreferences

/** [KeyValueStore] backed by Android's [SharedPreferences]. */
class AndroidKeyValueStore(
    private val preferences: SharedPreferences,
) : KeyValueStore {
    // SharedPreferences keeps listeners in a WeakHashMap; retain wrappers strongly until unregistered.
    private val activeListeners = LinkedHashSet<SharedPreferences.OnSharedPreferenceChangeListener>()

    override fun getString(key: String, defValue: String?): String? =
        preferences.getString(key, defValue)

    override fun getInt(key: String, defValue: Int): Int =
        preferences.getInt(key, defValue)

    override fun getLong(key: String, defValue: Long): Long =
        preferences.getLong(key, defValue)

    override fun getFloat(key: String, defValue: Float): Float =
        preferences.getFloat(key, defValue)

    override fun getBoolean(key: String, defValue: Boolean): Boolean =
        preferences.getBoolean(key, defValue)

    override fun getStringSet(key: String, defValue: Set<String>?): Set<String>? =
        preferences.getStringSet(key, defValue)?.toSet()

    override fun contains(key: String): Boolean = preferences.contains(key)

    override fun all(): Map<String, Any?> = preferences.all.toMap()

    override fun edit(block: KeyValueEditor.() -> Unit) {
        val editor = preferences.edit()
        Editor(editor).block()
        editor.apply()
    }

    override fun registerListener(listener: (key: String?) -> Unit): () -> Unit {
        val platformListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            listener(key)
        }
        synchronized(activeListeners) {
            activeListeners.add(platformListener)
        }
        preferences.registerOnSharedPreferenceChangeListener(platformListener)
        return {
            preferences.unregisterOnSharedPreferenceChangeListener(platformListener)
            synchronized(activeListeners) {
                activeListeners.remove(platformListener)
            }
        }
    }

    private class Editor(
        private val delegate: SharedPreferences.Editor,
    ) : KeyValueEditor {
        override fun putString(key: String, value: String?) {
            if (value == null) delegate.remove(key) else delegate.putString(key, value)
        }

        override fun putInt(key: String, value: Int) {
            delegate.putInt(key, value)
        }

        override fun putLong(key: String, value: Long) {
            delegate.putLong(key, value)
        }

        override fun putFloat(key: String, value: Float) {
            delegate.putFloat(key, value)
        }

        override fun putBoolean(key: String, value: Boolean) {
            delegate.putBoolean(key, value)
        }

        override fun putStringSet(key: String, value: Set<String>?) {
            if (value == null) delegate.remove(key) else delegate.putStringSet(key, value.toSet())
        }

        override fun remove(key: String) {
            delegate.remove(key)
        }

        override fun clear() {
            delegate.clear()
        }
    }
}
