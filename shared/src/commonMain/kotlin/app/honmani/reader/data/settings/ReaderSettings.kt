package app.honmani.reader.data.settings

import app.honmani.reader.data.words.WordMarksMode
import java.util.Locale

/** The reader's colours: ttu's themes Honmani offers, or following the system's dark mode. */
enum class ReaderTheme(val storage: String) {
    AUTO("auto"),
    LIGHT("light-theme"),
    SEPIA("ecru-theme"),
    GRAY("gray-theme"),
    BLACK("black-theme"),
}

/** The fonts every phone has; downloaded ones are stored by their family name. */
enum class ReaderFont(val storage: String) {
    /** Mincho, the usual book typeface. */
    SERIF("serif"),

    /** Gothic. */
    SANS("sans-serif"),
}

/** How wide the page-turn zones at the sides are when edge taps are on (`tap-bridge.js` has the widths). */
enum class EdgeZone(val storage: String) {
    /** Beside the text only: a tap on a character near the edge still looks it up. */
    BESIDE("beside"),
    NARROW("narrow"),
    MEDIUM("medium"),
    WIDE("wide"),
    ;

    companion object {
        val DEFAULT = MEDIUM

        fun fromStorage(value: String?): EdgeZone = entries.firstOrNull { it.storage == value } ?: DEFAULT
    }
}

/**
 * The reader settings Honmani shows on its own screen, kept where ッツ Ebook Reader keeps them
 * (its localStorage keys, see `assets/honmani/reader-settings.js`). Missing values are ttu's
 * defaults, or Honmani's where `ttu-defaults.js` sets its own (text size 28).
 */
data class ReaderSettings(
    /** Null: one of ttu's other themes, picked in its full settings. */
    val theme: ReaderTheme? = ReaderTheme.AUTO,
    /** The font family as ttu stores it: a [ReaderFont]'s, a downloaded font's or one from ttu's settings. */
    val font: String = ReaderFont.SERIF.storage,
    val fontSize: Int = DEFAULT_FONT_SIZE,
    val lineHeight: Float = DEFAULT_LINE_HEIGHT,
    /** Free space where the lines begin and end the page, in CSS px: left and right of vertical text, above and below horizontal text. */
    val margin: Int = 0,
    val vertical: Boolean = true,
    val paginated: Boolean = true,
    /** Horizontal continuous scroll snaps cleanly by viewport step (`vertical-snap.js`); off by default. */
    val verticalPageSnap: Boolean = false,
    val furigana: Boolean = true,
    /** ttu's character counter and percentage at the bottom of the page. */
    val showProgress: Boolean = true,
    /** "3 / 12" before the percentage: the page in the chapter (`page-look.js`). */
    val chapterPage: Boolean = true,
    /** Honmani's thin bar along the bottom of the page (`book-frame.js`). */
    val progressBar: Boolean = true,
    /** Which words get a tint in the book (`word-marks.js`). */
    val wordMarks: WordMarksMode = WordMarksMode.DEFAULT,
    val keepScreenOn: Boolean = false,
    /** The phone's volume buttons turn pages in a book (down: next, up: previous). */
    val volumeKeys: Boolean = true,
    /** A tap in the left or right edge of a paginated page turns the page instead of looking up (`tap-bridge.js`); off by default. */
    val edgeTaps: Boolean = false,
    /** How wide the page-turn zones of the edge taps are. */
    val edgeZone: EdgeZone = EdgeZone.DEFAULT,
    /** One-handed reading: both edges turn to the next page, not only the one in reading direction. */
    val edgeForward: Boolean = false,
    /** The next page glides in (`page-turn.js`) instead of just standing there; off by default, never in [eInk]. */
    val pageTurn: Boolean = false,
    /** Selected book text (a long press and its handles) is looked up as a tap is (`tap-bridge.js`). */
    val selectionLookup: Boolean = true,
    /** Furigana is hidden over words the reader knows (`word-marks.js`); off by default. */
    val hideKnownFurigana: Boolean = false,
    /** Sentences with exactly one unknown word are tinted (`word-marks.js`); off by default. */
    val tintOneUnknown: Boolean = false,
    /** Words whose review card is due today get their own tint (`word-marks.js`); on by default. */
    val markDue: Boolean = true,
    /** The status and navigation bars are hidden while a book is open (a swipe from the edge shows them for a moment); off by default. */
    val immersive: Boolean = false,
    /** E-ink mode: black on white, no motion, no shadows and grey marks in the book (`reader-style.js`); off by default. */
    val eInk: Boolean = false,
    /** Book text styled as sans-serif keeps a gothic face instead of the reader's font (`ttu-defaults.js`); off by default. */
    val bookGothic: Boolean = false,
    /** The reader's own CSS for the book text, empty by default (`reader-style.js`, at most [CustomCss.MAX_BYTES] bytes). */
    val customCss: String = "",
) {
    /** Whether the system bars are hidden now: only with a book on screen, never over the library, other tabs or the reader settings. */
    fun hidesBars(atLibrary: Boolean, settingsOpen: Boolean): Boolean = immersive && !atLibrary && !settingsOpen

    /** The values to store, as ttu writes them. */
    fun toStorage(): Map<String, String> = buildMap {
        theme?.let { put(THEME, it.storage) }
        put(FONT, font)
        put(FONT_SIZE, fontSize.toString())
        put(LINE_HEIGHT, String.format(Locale.ROOT, "%.2f", lineHeight).trimEnd('0').trimEnd('.'))
        put(MARGIN, margin.toString())
        put(WRITING_MODE, if (vertical) VERTICAL else HORIZONTAL)
        put(VIEW_MODE, if (paginated) PAGINATED else CONTINUOUS)
        put(VERTICAL_SNAP, flag(verticalPageSnap))
        put(HIDE_FURIGANA, flag(!furigana))
        // ttu's "78 / 3418" reads like pages but counts characters.
        put(CHARACTER_COUNTER, flag(false))
        put(PERCENTAGE, flag(showProgress))
        put(PROGRESS_BAR, flag(progressBar))
        put(CHAPTER_PAGE, flag(chapterPage))
        put(WORD_MARKS, wordMarks.storage)
        put(WAKE_LOCK, flag(keepScreenOn))
        put(VOLUME_KEYS, flag(volumeKeys))
        put(EDGE_TAPS, flag(edgeTaps))
        put(EDGE_ZONE, edgeZone.storage)
        put(EDGE_FORWARD, flag(edgeForward))
        put(PAGE_TURN, flag(pageTurn))
        put(SELECTION_LOOKUP, flag(selectionLookup))
        put(HIDE_KNOWN_FURIGANA, flag(hideKnownFurigana))
        put(TINT_ONE_UNKNOWN, flag(tintOneUnknown))
        put(MARK_DUE, flag(markDue))
        put(IMMERSIVE, flag(immersive))
        put(EINK, flag(eInk))
        put(BOOK_GOTHIC, flag(bookGothic))
        put(CUSTOM_CSS, customCss)
    }

    companion object {
        const val DEFAULT_FONT_SIZE = 28
        const val DEFAULT_LINE_HEIGHT = 1.65f
        val FONT_SIZES = 16..48
        const val MIN_LINE_HEIGHT = 1.2f
        const val MAX_LINE_HEIGHT = 2.4f
        const val MAX_MARGIN = 64
        const val MARGIN_STEP = 4

        private const val THEME = "theme"
        private const val FONT = "fontFamilyGroupOne"
        private const val FONT_SIZE = "fontSize"
        private const val LINE_HEIGHT = "lineHeight"
        private const val MARGIN = "firstDimensionMargin"
        private const val WRITING_MODE = "writingMode"
        private const val VIEW_MODE = "viewMode"
        private const val VERTICAL_SNAP = "honmaniVerticalSnap"
        private const val HIDE_FURIGANA = "hideFurigana"
        private const val CHARACTER_COUNTER = "showCharacterCounter"
        private const val PERCENTAGE = "showPercentage"
        private const val WAKE_LOCK = "enableReaderWakeLock"
        private const val PROGRESS_BAR = "honmaniProgressBar"
        private const val CHAPTER_PAGE = "honmaniChapterPage"
        private const val WORD_MARKS = "honmaniWordMarks"
        private const val VOLUME_KEYS = "honmaniVolumeKeys"
        private const val EDGE_TAPS = "honmaniEdgeTaps"
        private const val EDGE_ZONE = "honmaniEdgeZone"
        private const val EDGE_FORWARD = "honmaniEdgeForward"
        private const val PAGE_TURN = "honmaniPageTurn"
        private const val SELECTION_LOOKUP = "honmaniSelectionLookup"
        private const val HIDE_KNOWN_FURIGANA = "honmaniHideKnownFurigana"
        private const val TINT_ONE_UNKNOWN = "honmaniTintOneUnknown"
        private const val MARK_DUE = "honmaniMarkDue"
        private const val IMMERSIVE = "honmaniImmersive"
        const val EINK = "honmaniEInk"
        private const val BOOK_GOTHIC = "honmaniBookGothic"
        private const val CUSTOM_CSS = "honmaniCustomCss"
        private const val VERTICAL = "vertical-rl"
        private const val HORIZONTAL = "horizontal-tb"
        private const val PAGINATED = "paginated"
        private const val CONTINUOUS = "continuous"

        private fun flag(value: Boolean) = if (value) "1" else "0"

        /** Only the progress counter's values, for the reader's menu (the rest stays as it is). */
        fun progressStorage(show: Boolean): Map<String, String> =
            mapOf(CHARACTER_COUNTER to flag(false), PERCENTAGE to flag(show))

        /** The settings from ttu's stored values ([key] to value, null for unset). */
        fun fromStorage(values: Map<String, String?>): ReaderSettings {
            fun flag(key: String, default: Boolean) = values[key]?.let { it == "1" } ?: default
            val defaults = ReaderSettings()
            return ReaderSettings(
                theme = values[THEME]?.let { stored -> ReaderTheme.entries.firstOrNull { it.storage == stored } }
                    ?: if (values[THEME] == null) ReaderTheme.AUTO else null,
                font = values[FONT]?.takeIf { it.isNotBlank() } ?: defaults.font,
                fontSize = values[FONT_SIZE]?.toDoubleOrNull()?.toInt() ?: defaults.fontSize,
                lineHeight = values[LINE_HEIGHT]?.toFloatOrNull() ?: defaults.lineHeight,
                margin = values[MARGIN]?.toDoubleOrNull()?.takeIf { it.isFinite() }?.toInt()?.coerceAtLeast(0) ?: defaults.margin,
                vertical = values[WRITING_MODE]?.let { it != HORIZONTAL } ?: defaults.vertical,
                paginated = values[VIEW_MODE]?.let { it != CONTINUOUS } ?: defaults.paginated,
                verticalPageSnap = flag(VERTICAL_SNAP, defaults.verticalPageSnap),
                furigana = !flag(HIDE_FURIGANA, !defaults.furigana),
                showProgress = flag(CHARACTER_COUNTER, false) || flag(PERCENTAGE, defaults.showProgress),
                progressBar = flag(PROGRESS_BAR, defaults.progressBar),
                chapterPage = flag(CHAPTER_PAGE, defaults.chapterPage),
                wordMarks = WordMarksMode.fromStorage(values[WORD_MARKS]),
                keepScreenOn = flag(WAKE_LOCK, defaults.keepScreenOn),
                volumeKeys = flag(VOLUME_KEYS, defaults.volumeKeys),
                edgeTaps = flag(EDGE_TAPS, defaults.edgeTaps),
                edgeZone = EdgeZone.fromStorage(values[EDGE_ZONE]),
                edgeForward = flag(EDGE_FORWARD, defaults.edgeForward),
                pageTurn = flag(PAGE_TURN, defaults.pageTurn),
                selectionLookup = flag(SELECTION_LOOKUP, defaults.selectionLookup),
                hideKnownFurigana = flag(HIDE_KNOWN_FURIGANA, defaults.hideKnownFurigana),
                tintOneUnknown = flag(TINT_ONE_UNKNOWN, defaults.tintOneUnknown),
                markDue = flag(MARK_DUE, defaults.markDue),
                immersive = flag(IMMERSIVE, defaults.immersive),
                eInk = flag(EINK, defaults.eInk),
                bookGothic = flag(BOOK_GOTHIC, defaults.bookGothic),
                customCss = values[CUSTOM_CSS]?.takeIf { CustomCss.fits(it) } ?: defaults.customCss,
            )
        }
    }
}
