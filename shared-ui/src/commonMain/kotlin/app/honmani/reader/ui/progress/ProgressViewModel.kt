package app.honmani.reader.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.honmani.reader.anki.AnkiSettings
import app.honmani.reader.data.difficulty.StoredDifficulty
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.review.ReviewSummary
import app.honmani.reader.data.review.withNewToday
import app.honmani.reader.data.stats.DayTotal
import app.honmani.reader.data.stats.FinishedBookEntity
import app.honmani.reader.data.stats.FinishedBooks
import app.honmani.reader.data.stats.GoalProgress
import app.honmani.reader.data.stats.LevelMoment
import app.honmani.reader.data.stats.LevelMoments
import app.honmani.reader.data.stats.LevelPace
import app.honmani.reader.data.stats.Milestone
import app.honmani.reader.data.stats.MilestoneStore
import app.honmani.reader.data.stats.PersonalRecords
import app.honmani.reader.data.stats.Progression
import app.honmani.reader.data.stats.ProgressionData
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.data.stats.ReadingGoal
import app.honmani.reader.data.stats.ReadingLevel
import app.honmani.reader.data.stats.Skill
import app.honmani.reader.data.stats.SkillEstimate
import app.honmani.reader.data.stats.SkillTracker
import app.honmani.reader.data.stats.WeekRecap
import app.honmani.reader.data.stats.perBookAndDay
import app.honmani.reader.data.time.DayClock
import app.honmani.reader.data.words.WordKnowledge
import app.honmani.reader.data.words.WordProgress
import app.honmani.reader.sharedui.platform.HonmaniContainer
import java.time.LocalDate
import java.time.ZoneId
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

/** Everything the progress screen shows. */
data class ProgressUiState(
    val level: ReadingLevel,
    /** The last 7 days against the 7 before. */
    val recap: WeekRecap,
    /** The reader's bests; null until a day has been read. */
    val records: PersonalRecords?,
    /** An estimate of the days to the next level at the recent pace; null while there is too little reading to say. */
    val paceDays: Int?,
    /** The minutes of reading to the next level where less than an hour is left; said instead of [paceDays]. */
    val paceMinutes: Int? = null,
    /** Every milestone, in [Progression.TIERS] order. */
    val milestones: List<Milestone>,
    val next: List<Milestone>,
    val anyReading: Boolean,
    val skill: SkillEstimate = SkillEstimate(null, emptyList(), 0),
    /** Unfinished books that fit the reader's skill, best first. */
    val fitting: List<FittingBook> = emptyList(),
    /** Seconds read per day, all books together, for the year calendar. */
    val calendar: Map<LocalDate, Long> = emptyMap(),
    val today: LocalDate = DayClock().today(),
    val reviews: ReviewSummary = ReviewSummary(),
    /** Today against the daily reading goal; null while the goal is off. */
    val goal: GoalProgress? = null,
) {
    /** Before the first page read there is no skill to show, only an empty card. */
    val skillKnown: Boolean get() = anyReading || skill.current != null || fitting.isNotEmpty()
}

private data class Library(
    val books: List<BookEntity>,
    val grades: Map<String, StoredDifficulty>,
    val skill: SkillEstimate,
    val reviews: ReviewSummary,
    val goalMinutes: Int?,
    val recorded: List<FinishedBookEntity>,
)

data class FittingBook(val id: Long, val title: String, val difficulty: Int)

class ProgressViewModel(
    private val days: Flow<List<ReadingDayEntity>>,
    private val books: Flow<List<BookEntity>>,
    private val wordsLearned: Flow<Int>,
    /** Null while Anki is not used. */
    private val ankiCards: Flow<Int?>,
    private val store: MilestoneStore,
    /** Book grades by content hash. */
    private val grades: Flow<Map<String, StoredDifficulty>> = flowOf(emptyMap()),
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** The hour a day starts at ([DayClock]); 0 is midnight. */
    private val startHour: () -> Int = { 0 },
    private val now: () -> Long = System::currentTimeMillis,
    private val today: () -> LocalDate = { DayClock(zone, startHour, now).today() },
    /** The skill; by default from speed alone (no words read). */
    private val skill: Flow<SkillEstimate> = SkillTracker(days, books, grades, flowOf(WordKnowledge.EMPTY), today = today).estimate,
    private val reviews: Flow<ReviewSummary> = flowOf(ReviewSummary()),
    /** The daily reading goal in minutes; null while it is off. */
    private val goalMinutes: Flow<Int?> = flowOf(null),
    /** Finished books removed from the library; they still count as finished. */
    private val recordedFinished: Flow<List<FinishedBookEntity>> = flowOf(emptyList()),
    /** Where the numbers are worked out; tests run it in place. */
    private val work: CoroutineContext = Dispatchers.Default,
) : ViewModel() {
    private val library = combine(books, grades, skill, combine(reviews, goalMinutes, ::Pair), recordedFinished) { books, grades, skill, (reviews, goal), recorded ->
        Library(books, grades, skill, reviews, goal, recorded)
    }

    /** Today, again when the day changes (midnight, a new time zone or start hour) while the screen is open. */
    private val day = DayClock(zone, startHour, now).days(today)

    val uiState: StateFlow<ProgressUiState?> =
        combine(days, library, combine(wordsLearned, ankiCards, day, ::Triple), store.seen) { rows, (books, grades, skill, reviews, goalMinutes, recorded), (learned, anki, today), seen ->
            val dayClock = DayClock(zone, startHour, now)
            val data = ProgressionData(
                days = rows.perBookAndDay().map { DayTotal(LocalDate.parse(it.day), it.seconds, it.characters) },
                finished = FinishedBooks.merge(books, recorded).map { book ->
                    book.finishedAt?.let(dayClock::date)
                },
                wordsLearned = learned,
                ankiCards = anki,
            )
            val milestones = Progression.milestones(data, seen, today)
            val level = Progression.level(rows.sumOf { it.characters })
            val scores = books.mapNotNull { book ->
                grades[book.contentHash]?.difficulty?.score?.takeIf { it > 0 }?.let { book to it }
            }
            val unfinished = scores.filter { (book, _) -> book.finishedAt == null && book.progress < 1f && !book.hidden }
            ProgressUiState(
                level = level,
                recap = WeekRecap.of(rows, today),
                records = PersonalRecords.of(rows, today),
                paceDays = LevelPace.daysToNext(rows, today, level.nextLevelAt - level.characters),
                paceMinutes = LevelPace.minutesToNext(rows, today, level.nextLevelAt - level.characters),
                milestones = milestones,
                next = Progression.next(milestones),
                anyReading = rows.any { it.seconds > 0 || it.characters > 0 },
                skill = skill,
                reviews = reviews,
                goal = goalMinutes?.let { ReadingGoal.progress(rows, today, it) },
                calendar = rows.groupBy { LocalDate.parse(it.day) }.mapValues { (_, list) -> list.sumOf { it.seconds } },
                today = today,
                fitting = skill.current?.let { current ->
                    val titles = unfinished.associate { (book, score) -> book.id to (book.title to score) }
                    Skill.fitting(unfinished.map { (book, score) -> book.id to score }, current)
                        .map { id -> titles.getValue(id).let { (title, score) -> FittingBook(id, title, score) } }
                }.orEmpty(),
            )
        }
            .flowOn(work)
            .onEach { state ->
                store.record(state.milestones.filter { it.reached }.map { it.id }, state.today)
                // The first run (or a fresh restore) takes the level as known, silently.
                LevelMoments.decide(store.celebratedLevel.value, state.level.level).remember?.let(store::setCelebratedLevel)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Milestones reached since the library last showed them, in [Progression.TIERS] order. */
    val pending: StateFlow<List<Milestone>> =
        combine(uiState, store.pending) { state, pending ->
            state?.milestones?.filter { it.id in pending }.orEmpty()
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun shown(milestones: List<Milestone>) = store.shown(milestones.map { it.id })

    /** A level reached since the last one announced, for the library's banner. */
    val levelMoment: StateFlow<LevelMoment?> =
        combine(uiState, store.celebratedLevel) { state, celebrated ->
            state?.let { LevelMoments.decide(celebrated, it.level.level).announce }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun levelCelebrated(level: Int) = store.setCelebratedLevel(level)

    companion object {
        fun factory(container: HonmaniContainer) = viewModelFactory {
            initializer {
                ProgressViewModel(
                    days = container.readingDao.observeAll(),
                    books = container.bookDao.observeAll(),
                    // Looked-up words that became known, by reading or by hand.
                    wordsLearned = container.wordKnowledge.map { knowledge ->
                        knowledge.progress.values.count { it.steps >= WordProgress.KNOWN }
                    },
                    // A card once added keeps its milestone, also with Anki switched off since.
                    ankiCards = combine(container.wordRepository.ankiCards, container.ankiSettings.enabledChoice) { cards, choice ->
                        cards.takeIf { it > 0 || AnkiSettings.isEnabled(choice, installed = choice == null && container.ankiApi.packageName() != null) }
                    }.flowOn(Dispatchers.IO),
                    recordedFinished = container.finishedBookDao.observeAll(),
                    store = container.milestoneStore,
                    grades = container.difficultyStore.grades,
                    skill = container.skillTracker.estimate,
                    startHour = { container.daySettings.startHour.value },
                    reviews = combine(
                        container.reviewRepository.observeSummary(),
                        container.reviewRepository.observeDueToday(container.reviewSettings.reviewsPerDay),
                        // The new ones too, as on the Words tab: one number everywhere.
                        container.reviewRepository.observeNewAvailable(container.reviewSettings.newPerDay),
                    ) { summary, due, new -> summary.copy(due = due.size + new, forecast = summary.forecast.withNewToday(new), month = summary.month.withNewToday(new)) },
                    goalMinutes = container.readingGoalSettings.goalMinutes,
                )
            }
        }
    }
}
