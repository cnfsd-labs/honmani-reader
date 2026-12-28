package app.honmani.reader.anki

import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.dictionary.DownloadException
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WordRecordingsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    private val home get() = "http://127.0.0.1:${server.address.port}"
    private val asked = ArrayList<String>()
    private var answer: (String) -> ByteArray? = { null }
    private var address: String? = null
    private var time = 1_000L

    private val archive = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("sounds/(ta)beru_06_a.aac"))
            zip.write(byteArrayOf(-1, -15, 1, 2))
        }
    }.toByteArray()

    @Before
    fun serve() {
        server.createContext("/") { exchange ->
            val path = exchange.requestURI.toString()
            val bytes = if (path == "/pack.zip") archive else answer(URLDecoder.decode(path, "UTF-8").also { asked += it })
            exchange.sendResponseHeaders(if (bytes == null) 404 else 200, bytes?.size?.toLong() ?: -1)
            bytes?.let { exchange.responseBody.write(it) }
            exchange.close()
        }
        server.start()
    }

    @After
    fun stop() = server.stop(0)

    private fun recordings(sha256: String = sha256(archive)) = WordRecordings(
        dir = File(folder.root, "pack"),
        cacheDir = File(folder.root, "cache"),
        downloader = DictionaryDownloader(allowHttp = true),
        list = { "# a line about the list\n食べる\tたべる\t(ta)beru_06_a\n一生\tいっしょう\tgone_06_a\n" },
        address = { address },
        pack = WordRecordings.Pack("$home/pack.zip", archive.size.toLong(), sha256, "sounds", "aac"),
        now = { time },
    )

    private fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test
    fun theArchiveIsUsedOnceDownloaded_andIsStillThereNextTime() = runBlocking {
        val first = recordings()
        assertNull(first.find("食べる", "たべる", online = true))
        first.download {}
        assertTrue(first.isInstalled.value)
        val again = recordings()
        assertTrue(again.isInstalled.value)
        assertEquals("(ta)beru_06_a.aac", again.find("食べる", "たべる", online = false)!!.name)
        assertEquals("however the reading is written", "(ta)beru_06_a.aac", again.find("食べる", "タベル", online = false)!!.name)
        assertNull("another reading is another word", again.find("食べる", "くえる", online = false))
        assertNull("listed but not in the archive", again.find("一生", "いっしょう", online = false))
        again.delete()
        assertFalse(again.isInstalled.value)
        assertNull(again.find("食べる", "たべる", online = false))
    }

    @Test
    fun anArchiveThatIsNotTheExpectedOne_isNotKept() {
        val recordings = recordings(sha256 = "0")
        assertThrows(DownloadException::class.java) { runBlocking { recordings.download {} } }
        assertFalse(recordings.isInstalled.value)
        assertFalse(File(folder.root, "pack/recordings.zip").exists())
    }

    @Test
    fun theReadersAddress_isAskedOnceForAWord_andNeverWithoutLeave() = runBlocking {
        address = "$home/say?t={term}&r={reading}"
        answer = { if ("空" in it) "ID3 sound".toByteArray() else null }
        val recordings = recordings()
        assertNull(recordings.find("空", "そら", online = false))
        assertEquals("mp3", recordings.find("空", "そら", online = true)!!.extension)
        assertEquals("kept", "mp3", recordings.find("空", "そら", online = false)!!.extension)
        assertNull(recordings.find("海", "うみ", online = true))
        assertNull(recordings.find("海", "うみ", online = true))
        assertEquals(listOf("/say?t=空&r=そら", "/say?t=海&r=うみ"), asked)
    }

    @Test
    fun aListAndAPageThatIsNoSound_areToldApart() = runBlocking {
        address = "$home/list?{term}"
        answer = {
            when {
                "list" in it && "空" in it -> """{"type":"audioSourceList","audioSources":[{"name":"One","url":"$home/one"}]}""".toByteArray()
                "one" in it -> byteArrayOf(-1, -5, 0, 0)
                "list" in it && "海" in it -> """{"type":"audioSourceList","audioSources":[]}""".toByteArray()
                else -> "<html>nothing".toByteArray()
            }
        }
        val recordings = recordings()
        assertEquals("mp3", recordings.find("空", "そら", online = true)!!.extension)
        assertNull(recordings.find("海", "うみ", online = true))
        assertNull(recordings.find("山", "やま", online = true))
        assertFalse(recordings.tryAddress(address!!))
    }

    @Test
    fun anAddressThatCannotBeReached_isLeftAloneForAMinute() = runBlocking {
        val recordings = recordings()
        address = "$home/{term}"
        server.stop(0)
        assertNull(recordings.find("空", "そら", online = true))
        address = "http://127.0.0.1:1/{term}"
        assertNull(recordings.find("空", "そら", online = true))
        time += 61_000
        assertNull(recordings.find("空", "そら", online = true))
    }

    @Test
    fun anAddressNeedsAPlaceForTheWord() {
        assertTrue(WordRecordings.isAddress("http://localhost:5050/?term={term}&reading={reading}"))
        assertTrue(WordRecordings.isAddress("https://example.org/{reading}.mp3"))
        for (wrong in listOf("https://example.org/", "example.org/{term}", "file:///{term}", "https://exa mple.org/{term}")) {
            assertFalse(wrong, WordRecordings.isAddress(wrong))
        }
    }

    /** The list that comes with the app names the recordings of the real archive (where it is on this computer). */
    @Test
    fun everyListedWord_hasItsRecording() {
        val list = File("assets/${WordRecordings.LIST}").readLines().filter { !it.startsWith("#") }.map { it.split('\t') }
        assertTrue(list.size > 8_000 && list.all { it.size == 3 })
        assertEquals("no word twice", list.size, list.distinctBy { it[0] to it[1] }.size)
        val real = File(System.getProperty("user.home"), ".cache/honmani-ka/aac.zip")
        assumeTrue(real.isFile)
        ZipFile(real).use { zip -> assertEquals(emptyList<String>(), list.map { it[2] }.filter { zip.getEntry("audio-aac/$it.aac") == null }) }
    }
}
