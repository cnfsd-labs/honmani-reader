package app.honmani.reader.platform

import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileKeyValueStoreTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun roundTripsExactTypesAcrossReload() {
        val path = tempFolder.newFolder("prefs").toPath().resolve("settings.json")
        val store = FileKeyValueStore(path)

        assertFalse(store.contains("str"))
        assertNull(store.getString("str", null))
        assertEquals("fallback", store.getString("str", "fallback"))
        assertEquals(7, store.getInt("int", 7))
        assertEquals(9L, store.getLong("long", 9L))
        assertEquals(2.5f, store.getFloat("float", 2.5f), 0f)
        assertTrue(store.getBoolean("bool", true))
        assertEquals(setOf("a"), store.getStringSet("set", setOf("a")))

        store.edit {
            putString("str", "日本語")
            putInt("int", 1)
            putLong("long", 1L)
            putFloat("float", 1f)
            putBoolean("bool", true)
            putStringSet("set", setOf("one", "two"))
        }

        val reloaded = FileKeyValueStore(path)
        assertEquals("日本語", reloaded.getString("str", null))
        assertEquals(1, reloaded.getInt("int", 0))
        assertEquals(1L, reloaded.getLong("long", 0L))
        assertEquals(1f, reloaded.getFloat("float", 0f), 0f)
        assertTrue(reloaded.getBoolean("bool", false))
        assertEquals(setOf("one", "two"), reloaded.getStringSet("set", null))

        val all = reloaded.all()
        assertEquals(String::class.java, all["str"]?.javaClass)
        assertEquals(Int::class.javaObjectType, all["int"]?.javaClass)
        assertEquals(Long::class.javaObjectType, all["long"]?.javaClass)
        assertEquals(Float::class.javaObjectType, all["float"]?.javaClass)
        assertEquals(Boolean::class.javaObjectType, all["bool"]?.javaClass)
        assertEquals(setOf("one", "two"), all["set"])
    }

    @Test(expected = ClassCastException::class)
    fun readingIntAsLongThrowsClassCastException() {
        val path = tempFolder.newFolder("cast").toPath().resolve("settings.json")
        val store = FileKeyValueStore(path)
        store.edit { putInt("n", 42) }
        store.getLong("n", 0L)
    }

    @Test
    fun nullRemoveAndClearPersistAndLeaveNoTempFiles() {
        val dir = tempFolder.newFolder("ops").toPath()
        val path = dir.resolve("settings.json")
        val store = FileKeyValueStore(path)

        store.edit {
            putString("a", "alpha")
            putString("b", "beta")
            putStringSet("s", setOf("x"))
        }
        store.edit {
            putString("a", null)
            putStringSet("s", null)
            remove("b")
        }
        assertFalse(store.contains("a"))
        assertFalse(store.contains("b"))
        assertFalse(store.contains("s"))
        assertTrue(FileKeyValueStore(path).all().isEmpty())

        store.edit {
            putInt("x", 1)
            putInt("y", 2)
        }
        store.edit {
            clear()
            putInt("z", 3)
        }
        val reloaded = FileKeyValueStore(path)
        assertEquals(mapOf("z" to 3), reloaded.all())

        val leftoverTemps = Files.list(dir).use { stream ->
            stream.filter { it.fileName.toString().endsWith(".tmp") }.count()
        }
        assertEquals(0L, leftoverTemps)
    }

    @Test
    fun listenersReceiveChangesAndCanReadStoreWithoutDeadlock() {
        val path = tempFolder.newFolder("listen").toPath().resolve("settings.json")
        val store = FileKeyValueStore(path)
        val seen = mutableListOf<Pair<String?, Any?>>()

        val unregister = store.registerListener { key ->
            seen += key to if (key != null) store.all()[key] else null
        }

        store.edit { putInt("count", 1) }
        // No-op edit should not fire listeners.
        store.edit { putInt("count", 1) }
        store.edit { remove("count") }
        store.edit { putString("k", "v") }
        store.edit { clear() }

        unregister()
        store.edit { putInt("after", 99) }

        assertEquals(
            listOf(
                "count" to 1,
                "count" to null,
                "k" to "v",
                null to null,
            ),
            seen,
        )
    }

    @Test
    fun corruptFileStartsEmptyAndRecoversOnNextWrite() {
        val path = tempFolder.newFolder("corrupt").toPath().resolve("settings.json")
        Files.writeString(path, "{not valid json")

        val store = FileKeyValueStore(path)
        assertTrue(store.all().isEmpty())

        store.edit { putString("ok", "yes") }
        assertEquals("yes", FileKeyValueStore(path).getString("ok", null))
    }

    @Test
    fun concurrentEditsRemainConsistent() {
        val path = tempFolder.newFolder("concurrent").toPath().resolve("settings.json")
        val store = FileKeyValueStore(path)
        val threads = 4
        val iterations = 25
        val pool = Executors.newFixedThreadPool(threads)
        val start = CountDownLatch(1)
        val done = CountDownLatch(threads)

        try {
            repeat(threads) { threadIndex ->
                pool.submit {
                    start.await()
                    try {
                        repeat(iterations) { i ->
                            store.edit { putInt("t$threadIndex-$i", i) }
                            store.getInt("t$threadIndex-$i", -1)
                        }
                    } finally {
                        done.countDown()
                    }
                }
            }
            start.countDown()
            assertTrue(done.await(30, TimeUnit.SECONDS))
        } finally {
            pool.shutdownNow()
        }

        val reloaded = FileKeyValueStore(path)
        assertEquals(threads * iterations, reloaded.all().size)
    }
}
