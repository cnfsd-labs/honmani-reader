package app.honmani.reader.data.settings

import app.honmani.reader.platform.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

/**
 * The app's accent colour. [SYSTEM] takes Material You colours from the wallpaper (Android 12+);
 * [CUSTOM] is [customAccentColor] of the reader's hue. Settings shows them in this order, six a row.
 */
enum class Accent(val color: Long?) {
    // Obsidian's default accent.
    PURPLE(0xFF8A5CF5),
    BLUE(0xFF3B82F6),
    TEAL(0xFF14B8A6),
    GREEN(0xFF22C55E),
    ORANGE(0xFFF97316),
    PINK(0xFFEC4899),
    RED(0xFFEF4444),
    AMBER(0xFFF59E0B),
    INDIGO(0xFF6366F1),
    SLATE(0xFF64748B),
    SYSTEM(null),
    CUSTOM(null),
    ;

    companion object {
        val DEFAULT = PURPLE

        fun fromName(name: String?): Accent = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/** How often the accent colour changes by itself (Settings → Appearance); off by default. */
enum class AccentRandom {
    OFF,
    DAILY,
    LAUNCH,
    ;

    companion object {
        fun fromName(name: String?): AccentRandom = entries.firstOrNull { it.name == name } ?: OFF
    }
}

/** The pure rule of the random accent: when it is due and which colour it takes. */
object RandomAccent {
    /** The colours a pick may take: the named ones, not System and not Custom. */
    val CHOICES: List<Accent> = Accent.entries.filter { it.color != null }

    /**
     * The next accent, or null when none is due. Every launch is due on a new start of the app
     * ([newLaunch]), every day when the day of the last pick ([lastDay], null if never) is not
     * [today]. Never the [current] colour again, nor [avoid]; [roll] gives a number below its argument.
     */
    fun next(
        mode: AccentRandom,
        current: Accent,
        lastDay: Long?,
        today: Long,
        newLaunch: Boolean,
        roll: (Int) -> Int,
        avoid: Accent? = null,
    ): Accent? {
        val due = when (mode) {
            AccentRandom.OFF -> false
            AccentRandom.DAILY -> lastDay != today
            AccentRandom.LAUNCH -> newLaunch
        }
        if (!due) return null
        val options = CHOICES.filter { it != current && it != avoid }
        return options[roll(options.size)]
    }
}

/**
 * The custom accent for a [hue] in degrees: saturation and lightness are fixed near the preset
 * colours', so every hue stays readable in the light and the dark theme.
 */
fun customAccentColor(hue: Float): Long {
    val h = ((hue % 360f) + 360f) % 360f / 60f
    val chroma = (1f - kotlin.math.abs(2f * CUSTOM_LIGHTNESS - 1f)) * CUSTOM_SATURATION
    val x = chroma * (1f - kotlin.math.abs(h % 2f - 1f))
    val (r, g, b) = when (h.toInt()) {
        0 -> Triple(chroma, x, 0f)
        1 -> Triple(x, chroma, 0f)
        2 -> Triple(0f, chroma, x)
        3 -> Triple(0f, x, chroma)
        4 -> Triple(x, 0f, chroma)
        else -> Triple(chroma, 0f, x)
    }
    val m = CUSTOM_LIGHTNESS - chroma / 2f
    fun channel(value: Float) = ((value + m) * 255f + 0.5f).toInt().coerceIn(0, 255).toLong()
    return (0xFFL shl 24) or (channel(r) shl 16) or (channel(g) shl 8) or channel(b)
}

/** The named colour that differs most from [accent] (from [customHue] when it is the custom one): manga's first own colour. */
fun contrastingAccent(accent: Accent, customHue: Float): Accent {
    val hue = when (accent) {
        Accent.CUSTOM -> customHue
        else -> hueOf(accent.color ?: return Accent.ORANGE)
    }
    // Slate is nearly grey: its hue says little.
    return RandomAccent.CHOICES.filter { it != Accent.SLATE }.maxBy { choice ->
        val apart = kotlin.math.abs(hueOf(choice.color!!) - hue) % 360f
        minOf(apart, 360f - apart)
    }
}

/** The named colour closest to a [hue] in degrees: the app icon of a custom accent. */
fun nearestAccent(hue: Float): Accent = RandomAccent.CHOICES.filter { it != Accent.SLATE }.minBy { choice ->
    val apart = kotlin.math.abs(hueOf(choice.color!!) - hue) % 360f
    minOf(apart, 360f - apart)
}

/** The named accent closest to an ARGB [color], as the system takes it from the wallpaper; a nearly grey one gets [Accent.SLATE]. */
fun nearestAccentTo(color: Long): Accent {
    val parts = listOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF)
    val grey = parts.max() - parts.min() < parts.max() * GREY_SATURATION
    return if (grey) Accent.SLATE else nearestAccent(hueOf(color))
}

/** The hue of an ARGB [color] in degrees. */
private fun hueOf(color: Long): Float {
    val r = (color shr 16 and 0xFF) / 255f
    val g = (color shr 8 and 0xFF) / 255f
    val b = (color and 0xFF) / 255f
    val max = maxOf(r, g, b)
    val span = max - minOf(r, g, b)
    if (span == 0f) return 0f
    val sixth = when (max) {
        r -> (g - b) / span
        g -> (b - r) / span + 2f
        else -> (r - g) / span + 4f
    }
    return (sixth * 60f + 360f) % 360f
}

private const val GREY_SATURATION = 0.15f
private const val CUSTOM_SATURATION = 0.8f
private const val CUSTOM_LIGHTNESS = 0.62f

/**
 * How the app looks. Stored in shared preferences; read once at start, then kept in memory.
 * The random accent's mode and the colour it picked are settings (backed up, like the accent they
 * replace); the day of its last pick is tied to this phone's clock and lives in [devicePreferences].
 */
class AppearanceSettings(
    private val preferences: KeyValueStore,
    private val devicePreferences: KeyValueStore,
) {
    private val _accent = MutableStateFlow(Accent.fromName(preferences.getString(KEY_ACCENT, null)))
    val accent: StateFlow<Accent> = _accent.asStateFlow()

    private val _randomAccent = MutableStateFlow(AccentRandom.fromName(preferences.getString(KEY_ACCENT_RANDOM, null)))

    /** Whether the accent changes by itself, and how often. */
    val randomAccent: StateFlow<AccentRandom> = _randomAccent.asStateFlow()

    private val _customHue = MutableStateFlow(storedHue(KEY_CUSTOM_HUE))

    /** The hue (0–360°) of [Accent.CUSTOM]. */
    val customHue: StateFlow<Float> = _customHue.asStateFlow()

    private val _mangaAccentOn = MutableStateFlow(preferences.getBoolean(KEY_MANGA_ACCENT_ON, false))

    /** Whether manga has an accent of its own ([mangaAccent]); off by default. */
    val mangaAccentOn: StateFlow<Boolean> = _mangaAccentOn.asStateFlow()

    private val _mangaAccent = MutableStateFlow(storedMangaAccent())

    /** Manga's accent, used while [mangaAccentOn]. The random accent never changes it. */
    val mangaAccent: StateFlow<Accent> = _mangaAccent.asStateFlow()

    private val _mangaCustomHue = MutableStateFlow(storedHue(KEY_MANGA_CUSTOM_HUE))

    /** The hue (0–360°) of [mangaAccent] when it is [Accent.CUSTOM]. */
    val mangaCustomHue: StateFlow<Float> = _mangaCustomHue.asStateFlow()

    private val _showDifficulty = MutableStateFlow(preferences.getBoolean(KEY_SHOW_DIFFICULTY, true))

    /** Whether library covers show the book's difficulty in a corner. */
    val showDifficulty: StateFlow<Boolean> = _showDifficulty.asStateFlow()

    private val _showPreviousSentence = MutableStateFlow(preferences.getBoolean(KEY_SHOW_PREVIOUS_SENTENCE, false))

    /** Whether the lookup panel shows the sentence before the tapped one (off until switched on). */
    val showPreviousSentence: StateFlow<Boolean> = _showPreviousSentence.asStateFlow()

    private val _showWordFrequency = MutableStateFlow(preferences.getBoolean(KEY_SHOW_WORD_FREQUENCY, true))

    /**
     * Whether the Words list shows how common each word is. On by default; nothing shows
     * without a frequency dictionary.
     */
    val showWordFrequency: StateFlow<Boolean> = _showWordFrequency.asStateFlow()

    private val _showExamples = MutableStateFlow(preferences.getBoolean(KEY_SHOW_EXAMPLES, false))

    /**
     * Whether the lookup panel shows example sentences (Tatoeba, an optional download). Off until
     * switched on; backed up, but the file is not.
     */
    val showExamples: StateFlow<Boolean> = _showExamples.asStateFlow()

    private val _showPitch = MutableStateFlow(preferences.getBoolean(KEY_SHOW_PITCH, true))

    /**
     * Whether the lookup panel draws the pitch accent over the reading (on by default). Only the
     * display: the pitch dictionaries stay installed and Anki cards still carry the pitch.
     */
    val showPitch: StateFlow<Boolean> = _showPitch.asStateFlow()

    private val _fullMeanings = MutableStateFlow(preferences.getBoolean(KEY_FULL_MEANINGS, false))

    /** A looked-up word opens with all its meanings, examples and dictionaries. */
    val fullMeanings: StateFlow<Boolean> = _fullMeanings.asStateFlow()

    fun setFullMeanings(full: Boolean) {
        _fullMeanings.value = full
        preferences.edit { putBoolean(KEY_FULL_MEANINGS, full) }
    }

    private val _lowPanel = MutableStateFlow(preferences.getBoolean(KEY_LOW_PANEL, false))

    /** The lookup panel opens over the lower third of the screen instead of half of it. */
    val lowPanel: StateFlow<Boolean> = _lowPanel.asStateFlow()

    fun setLowPanel(low: Boolean) {
        _lowPanel.value = low
        preferences.edit { putBoolean(KEY_LOW_PANEL, low) }
    }

    private val _showBookCount = MutableStateFlow(preferences.getBoolean(KEY_SHOW_BOOK_COUNT, true))

    /**
     * Whether the lookup panel shows how often a word occurs in the open book ("N× in this book",
     * on by default; only for graded books).
     */
    val showBookCount: StateFlow<Boolean> = _showBookCount.asStateFlow()

    private val _lookupTextPercent = MutableStateFlow(readLookupTextPercent())

    /** The size of the lookup panel's text in percent of the usual ([LOOKUP_TEXT_MIN]..[LOOKUP_TEXT_MAX]); 100 by default. */
    val lookupTextPercent: StateFlow<Int> = _lookupTextPercent.asStateFlow()

    /** The reader chose [accent] by hand: the random accent turns off. */
    fun setAccent(accent: Accent) {
        _accent.value = accent
        _randomAccent.value = AccentRandom.OFF
        preferences.edit {
            putString(KEY_ACCENT, accent.name)
            putString(KEY_ACCENT_RANDOM, AccentRandom.OFF.name)
        }
    }

    /** Sets how often the accent changes; a random mode picks a colour now, on day [today]. */
    fun setRandomAccent(mode: AccentRandom, today: Long, roll: (Int) -> Int = Random::nextInt) {
        if (mode == _randomAccent.value) return
        _randomAccent.value = mode
        preferences.edit { putString(KEY_ACCENT_RANDOM, mode.name) }
        refreshRandomAccent(today, newLaunch = true, roll)
    }

    /** Picks a new accent if the mode says one is due ([RandomAccent.next]); [today] is the day by `DayClock`. */
    fun refreshRandomAccent(today: Long, newLaunch: Boolean, roll: (Int) -> Int = Random::nextInt) {
        val lastDay = if (devicePreferences.contains(KEY_ACCENT_RANDOM_DAY)) devicePreferences.getLong(KEY_ACCENT_RANDOM_DAY, 0L) else null
        val next = RandomAccent.next(_randomAccent.value, _accent.value, lastDay, today, newLaunch, roll, avoid = _mangaAccent.value.takeIf { _mangaAccentOn.value }) ?: return
        _accent.value = next
        preferences.edit { putString(KEY_ACCENT, next.name) }
        devicePreferences.edit { putLong(KEY_ACCENT_RANDOM_DAY, today) }
    }

    fun setCustomHue(hue: Float) {
        _customHue.value = hue.coerceIn(0f, 360f)
        preferences.edit { putFloat(KEY_CUSTOM_HUE, _customHue.value) }
    }

    /** The first time, manga gets the named colour that differs most from the books' one. */
    fun setMangaAccentOn(on: Boolean) {
        if (on && !preferences.contains(KEY_MANGA_ACCENT)) setMangaAccent(contrastingAccent(_accent.value, _customHue.value))
        _mangaAccentOn.value = on
        preferences.edit { putBoolean(KEY_MANGA_ACCENT_ON, on) }
    }

    fun setMangaAccent(accent: Accent) {
        _mangaAccent.value = accent
        preferences.edit { putString(KEY_MANGA_ACCENT, accent.name) }
    }

    fun setMangaCustomHue(hue: Float) {
        _mangaCustomHue.value = hue.coerceIn(0f, 360f)
        preferences.edit { putFloat(KEY_MANGA_CUSTOM_HUE, _mangaCustomHue.value) }
    }

    private val _librarySort = MutableStateFlow(preferences.getString(KEY_LIBRARY_SORT, null))

    /** The library's order, as a `LibrarySort` name; null for the default. */
    val librarySort: StateFlow<String?> = _librarySort.asStateFlow()

    private val _hideFinished = MutableStateFlow(preferences.getBoolean(KEY_HIDE_FINISHED, false))

    /** Finished books and manga stay off their shelves until asked for (the finished filter, a search). */
    val hideFinished: StateFlow<Boolean> = _hideFinished.asStateFlow()

    private val _shelfAsList = MutableStateFlow(preferences.getBoolean(KEY_SHELF_AS_LIST, false))

    /** Books and manga stand in a list with their whole titles instead of as covers. */
    val shelfAsList: StateFlow<Boolean> = _shelfAsList.asStateFlow()

    private val _coverSize = MutableStateFlow(coverSizeOf(preferences.getString(KEY_COVER_SIZE, null)))

    /** How large the covers on both shelves are, which decides how many stand side by side. */
    val coverSize: StateFlow<CoverSize> = _coverSize.asStateFlow()

    private val _sounds = MutableStateFlow(preferences.getBoolean(KEY_SOUNDS, false))

    /** Whether short interface sounds play (reviews, milestones); off until switched on. */
    val sounds: StateFlow<Boolean> = _sounds.asStateFlow()

    private val _animations = MutableStateFlow(preferences.getBoolean(KEY_ANIMATIONS, true))

    /** Whether the interface animates (on by default); E-ink mode and the phone's own setting still turn it off. */
    val animations: StateFlow<Boolean> = _animations.asStateFlow()

    fun setAnimations(on: Boolean) {
        _animations.value = on
        preferences.edit { putBoolean(KEY_ANIMATIONS, on) }
    }

    private val _lookupAnimation = MutableStateFlow(preferences.getBoolean(KEY_LOOKUP_ANIMATION, true))

    /** Whether the lookup panel animates when opening (on by default); off makes taps snap open immediately. */
    val lookupAnimation: StateFlow<Boolean> = _lookupAnimation.asStateFlow()

    fun setLookupAnimation(on: Boolean) {
        _lookupAnimation.value = on
        preferences.edit { putBoolean(KEY_LOOKUP_ANIMATION, on) }
    }

    private val _accentIcon = MutableStateFlow(devicePreferences.getBoolean(KEY_ACCENT_ICON, false))

    /** Whether the app's icon takes the accent colour. Of this device only: launchers differ in what they make of it. */
    val accentIcon: StateFlow<Boolean> = _accentIcon.asStateFlow()

    fun setAccentIcon(on: Boolean) {
        _accentIcon.value = on
        devicePreferences.edit { putBoolean(KEY_ACCENT_ICON, on) }
    }

    /** The colour of the app's icon now, always that of the books. [system]: the system's own accent (ARGB), null if it has none. */
    fun iconAccent(system: Long?): Accent = when {
        !_accentIcon.value -> Accent.DEFAULT
        _accent.value == Accent.SYSTEM -> system?.let(::nearestAccentTo) ?: Accent.DEFAULT
        _accent.value == Accent.CUSTOM -> nearestAccent(_customHue.value)
        else -> _accent.value
    }

    private val _eInk = MutableStateFlow(devicePreferences.getBoolean(KEY_EINK, false))

    /**
     * Whether the reader's E-ink mode is on, mirrored from ttu's storage (where the setting lives)
     * so the interface can drop its animations too. Tied to ttu's copy on this phone, so not backed up.
     */
    val eInk: StateFlow<Boolean> = _eInk.asStateFlow()

    fun setEInk(on: Boolean) {
        if (on == _eInk.value) return
        _eInk.value = on
        devicePreferences.edit { putBoolean(KEY_EINK, on) }
    }

    fun setSounds(on: Boolean) {
        _sounds.value = on
        preferences.edit { putBoolean(KEY_SOUNDS, on) }
    }

    fun setShelfAsList(list: Boolean) {
        _shelfAsList.value = list
        preferences.edit { putBoolean(KEY_SHELF_AS_LIST, list) }
    }

    private val _shelfStacks = MutableStateFlow(stacksOf(preferences.getString(KEY_SHELF_STACKS, null)))

    /** Which books stand on the shelf together as one stacked cover. */
    val shelfStacks: StateFlow<ShelfStacks> = _shelfStacks.asStateFlow()

    fun setShelfStacks(stacks: ShelfStacks) {
        _shelfStacks.value = stacks
        preferences.edit { putString(KEY_SHELF_STACKS, stacks.name) }
    }

    private val _seriesApart = MutableStateFlow(preferences.getStringSet(KEY_SERIES_APART, null).orEmpty())

    /** Series the reader wants as single books (`SeriesTitle` keys). */
    val seriesApart: StateFlow<Set<String>> = _seriesApart.asStateFlow()

    fun setSeriesApart(keys: Set<String>) {
        _seriesApart.value = keys
        preferences.edit { putStringSet(KEY_SERIES_APART, keys) }
    }

    fun setCoverSize(size: CoverSize) {
        _coverSize.value = size
        preferences.edit { putString(KEY_COVER_SIZE, size.name) }
    }

    fun setHideFinished(hide: Boolean) {
        _hideFinished.value = hide
        preferences.edit { putBoolean(KEY_HIDE_FINISHED, hide) }
    }

    fun setLibrarySort(name: String) {
        _librarySort.value = name
        preferences.edit { putString(KEY_LIBRARY_SORT, name) }
    }

    /** A Words list's order, as a `WordSort` name, under [key] ([KEY_WORDS_SORT_LEARNING], [KEY_WORDS_SORT_KNOWN]); null for the default. */
    fun wordsSort(key: String): String? = preferences.getString(key, null)

    fun setWordsSort(key: String, name: String) {
        preferences.edit { putString(key, name) }
    }

    fun setShowDifficulty(show: Boolean) {
        _showDifficulty.value = show
        preferences.edit { putBoolean(KEY_SHOW_DIFFICULTY, show) }
    }

    fun setShowPreviousSentence(show: Boolean) {
        _showPreviousSentence.value = show
        preferences.edit { putBoolean(KEY_SHOW_PREVIOUS_SENTENCE, show) }
    }

    fun setShowWordFrequency(show: Boolean) {
        _showWordFrequency.value = show
        preferences.edit { putBoolean(KEY_SHOW_WORD_FREQUENCY, show) }
    }

    fun setShowExamples(show: Boolean) {
        _showExamples.value = show
        preferences.edit { putBoolean(KEY_SHOW_EXAMPLES, show) }
    }

    fun setShowPitch(show: Boolean) {
        _showPitch.value = show
        preferences.edit { putBoolean(KEY_SHOW_PITCH, show) }
    }

    fun setShowBookCount(show: Boolean) {
        _showBookCount.value = show
        preferences.edit { putBoolean(KEY_SHOW_BOOK_COUNT, show) }
    }

    /** Stores the lookup text size, snapped to a step of [LOOKUP_TEXT_STEP] within the range. */
    fun setLookupTextPercent(percent: Int) {
        val snapped = snapLookupTextPercent(percent)
        _lookupTextPercent.value = snapped
        preferences.edit { putInt(KEY_LOOKUP_TEXT_PERCENT, snapped) }
    }

    private fun readLookupTextPercent(): Int =
        if (preferences.contains(KEY_LOOKUP_TEXT_PERCENT)) {
            snapLookupTextPercent(preferences.getInt(KEY_LOOKUP_TEXT_PERCENT, LOOKUP_TEXT_DEFAULT))
        } else {
            LOOKUP_TEXT_DEFAULT
        }

    private fun storedMangaAccent(): Accent =
        Accent.entries.firstOrNull { it.name == preferences.getString(KEY_MANGA_ACCENT, null) }
            ?: contrastingAccent(_accent.value, _customHue.value)

    /** The stored hue within 0..360; a damaged value (NaN, out of range) falls back to the default. */
    private fun storedHue(key: String): Float =
        preferences.getFloat(key, DEFAULT_CUSTOM_HUE).takeIf { it.isFinite() && it in 0f..360f } ?: DEFAULT_CUSTOM_HUE

    /** Reads the stored values again (a backup was restored). */
    fun reload() {
        _lookupTextPercent.value = readLookupTextPercent()
        _showPitch.value = preferences.getBoolean(KEY_SHOW_PITCH, true)
        _showBookCount.value = preferences.getBoolean(KEY_SHOW_BOOK_COUNT, true)
        _fullMeanings.value = preferences.getBoolean(KEY_FULL_MEANINGS, false)
        _lowPanel.value = preferences.getBoolean(KEY_LOW_PANEL, false)
        _accent.value = Accent.fromName(preferences.getString(KEY_ACCENT, null))
        _randomAccent.value = AccentRandom.fromName(preferences.getString(KEY_ACCENT_RANDOM, null))
        _customHue.value = storedHue(KEY_CUSTOM_HUE)
        _mangaAccentOn.value = preferences.getBoolean(KEY_MANGA_ACCENT_ON, false)
        _mangaAccent.value = storedMangaAccent()
        _mangaCustomHue.value = storedHue(KEY_MANGA_CUSTOM_HUE)
        _showDifficulty.value = preferences.getBoolean(KEY_SHOW_DIFFICULTY, true)
        _librarySort.value = preferences.getString(KEY_LIBRARY_SORT, null)
        _shelfAsList.value = preferences.getBoolean(KEY_SHELF_AS_LIST, false)
        _coverSize.value = coverSizeOf(preferences.getString(KEY_COVER_SIZE, null))
        _hideFinished.value = preferences.getBoolean(KEY_HIDE_FINISHED, false)
        _shelfStacks.value = stacksOf(preferences.getString(KEY_SHELF_STACKS, null))
        _seriesApart.value = preferences.getStringSet(KEY_SERIES_APART, null).orEmpty()
        _showPreviousSentence.value = preferences.getBoolean(KEY_SHOW_PREVIOUS_SENTENCE, false)
        _showWordFrequency.value = preferences.getBoolean(KEY_SHOW_WORD_FREQUENCY, true)
        _showExamples.value = preferences.getBoolean(KEY_SHOW_EXAMPLES, false)
        _sounds.value = preferences.getBoolean(KEY_SOUNDS, false)
        _animations.value = preferences.getBoolean(KEY_ANIMATIONS, true)
        _lookupAnimation.value = preferences.getBoolean(KEY_LOOKUP_ANIMATION, true)
    }

    companion object {
        const val KEY_ACCENT = "accent"
        const val KEY_ACCENT_RANDOM = "accent_random"

        /** In the device preferences: the day (epoch day) the random accent last picked. */
        const val KEY_ACCENT_RANDOM_DAY = "accent_random_day"
        const val KEY_SHOW_DIFFICULTY = "show_difficulty"
        const val KEY_SHOW_PREVIOUS_SENTENCE = "show_previous_sentence"
        const val KEY_SHOW_WORD_FREQUENCY = "show_word_frequency"
        const val KEY_SHOW_EXAMPLES = "show_examples"
        const val KEY_SHOW_PITCH = "show_pitch_accent"
        const val KEY_SHOW_BOOK_COUNT = "show_book_count"
        const val KEY_FULL_MEANINGS = "lookup_full_meanings"
        const val KEY_LOW_PANEL = "lookup_low_panel"
        const val KEY_LOOKUP_TEXT_PERCENT = "lookup_text_percent"
        const val KEY_SOUNDS = "ui_sounds"
        const val KEY_ANIMATIONS = "ui_animations"
        const val KEY_LOOKUP_ANIMATION = "lookup_panel_animation"
        const val KEY_ACCENT_ICON = "accent_icon"
        const val KEY_EINK = "eink_mirror"
        const val KEY_LIBRARY_SORT = "library_sort"
        const val KEY_SHELF_AS_LIST = "library_as_list"
        const val KEY_COVER_SIZE = "library_cover_size"
        const val KEY_SHELF_STACKS = "library_stacks"
        const val KEY_SERIES_APART = "library_series_apart"

        private fun stacksOf(name: String?) = ShelfStacks.entries.firstOrNull { it.name == name } ?: ShelfStacks.FOLDERS_AND_SERIES

        private fun coverSizeOf(name: String?) = CoverSize.entries.firstOrNull { it.name == name } ?: CoverSize.MEDIUM
        const val KEY_HIDE_FINISHED = "library_hide_finished"
        const val KEY_WORDS_SORT_LEARNING = "words_sort_learning"
        const val KEY_WORDS_SORT_KNOWN = "words_sort_known"
        const val KEY_CUSTOM_HUE = "accent_custom_hue"
        const val KEY_MANGA_ACCENT_ON = "manga_accent_on"
        const val KEY_MANGA_ACCENT = "manga_accent"
        const val KEY_MANGA_CUSTOM_HUE = "manga_accent_custom_hue"

        const val LOOKUP_TEXT_MIN = 85
        const val LOOKUP_TEXT_MAX = 150
        const val LOOKUP_TEXT_STEP = 5
        const val LOOKUP_TEXT_DEFAULT = 100

        /** [percent] limited to the range and rounded to the nearest step. */
        fun snapLookupTextPercent(percent: Int): Int {
            val clamped = percent.coerceIn(LOOKUP_TEXT_MIN, LOOKUP_TEXT_MAX)
            return ((clamped + LOOKUP_TEXT_STEP / 2) / LOOKUP_TEXT_STEP * LOOKUP_TEXT_STEP).coerceIn(LOOKUP_TEXT_MIN, LOOKUP_TEXT_MAX)
        }

        /** A sky blue that none of the presets has (#51C5EC). */
        const val DEFAULT_CUSTOM_HUE = 195f
    }
}

/** How large the covers on the shelves are: about four, three or two side by side on a phone. */
enum class CoverSize { SMALL, MEDIUM, LARGE }

/** What the book shelf puts together as one stacked cover. */
enum class ShelfStacks { OFF, FOLDERS, FOLDERS_AND_SERIES }
