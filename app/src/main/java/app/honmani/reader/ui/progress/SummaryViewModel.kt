package app.honmani.reader.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.HonmaniApplication
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.stats.FinishedBooks
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.data.stats.ReadingSummaries
import app.honmani.reader.data.stats.ReadingSummary
import app.honmani.reader.data.stats.SummaryPeriod
import app.honmani.reader.data.stats.SummarySpan
import app.honmani.reader.data.stats.TopLookup
import app.honmani.reader.data.time.DayClock
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

/** The reading summary of a month or year, chosen on the screen; never the future. */
@OptIn(ExperimentalCoroutinesApi::class)
class SummaryViewModel(
    private val days: Flow<List<ReadingDayEntity>>,
    private val books: Flow<List<BookEntity>>,
    private val recordedFinished: Flow<List<FinishedBookEntity>>,
    private val newWords: (from: Long, until: Long) -> Flow<Int>,
    private val topLookup: (from: Long, until: Long) -> Flow<TopLookup?>,
    private val learnedWords: (from: Long, until: Long) -> Flow<Int>,
    private val dayClock: DayClock,
) : ViewModel() {
    val today: LocalDate get() = dayClock.today()

    private val _period = MutableStateFlow(SummaryPeriod.of(SummarySpan.MONTH, today))
    val period: StateFlow<SummaryPeriod> = _period.asStateFlow()

    val summary: StateFlow<ReadingSummary?> = _period.flatMapLatest { period ->
        val from = dayClock.start(period.start)
        val until = dayClock.start(period.end)
        val words = combine(newWords(from, until), topLookup(from, until), learnedWords(from, until)) { new, top, learned -> Triple(new, top, learned) }
        combine(days, books, recordedFinished, words) { rows, books, recorded, (new, top, learned) ->
            ReadingSummaries.summarize(
                period = period,
                rows = rows,
                finished = FinishedBooks.merge(books, recorded).map { book -> book.finishedAt?.let(dayClock::date) },
                newWords = new,
                topLookup = top,
                wordsLearned = learned,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun span(span: SummarySpan) {
        _period.value = _period.value.withSpan(span, today)
    }

    fun previous() {
        _period.value = _period.value.previous()
    }

    fun next() {
        if (_period.value.hasNext(today)) _period.value = _period.value.next()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as HonmaniApplication).container
                SummaryViewModel(
                    days = container.readingDao.observeAll(),
                    books = container.bookDao.observeAll(),
                    recordedFinished = container.finishedBookDao.observeAll(),
                    newWords = container.wordDao::observeNewWordCount,
                    topLookup = container.wordDao::observeTopLookup,
                    learnedWords = container.wordDao::observeLearnedCount,
                    dayClock = container.dayClock,
                )
            }
        }
    }
}
