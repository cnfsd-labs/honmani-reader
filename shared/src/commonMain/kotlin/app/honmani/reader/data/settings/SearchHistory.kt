package app.honmani.reader.data.settings

import app.honmani.reader.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** The last dictionary searches, newest first, kept on this phone only. */
class SearchHistory(private val preferences: KeyValueStore) {
    private val _entries = MutableStateFlow(load())
    val entries: StateFlow<List<String>> = _entries.asStateFlow()

    /** Puts [query] first (once); the oldest drop out beyond [MAX_ENTRIES]. */
    fun add(query: String) {
        val text = query.trim()
        if (text.isEmpty()) return
        save((listOf(text) + _entries.value.filter { it != text }).take(MAX_ENTRIES))
    }

    fun remove(query: String) = save(_entries.value - query)

    fun clear() = save(emptyList())

    /** Brings back [entries] (an Undo of [clear]) after any searched since; the oldest drop out beyond [MAX_ENTRIES]. */
    fun restore(entries: List<String>) {
        val current = _entries.value
        save((current + entries.filter { it !in current }).take(MAX_ENTRIES))
    }

    private fun save(entries: List<String>) {
        _entries.value = entries
        preferences.edit { putString(KEY, Json.encodeToString(listSerializer, entries)) }
    }

    private fun load(): List<String> = try {
        Json.decodeFromString(listSerializer, preferences.getString(KEY, null) ?: "[]")
    } catch (_: SerializationException) {
        emptyList()
    } catch (_: IllegalArgumentException) {
        emptyList()
    }

    companion object {
        const val MAX_ENTRIES = 20
        private const val KEY = "search_history"
        private val listSerializer = ListSerializer(String.serializer())
    }
}
