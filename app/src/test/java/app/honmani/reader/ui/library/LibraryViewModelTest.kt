package app.honmani.reader.ui.library

import app.honmani.reader.ui.OwnedViewModels
import app.honmani.reader.data.settings.ShelfStacks
import app.honmani.reader.data.opds.OpdsCheck
import androidx.lifecycle.SavedStateHandle
import app.honmani.reader.data.library.BookDao
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.BookSource
import app.honmani.reader.data.library.LibraryExporter
import app.honmani.reader.data.library.FakeDocumentTree
import app.honmani.reader.data.library.FakeFolderTarget
import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.data.library.SeenFiles
import app.honmani.reader.data.library.WatchedFolderScan
import app.honmani.reader.data.library.FakeDocumentTree.Companion.file
import app.honmani.reader.data.library.FakeDocumentTree.Companion.folder
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.library.RemovedBookEntity
import app.honmani.reader.data.library.TestBooks
import app.honmani.reader.ui.reader.LibraryMessage
import app.honmani.reader.ui.reader.TtuBook
import app.honmani.reader.ui.reader.TtuLibrary
import app.honmani.reader.ui.reader.TtuLibraryException
import app.honmani.reader.ui.reader.TtuPage
import app.honmani.reader.ui.reader.TtuProgress
import java.io.File
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlinx.serialization.json.longOrNull
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The library with a fake reader page that answers like `library-bridge.js`. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LibraryViewModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val dao = FakeBookDao()
    private val ttu = TtuLibrary(pageTimeoutMs = 2_000, importTimeoutMs = 2_000)
    private val page = FakeReaderPage(ttu)
    private val files = mutableMapOf<String, ByteArray>()
    private lateinit var importer: BookImporter
    private lateinit var viewModel: LibraryViewModel

    private val owned = OwnedViewModels()

    @Before
    fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        importer = BookImporter(dao, File(folder.root, "books"), File(folder.root, "covers"))
        viewModel = owned keep LibraryViewModel(
            dao = dao,
            importer = importer,
            ttu = ttu,
            openFile = { uri -> files[uri.substringAfterLast('/')]?.let { PickedFile(uri.substringAfterLast('/'), it.inputStream()) } },
            now = { 42L },
        )
        ttu.attach(page)
    }

    @After
    fun tearDown() {
        // Its last step may still be on its way back to Main from another thread, which must not meet the reset.
        owned.end()
        Dispatchers.resetMain()
    }

    private fun pick(name: String, bytes: ByteArray): String {
        files[name] = bytes
        return "content://files/$name"
    }

    /** Waits for [read] to return a value; the importer works on another thread. */
    private suspend fun <T : Any> eventually(read: suspend () -> T?): T = withTimeout(5_000) {
        var value = read()
        while (value == null) {
            delay(10)
            value = read()
        }
        value
    }

    /** The next notice; fails after a while instead of holding the build when none comes. */
    private suspend fun nextNotice(): LibraryNotice =
        withTimeout(5_000) { viewModel.notices.first { it !is LibraryNotice.BooksAdded } }

    private suspend fun nextAddedNotice(): LibraryNotice.BooksAdded =
        withTimeout(5_000) { viewModel.notices.first { it is LibraryNotice.BooksAdded } as LibraryNotice.BooksAdded }

    private suspend fun addAndWait(name: String, bytes: ByteArray): BookEntity {
        val before = dao.books.value.size
        viewModel.add(listOf(pick(name, bytes)))
        return eventually { dao.books.value.takeIf { it.size > before }?.last()?.takeIf { it.ttuId != null } }
    }

    @Test
    fun addingABook_handsItToTheReader() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())

        val ensure = page.commands.single { it.first == "ensure" }.second
        assertEquals("null", ensure["ttuId"].toString())
        assertEquals("/honmani-books/${book.fileName}", ensure["url"]!!.jsonPrimitive.content)
        assertEquals("吾輩は猫である.epub", ensure["fileName"]!!.jsonPrimitive.content)
        assertEquals(page.lastTtuId, book.ttuId)
        assertEquals("吾輩は猫である", book.ttuTitle)
    }

    @Test
    fun aSecondBookWithTheSameTitle_asksTheReaderToKeepTheFirst() = runBlocking {
        val first = addAndWait("a.epub", TestBooks.epub(author = "初版"))
        val second = addAndWait("b.epub", TestBooks.epub(author = "改訂版"))

        val ensure = page.commands.last { it.first == "ensure" }.second
        assertEquals(listOf(first.ttuId), ensure["keepIds"]!!.jsonArray.map { it.jsonPrimitive.longOrNull })
        assertEquals(" (${second.id})", ensure["titleSuffix"]!!.jsonPrimitive.content)
        // Both stay linked: neither re-imports over the other when opened.
        assertEquals(first.ttuId, dao.find(first.id)!!.ttuId)
    }

    @Test
    fun aBookTheReaderRejectsIsNotKept() = runBlocking {
        page.failImports = true
        viewModel.add(listOf(pick("neko.epub", TestBooks.epub())))

        assertEquals(LibraryNotice.ReaderFailed("吾輩は猫である"), nextNotice())
        assertTrue(dao.books.value.isEmpty())
        assertTrue(File(folder.root, "books").list()!!.isEmpty())
    }

    @Test
    fun aStoppedAdd_keepsNoHalfAddedBook() = runBlocking {
        page.holdNewImports = true
        val adder = BookAdder(dao, importer, ttu)
        val job = launch(Dispatchers.Main) { adder.add(TestBooks.epub().inputStream(), "neko.epub") }
        eventually { page.held.firstOrNull() }

        job.cancelAndJoin()

        assertTrue(dao.books.value.isEmpty())
        assertTrue(File(folder.root, "books").list()!!.isEmpty())
    }

    @Test
    fun aBookOpenedFromAnotherAppWhileOneIsOpening_opensAfterIt() = runBlocking {
        val first = addAndWait("a.epub", TestBooks.epub(author = "初版"))
        val answer = CompletableDeferred<Unit>()
        val asking = owned keep LibraryViewModel(
            dao = dao,
            importer = importer,
            ttu = ttu,
            openFile = { uri -> files[uri.substringAfterLast('/')]?.let { PickedFile(uri.substringAfterLast('/'), it.inputStream()) } },
            now = { 42L },
            // "Where to continue?" stays up for the first book until answered.
            syncPosition = { book, _, _ -> if (book.id == first.id) answer.await() },
        )
        asking.open(first.id)

        asking.addOpened(listOf(pick("b.epub", TestBooks.epub(author = "改訂版"))))
        val second = eventually { dao.books.value.getOrNull(1)?.takeIf { it.ttuId != null } }
        assertTrue(page.loads.isEmpty())
        answer.complete(Unit)

        eventually { page.loads.getOrNull(1) }
        assertEquals(listOf("/b?id=${first.ttuId}", "/b?id=${second.ttuId}"), page.loads)
    }

    @Test
    fun leavingRightAfterRemove_stillRemovesTheBook() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())
        page.holdRemoves = true
        val store = ViewModelStore()
        val leaving = ViewModelProvider(
            store,
            viewModelFactory { initializer { LibraryViewModel(dao = dao, importer = importer, ttu = ttu, openFile = { null }, now = { 42L }) } },
        )[LibraryViewModel::class.java]
        leaving.remove(book.id)
        eventually { page.held.firstOrNull() }

        store.clear()
        page.release()

        eventually { dao.books.value.takeIf { it.isEmpty() } }
        eventually { File(folder.root, "books").list()!!.takeIf { it.isEmpty() } }
        Unit
    }

    @Test
    fun aBackupIsRestoredForABookOnlyOnceTheReaderTookIt() = runBlocking {
        val restored = mutableListOf<BookEntity>()
        importer = BookImporter(dao, File(folder.root, "books"), File(folder.root, "covers"), restore = { book ->
            restored += book
            book
        })
        viewModel = owned keep LibraryViewModel(
            dao = dao,
            importer = importer,
            ttu = ttu,
            openFile = { uri -> files[uri.substringAfterLast('/')]?.let { PickedFile(uri.substringAfterLast('/'), it.inputStream()) } },
            now = { 42L },
        )
        page.failImports = true
        viewModel.add(listOf(pick("neko.epub", TestBooks.epub())))
        assertEquals(LibraryNotice.ReaderFailed("吾輩は猫である"), nextNotice())
        assertTrue("a book the reader rejected must not take what a backup kept", restored.isEmpty())

        page.failImports = false
        val book = addAndWait("neko2.epub", TestBooks.epub())
        val handed = eventually { restored.singleOrNull() }
        assertEquals("restored with the reader's link in place", book.ttuId, handed.ttuId)
    }

    @Test
    fun pickedBooksAreToldAboutOnce_withTheLastOneToShow() = runBlocking {
        viewModel.add(listOf(pick("neko.epub", TestBooks.epub()), pick("kokoro.epub", TestBooks.epub(title = "こころ"))))

        val added = nextAddedNotice()
        assertEquals(2, added.count)
        assertEquals("こころ", added.lastTitle)
        assertEquals(dao.books.value.single { it.title == "こころ" }.id, added.lastId)
    }

    @Test
    fun aPickedBookInTheLibraryAlready_isNotCountedAsAdded() = runBlocking {
        addAndWait("neko.epub", TestBooks.epub())
        nextAddedNotice()

        viewModel.add(listOf(pick("copy.epub", TestBooks.epub()), pick("kokoro.epub", TestBooks.epub(title = "こころ"))))

        val added = nextAddedNotice()
        assertEquals(1, added.count)
        assertEquals("こころ", added.lastTitle)
    }

    @Test
    fun showingABook_leavesAFilterAndASearchThatHideIt() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        dao.setFinished(neko.id, 5L)
        val kokoro = addAndWait("kokoro.epub", TestBooks.epub(title = "こころ"))
        viewModel.setFilter(ReadingStatus.FINISHED)
        viewModel.search("吾輩")
        viewModel.uiState.first { it.filter == ReadingStatus.FINISHED && it.query == "吾輩" }

        viewModel.showBook(kokoro.id)

        val state = viewModel.uiState.first { it.filter == null && it.query.isEmpty() }
        assertEquals(setOf(neko.id, kokoro.id), state.books!!.map { it.id }.toSet())
    }

    @Test
    fun showingABookThatIsShownAlready_changesNothing() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        viewModel.search("吾輩")
        viewModel.uiState.first { it.query == "吾輩" && it.books?.size == 1 }

        viewModel.showBook(neko.id)

        assertEquals("吾輩", viewModel.uiState.value.query)
    }

    @Test
    fun addingTheSameBookAgainSaysSo() = runBlocking {
        addAndWait("neko.epub", TestBooks.epub())
        viewModel.add(listOf(pick("copy.epub", TestBooks.epub())))

        assertEquals(LibraryNotice.AlreadyInLibrary("吾輩は猫である"), nextNotice())
        assertEquals(1, dao.books.value.size)
    }

    @Test
    fun unsupportedAndUnreadableFilesAreReported() = runBlocking {
        viewModel.add(listOf(pick("a.pdf", "%PDF".toByteArray()), "content://files/missing.epub"))

        assertEquals(LibraryNotice.Unsupported("a.pdf"), nextNotice())
        assertEquals(LibraryNotice.Unreadable("missing.epub"), nextNotice())
    }

    @Test
    fun openingABook_reusesTtusCopyAndLoadsTheReader() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())

        viewModel.open(book.id)
        eventually { page.loads.firstOrNull() }

        val ensure = page.commands.last { it.first == "ensure" }.second
        assertEquals(book.ttuId, ensure["ttuId"]!!.jsonPrimitive.longOrNull)
        assertEquals("/b?id=${book.ttuId}", page.loads.single())
        assertEquals(42L, eventually { dao.find(book.id)?.lastOpenedAt })
    }

    @Test
    fun openingAKnownBook_skipsEnsureRoundTripAndOpensDirectly() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())
        val ensuresBefore = page.commands.count { it.first == "ensure" }
        ttu.onMessage(
            LibraryMessage.Progress(
                books = emptyList(),
                known = listOf(TtuBook(book.ttuId!!, book.ttuTitle!!)),
            ),
        )

        viewModel.open(book.id)
        eventually { page.loads.firstOrNull() }

        assertEquals(ensuresBefore, page.commands.count { it.first == "ensure" })
        assertEquals("/b?id=${book.ttuId}", page.loads.single())
        assertEquals(42L, eventually { dao.find(book.id)?.lastOpenedAt })
    }

    /** The library while the reader's skill is still being worked out: it never comes here. */
    private fun libraryWaitingForSkill(sort: LibrarySort) = owned keep LibraryViewModel(
        dao = dao,
        importer = importer,
        ttu = ttu,
        openFile = { null },
        now = { 42L },
        sortName = flowOf(sort.name),
        skill = flow { awaitCancellation() },
    )

    @Test
    fun theShelfShowsBeforeTheSkillIsKnown_unlessItsOrderNeedsIt() = runBlocking {
        viewModel.add(listOf(pick("neko.epub", TestBooks.epub())))
        eventually { dao.books.value.singleOrNull() }

        val recent = libraryWaitingForSkill(LibrarySort.RECENT)
        assertEquals(1, withTimeout(5_000) { recent.uiState.first { it.books != null } }.books!!.size)
        // Books in another order first would jump once the skill is there.
        val bestFit = libraryWaitingForSkill(LibrarySort.BEST_FIT)
        assertNull(withTimeoutOrNull(500) { bestFit.uiState.first { it.books != null } })
    }

    @Test
    fun aSeriesIsOneStack_openedToItsVolumes_andSearchedAsSingleBooks() = runBlocking {
        for (volume in 1..3) viewModel.add(listOf(pick("v$volume.epub", TestBooks.epub(title = "狼と香辛料 $volume"))))
        viewModel.add(listOf(pick("neko.epub", TestBooks.epub(title = "吾輩は猫である"))))
        eventually { dao.books.value.takeIf { it.size == 4 } }
        val hide = MutableStateFlow(false)
        val apart = MutableStateFlow(emptySet<String>())
        val library = owned keep LibraryViewModel(
            dao = dao, importer = importer, ttu = ttu, openFile = { null }, now = { 42L }, hideFinished = hide,
            stacks = flowOf(ShelfStacks.FOLDERS_AND_SERIES), seriesApart = apart, saveSeriesApart = { apart.value = it },
        )
        suspend fun shown(ready: (LibraryUiState) -> Boolean) = withTimeout(5_000) { library.uiState.first { it.books != null && ready(it) } }
        val stack = shown { it.items.size == 2 }.items.filterIsInstance<ShelfItem.Stack>().single()
        library.openStack(stack.key)
        assertEquals(listOf("狼と香辛料 1", "狼と香辛料 2", "狼と香辛料 3"), shown { it.openStack != null }.books!!.map { it.title })
        library.search("香辛料")
        assertEquals(3, shown { it.query.isNotEmpty() }.items.filterIsInstance<ShelfItem.Single>().size)
        library.search("")
        library.openStack(null)
        // A finished volume leaves the shelf only with its whole series.
        hide.value = true
        dao.setFinished(stack.books.first().id, 5L)
        assertEquals(0, shown { state -> state.items.any { it is ShelfItem.Stack && it.finished == 1 } }.finishedLeftOut)
        for (book in stack.books) dao.setFinished(book.id, 5L)
        assertEquals(1, shown { it.finishedLeftOut == 3 }.items.size)
        hide.value = false
        library.takeApart(stack)
        assertEquals(1, shown { it.items.size == 4 }.seriesApart)
    }

    @Test
    fun finishedBooksCanStayOffTheShelf_butAFilterAndASearchStillFindThem() = runBlocking {
        viewModel.add(listOf(pick("neko.epub", TestBooks.epub())))
        val book = eventually { dao.books.value.singleOrNull() }
        val hide = MutableStateFlow(false)
        val library = owned keep LibraryViewModel(
            dao = dao, importer = importer, ttu = ttu, openFile = { null }, now = { 42L },
            hideFinished = hide, saveHideFinished = { hide.value = it },
        )
        suspend fun shown(ready: (LibraryUiState) -> Boolean) = withTimeout(5_000) { library.uiState.first { it.books != null && ready(it) } }
        library.setHideFinished(true)
        assertEquals(1, shown { it.hideFinished }.books!!.size)
        dao.setFinished(book.id, 5L)
        assertEquals(emptyList<LibraryBook>(), shown { it.finishedLeftOut == 1 }.books)
        library.setFilter(ReadingStatus.FINISHED)
        assertEquals(1, shown { it.filter == ReadingStatus.FINISHED }.books!!.size)
        library.setFilter(null)
        library.search(book.title)
        assertEquals(1, shown { it.query.isNotEmpty() && it.filter == null }.books!!.size)
        library.search("")
        library.setHideFinished(false)
        assertEquals(1, shown { !it.hideFinished && it.query.isEmpty() }.books!!.size)
    }

    /** A window that shows the reader itself, as on the desktop. */
    private class FakeStage(private val fail: Boolean = false) : ReaderStage {
        val calls = mutableListOf<String>()

        override fun show(book: BookEntity) {
            calls += "show ${book.title}"
        }

        override suspend fun open(ttuId: Long) {
            calls += "open $ttuId"
            if (fail) throw TtuLibraryException("no page")
        }

        override fun failed() {
            calls += "failed"
        }
    }

    private fun desktopLibrary() = owned keep LibraryViewModel(
        dao = dao,
        importer = importer,
        ttu = ttu,
        openFile = { uri -> files[uri.substringAfterLast('/')]?.let { PickedFile(uri.substringAfterLast('/'), it.inputStream()) } },
        now = { 42L },
        readerTakesNewBooks = false,
    )

    @Test
    fun onTheDesktop_theReaderGetsABookWhenItIsFirstOpened() = runBlocking {
        val library = desktopLibrary()
        val stage = FakeStage().also { library.stage = it }

        library.add(listOf(pick("neko.epub", TestBooks.epub())))
        val book = eventually { dao.books.value.singleOrNull() }
        assertTrue("nothing asked of the page", page.commands.isEmpty())

        library.open(book.id)

        eventually { dao.find(book.id)?.lastOpenedAt }
        assertEquals(listOf("show 吾輩は猫である", "open ${page.lastTtuId}"), stage.calls)
        assertEquals(page.lastTtuId, dao.find(book.id)!!.ttuId)
        assertTrue("the window opens the book, not the library", page.loads.isEmpty())
    }

    @Test
    fun aBookTheWindowCannotOpen_isToldAboutAndLeavesTheReader() = runBlocking {
        val library = desktopLibrary()
        val stage = FakeStage(fail = true).also { library.stage = it }
        library.add(listOf(pick("neko.epub", TestBooks.epub())))
        val book = eventually { dao.books.value.singleOrNull() }

        library.open(book.id)

        val notice = withTimeout(5_000) { library.notices.first { it is LibraryNotice.ReaderFailed } }
        assertEquals(LibraryNotice.ReaderFailed("吾輩は猫である", book.id), notice)
        assertEquals("failed", eventually { stage.calls.lastOrNull()?.takeIf { it == "failed" } })
        assertNull(dao.find(book.id)!!.lastOpenedAt)
    }

    @Test
    fun theSampleBookIsAddedAndOpened() = runBlocking {
        val withSample = owned keep LibraryViewModel(
            dao = dao,
            importer = importer,
            ttu = ttu,
            openFile = { null },
            now = { 42L },
            openSample = { sample -> PickedFile(sample.fileName, TestBooks.epub().inputStream()) },
        )

        withSample.addSample()

        val book = eventually { dao.books.value.singleOrNull()?.takeIf { it.lastOpenedAt != null } }
        assertEquals("/b?id=${book.ttuId}", page.loads.single())
    }

    @Test
    fun sharedTextBecomesATextBookAndOpens() = runBlocking {
        viewModel.addText("吾輩は猫である。\n名前はまだ無い。", null)

        val book = eventually { dao.books.value.singleOrNull()?.takeIf { it.lastOpenedAt != null } }
        assertEquals("吾輩は猫である。", book.title)
        assertEquals(app.honmani.reader.data.library.BookFormat.TXT, book.format)
        assertEquals("/b?id=${book.ttuId}", page.loads.single())
    }

    @Test
    fun emptyOrHugeSharedTextOnlyGetsAMessage() = runBlocking {
        viewModel.addText("  \n ", "Title")
        assertEquals(LibraryNotice.TextEmpty, nextNotice())
        viewModel.addText("あ".repeat(SharedText.MAX_BYTES), null)
        assertEquals(LibraryNotice.TextTooLarge, nextNotice())
        assertEquals(0, dao.books.value.size)
    }

    @Test
    fun aCopyOfTheBookFileIsSavedWhereTheReaderPicked() = runBlocking {
        val saved = HashMap<String, ByteArray>()
        viewModel = owned keep LibraryViewModel(
            dao = dao,
            importer = importer,
            ttu = ttu,
            openFile = { uri -> files[uri.substringAfterLast('/')]?.let { PickedFile(uri.substringAfterLast('/'), it.inputStream()) } },
            now = { 42L },
            writeDocument = { file, uri ->
                if (uri.toString().contains("readonly")) throw java.io.IOException("read-only")
                saved[uri.toString()] = file.readBytes()
            },
        )
        val bytes = TestBooks.epub()
        val book = addAndWait("neko.epub", bytes)

        viewModel.saveCopy(book.id, "content://downloads/neko.epub")
        assertEquals(LibraryNotice.CopySaved("吾輩は猫である"), nextNotice())
        assertTrue(bytes.contentEquals(saved.getValue("content://downloads/neko.epub")))

        viewModel.saveCopy(book.id, "content://readonly/neko.epub")
        assertEquals(LibraryNotice.CopyFailed("吾輩は猫である"), nextNotice())
        assertEquals("a_b.txt", LibraryViewModel.copyFileName("a/b", BookFormat.TXT))
    }

    private fun viewModelOn(
        tree: FakeDocumentTree,
        written: MutableMap<String, ByteArray> = HashMap(),
        onOpen: () -> Unit = {},
        watched: WatchedFolder? = null,
        servers: suspend () -> OpdsCheck? = { null },
        sync: suspend () -> Boolean = { true },
        stream: (String) -> java.io.InputStream? = { files[it]?.inputStream() },
        exporter: LibraryExporter = LibraryExporter(
            scope = CoroutineScope(Dispatchers.Default),
            books = { dao.books.value },
            bookFile = importer::bookFile,
            openTree = { tree },
            writeDocument = { file, uri -> written[uri.toString()] = file.readBytes() },
        ),
    ) = owned keep LibraryViewModel(
        dao = dao,
        checkServers = servers,
        sendProgress = sync,
        importer = importer,
        ttu = ttu,
        openFile = { uri ->
            onOpen()
            val path = android.net.Uri.parse(uri).path!!.removePrefix("/")
            stream(path)?.let { PickedFile(path.substringAfterLast('/'), it) }
        },
        now = { 42L },
        writeDocument = { file, uri ->
            if (uri.toString().endsWith("bad.epub")) throw java.io.IOException("full")
            written[uri.toString()] = file.readBytes()
        },
        openTree = { tree },
        watchedFolder = watched,
        exporter = exporter,
    )

    @Test
    fun importingAFolderAddsTheBooksInAllSubfolders() = runBlocking {
        val tree = FakeDocumentTree(
            mapOf(
                "root" to listOf(file("root/a.epub"), file("root/readme.pdf"), folder("root/s"), folder("root/empty")),
                "root/s" to listOf(file("root/s/b.epub"), file("root/s/copy-of-a.epub"), file("root/s/broken.epub"), folder("root/s/t")),
                "root/s/t" to listOf(file("root/s/t/c.epub")),
                "root/empty" to emptyList(),
            ),
        )
        files["root/a.epub"] = TestBooks.epub(title = "A")
        files["root/s/b.epub"] = TestBooks.epub(title = "B")
        files["root/s/copy-of-a.epub"] = TestBooks.epub(title = "A")
        files["root/s/broken.epub"] = "not a zip".toByteArray()
        files["root/s/t/c.epub"] = TestBooks.epub(title = "C")
        viewModel = viewModelOn(tree)

        viewModel.importFolder("content://tree/root")

        assertEquals(LibraryNotice.FolderImported(3, 1, 1, stopped = false, incomplete = false), nextNotice())
        assertEquals(listOf("A", "B", "C"), dao.books.value.map { it.title })
        assertTrue(dao.books.value.all { it.ttuId != null })
        assertNull(viewModel.uiState.value.batch)
    }

    private fun watchedFolder(permitted: Boolean = true): WatchedFolder {
        val context = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val preferences = context.getSharedPreferences("watched-vm-test", android.content.Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        return WatchedFolder(app.honmani.reader.platform.AndroidKeyValueStore(preferences), File(folder.root, "seen.tsv"), FakeFolderTarget()) { permitted }
            .also { it.choose("content://tree/root") }
    }

    @Test
    fun theWatchedFolderAddsNewBooksOnceAndStaysQuietWhenThereAreNone() = runBlocking {
        val tree = FakeDocumentTree(
            mapOf("root" to listOf(file("root/a.epub").copy(size = 1, modified = 1), file("root/readme.pdf"))),
        )
        files["root/a.epub"] = TestBooks.epub(title = "A")
        var opened = 0
        val watched = watchedFolder()
        viewModel = viewModelOn(tree, onOpen = { opened++ }, watched = watched)

        viewModel.scanWatchedFolder()

        assertEquals(LibraryNotice.WatchedFolderAdded(1, 0), withTimeout(5_000) { viewModel.notices.first() })
        assertEquals(listOf(BookSource.FOLDER), dao.books.value.map { it.source })
        assertTrue(dao.books.value.single().ttuId != null)
        assertEquals(WatchedFolder.State.Watching("root"), watched.state())

        // The next library open: nothing new, nothing opened, no notice.
        opened = 0
        delay(100)
        viewModel.scanWatchedFolder()
        delay(200)
        assertEquals(0, opened)
        assertEquals(1, dao.books.value.size)
        assertNull(withTimeoutOrNull(300) { withTimeout(5_000) { viewModel.notices.first() } })
    }

    @Test
    fun refreshingTellsWhatAllSourcesCameTo() = runBlocking {
        val tree = FakeDocumentTree(mapOf("root" to listOf(file("root/a.epub").copy(size = 1, modified = 1))))
        files["root/a.epub"] = TestBooks.epub(title = "A")
        viewModel = viewModelOn(tree, watched = watchedFolder(), servers = { OpdsCheck(added = 2, failed = true) }, sync = { false })
        assertTrue(viewModel.canRefresh.first { it })

        viewModel.refresh()

        assertEquals(
            LibraryNotice.Refreshed(added = 3, serverFailed = true, syncFailed = true),
            withTimeout(5_000) { viewModel.notices.first() },
        )
        withTimeout(5_000) { viewModel.refreshing.first { !it } }

        // Told also when there is nothing new.
        viewModel.refresh()
        assertEquals(2, (withTimeout(5_000) { viewModel.notices.first() } as LibraryNotice.Refreshed).added)
    }

    @Test
    fun aFileAddedLaterIsPickedUpOnTheNextScan() = runBlocking {
        val entries = mutableListOf(file("root/a.epub").copy(size = 1, modified = 1))
        val tree = FakeDocumentTree(mapOf("root" to entries))
        files["root/a.epub"] = TestBooks.epub(title = "A")
        files["root/b.epub"] = TestBooks.epub(title = "B")
        viewModel = viewModelOn(tree, watched = watchedFolder())
        viewModel.scanWatchedFolder()
        assertEquals(LibraryNotice.WatchedFolderAdded(1, 0), withTimeout(5_000) { viewModel.notices.first() })

        entries += file("root/b.epub").copy(size = 2, modified = 2)
        // The first scan's job may still be finishing, and a scan is skipped while one runs.
        eventually {
            viewModel.scanWatchedFolder()
            delay(50)
            dao.books.value.takeIf { it.size == 2 }
        }

        assertEquals(LibraryNotice.WatchedFolderAdded(1, 0), withTimeout(5_000) { viewModel.notices.first() })
        assertEquals(listOf("A", "B"), dao.books.value.map { it.title })
    }

    @Test
    fun aWatchedFileThatMetAFullStorageIsTriedAgain() = runBlocking {
        val entry = file("root/a.epub").copy(size = 1, modified = 1)
        val tree = FakeDocumentTree(mapOf("root" to listOf(entry)))
        val bytes = TestBooks.epub(title = "A")
        var opens = 0
        val watched = watchedFolder()
        // The scan's hashing reads the file, the import then finds the storage full.
        viewModel = viewModelOn(tree, watched = watched, stream = {
            if (opens++ == 0) bytes.inputStream()
            else object : java.io.InputStream() {
                override fun read(): Int = throw java.io.IOException("write failed: ENOSPC (No space left on device)")
            }
        })

        viewModel.scanWatchedFolder()

        assertEquals(LibraryNotice.WatchedFolderAdded(0, 1), nextNotice())
        assertTrue(dao.books.value.isEmpty())
        assertTrue("a file that met a full storage must be tried again", !watched.seen.isUnchanged(entry))
    }

    @Test
    fun aScanThatMetOnlyUnreadableFoldersStillKeepsWhatItMarked() = runBlocking {
        val huge = file("root/film.epub").copy(size = BookImporter.MAX_BOOK_BYTES + 1, modified = 1)
        val tree = FakeDocumentTree(mapOf("root" to listOf(huge, folder("root/locked"))))
        val watched = watchedFolder()
        viewModel = viewModelOn(tree, watched = watched)

        viewModel.scanWatchedFolder()
        eventually { watched.state().takeIf { it is WatchedFolder.State.Unavailable } }

        assertTrue(SeenFiles(File(folder.root, "seen.tsv")).isUnchanged(huge))
    }

    @Test
    fun aBookAddedByHandAndRemovedStaysAwayFromTheWatchedFolder() = runBlocking {
        val bytes = TestBooks.epub(title = "A")
        val book = addAndWait("a.epub", bytes)
        viewModel.remove(book.id)
        eventually { dao.books.value.takeIf { it.isEmpty() } }

        files["root/a.epub"] = bytes
        val tree = FakeDocumentTree(mapOf("root" to listOf(file("root/a.epub").copy(size = 1, modified = 1))))
        viewModel = viewModelOn(tree, watched = watchedFolder())
        viewModel.scanWatchedFolder()
        delay(300)
        assertTrue(dao.books.value.isEmpty())

        // Adding it again by hand still works.
        addAndWait("a.epub", bytes)
        assertEquals(listOf("A"), dao.books.value.map { it.title })
    }

    @Test
    fun aBookRemovedWhileTheScanHashesIsNotAddedAgain() = runBlocking {
        val bytes = TestBooks.epub(title = "A")
        files["root/a.epub"] = bytes
        val entry = file("root/a.epub").copy(size = 1, modified = 1)
        val tree = FakeDocumentTree(mapOf("root" to listOf(entry)))
        val hash = WatchedFolderScan.sha256(bytes.inputStream())
        val watched = watchedFolder()
        var opened = 0
        // The removal lands after the scan read the removed list, while it hashes the file.
        viewModel = viewModelOn(
            tree,
            onOpen = { if (opened++ == 0) runBlocking { dao.insertRemoved(RemovedBookEntity(BookSource.FOLDER, hash, 1L)) } },
            watched = watched,
        )
        viewModel.scanWatchedFolder()
        eventually { watched.seen.isUnchanged(entry).takeIf { it } }
        delay(100)

        assertTrue(dao.books.value.isEmpty())
        assertEquals(1, opened)
    }

    @Test
    fun aBookRemovedFromTheLibraryStaysAwayFromTheWatchedFolder() = runBlocking {
        val tree = FakeDocumentTree(mapOf("root" to listOf(file("root/a.epub").copy(size = 1, modified = 1))))
        val bytes = TestBooks.epub(title = "A")
        files["root/a.epub"] = bytes
        val watched = watchedFolder()
        viewModel = viewModelOn(tree, watched = watched)
        viewModel.scanWatchedFolder()
        withTimeout(5_000) { viewModel.notices.first() }
        val book = dao.books.value.single()

        viewModel.remove(book.id)
        eventually { dao.books.value.takeIf { it.isEmpty() } }
        assertEquals(listOf(RemovedBookEntity(BookSource.FOLDER, book.contentHash, 42L)), dao.removed.value)

        // The file changed (new modified time) but its content is the removed book's.
        val changed = FakeDocumentTree(mapOf("root" to listOf(file("root/a.epub").copy(size = 1, modified = 9))))
        viewModel = viewModelOn(changed, watched = watched)
        viewModel.scanWatchedFolder()
        delay(300)
        assertTrue(dao.books.value.isEmpty())
    }

    @Test
    fun aMissingPermissionOrFolderGivesTheUnavailableStateWithoutANotice() = runBlocking {
        val noPermission = watchedFolder(permitted = false)
        viewModel = viewModelOn(FakeDocumentTree(mapOf("root" to emptyList())), watched = noPermission)
        viewModel.scanWatchedFolder()
        delay(200)
        assertEquals(WatchedFolder.State.Unavailable("root"), noPermission.state())
        assertNull(withTimeoutOrNull(300) { withTimeout(5_000) { viewModel.notices.first() } })

        val gone = watchedFolder()
        viewModel = viewModelOn(FakeDocumentTree(emptyMap()), watched = gone)
        viewModel.scanWatchedFolder()
        delay(200)
        assertEquals(WatchedFolder.State.Unavailable("root"), gone.state())
        assertTrue(dao.books.value.isEmpty())
    }

    @Test
    fun importingAFolderWithoutBooksSaysSo() = runBlocking {
        viewModel = viewModelOn(FakeDocumentTree(mapOf("root" to listOf(file("root/x.pdf")))))

        viewModel.importFolder("content://tree/root")

        assertEquals(LibraryNotice.NoBooksInFolder, nextNotice())
    }

    @Test
    fun cancellingAFolderImportKeepsWhatWasAdded() = runBlocking {
        val tree = FakeDocumentTree(mapOf("root" to (1..40).map { file("root/b$it.epub") }))
        for (i in 1..40) files["root/b$i.epub"] = TestBooks.epub(title = "Book $i")
        var opened = 0
        // The user taps Cancel while the third file is being opened.
        viewModel = viewModelOn(tree, onOpen = { if (++opened == 3) viewModel.cancelBatch() })

        viewModel.importFolder("content://tree/root")

        val notice = nextNotice() as LibraryNotice.FolderImported
        assertEquals(LibraryNotice.FolderImported(2, 0, 0, stopped = true, incomplete = false), notice)
        assertEquals(2, dao.books.value.size)
        assertNull(eventually { viewModel.uiState.value.takeIf { it.batch == null } }.batch)
    }

    @Test
    fun exportingTheLibraryReportsHowItWent() = runBlocking {
        val written = HashMap<String, ByteArray>()
        val tree = FakeDocumentTree(mapOf("root" to listOf(file("root/Neko.epub"))))
        viewModel = viewModelOn(tree, written)
        val first = TestBooks.epub(title = "Neko")
        val second = TestBooks.epub(title = "Neko", author = "someone else")
        val third = TestBooks.epub(title = "a/b")
        addAndWait("1.epub", first)
        addAndWait("2.epub", second)
        addAndWait("3.epub", third)

        viewModel.exportLibrary("content://tree/root")

        assertEquals(LibraryNotice.LibraryExported(3, 0, stopped = false), nextNotice())
        assertEquals(
            setOf("content://tree/root/Neko (2).epub", "content://tree/root/Neko (3).epub", "content://tree/root/a_b.epub"),
            written.keys,
        )
        assertTrue(first.contentEquals(written.getValue("content://tree/root/Neko (2).epub")))
    }

    @Test
    fun cancellingTheFolderImportLeavesAnExportFromSettingsRunning() = runBlocking {
        val tree = FakeDocumentTree(mapOf("root" to listOf(file("root/a.epub"), file("root/b.epub"))))
        files["root/a.epub"] = TestBooks.epub(title = "A")
        files["root/b.epub"] = TestBooks.epub(title = "B")
        addAndWait("neko.epub", TestBooks.epub(title = "Neko"))
        val importing = java.util.concurrent.CountDownLatch(1)
        val goOn = java.util.concurrent.CountDownLatch(1)
        val writing = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val written = HashMap<String, ByteArray>()
        val exporter = LibraryExporter(
            scope = CoroutineScope(Dispatchers.Default),
            books = { dao.books.value },
            bookFile = importer::bookFile,
            openTree = { FakeDocumentTree(mapOf("root" to emptyList())) },
            writeDocument = { file, uri ->
                writing.complete(Unit)
                release.await()
                written[uri.toString()] = file.readBytes()
            },
        )
        viewModel = viewModelOn(tree, onOpen = { importing.countDown(); goOn.await() }, exporter = exporter)

        viewModel.importFolder("content://tree/root")
        eventually { importing.takeIf { it.count == 0L } }
        // Settings starts an export meanwhile; the Library's bar still shows the import.
        assertTrue(exporter.start("content://tree/out"))
        withTimeout(5_000) { writing.await() }
        assertEquals(false, withTimeout(5_000) { viewModel.uiState.first { it.batch != null } }.batch?.exporting)

        viewModel.cancelBatch()
        goOn.countDown()

        assertTrue((nextNotice() as LibraryNotice.FolderImported).stopped)
        assertTrue(exporter.running)
        release.complete(Unit)
        assertEquals(
            LibraryExporter.Result.Exported(1, 0, stopped = false),
            withTimeout(5_000) { exporter.lastResult.first { it != null } },
        )
    }

    @Test
    fun anExportsResultIsShownOnceEvenIfTheLibraryThatStartedItIsGone() = runBlocking {
        val tree = FakeDocumentTree(mapOf("root" to emptyList()))
        addAndWait("neko.epub", TestBooks.epub(title = "Neko"))
        val release = CompletableDeferred<Unit>()
        val exporter = LibraryExporter(
            scope = CoroutineScope(Dispatchers.Default),
            books = { dao.books.value },
            bookFile = importer::bookFile,
            openTree = { tree },
            writeDocument = { _, _ -> release.await() },
        )
        val store = ViewModelStore()
        val leaving = ViewModelProvider(store, viewModelFactory { initializer { viewModelOn(tree, exporter = exporter) } })[LibraryViewModel::class.java]
        leaving.exportLibrary("content://tree/root")
        eventually { exporter.progress.value?.takeIf { it.total != null } }

        store.clear()
        release.complete(Unit)
        eventually { exporter.lastResult.value }

        viewModel = viewModelOn(tree, exporter = exporter)
        assertEquals(LibraryNotice.LibraryExported(1, 0, stopped = false), nextNotice())
        viewModel = viewModelOn(tree, exporter = exporter)
        assertNull(withTimeoutOrNull(300) { viewModel.notices.first() })
    }

    @Test
    fun exportingAnEmptyLibrarySaysSo() = runBlocking {
        viewModel = viewModelOn(FakeDocumentTree(mapOf("root" to emptyList())))

        viewModel.exportLibrary("content://tree/root")

        assertEquals(LibraryNotice.NothingToExport, nextNotice())
    }

    @Test
    fun progressFromTheReaderIsStored() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())

        ttu.onMessage(LibraryMessage.Progress(listOf(TtuProgress(book.ttuId!!, 0.25f))))

        assertEquals(0.25f, eventually { dao.find(book.id)?.progress?.takeIf { it > 0f } })
        assertEquals(0.25f, viewModel.uiState.map { it.books?.singleOrNull()?.progress }.first { it != null })
    }

    @Test
    fun resettingProgressClearsItInTheReaderAndTheLibrary() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())
        ttu.onMessage(LibraryMessage.Progress(listOf(TtuProgress(book.ttuId!!, 0.5f))))
        eventually { dao.find(book.id)?.progress?.takeIf { it > 0f } }

        viewModel.resetProgress(book.id)

        assertEquals(0f, eventually { dao.find(book.id)?.progress?.takeIf { it == 0f } })
        val reset = page.commands.single { it.first == "resetProgress" }.second
        assertEquals(book.ttuId, reset["ttuId"]!!.jsonPrimitive.long)
    }

    @Test
    fun filtersBySearchAndReadingStatus() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        val kokoro = addAndWait("kokoro.epub", TestBooks.epub(title = "こころ"))
        ttu.onMessage(LibraryMessage.Progress(listOf(TtuProgress(neko.ttuId!!, 0.5f))))
        eventually { dao.find(neko.id)?.progress?.takeIf { it > 0f } }

        viewModel.setFilter(ReadingStatus.READING)
        val state = viewModel.uiState.first { it.filter == ReadingStatus.READING && it.books?.size == 1 }
        assertEquals(neko.id, state.books!!.single().id)
        assertEquals(2, state.totalBooks)
        assertEquals(mapOf(ReadingStatus.READING to 1, ReadingStatus.NOT_STARTED to 1), state.counts)

        viewModel.setFilter(null)
        viewModel.search("ココロ")
        val found = viewModel.uiState.first { it.query == "ココロ" && it.books?.size == 1 }
        assertEquals(kokoro.id, found.books!!.single().id)
    }

    @Test
    fun theBookReadLastIsOfferedToContinue() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        val kokoro = addAndWait("kokoro.epub", TestBooks.epub(title = "こころ"))
        ttu.onMessage(LibraryMessage.Progress(listOf(TtuProgress(neko.ttuId!!, 0.5f))))
        eventually { dao.find(neko.id)?.progress?.takeIf { it > 0f } }
        dao.setLastOpened(kokoro.id, 1L)
        dao.setLastOpened(neko.id, 2L)

        val state = viewModel.uiState.first { it.continueBook != null }
        assertEquals(neko.id, state.continueBook!!.id)

        // A finished book isn't offered.
        viewModel.markFinished(neko.id)
        val finished = viewModel.uiState.first { state ->
            state.books?.any { it.status == ReadingStatus.FINISHED } == true
        }
        assertEquals(null, finished.continueBook)
        assertEquals(null, finished.lastBook)
    }

    @Test
    fun aBookOpenedButNotPagedYetIsOfferedToContinueToo() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        dao.setLastOpened(neko.id, 1L)

        assertEquals(neko.id, viewModel.uiState.first { it.continueBook != null }.continueBook!!.id)
    }

    @Test
    fun aSwipedAwayBubbleStaysAwayUntilABookIsOpenedAgain() = runBlocking {
        val dismissed = MutableStateFlow<String?>(null)
        val library = owned keep LibraryViewModel(
            dao = dao,
            importer = importer,
            ttu = ttu,
            openFile = { null },
            dismissedContinue = dismissed,
            saveDismissedContinue = { dismissed.value = it },
        )
        val neko = addAndWait("neko.epub", TestBooks.epub())
        ttu.onMessage(LibraryMessage.Progress(listOf(TtuProgress(neko.ttuId!!, 0.5f))))
        eventually { dao.find(neko.id)?.progress?.takeIf { it > 0f } }
        dao.setLastOpened(neko.id, 2L)
        library.uiState.first { it.continueBook != null }

        library.dismissContinue()
        val swiped = library.uiState.first { it.continueBook == null && it.books?.isNotEmpty() == true }
        // Review still offers the book.
        assertEquals(neko.id, swiped.lastBook?.id)

        dao.setLastOpened(neko.id, 3L)
        assertEquals(neko.id, library.uiState.first { it.continueBook != null }.continueBook!!.id)
    }

    @Test
    fun hiddenBooksOnlyShowOnTheHiddenShelf() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        val kokoro = addAndWait("kokoro.epub", TestBooks.epub(title = "こころ"))

        viewModel.setHidden(neko.id, true)
        val library = viewModel.uiState.first { it.hiddenCount == 1 && it.books?.size == 1 }
        assertEquals(kokoro.id, library.books!!.single().id)
        assertEquals(mapOf(ReadingStatus.NOT_STARTED to 1), library.counts)

        viewModel.showHidden(true)
        val hidden = viewModel.uiState.first { it.showHidden && it.books?.size == 1 }
        assertEquals(neko.id, hidden.books!!.single().id)

        // Unhiding the last hidden book goes back to all books by itself.
        viewModel.setHidden(neko.id, false)
        val all = viewModel.uiState.first { !it.showHidden && it.hiddenCount == 0 && it.books?.size == 2 }
        assertEquals(2, all.counts[ReadingStatus.NOT_STARTED])
    }

    @Test
    fun selectedBooksAreHiddenAndUnhiddenTogether() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        val kokoro = addAndWait("kokoro.epub", TestBooks.epub(title = "こころ"))
        val inu = addAndWait("inu.epub", TestBooks.epub(title = "犬"))

        viewModel.setHidden(listOf(neko.id, kokoro.id), true)
        val library = viewModel.uiState.first { it.hiddenCount == 2 && it.books?.size == 1 }
        assertEquals(inu.id, library.books!!.single().id)

        viewModel.setHidden(listOf(neko.id, kokoro.id), false)
        viewModel.uiState.first { it.hiddenCount == 0 && it.books?.size == 3 }
        Unit
    }

    @Test
    fun markingSelectedBooksFinished_showsNoEndCard_andOneUndoRestoresEach() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        val kokoro = addAndWait("kokoro.epub", TestBooks.epub(title = "こころ"))
        val done = addAndWait("inu.epub", TestBooks.epub(title = "犬"))
        dao.setProgress(neko.id, 0.4f)
        dao.setFinished(done.id, 7L)

        viewModel.markFinished(listOf(neko.id, kokoro.id, done.id))
        val notice = nextNotice() as LibraryNotice.MarkedFinishedBooks
        // The book finished before keeps its date and is not part of the Undo.
        assertEquals(mapOf(neko.id to null, kokoro.id to null), notice.previous)
        assertEquals(42L, dao.find(neko.id)?.finishedAt)
        assertEquals(42L, dao.find(kokoro.id)?.finishedAt)
        assertEquals(7L, dao.find(done.id)?.finishedAt)
        assertNull(viewModel.finishCard.value)

        viewModel.undoFinished(notice.previous)
        eventually { dao.books.value.takeIf { list -> list.count { it.finishedAt == null } == 2 } }
        assertEquals(0.4f, dao.find(neko.id)!!.progress)
        assertEquals(7L, dao.find(done.id)?.finishedAt)
    }

    @Test
    fun removingSelectedBooksRemovesEachOne_andLeavesTheOthers() = runBlocking {
        val neko = addAndWait("neko.epub", TestBooks.epub())
        val kokoro = addAndWait("kokoro.epub", TestBooks.epub(title = "こころ"))
        val inu = addAndWait("inu.epub", TestBooks.epub(title = "犬"))

        viewModel.remove(listOf(neko.id, kokoro.id))
        eventually {
            dao.books.value.takeIf { it.size == 1 && !importer.bookFile(neko).exists() && !importer.bookFile(kokoro).exists() }
        }

        assertEquals(inu.id, dao.books.value.single().id)
        assertTrue(importer.bookFile(inu).exists())
        assertEquals(
            setOf(neko.ttuId, kokoro.ttuId),
            page.commands.filter { it.first == "remove" }.map { it.second["ttuId"]!!.jsonPrimitive.long }.toSet(),
        )
    }

    @Test
    fun markingFinishedLastsUntilTheBookIsReset() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())

        viewModel.markFinished(book.id)
        assertEquals(42L, eventually { dao.find(book.id)?.finishedAt })
        assertEquals(
            ReadingStatus.FINISHED,
            viewModel.uiState.map { it.books?.singleOrNull()?.status }.first { it == ReadingStatus.FINISHED },
        )

        viewModel.resetProgress(book.id)
        assertNull(eventually { dao.find(book.id)?.takeIf { it.finishedAt == null } }.finishedAt)
    }

    @Test
    fun markingFinished_showsTheEndCard_andClosingItOffersAnUndoThatKeepsThePosition() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub(author = "一"))
        val other = addAndWait("inu.epub", TestBooks.epub(author = "二"))
        dao.setProgress(book.id, 0.4f)

        viewModel.markFinished(book.id)
        val card = withTimeout(5_000) { viewModel.finishCard.first { it != null } }!!
        assertEquals(book.id, card.bookId)
        assertEquals(other.id, card.next?.id)
        assertTrue(card.marked)

        viewModel.closeFinishCard(openNext = false)
        assertNull(viewModel.finishCard.value)
        val notice = nextNotice() as LibraryNotice.MarkedFinished
        assertEquals(book.id, notice.bookId)
        viewModel.undoFinished(notice.bookId, notice.previousFinishedAt)

        val undone = eventually { dao.find(book.id)?.takeIf { it.finishedAt == null } }
        assertEquals(0.4f, undone.progress)
    }

    @Test
    fun readingABookToItsEnd_showsTheEndCardWhenTheBookCloses_onlyTheFirstTime() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())

        ttu.onMessage(LibraryMessage.Finished(book.ttuId!!))
        eventually { dao.find(book.id)?.finishedAt }
        assertNull(viewModel.finishCard.value)
        viewModel.bookClosed()
        assertTrue("milestones wait for the card", viewModel.finishCardComing.value || viewModel.finishCard.value != null)
        val card = withTimeout(5_000) { viewModel.finishCard.first { it != null } }!!
        assertEquals(book.id, card.bookId)
        assertEquals(false, card.marked)
        assertNull(card.next)
        withTimeout(5_000) { viewModel.finishCardComing.first { !it } }
        viewModel.closeFinishCard(openNext = false)

        // Already finished: reaching the end again brings no second card.
        ttu.onMessage(LibraryMessage.Finished(book.ttuId!!))
        viewModel.bookClosed()
        delay(100)
        assertNull(viewModel.finishCard.value)
    }

    @Test
    fun theEndCard_waitingOrShown_survivesTheProcessBeingKilled() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())
        fun library(state: SavedStateHandle) =
            LibraryViewModel(dao = dao, importer = importer, ttu = ttu, openFile = { null }, now = { 42L }, savedState = state)
        // What Android hands a new process: the saved values, not the old object.
        fun afterKill(state: SavedStateHandle) = SavedStateHandle(state.keys().associateWith { state.get<Any>(it) })

        // Read to the end, then killed in the reader: the card still comes when the book closes.
        // (The setter is what readingABookToItsEnd... uses; seeded here, as a second library would
        // see the book finished by the first.)
        dao.setFinished(book.id, 42L)
        val restarted = library(afterKill(SavedStateHandle(mapOf("reachedEnd" to book.id))))
        restarted.bookClosed()
        assertEquals(book.id, withTimeout(5_000) { restarted.finishCard.first { it != null } }!!.bookId)

        // A "Mark as finished" card killed while showing comes back, still offering Undo when closed.
        dao.restoreFinished(book.id, null)
        val markingState = SavedStateHandle()
        val marking = library(markingState)
        marking.markFinished(book.id)
        withTimeout(5_000) { marking.finishCard.first { it != null } }
        val shownState = afterKill(markingState)
        val shown = library(shownState)
        assertTrue(withTimeout(5_000) { shown.finishCard.first { it != null } }!!.marked)
        shown.closeFinishCard(openNext = false)
        assertTrue(withTimeout(5_000) { shown.notices.first() } is LibraryNotice.MarkedFinished)
        // Closed: a later restart shows nothing.
        val closed = library(afterKill(shownState))
        delay(100)
        assertNull(closed.finishCard.value)
    }

    @Test
    fun aFailedProgressReset_namesTheBookSoTheNoticeCanRetry() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())
        page.failResets = true

        viewModel.resetProgress(book.id)

        assertEquals(LibraryNotice.ResetFailed("吾輩は猫である", book.id), nextNotice())
    }

    @Test
    fun removingABookDeletesItEverywhere() = runBlocking {
        val book = addAndWait("neko.epub", TestBooks.epub())

        viewModel.remove(book.id)
        // The file goes last, after the row; waiting only for the row raced with it.
        eventually { (dao.books.value.isEmpty() && !importer.bookFile(book).exists()).takeIf { it } }

        val remove = page.commands.single { it.first == "remove" }.second
        assertEquals(book.ttuId, remove["ttuId"]!!.jsonPrimitive.long)
        assertNull(dao.find(book.id))
    }

    @Test
    fun removingABookDeletesItsBookmarksAndHighlights() = runBlocking {
        val bookmarks = mutableListOf<String>()
        val highlights = mutableListOf<String>()
        viewModel = owned keep LibraryViewModel(
            dao = dao,
            importer = importer,
            ttu = ttu,
            openFile = { uri -> files[uri.substringAfterLast('/')]?.let { PickedFile(uri.substringAfterLast('/'), it.inputStream()) } },
            now = { 42L },
            forgetBookmarks = { bookmarks += it },
            forgetHighlights = { highlights += it },
        )
        val book = addAndWait("neko.epub", TestBooks.epub())

        viewModel.remove(book.id)
        eventually { highlights.takeIf { it.isNotEmpty() } }

        assertEquals(listOf(book.contentHash), highlights)
        assertEquals(listOf(book.contentHash), bookmarks)
    }

    private fun viewModelRecording(
        recorded: MutableList<FinishedBookEntity>,
        forgotten: MutableList<Pair<Long, String>>,
    ) = owned keep LibraryViewModel(
        dao = dao,
        importer = importer,
        ttu = ttu,
        openFile = { uri -> files[uri.substringAfterLast('/')]?.let { PickedFile(uri.substringAfterLast('/'), it.inputStream()) } },
        now = { 42L },
        recordFinished = { recorded += it },
        forgetStatistics = { id, hash -> forgotten += id to hash },
    )

    @Test
    fun removingAFinishedBookRecordsItForTheStatistics_anUnfinishedOneDoesNot() = runBlocking {
        val recorded = mutableListOf<FinishedBookEntity>()
        viewModel = viewModelRecording(recorded, mutableListOf())
        val finished = addAndWait("neko.epub", TestBooks.epub())
        val reading = addAndWait("botchan.epub", TestBooks.epub(title = "坊っちゃん", author = "夏目漱石"))
        dao.setFinished(finished.id, 1_234L)

        viewModel.remove(reading.id)
        eventually { (dao.find(reading.id) == null).takeIf { it } }
        viewModel.remove(finished.id)
        eventually { (dao.find(finished.id) == null).takeIf { it } }

        assertEquals(listOf(FinishedBookEntity(finished.contentHash, finished.title, 1_234L)), recorded)
    }

    @Test
    fun removingABookWithItsStatisticsDeletesThemInsteadOfRecordingIt() = runBlocking {
        val recorded = mutableListOf<FinishedBookEntity>()
        val forgotten = mutableListOf<Pair<Long, String>>()
        viewModel = viewModelRecording(recorded, forgotten)
        val book = addAndWait("neko.epub", TestBooks.epub())
        dao.setFinished(book.id, 1_234L)

        viewModel.remove(book.id, deleteStatistics = true)
        eventually { (dao.find(book.id) == null).takeIf { it } }

        assertEquals(emptyList<FinishedBookEntity>(), recorded)
        assertEquals(listOf(book.id to book.contentHash), forgotten)
    }

    @Test
    fun removingABookForgetsItsDerivedDataButNotOtherBooks() = runBlocking {
        val forgotten = mutableListOf<String>()
        viewModel = owned keep LibraryViewModel(
            dao = dao,
            importer = importer,
            ttu = ttu,
            openFile = { uri -> files[uri.substringAfterLast('/')]?.let { PickedFile(uri.substringAfterLast('/'), it.inputStream()) } },
            now = { 42L },
            forgetDerivedData = { synchronized(forgotten) { forgotten += it } },
        )
        val first = addAndWait("neko.epub", TestBooks.epub())
        val second = addAndWait("botchan.epub", TestBooks.epub(title = "坊っちゃん", author = "夏目漱石"))

        viewModel.remove(first.id)
        eventually { synchronized(forgotten) { forgotten.toList() }.takeIf { it.isNotEmpty() } }

        assertEquals(listOf(first.contentHash), synchronized(forgotten) { forgotten.toList() })
        assertEquals(second.id, dao.books.value.single().id)
    }
}

/** Answers commands at once, like the bridge on a loaded page. */
private class FakeReaderPage(private val ttu: TtuLibrary) : TtuPage {
    val commands = mutableListOf<Pair<String, JsonObject>>()
    val loads = mutableListOf<String>()
    var failImports = false
    var failResets = false
    var lastTtuId = 0L

    /** Held commands get no answer until [release]: a new book's import, a removal. */
    var holdNewImports = false
    var holdRemoves = false
    val held = mutableListOf<Pair<String, JsonObject>>()

    fun release() {
        val commands = held.toList()
        held.clear()
        commands.forEach { (name, json) -> answer(name, json) }
    }

    override fun evaluate(script: String) {
        val name = script.substringAfter("honmaniLibrary.").substringBefore("(")
        val arguments = script.substringAfter("(").substringBeforeLast(")")
        if (arguments.isEmpty()) return
        val json = Json.parseToJsonElement(arguments).jsonObject
        commands += name to json
        if (name == "open") {
            // The bridge opens the book inside the page; recorded like a page load.
            loads += "/b?id=${json["ttuId"]!!.jsonPrimitive.long}"
            return
        }
        val known = json["ttuId"]?.jsonPrimitive?.longOrNull
        val hold = when (name) {
            "ensure" -> known == null && holdNewImports
            "remove" -> holdRemoves
            else -> false
        }
        if (hold) held += name to json else answer(name, json)
    }

    private fun answer(name: String, json: JsonObject) {
        val requestId = json["requestId"]!!.jsonPrimitive.long
        when (name) {
            "ensure" -> {
                val known = json["ttuId"]!!.jsonPrimitive.longOrNull
                val title = json["fileName"]!!.jsonPrimitive.content.substringBeforeLast('.')
                when {
                    known != null -> ttu.onMessage(LibraryMessage.Ready(requestId, known, title))
                    failImports -> ttu.onMessage(LibraryMessage.Failed(requestId, "Error importing"))
                    else -> ttu.onMessage(LibraryMessage.Ready(requestId, ++lastTtuId, title))
                }
            }
            "remove" -> ttu.onMessage(LibraryMessage.Removed(requestId))
            // A page that never answers makes the library time out, which is how a reset fails.
            "resetProgress" -> if (!failResets) ttu.onMessage(LibraryMessage.ProgressReset(requestId))
        }
    }

    override fun load(path: String) {
        loads += path
    }
}

private class FakeBookDao : BookDao {
        override suspend fun fromSource(source: BookSource): List<BookEntity> = emptyList()

        override suspend fun setDetails(id: Long, title: String, author: String?) = Unit

    val books = MutableStateFlow<List<BookEntity>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<BookEntity>> = books

    override suspend fun find(id: Long) = books.value.find { it.id == id }

    override suspend fun findByTtuId(ttuId: Long) = books.value.find { it.ttuId == ttuId }

    override suspend fun findByTitle(title: String) = books.value.filter { it.title == title }.take(2)

    override suspend fun findByHash(contentHash: String) = books.value.find { it.contentHash == contentHash }

    override fun observeSourceIds(source: BookSource): Flow<List<String>> =
        books.map { list -> list.filter { it.source == source }.mapNotNull { it.sourceId } }

    override suspend fun findBySource(source: BookSource, sourceId: String) =
        books.value.firstOrNull { it.source == source && it.sourceId == sourceId }

    override suspend fun insertRow(book: BookEntity): Long {
        val id = nextId++
        books.update { it + book.copy(id = id) }
        return id
    }

    private fun change(predicate: (BookEntity) -> Boolean, transform: (BookEntity) -> BookEntity) =
        books.update { list -> list.map { if (predicate(it)) transform(it) else it } }

    override suspend fun setTtuBook(id: Long, ttuId: Long, ttuTitle: String) =
        change({ it.id == id }) { it.copy(ttuId = ttuId, ttuTitle = ttuTitle) }

    override suspend fun ttuIdsExcept(id: Long) =
        books.value.filter { it.id != id }.mapNotNull { it.ttuId }

    override suspend fun forgetTtuBookExcept(ttuId: Long, keepId: Long) =
        change({ it.ttuId == ttuId && it.id != keepId }) { it.copy(ttuId = null, ttuTitle = null) }

    override suspend fun setLastOpened(id: Long, openedAt: Long) =
        change({ it.id == id }) { it.copy(lastOpenedAt = openedAt) }

    override suspend fun setProgressByTtuId(ttuId: Long, progress: Float) =
        change({ it.ttuId == ttuId }) { it.copy(progress = progress) }

    override suspend fun setPlace(id: Long, progress: Float, characters: Long) =
        change({ it.id == id }) { it.copy(progress = progress, characters = characters) }

    override suspend fun setProgress(id: Long, progress: Float) =
        change({ it.id == id }) { it.copy(progress = progress) }

    override suspend fun setCharactersByTtuId(ttuId: Long, characters: Long) =
        change({ it.ttuId == ttuId }) { it.copy(characters = characters) }

    override suspend fun setFinished(id: Long, finishedAt: Long, now: Long) =
        change({ it.id == id }) { it.copy(finishedAt = finishedAt) }

    override suspend fun restoreFinished(id: Long, finishedAt: Long?, now: Long) =
        change({ it.id == id }) { it.copy(finishedAt = finishedAt) }

    override suspend fun setFinishedByTtuId(ttuId: Long, finishedAt: Long, now: Long) =
        change({ it.ttuId == ttuId && it.finishedAt == null }) { it.copy(finishedAt = finishedAt) }

    override suspend fun setHidden(id: Long, hidden: Boolean, now: Long) =
        change({ it.id == id }) { it.copy(hidden = hidden) }

    override suspend fun clearProgress(id: Long, now: Long) =
        change({ it.id == id }) { it.copy(progress = 0f, characters = 0, finishedAt = null) }

    val removed = MutableStateFlow<List<RemovedBookEntity>>(emptyList())

    override suspend fun sourceIds(source: BookSource) =
        books.value.filter { it.source == source }.mapNotNull { it.sourceId }

    override suspend fun insertRemoved(removed: RemovedBookEntity) =
        this.removed.update { list -> list.filterNot { it.source == removed.source && it.sourceId == removed.sourceId } + removed }

    override suspend fun removedSourceIds(source: BookSource) =
        removed.value.filter { it.source == source }.map { it.sourceId }

    override suspend fun delete(id: Long) = books.update { list -> list.filterNot { it.id == id } }
}
