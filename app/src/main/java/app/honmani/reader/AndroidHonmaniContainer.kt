/*
 * Copyright (C) 2026 CNFSD Labs
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package app.honmani.reader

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
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.ui.reader.TtuLibrary
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Android adapter implementing `:shared-ui`'s [HonmaniContainer] backed by [AppContainer]. */
class AndroidHonmaniContainer(
    private val app: AppContainer,
) : HonmaniContainer {
    override val applicationScope: CoroutineScope get() = app.applicationScope
    override val database: HonmaniDatabase get() = app.database
    override val settingsStore: KeyValueStore get() = app.settingsStore
    override val deviceStore: KeyValueStore get() = app.deviceStore

    override val dictionaryRepository: DictionaryRepository get() = app.dictionaryRepository
    override val dictionaryImporter: DictionaryImporter get() = app.dictionaryImporter
    override val dictionaryDownloader: DictionaryDownloader get() = app.dictionaryDownloader
    override val dictionaryUpdateChecker: DictionaryUpdateChecker get() = app.dictionaryUpdateChecker
    override val glossIndex: GlossIndex get() = app.glossIndex
    override val dictionaryLookup: DictionaryLookup get() = app.dictionaryLookup
    override val dictionaryImportScheduler: DictionaryImportScheduler get() = app.dictionaryImportScheduler

    override val bookDao: BookDao get() = app.bookDao
    override val folders: Folders get() = app.folders
    override val bookmarkDao: BookmarkDao get() = app.bookmarkDao
    override val highlightDao: HighlightDao get() = app.highlightDao
    override val pronunciationDao: PronunciationDao get() = app.pronunciationDao
    override val bookImporter: BookImporter get() = app.bookImporter
    override val booksDir: File get() = app.booksDir
    override val fontsDir: File get() = app.fontsDir
    override val fontStore: FontStore get() = app.fontStore
    override val exampleStore: ExampleStore get() = app.exampleStore
    override val exampleSentences: ExampleSentences get() = app.exampleSentences
    override val watchedFolder: WatchedFolder get() = app.watchedFolder

    override val wordDao: WordDao get() = app.wordDao
    override val wordRepository: WordRepository get() = app.wordRepository
    override val reviewRepository: ReviewRepository get() = app.reviewRepository
    override val knownWords: KnownWords get() = app.knownWords
    override val lookupRecorder: LookupRecorder get() = app.lookupRecorder
    override val panelReview: PanelReview get() = app.panelReview
    override val wordMarker: WordMarker get() = app.wordMarker
    override val wordKnowledge: Flow<WordKnowledge> get() = app.wordKnowledge
    override val wordProgressStore: WordProgressStore get() = app.wordProgressStore

    override val readingDao: ReadingDao get() = app.readingDao
    override val finishedBookDao: FinishedBookDao get() = app.finishedBookDao
    override val milestoneStore: MilestoneStore get() = app.milestoneStore
    override val readingTracker: ReadingTracker get() = app.readingTracker
    override val skillTracker: SkillTracker get() = app.skillTracker
    override val dayClock: DayClock get() = app.dayClock
    override val difficultyStore: DifficultyStore get() = app.difficultyStore

    override val appearanceSettings: AppearanceSettings get() = app.appearanceSettings
    override val readingGoalSettings: ReadingGoalSettings get() = app.readingGoalSettings
    override val readingTimeSettings: ReadingTimeSettings get() = app.readingTimeSettings
    override val readAloudSettings: ReadAloudSettings get() = app.readAloudSettings
    override val highlightSettings: HighlightSettings get() = app.highlightSettings
    override val reviewSettings: ReviewSettings get() = app.reviewSettings
    override val daySettings: DaySettings get() = app.daySettings
    override val downloadSettings: DownloadSettings get() = app.downloadSettings
    override val onboardingSettings: OnboardingSettings get() = app.onboardingSettings
    override val searchHistory: SearchHistory get() = app.searchHistory

    override val ankiSettings: AnkiSettings get() = app.ankiSettings
    override val ankiApi: AnkiApi get() = app.ankiDroid
    override val ankiExporter: AnkiExporter get() = app.ankiExporter
    override val ankiSync: AnkiSync get() = app.ankiSync

    override val backup: Backup get() = app.backup
    override val autoBackup: AutoBackup get() = app.autoBackup
    override val folderBackup: FolderBackup get() = app.folderBackup
    override val syncFolder: SyncFolder get() = app.syncFolder
    override val koSyncSettings: KoSyncSettings get() = app.koSyncSettings
    override val koSyncStatus: KoSyncStatus get() = app.koSyncStatus
    override val progressSync: ProgressSync get() = app.progressSync

    override val ttuLibrary: TtuLibrary get() = app.ttuLibrary

    override val ocrModelStore: OcrModelStore get() = app.ocrModelStore
    override val pdfOcrPipeline: PdfOcrPipeline get() = app.pdfOcrPipeline
    override val pdfOcrScheduler: PdfOcrScheduler get() = app.pdfOcrScheduler

    override val mangaOcrModelStore: MangaOcrModelStore get() = app.mangaOcrModelStore
    override val mangaOcrCache: MangaOcrCache get() = app.mangaOcrCache
    override val mangaLibraryStore: MangaLibraryStore get() = app.mangaLibraryStore
    override val mangaPageOcrService: MangaPageOcrService get() = app.mangaPageOcrService
    override val mangaOcrScheduler: MangaOcrScheduler get() = app.mangaOcrScheduler
    override val tachibkSync: TachibkSync get() = app.tachibkSync

    override val aiSettings: AiSettings get() = app.aiSettings
    override val geminiClient: GeminiClient get() = app.geminiClient

    override val networkLog: NetworkLog get() = NetworkLog.shared

    override suspend fun searchableBook(ttuId: Long): BookText? = app.searchableBook(ttuId)

    override fun saveAutoBackup(force: Boolean) = app.saveAutoBackup(force)

    override fun syncWithFolder() = app.syncWithFolder()

    override fun speakWord(expression: String, reading: String) {
        val text = reading.ifBlank { expression }
        if (text.isBlank()) return
        app.applicationScope.launch { app.wordAudio.play(text) }
    }

    override fun speakSentence(sentence: String) {
        if (sentence.isBlank()) return
        app.applicationScope.launch { app.wordAudio.playSentence(sentence) }
    }
}
