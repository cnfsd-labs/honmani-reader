package app.honmani.reader.data.ocr

import app.honmani.reader.data.RangeHttpServer
import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.manga.MangaOcrModelSpec
import app.honmani.reader.data.manga.MangaOcrModelStore
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/** Download, cancel, go on, damaged file, delete: the same for the models of scanned books and of manga. */
@RunWith(Parameterized::class)
class ModelDownloadLifecycleTest(private val kind: String) {
    @get:Rule
    val temp = TemporaryFolder()

    private val first = ByteArray(200_000) { (it % 251).toByte() }
    private val second = ByteArray(400_000) { (it % 241).toByte() }

    /** What was asked for: the path and the `Range` header. */
    private val asked = CopyOnWriteArrayList<Pair<String, String?>>()

    @Volatile
    private var damaged = false

    /** Hangs up in the middle of the second file, as a lost connection does. */
    @Volatile
    private var hangUp = false

    private lateinit var server: RangeHttpServer
    private lateinit var models: Models

    private interface Models {
        val dir: File
        fun installed(): Boolean
        fun bytes(): Long
        suspend fun download(onProgress: (done: Long, total: Long) -> Unit = { _, _ -> })
        fun delete()
    }

    @Before
    fun setUp() {
        server = RangeHttpServer { path, range, out ->
            asked += path to range
            val whole = if (path == "/first.onnx") first else second
            val body = if (damaged) whole.copyOf().also { it[10] = 99 } else whole
            val from = range?.removePrefix("bytes=")?.substringBefore('-')?.toInt() ?: 0
            val head = if (from > 0) {
                "HTTP/1.1 206 Partial Content\r\nContent-Range: bytes $from-${body.size - 1}/${body.size}"
            } else {
                "HTTP/1.1 200 OK"
            }
            out.write("$head\r\nETag: \"1\"\r\nContent-Length: ${body.size - from}\r\nConnection: close\r\n\r\n".toByteArray())
            val until = if (hangUp && path == "/second.onnx") body.size / 2 else body.size
            out.write(body, from, until - from)
        }
        val downloader = DictionaryDownloader(allowHttp = true)
        models = if (kind == "manga") {
            val store = MangaOcrModelStore(
                temp.root, downloader,
                listOf(
                    MangaOcrModelSpec("first", "first.onnx", "${server.base}/first.onnx", first.size.toLong(), sha256(first)),
                    MangaOcrModelSpec("second", "second.onnx", "${server.base}/second.onnx", second.size.toLong(), sha256(second)),
                ),
            )
            object : Models {
                override val dir = store.modelsDir
                override fun installed() = store.isInstalled.value
                override fun bytes() = store.installedBytes()
                override suspend fun download(onProgress: (Long, Long) -> Unit) = store.downloadAll { onProgress(it.totalBytesDone, it.totalBytes) }
                override fun delete() = store.deleteAll()
            }
        } else {
            val store = OcrModelStore(
                temp.root, downloader,
                listOf(
                    OcrModelSpec("first", "first.onnx", "${server.base}/first.onnx", first.size.toLong(), sha256(first)),
                    OcrModelSpec("second", "second.onnx", "${server.base}/second.onnx", second.size.toLong(), sha256(second)),
                ),
            )
            object : Models {
                override val dir = store.modelsDir
                override fun installed() = store.isInstalled.value
                override fun bytes() = store.installedBytes()
                override suspend fun download(onProgress: (Long, Long) -> Unit) = store.downloadAll { onProgress(it.bytesDone, it.bytesTotal) }
                override fun delete() = store.deleteAll()
            }
        }
    }

    @After
    fun tearDown() = server.stop()

    @Test
    fun aDownloadInstallsEveryModel_andCountsUpToTheWhole() = runBlocking {
        val progress = ArrayList<Pair<Long, Long>>()
        models.download { done, total -> progress += done to total }

        assertInstalled()
        assertEquals(progress.map { it.first }.sorted(), progress.map { it.first })
        assertEquals(600_000L to 600_000L, progress.last())
        asked.clear()
        models.download()
        assertTrue("asked again for what is there: $asked", asked.isEmpty())
    }

    @Test
    fun aLostConnectionGoesOnWhereItStopped() = runBlocking<Unit> {
        hangUp = true
        assertFails { models.download() }
        assertFalse(models.installed())

        hangUp = false
        asked.clear()
        models.download()

        assertInstalled()
        val (path, range) = asked.single()
        assertEquals("/second.onnx", path)
        assertTrue("started over: $range", range != null && range != "bytes=0-")
    }

    @Test
    fun aCancelledDownloadLeavesNothingHalfInstalled_andCanBeStartedAgain() = runBlocking<Unit> {
        try {
            models.download { done, _ -> if (done > 250_000) throw CancellationException("cancelled") }
            fail("not cancelled")
        } catch (_: CancellationException) {
        }
        assertFalse(models.installed())
        assertFalse(File(models.dir, "second.onnx").exists())

        models.download()
        assertInstalled()
    }

    @Test
    fun aDamagedFileIsRefused_andFetchedWholeTheNextTime() = runBlocking<Unit> {
        damaged = true
        assertFails { models.download() }
        assertFalse(models.installed())
        assertFalse(File(models.dir, "first.onnx").exists())

        damaged = false
        asked.clear()
        models.download()
        assertInstalled()
        assertEquals("the damaged part was kept", null, asked.first().second)
    }

    @Test
    fun aModelDamagedOnTheDeviceIsReplaced() = runBlocking<Unit> {
        models.download()
        File(models.dir, "first.onnx").writeBytes(ByteArray(first.size))
        models.download()
        assertInstalled()
    }

    @Test
    fun theModelsOfAnEarlierVersionGoOnceTheNewOnesAreThere() = runBlocking<Unit> {
        models.dir.mkdirs()
        val old = File(models.dir, "old.onnx").apply { writeText("old") }
        hangUp = true
        assertFails { models.download() }
        assertTrue(old.exists())

        hangUp = false
        models.download()
        assertInstalled()
        assertFalse(old.exists())
    }

    @Test
    fun deletingFreesTheSpace_alsoOfAnInterruptedDownload() = runBlocking<Unit> {
        hangUp = true
        assertFails { models.download() }
        models.delete()

        assertFalse(models.installed())
        assertEquals(0L, models.bytes())
        assertEquals(emptyList<String>(), models.dir.list().orEmpty().toList())
    }

    @Test
    fun deletingWaitsForNoDownload_andTakesNothingAwayFromIt() = runBlocking<Unit> {
        models.download { done, _ -> if (done > 100_000) models.delete() }
        assertInstalled()
    }

    private fun assertInstalled() {
        assertTrue(models.installed())
        assertEquals(600_000L, models.bytes())
        assertArrayEquals(first, File(models.dir, "first.onnx").readBytes())
        assertArrayEquals(second, File(models.dir, "second.onnx").readBytes())
        assertEquals(setOf("first.onnx", "second.onnx"), models.dir.list().orEmpty().toSet())
    }

    private suspend fun assertFails(action: suspend () -> Unit) {
        try {
            action()
        } catch (_: IOException) {
            return
        }
        fail("expected an IOException")
    }

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun kinds() = listOf("scanned books", "manga")
    }
}
