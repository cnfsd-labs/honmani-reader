package app.honmani.reader.data.manga

import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MangaCoverFinderTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store by lazy { MangaLibraryStore(folder.root) }
    private val asked = mutableListOf<String>()
    private var enabled = true
    private var known = mapOf<String, String>()
    private var trouble: IOException? = null

    private val finder by lazy {
        MangaCoverFinder(
            scope = CoroutineScope(Job()),
            enabled = { enabled },
            store = store,
            source = object : MangaCoverSource {
                override suspend fun find(title: String): String? {
                    asked += title
                    trouble?.let {
                        trouble = null
                        throw it
                    }
                    return known[title]
                }

                override suspend fun download(url: String) = url.toByteArray()
            },
            write = { id, bytes -> File(folder.root, "$id${MangaLibraryStore.ONLINE_COVER}1.jpg").apply { writeBytes(bytes) }.path },
            deleteAll = { folder.root.listFiles { file -> MangaLibraryStore.isOnlineCover(file.name) }?.forEach { it.delete() } },
        )
    }

    private fun add(title: String) {
        store.registerStandaloneImport(title, "Chapter 1", folder.newFile())
    }

    private fun cover(title: String) = store.seriesById(MangaSeriesId.of(title))!!.coverThumbPath

    @Test
    fun eachMangaIsAskedForOnce_andSwitchingOffTakesTheCoversAway() = runBlocking {
        known = mapOf("A" to "a")
        add("A")
        add("B")
        finder.wake().join()
        finder.wake().join()
        assertEquals(listOf("A", "B"), asked.sorted())
        assertEquals("a", File(cover("A")!!).readText())
        assertNull(cover("B"))

        val file = File(cover("A")!!)
        enabled = false
        finder.clear().join()
        assertNull(cover("A"))
        assertTrue(!file.exists())
    }

    @Test
    fun switchedOff_nothingIsSent() = runBlocking {
        add("A")
        enabled = false
        finder.wake().join()
        assertTrue(asked.isEmpty())
    }

    @Test
    fun aBusyServerIsAskedAgainLater_andWithoutAConnectionNothingCountsAsAsked() = runBlocking {
        known = mapOf("A" to "a")
        add("A")
        trouble = IOException("offline")
        finder.wake().join()
        assertNull(cover("A"))
        trouble = CoverServerBusyException(1)
        finder.wake().join()
        assertEquals(listOf("A", "A", "A"), asked)
        assertEquals("a", File(cover("A")!!).readText())
    }
}
