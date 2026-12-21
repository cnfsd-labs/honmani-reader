package app.honmani.reader.sharedui.platform

import app.honmani.reader.anki.AnkiApi
import app.honmani.reader.anki.AnkiExporter
import app.honmani.reader.anki.AnkiSettings
import app.honmani.reader.anki.AnkiSync
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.ai.AiSettings
import app.honmani.reader.data.ai.GeminiClient
import app.honmani.reader.data.backup.AutoBackup
import app.honmani.reader.data.backup.Backup
import app.honmani.reader.data.backup.FolderBackup
import app.honmani.reader.data.backup.SyncFolder
import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.dictionary.DictionaryImportScheduler
import app.honmani.reader.data.dictionary.DictionaryImporter
import app.honmani.reader.data.dictionary.DictionaryRepository
import app.honmani.reader.data.dictionary.DictionaryUpdateChecker
import app.honmani.reader.data.dictionary.GlossIndex
import app.honmani.reader.data.difficulty.DifficultyStore
import app.honmani.reader.data.examples.ExampleSentences
import app.honmani.reader.data.examples.ExampleStore
import app.honmani.reader.data.fonts.FontStore
import app.honmani.reader.data.library.BookDao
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
import app.honmani.reader.data.ocr.OcrModelStore
import app.honmani.reader.data.ocr.PdfOcrPipeline
import app.honmani.reader.data.ocr.PdfOcrScheduler
import app.honmani.reader.data.review.PanelReview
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
import app.honmani.reader.data.stats.ReadingTracker
import app.honmani.reader.data.stats.SkillTracker
import app.honmani.reader.data.sync.KoSyncSettings
import app.honmani.reader.data.sync.KoSyncStatus
import app.honmani.reader.data.sync.ProgressSync
import app.honmani.reader.data.time.DayClock
import app.honmani.reader.data.words.LookupRecorder
import app.honmani.reader.data.words.WordDao
import app.honmani.reader.data.words.WordKnowledge
import app.honmani.reader.data.words.WordMarker
import app.honmani.reader.data.words.WordProgressStore
import app.honmani.reader.data.words.WordRepository
import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.known.KnownWords
import app.honmani.reader.lookup.DictionaryLookup
import app.honmani.reader.platform.KeyValueStore
import app.honmani.reader.ui.reader.TtuLibrary
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow

/**
 * Shared application dependency contract consumed by `:shared-ui` screens on both Android and
 * Windows Desktop.
 */
interface HonmaniContainer {
    val applicationScope: CoroutineScope
    val database: HonmaniDatabase
    val settingsStore: KeyValueStore
    val deviceStore: KeyValueStore

    val dictionaryRepository: DictionaryRepository
    val dictionaryImporter: DictionaryImporter
    val dictionaryDownloader: DictionaryDownloader
    val dictionaryUpdateChecker: DictionaryUpdateChecker
    val glossIndex: GlossIndex
    val dictionaryLookup: DictionaryLookup
    val dictionaryImportScheduler: DictionaryImportScheduler

    val bookDao: BookDao
    val folders: Folders
    val bookmarkDao: BookmarkDao
    val highlightDao: HighlightDao
    val pronunciationDao: PronunciationDao
    val bookImporter: BookImporter
    val booksDir: File
    val fontsDir: File
    val fontStore: FontStore
    val exampleStore: ExampleStore
    val exampleSentences: ExampleSentences
    val watchedFolder: WatchedFolder

    val wordDao: WordDao
    val wordRepository: WordRepository
    val reviewRepository: ReviewRepository
    val knownWords: KnownWords
    val lookupRecorder: LookupRecorder
    val panelReview: PanelReview
    val wordMarker: WordMarker
    val wordKnowledge: Flow<WordKnowledge>
    val wordProgressStore: WordProgressStore

    val readingDao: ReadingDao
    val finishedBookDao: FinishedBookDao
    val milestoneStore: MilestoneStore
    val readingTracker: ReadingTracker
    val skillTracker: SkillTracker
    val dayClock: DayClock
    val difficultyStore: DifficultyStore

    val appearanceSettings: AppearanceSettings
    val readingGoalSettings: ReadingGoalSettings
    val readingTimeSettings: ReadingTimeSettings
    val readAloudSettings: ReadAloudSettings
    val highlightSettings: HighlightSettings
    val reviewSettings: ReviewSettings
    val daySettings: DaySettings
    val downloadSettings: DownloadSettings
    val onboardingSettings: OnboardingSettings
    val searchHistory: SearchHistory

    val ankiSettings: AnkiSettings
    val ankiApi: AnkiApi
    val ankiExporter: AnkiExporter
    val ankiSync: AnkiSync

    val backup: Backup
    val autoBackup: AutoBackup
    val folderBackup: FolderBackup
    val syncFolder: SyncFolder
    val koSyncSettings: KoSyncSettings
    val koSyncStatus: KoSyncStatus
    val progressSync: ProgressSync

    val ttuLibrary: TtuLibrary

    // Track 1: On-device PDF OCR -> EPUB
    val ocrModelStore: OcrModelStore
    val pdfOcrPipeline: PdfOcrPipeline
    val pdfOcrScheduler: PdfOcrScheduler

    // Track 3: Manga reader, dedicated Manga OCR, Mihon folders, .tachibk sync
    val mangaOcrModelStore: MangaOcrModelStore
    val mangaOcrCache: MangaOcrCache
    val mangaLibraryStore: MangaLibraryStore
    val mangaPageOcrService: MangaPageOcrService
    val mangaOcrScheduler: MangaOcrScheduler
    val tachibkSync: TachibkSync

    // Track 4: Optional BYOK Gemini AI Explain & Vision
    val aiSettings: AiSettings
    val geminiClient: GeminiClient

    val networkLog: NetworkLog

    suspend fun searchableBook(ttuId: Long): BookText?
    fun saveAutoBackup(force: Boolean = false)
    fun syncWithFolder()
    fun speakWord(expression: String, reading: String)
    fun speakSentence(sentence: String)
}
