package app.honmani.reader.ui.dictionaries

import app.honmani.reader.ui.OwnedViewModels
import app.honmani.reader.data.dictionary.CatalogDictionary
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.dictionary.DictionaryDao
import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.DictionaryImportScheduler
import app.honmani.reader.data.dictionary.DictionaryRepository
import app.honmani.reader.data.dictionary.DictionaryUpdate
import app.honmani.reader.data.dictionary.DictionaryUpdateChecker
import app.honmani.reader.data.dictionary.DownloadException
import kotlinx.coroutines.CoroutineScope
import app.honmani.reader.data.dictionary.ImportError
import app.honmani.reader.data.dictionary.ImportStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DictionariesViewModelTest {
    private val dao = FakeDictionaryDao()
    private val scheduler = FakeImportScheduler()
    private val remoteIndexes = mutableMapOf<String, String>()
    private val checker = DictionaryUpdateChecker(
        dao = dao,
        fetchText = { url -> remoteIndexes[url] ?: throw DownloadException("404") },
        scope = CoroutineScope(Dispatchers.Unconfined),
    )
    private lateinit var viewModel: DictionariesViewModel

    private val owned = OwnedViewModels()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = owned keep DictionariesViewModel(DictionaryRepository(dao), scheduler, checker)
    }

    @After
    fun tearDown() {
        owned.end()
        Dispatchers.resetMain()
    }

    @Test
    fun uiState_isLoadingUntilCollected() {
        assertEquals(DictionariesUiState.Loading, viewModel.uiState.value)
    }

    @Test
    fun uiState_reflectsRepositoryChanges() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        fun installed() = (viewModel.uiState.value as DictionariesUiState.Loaded).dictionaries
        assertEquals(emptyList<DictionaryEntity>(), installed())

        val id = dao.insert(dictionary("JMdict"))
        viewModel.setEnabled(id, enabled = false)

        assertEquals(listOf(false), installed().map { it.enabled })

        viewModel.delete(id)

        assertEquals(emptyList<DictionaryEntity>(), installed())
    }

    @Test
    fun movingADictionaryChangesTheOrder_andStopsAtTheEnds() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        fun order() = (viewModel.uiState.value as DictionariesUiState.Loaded).dictionaries.map { it.title }
        fun installedId(title: String) = (viewModel.uiState.value as DictionariesUiState.Loaded).dictionaries.single { it.title == title }.id
        dao.insert(dictionary("Jitendex"))
        dao.insert(dictionary("JMdict"))
        val wiktionary = dao.insert(dictionary("wty-ja-ja"))
        assertEquals(listOf("JMdict", "Jitendex", "wty-ja-ja"), order())

        viewModel.move(wiktionary, up = true)
        viewModel.move(wiktionary, up = true)
        viewModel.move(wiktionary, up = true)

        assertEquals(listOf("wty-ja-ja", "JMdict", "Jitendex"), order())

        viewModel.move(wiktionary, up = false)

        assertEquals(listOf("JMdict", "wty-ja-ja", "Jitendex"), order())

        viewModel.moveToTop(installedId("Jitendex"))

        assertEquals(listOf("Jitendex", "JMdict", "wty-ja-ja"), order())
    }

    @Test
    fun aDictionaryMovesPastThoseOfTheOtherKind() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        fun meanings() = (viewModel.uiState.value as DictionariesUiState.Loaded).dictionaries.filter { it.hasMeanings }.map { it.title }
        dao.insert(dictionary("A").copy(termCount = 5))
        dao.insert(dictionary("B pitch").copy(metaCount = 5))
        val last = dao.insert(dictionary("C").copy(termCount = 5))
        assertEquals(listOf("A", "C"), meanings())

        viewModel.move(last, up = true)

        assertEquals(listOf("C", "A"), meanings())
    }

    @Test
    fun import_enqueuesTheUri_andImportsShowInState() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        viewModel.import("content://picked/jmdict.zip")

        assertEquals(listOf("content://picked/jmdict.zip"), scheduler.enqueued)
        val failure = ImportStatus.Failed("1", ImportError.INVALID, "index.json is missing")
        scheduler.imports.value = listOf(failure)
        assertEquals(listOf(failure), (viewModel.uiState.value as DictionariesUiState.Loaded).imports)

        viewModel.dismissFailures()

        assertEquals(emptyList<ImportStatus>(), (viewModel.uiState.value as DictionariesUiState.Loaded).imports)
    }

    @Test
    fun deleteShowsProgress_andIgnoresARepeatedRequest() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val deleted = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.deleted.collect { deleted += it } }
        val id = dao.insert(dictionary("JMdict"))
        dao.blockDeletes()

        viewModel.delete(id)
        viewModel.delete(id)

        assertEquals(setOf(id), (viewModel.uiState.value as DictionariesUiState.Loaded).deleting)
        assertEquals(1, dao.deleteCalls)
        assertEquals(emptyList<String>(), deleted)

        dao.releaseDeletes()

        val state = viewModel.uiState.value as DictionariesUiState.Loaded
        assertEquals(emptySet<Long>(), state.deleting)
        assertEquals(emptyList<DictionaryEntity>(), state.dictionaries)
        assertEquals(listOf("JMdict"), deleted)
    }

    @Test
    fun catalogDownloadsShowAsInProgressUntilInstalled() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val jitendex = DictionaryCatalog.dictionaries.single { it.id == "jitendex" }
        fun state() = (viewModel.uiState.value as DictionariesUiState.Loaded)
            .catalog.single { it.dictionary == jitendex }.state

        assertEquals(CatalogItem.State.AVAILABLE, state())

        viewModel.download(jitendex)
        viewModel.download(jitendex)

        assertEquals(listOf(jitendex), scheduler.downloads)
        assertEquals(CatalogItem.State.IN_PROGRESS, state())

        val id = dao.insert(dictionary("Jitendex.org [2026-10-03]"))

        assertEquals(CatalogItem.State.INSTALLED, state())

        // Deleted again: offered for download, not shown as installing.
        viewModel.delete(id)
        assertEquals(CatalogItem.State.AVAILABLE, state())
    }

    @Test
    fun aFailedDownloadCanBeRetried() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        val jmdict = DictionaryCatalog.dictionaries.single { it.id == "jmdict-english" }

        viewModel.download(jmdict)
        scheduler.imports.value = listOf(ImportStatus.Failed("1", ImportError.DOWNLOAD_FAILED, "offline", jmdict.id))
        viewModel.download(jmdict)

        assertEquals(listOf(jmdict, jmdict), scheduler.downloads)
    }

    @Test
    fun aCancelledDownloadLeavesNoRowAndIsOfferedAgain() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        fun state() = viewModel.uiState.value as DictionariesUiState.Loaded
        val jmdict = DictionaryCatalog.dictionaries.single { it.id == "jmdict-english" }

        viewModel.download(jmdict)
        // The scheduler names the dictionary of a cancelled download, as WorkManager's tag does.
        scheduler.imports.value = listOf(ImportStatus.Failed("1", ImportError.CANCELLED, null, jmdict.id))

        assertTrue(state().imports.isEmpty())
        assertEquals(CatalogItem.State.AVAILABLE, state().catalog.single { it.dictionary == jmdict }.state)
        viewModel.download(jmdict)
        assertEquals(listOf(jmdict, jmdict), scheduler.downloads)
    }

    @Test
    fun retryingRequestsOnlyTheFailedDownloadsAndKeepsTheRunningOnesTracked() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        fun state(id: String) = (viewModel.uiState.value as DictionariesUiState.Loaded).catalog
            .single { it.dictionary.id == id }.state
        val jmdict = DictionaryCatalog.dictionaries.single { it.id == "jmdict-english" }
        val other = DictionaryCatalog.dictionaries.first { it.id != jmdict.id }

        viewModel.download(jmdict)
        viewModel.download(other)
        scheduler.imports.value = listOf(
            ImportStatus.Failed("1", ImportError.DOWNLOAD_FAILED, "offline", jmdict.id),
            ImportStatus.Running("2", null),
        )
        // The failure puts only its own dictionary back on offer.
        assertEquals(CatalogItem.State.AVAILABLE, state(jmdict.id))
        assertEquals(CatalogItem.State.IN_PROGRESS, state(other.id))

        viewModel.retryFailed(listOf(jmdict, other))

        assertEquals(listOf(jmdict, other, jmdict), scheduler.downloads)
        assertEquals(CatalogItem.State.IN_PROGRESS, state(jmdict.id))
        assertEquals(CatalogItem.State.IN_PROGRESS, state(other.id))
    }

    @Test
    fun updatesAreOfferedAndShowAsUpdatingUntilTheNewVersionIsInstalled() = runTest {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        fun state() = viewModel.uiState.value as DictionariesUiState.Loaded
        val id = dao.insert(
            dictionary("JMdict [2026-10-01]").copy(
                isUpdatable = true,
                indexUrl = "https://example.org/JMdict.json",
                downloadUrl = "https://example.org/JMdict-old.zip",
            ),
        )
        assertEquals(UpdateCheck.NOT_CHECKED, state().updateCheck)
        remoteIndexes["https://example.org/JMdict.json"] =
            """{"title":"JMdict [2026-10-16]","revision":"2","downloadUrl":"https://example.org/JMdict.zip"}"""

        viewModel.checkForUpdates()

        assertEquals(UpdateCheck.CHECKED, state().updateCheck)
        val update = state().updates.getValue(id)
        assertEquals("2", update.revision)
        assertEquals("https://example.org/JMdict.zip", update.downloadUrl)

        viewModel.update(update)
        viewModel.update(update)
        assertEquals(listOf(update), scheduler.updates)
        assertEquals(setOf(id), state().updating)

        // Cancelled, it can be asked for again.
        scheduler.imports.value = listOf(ImportStatus.Failed("u", ImportError.CANCELLED, null, replaces = id))
        assertEquals(emptySet<Long>(), state().updating)
        viewModel.update(update)
        assertEquals(listOf(update, update), scheduler.updates)

        // The import puts the new version in place of the old one.
        dao.delete(id)
        dao.insert(dictionary("JMdict [2026-10-16]").copy(revision = "2"))
        assertTrue(state().updates.isEmpty())
        assertTrue(state().updating.isEmpty())
    }

    @Test
    fun anUpdateStillRunningShowsAfterTheScreenIsOpenedAgain_andAnotherFailureLeavesItAlone() = runTest {
        val id = dao.insert(
            dictionary("JMdict [2026-10-01]").copy(
                isUpdatable = true,
                indexUrl = "https://example.org/JMdict.json",
                downloadUrl = "https://example.org/JMdict-old.zip",
            ),
        )
        remoteIndexes["https://example.org/JMdict.json"] =
            """{"title":"JMdict [2026-10-16]","revision":"2","downloadUrl":"https://example.org/JMdict.zip"}"""
        checker.start(all = true)
        // Requested by an earlier screen: only the running import tells.
        scheduler.imports.value = listOf(ImportStatus.Running("u", progress = null, replaces = id))
        val reopened = owned keep DictionariesViewModel(DictionaryRepository(dao), scheduler, checker)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { reopened.uiState.collect {} }
        fun state() = reopened.uiState.value as DictionariesUiState.Loaded

        assertEquals(setOf(id), state().updating)
        reopened.update(state().updates.getValue(id))
        assertTrue(scheduler.updates.isEmpty())

        scheduler.imports.value += ImportStatus.Failed("f", ImportError.FAILED, null)
        assertEquals(setOf(id), state().updating)

        scheduler.imports.value = listOf(ImportStatus.Failed("u", ImportError.FAILED, null, replaces = id))
        assertTrue(state().updating.isEmpty())
    }

    @Test
    fun aCatalogDownloadStillRunningShowsAfterReopening_andDismissingOtherFailuresKeepsItTracked() = runTest {
        val jmdict = DictionaryCatalog.dictionaries.single { it.id == "jmdict-english" }
        val other = DictionaryCatalog.dictionaries.first { it.id != jmdict.id }
        val cancelled = DictionaryCatalog.dictionaries.first { it.id != jmdict.id && it.id != other.id }
        val queued = DictionaryCatalog.dictionaries.first { it.id != jmdict.id && it.id != other.id && it.id != cancelled.id }

        // Running from an earlier screen: only the running import tells.
        scheduler.imports.value = listOf(ImportStatus.Running("r", progress = null, dictionaryId = other.id))
        val reopened = owned keep DictionariesViewModel(DictionaryRepository(dao), scheduler, checker)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { reopened.uiState.collect {} }
        fun state(id: String) = (reopened.uiState.value as DictionariesUiState.Loaded).catalog
            .single { it.dictionary.id == id }.state

        assertEquals(CatalogItem.State.IN_PROGRESS, state(other.id))
        reopened.download(other)
        assertTrue(scheduler.downloads.isEmpty())

        // Request three more downloads: one fails, one is cancelled, one hasn't been reported yet.
        // Dismissing failures drops only the failed and cancelled ones.
        reopened.download(jmdict)
        reopened.download(cancelled)
        reopened.download(queued)
        scheduler.imports.value = listOf(
            ImportStatus.Running("r", progress = null, dictionaryId = other.id),
            ImportStatus.Failed("f", ImportError.DOWNLOAD_FAILED, "offline", dictionaryId = jmdict.id),
            ImportStatus.Failed("c", ImportError.CANCELLED, null, dictionaryId = cancelled.id),
        )
        reopened.dismissFailures()

        assertEquals(CatalogItem.State.IN_PROGRESS, state(other.id))
        assertEquals(CatalogItem.State.IN_PROGRESS, state(queued.id))
        assertEquals(CatalogItem.State.AVAILABLE, state(jmdict.id))
        assertEquals(CatalogItem.State.AVAILABLE, state(cancelled.id))
    }

    private fun dictionary(title: String) =
        DictionaryEntity(title = title, revision = "1", formatVersion = 3, importedAt = 0)
}

private class FakeImportScheduler : DictionaryImportScheduler {
    val enqueued = mutableListOf<String>()
    val downloads = mutableListOf<CatalogDictionary>()
    override val imports = MutableStateFlow<List<ImportStatus>>(emptyList())

    override fun enqueue(uri: String) {
        enqueued += uri
    }

    override fun download(dictionary: CatalogDictionary) {
        downloads += dictionary
    }

    val updates = mutableListOf<DictionaryUpdate>()

    override fun update(update: DictionaryUpdate) {
        updates += update
    }

    override fun clearFailures() {
        imports.update { list -> list.filterNot { it is ImportStatus.Failed } }
    }

    override fun cancel(id: String) {
        imports.update { list ->
            list.map {
                if (it.id == id) {
                    ImportStatus.Failed(id, ImportError.CANCELLED, null, dictionaryId = it.dictionaryId, replaces = it.replaces)
                } else {
                    it
                }
            }
        }
    }
}

private class FakeDictionaryDao : DictionaryDao {
    private val rows = MutableStateFlow<List<DictionaryEntity>>(emptyList())
    private var nextId = 1L

    override fun observeReady(): Flow<List<DictionaryEntity>> =
        rows.map { list -> list.sortedWith(compareBy({ it.priority }, { it.title })) }

    override suspend fun enabledReady() = rows.value.filter { it.enabled }

    override suspend fun allReady() = rows.value

    override suspend fun findByTitle(title: String) = rows.value.firstOrNull { it.title == title }

    override suspend fun findById(id: Long) = rows.value.firstOrNull { it.id == id }

    override suspend fun setEnabledAndPriority(id: Long, enabled: Boolean, priority: Int) {
        rows.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled, priority = priority) else it } }
    }

    override suspend fun setPriority(id: Long, priority: Int) {
        rows.update { list -> list.map { if (it.id == id) it.copy(priority = priority) else it } }
    }

    override suspend fun nextPriority() = (rows.value.maxOfOrNull { it.priority } ?: -1) + 1

    override suspend fun markReady(id: Long, termCount: Int, metaCount: Int, kanjiCount: Int) {
        rows.update { list -> list.map { if (it.id == id) it.copy(termCount = termCount) else it } }
    }

    override suspend fun deleteIncomplete() {
        rows.update { list -> list.filterNot { it.status == DictionaryEntity.Status.IMPORTING } }
    }

    override suspend fun markImporting(id: Long) {
        rows.update { list -> list.map { if (it.id == id) it.copy(status = DictionaryEntity.Status.IMPORTING) else it } }
    }

    override suspend fun incompleteIds(): List<Long> =
        rows.value.filter { it.status == DictionaryEntity.Status.IMPORTING }.map { it.id }

    override suspend fun insert(dictionary: DictionaryEntity): Long {
        val id = nextId++
        rows.update { it + dictionary.copy(id = id) }
        return id
    }

    override suspend fun setEnabled(id: Long, enabled: Boolean) {
        rows.update { list -> list.map { if (it.id == id) it.copy(enabled = enabled) else it } }
    }

    var deleteCalls = 0
    private var deleteGate: kotlinx.coroutines.CompletableDeferred<Unit>? = null

    fun blockDeletes() {
        deleteGate = kotlinx.coroutines.CompletableDeferred()
    }

    fun releaseDeletes() {
        deleteGate?.complete(Unit)
    }

    override suspend fun delete(id: Long) {
        deleteCalls++
        deleteGate?.await()
        rows.update { list -> list.filterNot { it.id == id } }
    }
}
