package app.honmani.reader.desktop

import app.honmani.reader.anki.AnkiApi
import app.honmani.reader.anki.AnkiConnect
import app.honmani.reader.anki.AnkiExporter
import app.honmani.reader.anki.AnkiSettings
import app.honmani.reader.anki.AnkiSync
import app.honmani.reader.anki.WordDetails
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.ai.AiResult
import app.honmani.reader.data.ai.AiSettings
import app.honmani.reader.data.ai.GeminiClient
import app.honmani.reader.data.backup.AutoBackup
import app.honmani.reader.data.backup.Backup
import app.honmani.reader.data.backup.FileFolderTarget
import app.honmani.reader.data.backup.FolderBackup
import app.honmani.reader.data.backup.FolderFile
import app.honmani.reader.data.backup.FolderTarget
import app.honmani.reader.data.backup.RestoredBooks
import app.honmani.reader.data.backup.SyncFolder
import app.honmani.reader.data.backup.SyncMerge
import app.honmani.reader.data.backup.SyncSettings
import app.honmani.reader.data.backup.withoutCatalogs
import app.honmani.reader.data.createDesktop
import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.dictionary.DictionaryImportScheduler
import app.honmani.reader.data.dictionary.DictionaryImporter
import app.honmani.reader.data.dictionary.DictionaryRepository
import app.honmani.reader.data.dictionary.DictionaryUpdateChecker
import app.honmani.reader.data.dictionary.GlossIndex
import app.honmani.reader.data.difficulty.DifficultyStore
import app.honmani.reader.data.difficulty.Lexicon
import app.honmani.reader.data.difficulty.LexiconLoader
import app.honmani.reader.data.difficulty.LexiconSources
import app.honmani.reader.data.examples.ExampleSentences
import app.honmani.reader.data.examples.ExampleStore
import app.honmani.reader.data.fonts.FontStore
import app.honmani.reader.data.library.BookDao
import app.honmani.reader.data.library.BookEntity
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.BookImporter
import app.honmani.reader.data.library.BookText
import app.honmani.reader.data.library.BookmarkDao
import app.honmani.reader.data.library.Folders
import app.honmani.reader.data.library.HighlightDao
import app.honmani.reader.data.library.PronunciationDao
import app.honmani.reader.data.library.WatchedFolder
import app.honmani.reader.data.manga.MangaLibraryStore
import app.honmani.reader.data.manga.MangaOcrCache
import app.honmani.reader.data.manga.MangaOcrModelStore
import app.honmani.reader.data.manga.MangaOcrScheduler
import app.honmani.reader.data.manga.MangaPageOcrService
import app.honmani.reader.data.manga.TachibkSync
import app.honmani.reader.data.ocr.OcrModelCatalog
import app.honmani.reader.data.ocr.OcrModelStore
import app.honmani.reader.data.ocr.OnnxRuntime
import app.honmani.reader.data.ocr.ParseqRecognizer
import app.honmani.reader.data.ocr.PdfOcrPipeline
import app.honmani.reader.data.ocr.PdfOcrScheduler
import app.honmani.reader.data.ocr.RgbImage
import app.honmani.reader.data.review.PanelReview
import app.honmani.reader.data.review.Relevance
import app.honmani.reader.data.review.ReviewRepository
import app.honmani.reader.data.settings.AppearanceSettings
import app.honmani.reader.data.settings.DaySettings
import app.honmani.reader.data.settings.DownloadSettings
import app.honmani.reader.data.settings.HighlightSettings
import app.honmani.reader.data.settings.OnboardingSettings
import app.honmani.reader.data.settings.ReadAloudSettings
import app.honmani.reader.data.settings.ReadingGoalSettings
import app.honmani.reader.data.settings.ReadingTimeSettings
import app.honmani.reader.data.settings.ReviewSettings
import app.honmani.reader.data.settings.SearchHistory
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
import app.honmani.reader.data.sync.UnsentPositions
import app.honmani.reader.data.time.DayClock
import app.honmani.reader.data.words.KnownBatchRepository
import app.honmani.reader.data.words.LookupRecorder
import app.honmani.reader.data.words.ReadStretchStore
import app.honmani.reader.data.words.SpellingVariants
import app.honmani.reader.data.words.WordDao
import app.honmani.reader.data.words.WordKnowledge
import app.honmani.reader.data.words.WordKnowledgeTracker
import app.honmani.reader.data.words.WordMarker
import app.honmani.reader.data.words.WordProgressStore
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkPurpose
import app.honmani.reader.known.KnownWordResolver
import app.honmani.reader.known.KnownWords
import app.honmani.reader.known.RankedWord
import app.honmani.reader.lookup.DictionaryLookup
import app.honmani.reader.lookup.LookupGroups
import app.honmani.reader.platform.FileKeyValueStore
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.KeyValueStore
import app.honmani.reader.platform.inWriteTransaction
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.installSkiaImageDecoding
import app.honmani.reader.ui.reader.TtuLibrary
import app.honmani.reader.ui.reader.TtuLibraryException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.util.UUID
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Manual dependency container for Honmani Desktop (`:desktop`), implementing [HonmaniContainer].
 *
 * Persists app state under `%LOCALAPPDATA%\Honmani` on Windows or `$XDG_DATA_HOME/honmani`
 * (`~/.local/share/honmani`) on Linux/macOS.
 */
class DesktopContainer(
    val dataDir: File = resolveDefaultDataDir(),
) : HonmaniContainer, AutoCloseable {
    val noBackupDir: File = File(dataDir, "local").apply { mkdirs() }
    val cacheDir: File = File(dataDir, "cache").apply { mkdirs() }
    val webView2Dir: File = File(dataDir, "WebView2").apply { mkdirs() }

    private val databaseInitialized = java.util.concurrent.atomic.AtomicBoolean(false)

    override val applicationScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val database: HonmaniDatabase by lazy {
        dataDir.mkdirs()
        databaseInitialized.set(true)
        HonmaniDatabase.createDesktop(File(dataDir, HonmaniDatabase.NAME))
    }

    override val settingsStore: KeyValueStore by lazy {
        FileKeyValueStore(File(dataDir, "settings.json"))
    }

    override val deviceStore: KeyValueStore by lazy {
        FileKeyValueStore(File(dataDir, "device.json"))
    }

    init {
        installSkiaImageDecoding()
    }

    private val credentialCipher: DpapiCredentialCipher by lazy {
        DpapiCredentialCipher(fallbackKeyFile = File(noBackupDir, "dev-cipher.key"))
    }

    private val folderTarget: FolderTarget = DesktopFolderTarget()

    override val dictionaryRepository: DictionaryRepository by lazy {
        DictionaryRepository(database.dictionaryDao()) { dictionaryImporter.deleteDictionary(it) }
    }

    override val dictionaryImporter: DictionaryImporter by lazy {
        DictionaryImporter(database)
    }

    override val dictionaryDownloader: DictionaryDownloader = DictionaryDownloader()

    override val dictionaryUpdateChecker: DictionaryUpdateChecker by lazy {
        DictionaryUpdateChecker(
            dao = database.dictionaryDao(),
            fetchText = dictionaryDownloader::fetchText,
            scope = applicationScope,
            log = { HonmaniLog.i("Honmani.dictionaries", it) },
        )
    }

    override val glossIndex: GlossIndex by lazy { GlossIndex(database) }

    override val dictionaryLookup: DictionaryLookup by lazy {
        DictionaryLookup(
            database.dictionaryDao(),
            database.termDao(),
            database.termMetaDao(),
            database.kanjiDao(),
            glossIndex,
        )
    }

    override val dictionaryImportScheduler: DictionaryImportScheduler by lazy {
        DesktopDictionaryImportScheduler(
            importer = dictionaryImporter,
            downloader = dictionaryDownloader,
            cacheDir = File(cacheDir, "dictionaries"),
            scope = applicationScope,
        )
    }

    override val bookDao: BookDao by lazy { database.bookDao() }
    override val folders: Folders by lazy { Folders(database.folderDao()) }
    override val bookmarkDao: BookmarkDao by lazy { database.bookmarkDao() }
    override val highlightDao: HighlightDao by lazy { database.highlightDao() }
    override val pronunciationDao: PronunciationDao by lazy { database.pronunciationDao() }

    override val booksDir: File = File(dataDir, "books").apply { mkdirs() }
    override val fontsDir: File = File(dataDir, "fonts").apply { mkdirs() }

    override val bookImporter: BookImporter by lazy {
        BookImporter(
            dao = bookDao,
            booksDir = booksDir,
            coversDir = File(dataDir, "covers"),
            restore = { backup.onBookAdded(it) },
        )
    }

    override val fontStore: FontStore by lazy {
        FontStore(
            dir = fontsDir,
            scope = applicationScope,
            download = { url, destination, onProgress ->
                dictionaryDownloader.download(url, destination, NetworkPurpose.FONT, onProgress = onProgress)
            },
        )
    }

    override val exampleStore: ExampleStore by lazy {
        ExampleStore(
            dir = File(dataDir, "examples"),
            scope = applicationScope,
            download = { url, destination, onProgress ->
                dictionaryDownloader.download(url, destination, NetworkPurpose.EXAMPLES, onProgress = onProgress)
            },
        )
    }

    override val exampleSentences: ExampleSentences by lazy {
        ExampleSentences(exampleStore, appearanceSettings.showExamples)
    }

    override val watchedFolder: WatchedFolder by lazy {
        WatchedFolder(
            preferences = deviceStore,
            seenFile = File(noBackupDir, "watched-folder-seen.tsv"),
            target = folderTarget,
            permitted = { folder -> File(folder).let { it.isDirectory && it.canRead() } },
        )
    }

    override val wordDao: WordDao by lazy { database.wordDao() }
    override val wordRepository: WordRepository by lazy { WordRepository(database) }

    override val reviewRepository: ReviewRepository by lazy {
        ReviewRepository(
            database = database,
            startHour = { daySettings.startHour.value },
            relevance = ::openBookRelevance,
        )
    }

    override val knownWords: KnownWords by lazy {
        KnownWords(
            resolver = KnownWordResolver(dictionaryLookup),
            batches = KnownBatchRepository(database),
            frequencyDictionary = {
                LexiconSources.frequencyOf(database.dictionaryDao().enabledReady()) {
                    database.difficultyDao().hasFrequencies(it.id)
                }?.let { it.id to it.title }
            },
            hasWordDictionary = { database.dictionaryDao().enabledReady().any { it.termCount > 0 } },
            topWords = { dictionary, maxRank ->
                database.difficultyDao().topFrequencies(dictionary, maxRank.toDouble()).map {
                    RankedWord(it.expression, it.reading, LexiconLoader.isKanaRank(it.display))
                }
            },
        )
    }

    override val wordProgressStore: WordProgressStore by lazy {
        WordProgressStore(File(dataDir, "word-progress.json"))
    }

    override val lookupRecorder: LookupRecorder by lazy {
        LookupRecorder(wordRepository, reviewRepository, wordProgressStore)
    }

    override val panelReview: PanelReview by lazy {
        PanelReview(
            reviews = reviewRepository,
            words = wordRepository,
            enabled = { reviewSettings.reviewInPanel.value },
            perDay = { reviewSettings.reviewsPerDay.value },
            knownAfterDays = { reviewSettings.knownAfterDays.value },
            scope = { null },
        )
    }

    private val readStretches: ReadStretchStore by lazy {
        ReadStretchStore(File(dataDir, "read-stretches.txt"))
    }

    override val wordKnowledge: Flow<WordKnowledge> by lazy {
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

    override val wordMarker: WordMarker by lazy {
        WordMarker(
            sources = { lexiconSources() },
            lexicon = { lexicon(it) },
            knowledge = { wordKnowledge.first() },
            due = { reviewRepository.dueExpressions(reviewSettings.reviewsPerDay.value) },
            sentenceEnds = { ankiSettings.sentenceEnds.value },
        )
    }

    override val readingDao: ReadingDao by lazy { database.readingDao() }
    override val finishedBookDao: FinishedBookDao by lazy { database.finishedBookDao() }
    override val milestoneStore: MilestoneStore by lazy { MilestoneStore(deviceStore) }
    override val dayClock: DayClock by lazy { DayClock(startHour = { daySettings.startHour.value }) }
    override val difficultyStore: DifficultyStore by lazy { DifficultyStore(File(dataDir, "difficulty")) }

    override val ttuLibrary: TtuLibrary = TtuLibrary()

    override val readingTracker: ReadingTracker by lazy {
        val store = object : ReadingStore {
            override suspend fun add(
                ttuId: Long,
                day: String,
                seconds: Long,
                characters: Long,
                listenSeconds: Long,
            ) {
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
            }
        }
        ReadingTracker(
            store = store,
            scope = applicationScope,
            startHour = { daySettings.startHour.value },
            log = { HonmaniLog.i("Honmani.stats", it) },
        ).also { tracker ->
            applicationScope.launch {
                ttuLibrary.progress.collect { books ->
                    tracker.onPositions(books.mapNotNull { book -> book.characters?.let { book.id to it } }.toMap())
                }
            }
        }
    }

    private val restoredBooks: RestoredBooks by lazy {
        RestoredBooks(File(dataDir, "restored-books.json"))
    }

    override val skillTracker: SkillTracker by lazy {
        SkillTracker(
            days = readingDao.observeAll(),
            books = bookDao.observeAll(),
            grades = difficultyStore.grades,
            knowledge = wordKnowledge,
            restored = restoredBooks.scores,
            today = dayClock::today,
        )
    }

    override val appearanceSettings: AppearanceSettings by lazy { AppearanceSettings(settingsStore, deviceStore) }
    override val readingGoalSettings: ReadingGoalSettings by lazy { ReadingGoalSettings(settingsStore) }
    override val readingTimeSettings: ReadingTimeSettings by lazy { ReadingTimeSettings(settingsStore) }
    override val readAloudSettings: ReadAloudSettings by lazy { ReadAloudSettings(settingsStore) }
    override val highlightSettings: HighlightSettings by lazy { HighlightSettings(settingsStore) }
    override val reviewSettings: ReviewSettings by lazy { ReviewSettings(settingsStore) }
    override val daySettings: DaySettings by lazy { DaySettings(settingsStore) }
    override val downloadSettings: DownloadSettings by lazy { DownloadSettings(settingsStore) }
    override val onboardingSettings: OnboardingSettings by lazy { OnboardingSettings(deviceStore) }
    override val searchHistory: SearchHistory by lazy { SearchHistory(deviceStore) }

    override val ankiSettings: AnkiSettings by lazy {
        AnkiSettings(settingsStore, credentialCipher, deviceStore)
    }

    override val ankiApi: AnkiApi by lazy {
        AnkiConnect(AnkiConnect.DEFAULT_HOST, AnkiConnect.DEFAULT_PORT)
    }

    val cardVoice: WindowsCardVoice by lazy { WindowsCardVoice() }
    val readAloudVoice: WindowsReadAloudVoice by lazy { WindowsReadAloudVoice() }

    val wordAudio: WindowsWordAudio by lazy {
        WindowsWordAudio(
            voice = { ankiSettings.voice { cardVoice } ?: cardVoice },
            cacheDir = File(cacheDir, "listen"),
            sentenceVoice = { cardVoice },
            sentenceRate = { ankiSettings.sentenceSpeed.value.rate },
        )
    }

    val uiSounds: DesktopUiSounds by lazy {
        DesktopUiSounds(
            enabled = appearanceSettings.sounds,
            wordAudio = wordAudio,
            scope = applicationScope,
        )
    }

    override val ankiExporter: AnkiExporter by lazy {
        AnkiExporter(
            anki = ankiApi,
            settings = ankiSettings,
            words = wordRepository,
            phoneVoice = { cardVoice },
            audioDir = File(cacheDir, "anki-audio"),
            details = { expression, reading ->
                withContext(Dispatchers.Default) {
                    val group = LookupGroups.from(dictionaryLookup.lookup(expression))
                        .firstOrNull { it.expression == expression && it.reading == reading }
                    WordDetails(
                        senses = group?.sections?.firstOrNull()?.senses?.map { it.glosses }.orEmpty(),
                        pitches = group?.pitches.orEmpty(),
                        frequency = group?.frequencies?.firstOrNull()?.label,
                    )
                }
            },
        )
    }

    override val ankiSync: AnkiSync by lazy {
        AnkiSync(ankiApi, ankiSettings, wordRepository)
    }

    private val restoreLock = Mutex()
    private val backupLock = Mutex()

    override val backup: Backup by lazy {
        Backup(
            database = database,
            settings = settingsStore,
            milestones = milestoneStore,
            stretches = readStretches,
            wordProgress = wordProgressStore,
            restored = restoredBooks,
            grades = { difficultyStore.grades.value },
            installationId = ::installationId,
            restoring = restoreLock,
            deviceName = ::desktopDeviceName,
            mangaLibrary = mangaLibraryStore,
        )
    }

    override val autoBackup: AutoBackup by lazy {
        AutoBackup(
            dir = File(dataDir, AutoBackup.DIRECTORY),
            device = deviceStore,
            mutex = backupLock,
            largeDir = File(dataDir, AutoBackup.LARGE_DIRECTORY),
        )
    }

    override val folderBackup: FolderBackup by lazy {
        FolderBackup(deviceStore, folderTarget, mutex = backupLock)
    }

    private val syncMerge: SyncMerge by lazy {
        SyncMerge(
            database = database,
            milestones = milestoneStore,
            stretches = readStretches,
            wordProgress = wordProgressStore,
            restored = restoredBooks,
            restoring = restoreLock,
            installationId = ::installationId,
            mangaLibrary = mangaLibraryStore,
        )
    }

    private val syncSettings: SyncSettings by lazy { SyncSettings(settingsStore, deviceStore) }

    override val syncFolder: SyncFolder by lazy {
        SyncFolder(
            device = deviceStore,
            target = folderTarget,
            installationId = ::installationId,
            deviceName = desktopDeviceName(),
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

    override val koSyncSettings: KoSyncSettings by lazy { KoSyncSettings(deviceStore, credentialCipher) }
    override val koSyncStatus: KoSyncStatus by lazy { KoSyncStatus(deviceStore) }
    private val koSyncClient: KoSyncClient by lazy { KoSyncClient() }

    override val progressSync: ProgressSync by lazy {
        ProgressSync(
            settings = koSyncSettings,
            client = koSyncClient,
            books = bookDao,
            bookFile = bookImporter::bookFile,
            scope = applicationScope,
            device = "Honmani (${desktopDeviceName()})",
            unsent = UnsentPositions(File(dataDir, "sync-unsent.json")),
            status = koSyncStatus,
        )
    }

    // Track 1: On-device PDF OCR -> EPUB
    override val ocrModelStore: OcrModelStore by lazy {
        OcrModelStore(noBackupDir, dictionaryDownloader)
    }

    override val pdfOcrPipeline: PdfOcrPipeline by lazy {
        PdfOcrPipeline(ocrModelStore)
    }

    override val pdfOcrScheduler: PdfOcrScheduler by lazy {
        DesktopPdfOcrScheduler(
            modelStore = ocrModelStore,
            pipeline = pdfOcrPipeline,
            bookImporter = bookImporter,
            workRoot = File(noBackupDir, "pdf-ocr-jobs"),
            scope = applicationScope,
        )
    }

    // Track 3: Manga reader, dedicated Manga OCR, Mihon folders, .tachibk sync
    override val mangaOcrModelStore: MangaOcrModelStore by lazy {
        MangaOcrModelStore(noBackupDir, dictionaryDownloader)
    }

    override val mangaOcrCache: MangaOcrCache by lazy {
        MangaOcrCache(noBackupDir)
    }

    override val mangaLibraryStore: MangaLibraryStore by lazy {
        MangaLibraryStore(dataDir, mangaOcrCache)
    }

    private val ndlFallbackLock = ReentrantLock()
    private var ndlFallbackRecognizer: ParseqRecognizer? = null

    override val mangaPageOcrService: MangaPageOcrService by lazy {
        MangaPageOcrService(
            modelStore = mangaOcrModelStore,
            cache = mangaOcrCache,
            ndlOcrFallback = { crop -> recognizeBubbleWithNdl(crop) },
            aiVisionFallback = { jpeg -> recognizeBubbleWithAiVision(jpeg) },
        )
    }

    override val mangaOcrScheduler: MangaOcrScheduler by lazy {
        DesktopMangaOcrScheduler(mangaPageOcrService, applicationScope)
    }

    override val tachibkSync: TachibkSync by lazy {
        TachibkSync(mangaLibraryStore, deviceStore)
    }

    // Track 4: Optional BYOK Gemini AI Explain & Vision
    override val aiSettings: AiSettings by lazy {
        AiSettings(
            deviceStore = deviceStore,
            cipher = credentialCipher,
            googleCloudKeyProvider = { ankiSettings.googleKey() },
        )
    }

    override val geminiClient: GeminiClient by lazy {
        GeminiClient(aiSettings, networkLog = networkLog)
    }

    override val networkLog: NetworkLog = NetworkLog.shared

    /** Starts lightweight background maintenance tasks on desktop app startup. */
    fun startBackgroundTasks() {
        applicationScope.launch {
            bookImporter.sweepTemporaryFiles()
            dictionaryImporter.deleteIncomplete(onlyIfIdle = true)
            withContext(Dispatchers.IO) {
                DictionaryDownloader.sweepStalePartials(cacheDir)
            }
        }
        applicationScope.launch {
            dictionaryRepository.dictionaries
                .map { all -> all.map { it.id }.toSet() }
                .distinctUntilChanged()
                .collect { glossIndex.sync() }
        }
        applicationScope.launch {
            ttuLibrary.progress.collect { books -> bookDao.setProgressByTtuIds(books.associate { it.id to it.progress }) }
        }
        applicationScope.launch {
            ttuLibrary.finished.collect { ttuId -> bookDao.setFinishedByTtuId(ttuId, System.currentTimeMillis()) }
        }
        applicationScope.launch {
            autoBackup.checkOffer()
            syncFolder.sync()
        }
    }

    override suspend fun searchableBook(ttuId: Long): BookText? = withContext(Dispatchers.IO) {
        val book = bookDao.findByTtuId(ttuId) ?: return@withContext null
        val file = bookImporter.bookFile(book)
        val documents = when (book.format) {
            BookFormat.EPUB -> EpubPositions.texts(file, withoutParentheses = true)?.map { it.text }
            BookFormat.TXT -> if (file.exists()) listOf(file.readText()) else null
        }
        documents?.let(::BookText)
    }

    override fun saveAutoBackup(force: Boolean) {
        applicationScope.launch { writeAutoBackup(force) }
    }

    /** What must be saved before the program ends: the reading time counted last, and the backup. */
    suspend fun finishBeforeExit() {
        readingTracker.setForeground(false)
        writeAutoBackup(force = false)
    }

    private suspend fun writeAutoBackup(force: Boolean) {
        readingTracker.settled()
        val outcome = autoBackup.save(force) {
            val readerSettings = try {
                // Without WebView2 no page ever answers, and the exit waits only a few seconds in all.
                withTimeoutOrNull(READER_SETTINGS_TIMEOUT_MS) { ttuLibrary.readSettings() }
            } catch (_: TtuLibraryException) {
                null
            }
            backup.export(readerSettings).withoutCatalogs()
        }
        if (folderBackup.folder == null || folderBackup.folder != syncFolder.folder) {
            when (outcome) {
                AutoBackup.Outcome.Saved -> folderBackup.copy(autoBackup.file)
                AutoBackup.Outcome.Large -> folderBackup.copy(autoBackup.largeFile)
                AutoBackup.Outcome.Skipped -> Unit
            }
        }
        syncFolder.write()
    }

    override fun syncWithFolder() {
        applicationScope.launch { syncFolder.sync() }
    }

    override fun speakWord(expression: String, reading: String) {
        applicationScope.launch {
            wordAudio.playWord(expression, reading)
        }
    }

    override fun speakSentence(sentence: String) {
        applicationScope.launch {
            wordAudio.playSentence(sentence)
        }
    }

    override fun close() {
        runCatching { readAloudVoice.shutdown() }
        runCatching { wordAudio.close() }
        runCatching { mangaPageOcrService.close() }
        ndlFallbackLock.withLock {
            runCatching { ndlFallbackRecognizer?.close() }
            ndlFallbackRecognizer = null
        }
        applicationScope.cancel()
        if (databaseInitialized.get()) {
            runCatching { database.close() }
        }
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
            is AiResult.Failure -> Result.failure(IOException("AI Vision error: ${result.error}"))
        }

    private suspend fun openBook(): BookEntity? =
        bookDao.observeAll().first().firstOrNull { it.lastOpenedAt != null }
            ?.takeIf { it.finishedAt == null && !it.hidden }

    private suspend fun openBookRelevance(): ((String) -> Double)? {
        val book = openBook() ?: return null
        val words = withContext(Dispatchers.IO) { difficultyStore.words(book.contentHash) } ?: return null
        val relevance = Relevance.of(words, Relevance.step(book.progress))
        val variants = spellingVariants()
        return { expression -> relevance.of(expression, variants.of(expression).asList()) }
    }

    private suspend fun lexiconSources(): LexiconSources? =
        LexiconSources.of(database.dictionaryDao().enabledReady()) {
            database.difficultyDao().hasFrequencies(it.id)
        }

    private val lexiconLock = Mutex()
    private var sharedLexicon: Pair<String, Lexicon>? = null

    private suspend fun lexicon(sources: LexiconSources): Lexicon = lexiconLock.withLock {
        val signature = sources.lexiconKey
        sharedLexicon?.takeIf { it.first == signature }?.second ?: withContext(Dispatchers.IO) {
            sharedLexicon = null
            val file = File(dataDir, "lexicon.bin")
            val read = Lexicon.read(file, signature)
            (read ?: LexiconLoader(database.difficultyDao()).load(sources).also {
                runCatching { it.write(file, signature) }
            }).also { sharedLexicon = signature to it }
        }
    }

    private val spellingLock = Mutex()
    private var spellings: Pair<String, SpellingVariants>? = null

    private suspend fun spellingVariants(): SpellingVariants = spellingLock.withLock {
        val terms = database.dictionaryDao().enabledReady().filter { it.termCount > 0 }
        val signature = terms.sortedBy { it.id }.joinToString("|") { "${it.id}@${it.revision}" }
        spellings?.takeIf { it.first == signature }?.second ?: run {
            val cache = File(dataDir, "spelling-variants.txt")
            SpellingVariants.load(database.difficultyDao(), terms.map { it.id }, cache, signature).also {
                spellings = signature to it
            }
        }
    }

    private fun installationId(): String =
        deviceStore.getString(KEY_INSTALLATION_ID, null) ?: UUID.randomUUID().toString().also { id ->
            deviceStore.edit { putString(KEY_INSTALLATION_ID, id) }
        }

    private fun desktopDeviceName(): String =
        runCatching { InetAddress.getLocalHost().hostName }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: System.getProperty("os.name", "Desktop")

    /**
     * Delegates folder-scoped operations to [FileFolderTarget] rooted at the chosen directory
     * so users can pick any local or cloud-synced directory on any drive while preserving all
     * traversal and symlink protections of [FileFolderTarget].
     */
    private class DesktopFolderTarget : FolderTarget {
        private fun forFolder(folder: String): FileFolderTarget {
            if (folder.isBlank() || '\u0000' in folder) throw IOException("Invalid folder path")
            return FileFolderTarget(File(folder))
        }

        private fun forFile(file: String): FileFolderTarget {
            if (file.isBlank() || '\u0000' in file) throw IOException("Invalid file path")
            val parent = File(file).absoluteFile.parentFile
                ?: throw IOException("File has no parent directory: $file")
            return FileFolderTarget(parent)
        }

        override fun grant(folder: String) = forFolder(folder).grant(folder)
        override fun release(folder: String) {}
        override fun find(folder: String, name: String): String? = forFolder(folder).find(folder, name)
        override fun create(folder: String, name: String): String = forFolder(folder).create(folder, name)
        override fun open(file: String): OutputStream = forFile(file).open(file)
        override fun delete(file: String): Boolean = forFile(file).delete(file)
        override fun list(folder: String): List<FolderFile> = forFolder(folder).list(folder)
        override fun read(file: String): InputStream = forFile(file).read(file)
        override fun canRename(file: String): Boolean = forFile(file).canRename(file)
        override fun rename(file: String, name: String): String = forFile(file).rename(file, name)
        override fun displayName(folder: String): String? = forFolder(folder).displayName(folder)
    }

    companion object {
        private const val KEY_INSTALLATION_ID = "installation_id"

        /** Longest wait for the reader page's settings when a backup is written. */
        private const val READER_SETTINGS_TIMEOUT_MS = 1_500L

        fun resolveDefaultDataDir(): File {
            if (NativeWin32Loader.isWindows) {
                val localAppData = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
                if (localAppData != null) {
                    return File(localAppData, "Honmani")
                }
                return File(File(File(System.getProperty("user.home"), "AppData"), "Local"), "Honmani")
            }
            val xdgData = System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() }
            if (xdgData != null) {
                return File(xdgData, "honmani")
            }
            return File(File(File(System.getProperty("user.home"), ".local"), "share"), "honmani")
        }
    }
}
