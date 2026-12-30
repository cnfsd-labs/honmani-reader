package app.honmani.reader.data.review

import app.honmani.reader.anki.AnkiPackage
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.decks.DeckCard
import app.honmani.reader.data.decks.DeckStore
import app.honmani.reader.data.decks.StudyDeck
import app.honmani.reader.data.settings.NewOrder
import app.honmani.reader.data.time.DayClock
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordKey
import app.honmani.reader.data.words.WordLookupEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordScheduler
import app.honmani.reader.data.words.WordScore
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.platform.inWriteTransaction
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge

/** A new card, or a Learning word that could become one ([card] null). */
class NewCandidate(val wordId: Long, val expression: String, val card: CardWithWord?)

/** [candidates] by [score] of their word, highest first; equal ones keep their order. */
fun orderNew(candidates: List<NewCandidate>, score: (String) -> Double): List<NewCandidate> =
    candidates.map { it to score(it.expression) }.sortedByDescending { it.second }.map { it.first }

/** One of each list in turn until all are used up. */
fun <T> takeTurns(lists: List<List<T>>): List<T> =
    (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }

/**
 * New words for today: [available] within the day's limit ([again] of them passed once and asked a second time),
 * and [held] ones that wait for the next days.
 */
data class NewWords(val available: Int, val held: Int, val again: Int = 0)

/** How far the reader is with a deck of [total] words: [known], in review ([learning]) and still [waiting]. */
data class DeckStanding(val known: Int, val learning: Int, val waiting: Int, val total: Int)

/** Keeps the raised limit of new words: the day's start and the limit. */
class RaisedLimit(val load: () -> Pair<Long, Int> = { 0L to 0 }, val save: (Pair<Long, Int>) -> Unit = {})

/** Keeps which new words were passed once ([ReviewSession.newTwice]): the day's start and the words' ids. */
class KeptPasses(val load: () -> Pair<Long, Set<Long>> = { 0L to emptySet() }, val save: (Pair<Long, Set<Long>>) -> Unit = {})

/** What it takes to take back a review: the card as it was and the log row written. */
class ReviewUndo(val before: ReviewCardEntity, val logId: Long)

/**
 * Reviews of saved words: the queue, grading with undo, the controls on a card and the evidence
 * from reading and lookups ([ReviewRules]). No UI yet. A [zone] provider makes "today" follow the
 * device's current zone.
 */
class ReviewRepository(
    private val database: HonmaniDatabase,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    /** The hour a day starts at ([app.honmani.reader.data.time.DayClock]); 0 is midnight. */
    private val startHour: () -> Int = { 0 },
    /** How relevant a word (by how it is written) is to the book being read ([Relevance]); null without one. */
    private val relevance: suspend () -> ((String) -> Double)? = { null },
    /** The Anki decks added to Honmani, whose words wait to be started here; null: none. */
    private val decks: DeckStore? = null,
    /** Whether only starred words become new cards ([app.honmani.reader.data.settings.ReviewSettings.newStarredOnly]). */
    private val starredOnly: StateFlow<Boolean> = MutableStateFlow(false),
    /** Where [learnMoreToday]'s limit is kept over a restart. */
    private val keptRaise: RaisedLimit = RaisedLimit(),
    /** Where [passedOnce] is kept over a restart. */
    private val keptPasses: KeptPasses = KeptPasses(),
    /** Whether the reader's own words or those of the decks come first ([NewOrder]). */
    private val newOrder: () -> NewOrder = { NewOrder.TURNS },
    /** Intervals vary a little ([ReviewRules.spreadInterval]). */
    private val spread: Boolean = false,
    /** What the intervals are worked out from ([app.honmani.reader.data.settings.ReviewSettings.schedule]). */
    private val schedule: () -> ReviewSchedule = { ReviewSchedule.STANDARD },
    /** Called after each answer ([record]). */
    private val onAnswer: () -> Unit = {},
) {
    private val dao = database.reviewDao()
    private val words = database.wordDao()

    /** The limit of new words the reader raised for one day ([learnMoreToday]): the day's start and the limit. */
    private val raised = MutableStateFlow(keptRaise.load())

    private val passes = MutableStateFlow(keptPasses.load())

    /** New words passed once today and still to be asked a second time, or asked since. */
    fun passedOnce(): Set<Long> = passes.value.takeIf { it.first == ReviewRules.startOfDay(now(), zone(), startHour = startHour()) }?.second.orEmpty()

    fun keepPassedOnce(wordIds: Set<Long>) {
        passes.value = ReviewRules.startOfDay(now(), zone(), startHour = startHour()) to wordIds.toSet()
        keptPasses.save(passes.value)
    }

    private fun limitOn(dayStart: Long, newPerDay: Int, raised: Pair<Long, Int>) =
        if (raised.first == dayStart) maxOf(newPerDay, raised.second) else newPerDay

    /** How many new words today still allows: [newPerDay], or more after [learnMoreToday], less those done. */
    suspend fun newLeftToday(newPerDay: Int): Int =
        maxOf(limitOn(ReviewRules.startOfDay(now(), zone(), startHour = startHour()), newPerDay, raised.value) - newWordsToday(), 0)

    /** Allows [count] new words more than today's limit still leaves; tomorrow the limit is [newPerDay] again. */
    suspend fun learnMoreToday(newPerDay: Int, count: Int) {
        raised.value = ReviewRules.startOfDay(now(), zone(), startHour = startHour()) to newWordsToday() + newLeftToday(newPerDay) + count
        keptRaise.save(raised.value)
    }

    /**
     * Cards due today (before the start of the next day), not buried, cut to [perDay] reviews a
     * day ([ReviewLimit]), most overdue first; again when the next day starts.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDueToday(perDay: Flow<Int>): Flow<List<ReviewWord>> = combine(perDay, dayStarts(), ::Pair).flatMapLatest { (limit, dayStart) ->
        val time = now()
        combine(
            dao.observeDueWords(ReviewRules.dueCutoff(time, zone(), startHour()), time, schedule().retireAfter),
            dao.observeReviewedSince(dayStart),
        ) { due, done -> ReviewLimit.apply(due, { it.id }, limit, done) }
    }

    /**
     * When today started, again whenever that changes: at the next day, and within a minute of a new time zone, start
     * hour or a computer waking up, so a screen left open moves on to the new day. Also when words begin or stop to retire.
     */
    private fun dayStarts(): Flow<Long> = flow {
        while (true) {
            emit(ReviewRules.startOfDay(now(), zone(), startHour = startHour()) to schedule().retireAfter)
            delay((ReviewRules.startOfDay(now(), zone(), 1, startHour()) - now()).coerceIn(1_000L, 60_000L))
        }
    }.distinctUntilChanged().map { it.first }

    /** The words with a card due today within the limit, once. */
    suspend fun dueToday(perDay: Int): List<ReviewWord> {
        val time = now()
        val due = dao.dueWords(ReviewRules.dueCutoff(time, zone(), startHour()), time, schedule().retireAfter)
        return ReviewLimit.apply(due, { it.id }, perDay, dao.reviewedSince(ReviewRules.startOfDay(time, zone(), startHour = startHour())))
    }

    /** How the words due today are written (the book marks them). */
    suspend fun dueExpressions(perDay: Int): Set<String> = dueToday(perDay).mapTo(HashSet()) { it.expression }

    /** In how many days the next card is due, 1 for tomorrow; null if none is within a year. */
    suspend fun daysToNextReview(): Int? {
        val time = now()
        val until = ReviewRules.startOfDay(time, zone(), 365, startHour())
        val next = dao.observeDueTimes(until, schedule().retireAfter).first().filter { it >= ReviewRules.dueCutoff(time, zone(), startHour()) }.minOrNull() ?: return null
        return (1..365).firstOrNull { next < ReviewRules.startOfDay(time, zone(), it + 1, startHour()) }
    }

    suspend fun dueCount(): Int = now().let { dao.dueCount(ReviewRules.dueCutoff(it, zone(), startHour()), it, schedule().retireAfter) }

    /** Due cards, most overdue first. A card graded Again in a session comes back after 10 minutes: ask again then. */
    suspend fun dueCards(limit: Int): List<CardWithWord> =
        now().let { dao.dueCards(ReviewRules.dueCutoff(it, zone(), startHour()), it, limit, schedule().retireAfter) }

    /** The due cards a session starts with: [dueCards] cut to [perDay] reviews a day ([ReviewLimit]). */
    suspend fun dueCardsToday(perDay: Int): List<CardWithWord> {
        val all = dueCards(Int.MAX_VALUE)
        if (perDay == ReviewLimit.NO_LIMIT) return all
        return ReviewLimit.apply(all, { it.word.id }, perDay, dao.reviewedSince(ReviewRules.startOfDay(now(), zone(), startHour = startHour())))
    }

    /** The size of [dueCardsToday], counted in the database without loading the cards ([ReviewLimit.apply]'s rule). */
    suspend fun dueCountToday(perDay: Int): Int {
        val time = now()
        val cutoff = ReviewRules.dueCutoff(time, zone(), startHour())
        val due = dao.dueCount(cutoff, time, schedule().retireAfter)
        if (perDay == ReviewLimit.NO_LIMIT) return due
        val from = ReviewRules.startOfDay(time, zone(), startHour = startHour())
        val reviewedToday = dao.dueCountReviewedSince(cutoff, time, from, schedule().retireAfter)
        val room = (perDay - dao.carriedReviewCountSince(from)).coerceAtLeast(0)
        return reviewedToday + minOf(room, due - reviewedToday)
    }

    /** Cards due today that [perDay] keeps for later ([dueCount] beyond [dueCountToday]); 0 without a limit. */
    suspend fun heldBackToday(perDay: Int): Int =
        if (perDay == ReviewLimit.NO_LIMIT) 0 else (dueCount() - dueCountToday(perDay)).coerceAtLeast(0)

    /**
     * Reviews a session tomorrow opens with, new words aside: the cards due by the end of the next
     * local day (those buried until then included), at most [perDay].
     */
    suspend fun dueTomorrow(perDay: Int): Int {
        val time = now()
        val tomorrow = ReviewRules.startOfDay(time, zone(), 1, startHour())
        val due = dao.dueCount(ReviewRules.startOfDay(time, zone(), 2, startHour()), tomorrow, schedule().retireAfter)
        return if (perDay == ReviewLimit.NO_LIMIT) due else minOf(due, perDay)
    }

    /**
     * How many cards a session on the review screen opens with ([ReviewSession.start] without a
     * chip), counted without introducing anything: the due cards within [perDay], then, if
     * [withNew], what is left of [newPerDay] after today's first reviews, at most the introduced
     * new cards plus the Learning words that could still be introduced.
     */
    suspend fun sessionSize(perDay: Int, newPerDay: Int, withNew: Boolean): Int {
        val due = dueCountToday(perDay)
        if (!withNew) return due
        val time = now()
        val left = newLeftToday(newPerDay)
        val dayStart = ReviewRules.startOfDay(time, zone(), startHour = startHour())
        val decks = deckRoom(waiting(), words.observeNewCardKeys(time).first(), dao.observeFirstReviewedSince(dayStart).first(), raised.value.first == dayStart)
        return due + minOf(left, dao.observeNewCardCount(time).first() + dao.observeUnintroducedCount(starredOnly.value).first() + decks.open).coerceAtLeast(0)
    }

    /** The cards of [deck] that wait to be started, in its order. */
    private class Waiting(val deck: StudyDeck, val cards: List<DeckCard>)

    /**
     * The words of the decks that are neither saved nor were ever started from their deck; a word of two decks waits in
     * the first, or in the one chosen ([only]). Those of a paused deck wait only for who chooses the deck itself ([paused]).
     */
    private suspend fun waiting(paused: Boolean = false, only: String? = null): List<Waiting> {
        val all = decks?.all().orEmpty().filter { (paused || !it.paused) && (only == null || it.id == only) }
        return if (all.isEmpty()) emptyList() else waiting(all, words.wordKeys())
    }

    private fun waiting(decks: List<StudyDeck>, saved: List<WordKey>): List<Waiting> {
        val taken = saved.mapTo(HashSet()) { WordRepository.key(it.expression, it.reading) }
        return decks.map { deck -> Waiting(deck, deck.cards.filter { it.key !in deck.started && taken.add(it.key) }) }
    }

    /** The decks' words that wait ([all]) and how many of them may still come today ([open]; less than none if words already taken are too many). */
    private data class DeckRoom(val all: Int, val open: Int)

    /** How many new words [deck] still gives today by its own number, after the [done] ones; asking for more today lifts it. */
    private fun leftOf(deck: StudyDeck, done: List<DeckWordKey>, lifted: Boolean): Int {
        val limit = deck.options.newPerDay?.takeUnless { lifted } ?: return Int.MAX_VALUE
        return maxOf(limit - done.count { WordRepository.key(it.expression, it.reading) in deck.started }, 0)
    }

    private fun deckRoom(waiting: List<Waiting>, unanswered: List<WordKey>, done: List<DeckWordKey>, lifted: Boolean) = DeckRoom(
        all = waiting.sumOf { it.cards.size },
        open = waiting.sumOf { group ->
            val left = leftOf(group.deck, done, lifted)
            // Words taken in a session that ended before they came up wait among the new cards.
            if (left == Int.MAX_VALUE) group.cards.size else minOf(group.cards.size, left - unanswered.count { WordRepository.key(it.expression, it.reading) in group.deck.started })
        },
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeDeckRoom(dayStart: Long, lifted: Boolean): Flow<DeckRoom> = decks?.decks?.flatMapLatest { every ->
        val all = every.filter { !it.paused }
        if (all.isEmpty()) {
            flowOf(DeckRoom(0, 0))
        } else {
            combine(words.observeWordKeys(), words.observeNewCardKeys(now()), dao.observeFirstReviewedSince(dayStart)) { saved, unanswered, done ->
                deckRoom(waiting(all, saved), unanswered, done, lifted)
            }
        }
    }?.distinctUntilChanged() ?: flowOf(DeckRoom(0, 0))

    /**
     * How many of [deck]'s words are in the reader's own by how well they are known, again after each change. A word
     * a session took but nobody answered is still to come, as in [ReviewPool.count].
     */
    fun observeDeckProgress(deck: StudyDeck): Flow<DeckStanding> = combine(words.observeWordKeys(), words.observeUnansweredKeys()) { saved, unanswered ->
        val untouched = unanswered.mapTo(HashSet()) { WordRepository.key(it.expression, it.reading) }
        val status = saved.associate { WordRepository.key(it.expression, it.reading) to it.status }
        val known = deck.cards.count { status[it.key] == WordStatus.LEARNED }
        val learning = deck.cards.count { status[it.key] == WordStatus.LEARNING && it.key !in untouched }
        DeckStanding(known, learning, deck.cards.count { it.key in untouched || it.key !in status && it.key !in deck.started }, deck.cards.size)
    }.distinctUntilChanged()

    /** What became of each word of [deck], by [DeckCard.key]; a word not in it waits, or was deleted by the reader. */
    fun observeDeckWords(deck: StudyDeck): Flow<Map<String, WordStatus>> = words.observeWordKeys().map { saved ->
        val status = saved.associate { WordRepository.key(it.expression, it.reading) to it.status }
        deck.cards.mapNotNull { card -> status[card.key]?.let { card.key to it } }.toMap()
    }.distinctUntilChanged()

    /** The reader knows a word of [deck] already: it goes to Known without a review. Not counted as learned on a day. */
    suspend fun knowDeckWord(deck: StudyDeck, card: DeckCard, knownAfterDays: Int = ReviewRules.DEFAULT_KNOWN_AFTER_DAYS) {
        database.inWriteTransaction {
            val saved = words.find(card.expression, card.reading)
            if (saved != null) {
                words.markLearned(saved.id)
                calledKnown(saved.id, knownAfterDays)
            } else {
                val time = now()
                words.insert(
                    card.asWord(deck.name).copy(status = WordStatus.LEARNED, firstLookedUpAt = time, lastLookedUpAt = time, rankKey = WordScore.add(null, time)),
                    byReader = true,
                )
            }
        }
        decks?.markStarted(deck.id, listOf(card.key))
    }

    /** Of the cards due today, those already asked and forgotten today. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeForgottenToday(): Flow<Int> = dayStarts().flatMapLatest { dayStart ->
        val time = now()
        dao.observeForgottenSince(ReviewRules.dueCutoff(time, zone(), startHour()), time, dayStart, schedule().retireAfter)
    }.distinctUntilChanged()

    /** Cards introduced but never reviewed, oldest first. */
    suspend fun newCards(limit: Int): List<CardWithWord> = dao.newCards(now(), limit)

    /**
     * New cards a session may show today, for the card in Words: what is left of [newPerDay]
     * after today's first reviews, at most the introduced new cards plus the Learning words that
     * could still be introduced. Again when the next day starts.
     */
    fun observeNewAvailable(newPerDay: Flow<Int>): Flow<Int> = observeNew(newPerDay).map { it.available }.distinctUntilChanged()

    /** New words passed once today that still wait for their second time. */
    private suspend fun newCardsPassed(): Int = passedOnce().let { passed -> if (passed.isEmpty()) 0 else dao.newCards(now(), Int.MAX_VALUE).count { it.word.id in passed } }

    /** [observeNewAvailable] with the new words the limit keeps for the next days. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeNew(newPerDay: Flow<Int>): Flow<NewWords> = combine(newPerDay, dayStarts(), raised) { perDay, dayStart, raised ->
        Triple(limitOn(dayStart, perDay, raised), dayStart, raised.first == dayStart)
    }.flatMapLatest { (limit, dayStart, lifted) ->
        combine(
            dao.observeNewCardCount(now()),
            starredOnly.flatMapLatest { dao.observeUnintroducedCount(it) },
            observeDeckRoom(dayStart, lifted),
            dao.observeFirstReviewsSince(dayStart),
            passes,
        ) { existing, fresh, waiting, done, _ ->
            val all = existing + fresh + waiting.all
            val available = minOf(maxOf(limit - done, 0), existing + fresh + waiting.open).coerceAtLeast(0)
            // Who wants no new words is not told of those waiting.
            NewWords(available, if (limit == 0) 0 else all - available, minOf(available, newCardsPassed()))
        }
    }

    /**
     * Up to [limit] new cards for a session: cards introduced but not reviewed yet, oldest
     * first, then Learning words without a card (best ranked first), which are introduced here.
     * With a book being read, the words that come up soonest and most often in it go first
     * ([Relevance]); the others keep that order. The reader's own words and each Anki deck take
     * turns: a deck goes on in its own order, whatever is being read.
     */
    suspend fun introduceNew(limit: Int, filter: ReviewFilter? = null): List<CardWithWord> {
        if (limit <= 0) return emptyList()
        val score = filter?.score ?: relevance()
        val waiting = waiting(paused = filter != null, only = filter?.deck)
        if (waiting.isNotEmpty()) return introduceWithDecks(limit, filter, score, waiting)
        return database.inWriteTransaction {
            if (score == null && filter == null) {
                val existing = dao.newCards(now(), limit)
                val fresh = dao.unintroducedIds(limit - existing.size, starredOnly.value).mapNotNull { id ->
                    if (introduce(id)) dao.cardWithWord(id) else null
                }
                return@inWriteTransaction existing + fresh
            }
            val candidates = (
                dao.newCards(now(), Int.MAX_VALUE).map { NewCandidate(it.word.id, it.word.expression, it) } +
                    dao.unintroducedWords(starredOnly.value).filter { filter == null || filter.accepts(it) }.map { NewCandidate(it.id, it.expression, null) }
                ).filter { filter == null || it.card == null || filter.accepts(it.card.word) }
            orderNew(candidates, score ?: { 0.0 }).take(limit).mapNotNull { candidate ->
                candidate.card ?: if (introduce(candidate.wordId)) dao.cardWithWord(candidate.wordId) else null
            }
        }
    }

    private class DeckWord(val deck: StudyDeck, val card: DeckCard)

    private suspend fun introduceWithDecks(limit: Int, filter: ReviewFilter?, score: ((String) -> Double)?, waiting: List<Waiting>): List<CardWithWord> {
        val started = ArrayList<DeckWord>()
        val dayStart = ReviewRules.startOfDay(now(), zone(), startHour = startHour())
        val done = dao.observeFirstReviewedSince(dayStart).first()
        val lifted = raised.value.first == dayStart
        val cards = database.inWriteTransaction {
            val own = (dao.newCards(now(), Int.MAX_VALUE).map { NewCandidate(it.word.id, it.word.expression, it) } +
                dao.unintroducedWords(starredOnly.value).filter { filter == null || filter.accepts(it) }.map { NewCandidate(it.id, it.expression, null) })
                .filter { filter == null || it.card == null || filter.accepts(it.card.word) }
            val order: List<Any> = if (filter != null) {
                // A scope's words together: a deck's by its order, a book's by when they come up.
                val fromDecks = if (!filter.decks) emptyList() else waiting.flatMap { group -> group.cards.filter { filter.accepts(it.asWord(group.deck.name)) }.map { DeckWord(group.deck, it) } }
                (own + fromDecks).map { it to (score?.invoke(if (it is NewCandidate) it.expression else (it as DeckWord).card.expression) ?: 0.0) }
                    .sortedByDescending { it.second }.map { it.first }
            } else {
                // A word taken from a deck and not reviewed yet is still that deck's turn.
                val ofDeck = own.groupBy { candidate -> waiting.indexOfFirst { candidate.card?.word?.let { word -> it.deck.card(WordRepository.key(word.expression, word.reading)) } != null } }
                val mine = ofDeck[-1].orEmpty().let { if (score == null) it else orderNew(it, score) }
                val theirs = waiting.mapIndexed { i, group -> (ofDeck[i].orEmpty() + group.cards.map { DeckWord(group.deck, it) }).take(leftOf(group.deck, done, lifted)) }
                when (newOrder()) {
                    NewOrder.TURNS -> takeTurns(listOf<List<Any>>(mine) + theirs)
                    NewOrder.OWN_FIRST -> mine + takeTurns(theirs)
                    NewOrder.DECKS_FIRST -> takeTurns(theirs) + mine
                }
            }
            order.take(limit).mapNotNull { next ->
                if (next is NewCandidate) {
                    next.card ?: if (introduce(next.wordId)) dao.cardWithWord(next.wordId) else null
                } else {
                    (next as DeckWord).also { started += it }.let { dao.cardWithWord(introduceFromDeck(it)) }
                }
            }
        }
        for ((deck, taken) in started.groupBy { it.deck.id }) decks?.markStarted(deck, taken.map { it.card.key })
        return cards
    }

    /** Saves a deck's word as one being learned, its sentence kept like that of a prepared book's word, with a new card. */
    private suspend fun introduceFromDeck(word: DeckWord): Long {
        val time = now()
        val row = word.card.asWord(word.deck.name)
        val id = words.insert(row.copy(firstLookedUpAt = time, lastLookedUpAt = time, rankKey = WordScore.add(null, time)), byReader = true)
        if (row.lastSentence.isNotEmpty() && row.lastSurfaceEnd > row.lastSurfaceStart) {
            words.insertLookup(
                WordLookupEntity(
                    wordId = id, surface = row.lastSentence.substring(row.lastSurfaceStart, row.lastSurfaceEnd), sentence = row.lastSentence,
                    surfaceStart = row.lastSurfaceStart, surfaceEnd = row.lastSurfaceEnd, bookId = null, bookTitle = word.deck.name,
                    lookedUpAt = time, origin = LookupOrigin.PREPARE,
                ),
            )
        }
        introduce(id)
        return id
    }

    /** The word as it would be saved. */
    private fun DeckCard.asWord(deck: String) = WordEntity(
        expression = expression, reading = reading, gloss = gloss.take(WordRepository.MAX_GLOSS_LENGTH), lookupCount = 0,
        firstLookedUpAt = 0, lastLookedUpAt = 0, rankKey = 0.0,
        lastSentence = sentence, lastSurfaceStart = start, lastSurfaceEnd = end, lastBookTitle = deck, note = note,
    )

    /** Cards of Learning words that are not due today, soonest due first: a scope's early reviews. */
    suspend fun notDueLearningCards(): List<CardWithWord> =
        now().let { dao.notDueLearningCards(ReviewRules.dueCutoff(it, zone(), startHour()), it) }

    /** What a session of any scope could take now, for [ReviewPool.count]. */
    suspend fun pool(newPerDay: Int): ReviewPool = ReviewPool(
        due = dueCards(Int.MAX_VALUE).map { it.word },
        new = newCards(Int.MAX_VALUE).map { it.word } + dao.unintroducedWords(starredOnly.value),
        inDecks = waiting(paused = true).flatMap { group -> group.cards.map { it.asWord(group.deck.name) } },
        ahead = notDueLearningCards().map { it.word },
        newLeft = newLeftToday(newPerDay),
    )

    /** In how many days [card] comes back after a "Got it" now. */
    fun daysAfterPass(card: ReviewCardEntity): Int =
        daysUntil(ReviewRules.grade(card, Grade.GOOD, now(), zone(), real = true, inSession = true, startHour = startHour(), spread = spread, schedule = schedule()).due)

    /** Puts a card back as it was (takes back a bury, a suspension or a change of memory). */
    suspend fun restore(card: ReviewCardEntity) {
        if (words.find(card.wordId) != null) dao.restoreBefore(card)
    }

    /** Reviews done since the start of today, and new words among them. */
    /** When the local day of the reviews began, epoch milliseconds. */
    fun startOfToday(): Long = ReviewRules.startOfDay(now(), zone(), startHour = startHour())

    /** The estimated time on today's reviews, milliseconds. */
    suspend fun millisToday(): Long = observeSummary().first().todayMillis

    suspend fun reviewsToday(): Int = dao.reviewsSince(ReviewRules.startOfDay(now(), zone(), startHour = startHour()))

    /** Words answered at least once since the start of today. */
    suspend fun wordsReviewedToday(): Int = dao.reviewedSince(ReviewRules.startOfDay(now(), zone(), startHour = startHour())).size

    /** Words forgotten at least once today, in this session or an earlier one, in order. */
    suspend fun forgottenToday(): List<WordEntity> = dao.forgottenSince(ReviewRules.startOfDay(now(), zone(), startHour = startHour()))

    suspend fun newWordsToday(): Int = dao.firstReviewsSince(ReviewRules.startOfDay(now(), zone(), startHour = startHour()))

    suspend fun card(wordId: Long): ReviewCardEntity? = dao.find(wordId)

    /**
     * Today's reviews, retention and time for the Progress tab, again after each review and when the
     * next day starts (a screen left open moves on to the new day).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeSummary(): Flow<ReviewSummary> = dayStarts().flatMapLatest { dayStart ->
        combine(
            dao.observeLogsSince(dayStart - (ReviewStats.RETENTION_DAYS + 1) * ReviewRules.DAY_MS),
            dao.observeCardCount(),
            dao.observeCardsInReviewCount(),
            dao.observeFirstReviewsSince(dayStart),
            dao.observeDueTimes(ReviewRules.startOfDay(dayStart, zone(), ReviewStats.MONTH_DAYS, startHour()), schedule().retireAfter),
        ) { logs, cards, inReview, firstReviews, due ->
            ReviewStats.summary(logs, inReview, cards > 0, firstReviews, now(), zone(), startHour())
                .let {
                    val month = ReviewStats.forecast(due, now(), zone(), startHour(), ReviewStats.MONTH_DAYS)
                    it.copy(forecast = month.take(ReviewStats.FORECAST_DAYS), month = month)
                }
        }
    }

    /** Whether a word was ever reviewed. */

    /** The reviews since [from] (epoch milliseconds; null: ever), again after each one. */
    fun observeTotals(from: Long?): Flow<ReviewTotals> =
        dao.observeLogsSince(from ?: 0).map { logs -> ReviewStats.totals(logs, from ?: 0, zone(), startHour()) }

    /** What the reviews hold in store, again after each change and on a new day. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeOutlook(): Flow<ReviewOutlook> = dayStarts().flatMapLatest { dayStart ->
        combine(dao.observeAsked(), dao.observeDueTimes(ReviewRules.startOfDay(dayStart, zone(), ReviewStats.OUTLOOK_DAYS, startHour()), schedule().retireAfter)) { cards, due ->
            ReviewStats.outlook(cards, due, now(), zone(), startHour())
        }
    }

    /** How the reviews of a word went so far. */
    suspend fun history(wordId: Long): ReviewHistory {
        val card = dao.find(wordId)?.takeIf { it.state != ReviewState.NEW && it.stability > 0 }
        return ReviewHistory(dao.logsOf(wordId), card?.stability?.roundToInt()?.coerceAtLeast(1), card?.let { ReviewRules.retrievability(it, now(), schedule()) })
    }

    /** How far [word] is, for a package Anki imports; null if it is new. One reviewed in Anki since is as it was when it went there. */
    suspend fun progressForAnki(word: WordEntity): AnkiPackage.CardProgress? {
        val card = dao.find(word.id)?.takeIf { it.state != ReviewState.NEW } ?: return null
        return AnkiPackage.CardProgress(
            due = DayClock.date(maxOf(card.due, card.buriedUntil ?: 0), zone(), startHour()),
            stability = card.stability,
            difficulty = card.difficulty,
            retention = schedule().retention,
            reps = card.reps,
            lapses = card.lapses,
            suspended = card.state == ReviewState.SUSPENDED,
            lastReview = card.lastReviewAt?.takeIf { card.stability > 0 }?.let(Instant::ofEpochMilli),
            reviews = dao.logsOf(word.id).asReversed().map { AnkiPackage.Review(Instant.ofEpochMilli(it.at), it.grade) },
        )
    }

    /** Every card, again after each change. */
    fun observeCards(): Flow<List<ReviewCardEntity>> = dao.observeAll()

    /** Something that changes what a session would hold: an answer, a card put off, more new words for today. */
    val changes: Flow<Any> = merge(dao.observeAll(), raised)

    /**
     * Whether [word] is reviewed in Anki. A word that only came from a backup as Anki's, without a card there
     * that is known here, becomes Honmani's when the reader asks to review it.
     */
    private suspend fun isAnkis(word: WordEntity): Boolean {
        if (word.scheduler == WordScheduler.HONMANI) return false
        if (word.ankiNoteId != null) return true
        words.setAnkiNote(word.id, null)
        return false
    }

    /** Puts a word into review as a new card; false if it is Anki's, unknown or already there. */
    suspend fun introduce(wordId: Long): Boolean = database.inWriteTransaction {
        val word = words.find(wordId) ?: return@inWriteTransaction false
        if (isAnkis(word)) return@inWriteTransaction false
        val time = now()
        dao.insertIfMissing(ReviewCardEntity(wordId = wordId, due = time, addedAt = time)) != -1L
    }

    /**
     * A real review on the review screen: grades the card (a new one is introduced first), logs it
     * and returns what [undo] needs; null for an unknown or Anki word, or a suspended card.
     * [from]: grade this card instead of the stored one (the card as it was before the lookup that
     * opened the panel lapsed it); [undo] still returns to the stored card.
     */
    suspend fun record(wordId: Long, grade: Grade, inSession: Boolean = true, from: ReviewCardEntity? = null): ReviewUndo? =
        database.inWriteTransaction { grade(wordId, grade, now(), inSession, from) }?.also { onAnswer() }

    private suspend fun grade(wordId: Long, grade: Grade, time: Long, inSession: Boolean, from: ReviewCardEntity?): ReviewUndo? {
        val word = words.find(wordId) ?: return null
        if (isAnkis(word)) return null
        val before = dao.find(wordId) ?: ReviewCardEntity(wordId = wordId, due = time, addedAt = time)
        if (before.state == ReviewState.SUSPENDED) return null
        val graded = from?.takeIf { it.wordId == wordId } ?: before
        val after = ReviewRules.grade(graded, grade, time, zone(), real = true, inSession = inSession, startHour = startHour(), spread = spread, schedule = schedule())
        dao.upsert(after)
        val elapsed = graded.lastReviewAt?.let { (time - it) / ReviewRules.DAY_MS.toDouble() } ?: 0.0
        val logId = dao.insertLog(ReviewLogEntity(wordId = wordId, at = time, grade = grade.value, elapsedDays = elapsed))
        return ReviewUndo(before, logId)
    }

    /**
     * The answers [grades] the reader gave the [card] of [deck] in Anki, [daysAgo] days ago (0: today). False if the word
     * was reviewed here that day or since, or is not Honmani's to ask. A word not started here yet starts with them.
     */
    suspend fun recordFromAnki(deck: StudyDeck, card: DeckCard, grades: List<Grade>, daysAgo: Int, knownAfterDays: Int): Boolean {
        var started = false
        val done = database.inWriteTransaction {
            val time = now()
            val dayStart = ReviewRules.startOfDay(time, zone(), -daysAgo, startHour())
            val at = if (daysAgo == 0) time else dayStart + ReviewRules.DAY_MS / 2
            val saved = words.find(card.expression, card.reading)
            if (saved != null) {
                val known = dao.find(saved.id)
                // Known without a review, or taken out of the reviews: it stays so.
                if (saved.ignored || known == null && saved.status != WordStatus.LEARNING) return@inWriteTransaction false
                if (dao.logsOf(saved.id).any { it.at >= dayStart }) return@inWriteTransaction false
                if ((known?.lastReviewAt ?: 0) > at) return@inWriteTransaction false
            } else if (card.key in deck.started) {
                // Deleted here.
                return@inWriteTransaction false
            }
            val wordId = saved?.id ?: introduceFromDeck(DeckWord(deck, card)).also { started = true }
            val undos = grades.mapNotNull { grade(wordId, it, at, inSession = false, from = null) }
            val after = dao.find(wordId)
            val before = undos.firstOrNull()?.before
            if (before != null && after != null && (saved?.status ?: WordStatus.LEARNING) == WordStatus.LEARNING && ReviewRules.becameKnown(before, after, knownAfterDays)) {
                words.markLearned(wordId)
            }
            undos.isNotEmpty()
        }
        if (started) decks?.markStarted(deck.id, listOf(card.key))
        return done
    }

    /** The local day of [time] and of now, as days since 1970. */
    fun dayOf(time: Long): Long = ReviewRules.localDay(time, zone(), startHour())
    fun today(): Long = dayOf(now())

    /**
     * Whether [word] with [card] (which may differ from the stored card: as it was before a lookup
     * lapsed it) is among the reviews due today, as the review screen would take them: due
     * ([ReviewRules.isDue]), and with a [filter] (a scope other than Due) one of its words, else
     * within [perDay] ([ReviewLimit]), the same cut as the book's tint of due words.
     */
    suspend fun isDueToday(word: WordEntity, card: ReviewCardEntity, perDay: Int, filter: suspend () -> ReviewFilter? = { null }): Boolean {
        val time = now()
        val cutoff = ReviewRules.dueCutoff(time, zone(), startHour())
        if (!ReviewRules.isDue(card, word, cutoff, time, schedule())) return false
        filter()?.let { return it.accepts(word) }
        if (perDay == ReviewLimit.NO_LIMIT) return true
        val due = (dao.dueCards(cutoff, time, Int.MAX_VALUE, schedule().retireAfter).filter { it.word.id != word.id } + CardWithWord(card, word))
            .sortedWith(compareBy({ it.card.due }, { it.word.id }))
        val today = ReviewLimit.apply(due, { it.word.id }, perDay, dao.reviewedSince(ReviewRules.startOfDay(time, zone(), startHour = startHour())))
        return today.any { it.word.id == word.id }
    }

    /** Local days from today to the day of [time]: 1 for tomorrow. */
    fun daysUntil(time: Long): Int =
        (ReviewRules.localDay(time, zone(), startHour()) - ReviewRules.localDay(now(), zone(), startHour())).toInt()

    /** Takes back a review made by [record]: the card as it was, without the log row. */
    suspend fun undo(undo: ReviewUndo) = database.inWriteTransaction {
        dao.deleteLog(undo.logId)
        if (words.find(undo.before.wordId) != null) dao.restoreBefore(undo.before)
    }

    /** Hides a card until tomorrow (the next local midnight). */
    suspend fun bury(wordId: Long) = change(wordId) { it.copy(buriedUntil = ReviewRules.buryUntil(now(), zone(), startHour())) }

    /** "Don't review": the card keeps its memory but leaves the queue and ignores reading. */
    suspend fun suspend(wordId: Long) = change(wordId) { it.copy(state = ReviewState.SUSPENDED) }

    /** [suspend] for several words, also those without a card yet; the ones it changed. Anki's words are not Honmani's to ask. */
    suspend fun suspendAll(wordIds: Collection<Long>): List<Long> = database.inWriteTransaction {
        wordIds.filter { id ->
            introduce(id)
            val card = dao.find(id)
            (card != null && card.state != ReviewState.SUSPENDED).also { if (it) suspend(id) }
        }
    }

    suspend fun unsuspend(wordId: Long) = change(wordId) {
        if (it.state == ReviewState.SUSPENDED) it.copy(state = if (it.reps > 0) ReviewState.REVIEW else ReviewState.NEW) else it
    }

    /** Due now, whatever the schedule says (pull forward) and unburied. */
    suspend fun reviewNow(wordId: Long) = change(wordId) { it.copy(due = now(), buriedUntil = null) }

    /**
     * Marks a word known by hand: its card (made if missing) gets at least [knownAfterDays] of
     * stability, counts as passed and is next due after that long.
     */
    suspend fun setKnown(wordId: Long, knownAfterDays: Int = ReviewRules.DEFAULT_KNOWN_AFTER_DAYS): Boolean = database.inWriteTransaction {
        val word = words.find(wordId) ?: return@inWriteTransaction false
        if (isAnkis(word)) return@inWriteTransaction false
        val time = now()
        val card = dao.find(wordId) ?: ReviewCardEntity(wordId = wordId, due = time, addedAt = time)
        val stability = maxOf(card.stability, knownAfterDays.toDouble())
        dao.upsert(
            card.copy(
                state = ReviewState.REVIEW,
                stability = stability,
                difficulty = if (card.difficulty > 0) card.difficulty else 5.0,
                due = ReviewRules.startOfDay(time, zone(), schedule().interval(stability), startHour()),
                passedReviews = maxOf(card.passedReviews, 1),
                reviewStability = stability,
                lastGrade = Grade.GOOD.value,
                lastReviewAt = time,
                buriedUntil = null,
            ),
        )
        true
    }

    /** What [calledKnown] changed since the app started: the card as it was, and as it became. */
    private val calledKnown = ConcurrentHashMap<Long, Pair<ReviewCardEntity, ReviewCardEntity>>()

    /** The reader called a word known outside of a review: a card that would still be asked is put off as by [setKnown]. */
    suspend fun calledKnown(wordId: Long, knownAfterDays: Int): Unit = database.inWriteTransaction {
        val before = dao.find(wordId) ?: return@inWriteTransaction
        // A new card without a review is not asked for a known word anyway; one started over is.
        val asked = before.state == ReviewState.REVIEW || before.state == ReviewState.NEW && dao.logsOf(wordId).isNotEmpty()
        if (asked && setKnown(wordId, knownAfterDays)) dao.find(wordId)?.let { calledKnown[wordId] = before to it }
    }

    /** Takes [calledKnown] back, unless the card went on since. */
    suspend fun calledLearning(wordId: Long) {
        val (before, after) = calledKnown.remove(wordId) ?: return
        if (dao.find(wordId) == after) dao.restoreBefore(before)
    }

    /**
     * The card of a word learned elsewhere (Anki): remembered for [stability] days, due in [dueInDays]
     * days, as after one passed review. Its word id is still to be filled in.
     */
    fun carriedOver(stability: Double, dueInDays: Int): ReviewCardEntity {
        val time = now()
        val due = ReviewRules.startOfDay(time, zone(), dueInDays, startHour())
        return ReviewCardEntity(
            wordId = 0, state = ReviewState.REVIEW, due = due, stability = stability, difficulty = 5.0,
            reps = 1, passedReviews = 1, lastGrade = Grade.GOOD.value,
            lastReviewAt = minOf(time, due - (stability * ReviewRules.DAY_MS).toLong()),
            reviewStability = stability, addedAt = time,
        )
    }

    /** Forgets what the card knew: a new card again (the review log stays). */
    suspend fun reset(wordId: Long) = change(wordId) {
        val time = now()
        ReviewCardEntity(wordId = wordId, due = time, addedAt = time)
    }

    /**
     * The words are asked again on [day] (tomorrow at the earliest), whatever the schedule says; one that never was in
     * review waits for that day as a new one. What they remember stays. The cards as they were, for [restore].
     */
    suspend fun askOn(wordIds: Collection<Long>, day: LocalDate): List<ReviewCardEntity> = changeAll(wordIds, introduce = true) { card, now ->
        val start = maxOf(DayClock.start(day, zone(), startHour()), ReviewRules.startOfDay(now, zone(), 1, startHour()))
        val state = if (card.reps > 0) ReviewState.REVIEW else ReviewState.NEW
        card.copy(state = state, due = if (state == ReviewState.REVIEW) start else card.due, buriedUntil = start.takeIf { state == ReviewState.NEW })
    }

    /** [reset] for several words; those never asked have nothing to forget. The cards as they were, for [restore]. */
    suspend fun startOver(wordIds: Collection<Long>): List<ReviewCardEntity> = changeAll(wordIds, introduce = false) { card, now ->
        if (card.reps == 0) card else ReviewCardEntity(wordId = card.wordId, due = now, addedAt = now)
    }

    private suspend fun changeAll(
        wordIds: Collection<Long>,
        introduce: Boolean,
        transform: (ReviewCardEntity, now: Long) -> ReviewCardEntity,
    ): List<ReviewCardEntity> = database.inWriteTransaction {
        val now = now()
        wordIds.mapNotNull { id ->
            if (introduce) introduce(id)
            val before = dao.find(id) ?: return@mapNotNull null
            val after = transform(before, now)
            if (after == before) return@mapNotNull null
            dao.upsert(after)
            before
        }
    }

    /** Takes a word out of review for good (its card goes; the log stays). */
    suspend fun remove(wordId: Long) = dao.delete(wordId)

    /**
     * The words were met in a book without a lookup. Each due-ish card of a word that passed a
     * real review gets a Hard, once per local day ([ReviewRules.onRead]). Returns the words that moved.
     */
    suspend fun onRead(wordIds: Collection<Long>): List<Long> = database.inWriteTransaction {
        val time = now()
        val day = ReviewRules.localDay(time, zone(), startHour())
        wordIds.filter { id ->
            val card = dao.find(id) ?: return@filter false
            val word = words.find(id) ?: return@filter false
            val after = ReviewRules.onRead(card, word.scheduler, time, zone(), readToday = dao.readsOn(id, day) > 0, startHour = startHour(), schedule = schedule())
            // The read is counted only when it moved a card, so a read before the card was due-ish
            // doesn't use up the day.
            if (after == null) return@filter false
            dao.insertReadDay(ReadDayEntity(id, day, 0))
            dao.incrementReadDay(id, day)
            dao.upsert(after)
            true
        }
    }

    /**
     * [onRead] for the words met in a stretch of a book: [keys] are their dictionary forms, and a
     * word in review also counts as read when one of its [variantsOf] spellings was met.
     */
    suspend fun onReadKeys(keys: Set<String>, variantsOf: (String) -> Collection<String> = { emptyList() }): List<Long> {
        if (keys.isEmpty()) return emptyList()
        val ids = dao.reviewWords()
            .filter { word -> word.expression in keys || variantsOf(word.expression).any { it in keys } }
            .map { it.id }
        return if (ids.isEmpty()) emptyList() else onRead(ids)
    }

    /** [onLookup] for the saved word [expression] read [reading], if there is one. */
    suspend fun onLookup(expression: String, reading: String, origin: LookupOrigin): Boolean {
        val word = words.find(expression, reading) ?: return false
        return onLookup(word.id, origin)
    }

    /** A lookup of a saved word: an Again if [ReviewRules.onLookup] counts it. True if the card moved. */
    suspend fun onLookup(wordId: Long, origin: LookupOrigin): Boolean = lapse(wordId, origin) != null

    /** [onLookup] for the saved word [expression] read [reading]: the card as it was before an Again, or null if it didn't move. */
    suspend fun lapse(expression: String, reading: String, origin: LookupOrigin): ReviewCardEntity? {
        val word = words.find(expression, reading) ?: return null
        return lapse(word.id, origin)
    }

    private suspend fun lapse(wordId: Long, origin: LookupOrigin): ReviewCardEntity? = database.inWriteTransaction {
        val card = dao.find(wordId) ?: return@inWriteTransaction null
        val word = words.find(wordId) ?: return@inWriteTransaction null
        val after = ReviewRules.onLookup(card, word.scheduler, origin, now(), zone(), startHour(), schedule()) ?: return@inWriteTransaction null
        dao.upsert(after)
        card
    }

    private suspend fun change(wordId: Long, transform: (ReviewCardEntity) -> ReviewCardEntity) =
        database.inWriteTransaction {
            val card = dao.find(wordId) ?: return@inWriteTransaction
            dao.upsert(transform(card))
        }
}
