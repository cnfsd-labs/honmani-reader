package app.honmani.reader.ui.aozora

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.data.aozora.AozoraClient
import app.honmani.reader.data.aozora.AozoraException
import app.honmani.reader.data.aozora.AozoraIndex
import app.honmani.reader.data.aozora.AozoraRepository
import app.honmani.reader.data.aozora.AozoraSearch
import app.honmani.reader.data.aozora.AozoraSort
import app.honmani.reader.data.aozora.AozoraSource
import app.honmani.reader.data.aozora.AozoraWork
import app.honmani.reader.data.difficulty.DifficultyBand
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.ui.library.SharedText
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AozoraDownload {
    /** [progress] from 0 to 1, or null while the size is unknown. */
    data class Running(val progress: Float?) : AozoraDownload

    data class Failed(val reason: AozoraException.Reason) : AozoraDownload
}

data class AozoraUiState(
    /** Looking for a list kept from before. */
    val starting: Boolean = true,
    /** Whether there is a list to browse. */
    val hasList: Boolean = false,
    /** The list is being downloaded. */
    val loading: Boolean = false,
    /** Why the last load of the list failed, if it did. */
    val error: AozoraException.Reason? = null,
    /** Date the list was generated, `YYYY-MM-DD`. */
    val generated: String = "",
    val total: Int = 0,
    val query: String = "",
    /** Also works in old kana (旧仮名). */
    val includeOld: Boolean = false,
    /** The order of [results]. */
    val sort: AozoraSort = AozoraSort.BEST_FIT,
    /** The reader's skill (1–100) for [AozoraSort.BEST_FIT]; null while it is not measured. */
    val skill: Int? = null,
    /** Whether any work of the list has a difficulty (else the order picker is useless). */
    val hasDifficulty: Boolean = false,
    /** Only works of this level; null for all. */
    val level: DifficultyBand? = null,
    /** The levels the list has works of. */
    val levels: List<DifficultyBand> = emptyList(),
    val results: List<AozoraWork> = emptyList(),
    /** Works the search finds at other levels than [level]. */
    val elsewhere: Int = 0,
    /** The work whose details are open. */
    val selected: AozoraWork? = null,
    val download: AozoraDownload? = null,
)

/** A downloaded book, ready for the library: [fileName] is what the importer names it by. */
class AozoraBook(val fileName: String, val bytes: ByteArray)

/** The free books catalogue (Aozora Bunko): loading the list, searching it, downloading a work. */
class AozoraViewModel(
    private val repository: AozoraRepository,
    private val source: AozoraSource,
    /** Where searching runs. */
    private val worker: CoroutineDispatcher = Dispatchers.Default,
    private val searchDelayMs: Long = SEARCH_DELAY_MS,
    /** The reader's skill (`SkillTracker`), for the best-fit order. */
    skill: Flow<Int?> = flowOf(null),
) : ViewModel() {
    private val state = MutableStateFlow(AozoraUiState())
    val uiState: StateFlow<AozoraUiState> = state

    private val books = Channel<AozoraBook>(Channel.BUFFERED)

    /** Books downloaded, once each; the screen hands them to the library. */
    val downloaded: Flow<AozoraBook> = books.receiveAsFlow()

    private var index: AozoraIndex? = null
    private var searchJob: Job? = null
    private var downloadJob: Job? = null

    init {
        viewModelScope.launch {
            skill.distinctUntilChanged().collect { value ->
                state.update { it.copy(skill = value) }
                // Only the best-fit order depends on it.
                if (state.value.sort == AozoraSort.BEST_FIT) filter(0)
            }
        }
        viewModelScope.launch {
            val kept = repository.cached()
            if (kept != null) show(kept)
            state.update { it.copy(starting = false) }
        }
    }

    /** Downloads the list (the user chose to), or checks that the kept one is current. */
    fun load() {
        if (state.value.loading) return
        state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            try {
                show(repository.refresh())
                state.update { it.copy(loading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                val reason = (e as? AozoraException)?.reason ?: AozoraException.Reason.NETWORK
                state.update { it.copy(loading = false, error = reason) }
            }
        }
    }

    private suspend fun show(list: AozoraIndex) {
        index = list
        val current = state.value
        val found = withContext(worker) {
            found(list, current)
        }
        val levels = withContext(worker) { list.works.mapNotNullTo(HashSet()) { work -> work.difficulty?.let(DifficultyBand::of) }.sorted() }
        val stale = state.value.let {
            it.query != current.query || it.includeOld != current.includeOld || it.sort != current.sort || it.skill != current.skill || it.level != current.level
        }
        state.update {
            it.copy(
                hasList = true,
                generated = list.generated,
                total = list.works.size,
                levels = levels,
                hasDifficulty = list.works.any { work -> work.difficulty != null },
                results = if (stale) it.results else found.first,
                elsewhere = if (stale) it.elsewhere else found.second,
            )
        }
        if (stale) filter(0)
        // Takes seconds for all of them: before the first search in Latin letters, not during it.
        viewModelScope.launch(worker) { AozoraSearch.prepare(list.works) }
    }

    fun setQuery(query: String) {
        state.update { it.copy(query = query) }
        filter(searchDelayMs)
    }

    fun setIncludeOld(include: Boolean) {
        state.update { it.copy(includeOld = include) }
        filter(0)
    }

    /** Shows only works of [level]; null shows all. */
    fun setLevel(level: DifficultyBand?) {
        state.update { it.copy(level = level) }
        filter(0)
    }

    /** The works to show, and how many more there are at other levels. */
    private fun found(list: AozoraIndex, shown: AozoraUiState): Pair<List<AozoraWork>, Int> {
        val works = AozoraSearch.filter(list.works, shown.query, shown.includeOld, shown.sort, shown.skill)
        val level = shown.level ?: return works to 0
        val ofLevel = works.filter { work -> work.difficulty?.let(DifficultyBand::of) == level }
        return ofLevel to works.size - ofLevel.size
    }

    fun setSort(sort: AozoraSort) {
        state.update { it.copy(sort = sort) }
        filter(0)
    }

    private fun filter(delayMs: Long) {
        val list = index ?: return
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            val current = state.value
            val found = withContext(worker) {
                found(list, current)
            }
            state.update { it.copy(results = found.first, elsewhere = found.second) }
        }
    }

    fun select(work: AozoraWork) {
        if (state.value.download is AozoraDownload.Running) return
        state.update { it.copy(selected = work, download = null) }
    }

    /** Closes the work's details; a download that runs is stopped. */
    fun deselect() {
        downloadJob?.cancel()
        state.update { it.copy(selected = null, download = null) }
    }

    /** Downloads the selected work; it arrives in [downloaded]. */
    fun add() {
        val work = state.value.selected ?: return
        if (state.value.download is AozoraDownload.Running) return
        state.update { it.copy(download = AozoraDownload.Running(null)) }
        downloadJob = viewModelScope.launch {
            try {
                val bytes = source.book(work.file) { done, total ->
                    val progress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else null
                    state.update { if (it.download is AozoraDownload.Running) it.copy(download = AozoraDownload.Running(progress)) else it }
                }
                state.update { it.copy(selected = null, download = null) }
                books.send(AozoraBook(fileName(work), bytes))
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                val reason = (e as? AozoraException)?.reason ?: AozoraException.Reason.NETWORK
                state.update { it.copy(download = AozoraDownload.Failed(reason)) }
            }
        }
    }

    /** Stops the download that runs. */
    fun cancelDownload() {
        downloadJob?.cancel()
        state.update { it.copy(download = null) }
    }

    companion object {
        const val SEARCH_DELAY_MS = 250L

        /** "<title>.txt": the importer names a book without an Aozora header after it. */
        fun fileName(work: AozoraWork): String =
            SharedText.title(work.title, "", "Aozora ${work.id}") + ".txt"

        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                val client = AozoraClient()
                AozoraViewModel(
                    AozoraRepository(File(container.filesDir, "aozora"), client),
                    client,
                    skill = container.skillTracker.estimate.map { it.current }.distinctUntilChanged(),
                )
            }
        }
    }
}
