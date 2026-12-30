package app.honmani.reader.data.settings

import app.honmani.reader.platform.KeyValueStore
import app.honmani.reader.data.review.ReviewLimit
import app.honmani.reader.data.review.Fsrs
import app.honmani.reader.data.review.FsrsParameters
import app.honmani.reader.data.review.ReviewRules
import app.honmani.reader.data.review.ReviewSchedule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** When a review card says its audio without a button press. */
enum class ReviewAutoPlay { OFF, ON_REVEAL, ON_SHOW }

/** What review auto-play says; [BOTH]: the word, then its sentence. */
enum class ReviewAutoPlayContent { WORD, SENTENCE, BOTH }

/** Which new words a session takes first: the reader's own (looked up) and the Anki decks' in turns, or one before the other. */
enum class NewOrder { TURNS, OWN_FIRST, DECKS_FIRST }

/** Settings → Flashcards: how many new cards and reviews a day, what the front shows, when a word counts as known. */
class ReviewSettings(private val preferences: KeyValueStore) {
    private val _newPerDay = MutableStateFlow(storedNewPerDay())
    val newPerDay: StateFlow<Int> = _newPerDay.asStateFlow()

    private val _reviewsPerDay = MutableStateFlow(storedReviewsPerDay())

    /** Most reviews a day ([ReviewLimit.CHOICES]); [ReviewLimit.NO_LIMIT]: all that are due. */
    val reviewsPerDay: StateFlow<Int> = _reviewsPerDay.asStateFlow()

    private val _newStarredOnly = MutableStateFlow(preferences.getBoolean(KEY_NEW_STARRED_ONLY, false))

    /** Only starred words become new cards, for readers who pick their words; off: every Learning word. */
    val newStarredOnly: StateFlow<Boolean> = _newStarredOnly.asStateFlow()

    private val _newOrder = MutableStateFlow(storedNewOrder())

    /** Which new words come first when there are Anki decks. */
    val newOrder: StateFlow<NewOrder> = _newOrder.asStateFlow()

    private val _newTwice = MutableStateFlow(preferences.getBoolean(KEY_NEW_TWICE, true))

    /** A new word is asked a second time a few cards later, as one look is seldom enough. */
    val newTwice: StateFlow<Boolean> = _newTwice.asStateFlow()

    /**
     * The limit of new words raised for one day ("Learn 5 more now"): the day's start and the limit. Of this device and
     * this day only, so in no backup.
     */
    var raisedNew: Pair<Long, Int>
        get() = preferences.getLong(KEY_RAISED_DAY, 0) to preferences.getInt(KEY_RAISED_NEW, 0)
        set(value) = preferences.edit {
            putLong(KEY_RAISED_DAY, value.first)
            putInt(KEY_RAISED_NEW, value.second)
        }

    /** The new words passed once on a day, asked once more even if the review was left in between; in no backup, like [raisedNew]. */
    var passedOnce: Pair<Long, Set<Long>>
        get() = preferences.getLong(KEY_PASSED_DAY, 0) to preferences.getStringSet(KEY_PASSED, null).orEmpty().mapNotNullTo(HashSet()) { it.toLongOrNull() }
        set(value) = preferences.edit {
            putLong(KEY_PASSED_DAY, value.first)
            putStringSet(KEY_PASSED, value.second.mapTo(HashSet()) { it.toString() })
        }

    private val _askedLookups = MutableStateFlow(preferences.getBoolean(KEY_ASKED_LOOKUPS, false))

    /** The Review page asked once whether every word looked up becomes a card or only the starred ones; of this device only. */
    val askedLookups: StateFlow<Boolean> = _askedLookups.asStateFlow()

    /** The answer to it. */
    fun answerLookups(onlyStarred: Boolean) {
        if (onlyStarred) setNewStarredOnly(true)
        _askedLookups.value = true
        preferences.edit { putBoolean(KEY_ASKED_LOOKUPS, true) }
    }

    private val _showSentence = MutableStateFlow(preferences.getBoolean(KEY_SENTENCE, true))

    /** The front shows the saved sentence with the word marked; off: the word alone. */
    val showSentence: StateFlow<Boolean> = _showSentence.asStateFlow()

    private val _mangaPicture = MutableStateFlow(preferences.getBoolean(KEY_MANGA_PICTURE, true))

    /** The answer of a word looked up in a manga shows the picture it was read in. */
    val mangaPicture: StateFlow<Boolean> = _mangaPicture.asStateFlow()

    private val _speakers = MutableStateFlow(preferences.getBoolean(KEY_SPEAKERS, true))

    /** The card shows speaker buttons for the word and the sentence. */
    val speakers: StateFlow<Boolean> = _speakers.asStateFlow()

    private val _autoPlay = MutableStateFlow(storedAutoPlay())

    /** When a card plays its audio by itself; needs [speakers]. */
    val autoPlay: StateFlow<ReviewAutoPlay> = _autoPlay.asStateFlow()

    private val _autoPlayContent = MutableStateFlow(storedAutoPlayContent())

    /** What auto-play says. */
    val autoPlayContent: StateFlow<ReviewAutoPlayContent> = _autoPlayContent.asStateFlow()

    private val _knownAfterDays = MutableStateFlow(storedKnownAfter())

    /** Memory stability in days from which a word counts as known: one of [KNOWN_AFTER_CHOICES]. */
    val knownAfterDays: StateFlow<Int> = _knownAfterDays.asStateFlow()

    private val _retention = MutableStateFlow(storedRetention())

    /** The share of words to remember, in percent (Anki's "desired retention"): more means shorter gaps and more reviews. */
    val retention: StateFlow<Int> = _retention.asStateFlow()

    private val _parameters = MutableStateFlow(preferences.getString(KEY_PARAMETERS, null).orEmpty())

    /** The reader's own FSRS parameters as text ([FsrsParameters]); empty: the standard ones. */
    val parameters: StateFlow<String> = _parameters.asStateFlow()

    private val _longestGap = MutableStateFlow(storedLongestGap())

    /** The most days between two reviews of a word; 0: no limit. */
    val longestGap: StateFlow<Int> = _longestGap.asStateFlow()

    private val _retires = MutableStateFlow(preferences.getBoolean(KEY_RETIRES, true))

    /** A word remembered for a year is not asked any more. */
    val retires: StateFlow<Boolean> = _retires.asStateFlow()

    /** The four above as the review uses them. */
    @Volatile
    var schedule: ReviewSchedule = scheduleOfSettings()
        private set

    private fun scheduleOfSettings() = ReviewSchedule(
        retention = _retention.value / 100.0,
        weights = _parameters.value.takeIf { it.isNotEmpty() }?.let(FsrsParameters::parse) ?: Fsrs.DEFAULT_WEIGHTS,
        longestDays = _longestGap.value.takeIf { it > 0 } ?: Fsrs.MAX_INTERVAL_DAYS,
        retireAfter = if (_retires.value) ReviewRules.RETIRE_AFTER_DAYS.toDouble() else Double.MAX_VALUE,
    )

    private val _reviewInPanel = MutableStateFlow(preferences.getBoolean(KEY_REVIEW_IN_PANEL, true))

    /** A tap on a word due for review offers Forgot / Got it in the lookup panel. */
    val reviewInPanel: StateFlow<Boolean> = _reviewInPanel.asStateFlow()

    private val _swipeBeforeReveal = MutableStateFlow(preferences.getBoolean(KEY_SWIPE_BEFORE_REVEAL, false))

    /** Allows swiping Forgot / Got it on the front of a review card without revealing the answer first. */
    val swipeBeforeReveal: StateFlow<Boolean> = _swipeBeforeReveal.asStateFlow()

    fun setNewPerDay(value: Int) {
        _newPerDay.value = value.coerceIn(0, MAX_NEW_PER_DAY)
        preferences.edit { putInt(KEY_NEW_PER_DAY, _newPerDay.value) }
    }

    fun setReviewsPerDay(value: Int) {
        _reviewsPerDay.value = value.coerceAtLeast(0)
        preferences.edit { putInt(KEY_REVIEWS_PER_DAY, _reviewsPerDay.value) }
    }

    fun setNewStarredOnly(value: Boolean) {
        _newStarredOnly.value = value
        preferences.edit { putBoolean(KEY_NEW_STARRED_ONLY, value) }
    }

    fun setNewOrder(value: NewOrder) {
        _newOrder.value = value
        preferences.edit { putString(KEY_NEW_ORDER, value.name) }
    }

    /** Who brings the progress of an Anki deck expects every word to keep coming back, as there; unless they chose here themselves. */
    fun retireLikeAnki() {
        if (!preferences.contains(KEY_RETIRES)) setRetires(false)
    }

    fun setRetires(value: Boolean) {
        _retires.value = value
        schedule = scheduleOfSettings()
        preferences.edit { putBoolean(KEY_RETIRES, value) }
    }

    fun setNewTwice(value: Boolean) {
        _newTwice.value = value
        preferences.edit { putBoolean(KEY_NEW_TWICE, value) }
    }

    fun setShowSentence(value: Boolean) {
        _showSentence.value = value
        preferences.edit { putBoolean(KEY_SENTENCE, value) }
    }

    fun setMangaPicture(value: Boolean) {
        _mangaPicture.value = value
        preferences.edit { putBoolean(KEY_MANGA_PICTURE, value) }
    }

    fun setSpeakers(value: Boolean) {
        _speakers.value = value
        preferences.edit { putBoolean(KEY_SPEAKERS, value) }
    }

    fun setAutoPlay(value: ReviewAutoPlay) {
        _autoPlay.value = value
        preferences.edit { putString(KEY_AUTO_PLAY, value.name) }
    }

    fun setAutoPlayContent(value: ReviewAutoPlayContent) {
        _autoPlayContent.value = value
        preferences.edit { putString(KEY_AUTO_PLAY_CONTENT, value.name) }
    }

    fun setKnownAfterDays(value: Int) {
        _knownAfterDays.value = if (value in KNOWN_AFTER_CHOICES) value else ReviewRules.DEFAULT_KNOWN_AFTER_DAYS
        preferences.edit { putInt(KEY_KNOWN_AFTER, _knownAfterDays.value) }
    }

    fun setRetention(percent: Int) {
        _retention.value = percent.coerceIn(MIN_RETENTION, MAX_RETENTION)
        preferences.edit { putInt(KEY_RETENTION, _retention.value) }
        schedule = scheduleOfSettings()
    }

    /** [weights] null: the standard parameters. */
    fun setParameters(weights: DoubleArray?) {
        _parameters.value = weights?.let(FsrsParameters::text).orEmpty()
        preferences.edit { putString(KEY_PARAMETERS, _parameters.value) }
        schedule = scheduleOfSettings()
    }

    fun setLongestGap(days: Int) {
        _longestGap.value = days.coerceAtLeast(0)
        preferences.edit { putInt(KEY_LONGEST_GAP, _longestGap.value) }
        schedule = scheduleOfSettings()
    }

    fun setReviewInPanel(value: Boolean) {
        _reviewInPanel.value = value
        preferences.edit { putBoolean(KEY_REVIEW_IN_PANEL, value) }
    }

    fun setSwipeBeforeReveal(value: Boolean) {
        _swipeBeforeReveal.value = value
        preferences.edit { putBoolean(KEY_SWIPE_BEFORE_REVEAL, value) }
    }

    /** Reads the stored values again (a backup was restored). */
    fun reload() {
        _newPerDay.value = storedNewPerDay()
        _reviewsPerDay.value = storedReviewsPerDay()
        _newStarredOnly.value = preferences.getBoolean(KEY_NEW_STARRED_ONLY, false)
        _newOrder.value = storedNewOrder()
        _newTwice.value = preferences.getBoolean(KEY_NEW_TWICE, true)
        _showSentence.value = preferences.getBoolean(KEY_SENTENCE, true)
        _mangaPicture.value = preferences.getBoolean(KEY_MANGA_PICTURE, true)
        _speakers.value = preferences.getBoolean(KEY_SPEAKERS, true)
        _autoPlay.value = storedAutoPlay()
        _autoPlayContent.value = storedAutoPlayContent()
        _knownAfterDays.value = storedKnownAfter()
        _retention.value = storedRetention()
        _parameters.value = preferences.getString(KEY_PARAMETERS, null).orEmpty()
        _longestGap.value = storedLongestGap()
        _retires.value = preferences.getBoolean(KEY_RETIRES, true)
        schedule = scheduleOfSettings()
        _reviewInPanel.value = preferences.getBoolean(KEY_REVIEW_IN_PANEL, true)
        _swipeBeforeReveal.value = preferences.getBoolean(KEY_SWIPE_BEFORE_REVEAL, false)
    }

    private fun storedNewOrder() = NewOrder.entries.firstOrNull { it.name == preferences.getString(KEY_NEW_ORDER, null) } ?: NewOrder.TURNS

    private fun storedAutoPlay() = ReviewAutoPlay.entries.firstOrNull { it.name == preferences.getString(KEY_AUTO_PLAY, null) }
        ?: ReviewAutoPlay.OFF

    private fun storedAutoPlayContent() =
        ReviewAutoPlayContent.entries.firstOrNull { it.name == preferences.getString(KEY_AUTO_PLAY_CONTENT, null) }
            ?: ReviewAutoPlayContent.WORD

    private fun storedNewPerDay() = preferences.getInt(KEY_NEW_PER_DAY, DEFAULT_NEW_PER_DAY).coerceIn(0, MAX_NEW_PER_DAY)

    private fun storedReviewsPerDay() = preferences.getInt(KEY_REVIEWS_PER_DAY, ReviewLimit.DEFAULT).coerceAtLeast(0)

    private fun storedRetention() = preferences.getInt(KEY_RETENTION, STANDARD_RETENTION).coerceIn(MIN_RETENTION, MAX_RETENTION)

    private fun storedLongestGap() = preferences.getInt(KEY_LONGEST_GAP, 0).coerceAtLeast(0)

    private fun storedKnownAfter() = preferences.getInt(KEY_KNOWN_AFTER, ReviewRules.DEFAULT_KNOWN_AFTER_DAYS)
        .takeIf { it in KNOWN_AFTER_CHOICES } ?: ReviewRules.DEFAULT_KNOWN_AFTER_DAYS

    companion object {
        const val KEY_NEW_PER_DAY = "review_new_per_day"
        const val KEY_REVIEWS_PER_DAY = "review_reviews_per_day"
        const val KEY_NEW_STARRED_ONLY = "review_new_starred_only"
        const val KEY_NEW_ORDER = "review_new_order"
        const val KEY_NEW_TWICE = "review_new_twice"
        private const val KEY_PASSED_DAY = "review_passed_day"
        private const val KEY_PASSED = "review_passed_once"
        private const val KEY_ASKED_LOOKUPS = "review_asked_lookups"
        private const val KEY_RAISED_DAY = "review_raised_day"
        private const val KEY_RAISED_NEW = "review_raised_new"
        const val KEY_SENTENCE = "review_show_sentence"
        const val KEY_MANGA_PICTURE = "review_manga_picture"
        const val KEY_SPEAKERS = "review_speakers"
        const val KEY_AUTO_PLAY = "review_auto_play"
        const val KEY_AUTO_PLAY_CONTENT = "review_auto_play_content"
        const val KEY_KNOWN_AFTER = "review_known_after_days"
        const val KEY_REVIEW_IN_PANEL = "review_in_panel"
        const val KEY_SWIPE_BEFORE_REVEAL = "review_swipe_before_reveal"
        const val KEY_RETENTION = "review_retention"
        const val KEY_PARAMETERS = "review_fsrs_parameters"
        const val KEY_LONGEST_GAP = "review_longest_gap"
        const val KEY_RETIRES = "review_retires"
        const val STANDARD_RETENTION = 90
        const val FEWER_RETENTION = 85
        const val MORE_RETENTION = 93
        const val MIN_RETENTION = 70
        const val MAX_RETENTION = 97
        val LONGEST_GAP_CHOICES = listOf(60, 90, 180)
        const val DEFAULT_NEW_PER_DAY = 10
        const val MAX_NEW_PER_DAY = 200
        val NEW_PER_DAY_CHOICES = listOf(0, 5, 10, 20, 30, 50)
        val KNOWN_AFTER_CHOICES = listOf(14, 21, 30)
    }
}
