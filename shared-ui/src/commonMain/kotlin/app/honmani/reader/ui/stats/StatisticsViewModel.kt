package app.honmani.reader.ui.stats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.data.difficulty.BookDifficulty
import app.honmani.reader.data.difficulty.GradingState
import app.honmani.reader.data.difficulty.StoredDifficulty
import app.honmani.reader.data.export.CsvExports
import app.honmani.reader.data.export.RefoldExport
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.manga.MangaReadStatus
import app.honmani.reader.data.manga.mangaStatsBookId
import app.honmani.reader.data.review.ReviewOutlook
import app.honmani.reader.data.review.ReviewTotals
import app.honmani.reader.data.review.withNewToday
import app.honmani.reader.data.stats.BookReading
import app.honmani.reader.data.stats.DayTotal
import app.honmani.reader.data.stats.FinishedBook
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.stats.FinishedBooks
import app.honmani.reader.data.stats.PeriodSummary
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.data.stats.ReadingStats
import app.honmani.reader.data.stats.StatsPeriod
import app.honmani.reader.data.stats.WeekValue
import app.honmani.reader.data.time.DayClock
import app.honmani.reader.data.words.BookCoverage
import app.honmani.reader.data.words.UnknownWords
import app.honmani.reader.data.words.WordCounts
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.sharedui.manga.mangaSeriesCover
import app.honmani.reader.sharedui.platform.HonmaniContainer
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the statistics screen shows, for the period picked. */
data class StatisticsUiState(
    val summary: PeriodSummary,
    val today: LocalDate,
    /** Books finished in the period. */
    val booksFinished: Int = 0,
    val chaptersFinished: Int = 0,
    /** Lookups in the period. */
    val lookups: Int = 0,
    /** All time only: how often words are looked up, per week ([ReadingStats.lookupTrend]). */
    val lookupTrend: List<WeekValue> = emptyList(),
    /** Reviews in the period and the time on them. */
    val reviews: ReviewTotals = ReviewTotals(),
    /** What the coming days' reviews hold, whatever the period. */
    val outlook: ReviewOutlook = ReviewOutlook(),
    val words: WordCounts = WordCounts(),
    /** Titles of the books in [PeriodSummary.books], by book id. */
    val titles: Map<Long, String> = emptyMap(),
    /** Their covers, where there is a picture. */
    val covers: Map<Long, File> = emptyMap(),
    /** The books that are in the library and can be opened; not the manga and not what was removed. */
    val openable: Set<Long> = emptySet(),
)

/** One book's statistics, for its sheet in the library. */
data class BookStatistics(
    val reading: BookReading,
    val lookups: Int,
    /** Characters read up to the reading position, and in the whole book if it can be told. */
    val position: Long,
    val bookCharacters: Long?,
    val progress: Float,
    val finishedAt: Long?,
    /** How hard the book is; null until it has been graded (or if it can't be). */
    val difficulty: BookDifficulty? = null,
    /** Whether grading is running or can't run, for when [difficulty] is null. */
    val grading: GradingState = GradingState.IDLE,
    /** The speed (characters per hour) for the time left ([ReadingStats.speedIn]). */
    val readerSpeed: Long? = null,
    /** How much of the book's words the reader knows; null until graded and the vocabulary is estimated. */
    val coverage: BookCoverage? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsViewModel(
    private val days: Flow<List<ReadingDayEntity>>,
    private val bookDays: (bookId: Long) -> Flow<List<ReadingDayEntity>>,
    private val books: Flow<List<BookEntity>>,
    /** Lookups since a time (epoch milliseconds; null: ever). */
    private val lookups: (from: Long?) -> Flow<Int>,
    private val bookLookups: (bookId: Long) -> Flow<Int>,
    /** When words were looked up since a time (epoch milliseconds). */
    private val lookupTimes: (from: Long) -> Flow<List<Long>> = { flowOf(emptyList()) },
    /** Reviews since a time (epoch milliseconds; null: ever). */
    private val reviews: (from: Long?) -> Flow<ReviewTotals> = { flowOf(ReviewTotals()) },
    private val outlook: Flow<ReviewOutlook> = flowOf(ReviewOutlook()),
    private val words: Flow<WordCounts>,
    /** Book grades by content hash. */
    private val grades: Flow<Map<String, StoredDifficulty>> = flowOf(emptyMap()),
    private val grading: Flow<GradingState> = flowOf(GradingState.IDLE),
    /** How much of a book (by content hash) the reader knows. */
    private val coverage: (contentHash: String) -> Flow<BookCoverage?> = { flowOf(null) },
    /** The words of a book (by content hash) the reader does not know yet. */
    private val unknownWords: (contentHash: String) -> Flow<UnknownWords?> = { flowOf(null) },
    /** The same, only those of the chapter ahead of the reading point. */
    private val unknownWordsAhead: (contentHash: String) -> Flow<UnknownWords?> = { flowOf(null) },
    /** "Prepare a book": adds words of a book to review with its sentences; how many are in review. */
    private val prepareBook: suspend (contentHash: String, keys: List<String>) -> Int = { _, _ -> 0 },
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** The hour a day starts at ([DayClock]); 0 is midnight. */
    private val startHour: () -> Int = { 0 },
    /** The current time; also used to wait for the next day to start. */
    private val now: () -> Instant = Instant::now,
    private val today: () -> LocalDate = { DayClock(zone, startHour, { now().toEpochMilli() }).today() },
    /** The day of the last Refold export; null before the first one. */
    private val lastRefoldExport: () -> LocalDate? = { null },
    private val setLastRefoldExport: (LocalDate) -> Unit = {},
    /** Remembers which seconds of which days and books a Refold file held (one transaction). */
    private val markRefoldExported: suspend (List<RefoldExport.Mark>) -> Unit = {},
    /** Finished books removed from the library; they still count as finished. */
    private val recordedFinished: Flow<List<FinishedBookEntity>> = flowOf(emptyList()),
    /** Titles of the manga series, by the id their reading is counted under. */
    private val mangaTitles: Flow<Map<Long, String>> = flowOf(emptyMap()),
    /** When the finished manga chapters were last read; 0 for those only marked as read. */
    private val chaptersRead: Flow<List<Long>> = flowOf(emptyList()),
    /** The covers of books and, by the id their reading is counted under, of manga series. */
    private val bookCover: (BookEntity) -> File? = { null },
    private val mangaCovers: Flow<Map<Long, File>> = flowOf(emptyMap()),
    /** Where the numbers are worked out; tests run it in place. */
    private val work: CoroutineContext = Dispatchers.Default,
) : ViewModel() {
    /** What the Refold export dialog tells: the day of the last export and the rows a new one would hold. */
    data class RefoldInfo(val lastExport: LocalDate?, val newRows: Int)

    /** What came of a Refold export. */
    sealed interface RefoldEvent {
        /** There was no reading to export. */
        data object NoReading : RefoldEvent

        data object Failed : RefoldEvent
    }

    private val _refold = Channel<RefoldEvent>(Channel.BUFFERED)
    val refold: Flow<RefoldEvent> = _refold.receiveAsFlow()

    private val _exported = Channel<Boolean>(Channel.BUFFERED)

    /** Whether each CSV export worked. */
    val exported: Flow<Boolean> = _exported.receiveAsFlow()

    private val _period = MutableStateFlow(StatsPeriod.TODAY)
    val period: StateFlow<StatsPeriod> = _period.asStateFlow()

    private val dayClock = DayClock(zone, startHour, { now().toEpochMilli() })

    /** Today's date, again when the day changes, so a screen left open moves on to the new day. */
    private val day: Flow<LocalDate> = dayClock.days(today)

    /** The lookups and reviews of a period, counted in the database, and the days of the latest ones for the trend. */
    private class PeriodLookups(val period: StatsPeriod, val today: LocalDate, val count: Int, val days: List<LocalDate>, val reviews: ReviewTotals)

    private val periodLookups: Flow<PeriodLookups> =
        combine(_period, day) { period, today -> period to today }.flatMapLatest { (period, today) ->
            val from = firstDay(period, today)?.let(dayClock::start)
            val times = if (period == StatsPeriod.ALL) lookupTimes(dayClock.start(today.minusDays(ReadingStats.TREND_WEEKS * 7L - 1))) else flowOf(emptyList())
            combine(lookups(from), times, reviews(from)) { count, all, reviews -> PeriodLookups(period, today, count, all.map(dayClock::date), reviews) }
        }

    /** The library, and its finished books together with the recorded ones of books removed since. */
    private val libraryBooks: Flow<Pair<List<BookEntity>, List<FinishedBook>>> =
        combine(books, recordedFinished) { books, recorded -> books to FinishedBooks.merge(books, recorded) }

    val uiState: StateFlow<StatisticsUiState?> =
        combine(days, libraryBooks, periodLookups, words, combine(mangaTitles, mangaCovers, chaptersRead, ::Triple)) { days, (books, finished), counted, words, (manga, mangaCovers, chapters) ->
            val period = counted.period
            val today = counted.today
            val from = firstDay(period, today)
            fun inPeriod(millis: Long) = from == null || !dayClock.date(millis).isBefore(from)
            StatisticsUiState(
                summary = ReadingStats.period(days, today, period),
                today = today,
                booksFinished = finished.count { book ->
                    val finishedAt = book.finishedAt
                    if (finishedAt != null) inPeriod(finishedAt) else from == null
                },
                chaptersFinished = chapters.count { it > 0L && inPeriod(it) },
                lookups = counted.count,
                lookupTrend = if (period == StatsPeriod.ALL) ReadingStats.lookupTrend(days, counted.days, today) else emptyList(),
                reviews = counted.reviews,
                words = words,
                titles = manga + books.associate { it.id to it.title },
                covers = mangaCovers + books.mapNotNull { book -> bookCover(book)?.let { book.id to it } },
                openable = books.mapTo(HashSet()) { it.id },
            )
        }.combine(outlook) { state, outlook -> state.copy(outlook = outlook) }.flowOn(work).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun firstDay(period: StatsPeriod, today: LocalDate): LocalDate? = when (period) {
        StatsPeriod.TODAY -> today
        StatsPeriod.WEEK -> today.minusDays(6)
        StatsPeriod.MONTH -> today.minusDays(ReadingStats.MONTH_DAYS - 1L)
        StatsPeriod.ALL -> null
    }

    /** Hands the reading of every day, all books together, to [save] as a CSV file; false from it: cancelled. */
    fun exportCsv(save: suspend (csv: String) -> Boolean) {
        viewModelScope.launch {
            val worked = try {
                val totals = days.first().groupBy { LocalDate.parse(it.day) }.map { (day, rows) ->
                    DayTotal(day, rows.sumOf { it.seconds }, rows.sumOf { it.characters })
                }
                if (!save(CsvExports.reading(totals))) return@launch
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.stats", "CSV export failed", e)
                false
            }
            _exported.send(worked)
        }
    }

    private suspend fun refoldFile(again: Boolean): RefoldExport.Result {
        val titles = mangaTitles.first() + books.first().associate { it.id to it.title }
        return RefoldExport.build(days = days.first(), titles = titles, again = again)
    }

    /** What the next Refold export would hold. */
    suspend fun refoldInfo(): RefoldInfo = RefoldInfo(lastRefoldExport(), refoldFile(again = false).rows)

    /**
     * Shares the reading per day and book as a CSV file for Refold: what it has not seen yet, or with
     * [again] everything (Refold adds it to what it has, so only for a new account). [share] hands the file over
     * and says whether it did; a cancelled one leaves the reading for the next export.
     */
    fun exportRefold(again: Boolean, share: suspend (name: String, csv: String) -> Boolean) {
        viewModelScope.launch {
            val event = try {
                val file = refoldFile(again)
                if (file.rows == 0) {
                    RefoldEvent.NoReading
                } else {
                    val today = RefoldExport.today(now(), zone(), startHour())
                    val name = "honmani-refold-$today.csv"
                    if (!share(name, file.csv)) return@launch
                    // The share sheet reports nothing back: the export counts as done once it is offered.
                    // Only the seconds the file was built from are marked, so reading added meanwhile stays new.
                    markRefoldExported(file.marks)
                    setLastRefoldExport(today)
                    return@launch
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logWarning("Honmani.stats", "Refold export failed", e)
                RefoldEvent.Failed
            }
            _refold.send(event)
        }
    }

    fun setPeriod(period: StatsPeriod) {
        _period.value = period
    }

    /** Statistics of book [bookId]; nothing while the book isn't in the library. */
    fun book(bookId: Long): Flow<BookStatistics?> =
        combine(
            bookDays(bookId),
            books,
            bookLookups(bookId),
            combine(grades, grading) { grades, grading -> grades to grading },
            this.days,
        ) { days, books, lookups, (grades, grading), allDays ->
            val book = books.firstOrNull { it.id == bookId } ?: return@combine null
            BookStatistics(
                reading = ReadingStats.book(days),
                lookups = lookups,
                position = book.characters,
                // ttu's progress is the share of characters read, so the whole book follows.
                bookCharacters = if (book.progress > 0.01f && book.characters > 0) {
                    (book.characters / book.progress).toLong()
                } else {
                    null
                },
                progress = book.progress,
                finishedAt = book.finishedAt,
                // Score 0: too little text to grade.
                difficulty = grades[book.contentHash]?.difficulty?.takeIf { it.score > 0 },
                grading = grading,
                readerSpeed = ReadingStats.speedIn(days, allDays, today()),
            )
        }.combine(
            books.map { all -> all.firstOrNull { it.id == bookId }?.contentHash }
                .distinctUntilChanged()
                .flatMapLatest { hash -> hash?.let(coverage) ?: flowOf(null) },
        ) { statistics, coverage -> statistics?.copy(coverage = coverage) }

    /** The words of the book with [contentHash] the reader does not know yet; null before they can be told. */
    fun unknownWords(contentHash: String): Flow<UnknownWords?> = unknownWords.invoke(contentHash)

    /** Like [unknownWords], only the words of the chapter ahead of the reading point. */
    fun unknownWordsAhead(contentHash: String): Flow<UnknownWords?> = unknownWordsAhead.invoke(contentHash)

    /** Whether the list of unknown words shows the next chapter's, not the whole book's; kept while the screen lives. */
    var unknownWordsOfChapter by mutableStateOf(false)

    /** Adds [keys], words of the book with [contentHash], to Learning and review; [done] gets how many are in review. */
    fun prepare(contentHash: String, keys: List<String>, done: (Int) -> Unit) {
        viewModelScope.launch { done(prepareBook(contentHash, keys)) }
    }

    companion object {
        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                StatisticsViewModel(
                    days = container.readingDao.observeAll(),
                    bookDays = container.readingDao::observeBook,
                    books = container.bookDao.observeAll(),
                    lookups = container.wordRepository::lookupCount,
                    bookLookups = container.wordRepository::bookLookupCount,
                    lookupTimes = container.wordRepository::lookupTimes,
                    reviews = container.reviewRepository::observeTotals,
                    outlook = combine(
                        container.reviewRepository.observeOutlook(),
                        container.reviewRepository.observeNewAvailable(container.reviewSettings.newPerDay),
                    ) { outlook, new -> outlook.copy(perDay = outlook.perDay.withNewToday(new)) },
                    words = container.wordRepository.counts,
                    grades = container.difficultyStore.grades,
                    grading = container.bookGrader.state,
                    coverage = container::bookCoverage,
                    unknownWords = container::unknownWords,
                    unknownWordsAhead = container::unknownWordsAhead,
                    prepareBook = { hash, keys -> container.bookDao.findByHash(hash)?.let { container.prepareBook(it, keys) } ?: 0 },
                    startHour = { container.daySettings.startHour.value },
                    lastRefoldExport = { container.refoldExportSettings.lastExport },
                    setLastRefoldExport = container.refoldExportSettings::setLastExport,
                    markRefoldExported = container.readingDao::markRefoldExported,
                    recordedFinished = container.finishedBookDao.observeAll(),
                    mangaTitles = container.mangaLibraryStore.state.map { manga -> manga.series.associate { mangaStatsBookId(it.seriesId) to it.title } },
                    chaptersRead = container.mangaLibraryStore.state.map { manga -> manga.chapters.filter { it.status == MangaReadStatus.COMPLETED }.map { it.readAt } },
                    bookCover = container.bookImporter::coverFile,
                    mangaCovers = container.mangaLibraryStore.let { store ->
                        val folder = store.storeFile.parentFile ?: File(".")
                        store.state.map { manga -> manga.series.mapNotNull { series -> mangaSeriesCover(series, folder)?.let { mangaStatsBookId(series.seriesId) to it } }.toMap() }
                    },
                )
            }
        }
    }
}
