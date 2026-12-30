package app.honmani.reader.desktop

import java.util.concurrent.ConcurrentHashMap
import app.honmani.reader.anki.AnkiApi
import app.honmani.reader.anki.AnkiConnect
import app.honmani.reader.audio.AmbienceOutput
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.backup.FileFolderTarget
import app.honmani.reader.data.backup.FolderFile
import app.honmani.reader.data.backup.FolderTarget
import app.honmani.reader.data.createDesktop
import app.honmani.reader.data.dictionary.DictionaryImportScheduler
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.FileDocumentTree
import app.honmani.reader.data.manga.MangaOcrScheduler
import app.honmani.reader.data.ocr.PdfOcrScheduler
import app.honmani.reader.lookup.RadicalIndex
import app.honmani.reader.lookup.loadFromResources
import app.honmani.reader.platform.FileKeyValueStore
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.KeyValueStore
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.sharedui.platform.installSkiaImageDecoding
import app.honmani.reader.ui.library.PickedFile
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Honmani's dependencies on the desktop; what the Android app has too is in [HonmaniContainer].
 *
 * Persists app state under `%LOCALAPPDATA%\Honmani` on Windows or `$XDG_DATA_HOME/honmani`
 * (`~/.local/share/honmani`) on Linux/macOS.
 */
class DesktopContainer(
    val dataDir: File = resolveDefaultDataDir(),
) : HonmaniContainer(), AutoCloseable {
    override val filesDir: File get() = dataDir
    override val noBackupDir: File = File(dataDir, "local").apply { mkdirs() }
    override val cacheDir: File = File(dataDir, "cache").apply { mkdirs() }

    /** Set by the installed app's launcher; a run from the sources has none. */
    override val appVersion: String = System.getProperty("jpackage.app-version") ?: "dev"
    val webView2Dir: File = File(dataDir, "WebView2").apply { mkdirs() }

    private val databaseInitialized = AtomicBoolean(false)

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

    override val credentialCipher: DpapiCredentialCipher by lazy {
        DpapiCredentialCipher(fallbackKeyFile = File(noBackupDir, "dev-cipher.key"))
    }

    override val folderTarget: FolderTarget = DesktopFolderTarget()

    override fun mayRead(folder: String): Boolean = File(folder).let { it.isDirectory && it.canRead() }

    override fun openDocumentTree(handle: String): DocumentTree? {
        if (handle.isBlank() || '\u0000' in handle) return null
        val dir = File(handle)
        return if (dir.isDirectory) FileDocumentTree(dir) else null
    }

    /** Files being written; only those are taken away after a failure, not one that was only picked to be overwritten. */
    private val written = ConcurrentHashMap.newKeySet<String>()

    override fun openOutput(handle: String): OutputStream = File(handle).outputStream().also { written += handle }

    override fun deleteOutput(handle: String) {
        if (written.remove(handle)) File(handle).delete()
    }

    override fun openPicked(handle: String): PickedFile? = File(handle).let { file ->
        try {
            PickedFile(file.name, file.inputStream())
        } catch (e: IOException) {
            HonmaniLog.w("Honmani.library", "Could not open the picked file", e)
            null
        }
    }

    override fun openAsset(path: String): InputStream? = DesktopContainer::class.java.classLoader.getResourceAsStream("assets/$path")

    // The page may be hidden, or WebView2 missing: a book must not fail to be added because of it.
    override val readerTakesNewBooks: Boolean get() = false

    override fun smallStore(name: String): KeyValueStore = FileKeyValueStore(File(dataDir, "$name.json"))

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** What [showMessage] says, for the window to show. */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    override fun showMessage(text: String) {
        _messages.tryEmit(text)
    }

    override fun radicalIndex(): RadicalIndex = RadicalIndex.loadFromResources()

    override val deviceName: String by lazy {
        runCatching { InetAddress.getLocalHost().hostName }.getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: System.getProperty("os.name", "Desktop")
    }

    override val ankiApi: AnkiApi by lazy { AnkiConnect(AnkiConnect.DEFAULT_HOST, AnkiConnect.DEFAULT_PORT) }

    override val deviceVoice: WindowsCardVoice by lazy { WindowsCardVoice() }
    val readAloudVoice: WindowsReadAloudVoice by lazy { WindowsReadAloudVoice() }

    override val wordAudio: WindowsWordAudio by lazy {
        WindowsWordAudio(
            voice = { ankiSettings.voice { deviceVoice } ?: deviceVoice },
            cacheDir = File(cacheDir, "listen"),
            sentenceVoice = { deviceVoice },
            sentenceRate = { ankiSettings.sentenceSpeed.value.rate },
        )
    }

    override val uiSounds: DesktopUiSounds by lazy {
        DesktopUiSounds(
            enabled = appearanceSettings.sounds,
            wordAudio = wordAudio,
            scope = applicationScope,
        )
    }

    override fun openAmbienceOutput(): AmbienceOutput? = DesktopAmbienceOutput.open()

    override val dictionaryDownloadDir: File get() = File(cacheDir, "dictionaries")

    override val dictionaryImportScheduler: DictionaryImportScheduler by lazy {
        DesktopDictionaryImportScheduler(
            importer = dictionaryImporter,
            downloader = dictionaryDownloader,
            cacheDir = dictionaryDownloadDir,
            scope = applicationScope,
        )
    }

    override val pdfOcrScheduler: PdfOcrScheduler by lazy {
        DesktopPdfOcrScheduler(
            modelStore = ocrModelStore,
            pipeline = pdfOcrPipeline,
            bookImporter = bookImporter,
            workRoot = File(noBackupDir, "pdf-ocr-jobs"),
            scope = applicationScope,
            pendingDir = pdfPendingDir,
        )
    }

    override val mangaOcrScheduler: MangaOcrScheduler by lazy {
        DesktopMangaOcrScheduler(mangaPageOcrService, applicationScope)
    }

    override fun scheduleGrading() {
        applicationScope.launch { bookGrader.gradeAll() }
    }

    /** Starts background work on app startup. */
    fun startBackgroundTasks() {
        sweepLeftovers()
        startGlossIndex()
        startGrading()
        opdsAutoImport.start()
        applicationScope.launch { mangaServers.check() }
        mangaTracking.start()
        dictionaryUpdateChecker.start()
        checkAutoBackupOffer()
        syncWithFolder()
        // PDFs whose question or conversion the last run did not get to: nothing asks about them again.
        val started = System.currentTimeMillis()
        applicationScope.launch(Dispatchers.IO) {
            pdfPendingDir.listFiles()?.forEach { if (it.lastModified() < started) it.delete() }
        }
    }

    /** What must be saved before the program ends: the reading time and position reached last, and the backup. */
    suspend fun finishBeforeExit() {
        readingTracker.setForeground(false)
        unsavedReading.forEach { it() }
        // Written down first, so a slow server only delays it until the next start.
        progressSync.flush()
        autoBackupNow(force = false)
        progressSync.idle()
    }

    // Without WebView2 no page ever answers, and the exit waits only a few seconds in all.
    override suspend fun readerSettings(): Map<String, String?>? =
        withTimeoutOrNull(READER_SETTINGS_TIMEOUT_MS) { ttuLibrary.readSettings() }

    override fun close() {
        runCatching { readAloudVoice.shutdown() }
        runCatching { wordAudio.close() }
        closeModels()
        applicationScope.cancel()
        if (databaseInitialized.get()) {
            runCatching { database.close() }
        }
    }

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
