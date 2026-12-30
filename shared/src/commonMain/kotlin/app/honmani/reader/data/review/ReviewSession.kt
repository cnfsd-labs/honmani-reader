package app.honmani.reader.data.review

import app.honmani.reader.data.words.DeletedWord
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordStatus
import java.time.LocalDate

/**
 * One go at the review queue: the cards due today (as many as [reviewsPerDay] still allows), then up to [newPerDay] minus today's first
 * reviews new ones. Every answer is saved at once, so leaving the session keeps what was done.
 * A card graded Again comes back after [RETRY_AFTER] others, while it is still fresh; every action can be taken back, last first.
 * Not thread safe: call it from one coroutine at a time.
 */
class ReviewSession(
    private val reviews: ReviewRepository,
    private val words: WordRepository,
    private val newPerDay: Int,
    private val knownAfterDays: Int = ReviewRules.DEFAULT_KNOWN_AFTER_DAYS,
    private val reviewsPerDay: Int = ReviewLimit.NO_LIMIT,
    private val now: () -> Long = System::currentTimeMillis,
    /**
     * A new word that was passed is asked once more after [RETRY_AFTER] others. Only that second answer is graded, so its
     * first interval rests on one real recall; who leaves in between is asked just that ([ReviewRepository.passedOnce]).
     */
    private val newTwice: Boolean = false,
) {
    private inner class Action(
        val item: CardWithWord,
        /** The card as it was; restored on undo. */
        val before: ReviewCardEntity,
        /** The card as an answer left it. */
        val after: ReviewCardEntity? = null,
        /** Set for a grading, which also took a log row. */
        val review: ReviewUndo? = null,
        /** The card went back into the queue: an Again, or a new word's first pass. */
        val requeued: Boolean = false,
        /** A new word's first pass, not graded ([newTwice]). */
        val first: Boolean = false,
        /** The word was Learning and got marked known. */
        val wasLearning: Boolean = false,
        val grade: Grade? = null,
        /** The word was removed with its lookups; undo puts it back. */
        val deleted: DeletedWord? = null,
        /** The word was ignored; undo takes that back. */
        val ignored: Boolean = false,
    ) {
        val id: Long = ++lastId

        /** When it was done, for the session's time. */
        val at: Long = now()
    }

    private val queue = ArrayDeque<CardWithWord>()
    private val actions = ArrayDeque<Action>()

    /** The steps of an unfinished session this one goes on with ([follow]): its counts go on, too. */
    private val carried = ArrayList<Action>()

    private val all: List<Action> get() = carried + actions

    /** Answers of the session before this one that can still be taken back ([follow]); those of a finished one are in none of the counts here. */
    private val earlier = ArrayDeque<Action>()

    /** New words passed once today, in this session or one left before their second time. */
    private val passedOnce = HashSet<Long>()

    /** The card to ask, if any is left. */
    val current: CardWithWord? get() = queue.firstOrNull()

    /** Cards still to ask, an Again counted again. */
    val remaining: Int get() = queue.size

    /** New words among the [remaining] that were not passed yet: goes down with each answer, though the word comes once more. */
    val remainingNew: Int get() = queue.count { it.card.state == ReviewState.NEW && it.word.id !in passedOnce }

    /** Cards of the [remaining] that were asked before today: new words passed once, and forgotten ones, also in a session before this one. */
    val remainingAgain: Int
        get() {
            val asked = all.filter { it.requeued }.mapTo(HashSet()) { it.item.word.id }
            return queue.count { it.word.id in asked || (it.card.lastReviewAt ?: 0L) >= dayStart || it.card.state == ReviewState.NEW && it.word.id in passedOnce }
        }

    /** A pass of the current card brings it back in this session instead of on another day; not for the last card, which would come back at once. */
    val asksAgain: Boolean
        get() = newTwice && current.let { it != null && it.card.state == ReviewState.NEW && it.word.id !in passedOnce } && queue.size > 1

    /** The current card is a new word's second time. */
    val secondTime: Boolean get() = current.let { it != null && it.card.state == ReviewState.NEW && it.word.id in passedOnce }

    val canUndo: Boolean get() = actions.isNotEmpty() || earlier.isNotEmpty()

    /** The action [undo] would take back, as an id that no other action in this process gets. */
    val lastAction: Long? get() = (actions.lastOrNull() ?: earlier.lastOrNull())?.id

    /** Gradings in this session that stand (not taken back). */
    val forgotten: Int get() = all.count { it.grade == Grade.AGAIN }
    val remembered: Int get() = all.count { it.grade != null && it.grade != Grade.AGAIN }

    /** Steps taken that stand: answers and cards set aside. With [remaining] the session's length so far. */
    val done: Int get() = all.size

    /** Words answered. */
    val wordsAnswered: Int get() = all.filter { it.grade != null }.distinctBy { it.item.word.id }.size

    /** Words this session moved from Learning to Known (by a pass or "Mark as learned"), in order. */
    val newlyKnown: List<String> get() = all.filter { it.wasLearning }.map { it.item.word.expression }.distinct()

    /** Words forgotten at least once in this session (not taken back), in order. */
    val missed: List<WordEntity> get() = all.filter { it.grade == Grade.AGAIN }.map { it.item.word }.distinctBy { it.id }

    private var startedAt = now()
    private var dayStart = reviews.startOfToday()

    /** The estimated time on this session's answers that stand ([ReviewStats.sessionTime]), milliseconds. */
    val millis: Long get() = ReviewStats.sessionTime(startedAt, all.filter { it.grade != null || it.first }.map { it.at })

    /**
     * Builds the queue: due cards (most overdue first), then new cards. With a [filter] (a
     * chip other than Due) only its words, and after them its Learning words not due yet,
     * soonest due first, to review early (not if [ReviewFilter.early] is off). Without [withNew] no new card is started: due cards only.
     */
    suspend fun start(filter: ReviewFilter? = null, withNew: Boolean = true) {
        queue.clear()
        actions.clear()
        earlier.clear()
        carried.clear()
        passedOnce.clear()
        if (newTwice) passedOnce += reviews.passedOnce()
        startedAt = now()
        dayStart = reviews.startOfToday()
        // A chip other than Due is a choice of words: the daily limit does not apply to it.
        val due = (if (filter == null) reviews.dueCardsToday(reviewsPerDay) else reviews.dueCards(Int.MAX_VALUE))
            .filter { filter == null || filter.accepts(it.word) }
        val left = reviews.newLeftToday(newPerDay)
        queue.addAll(due)
        if (withNew) queue.addAll(reviews.introduceNew(left, filter).filter { fresh -> due.none { it.word.id == fresh.word.id } })
        if (filter != null && filter.early) {
            val taken = queue.mapTo(HashSet()) { it.word.id }
            queue.addAll(reviews.notDueLearningCards().filter { it.word.id !in taken && filter.accepts(it.word) })
        }
        val apart = sentencesApart(queue)
        // Asked a moment ago in a session just left: first others, as within a session.
        val (fresh, others) = apart.partition { item ->
            if (item.card.state == ReviewState.NEW) item.word.id in passedOnce else startedAt - (item.card.lastReviewAt ?: 0L) < ReviewRules.AGAIN_DELAY_MS
        }
        queue.clear()
        queue.addAll(others.take(RETRY_AFTER) + fresh + others.drop(RETRY_AFTER))
    }

    /**
     * Builds a queue past the daily limit: up to [count] of the cards still due, most overdue first,
     * and no new word. For a reader who wants to do more than the limit leaves for today.
     */
    suspend fun startMore(count: Int) {
        queue.clear()
        actions.clear()
        earlier.clear()
        carried.clear()
        passedOnce.clear()
        startedAt = now()
        dayStart = reviews.startOfToday()
        queue.addAll(reviews.dueCards(count))
    }

    /** Grades the current card; an Again comes back after a few others. False if there is none or it can't be graded. */
    suspend fun answer(grade: Grade): Boolean {
        val item = current ?: return false
        if (grade.passed && asksAgain) {
            queue.removeFirst()
            queue.add(minOf(RETRY_AFTER, queue.size), item)
            setPassedOnce(item.word.id, true)
            actions.addLast(Action(item, item.card, requeued = true, first = true))
            keepSentenceApart(item)
            return true
        }
        val undo = reviews.record(item.word.id, grade) ?: return false
        queue.removeFirst()
        val requeue = grade == Grade.AGAIN
        val after = reviews.card(item.word.id)
        if (requeue) after?.let { queue.add(minOf(RETRY_AFTER, queue.size), item.copy(card = it)) }
        // A pass that makes the memory long enough moves the word to Known; a later lapse keeps it there.
        val becameKnown = item.word.status == WordStatus.LEARNING && after != null &&
            ReviewRules.becameKnown(undo.before, after, knownAfterDays)
        if (becameKnown) words.markLearned(item.word.id)
        actions.addLast(Action(item, undo.before, after, review = undo, requeued = requeue, wasLearning = becameKnown, grade = grade))
        keepSentenceApart(item)
        return true
    }

    /** Cards that came back stand where they fell: another card goes first when the next one has the sentence just read with [asked]. */
    private fun keepSentenceApart(asked: CardWithWord) {
        val sentence = asked.word.lastSentence.ifBlank { return }
        if (queue.firstOrNull()?.word?.lastSentence != sentence) return
        val other = (1..minOf(SENTENCE_GAP, queue.lastIndex)).firstOrNull { queue[it].word.lastSentence != sentence } ?: return
        queue.addFirst(queue.removeAt(other))
    }

    /** Hides the current card until tomorrow. */
    suspend fun bury() = leave { reviews.bury(it.word.id) }

    /** "Don't review": the card keeps its memory and leaves the queue. */
    suspend fun suspend() = leave { reviews.suspend(it.word.id) }

    /** Marks the current word known: its card counts as stable and the word moves to Known. */
    suspend fun markKnown() {
        val item = current ?: return
        val learning = item.word.status == WordStatus.LEARNING
        leave(wasLearning = learning) {
            reviews.setKnown(it.word.id, knownAfterDays)
            words.markLearned(it.word.id)
        }
    }

    /** Asks the current word again on [day]. */
    suspend fun askOn(day: LocalDate) = leave { reviews.askOn(listOf(it.word.id), day) }

    /** The current card forgets what it knew and is a new one again. */
    suspend fun startOver() = leave {
        setPassedOnce(it.word.id, false)
        reviews.startOver(listOf(it.word.id))
    }

    /** Asks the current card again later in this session, whatever its schedule. */
    suspend fun reviewNow() {
        val item = current ?: return
        queue.removeFirst()
        val before = reviews.card(item.word.id) ?: item.card
        reviews.reviewNow(item.word.id)
        queue.addLast(item)
        actions.addLast(Action(item, before, requeued = true))
    }

    /** Takes the current word off the word list, with its card; [undo] puts both back. False if there is none. */
    suspend fun removeWord(): Boolean {
        val item = current ?: return false
        val before = reviews.card(item.word.id) ?: item.card
        val deleted = words.delete(item.word.id) ?: return false
        queue.removeFirst()
        actions.addLast(Action(item, before, deleted = deleted))
        return true
    }

    /**
     * "Not a word": ignores the current word (no marks, out of counts and review), keeping it and
     * its card; [undo] takes it back.
     */
    suspend fun ignoreWord() {
        val item = current ?: return
        queue.removeFirst()
        val before = reviews.card(item.word.id) ?: item.card
        words.setIgnored(item.word.id, true)
        actions.addLast(Action(item, before, ignored = true))
    }

    /** Replaces the meaning of the current word. */
    suspend fun editMeaning(gloss: String) {
        val item = current ?: return
        words.setGloss(item.word.id, gloss)
        val word: WordEntity = words.find(item.word.id) ?: return
        queue[0] = item.copy(word = word)
    }

    /** Changes the sentence on the current card, [old], to [text]. Not undoable, like [editMeaning]. */
    suspend fun editSentence(old: ReviewSentence, text: String) {
        val item = current ?: return
        if (!words.setSentence(item.word.id, old, text)) return
        val word: WordEntity = words.find(item.word.id) ?: return
        queue[0] = item.copy(word = word)
    }

    /** Sets or (blank) removes the note on the current word. Not undoable, like [editMeaning]. */
    suspend fun editNote(note: String) {
        val item = current ?: return
        words.setNote(item.word.id, note)
        val word: WordEntity = words.find(item.word.id) ?: return
        queue[0] = item.copy(word = word)
    }

    /** Sets or (blank) removes the furigana correction of the current word. Not undoable, like [editMeaning]. */
    suspend fun editFurigana(furigana: String) {
        val item = current ?: return
        words.setFurigana(item.word.id, furigana)
        val word: WordEntity = words.find(item.word.id) ?: return
        queue[0] = item.copy(word = word)
    }

    /** Takes back the last action; false if there is none, or if [only] is given and the last action is another one. */
    suspend fun undo(only: Long? = null): Boolean {
        if (only != null && lastAction != only) return false
        val fromEarlier = actions.isEmpty()
        val action = actions.removeLastOrNull() ?: earlier.removeLastOrNull() ?: return false
        carried.remove(action)
        // The queue was built anew since: the card may stand anywhere in it.
        if (fromEarlier) queue.removeAll { it.word.id == action.item.word.id }
        if (action.requeued) queue.indexOfLast { it.word.id == action.item.word.id }.takeIf { it >= 0 }?.let(queue::removeAt)
        val restored = action.deleted?.let { words.restore(it) } ?: true
        if (!restored) return false
        if (action.ignored) words.setIgnored(action.item.word.id, false)
        when {
            action.first -> setPassedOnce(action.item.word.id, false)
            action.review != null -> reviews.undo(action.review)
            else -> reviews.restore(action.before)
        }
        if (action.wasLearning) words.markLearning(action.item.word.id)
        queue.addFirst(action.item.copy(card = action.before))
        return true
    }

    private fun setPassedOnce(wordId: Long, passed: Boolean) {
        if (passed) passedOnce += wordId else passedOnce -= wordId
        reviews.keepPassedOnce(passedOnce)
    }

    /**
     * Lets [undo] go on into [session], left just before: who tapped wrongly and went back by accident can still take
     * it back. Only its last answers in a row, and only while nothing else has changed their cards. With [goOn] this is
     * the rest of that session: its counts and its progress go on.
     */
    suspend fun follow(session: ReviewSession, undo: Boolean = true, goOn: Boolean = false) {
        if (goOn) {
            carried.clear()
            carried += session.all
            startedAt = session.startedAt
        }
        if (!undo) return
        val cards = HashMap<Long, ReviewCardEntity?>()
        val kept = (session.earlier + session.actions).takeLastWhile { action ->
            val id = action.item.word.id
            val now = if (id in cards) cards[id] else reviews.card(id)
            val stands = when {
                // A first pass changed no card; the word may have been removed or left out of the reviews since.
                action.first -> now == action.before && words.find(id)?.ignored == false
                else -> action.review != null && now == action.after
            }
            if (stands) cards[id] = action.before
            stands
        }
        earlier.clear()
        earlier.addAll(kept)
    }

    private suspend fun leave(wasLearning: Boolean = false, change: suspend (CardWithWord) -> Unit) {
        val item = current ?: return
        queue.removeFirst()
        val before = reviews.card(item.word.id) ?: item.card
        change(item)
        actions.addLast(Action(item, before, wasLearning = wasLearning))
    }

    companion object {
        /** So many cards later a forgotten one is asked again: no longer on the tongue, not yet gone. */
        const val RETRY_AFTER = 6

        /** Cards between two words of one sentence, where there are others: the first would give the second away. */
        private const val SENTENCE_GAP = 3

        /** How far ahead another sentence is looked for; the order stays nearly as it was. */
        private const val SENTENCE_REACH = 20

        /** [cards] in their order, but without words of the same sentence close to each other. */
        fun sentencesApart(cards: List<CardWithWord>): List<CardWithWord> {
            val left = ArrayDeque(cards)
            val placed = ArrayList<CardWithWord>(cards.size)
            while (left.isNotEmpty()) {
                val near = placed.takeLast(SENTENCE_GAP).mapNotNullTo(HashSet()) { it.word.lastSentence.takeIf(String::isNotBlank) }
                val next = (0 until minOf(left.size, SENTENCE_REACH)).firstOrNull { left[it].word.lastSentence !in near } ?: 0
                placed += left.removeAt(next)
            }
            return placed
        }

        private var lastId = 0L
    }
}
