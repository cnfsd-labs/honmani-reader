package app.honmani.reader.sharedui.platform

import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.anki.AnkiAnswerSettings
import app.honmani.reader.anki.AnkiAnswers
import app.honmani.reader.anki.AnkiApi
import app.honmani.reader.anki.AnkiExporter
import app.honmani.reader.anki.AnkiReviews
import app.honmani.reader.anki.AnkiSettings
import app.honmani.reader.anki.AnkiSync
import app.honmani.reader.anki.CardVoice
import app.honmani.reader.anki.VoiceProblem
import app.honmani.reader.anki.WordAudioPlayer
import app.honmani.reader.anki.WordDetails
import app.honmani.reader.anki.WordRecordings
import app.honmani.reader.anki.cardGlossary
import app.honmani.reader.audio.AmbienceOutput
import app.honmani.reader.audio.AmbiencePlayer
import app.honmani.reader.audio.UiSoundPlayer
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.ai.AiResult
import app.honmani.reader.data.ai.AiSettings
import app.honmani.reader.data.ai.AiVisionException
import app.honmani.reader.data.ai.GeminiClient
import app.honmani.reader.data.backup.AutoBackup
import app.honmani.reader.data.backup.Backup
import app.honmani.reader.data.backup.FolderBackup
import app.honmani.reader.data.backup.FolderTarget
import app.honmani.reader.data.backup.RestoredBooks
import app.honmani.reader.data.backup.SyncFolder
import app.honmani.reader.data.backup.SyncMerge
import app.honmani.reader.data.backup.SyncSettings
import app.honmani.reader.data.backup.withoutCatalogs
import app.honmani.reader.data.decks.DeckImporter
import app.honmani.reader.data.decks.DeckStore
import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.dictionary.DictionaryImportScheduler
import app.honmani.reader.data.dictionary.DictionaryImporter
import app.honmani.reader.data.dictionary.DictionaryRepository
import app.honmani.reader.data.dictionary.DictionaryUpdateChecker
import app.honmani.reader.data.dictionary.GlossIndex
import app.honmani.reader.data.difficulty.BookGrader
import app.honmani.reader.data.difficulty.BookWordCounts
import app.honmani.reader.data.difficulty.BookWords
import app.honmani.reader.data.difficulty.DifficultyStore
import app.honmani.reader.data.difficulty.Lexicon
import app.honmani.reader.data.difficulty.LexiconLoader
import app.honmani.reader.data.difficulty.LexiconSources
import app.honmani.reader.data.difficulty.Segmenter
import app.honmani.reader.data.difficulty.StoredDifficulty
import app.honmani.reader.data.examples.ExampleSentences
import app.honmani.reader.data.examples.ExampleStore
import app.honmani.reader.data.examples.ReadSentences
import app.honmani.reader.data.fonts.FontStore
import app.honmani.reader.data.library.BookDao
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.WayBack
import app.honmani.reader.data.library.BookmarkDao
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.Folders
import app.honmani.reader.data.library.HighlightDao
import app.honmani.reader.data.library.LibraryExporter
import app.honmani.reader.data.library.PronunciationDao
import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.data.manga.AniListCovers
import app.honmani.reader.data.manga.AniListTracker
import app.honmani.reader.data.manga.MangaChapter
import app.honmani.reader.data.manga.MangaCoverFinder
import app.honmani.reader.data.manga.MangaGrader
import app.honmani.reader.data.manga.MangaChapterFiles
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaOcrCache
import app.honmani.reader.data.manga.MangaOcrModelStore
import app.honmani.reader.data.manga.MangaOcrScheduler
import app.honmani.reader.data.manga.MangaPageOcrService
import app.honmani.reader.data.manga.MangaPictureStore
import app.honmani.reader.data.manga.MangaPositions
import app.honmani.reader.data.manga.MangaReadAhead
import app.honmani.reader.data.manga.MangaServerNotes
import app.honmani.reader.data.manga.MangaShelf
import app.honmani.reader.data.manga.MangaShelfSettings
import app.honmani.reader.data.manga.MangaTracking
import app.honmani.reader.data.manga.TachibkSync
import app.honmani.reader.data.net.LoginGate
import app.honmani.reader.data.ocr.OcrModelCatalog
import app.honmani.reader.data.ocr.OcrModelStore
import app.honmani.reader.data.ocr.OnnxRuntime
import app.honmani.reader.data.ocr.ParseqRecognizer
import app.honmani.reader.data.ocr.PdfOcrPipeline
import app.honmani.reader.data.ocr.PdfOcrScheduler
import app.honmani.reader.data.ocr.RgbImage
import app.honmani.reader.data.opds.CredentialCipher
import app.honmani.reader.data.opds.OpdsAutoImport
import app.honmani.reader.data.opds.OpdsClient
import app.honmani.reader.data.opds.OpdsRepository
import app.honmani.reader.data.review.BookSentences
import app.honmani.reader.data.review.FoundSentence
import app.honmani.reader.data.review.KeptPasses
import app.honmani.reader.data.review.PanelReview
import app.honmani.reader.data.review.RaisedLimit
import app.honmani.reader.data.review.ReadingPasses
import app.honmani.reader.data.review.Relevance
import app.honmani.reader.data.review.ReviewFilter
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.review.ReviewScope
import app.honmani.reader.data.review.ScopeCount
import app.honmani.reader.data.settings.AmbienceSettings
import app.honmani.reader.data.settings.AppearanceSettings
import app.honmani.reader.data.settings.DaySettings
import app.honmani.reader.data.settings.DownloadSettings
import app.honmani.reader.data.settings.EdgeTapsHint
import app.honmani.reader.data.settings.HighlightSettings
import app.honmani.reader.data.settings.LibraryFolderView
import app.honmani.reader.data.settings.OnboardingSettings
import app.honmani.reader.data.settings.ReadAloudSettings
import app.honmani.reader.data.settings.ReaderMenuHint
import app.honmani.reader.data.settings.ReadingGoalSettings
import app.honmani.reader.data.settings.ReadingTimeSettings
import app.honmani.reader.data.settings.RefoldExportSettings
import app.honmani.reader.data.settings.ReminderSettings
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.data.settings.ReviewSwipeHint
import app.honmani.reader.data.settings.SearchHistory
import app.honmani.reader.data.settings.WidgetSettings
import app.honmani.reader.data.stats.FinishedBookDao
import app.honmani.reader.data.stats.MilestoneStore
import app.honmani.reader.data.stats.ReadingDao
import app.honmani.reader.data.stats.ReadingDayEntity
import app.honmani.reader.data.stats.ReadingStore
import app.honmani.reader.data.stats.ReadingTracker
import app.honmani.reader.data.stats.SkillTracker
import app.honmani.reader.data.sync.EpubPositions
import app.honmani.reader.data.sync.KoSyncClient
import app.honmani.reader.data.sync.KoSyncSettings
import app.honmani.reader.data.sync.KoSyncStatus
import app.honmani.reader.data.sync.ProgressSync
import app.honmani.reader.data.sync.RubyText
import app.honmani.reader.data.sync.SectionStarts
import app.honmani.reader.data.sync.UnsentPositions
import app.honmani.reader.data.time.DayClock
import app.honmani.reader.data.words.Ahead
import app.honmani.reader.data.words.BookCoverage
import app.honmani.reader.data.words.BookRoad
import app.honmani.reader.data.words.ChapterAhead
import app.honmani.reader.data.words.ChapterLengths
import app.honmani.reader.data.words.KanjiMap
import app.honmani.reader.data.words.KnownBatchRepository
import app.honmani.reader.data.words.LookedUpWord
import app.honmani.reader.data.words.LookupOrigin
import app.honmani.reader.data.words.LookupRecorder
import app.honmani.reader.data.words.ReadStretchStore
import app.honmani.reader.data.words.ReadStretches
import app.honmani.reader.data.words.SpellingVariants
import app.honmani.reader.data.words.UnknownWords
import app.honmani.reader.data.words.WelcomeBack
import app.honmani.reader.data.words.WordDao
import app.honmani.reader.data.words.WordEntity
import app.honmani.reader.data.words.WordKnowledge
import app.honmani.reader.data.words.WordKnowledgeTracker
import app.honmani.reader.data.words.WordMarker
import app.honmani.reader.data.words.WordProgressStore
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.data.words.WordStatus
import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkPurpose
import app.honmani.reader.known.KnownWordResolver
import app.honmani.reader.known.KnownWords
import app.honmani.reader.known.RankedWord
import app.honmani.reader.known.WaniKaniToken
import app.honmani.reader.lookup.DictionaryLookup
import app.honmani.reader.lookup.Furigana
import app.honmani.reader.lookup.JapaneseText
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.lookup.RadicalIndex
import app.honmani.reader.lookup.Romaji
import app.honmani.reader.lookup.TextReading
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.KeyValueStore
import app.honmani.reader.platform.inWriteTransaction
import app.honmani.reader.readaloud.LibraryAudiobooks
import app.honmani.reader.sharedui.manga.MangaFolders
import app.honmani.reader.sharedui.manga.MangaPictures
import app.honmani.reader.sharedui.manga.MangaServers
import app.honmani.reader.sharedui.manga.deleteOnlineCovers
import app.honmani.reader.sharedui.manga.startChapterOcr
import app.honmani.reader.sharedui.manga.writeOnlineCover
import app.honmani.reader.sharedui.ocr.ModelDownload
import app.honmani.reader.ui.library.PickedFile
import app.honmani.reader.ui.reader.TtuLibrary
import app.honmani.reader.ui.reader.TtuLibraryException
import app.honmani.reader.ui.settings.ambienceRecording
import app.honmani.reader.ui.words.LEARN_MORE
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.StringResource

/**
 * Manual dependency container, the same on Android and Windows. Objects are created lazily and live as
 * long as the process. What differs per platform is abstract here.
 */
abstract class HonmaniContainer {
    abstract val database: HonmaniDatabase

    /** The app's own files: the books, their covers and everything worked out from them. */
    abstract val filesDir: File

    /** Files that stay on this device and can be made or downloaded again. */
    protected abstract val noBackupDir: File

    /** Files that may go at any time. */
    abstract val cacheDir: File

    /** Honmani's version, as Settings → About shows it. */
    abstract val appVersion: String

    /** The reader's choices; the only file Android's cloud backup keeps. */
    abstract val settingsStore: KeyValueStore

    /**
     * What only makes sense on this device, never backed up: with the database and the books left
     * out of backup, a restored "first start done" would skip the dictionary download.
     */
    abstract val deviceStore: KeyValueStore

    /** A small settings file of its own, for what neither belongs in a backup nor to the device settings. */
    abstract fun smallStore(name: String): KeyValueStore

    /** One for the app: catalogue passwords and the Google key share its key. */
    protected abstract val credentialCipher: CredentialCipher

    /** Folders the reader chose. */
    protected abstract val folderTarget: FolderTarget

    /** A file that comes with the app, such as a sample book ("samples/…"); null if it is not there. */
    abstract fun openAsset(path: String): InputStream?

    /** Whether the reader page takes a new book in as soon as it is added; false: when it is first opened. */
    open val readerTakesNewBooks: Boolean get() = true

    /** The library's audiobooks; null where the app has none. */
    open val audiobooks: LibraryAudiobooks? get() = null

    /** PDFs picked for text recognition wait here for the reader's answer. */
    val pdfPendingDir: File by lazy { File(noBackupDir, "pdf-ocr-pending") }

    /** Whether Honmani may still read [folder], a handle of [folderTarget]. */
    protected abstract fun mayRead(folder: String): Boolean

    /** The folder behind [handle]; null if it is not usable. */
    abstract fun openDocumentTree(handle: String): DocumentTree?

    /** Writes to the document [handle] of a folder from [openDocumentTree]. */
    abstract fun openOutput(handle: String): OutputStream?

    /** This device's name in backups and sync files. */
    abstract val deviceName: String

    /** A short message over whatever is on screen; also from the background. */
    abstract fun showMessage(text: String)

    /** Deletes the file [handle] an export could not finish. */
    abstract fun deleteOutput(handle: String)

    /** Opens the picked file [handle] with its name; null if it can't be read. */
    abstract fun openPicked(handle: String): PickedFile?

    /** False while the device is set to silent: nothing plays by itself then. */
    open fun mayPlayByItself(): Boolean = true

    /** The kanji by their parts, for the search by radicals; reads a file, so not on the main thread. */
    abstract fun radicalIndex(): RadicalIndex

    /** Timings of a lookup, for the log. */
    open fun logLookup(text: String) = HonmaniLog.d("Honmani.lookup", text)

    protected open val loginGate: LoginGate by lazy { LoginGate() }

    /** Whether the connection is paid by volume (mobile data). */
    protected open fun isMetered(): Boolean = false

    /** Whether the network is a hotspot with a login page. */
    protected open fun isHotspot(): Boolean = false

    abstract val ankiApi: AnkiApi

    /** An Anki that takes answers from outside; null: none here. */
    protected open val ankiReviews: AnkiReviews? = null

    /** Passes answers on to Anki and brings those given there; null without an [ankiReviews]. */
    val ankiAnswers: AnkiAnswers? by lazy {
        ankiReviews?.let { AnkiAnswers(database, deckStore, it, ankiAnswerSettings, reviewRepository, { reviewSettings.knownAfterDays.value }) }
    }

    /** Words answered in Anki meanwhile are not asked again here ([AnkiAnswers.fetch]). */
    fun fetchAnkiAnswers() {
        if (!ankiAnswerSettings.on.value) return
        val answers = ankiAnswers ?: return
        applicationScope.launch(Dispatchers.IO) {
            try {
                if (ankiApi.hasPermission()) answers.fetch()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Another app's provider: asked again next time.
                logWarning("Honmani.anki", "Could not bring answers from AnkiDroid", e)
            }
        }
    }

    /** An answer was given that Anki may want ([ankiAnswers]). */
    protected open fun planAnkiAnswers() = Unit

    /** The device's own voice. */
    abstract val deviceVoice: CardVoice
    abstract val wordAudio: WordAudioPlayer
    abstract val uiSounds: UiSoundPlayer

    /** The background sound while reading (off by default). */
    val ambienceSettings: AmbienceSettings by lazy { AmbienceSettings(settingsStore) }
    val ambience: AmbiencePlayer by lazy {
        AmbiencePlayer(
            ambienceSettings,
            open = ::openAmbienceOutput,
            recording = { scene -> runBlocking { ambienceRecording(scene) } },
            speaking = { uiSounds.readerSpeaking || wordAudio.playing },
            inPrivate = ::heardInPrivate,
        )
    }

    /** The device's sound output for [ambience]; null: none. */
    protected abstract fun openAmbienceOutput(): AmbienceOutput?

    /** Whether sound goes to headphones; false where that is not known. */
    protected open fun heardInPrivate(): Boolean = false

    /** Audio of a sentence in a book's audiobook, for cards; null: the voice speaks. */
    open suspend fun sentenceClip(bookId: Long?, bookTitle: String?, sentence: String): File? = null

    abstract val dictionaryImportScheduler: DictionaryImportScheduler
    abstract val pdfOcrScheduler: PdfOcrScheduler
    abstract val mangaOcrScheduler: MangaOcrScheduler

    /** Grades the books that have no difficulty yet, in the background. */
    protected abstract fun scheduleGrading()

    /** For work that outlives a screen, such as automatic imports. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val dictionaryRepository: DictionaryRepository by lazy {
        DictionaryRepository(database.dictionaryDao(), database.termMetaDao()) { dictionaryImporter.deleteDictionary(it) }
    }

    val dictionaryImporter: DictionaryImporter by lazy { DictionaryImporter(database) }

    val dictionaryDownloader = DictionaryDownloader()

    val dictionaryUpdateChecker: DictionaryUpdateChecker by lazy {
        DictionaryUpdateChecker(
            dao = database.dictionaryDao(),
            fetchText = dictionaryDownloader::fetchText,
            scope = applicationScope,
            log = { HonmaniLog.i("Honmani.dictionaries", it) },
        )
    }

    /** English search: the glosses of each dictionary, indexed in the background ([startGlossIndex]). */
    val glossIndex: GlossIndex by lazy { GlossIndex(database) }

    val dictionaryLookup: DictionaryLookup by lazy {
        DictionaryLookup(database.dictionaryDao(), database.termDao(), database.termMetaDao(), database.kanjiDao(), glossIndex, wordMarker::wordEnds)
    }

    val appearanceSettings: AppearanceSettings by lazy { AppearanceSettings(settingsStore, deviceStore) }

    /** The daily reading goal (Settings; shown in the statistics). */
    val readingGoalSettings: ReadingGoalSettings by lazy { ReadingGoalSettings(settingsStore) }

    /** Whether reading time counts while the lookup panel is open (Settings → Reading). */
    val readingTimeSettings: ReadingTimeSettings by lazy { ReadingTimeSettings(settingsStore) }

    /** The read aloud speed (reader menu → Read aloud). */
    val readAloudSettings: ReadAloudSettings by lazy { ReadAloudSettings(settingsStore) }

    /** The highlight extent chosen last (the lookup panel's Selection / Sentence / Paragraph chips). */
    val highlightSettings: HighlightSettings by lazy { HighlightSettings(settingsStore) }

    /** Where the Refold export left off (Progress). */
    val refoldExportSettings: RefoldExportSettings by lazy { RefoldExportSettings(settingsStore) }

    /** New cards a day, the card front and the days to "known" (Settings → Flashcards). */
    val reviewSettings: ReviewSettings by lazy { ReviewSettings(settingsStore) }

    /** Settings → "Day starts at": when a reading and review day begins. */
    val daySettings: DaySettings by lazy { DaySettings(settingsStore) }

    /** Settings → Books → "Download books over mobile data". */
    val downloadSettings: DownloadSettings by lazy { DownloadSettings(settingsStore) }

    /** Which day a moment belongs to, by [daySettings]; every reading and review day comes from here. */
    val dayClock: DayClock by lazy { DayClock(startHour = { daySettings.startHour.value }) }

    val onboardingSettings: OnboardingSettings by lazy { OnboardingSettings(deviceStore) }
    val readerMenuHint: ReaderMenuHint by lazy { ReaderMenuHint(deviceStore) }
    val wayBack: WayBack by lazy { WayBack(deviceStore) }
    val savedWordsHint: ReaderMenuHint by lazy { ReaderMenuHint(deviceStore, ReaderMenuHint.SAVED_WORDS) }
    val matchHint: ReaderMenuHint by lazy { ReaderMenuHint(deviceStore, ReaderMenuHint.MATCH) }
    val edgeTapsHint: EdgeTapsHint by lazy { EdgeTapsHint(deviceStore) }

    /** The home-screen widget's, where there is one. */
    val widgetSettings: WidgetSettings by lazy { WidgetSettings(deviceStore) }
    val ankiAnswerSettings: AnkiAnswerSettings by lazy { AnkiAnswerSettings(deviceStore) }
    val reminderSettings: ReminderSettings by lazy { ReminderSettings(deviceStore) }
    val reviewSwipeHint: ReviewSwipeHint by lazy { ReviewSwipeHint(deviceStore) }
    val searchHistory: SearchHistory by lazy { SearchHistory(deviceStore) }
    val libraryFolderView: LibraryFolderView by lazy { LibraryFolderView(deviceStore) }

    /** Settings → Books, manga and sync: the folder the library looks in for new books when it opens. */
    val watchedFolder: WatchedFolder by lazy {
        WatchedFolder(
            preferences = deviceStore,
            seenFile = File(noBackupDir, "watched-folder-seen.tsv"),
            target = folderTarget,
            permitted = ::mayRead,
        )
    }

    val booksDir: File by lazy { File(filesDir, "books") }

    val fontsDir: File by lazy { File(filesDir, "fonts") }

    val fontStore: FontStore by lazy { FontStore(fontsDir, applicationScope, { url, destination, onProgress ->
            dictionaryDownloader.download(url, destination, NetworkPurpose.FONT, onProgress = onProgress)
        })
    }

    /** The optional example sentences (Settings → Example sentences), in `files/examples/`. */
    val exampleStore: ExampleStore by lazy {
        ExampleStore(File(filesDir, "examples"), applicationScope, download = { url, destination, onProgress ->
            dictionaryDownloader.download(url, destination, NetworkPurpose.EXAMPLES, onProgress = onProgress)
        })
    }

    val exampleSentences: ExampleSentences by lazy { ExampleSentences(exampleStore, appearanceSettings.showExamples) }

    val bookDao: BookDao by lazy { database.bookDao() }
    val folders: Folders by lazy { Folders(database.folderDao()) }
    val bookmarkDao: BookmarkDao by lazy { database.bookmarkDao() }
    val highlightDao: HighlightDao by lazy { database.highlightDao() }
    val pronunciationDao: PronunciationDao by lazy { database.pronunciationDao() }

    /** For the reading summary's word figures; everything else goes through [wordRepository]. */
    val wordDao: WordDao by lazy { database.wordDao() }

    val bookImporter: BookImporter by lazy {
        BookImporter(bookDao, booksDir, File(filesDir, "covers"), restore = { backup.onBookAdded(it) })
    }

    val wordRepository: WordRepository by lazy {
        WordRepository(
            database,
            onCalledKnown = { id, known -> if (known) reviewRepository.calledKnown(id, reviewSettings.knownAfterDays.value) else reviewRepository.calledLearning(id) },
        )
    }

    val reviewRepository: ReviewRepository by lazy { ReviewRepository(database, startHour = { daySettings.startHour.value }, relevance = ::openBookRelevance, decks = deckStore, starredOnly = reviewSettings.newStarredOnly, keptRaise = RaisedLimit({ reviewSettings.raisedNew }, { reviewSettings.raisedNew = it }), keptPasses = KeptPasses({ reviewSettings.passedOnce }, { reviewSettings.passedOnce = it }), newOrder = { reviewSettings.newOrder.value }, spread = true, schedule = { reviewSettings.schedule }, onAnswer = { if (ankiAnswerSettings.on.value) planAnkiAnswers() }) }

    /** Anki decks added to the review. */
    val deckStore: DeckStore by lazy { DeckStore(File(filesDir, "decks")) }

    val deckImporter: DeckImporter by lazy {
        DeckImporter(
            deckStore, KnownWordResolver(dictionaryLookup), knownWords.batches,
            carriedOver = { reviewRepository.carriedOver(it.stability, it.dueInDays) },
            freeSpace = filesDir::getUsableSpace,
        )
    }

    /** The book being read: the last one opened, unless finished or hidden. */
    private suspend fun openBook(): BookEntity? =
        bookDao.observeAll().first().firstOrNull { it.lastOpenedAt != null }?.takeIf { it.finishedAt == null && !it.hidden }

    /** How soon each word comes up in the book being read, from the reading point on; null without one or before it is graded. */
    private suspend fun openBookRelevance(): ((String) -> Double)? = openBook()?.let { bookFilter(it)?.score }

    /**
     * The words of [book] (or of one of their spellings), ordered by how soon they come up from
     * its reading point; null before the book is graded.
     */
    private suspend fun bookFilter(book: BookEntity): ReviewFilter? {
        val words = withContext(Dispatchers.IO) { difficultyStore.words(book.contentHash) } ?: return null
        val relevance = Relevance.of(words, Relevance.step(book.progress))
        val variants = spellingVariants()
        return ReviewFilter(score = { relevance.of(it, variants.of(it).asList()) }, decks = true, accepts = wordsOf(words.keys, variants))
    }

    private fun wordsOf(words: List<String>, variants: SpellingVariants): (WordEntity) -> Boolean {
        val keys = words.toHashSet()
        return { word -> word.expression in keys || variants.of(word.expression).any { it in keys } }
    }

    /** Counts the cards of a scope, for the choice on the Review page; the words are read once, when this is called. */
    suspend fun scopeCounter(): suspend (ReviewScope) -> ScopeCount {
        val pool = reviewRepository.pool(reviewSettings.newPerDay.value)
        return { scope ->
            withContext(Dispatchers.Default) {
                val book = when (scope) {
                    ReviewScope.ThisBook -> openBook()
                    is ReviewScope.Book -> bookDao.find(scope.id)
                    else -> null
                }
                if (book != null) {
                    // Without the order of new words ([bookFilter]), which costs more than the count.
                    val words = withContext(Dispatchers.IO) { difficultyStore.words(book.contentHash) }
                    if (words == null) ScopeCount(0, 0) else pool.count(decks = true, accepts = wordsOf(words.keys, spellingVariants()))
                } else {
                    val filter = reviewFilter(scope)
                    if (filter == null) pool.count { true } else pool.count(filter.decks, filter.early, filter.accepts)
                }
            }
        }
    }

    /** What the next review session draws from (the Review card's chips); not kept across starts of the app. */
    val reviewScope = MutableStateFlow<ReviewScope>(ReviewScope.Due)

    /** The words [scope] takes; null for [ReviewScope.Due] and [ReviewScope.DueOnly]. A book not graded yet takes none. */
    suspend fun reviewFilter(scope: ReviewScope): ReviewFilter? = when (scope) {
        ReviewScope.Due, ReviewScope.DueOnly -> null
        ReviewScope.ThisBook -> openBook()?.let { bookFilter(it) } ?: ReviewFilter { false }
        is ReviewScope.Book -> bookDao.find(scope.id)?.let { bookFilter(it) } ?: ReviewFilter { false }
        is ReviewScope.Deck -> deckStore.all().let { decks -> decks.firstOrNull { it.id == scope.id } ?: decks.firstOrNull { it.name == scope.name } }?.let { deck ->
            ReviewFilter(score = { word -> deck.place(word)?.let { -it.toDouble() } ?: Double.NEGATIVE_INFINITY }, decks = true, early = false, deck = deck.id) {
                deck.card(WordRepository.key(it.expression, it.reading)) != null
            }
        } ?: ReviewFilter { false }
        ReviewScope.Starred -> ReviewFilter { it.starred }
        // Known words whose review is due too, so it never has fewer cards than today.
        ReviewScope.AllLearning -> ReviewFilter { true }
    }

    val ankiSettings: AnkiSettings by lazy {
        AnkiSettings(settingsStore, credentialCipher, deviceStore)
    }

    val waniKaniToken: WaniKaniToken by lazy { WaniKaniToken(deviceStore, credentialCipher) }
    val koSyncSettings: KoSyncSettings by lazy { KoSyncSettings(deviceStore, credentialCipher) }

    val koSyncStatus: KoSyncStatus by lazy { KoSyncStatus(deviceStore) }

    val koSyncClient: KoSyncClient by lazy { KoSyncClient(logins = loginGate) }

    val progressSync: ProgressSync by lazy {
        ProgressSync(
            settings = koSyncSettings,
            client = koSyncClient,
            books = bookDao,
            bookFile = bookImporter::bookFile,
            scope = applicationScope,
            device = "Honmani ($deviceName)",
            unsent = UnsentPositions(File(filesDir, "sync-unsent.json")),
            status = koSyncStatus,
            jumped = { ttuId, characters -> readingTracker.onJump(ttuId, characters) },
        ).also(::resendWhenOnline)
    }

    /** Sends pages read without a connection when there is one again. */
    protected open fun resendWhenOnline(sync: ProgressSync) = Unit

    /** Audio for cards waits here until Anki has copied it (on Android see `res/xml/file_paths.xml`). */
    private val ankiAudioDir get() = File(cacheDir, "anki-audio")

    val knownWords: KnownWords by lazy {
        KnownWords(
            resolver = KnownWordResolver(dictionaryLookup),
            batches = KnownBatchRepository(database),
            // The list alone counts here: without a word dictionary the reader is asked for one, not for the list again.
            frequencyDictionary = {
                LexiconSources.frequencyOf(database.dictionaryDao().enabledReady()) { database.difficultyDao().hasFrequencies(it.id) }
                    ?.let { it.id to it.title }
            },
            hasWordDictionary = { database.dictionaryDao().enabledReady().any { it.termCount > 0 } },
            topWords = { dictionary, maxRank ->
                database.difficultyDao().topFrequencies(dictionary, maxRank.toDouble()).map { RankedWord(it.expression, it.reading, LexiconLoader.isKanaRank(it.display)) }
            },
        )
    }

    val ankiSync: AnkiSync by lazy { AnkiSync(ankiApi, ankiSettings, wordRepository) }

    /** The word at the start of [text]: its length, and how it reads as written there; null if no dictionary knows it. */
    suspend fun readingAt(text: String): Pair<Int, String>? = withContext(Dispatchers.Default) {
        dictionaryLookup.lookup(text).entries.firstOrNull()?.let { entry ->
            entry.source.length to TextReading.readingOf(entry.source, entry.term.expression, entry.term.reading, entry.matchedExpression)
        }
    }

    /** How the word typed as [query] in Latin letters or kana can stand in a book: sensei as 先生 or せんせい. */
    suspend fun writtenForms(query: String): List<String> = withContext(Dispatchers.Default) {
        val typed = query.trim()
        val kana = if (Romaji.isRomaji(typed)) Romaji.toKana(typed).takeIf { it.complete }?.kana.orEmpty() else typed
        if (kana.isEmpty() || !kana.all(Furigana::isKana)) return@withContext emptyList()
        val hiragana = JapaneseText.toHiragana(kana)
        val words = dictionaryLookup.lookup(hiragana).entries.map { it.term }.filter { JapaneseText.toHiragana(it.reading) == hiragana }
        (listOf(kana, hiragana) + words.map { it.expression }).distinct().take(MAX_WRITTEN_FORMS)
    }

    /** "Learn more now": some of the new words the day's limit keeps for later; [then] starts their review. */
    fun learnMoreToday(then: () -> Unit) {
        applicationScope.launch {
            reviewRepository.learnMoreToday(reviewSettings.newPerDay.value, LEARN_MORE)
            withContext(Dispatchers.Main) { then() }
        }
    }

    val ankiExporter: AnkiExporter by lazy {
        AnkiExporter(
            anki = ankiApi,
            settings = ankiSettings,
            words = wordRepository,
            phoneVoice = { deviceVoice },
            audioDir = ankiAudioDir,
            clip = { content -> sentenceClip(content.bookId, content.bookTitle, content.sentence) },
            readingAt = ::readingAt,
            ofDeck = deckStore::extras,
            pictureOf = { sentence -> if (reviewSettings.mangaPicture.value) mangaPictures.file(sentence) else null },
            recordingOf = { expression, reading -> wordRecordings.find(expression, reading, online = true) },
            progressOf = reviewRepository::progressForAnki,
            // Off the main thread: "Add all" and the text file look up every word.
            details = { expression, reading ->
                withContext(Dispatchers.Default) {
                    val group = LookupGroups.from(dictionaryLookup.lookup(expression))
                        .firstOrNull { it.expression == expression && it.reading == reading }
                    WordDetails(
                        senses = group?.sections?.firstOrNull()?.senses?.map { it.glosses }.orEmpty(),
                        pitches = group?.pitches.orEmpty(),
                        frequency = group?.frequencies?.firstOrNull()?.label,
                        glossary = group?.cardGlossary().orEmpty(),
                    )
                }
            },
        )
    }

    val opdsClient by lazy { OpdsClient(logins = loginGate) }

    val opdsRepository: OpdsRepository by lazy {
        OpdsRepository(database.opdsCatalogDao(), credentialCipher, opdsClient, onHotspot = ::isHotspot)
    }

    /** Catalogue downloads wait here before they are added to the library. */
    val downloadsDir: File by lazy { File(cacheDir, "downloads") }

    /** When this process made the container: a download file older than that was left by a kill. */
    private val createdAt = System.currentTimeMillis()

    /** Sends reading positions that still wait for progress sync; false if its server can't be reached. */
    suspend fun sendReadingProgress(): Boolean {
        if (koSyncSettings.account.value == null) return true
        if (!progressSync.syncNow()) progressSync.checkServer()
        return koSyncStatus.state.value.failure == null
    }

    val opdsAutoImport: OpdsAutoImport by lazy {
        OpdsAutoImport(
            repository = opdsRepository,
            client = opdsClient,
            importer = bookImporter,
            bookDao = bookDao,
            downloadsDir = downloadsDir,
            scope = applicationScope,
            log = { HonmaniLog.i("Honmani.opds", it) },
            networkAllowed = { downloadSettings.overMobileData.value || !isMetered() },
            // A bonus: whatever goes wrong, the book stays imported.
            syncProgress = { book ->
                try {
                    progressSync.progressOnImport(book)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    HonmaniLog.w("Honmani.sync", "No sync progress for an imported book", e)
                }
            },
        )
    }

    /** Lives with the process: the reader WebView attaches to it, the library drives it. */
    val ttuLibrary = TtuLibrary()

    val readingDao: ReadingDao by lazy { database.readingDao() }

    /** Finished books removed from the library, kept for the "books finished" counts. */
    val finishedBookDao: FinishedBookDao by lazy { database.finishedBookDao() }

    val milestoneStore: MilestoneStore by lazy { MilestoneStore(deviceStore) }

    /**
     * Save what a screen counted and holds itself (an open manga chapter), for the end of the program: the desktop's
     * window goes only after the database is closed.
     */
    val unsavedReading: MutableSet<suspend () -> Unit> = CopyOnWriteArraySet()

    /** Counts reading time and characters; fed by the reader screen and ttu's position reports. */
    val readingTracker: ReadingTracker by lazy {
        val store = object : ReadingStore {
            override suspend fun add(ttuId: Long, day: String, seconds: Long, characters: Long, listenSeconds: Long) {
                val book = bookDao.findByTtuId(ttuId) ?: return
                database.inWriteTransaction {
                    readingDao.insertIfMissing(ReadingDayEntity(book.id, day))
                    readingDao.add(book.id, day, seconds, characters, listenSeconds)
                }
            }

            override suspend fun position(ttuId: Long): Long? = bookDao.findByTtuId(ttuId)?.characters

            override suspend fun setPosition(ttuId: Long, characters: Long) =
                bookDao.setCharactersByTtuId(ttuId, characters)

            override suspend fun addRead(ttuId: Long, from: Float, to: Float) {
                val book = bookDao.findByTtuId(ttuId) ?: return
                withContext(Dispatchers.IO) { readStretches.add(book.contentHash, from, to) }
                passReadWords(book.contentHash, from, to)
            }
        }
        ReadingTracker(store, applicationScope, startHour = { daySettings.startHour.value }, log = { HonmaniLog.i("Honmani.stats", it) }).also { tracker ->
            applicationScope.launch {
                ttuLibrary.progress.collect { books ->
                    tracker.onPositions(books.mapNotNull { book -> book.characters?.let { book.id to it } }.toMap())
                }
            }
        }
    }

    /** Due words that passed while reading, for the summary when a book closes. */
    val readingPasses = ReadingPasses()

    private val readWordsLock = Mutex()
    private var readWords: Pair<String, BookWords?>? = null

    /**
     * Reading a stretch of a book is a pass for the due words in review met there (once a day,
     * [ReviewRepository.onRead]). Needs the book's words, kept once it is graded.
     */
    private suspend fun passReadWords(contentHash: String, from: Float, to: Float) {
        val keys = HashSet<String>()
        readWordsLock.withLock {
            val words = readWords?.takeIf { it.first == contentHash }?.second
                ?: withContext(Dispatchers.IO) { difficultyStore.words(contentHash) }.also { readWords = contentHash to it }
            words?.forEachRead(ReadStretches.add(ReadStretches.NONE, from, to)) { key, _, _ -> keys += key }
        }
        if (keys.isEmpty()) return
        val variants = spellingVariants()
        val passed = reviewRepository.onReadKeys(keys) { variants.of(it).asList() }
        if (passed.isNotEmpty()) {
            readingPasses.add(passed)
            HonmaniLog.i("Honmani.review", "Read ${passed.size} due words in review")
        }
    }

    /** Book difficulty, kept per book in app storage (a cache; see [BookGrader]). */
    val difficultyStore: DifficultyStore by lazy { DifficultyStore(File(filesDir, "difficulty")) }

    /** How often a word occurs in the open book, for the lookup panel (see [BookWordCounts]). */
    val bookWordCounts: BookWordCounts by lazy { BookWordCounts(difficultyStore::words, version = { difficultyStore.wordsVersion }) }

    /** "Export library" (Library + sheet and Settings → Back up and restore): one export at a time. */
    val libraryExporter: LibraryExporter by lazy {
        LibraryExporter(
            scope = applicationScope,
            books = { bookDao.observeAll().first() },
            bookFile = bookImporter::bookFile,
            openTree = ::openDocumentTree,
            writeDocument = { file, handle ->
                withContext(Dispatchers.IO) {
                    val out = openOutput(handle) ?: throw IOException("Cannot write $handle")
                    out.use { output -> file.inputStream().use { it.copyTo(output) } }
                }
            },
        )
    }

    val bookGrader: BookGrader by lazy {
        BookGrader(
            store = difficultyStore,
            books = { bookDao.observeAll().first() },
            sources = { lexiconSources() },
            lexicon = { lexicon(it) },
            texts = ::bookTexts,
            log = { HonmaniLog.i("Honmani.difficulty", it) },
        )
    }

    /** A book's text, chapter by chapter, as the grader reads it. */
    private fun bookTexts(book: BookEntity): Sequence<RubyText>? {
        val file = bookImporter.bookFile(book)
        return when (book.format) {
            BookFormat.EPUB -> EpubPositions.texts(file)?.asSequence()
            // Stored as UTF-8 (see TextEncoding).
            BookFormat.TXT -> if (file.exists()) sequenceOf(RubyText(file.readText())) else null
        }
    }

    /**
     * A book's text for the in-book search (see [BookText]), read off the main thread; null if
     * the library has no such book or its file can't be read.
     */
    suspend fun searchableBook(ttuId: Long): BookText? = withContext(Dispatchers.IO) {
        val book = bookDao.findByTtuId(ttuId) ?: return@withContext null
        val file = bookImporter.bookFile(book)
        val documents = when (book.format) {
            BookFormat.EPUB -> EpubPositions.texts(file, withoutParentheses = true)?.map { it.text }
            // Stored as UTF-8 (see TextEncoding).
            BookFormat.TXT -> if (file.exists()) listOf(file.readText()) else null
        }
        documents?.let(::BookText)
    }

    private val sectionTables = object : LinkedHashMap<String, SectionStarts>(4, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SectionStarts>?) = size > 3
    }

    /**
     * Where each document of an EPUB, or section of a plain text, begins in the book's characters, for drawing and saving
     * highlights (see [SectionStarts]). Worked out once per book (it reads the whole file);
     * null for a book whose file can't be read.
     */
    suspend fun sectionStarts(book: BookEntity): SectionStarts? = withContext(Dispatchers.IO) {
        synchronized(sectionTables) { sectionTables[book.contentHash] }?.let { return@withContext it }
        val file = bookImporter.bookFile(book).takeIf { it.isFile } ?: return@withContext null
        val sections = if (book.format == BookFormat.EPUB) EpubPositions.sectionStarts(file) else EpubPositions.plainTextSections(file)
        sections?.also { synchronized(sectionTables) { sectionTables[book.contentHash] = it } }
    }

    /** For each of [keys] the sentence of [book] where it comes up next from [step] on; null for a book not graded. */
    private suspend fun sentencesOf(book: BookEntity, keys: List<String>, step: Int): Map<String, FoundSentence>? {
        val words = withContext(Dispatchers.IO) { difficultyStore.words(book.contentHash) } ?: return null
        val lexicon = lexiconSources()?.let { lexicon(it) } ?: return null
        return withContext(Dispatchers.Default) {
            val chapters = bookTexts(book)?.map { it.text }?.toList() ?: return@withContext emptyMap()
            val segmenter = Segmenter(lexicon)
            BookSentences.find(chapters, words, keys, step, ankiSettings.sentenceEnds.value) { text, onToken ->
                segmenter.segment(text, onToken = onToken)
            }
        }
    }

    /** Sentences from the read parts of the library's books, for the lookup panel (see [ReadSentences]). */
    val readSentences: ReadSentences by lazy {
        ReadSentences(
            books = { bookDao.observeAll().first() },
            words = difficultyStore::words,
            version = difficultyStore::wordsStamp,
            enabled = appearanceSettings.showBookCount,
            find = { sentencesOf(it.book, listOf(it.key), step = 0)?.get(it.key) },
        )
    }

    /**
     * "Prepare a book": adds [keys] (words of [book], see [UnknownWords]) to Learning as new
     * review cards, each with the sentence of the book where it comes up next from the reading
     * point ([BookSentences]). Returns how many words are in review now.
     */
    suspend fun prepareBook(book: BookEntity, keys: List<String>): Int {
        val sentences = sentencesOf(book, keys, Relevance.step(book.progress)) ?: return 0
        var added = 0
        for (key in keys) {
            val groups = LookupGroups.from(dictionaryLookup.lookup(key))
            val best = groups.firstOrNull { it.expression == key } ?: groups.firstOrNull() ?: continue
            val sentence = sentences[key]
            val id = wordRepository.prepare(
                LookedUpWord(
                    expression = best.expression,
                    reading = best.reading,
                    gloss = best.sections.firstOrNull()?.senses?.firstOrNull()?.glosses?.joinToString("; ").orEmpty(),
                    surface = sentence?.surface ?: key,
                    sentence = sentence?.text.orEmpty(),
                    surfaceStart = sentence?.start ?: 0,
                    bookId = book.id,
                    bookTitle = book.title,
                    origin = LookupOrigin.PREPARE,
                ),
            )
            reviewRepository.introduce(id)
            if (reviewRepository.card(id) != null) added++
        }
        return added
    }

    private suspend fun lexiconSources(): LexiconSources? =
        LexiconSources.of(database.dictionaryDao().enabledReady()) { database.difficultyDao().hasFrequencies(it.id) }

    private val lexiconLock = Mutex()
    private var sharedLexicon: Pair<String, Lexicon>? = null

    /**
     * The words of [sources] for splitting books, one for grading and word marks. Saved in app
     * storage, so only a new dictionary set or [LexiconLoader.VERSION] builds it again (several seconds).
     */
    private suspend fun lexicon(sources: LexiconSources): Lexicon = lexiconLock.withLock {
        val signature = sources.lexiconKey
        sharedLexicon?.takeIf { it.first == signature }?.second ?: withContext(Dispatchers.IO) {
            // Let the outdated lexicon go before the new one is read or built (tens of MB each).
            sharedLexicon = null
            val started = System.nanoTime()
            val file = File(filesDir, "lexicon.bin")
            val read = Lexicon.read(file, signature)
            (read ?: LexiconLoader(database.difficultyDao()).load(sources).also { runCatching { it.write(file, signature) } })
                .also {
                    sharedLexicon = signature to it
                    val how = if (read != null) "read" else "built"
                    HonmaniLog.i("Honmani.difficulty", "Lexicon of ${it.size} words $how in ${(System.nanoTime() - started) / 1_000_000} ms")
                }
        }
    }

    private val spellingLock = Mutex()
    private var spellings: Pair<String, SpellingVariants>? = null

    /** Other spellings of the enabled word dictionaries' words, read again when they change. */
    private suspend fun spellingVariants(): SpellingVariants = spellingLock.withLock {
        val terms = database.dictionaryDao().enabledReady().filter { it.termCount > 0 }
        val signature = terms.sortedBy { it.id }.joinToString("|") { "${it.id}@${it.revision}" }
        spellings?.takeIf { it.first == signature }?.second
            ?: run {
                val started = System.nanoTime()
                val cache = File(filesDir, "spelling-variants.txt")
                SpellingVariants.load(database.difficultyDao(), terms.map { it.id }, cache, signature).also {
                    spellings = signature to it
                    HonmaniLog.i("Honmani.words", "Spelling variants of ${it.size} forms read in ${(System.nanoTime() - started) / 1_000_000} ms")
                }
            }
    }

    /** The words the reader starred or has reviewed, if only starred words are to be learned: then only those are marked in books. Else null. */
    val pickedWords: Flow<Set<String>?> by lazy {
        combine(reviewSettings.newStarredOnly, wordDao.observePicked()) { only, words -> if (only) words.toSet() else null }.distinctUntilChanged()
    }

    /** The words to mark in the reader (a reader setting). */
    val wordMarker: WordMarker by lazy {
        WordMarker(
            sources = { lexiconSources() },
            lexicon = { lexicon(it) },
            knowledge = { wordKnowledge.first() },
            due = { reviewRepository.dueExpressions(reviewSettings.reviewsPerDay.value) },
            picked = { pickedWords.first() },
            sentenceEnds = { ankiSettings.sentenceEnds.value },
        )
    }

    /** The reader setting a search in Settings found (its title), until the reader's settings open there. */
    var soughtReaderSetting: StringResource? = null

    private val _dismissedContinue by lazy { MutableStateFlow(deviceStore.getString(KEY_DISMISSED_CONTINUE, null)) }

    /**
     * The "Continue reading" bubble swiped away, as `LibraryViewModel.continueKey` (book ids are
     * this phone's): it stays away until a book is opened again.
     */
    val dismissedContinue: StateFlow<String?> get() = _dismissedContinue

    fun dismissContinue(key: String) {
        _dismissedContinue.value = key
        deviceStore.edit { putString(KEY_DISMISSED_CONTINUE, key) }
    }

    /** The parts of each book really read, for the words read. */
    private val readStretches: ReadStretchStore by lazy {
        ReadStretchStore(File(filesDir, "read-stretches.txt"))
    }

    val wordProgressStore by lazy { WordProgressStore(File(filesDir, "word-progress.json")) }

    /** Records the reader's lookups and takes them back ("Don't save this lookup"). */
    val lookupRecorder: LookupRecorder by lazy { LookupRecorder(wordRepository, reviewRepository, wordProgressStore, meaningInDecks = { expression, reading -> deckStore.extras(expression, reading)?.card?.gloss }) }

    /** Forgot / Got it for a due word in the lookup panel, as the review screen would ask it (its scope included). */
    val panelReview: PanelReview by lazy {
        PanelReview(
            reviews = reviewRepository,
            words = wordRepository,
            enabled = { reviewSettings.reviewInPanel.value },
            perDay = { reviewSettings.reviewsPerDay.value },
            knownAfterDays = { reviewSettings.knownAfterDays.value },
            scope = { reviewFilter(reviewScope.value) },
        )
    }

    /** What a restored backup keeps for books not back in the library yet. */
    val restoredBooks: RestoredBooks by lazy { RestoredBooks(File(filesDir, "restored-books.json")) }

    /** Held while a restore runs: sync merges wait for it, as exports do. */
    private val restoreLock = Mutex()

    /** Backups of everything but the books (Settings → Back up and restore). */
    val backup: Backup by lazy {
        Backup(
            database = database,
            settings = settingsStore,
            milestones = milestoneStore,
            stretches = readStretches,
            wordProgress = wordProgressStore,
            restored = restoredBooks,
            grades = { difficultyStore.grades.value },
            installationId = ::installationId,
            deviceName = ::deviceName,
            restoring = restoreLock,
            mangaLibrary = mangaLibraryStore,
            decks = deckStore,
        )
    }

    /** Names this installation in backups and sync files; made on first use. */
    private fun installationId(): String =
        deviceStore.getString(KEY_INSTALLATION_ID, null)
            ?: UUID.randomUUID().toString().also { id -> deviceStore.edit { putString(KEY_INSTALLATION_ID, id) } }

    /** The words read and how well each is known; one computation shared by its screens. */
    val wordKnowledge: Flow<WordKnowledge> by lazy {
        WordKnowledgeTracker(
            books = bookDao.observeAll(),
            stretches = readStretches.stretches,
            grades = difficultyStore.grades,
            words = wordRepository.every,
            bookWords = difficultyStore::words,
            store = wordProgressStore,
            variants = { spellingVariants() },
        ).knowledge.shareIn(applicationScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
    }

    /** The everyday kanji and how far the reader is with each (see [KanjiMap]); empty without a kanji dictionary. */
    val kanjiMap: Flow<KanjiMap> by lazy {
        val grades = dictionaryRepository.dictionaries
            .map { all -> all.map { listOf(it.id, it.enabled, it.priority, it.status) } }
            .distinctUntilChanged()
            .map { dictionaryLookup.everydayKanji() }
        combine(grades, wordKnowledge, KanjiMap::of)
            .flowOn(Dispatchers.Default)
            .shareIn(applicationScope, SharingStarted.WhileSubscribed(5_000), replay = 1)
    }

    /** For a book opened again after days (see [WelcomeBack]); null when there is nothing to recall. */
    suspend fun welcomeBack(bookId: Long): WelcomeBack? {
        val readOn = readingDao.observeBook(bookId).first().filter { it.seconds > 0 }.map { LocalDate.parse(it.day) }
        return wordRepository.welcomeBack(bookId, readOn, dayClock.today(), dayClock::start)
    }

    /** How much of a graded book's words the reader knows now (see [BookCoverage]); null if it isn't graded. */
    fun bookCoverage(contentHash: String): Flow<BookCoverage?> =
        combine(
            bookWordsFlow(contentHash) { words, knowledge -> words to BookCoverage.of(words, knowledge)?.copy(road = BookRoad.of(words, knowledge)) },
            wordRepository.every,
            flow { emit(bookDao.findByHash(contentHash)?.finishedAt) },
        ) { counted, saved, finishedAt ->
            val (words, coverage) = counted ?: return@combine null
            if (finishedAt == null) coverage else coverage?.copy(learnedSince = BookCoverage.learnedSince(words, saved, finishedAt))
        }.flowOn(Dispatchers.Default)

    /** The graded book's words the reader neither knows nor is learning, most used first (see [UnknownWords]). */
    fun unknownWords(contentHash: String): Flow<UnknownWords?> =
        bookWordsFlow(contentHash) { words, knowledge -> UnknownWords.of(words, knowledge) }

    private val chapterLengths = ChapterLengths()

    /**
     * Like [unknownWords], only the words of the chapter ahead of the reading point (see
     * [ChapterAhead]); "Learn" then takes their sentences from it too, as [prepareBook] looks from
     * the reading point on.
     */
    fun unknownWordsAhead(contentHash: String): Flow<UnknownWords?> = flow {
        val book = bookDao.findByHash(contentHash)
        val lengths = book?.let {
            withContext(Dispatchers.IO) { chapterLengths.get(contentHash) { bookTexts(it)?.map { text -> text.text.length }?.toList() } }
        }.orEmpty()
        // Without the book's row or chapters: the rest of the book (all of it without a reading point).
        val step = book?.let { Relevance.step(it.progress) } ?: 0
        val range = ChapterAhead.of(lengths, step)
        val ahead = ChapterAhead.kind(lengths, step)
        emitAll(
            bookWordsFlow(contentHash) { words, knowledge ->
                if (ahead == Ahead.END_OF_BOOK) UnknownWords(emptyList(), 0, ahead)
                else UnknownWords.of(words, knowledge, range = range).copy(ahead = ahead)
            },
        )
    }

    private fun <T : Any> bookWordsFlow(
        contentHash: String,
        compute: (BookWords, WordKnowledge) -> T?,
    ): Flow<T?> {
        var words: Pair<StoredDifficulty, BookWords?>? = null
        return combine(
            wordKnowledge,
            difficultyStore.grades.map { it[contentHash] }.distinctUntilChanged(),
        ) { knowledge, grade ->
            if (grade == null || grade.difficulty.score <= 0) return@combine null
            // The book's words only change when it is graded again.
            val bookWords = words?.takeIf { it.first == grade }?.second
                ?: difficultyStore.words(contentHash).also { words = grade to it }
            bookWords?.let { compute(it, knowledge) }
        }.flowOn(Dispatchers.Default)
    }

    /** The reader's skill: fluency and vocabulary in graded books. */
    val skillTracker: SkillTracker by lazy {
        SkillTracker(
            days = readingDao.observeAll(),
            books = bookDao.observeAll(),
            grades = difficultyStore.grades,
            knowledge = wordKnowledge,
            restored = restoredBooks.scores,
            today = dayClock::today,
        )
    }

    /**
     * Grades books in the background whenever the library or the dictionaries change, once per
     * app start; the stored grades are read first, for the book sheets.
     */
    /** Honmani's own backup of itself, taken along by Android's backup; see [AutoBackup]. */
    val autoBackup: AutoBackup by lazy { AutoBackup(
            File(filesDir, AutoBackup.DIRECTORY),
            deviceStore,
            mutex = backupLock,
            largeDir = File(filesDir, AutoBackup.LARGE_DIRECTORY),
        ) }

    /** One writer of backup and sync files at a time. */
    private val backupLock = Mutex()

    /** The copy of [autoBackup] in a folder the reader chose (Settings → Back up and restore). */
    val folderBackup: FolderBackup by lazy { FolderBackup(deviceStore, folderTarget, mutex = backupLock) }

    /** This phone's sync file in a folder the reader chose (Settings → Sync folder). */
    val syncFolder: SyncFolder by lazy {
        SyncFolder(
            device = deviceStore,
            target = folderTarget,
            installationId = ::installationId,
            deviceName = deviceName,
            export = { identity -> backup.export(null, identity).copy(syncSettings = syncSettings.stamped()) },
            merge = { file ->
                syncMerge.merge(file)
                if (syncSettings.merge(file.syncSettings)) {
                    reviewSettings.reload()
                    daySettings.reload()
                }
            },
            pruneTombstones = { before -> database.tombstoneDao().deleteOlderThan(before) },
            mutex = backupLock,
        )
    }

    private val syncMerge: SyncMerge by lazy {
        SyncMerge(
            database,
            milestoneStore,
            readStretches,
            wordProgressStore,
            restoredBooks,
            installationId = ::installationId,
            restoring = restoreLock,
            mangaLibrary = mangaLibraryStore,
        )
    }

    private val syncSettings: SyncSettings by lazy { SyncSettings(settingsStore, deviceStore) }

    /** Takes in what the reader's other phones wrote, then writes this phone's file (if sync is on), off the main thread. */
    fun syncWithFolder() {
        applicationScope.launch { syncFolder.sync() }
    }

    /**
     * Brings [autoBackup] (and the backup folder's copy) up to date if anything changed since the
     * last one, as the reader leaves a book and as the app goes to the background; never on app
     * start.
     */
    fun saveAutoBackup(force: Boolean = false) {
        applicationScope.launch { autoBackupNow(force) }
    }

    /**
     * Settings → Back up now: a new automatic backup right away, also into the backup folder.
     * Runs in [applicationScope], so leaving the screen doesn't stop it half way.
     */
    suspend fun backUpNow() {
        applicationScope.launch { autoBackupNow(force = true) }.join()
    }

    /** ttu's settings, from its page; null if there is no page to ask. */
    protected open suspend fun readerSettings(): Map<String, String?>? = ttuLibrary.readSettings()

    /** Off the main thread: reading and comparing a large library takes a while. Only ttu's page is asked on it. */
    protected suspend fun autoBackupNow(force: Boolean): Unit = withContext(Dispatchers.Default) {
        // The reading time just counted (the book was left, the app stopped) goes in first.
        readingTracker.settled()
        val outcome = autoBackup.save(force) {
            val readerSettings = try {
                withContext(Dispatchers.Main) { readerSettings() }
            } catch (_: TtuLibraryException) {
                null
            }
            // Leave book servers out of automatic backups: servers such as Kavita put an API key
            // in the address path, and AutoBackup goes to Android's cloud backup.
            backup.export(readerSettings).withoutCatalogs()
        }
        // The same file, also into the folder the reader chose (if any); not into the sync
        // folder: that has the sync files, and one copy of the backup per phone isn't wanted there.
        // A backup over Android's 10 MB limit isn't kept for Android, but the folder has no limit.
        if (folderBackup.folder == null || folderBackup.folder != syncFolder.folder) {
            when (outcome) {
                AutoBackup.Outcome.Saved -> folderBackup.copy(autoBackup.file)
                AutoBackup.Outcome.Large -> folderBackup.copy(autoBackup.largeFile)
                AutoBackup.Outcome.Skipped -> Unit
            }
        }
        syncFolder.write()
    }

    private val startWorkClaimed = AtomicBoolean(false)

    /**
     * True only on the first call in this process: the per-start work runs once per process, also
     * when Android recreates the activity with saved state after killing the app in the background.
     */
    fun claimStartWork(): Boolean = startWorkClaimed.compareAndSet(false, true)

    /** Once per app start: a backup another phone left is offered (see [AutoBackup.offer]). */
    fun checkAutoBackupOffer() {
        applicationScope.launch { autoBackup.checkOffer() }
    }

    /**
     * Once per app start: removes import copies and catalogue downloads a kill left behind, and
     * dictionary downloads given up on a week ago.
     */
    fun sweepLeftovers() {
        applicationScope.launch {
            bookImporter.sweepTemporaryFiles()
            dictionaryImporter.deleteIncomplete(onlyIfIdle = true)
            withContext(Dispatchers.IO) {
                OpdsAutoImport.sweepStaleDownloads(downloadsDir, createdAt)
                DictionaryDownloader.sweepStalePartials(dictionaryDownloadDir)
            }
        }
    }

    /**
     * Once per app start: keeps [glossIndex] in step with the installed dictionaries (builds what
     * an import or an install from before English search lacks, drops what a removal left).
     */
    fun startGlossIndex() {
        applicationScope.launch {
            dictionaryRepository.dictionaries.map { all -> all.map { it.id }.toSet() }.distinctUntilChanged()
                .collect { glossIndex.sync() }
        }
    }

    fun startGrading() {
        applicationScope.launch {
            withContext(Dispatchers.IO) { difficultyStore.load() }
            combine(
                bookDao.observeAll().map { books -> books.map { it.contentHash }.toSet() }.distinctUntilChanged(),
                dictionaryRepository.dictionaries.map { all -> all.map { "${it.id}:${it.revision}:${it.enabled}" } }.distinctUntilChanged(),
            ) { _, _ -> }.collect { scheduleGrading() }
        }
    }

    // Track 1: On-device PDF OCR -> EPUB
    val ocrModelStore: OcrModelStore by lazy {
        OcrModelStore(baseDir = noBackupDir, downloader = dictionaryDownloader)
    }
    val ocrModelDownload: ModelDownload by lazy {
        ModelDownload(applicationScope) { onFraction -> ocrModelStore.downloadAll { onFraction(it.fraction) } }
    }

    val pdfOcrPipeline: PdfOcrPipeline by lazy { PdfOcrPipeline(ocrModelStore) }

    // Track 3: Manga reader, dedicated Manga OCR, Mihon folders, .tachibk sync
    val mangaOcrModelStore: MangaOcrModelStore by lazy {
        MangaOcrModelStore(noBackupDir = noBackupDir, downloader = dictionaryDownloader)
    }
    val mangaOcrModelDownload: ModelDownload by lazy {
        ModelDownload(applicationScope) { onFraction ->
            mangaOcrModelStore.downloadAll { if (it.totalBytes > 0L) onFraction(it.totalBytesDone.toFloat() / it.totalBytes) }
        }
    }

    val mangaOcrCache: MangaOcrCache by lazy { MangaOcrCache(noBackupDir) }

    /** The drawings words were read in, cut out of the manga when wanted. */
    val mangaPictures: MangaPictures by lazy { MangaPictures(this, MangaPictureStore(File(noBackupDir, "manga-pictures"))) }

    val mangaLibraryStore: MangaLibraryStore by lazy {
        MangaLibraryStore(filesDir, mangaOcrCache, newSeriesMode = { mangaShelfSettings.newSeriesMode.value })
    }

    /** The size of manga chapters on this device, and deleting them. */
    val mangaChapterFiles: MangaChapterFiles by lazy { MangaChapterFiles(mangaLibraryStore, ::openDocumentTree) }

    private val ndlFallbackLock = ReentrantLock()
    private var ndlFallbackRecognizer: ParseqRecognizer? = null

    val mangaPageOcrService: MangaPageOcrService by lazy {
        MangaPageOcrService(
            modelStore = mangaOcrModelStore,
            cache = mangaOcrCache,
            ndlOcrFallback = { crop -> recognizeBubbleWithNdl(crop) },
            aiVisionFallback = { jpeg -> recognizeBubbleWithAiVision(jpeg) },
        )
    }

    val tachibkSync: TachibkSync by lazy { TachibkSync(mangaLibraryStore, deviceStore) }
    val mangaShelfSettings: MangaShelfSettings by lazy { MangaShelfSettings(deviceStore) }

    val mangaFolders: MangaFolders by lazy {
        MangaFolders(applicationScope, mangaLibraryStore, tachibkSync, ::openDocumentTree, memoryFile = File(cacheDir, "manga-scan-1.json"), onScanned = {
            mangaReadAhead.wake()
            mangaCoverFinder.wake()
        })
    }

    /** Chapters from the reader's own servers. */
    val mangaServers: MangaServers by lazy {
        MangaServers(
            notes = MangaServerNotes(File(filesDir, "manga-servers.json")),
            repository = opdsRepository,
            client = opdsClient,
            positions = MangaPositions(opdsClient, device = "Honmani ($deviceName)", deviceId = { koSyncSettings.deviceId }),
            keepsPlaces = { mangaShelfSettings.serverPlaces.value },
            store = mangaLibraryStore,
            dataDir = filesDir,
            downloadsDir = downloadsDir,
            scope = applicationScope,
            networkAllowed = { downloadSettings.overMobileData.value || !isMetered() },
            onAdded = {
                mangaReadAhead.wake()
                mangaCoverFinder.wake()
            },
        )
    }

    private val mangaCoverFinder: MangaCoverFinder by lazy {
        MangaCoverFinder(
            scope = applicationScope,
            enabled = { mangaShelfSettings.onlineCovers.value },
            store = mangaLibraryStore,
            source = AniListCovers(),
            write = { seriesId, bytes -> writeOnlineCover(filesDir, seriesId, bytes) },
            deleteAll = { deleteOnlineCovers(filesDir) },
        )
    }

    val mangaTracking: MangaTracking by lazy {
        MangaTracking(applicationScope, { mangaLibraryStore.state }, deviceStore, credentialCipher, AniListTracker(), File(noBackupDir, "manga-tracking.json"))
    }

    fun setMangaOnlineCovers(on: Boolean) {
        mangaShelfSettings.setOnlineCovers(on)
        // The scan first tells which manga have a cover in their folder.
        if (on) mangaFolders.scan(quiet = true) else mangaCoverFinder.clear()
    }

    /** Series grades, from the text recognised so far (a cache, see [MangaGrader]). */
    val mangaDifficultyStore: DifficultyStore by lazy { DifficultyStore(File(filesDir, "manga-difficulty")) }

    private val mangaGrader: MangaGrader by lazy {
        MangaGrader(
            store = mangaDifficultyStore,
            cache = mangaOcrCache,
            library = { mangaLibraryStore.state.value },
            sources = { lexiconSources() },
            lexicon = { lexicon(it) },
        )
    }

    /** How many pages of a chapter a level still needs, by series and chapter. */
    @Volatile
    private var samplePages: Map<Pair<String, String>, Int> = emptyMap()

    val mangaReadAhead: MangaReadAhead by lazy {
        MangaReadAhead(
            scope = applicationScope,
            // Without reading ahead still a few pages of a new series, for the level on its cover.
            enabled = { (mangaShelfSettings.readAhead.value || appearanceSettings.showDifficulty.value) && mangaOcrModelStore.isInstalled.value },
            scheduler = mangaOcrScheduler,
            candidates = {
                val library = mangaLibraryStore.state.value
                fun kept(chapter: MangaChapter) = mangaOcrCache.cachedPageCount(chapter.seriesId, chapter.canonicalChapterKey)
                val ahead = if (mangaShelfSettings.readAhead.value) {
                    MangaShelf.toReadAhead(library).filter { kept(it) == 0 || kept(it) < it.pageCount }
                } else {
                    emptyList()
                }
                val samples = if (appearanceSettings.showDifficulty.value) MangaShelf.toSample(library, ::kept) else emptyList()
                samplePages = samples.associate { (it.chapter.seriesId to it.chapter.canonicalChapterKey) to it.pages }
                (ahead + samples.map { it.chapter }).filter { it.mokuroHandle == null }
            },
            start = {
                val pages = if (mangaShelfSettings.readAhead.value) Int.MAX_VALUE else samplePages[it.seriesId to it.canonicalChapterKey] ?: MangaShelf.SAMPLE_PAGES
                startChapterOcr(this, it, inAdvance = true, pages = pages)
            },
            onDone = {
                try {
                    mangaGrader.gradeAll()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    HonmaniLog.w("Honmani.manga.ahead", "Could not grade the manga", e)
                }
            },
        )
    }

    fun setMangaReadAhead(on: Boolean) {
        mangaShelfSettings.setReadAhead(on)
        if (on) mangaReadAhead.wake(again = true) else mangaReadAhead.stop()
    }

    // Track 4: Optional BYOK Gemini AI Explain & Vision
    val aiSettings: AiSettings by lazy {
        AiSettings(
            deviceStore = deviceStore,
            cipher = credentialCipher,
            googleCloudKeyProvider = { ankiSettings.googleKey() },
        )
    }

    val geminiClient: GeminiClient by lazy {
        GeminiClient(aiSettings, networkLog = NetworkLog.shared)
    }

    private suspend fun recognizeBubbleWithNdl(crop: RgbImage): String = withContext(Dispatchers.Default) {
        check(ocrModelStore.checkInstalled()) {
            "NDLOCR-Lite models are not installed"
        }
        ndlFallbackLock.withLock {
            val recognizer = ndlFallbackRecognizer ?: openNdlRecognizerLocked().also {
                ndlFallbackRecognizer = it
            }
            recognizer.recognizeCrop(crop)
        }
    }

    private fun openNdlRecognizerLocked(): ParseqRecognizer {
        val s30 = OnnxRuntime.openSession(ocrModelStore.modelFile(OcrModelCatalog.parseq30Model))
        val s50 = try {
            OnnxRuntime.openSession(ocrModelStore.modelFile(OcrModelCatalog.parseq50Model))
        } catch (t: Throwable) {
            runCatching { s30.close() }
            throw t
        }
        val s100 = try {
            OnnxRuntime.openSession(ocrModelStore.modelFile(OcrModelCatalog.parseq100Model))
        } catch (t: Throwable) {
            runCatching { s30.close() }
            runCatching { s50.close() }
            throw t
        }
        return ParseqRecognizer(s30, s50, s100)
    }

    private suspend fun recognizeBubbleWithAiVision(jpeg: ByteArray): Result<String> =
        when (val result = geminiClient.readMangaBubble(jpeg)) {
            is AiResult.Success -> Result.success(result.text)
            is AiResult.Failure -> Result.failure(AiVisionException(result.error))
        }

    /** Says a word: a person's recording if there is one, else the voice; why it couldn't, or null once it plays. */
    suspend fun sayWord(expression: String, reading: String): VoiceProblem? {
        val recording = wordRecordings.find(expression, reading, online = true)
        if (recording != null && wordAudio.playFile(recording, "recording") == null) return null
        if (!wordRecordings.isInstalled.value && ankiSettings.recordingsAddress.value == null && !ankiSettings.recordingsOffered) _offerRecordings.value = true
        return wordAudio.play(reading.ifBlank { expression }.trim())
    }

    private val _offerRecordings = MutableStateFlow(false)

    /** Whether to ask now if people's recordings should replace the device's voice: once, at the first word it says. */
    val offerRecordings: StateFlow<Boolean> = _offerRecordings.asStateFlow()

    fun answerRecordings(download: Boolean) {
        _offerRecordings.value = false
        ankiSettings.recordingsOffered = true
        if (download) wordRecordingsDownload.start()
    }

    val wordRecordings: WordRecordings by lazy {
        WordRecordings(
            dir = File(noBackupDir, "word-recordings"),
            cacheDir = File(cacheDir, "word-recordings"),
            downloader = dictionaryDownloader,
            list = { openAsset(WordRecordings.LIST)?.bufferedReader()?.use { it.readText() } },
            address = { ankiSettings.recordingsAddress.value },
        )
    }
    val wordRecordingsDownload: ModelDownload by lazy { ModelDownload(applicationScope) { onFraction -> wordRecordings.download(onFraction) } }

    val networkLog: NetworkLog get() = NetworkLog.shared

    /** Where interrupted dictionary downloads wait. */
    protected open val dictionaryDownloadDir: File get() = cacheDir

    /** Lets go of the recognition models. */
    protected fun closeModels() {
        runCatching { mangaPageOcrService.close() }
        ndlFallbackLock.withLock {
            runCatching { ndlFallbackRecognizer?.close() }
            ndlFallbackRecognizer = null
        }
    }

    private companion object {
        /** The longest list of spellings a search in a book tries. */
        const val MAX_WRITTEN_FORMS = 8

        const val KEY_DISMISSED_CONTINUE = "continue_dismissed"

        /** Names this installation in backups (see [Backup]). */
        const val KEY_INSTALLATION_ID = "installation_id"
    }
}
