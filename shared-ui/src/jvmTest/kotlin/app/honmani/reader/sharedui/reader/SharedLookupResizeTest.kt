package app.honmani.reader.sharedui.reader

import app.honmani.reader.platform.KeyValueEditor
import app.honmani.reader.platform.KeyValueStore
import org.junit.Assert.assertEquals
import org.junit.Test

class SharedLookupResizeTest {
    @Test
    fun clampsWidthToAllowedRange() {
        assertEquals(LookupPaneSizing.MIN_WIDTH_DP, LookupPaneSizing.clampWidthDp(100))
        assertEquals(LookupPaneSizing.MIN_WIDTH_DP, LookupPaneSizing.clampWidthDp(280))
        assertEquals(420, LookupPaneSizing.clampWidthDp(420))
        assertEquals(LookupPaneSizing.MAX_WIDTH_DP, LookupPaneSizing.clampWidthDp(560))
        assertEquals(LookupPaneSizing.MAX_WIDTH_DP, LookupPaneSizing.clampWidthDp(999))

        assertEquals(280f, LookupPaneSizing.clampWidthDp(120.5f), 0.001f)
        assertEquals(560f, LookupPaneSizing.clampWidthDp(700.2f), 0.001f)
    }

    @Test
    fun persistsClampedWidthInKeyValueStore() {
        val store = InMemoryKeyValueStore()
        assertEquals(LookupPaneSizing.DEFAULT_WIDTH_DP, LookupPaneSizing.loadWidthDp(store))

        val saved = LookupPaneSizing.saveWidthDp(store, 460)
        assertEquals(460, saved)
        assertEquals(460, store.getInt(LookupPaneSizing.KEY_WIDTH_DP, -1))
        assertEquals(460, LookupPaneSizing.loadWidthDp(store))

        // Out-of-range values clamp on save and load.
        assertEquals(LookupPaneSizing.MAX_WIDTH_DP, LookupPaneSizing.saveWidthDp(store, 800))
        assertEquals(LookupPaneSizing.MAX_WIDTH_DP, LookupPaneSizing.loadWidthDp(store))

        store.edit { putInt(LookupPaneSizing.KEY_WIDTH_DP, 50) }
        assertEquals(LookupPaneSizing.MIN_WIDTH_DP, LookupPaneSizing.loadWidthDp(store))
    }

    private class InMemoryKeyValueStore : KeyValueStore {
        private val map = LinkedHashMap<String, Any?>()

        override fun getString(key: String, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getInt(key: String, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String, defValue: Set<String>?): Set<String>? =
            (map[key] as? Set<String>) ?: defValue
        override fun contains(key: String): Boolean = key in map
        override fun all(): Map<String, Any?> = map.toMap()
        override fun edit(block: KeyValueEditor.() -> Unit) {
            val editor = object : KeyValueEditor {
                override fun putString(key: String, value: String?) { map[key] = value }
                override fun putInt(key: String, value: Int) { map[key] = value }
                override fun putLong(key: String, value: Long) { map[key] = value }
                override fun putFloat(key: String, value: Float) { map[key] = value }
                override fun putBoolean(key: String, value: Boolean) { map[key] = value }
                override fun putStringSet(key: String, value: Set<String>?) { map[key] = value }
                override fun remove(key: String) { map.remove(key) }
                override fun clear() { map.clear() }
            }
            editor.block()
        }
        override fun registerListener(listener: (key: String?) -> Unit): () -> Unit = {}
    }
}
