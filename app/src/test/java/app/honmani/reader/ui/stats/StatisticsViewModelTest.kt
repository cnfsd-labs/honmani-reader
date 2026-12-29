package app.honmani.reader.ui.stats

import app.honmani.reader.ui.OwnedViewModels
import app.honmani.reader.data.export.RefoldExport
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.data.stats.StatsPeriod
import app.honmani.reader.data.words.WordCounts
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.EmptyCoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsViewModelTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private var today = LocalDate.of(2026, 10, 19)

    /** The fake clock: 23:00 on [today] in [zone]; the tests move it with the virtual time. */
    private var clock = LocalDate.of(2026, 10, 19).atTime(23, 0).atZone(zone).toInstant()

    /** Lookups in the database (times), as the statistics query counts them. */
    private val lookupTimes = MutableStateFlow(listOf<Long>())

    private val owned = OwnedViewModels()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        owned.end()
        Dispatchers.resetMain()
    }

    private fun viewModel(
        days: List<ReadingDayEntity> = emptyList(),
        books: List<BookEntity> = emptyList(),
        recorded: List<FinishedBookEntity> = emptyList(),
        markRefoldExported: suspend (List<RefoldExport.Mark>) -> Unit = {},
        mangaTitles: Map<Long, String> = emptyMap(),
        chaptersRead: List<Long> = emptyList(),
    ) = owned keep StatisticsViewModel(
        days = flowOf(days),
        bookDays = { flowOf(emptyList()) },
        books = flowOf(books),
        recordedFinished = flowOf(recorded),
        lookups = { from -> lookupTimes.map { times -> times.count { from == null || it >= from } } },
        bookLookups = { flowOf(0) },
        words = flowOf(WordCounts()),
        today = { today },
        zone = { zone },
        now = { clock },
        markRefoldExported = markRefoldExported,
        mangaTitles = flowOf(mangaTitles),
        chaptersRead = flowOf(chaptersRead),
        work = EmptyCoroutineContext,
    )

    private fun millis(date: LocalDate, hour: Int) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    @Test
    fun finishedChaptersCountOnTheDayTheyWereRead_notThoseOnlyMarked() = runTest {
        val viewModel = viewModel(chaptersRead = listOf(millis(today, 9), millis(today.minusDays(2), 9), millis(today.minusDays(40), 9), 0L))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        suspend fun finished(period: StatsPeriod): Int {
            viewModel.setPeriod(period)
            return viewModel.uiState.filterNotNull().first { it.summary.period == period }.chaptersFinished
        }

        assertEquals(3, finished(StatsPeriod.ALL))
        assertEquals(2, finished(StatsPeriod.WEEK))
        assertEquals(1, finished(StatsPeriod.TODAY))
    }

    @Test
    fun booksFinishedCountsRemovedBooksToo_butNotTwice() = runTest {
        fun book(hash: String, finishedAt: Long?, progress: Float = 0f) =
            BookEntity(contentHash = hash, title = hash, format = BookFormat.EPUB, fileName = "$hash.epub", addedAt = 0, finishedAt = finishedAt, progress = progress)
        val viewModel = viewModel(
            books = listOf(book("a", millis(today, 9)), book("b", null, progress = 1f)),
            // "a" was removed and added again; "c" and "d" are gone, "d" long ago.
            recorded = listOf(
                FinishedBookEntity("a", "a", millis(today.minusDays(3), 9)),
                FinishedBookEntity("c", "c", millis(today.minusDays(2), 9)),
                FinishedBookEntity("d", "d", millis(today.minusDays(40), 9)),
            ),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        suspend fun finished(period: StatsPeriod): Int {
            viewModel.setPeriod(period)
            return viewModel.uiState.filterNotNull().first { it.summary.period == period }.booksFinished
        }

        assertEquals(4, finished(StatsPeriod.ALL))
        assertEquals(2, finished(StatsPeriod.WEEK))
        assertEquals(0, finished(StatsPeriod.TODAY))
    }

    @Test
    fun mangaHasItsTitle() = runTest {
        val viewModel = viewModel(days = listOf(ReadingDayEntity(-5_000_000_000, today.toString(), seconds = 60)), mangaTitles = mapOf(-5_000_000_000 to "よつばと！"))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        val state = viewModel.uiState.filterNotNull().first()
        assertEquals(listOf("よつばと！"), state.summary.books.map { state.titles[it.first] })
    }

    @Test
    fun lookupsAreCountedFromTheStartOfThePeriod() = runTest {
        lookupTimes.value = listOf(
            millis(today.minusDays(30), 12),
            millis(today.minusDays(6), 0),
            millis(today.minusDays(1), 23),
            millis(today, 0),
            millis(today, 9),
        )
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        suspend fun lookups(period: StatsPeriod): Int {
            viewModel.setPeriod(period)
            // The period's state, which carries the period's own count (never the previous one's).
            return viewModel.uiState.filterNotNull().first { it.summary.period == period }.lookups
        }
        assertEquals(2, lookups(StatsPeriod.TODAY))
        assertEquals(4, lookups(StatsPeriod.WEEK))
        assertEquals(5, lookups(StatsPeriod.ALL))

        // A new lookup shows at once.
        lookupTimes.value += millis(today, 10)
        assertEquals(6, viewModel.uiState.filterNotNull().first { it.lookups != 5 }.lookups)
    }

    @Test
    fun timeWithAudioIsShownPerPeriod() = runTest {
        val viewModel = viewModel(
            days = listOf(
                ReadingDayEntity(1, today.toString(), seconds = 600, listenSeconds = 200),
                ReadingDayEntity(1, today.minusDays(2).toString(), seconds = 900, listenSeconds = 900),
                ReadingDayEntity(2, today.minusDays(30).toString(), seconds = 300),
            ),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

        suspend fun listened(period: StatsPeriod): Long {
            viewModel.setPeriod(period)
            return viewModel.uiState.filterNotNull().first { it.summary.period == period }.summary.listenSeconds
        }

        assertEquals(200L, listened(StatsPeriod.TODAY))
        assertEquals(1_100L, listened(StatsPeriod.WEEK))
        assertEquals(1_100L, listened(StatsPeriod.ALL))
    }

    @Test
    fun todayMovesOnAtMidnightForReadingAndLookupsAlike() = runTest {
        lookupTimes.value = listOf(millis(today, 21))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(1, viewModel.uiState.filterNotNull().first().lookups)

        // The clock passes midnight while the screen is open: yesterday's lookup drops out.
        today = today.plusDays(1)
        clock = clock.plusSeconds(3600)
        testScheduler.advanceTimeBy(3_600_000L + 1_000L)
        testScheduler.runCurrent()

        assertEquals(0, viewModel.uiState.value?.lookups)
    }

    @Test
    fun aNewTimeZoneOrDayStartMovesTodayOnWithinAMinute() = runTest {
        lookupTimes.value = listOf(millis(today, 21))
        val viewModel = viewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(1, viewModel.uiState.filterNotNull().first().lookups)

        // An hour before midnight here, but the day changed (the phone moved east): no waiting for midnight.
        today = today.plusDays(1)
        clock = clock.plusSeconds(61)
        testScheduler.advanceTimeBy(61_000L)
        testScheduler.runCurrent()

        assertEquals(0, viewModel.uiState.value?.lookups)
    }

    @Test
    fun theCsvHasOneRowPerDayWithAllBooksAdded() = runTest {
        var written = ""
        val viewModel = viewModel(
            days = listOf(
                ReadingDayEntity(bookId = 1, day = "2026-10-18", seconds = 600, characters = 1000),
                ReadingDayEntity(bookId = 2, day = "2026-10-18", seconds = 600, characters = 2000),
                ReadingDayEntity(bookId = 1, day = "2026-10-19", seconds = 60, characters = 10),
            ),
        )

        viewModel.exportCsv { written = it; true }

        assertEquals(true, viewModel.exported.first())
        assertEquals(
            "date,seconds,characters,characters_per_hour\r\n2026-10-18,1200,3000,9000\r\n2026-10-19,60,10,600\r\n",
            written,
        )
    }

    @Test
    fun aFailedCsvExportIsReported() = runTest {
        val viewModel = viewModel()

        viewModel.exportCsv { throw java.io.IOException("full") }

        assertEquals(false, viewModel.exported.first())
    }

    @Test
    fun aRefoldExportMarksTheSecondsItsFileWasBuiltFrom() = runTest {
        val marked = mutableListOf<RefoldExport.Mark>()
        val written = mutableListOf<String>()
        val model = viewModel(
            days = listOf(ReadingDayEntity(1, today.toString(), seconds = 600, refoldSeconds = 240)),
            markRefoldExported = { marked += it },
        )
        assertEquals(1, model.refoldInfo().newRows)

        var name = ""
        model.exportRefold(again = false) { file, csv -> name = file; written += csv; true }
        testScheduler.runCurrent()

        assertEquals("honmani-refold-$today.csv", name)
        assertEquals(true, written.single().contains(",$today,360000,"))
        assertEquals(listOf(RefoldExport.Mark(1, today.toString(), 600)), marked)
    }

    @Test
    fun aRefoldExportWithListeningMarksBothParts() = runTest {
        val marked = mutableListOf<RefoldExport.Mark>()
        val written = mutableListOf<String>()
        val model = viewModel(
            days = listOf(ReadingDayEntity(1, today.toString(), seconds = 600, listenSeconds = 200, refoldSeconds = 240)),
            markRefoldExported = { marked += it },
        )
        assertEquals(2, model.refoldInfo().newRows)

        model.exportRefold(again = false) { _, csv -> written += csv; true }
        testScheduler.runCurrent()

        // 400 s without audio, 240 of them sent before: 160 s as 20101; all 200 s of audio as 10101.
        assertEquals(true, written.single().contains("20101,ja,$today,160000,"))
        assertEquals(true, written.single().contains("10101,ja,$today,200000,"))
        assertEquals(listOf(RefoldExport.Mark(1, today.toString(), 400, listenSeconds = 200)), marked)
    }

    @Test
    fun aRefoldExportWithNothingNewWritesAndMarksNothing() = runTest {
        val marked = mutableListOf<RefoldExport.Mark>()
        val model = viewModel(
            days = listOf(ReadingDayEntity(1, today.toString(), seconds = 600, refoldSeconds = 600)),
            markRefoldExported = { marked += it },
        )
        assertEquals(0, model.refoldInfo().newRows)

        model.exportRefold(again = false) { _, _ -> error("no file") }

        assertEquals(StatisticsViewModel.RefoldEvent.NoReading, model.refold.first())
        assertEquals(emptyList<RefoldExport.Mark>(), marked)
    }

    @Test
    fun aCancelledRefoldExportLeavesTheReadingForTheNextOne() = runTest {
        val marked = mutableListOf<RefoldExport.Mark>()
        val model = viewModel(
            days = listOf(ReadingDayEntity(1, today.toString(), seconds = 600)),
            markRefoldExported = { marked += it },
        )

        model.exportRefold(again = false) { _, _ -> false }
        testScheduler.runCurrent()

        assertEquals(emptyList<RefoldExport.Mark>(), marked)
        assertEquals(1, model.refoldInfo().newRows)
    }
}
