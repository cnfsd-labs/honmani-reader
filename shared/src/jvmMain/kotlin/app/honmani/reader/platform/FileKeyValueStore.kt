package app.honmani.reader.platform

import java.io.File
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Thread-safe [KeyValueStore] persisted as an atomically replaced JSON file.
 *
 * Each entry carries an explicit type tag so `Int`, `Long`, `Float`, `Boolean`, `String` and
 * `Set<String>` values round-trip with their exact Kotlin types.
 */
class FileKeyValueStore(
    file: Path,
) : KeyValueStore {
    constructor(file: File) : this(file.toPath())

    private val file: Path = file.toAbsolutePath()
    private val lock = ReentrantReadWriteLock()
    private val entries = LinkedHashMap<String, StoredValue>()
    private val listeners = CopyOnWriteArrayList<(String?) -> Unit>()

    init {
        loadFromDisk()
    }

    override fun getString(key: String, defValue: String?): String? = lock.read {
        val entry = entries[key] ?: return defValue
        (entry as? StoredValue.StringValue)?.value
            ?: throw ClassCastException("Key '$key' is not a String")
    }

    override fun getInt(key: String, defValue: Int): Int = lock.read {
        val entry = entries[key] ?: return defValue
        (entry as? StoredValue.IntValue)?.value
            ?: throw ClassCastException("Key '$key' is not an Int")
    }

    override fun getLong(key: String, defValue: Long): Long = lock.read {
        val entry = entries[key] ?: return defValue
        (entry as? StoredValue.LongValue)?.value
            ?: throw ClassCastException("Key '$key' is not a Long")
    }

    override fun getFloat(key: String, defValue: Float): Float = lock.read {
        val entry = entries[key] ?: return defValue
        (entry as? StoredValue.FloatValue)?.value
            ?: throw ClassCastException("Key '$key' is not a Float")
    }

    override fun getBoolean(key: String, defValue: Boolean): Boolean = lock.read {
        val entry = entries[key] ?: return defValue
        (entry as? StoredValue.BooleanValue)?.value
            ?: throw ClassCastException("Key '$key' is not a Boolean")
    }

    override fun getStringSet(key: String, defValue: Set<String>?): Set<String>? = lock.read {
        val entry = entries[key] ?: return defValue
        (entry as? StoredValue.StringSetValue)?.value?.toSet()
            ?: throw ClassCastException("Key '$key' is not a Set<String>")
    }

    override fun contains(key: String): Boolean = lock.read { key in entries }

    override fun all(): Map<String, Any?> = lock.read {
        entries.mapValues { (_, entry) -> entry.toValue() }
    }

    override fun edit(block: KeyValueEditor.() -> Unit) {
        val notifications = lock.write {
            val next = LinkedHashMap(entries)
            var cleared = false
            val touched = LinkedHashSet<String>()
            val editor = object : KeyValueEditor {
                override fun putString(key: String, value: String?) {
                    touched += key
                    if (value == null) next.remove(key) else next[key] = StoredValue.StringValue(value)
                }

                override fun putInt(key: String, value: Int) {
                    touched += key
                    next[key] = StoredValue.IntValue(value)
                }

                override fun putLong(key: String, value: Long) {
                    touched += key
                    next[key] = StoredValue.LongValue(value)
                }

                override fun putFloat(key: String, value: Float) {
                    touched += key
                    next[key] = StoredValue.FloatValue(value)
                }

                override fun putBoolean(key: String, value: Boolean) {
                    touched += key
                    next[key] = StoredValue.BooleanValue(value)
                }

                override fun putStringSet(key: String, value: Set<String>?) {
                    touched += key
                    if (value == null) {
                        next.remove(key)
                    } else {
                        next[key] = StoredValue.StringSetValue(value.toSet())
                    }
                }

                override fun remove(key: String) {
                    touched += key
                    next.remove(key)
                }

                override fun clear() {
                    cleared = true
                    next.clear()
                    touched.clear()
                }
            }

            editor.block()

            val changedKeys = buildList<String?> {
                if (cleared) {
                    if (entries.isNotEmpty() || next.isNotEmpty()) {
                        add(null)
                        addAll(next.keys)
                    }
                } else {
                    for (key in touched) {
                        if (entries[key] != next[key]) {
                            add(key)
                        }
                    }
                }
            }

            if (changedKeys.isEmpty()) {
                return
            }

            writeAtomically(next)
            entries.clear()
            entries.putAll(next)
            changedKeys
        }

        for (key in notifications) {
            for (listener in listeners) {
                listener(key)
            }
        }
    }

    override fun registerListener(listener: (key: String?) -> Unit): () -> Unit {
        listeners.add(listener)
        return { listeners.remove(listener) }
    }

    private fun loadFromDisk() {
        if (!Files.exists(file)) return
        try {
            val content = Files.readString(file, StandardCharsets.UTF_8)
            if (content.isBlank()) return
            val decoded = json.decodeFromString(mapSerializer, content)
            entries.putAll(decoded)
        } catch (e: SerializationException) {
            HonmaniLog.w(TAG, "Ignoring corrupt preferences file $file", e)
        } catch (e: IllegalArgumentException) {
            HonmaniLog.w(TAG, "Ignoring malformed preferences file $file", e)
        } catch (e: IOException) {
            HonmaniLog.w(TAG, "Reading preferences file $file failed", e)
        }
    }

    private fun writeAtomically(snapshot: Map<String, StoredValue>) {
        val parent = file.parent
            ?: throw IOException("Preferences file has no parent directory: $file")
        Files.createDirectories(parent)
        val encoded = json.encodeToString(mapSerializer, snapshot)
        val temp = Files.createTempFile(parent, file.fileName.toString(), ".tmp")
        try {
            Files.writeString(temp, encoded, StandardCharsets.UTF_8)
            try {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } catch (t: Throwable) {
            try {
                Files.deleteIfExists(temp)
            } catch (_: IOException) {
                // Best-effort cleanup of temp file.
            }
            throw t
        }
    }

    @Serializable
    private sealed class StoredValue {
        abstract fun toValue(): Any

        @Serializable
        @SerialName("string")
        data class StringValue(val value: String) : StoredValue() {
            override fun toValue(): Any = value
        }

        @Serializable
        @SerialName("int")
        data class IntValue(val value: Int) : StoredValue() {
            override fun toValue(): Any = value
        }

        @Serializable
        @SerialName("long")
        data class LongValue(val value: Long) : StoredValue() {
            override fun toValue(): Any = value
        }

        @Serializable
        @SerialName("float")
        data class FloatValue(val value: Float) : StoredValue() {
            override fun toValue(): Any = value
        }

        @Serializable
        @SerialName("boolean")
        data class BooleanValue(val value: Boolean) : StoredValue() {
            override fun toValue(): Any = value
        }

        @Serializable
        @SerialName("stringSet")
        data class StringSetValue(val value: Set<String>) : StoredValue() {
            override fun toValue(): Any = value.toSet()
        }
    }

    private companion object {
        const val TAG = "Honmani.prefs"
        val json = Json {
            prettyPrint = true
            ignoreUnknownKeys = true
            allowSpecialFloatingPointValues = true
        }
        val mapSerializer = MapSerializer(String.serializer(), StoredValue.serializer())
    }
}
