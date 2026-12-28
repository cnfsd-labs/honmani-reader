package app.honmani.reader.sharedui.manga

import app.honmani.reader.data.manga.FollowedSeries
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaPositions
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.MangaServerNotes
import app.honmani.reader.data.opds.CredentialCipher
import app.honmani.reader.data.opds.OpdsCatalogDao
import app.honmani.reader.data.opds.OpdsCatalogEntity
import app.honmani.reader.data.opds.OpdsClient
import app.honmani.reader.data.opds.OpdsRepository
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.URLEncoder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Against stand-ins for Komga and Kavita that answer as the real ones did (Komga 1.30, Kavita 0.9). */
class MangaServersTest {
    @get:Rule
    val temp = TemporaryFolder()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val http: HttpServer = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
    private val address get() = "http://127.0.0.1:${http.address.port}"

    /** Chapter number to its archive, of the one series there is. */
    private val chapters = sortedMapOf(1 to cbz(), 2 to cbz())

    /** Chapter to page and "finished" at Komga. */
    private val komga = HashMap<Int, Pair<Int, Boolean>>()

    /** Place at Kavita, whatever the file. */
    private var kavita = 0
    private val sent = mutableListOf<String>()
    private var down = false

    private val data by lazy { temp.newFolder("data") }
    private val store by lazy { MangaLibraryStore(data) }
    private val dao = OneCatalog()
    private val client = OpdsClient(connectTimeoutMs = 2_000, readTimeoutMs = 5_000)
    private var keepsPlaces = true
    private val servers by lazy { newServers() }

    private fun newServers(): MangaServers {
        val plain = object : CredentialCipher {
            override fun encrypt(plain: String) = plain

            override fun decrypt(encrypted: String) = encrypted
        }
        return MangaServers(
            notes = MangaServerNotes(File(data, "manga-servers.json")),
            repository = OpdsRepository(dao, plain, client),
            client = client,
            positions = MangaPositions(client, "Honmani (test)") { "device-1" },
            store = store,
            dataDir = data,
            downloadsDir = File(data, "downloads"),
            scope = scope,
            keepsPlaces = { keepsPlaces },
        )
    }

    @Before
    fun setUp() {
        http.createContext("/") { exchange -> exchange.use { answer(it) } }
        http.start()
        dao.url = "$address/opds/v1.2/catalog"
    }

    @After
    fun tearDown() {
        http.stop(0)
        scope.cancel()
    }

    private fun answer(exchange: HttpExchange) {
        val path = exchange.requestURI.path
        val body = exchange.requestBody.readBytes().decodeToString()
        val chapter = Regex("/(?:books|chapter)/(\\d+)").find(path)?.groupValues?.get(1)?.toInt()
        when {
            down -> exchange.reply(500, "")
            path.startsWith("/opds") && exchange.requestHeaders.getFirst("Authorization") == null -> exchange.reply(401, "")
            path == "/opds/v1.2/series/A" -> exchange.reply(200, komgaSeries())
            path.startsWith("/opds/v1.2/books/") || path.endsWith(".cbz") -> exchange.reply(200, chapters.getValue(chapter!!))
            path.endsWith("/read-progress") -> {
                sent += exchange.requestMethod
                komga -= chapter!!
                exchange.reply(204, "")
            }
            path.endsWith("/progression") -> {
                sent += body
                val page = Regex("\"position\":(\\d+)").find(body)!!.groupValues[1].toInt()
                komga[chapter!!] = page to (page == PAGES)
                exchange.reply(204, "")
            }
            path.startsWith("/api/v1/books/") && chapter !in chapters -> exchange.reply(404, "")
            path.startsWith("/api/v1/books/") -> exchange.reply(
                200,
                komga[chapter]?.let { (page, done) -> """{"id":"$chapter","readProgress":{"page":$page,"completed":$done}}""" } ?: """{"id":"$chapter","readProgress":null}""",
            )
            path == "/api/opds/KEY/series/1" -> exchange.reply(200, kavitaSeries())
            path.startsWith("/api/koreader/KEY/syncs/progress/") ->
                exchange.reply(200, """{"document":"x","device":"Kavita","percentage":0,"progress":"$kavita","timestamp":1}""")
            path == "/api/koreader/KEY/syncs/progress" -> {
                sent += body
                kavita = Regex("\"progress\":\"(\\d+)\"").find(body)!!.groupValues[1].toInt()
                exchange.reply(200, "{}")
            }
            else -> exchange.reply(404, "")
        }
    }

    private fun HttpExchange.reply(status: Int, text: String) = reply(status, text.toByteArray())

    private fun HttpExchange.reply(status: Int, bytes: ByteArray) {
        sendResponseHeaders(status, if (bytes.isEmpty()) -1 else bytes.size.toLong())
        if (bytes.isNotEmpty()) responseBody.write(bytes)
    }

    private fun komgaSeries() = """<feed xmlns="http://www.w3.org/2005/Atom"><id>A</id><title>よつば</title>""" +
        chapters.keys.joinToString("") {
            """<entry><title>第${it}話</title><id>$it</id><link type="application/zip" rel="http://opds-spec.org/acquisition"
            href="$address/opds/v1.2/books/$it/file/${URLEncoder.encode("第${it}話.cbz", "UTF-8")}"/></entry>"""
        } + "</feed>"

    private fun kavitaSeries() = """<feed xmlns="http://www.w3.org/2005/Atom"><id>1</id><title>よつば - Storyline</title>""" +
        (listOf("Continue Reading from: ◔ よつば - Chapter 1 - 第1話" to 1) + chapters.keys.map { "⭘ よつば - Chapter $it - 第${it}話" to it }).joinToString("") { (title, n) ->
            """<entry><title>$title</title><id>1</id><link rel="http://opds-spec.org/acquisition/open-access" type="application/x-cbz"
            href="/api/opds/KEY/series/1/volume/1/chapter/$n/download/${URLEncoder.encode("第${n}話.cbz", "UTF-8")}"/></entry>"""
        } + "</feed>"

    private val seriesUrl get() = if ("KEY" in dao.url) "$address/api/opds/KEY/series/1" else "$address/opds/v1.2/series/A"

    private suspend fun server() = OpdsRepository(dao, object : CredentialCipher {
        override fun encrypt(plain: String) = plain

        override fun decrypt(encrypted: String) = encrypted
    }, client).server(1)!!

    private suspend fun entries() = servers.chaptersAt(server(), seriesUrl)

    private suspend fun download(number: Int) = entries().single { "第${number}話" in it.title }.let { servers.download(1, server(), it, "よつば") }

    @Test
    fun aChapterGoesOntoTheShelf_inItsSeries_andIsKnownThere() = runBlocking {
        val chapter = download(1)
        assertEquals("よつば", store.seriesById(chapter.seriesId)!!.title)
        assertEquals("第1話", chapter.title)
        assertEquals(PAGES, chapter.pageCount)
        assertTrue(File(chapter.fileHandle!!).isFile)
        val (first, second) = entries()
        assertEquals(chapter.canonicalChapterKey, servers.find(dao.url, first)!!.chapter)
        assertNull(servers.find(dao.url, second))
        assertEquals(emptyList<String>(), File(data, "downloads").list().orEmpty().toList())
    }

    @Test
    fun followingASeries_bringsOnlyWhatIsNew_andNothingTwice() = runBlocking {
        servers.follow(FollowedSeries(1, seriesUrl, "よつば"), server(), entries())
        assertEquals(0, servers.fetchNew())
        chapters[3] = cbz()
        assertEquals(1, servers.fetchNew())
        val chapter = store.state.value.chapters.single()
        assertEquals("第3話", chapter.title)

        // Deleted by the reader: it stays away, also after a restart.
        store.deleteFiles(chapter.seriesId, listOf(chapter.canonicalChapterKey))
        assertFalse(File(chapter.fileHandle!!).exists())
        assertEquals(0, newServers().fetchNew())
        assertEquals(emptyMap<String, Any>(), servers.onShelf.first())

        servers.unfollow(seriesUrl)
        chapters[4] = cbz()
        assertEquals(0, servers.fetchNew())
    }

    @Test
    fun aFileThatIsNoManga_isLeftOut_andTheOthersStillCome() = runBlocking {
        servers.follow(FollowedSeries(1, seriesUrl, "よつば"), server(), entries())
        chapters[3] = "not a zip".toByteArray()
        chapters[4] = cbz()
        assertEquals(1, servers.fetchNew())
        assertEquals(listOf("第4話"), store.state.value.chapters.map { it.title })
        assertEquals(0, servers.fetchNew())
    }

    @Test
    fun aServerThatDoesNotAnswer_isAskedAgain() = runBlocking {
        servers.follow(FollowedSeries(1, seriesUrl, "よつば"), server(), entries())
        chapters[3] = cbz()
        down = true
        assertEquals(0, servers.fetchNew())
        down = false
        assertEquals(1, servers.fetchNew())
    }

    @Test
    fun aRemovedServer_takesItsSeriesWithIt() = runBlocking {
        servers.follow(FollowedSeries(7, seriesUrl, "よつば"), server(), entries())
        assertEquals(0, servers.fetchNew())
        assertEquals(emptyList<FollowedSeries>(), servers.followed.first())
    }

    @Test
    fun thePageIsKeptOnKomga_bothWays() = runBlocking { pageIsKept { komga[1] = it to false } }

    @Test
    fun thePageIsKeptOnKavita_bothWays() = runBlocking {
        dao.url = "$address/api/opds/KEY"
        dao.user = null
        pageIsKept { kavita = it }
    }

    @Test
    fun aChapterTakenFromTwoServers_isToldToBoth() = runBlocking {
        download(1)
        dao.url = "$address/api/opds/KEY"
        dao.user = null
        val chapter = download(1)
        store.recordProgress(chapter.seriesId, chapter.canonicalChapterKey, 4, PAGES)
        servers.exchangePlaces()
        assertEquals(5 to false, komga[1])
        assertEquals(5, kavita)
    }

    private suspend fun pageIsKept(readThere: (Int) -> Unit) {
        val chapter = download(1)
        val (series, key) = chapter.seriesId to chapter.canonicalChapterKey
        assertNull(servers.pull(series, key))
        assertEquals("nothing read, nothing told", 0, sent.size)

        readThere(4)
        assertEquals("page four, counted from one", 3, servers.pull(series, key))
        assertEquals(MangaReadStatus.IN_PROGRESS, store.chapterOf(series, key)!!.status)
        assertNull("told once", servers.pull(series, key))

        // Back a page here: that is where the reader is now.
        store.recordProgress(series, key, 1, PAGES)
        servers.exchangePlaces()
        assertEquals(1, sent.size)
        assertEquals(1, store.chapterOf(series, key)!!.lastPage)

        store.recordProgress(series, key, PAGES - 1, PAGES, completed = true)
        servers.exchangePlaces()
        servers.exchangePlaces()
        assertEquals("a finished chapter is told once", 2, sent.size)
        if (komga.isNotEmpty()) assertEquals(PAGES to true, komga[1]) else assertEquals(PAGES + 1, kavita)
        assertFalse("device-1" !in sent.last())
    }

    @Test
    fun finishedOnTheServer_isFinishedHere_butOpensWhereItIsOpened() = runBlocking {
        val chapter = download(1)
        komga[1] = PAGES to true
        assertNull(servers.pull(chapter.seriesId, chapter.canonicalChapterKey))
        assertEquals(MangaReadStatus.COMPLETED, store.chapterOf(chapter.seriesId, chapter.canonicalChapterKey)!!.status)
    }

    @Test
    fun readOnceMoreOnTheServer_staysReadHere_andKeepsItsPlaceThere() = runBlocking {
        val chapter = download(1)
        komga[1] = PAGES to true
        servers.exchangePlaces()
        komga[1] = 4 to false
        servers.pull(chapter.seriesId, chapter.canonicalChapterKey)
        servers.exchangePlaces()
        assertEquals(4 to false, komga[1])
        assertEquals(MangaReadStatus.COMPLETED, store.chapterOf(chapter.seriesId, chapter.canonicalChapterKey)!!.status)
    }

    @Test
    fun markedAsUnread_isSoOnBothSides() = runBlocking {
        val chapter = download(1)
        val (series, key) = chapter.seriesId to chapter.canonicalChapterKey
        komga[1] = PAGES to true
        servers.exchangePlaces()
        store.markChapters(series, listOf(key), MangaReadStatus.UNREAD)
        servers.exchangePlaces()
        assertEquals(emptyMap<Int, Any>(), komga)
        servers.exchangePlaces()
        assertEquals(MangaReadStatus.UNREAD, store.chapterOf(series, key)!!.status)
    }

    @Test
    fun pagesReadWithoutAConnection_areToldLater_andSwitchedOffNothingIs() = runBlocking {
        val chapter = download(1)
        store.recordProgress(chapter.seriesId, chapter.canonicalChapterKey, 2, PAGES)
        keepsPlaces = false
        servers.exchangePlaces()
        assertEquals(0, sent.size)
        keepsPlaces = true
        down = true
        servers.exchangePlaces()
        assertEquals(0, sent.size)
        down = false
        newServers().exchangePlaces()
        assertEquals(3 to false, komga[1])
    }

    @Test
    fun theServersOwnAddress_isNotPartOfWhatIsNoted() {
        assertEquals("h:1/series/1/x.cbz", MangaServers.keyOf("http://h:1/api/opds/OLD", "http://h:1/api/opds/OLD/series/1/x.cbz"))
        assertEquals("h:1/series/1/x.cbz", MangaServers.keyOf("http://h:1/api/opds/NEW/", "http://h:1/api/opds/NEW/series/1/x.cbz"))
        assertEquals("h/books/7/x.cbz", MangaServers.keyOf("https://H/opds/v1.2/catalog", "https://H/opds/v1.2/books/7/x.cbz"))
    }

    @Test
    fun seriesAreToldFromMixedLists() {
        assertEquals("よつば", MangaServers.seriesOfFeed("http://h/opds/v1.2/series/0S", "よつば"))
        assertEquals("よつば", MangaServers.seriesOfFeed("http://h/api/opds/K/series/1", "よつば - Storyline"))
        assertNull(MangaServers.seriesOfFeed("http://h/opds/v1.2/series/latest", "Latest series"))
        assertNull(MangaServers.seriesOfFeed("http://h/opds/v1.2/books/latest", "Latest books"))
        assertEquals("よつば", MangaServers.seriesInTitle("よつば - 第1話", "第1話"))
        assertEquals("よつば", MangaServers.seriesInTitle("◔ よつば - Chapter 1 - 第1話", "第1話"))
        assertNull(MangaServers.seriesInTitle("第1話", "第1話"))
    }

    @Test
    fun aPlaceThatOnlyOneSideChanged_counts_elseTheOneFurtherOn() {
        assertEquals(2, MangaPositions.merged(here = 2, there = 9, last = 9))
        assertEquals(3, MangaPositions.merged(here = 9, there = 3, last = 9))
        assertEquals(7, MangaPositions.merged(here = 5, there = 7, last = 2))
        assertEquals("marked as unread there", 0, MangaPositions.merged(here = 5, there = 0, last = 5))
        assertEquals("the server knows nothing yet", 5, MangaPositions.merged(here = 5, there = 0, last = 0))
    }

    private class OneCatalog : OpdsCatalogDao {
        var url = ""
        var user: String? = "me"
        private val row get() = OpdsCatalogEntity(id = 1, title = "Home", url = url, username = user, passwordCipher = user?.let { "secret" }, addedAt = 0)

        override fun observeAll(): Flow<List<OpdsCatalogEntity>> = flowOf(listOf(row))

        override suspend fun find(id: Long) = row.takeIf { id == 1L }

        override suspend fun insert(catalog: OpdsCatalogEntity) = error("Not here")

        override suspend fun update(catalog: OpdsCatalogEntity) = error("Not here")

        override suspend fun delete(id: Long) = error("Not here")
    }

    private companion object {
        const val PAGES = 6

        fun cbz(): ByteArray = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use { zip ->
                for (page in 1..PAGES) {
                    zip.putNextEntry(ZipEntry("$page.jpg"))
                    zip.write(byteArrayOf(1, 2, page.toByte()))
                }
            }
        }.toByteArray()
    }
}
