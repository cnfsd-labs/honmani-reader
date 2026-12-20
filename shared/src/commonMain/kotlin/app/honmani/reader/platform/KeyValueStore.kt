package app.honmani.reader.platform

/**
 * Typed key-value persistence shared across platforms (wraps `SharedPreferences` on Android
 * and an atomic JSON file store on JVM desktop).
 */
interface KeyValueStore {
    fun getString(key: String, defValue: String?): String?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun getStringSet(key: String, defValue: Set<String>?): Set<String>?
    fun contains(key: String): Boolean
    fun all(): Map<String, Any?>
    fun edit(block: KeyValueEditor.() -> Unit)

    /**
     * Registers [listener] to be called with each modified key (or `null` when the store is
     * cleared). Returns a handle that unregisters the listener when invoked.
     */
    fun registerListener(listener: (key: String?) -> Unit): () -> Unit
}

/** Mutator passed to [KeyValueStore.edit]. */
interface KeyValueEditor {
    fun putString(key: String, value: String?)
    fun putInt(key: String, value: Int)
    fun putLong(key: String, value: Long)
    fun putFloat(key: String, value: Float)
    fun putBoolean(key: String, value: Boolean)
    fun putStringSet(key: String, value: Set<String>?)
    fun remove(key: String)
    fun clear()
}
