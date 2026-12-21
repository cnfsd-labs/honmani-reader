package app.honmani.reader.sharedui.settings

/** Destinations reachable from the Settings hub and from Settings search results. */
enum class SharedSettingsPage(val title: String) {
    HUB("Settings"),
    READING("Reading"),
    READER_SETTINGS("Reader settings"),
    APPEARANCE("Appearance"),
    FLASHCARDS("Flashcards & Anki"),
    DICTIONARIES("Dictionaries"),
    OCR_AND_MANGA("OCR & Manga"),
    AI_EXPLAIN("AI Explanation"),
    BOOKS_AND_SYNC("Books & Sync"),
    NETWORK_ACTIVITY("Diagnostics & Network"),
    ABOUT("About Honmani"),
}

/**
 * Single source of truth for every searchable setting in `:shared-ui`.
 * Pure Kotlin strings allow JVM unit tests to verify completeness and search ranking directly.
 */
enum class SharedSettingsEntry(
    val page: SharedSettingsPage,
    val title: String,
    val summary: String,
    val keywords: List<String> = emptyList(),
) {
    // Reading
    READER(
        page = SharedSettingsPage.READER_SETTINGS,
        title = "Reader settings",
        summary = "Font, size, colours, vertical or horizontal text, page turning",
        keywords = listOf("ttu", "epub", "font", "theme", "furigana", "eink", "vertical", "horizontal"),
    ),
    VERTICAL_PAGE_SNAP(
        page = SharedSettingsPage.READER_SETTINGS,
        title = "Snap scroll by screen",
        summary = "In horizontal continuous scroll, snap cleanly by viewport height",
        keywords = listOf("continuous", "scroll", "snap", "viewport", "horizontal"),
    ),
    PREVIOUS_SENTENCE(
        page = SharedSettingsPage.READING,
        title = "Show previous sentence",
        summary = "Shows the sentence before the tapped one in the lookup panel",
        keywords = listOf("context", "lookup", "panel"),
    ),
    LOOKUP_TEXT_SIZE(
        page = SharedSettingsPage.READING,
        title = "Lookup text size",
        summary = "Scales the text inside the dictionary lookup panel",
        keywords = listOf("dictionary", "scale", "font", "size"),
    ),
    LOOKUP_ANIMATION(
        page = SharedSettingsPage.READING,
        title = "Animate lookup panel",
        summary = "Turn off to snap the lookup panel open immediately",
        keywords = listOf("motion", "instant", "speed"),
    ),
    PITCH(
        page = SharedSettingsPage.READING,
        title = "Show pitch accent",
        summary = "Draw pitch accent downsteps over readings in the lookup panel",
        keywords = listOf("kanjium", "accent", "downstep", "mora"),
    ),
    BOOK_COUNT(
        page = SharedSettingsPage.READING,
        title = "Show uses in this book",
        summary = "How often a looked-up word appears in the current book",
        keywords = listOf("frequency", "occurrences", "count"),
    ),
    EXAMPLES(
        page = SharedSettingsPage.READING,
        title = "Example sentences",
        summary = "Show Tatoeba example sentences in the lookup panel",
        keywords = listOf("tatoeba", "sentences"),
    ),

    // Appearance
    ACCENT(
        page = SharedSettingsPage.APPEARANCE,
        title = "Accent colour",
        summary = "Choose the app accent colour or follow system wallpaper colours",
        keywords = listOf("color", "theme", "purple", "blue", "custom"),
    ),
    SOUNDS(
        page = SharedSettingsPage.APPEARANCE,
        title = "Interface sounds",
        summary = "Soft sounds for reviews and milestones",
        keywords = listOf("audio", "chime", "mute"),
    ),
    ANIMATIONS(
        page = SharedSettingsPage.APPEARANCE,
        title = "Animations",
        summary = "Enable or disable transitions and animated spinners",
        keywords = listOf("motion", "reduced", "eink"),
    ),
    COVER_DIFFICULTY(
        page = SharedSettingsPage.APPEARANCE,
        title = "Difficulty on covers",
        summary = "Show each book's difficulty badge in a corner of its cover",
        keywords = listOf("grade", "level", "badge"),
    ),
    WORD_FREQUENCY(
        page = SharedSettingsPage.APPEARANCE,
        title = "Show frequency in Words",
        summary = "Show how common each saved word is using installed frequency lists",
        keywords = listOf("jiten", "rank", "common"),
    ),

    // Flashcards & Anki
    NEW_PER_DAY(
        page = SharedSettingsPage.FLASHCARDS,
        title = "New words per day",
        summary = "Daily cap on new FSRS review cards",
        keywords = listOf("fsrs", "review", "limit", "flashcards"),
    ),
    REVIEWS_PER_DAY(
        page = SharedSettingsPage.FLASHCARDS,
        title = "Reviews per day",
        summary = "Daily cap on due FSRS review cards",
        keywords = listOf("fsrs", "review", "limit", "flashcards"),
    ),
    REVIEW_IN_PANEL(
        page = SharedSettingsPage.FLASHCARDS,
        title = "Review due words while reading",
        summary = "Offer Forgot / Got it inline when tapping a due word",
        keywords = listOf("fsrs", "panel", "lookup", "due"),
    ),
    ANKI_CARDS(
        page = SharedSettingsPage.FLASHCARDS,
        title = "Anki export",
        summary = "Deck name, card style, and Add-to-Anki controls",
        keywords = listOf("ankidroid", "deck", "flashcards", "mining"),
    ),
    ANKI_CONNECT(
        page = SharedSettingsPage.FLASHCARDS,
        title = "AnkiConnect (Desktop)",
        summary = "Connect locally to Anki Desktop on 127.0.0.1:8765 (loopback only)",
        keywords = listOf("anki", "ankiconnect", "127.0.0.1", "8765", "desktop", "loopback", "test"),
    ),
    DICTIONARIES(
        page = SharedSettingsPage.DICTIONARIES,
        title = "Dictionaries",
        summary = "Install, reorder, enable, or remove Yomitan dictionaries",
        keywords = listOf("jitendex", "jmdict", "kanjidic", "jiten", "kanjium", "yomitan", "zip"),
    ),

    // OCR & Manga
    OCR_MODELS(
        page = SharedSettingsPage.OCR_AND_MANGA,
        title = "PDF OCR models (NDLOCR-Lite)",
        summary = "Download or remove on-device Japanese PDF OCR models (~157 MB)",
        keywords = listOf("pdf", "ocr", "ndlocr", "ndl", "onnx", "scan", "epub"),
    ),
    MANGA_OCR_MODELS(
        page = SharedSettingsPage.OCR_AND_MANGA,
        title = "Manga OCR models",
        summary = "Download or remove comic-text-detector and Manga-OCR models (~211 MB)",
        keywords = listOf("manga", "ocr", "bubble", "comic", "onnx", "detector"),
    ),
    MANGA_FOLDERS(
        page = SharedSettingsPage.OCR_AND_MANGA,
        title = "Manga watched folders",
        summary = "Add Mihon downloads or local manga folders to read in place",
        keywords = listOf("manga", "mihon", "tachiyomi", "cbz", "folder", "watched"),
    ),
    MIHON_AUTO_SYNC(
        page = SharedSettingsPage.OCR_AND_MANGA,
        title = "Auto-apply Mihon backup progress",
        summary = "Automatically apply ahead-only progress from newer .tachibk backups",
        keywords = listOf("mihon", "tachibk", "sync", "manga", "backup", "ahead"),
    ),

    // AI Explanation
    AI_EXPLAIN(
        page = SharedSettingsPage.AI_EXPLAIN,
        title = "AI Explanation",
        summary = "Optional sentence explanations and bubble reread with your own Gemini API key",
        keywords = listOf("ai", "gemini", "explain", "grammar", "api", "key", "byok"),
    ),

    // Books & Sync
    DAILY_GOAL(
        page = SharedSettingsPage.BOOKS_AND_SYNC,
        title = "Daily reading goal",
        summary = "Set a daily reading minute target and track streaks",
        keywords = listOf("goal", "streak", "minutes", "progress"),
    ),
    SYNC_FOLDER(
        page = SharedSettingsPage.BOOKS_AND_SYNC,
        title = "Sync folder",
        summary = "Sync books, words, reviews, and manga progress through a shared folder",
        keywords = listOf("syncthing", "nextcloud", "drive", "folder", "sync"),
    ),
    BACKUP(
        page = SharedSettingsPage.BOOKS_AND_SYNC,
        title = "Backup & restore",
        summary = "Export or restore a Honmani backup archive",
        keywords = listOf("backup", "restore", "export", "zip"),
    ),

    // Diagnostics & About
    NETWORK_ACTIVITY(
        page = SharedSettingsPage.NETWORK_ACTIVITY,
        title = "Network activity & diagnostics",
        summary = "Inspect every host Honmani contacted during this session",
        keywords = listOf("network", "log", "privacy", "diagnostics", "requests"),
    ),
    ABOUT(
        page = SharedSettingsPage.ABOUT,
        title = "About Honmani",
        summary = "Version, GPL-3.0-or-later licence, open-source credits, and privacy policy",
        keywords = listOf("about", "licence", "license", "gpl", "credits", "version", "privacy"),
    ),
    ;
}

/** Pure-Kotlin ranked search across [SharedSettingsEntry.entries]. */
object SharedSettingsSearch {
    fun search(query: String): List<SharedSettingsEntry> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return SharedSettingsEntry.entries

        return SharedSettingsEntry.entries.mapNotNull { entry ->
            val score = score(entry, tokens)
            if (score > 0) entry to score else null
        }.sortedWith(
            compareByDescending<Pair<SharedSettingsEntry, Int>> { it.second }
                .thenBy { it.first.ordinal },
        ).map { it.first }
    }

    private fun score(entry: SharedSettingsEntry, tokens: List<String>): Int {
        val titleLower = entry.title.lowercase()
        val summaryLower = entry.summary.lowercase()
        val keywordsLower = entry.keywords.map { it.lowercase() }
        val pageLower = entry.page.title.lowercase()

        var total = 0
        for (token in tokens) {
            val tokenScore = when {
                titleLower == token -> 100
                titleLower.startsWith(token) -> 80
                titleLower.contains(token) -> 60
                keywordsLower.any { it == token } -> 50
                keywordsLower.any { it.startsWith(token) } -> 40
                keywordsLower.any { it.contains(token) } -> 30
                summaryLower.contains(token) -> 20
                pageLower.contains(token) -> 10
                else -> return 0
            }
            total += tokenScore
        }
        return total
    }
}
