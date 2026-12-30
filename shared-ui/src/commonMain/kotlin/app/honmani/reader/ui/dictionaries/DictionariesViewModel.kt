package app.honmani.reader.ui.dictionaries

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.data.dictionary.CatalogDictionary
import app.honmani.reader.data.dictionary.DictionaryCatalog
import app.honmani.reader.data.dictionary.DictionaryEntity
import app.honmani.reader.data.dictionary.DictionaryImportScheduler
import app.honmani.reader.data.dictionary.DictionaryRepository
import app.honmani.reader.data.dictionary.DictionaryUpdate
import app.honmani.reader.data.dictionary.DictionaryUpdateChecker
import app.honmani.reader.data.dictionary.ImportStatus
import app.honmani.reader.sharedui.platform.HonmaniContainer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface DictionariesUiState {
    data object Loading : DictionariesUiState

    data class Loaded(
        val dictionaries: List<DictionaryEntity>,
        /** Queued, running and failed imports, oldest first. */
        val imports: List<ImportStatus> = emptyList(),
        /** Dictionaries being deleted; large ones take a few seconds. */
        val deleting: Set<Long> = emptySet(),
        /** Dictionaries offered for download, with whether each is installed or on its way. */
        val catalog: List<CatalogItem> = emptyList(),
        /** Newer versions of installed dictionaries, by the installed dictionary's id. */
        val updates: Map<Long, DictionaryUpdate> = emptyMap(),
        /** Installed dictionaries whose update was requested and is on its way. */
        val updating: Set<Long> = emptySet(),
        val updateCheck: UpdateCheck = UpdateCheck.NOT_CHECKED,
    ) : DictionariesUiState
}

enum class UpdateCheck { NOT_CHECKED, CHECKING, CHECKED }

data class CatalogItem(val dictionary: CatalogDictionary, val state: State) {
    enum class State { AVAILABLE, IN_PROGRESS, INSTALLED }
}

class DictionariesViewModel(
    private val repository: DictionaryRepository,
    private val importScheduler: DictionaryImportScheduler,
    private val updateChecker: DictionaryUpdateChecker,
) : ViewModel() {
    private val deleting = MutableStateFlow<Set<Long>>(emptySet())

    /** Catalog downloads requested in this session; they show as in progress until installed. */
    private val requested = MutableStateFlow<Set<String>>(emptySet())

    /** Updates requested in this session, by installed dictionary id, until the import shows them. */
    private val requestedUpdates = MutableStateFlow<Set<Long>>(emptySet())

    /** Latest raw statuses (including cancelled ones) so clearing failures drops only finished requests. */
    @Volatile
    private var latestImports: List<ImportStatus> = emptyList()

    private val _deleted = Channel<String>(Channel.BUFFERED)

    /** Titles of dictionaries whose deletion finished, for a confirmation snackbar. */
    val deleted: Flow<String> = _deleted.receiveAsFlow()

    private val updateCheck = combine(updateChecker.checking, updateChecker.checked) { checking, checked ->
        when {
            checking -> UpdateCheck.CHECKING
            checked -> UpdateCheck.CHECKED
            else -> UpdateCheck.NOT_CHECKED
        }
    }

    private val updateState = combine(updateChecker.updates, requestedUpdates, updateCheck) { updates, requested, check ->
        Triple(updates.associateBy { it.dictionaryId }, requested, check)
    }

    val uiState: StateFlow<DictionariesUiState> =
        combine(
            repository.dictionaries,
            importScheduler.imports.onEach { latestImports = it },
            deleting,
            requested,
            updateState,
        ) { dictionaries, imports, deleting, requested, (updates, updateRequests, check) ->
            val titles = dictionaries.map { it.title }
            val catalog = DictionaryCatalog.dictionaries.map { dictionary ->
                val state = when {
                    DictionaryCatalog.isInstalled(dictionary, titles) -> CatalogItem.State.INSTALLED
                    // On its way while its import is queued or running (also after reopening the screen),
                    // or just requested in this session unless its own import failed or was cancelled.
                    imports.any { it.dictionaryId == dictionary.id && it !is ImportStatus.Failed } ||
                        (dictionary.id in requested && imports.none { it is ImportStatus.Failed && it.dictionaryId == dictionary.id }) ->
                        CatalogItem.State.IN_PROGRESS
                    else -> CatalogItem.State.AVAILABLE
                }
                CatalogItem(dictionary, state)
            }
            // An update is on its way while its import is queued or running, also after leaving the
            // screen; one just requested counts until then unless its own import failed.
            fun updating(id: Long) =
                imports.any { it.replaces == id && it !is ImportStatus.Failed } ||
                    (id in updateRequests && imports.none { it is ImportStatus.Failed && it.replaces == id })
            DictionariesUiState.Loaded(
                dictionaries = dictionaries,
                imports = imports.filterNot { it is ImportStatus.Failed && it.cancelled },
                deleting = deleting,
                catalog = catalog,
                updates = updates,
                // Until the new version replaces the installed one (or its download fails).
                updating = updates.keys.filterTo(HashSet(), ::updating),
                updateCheck = check,
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DictionariesUiState.Loading,
        )

    /** Imports the Yomitan dictionary zip at [uri] (a content URI from the document picker). */
    fun import(uri: String) = importScheduler.enqueue(uri)

    /** Downloads and imports [dictionary]; repeated taps while it is on its way are ignored. */
    fun download(dictionary: CatalogDictionary) {
        val item = (uiState.value as? DictionariesUiState.Loaded)?.catalog?.find { it.dictionary == dictionary }
        if (item != null && item.state != CatalogItem.State.AVAILABLE) return
        requested.update { it + dictionary.id }
        importScheduler.download(dictionary)
    }

    /** Downloads [update] and puts it in place of the installed version; repeated taps are ignored. */
    fun update(update: DictionaryUpdate) {
        val updating = (uiState.value as? DictionariesUiState.Loaded)?.updating.orEmpty()
        // One that failed or was cancelled may be asked for again.
        val ended = latestImports.any { it is ImportStatus.Failed && it.replaces == update.dictionaryId }
        if (!ended && update.dictionaryId in requestedUpdates.value || update.dictionaryId in updating) return
        requestedUpdates.update { it + update.dictionaryId }
        importScheduler.update(update)
    }

    /** Stops the queued or running import [id]; its dictionary or update is offered again. */
    fun cancel(id: String) = importScheduler.cancel(id)

    fun checkForUpdates() = updateChecker.start(all = true)

    /**
     * Retries the failed downloads among [pack] only: their failures are forgotten and they are
     * requested again, while downloads still running stay tracked.
     */
    fun retryFailed(pack: List<CatalogDictionary>) {
        val failed = (uiState.value as? DictionariesUiState.Loaded)?.imports
            .orEmpty().filterIsInstance<ImportStatus.Failed>().mapNotNull { it.dictionaryId }.toSet()
        clearFinishedRequests()
        importScheduler.clearFailures()
        pack.filter { it.id in failed }.forEach(::download)
    }

    /** The id of the failed starter-pack download the Library already told the reader about. */
    var announcedFailure: String? = null

    fun dismissFailures() {
        // Only failed or cancelled downloads and updates may be retried; running ones stay tracked.
        clearFinishedRequests()
        importScheduler.clearFailures()
    }

    private fun clearFinishedRequests() {
        val finished = latestImports.filterIsInstance<ImportStatus.Failed>()
        val finishedCatalog = finished.mapNotNull { it.dictionaryId }.toSet()
        val finishedUpdates = finished.mapNotNull { it.replaces }.toSet()
        requested.update { it - finishedCatalog }
        requestedUpdates.update { it - finishedUpdates }
    }

    fun setEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { repository.setEnabled(id, enabled) }
    }

    /** Moves dictionary [id] one place up or down; the first one's definitions show first. */
    fun moveToTop(id: Long) {
        viewModelScope.launch { repository.move(id, -1, toTop = true) }
    }

    fun move(id: Long, up: Boolean) {
        viewModelScope.launch { repository.move(id, if (up) -1 else 1) }
    }

    fun delete(id: Long) {
        if (id in deleting.value) return
        deleting.update { it + id }
        // A download of it earlier in this session is done; once deleted, it can be downloaded again.
        val title = (uiState.value as? DictionariesUiState.Loaded)?.dictionaries?.find { it.id == id }?.title
        if (title != null) {
            requested.update { ids ->
                ids.filterTo(HashSet()) { catalogId ->
                    DictionaryCatalog.dictionaries.none { it.id == catalogId && DictionaryCatalog.isInstalled(it, listOf(title)) }
                }
            }
        }
        viewModelScope.launch {
            try {
                repository.delete(id)
                if (title != null) _deleted.trySend(title)
            } finally {
                deleting.update { it - id }
            }
        }
    }

    companion object {
        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                DictionariesViewModel(
                    container.dictionaryRepository,
                    container.dictionaryImportScheduler,
                    container.dictionaryUpdateChecker,
                )
            }
        }
    }
}
