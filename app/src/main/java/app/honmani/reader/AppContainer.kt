package app.honmani.reader

import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.core.content.ContextCompat
import app.honmani.reader.anki.AnkiAnswersWorker
import app.honmani.reader.anki.AnkiApi
import app.honmani.reader.anki.AnkiDroid
import app.honmani.reader.anki.AnkiReviews
import app.honmani.reader.anki.DuckingFocus
import app.honmani.reader.anki.PhoneVoice
import app.honmani.reader.anki.WordAudio
import app.honmani.reader.audio.AmbienceOutput
import app.honmani.reader.audio.AndroidAmbienceOutput
import app.honmani.reader.audio.UiSounds
import app.honmani.reader.data.HonmaniDatabase
import app.honmani.reader.data.backup.ContentFolderTarget
import app.honmani.reader.data.backup.FolderTarget
import app.honmani.reader.data.create
import app.honmani.reader.data.dictionary.DictionaryImportScheduler
import app.honmani.reader.data.dictionary.WorkManagerDictionaryImportScheduler
import app.honmani.reader.data.difficulty.DifficultyWorker
import app.honmani.reader.data.library.BookFormat
import app.honmani.reader.data.library.DocumentTree
import app.honmani.reader.data.library.ResolverDocumentTree
import app.honmani.reader.data.library.openPickedFile
import app.honmani.reader.data.manga.MangaOcrScheduler
import app.honmani.reader.data.manga.WorkManagerMangaOcrScheduler
import app.honmani.reader.data.net.LoginGate
import app.honmani.reader.data.net.NetworkWatch
import app.honmani.reader.data.ocr.PdfOcrScheduler
import app.honmani.reader.data.ocr.WorkManagerPdfOcrScheduler
import app.honmani.reader.data.opds.KeystoreCredentialCipher
import app.honmani.reader.data.sync.EpubPositions
import app.honmani.reader.data.sync.ProgressSync
import app.honmani.reader.diagnostics.ReaderDiagnostics
import app.honmani.reader.diagnostics.logWarning
import app.honmani.reader.lookup.RadicalIndex
import app.honmani.reader.lookup.load
import app.honmani.reader.platform.AndroidKeyValueStore
import app.honmani.reader.platform.KeyValueStore
import app.honmani.reader.readaloud.AudioInfo
import app.honmani.reader.readaloud.AudiobookExportResult
import app.honmani.reader.readaloud.AudiobookExporter
import app.honmani.reader.readaloud.AudiobookLoader
import app.honmani.reader.readaloud.AudiobookStore
import app.honmani.reader.readaloud.ClipBook
import app.honmani.reader.readaloud.LibraryAudiobooks
import app.honmani.reader.readaloud.MediaClipCutter
import app.honmani.reader.readaloud.PlaybackHub
import app.honmani.reader.readaloud.SentenceClips
import app.honmani.reader.readaloud.SessionModes
import app.honmani.reader.readaloud.generate.AudiobookEnvironment
import app.honmani.reader.readaloud.generate.AudiobookMaker
import app.honmani.reader.readaloud.generate.AudiobookScheduler
import app.honmani.reader.readaloud.generate.GoogleSentenceVoice
import app.honmani.reader.readaloud.generate.WorkManagerAudiobookScheduler
import app.honmani.reader.sharedui.platform.HonmaniContainer
import app.honmani.reader.ui.library.OpenedBooks
import app.honmani.reader.ui.library.PickedFile
import app.honmani.reader.ui.reader.AudiobookSession
import app.honmani.reader.ui.search.SearchRequests
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Honmani's dependencies on Android; what the desktop app has too is in [HonmaniContainer]. */
class AppContainer(context: Context) : HonmaniContainer() {
    private val appContext = context.applicationContext
    override val database: HonmaniDatabase by lazy { HonmaniDatabase.create(appContext) }
    override val filesDir: File get() = appContext.filesDir
    override val noBackupDir: File get() = appContext.noBackupFilesDir
    override val cacheDir: File get() = appContext.cacheDir

    override val appVersion: String by lazy {
        runCatching { appContext.packageManager.getPackageInfo(appContext.packageName, 0).versionName }.getOrNull().orEmpty()
    }

    // The settings file is the only one cloud backup keeps (`res/xml/data_extraction_rules.xml`).
    override val settingsStore: KeyValueStore by lazy { store(SETTINGS) }
    override val deviceStore: KeyValueStore by lazy { store(DEVICE_SETTINGS) }

    override fun smallStore(name: String): KeyValueStore = store(name)

    private fun store(name: String) = AndroidKeyValueStore(appContext.getSharedPreferences(name, Context.MODE_PRIVATE))

    override val credentialCipher = KeystoreCredentialCipher()
    override val folderTarget: FolderTarget by lazy { ContentFolderTarget(appContext.contentResolver) }
    override val deviceName: String get() = Build.MODEL

    override fun mayRead(folder: String): Boolean =
        appContext.contentResolver.persistedUriPermissions.any { it.uri.toString() == folder && it.isReadPermission }

    override fun openDocumentTree(handle: String): DocumentTree? = try {
        handle.takeIf { it.isNotBlank() }?.let { ResolverDocumentTree(appContext.contentResolver, Uri.parse(it)) }
    } catch (_: IllegalArgumentException) {
        // Not a tree address.
        null
    }

    override fun openOutput(handle: String): OutputStream? = appContext.contentResolver.openOutputStream(Uri.parse(handle), "wt")

    override fun deleteOutput(handle: String) {
        try {
            DocumentsContract.deleteDocument(appContext.contentResolver, Uri.parse(handle))
        } catch (e: Exception) {
            logWarning("Honmani.files", "Deleting the unfinished file failed", e)
        }
    }

    override fun openPicked(handle: String): PickedFile? = openPickedFile(appContext.contentResolver, Uri.parse(handle))

    override fun openAsset(path: String): InputStream? = try {
        appContext.assets.open(path)
    } catch (_: IOException) {
        null
    }

    override fun showMessage(text: String) {
        ContextCompat.getMainExecutor(appContext).execute {
            Toast.makeText(appContext, text, if (text.length > SHORT_MESSAGE) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
        }
    }

    override fun mayPlayByItself(): Boolean {
        val manager = appContext.getSystemService(AudioManager::class.java)
        return manager == null || manager.ringerMode == AudioManager.RINGER_MODE_NORMAL
    }

    override fun radicalIndex(): RadicalIndex = RadicalIndex.load(appContext)

    override fun logLookup(text: String) {
        super.logLookup(text)
        // Timings for "Share diagnostics", beside the page's tap timing.
        readerDiagnostics.log("lookup: $text")
    }

    val readerDiagnostics = ReaderDiagnostics()

    /** Book files from other apps, on their way to the library. */
    val openedBooks = OpenedBooks()
    val searchRequests = SearchRequests()

    /** The reader's voice as the media notification shows it (PlaybackService). */
    val playback = PlaybackHub()

    private val ankiDroid by lazy { AnkiDroid(appContext) }
    override val ankiApi: AnkiApi get() = ankiDroid
    override val ankiReviews: AnkiReviews get() = ankiDroid

    override fun planAnkiAnswers() = AnkiAnswersWorker.plan(appContext)

    /**
     * Over plain http, logins wait for the server to ask, per network, and never go on a
     * hotspot with a login page (see [LoginGate]).
     */
    private val networkWatch: NetworkWatch by lazy { NetworkWatch(appContext) }

    override val loginGate: LoginGate by lazy {
        LoginGate(network = networkWatch::current, hotspot = networkWatch::isHotspot)
    }

    override fun isMetered(): Boolean = networkWatch.isMetered()

    override fun isHotspot(): Boolean = networkWatch.isHotspot()

    override fun resendWhenOnline(sync: ProgressSync) {
        // Pages read without a connection go out when there is one again, or now.
        networkWatch.onAvailable(sync::resend)
        sync.resend()
    }

    /** One phone voice for the app, so its engine stays connected between cards. */
    override val deviceVoice: PhoneVoice by lazy { PhoneVoice(appContext, applicationScope) }

    /**
     * The lookup panel's listen button: the card voice, or the phone's when card audio is off;
     * its read-aloud button for the sentence always uses the phone's voice.
     */
    override val uiSounds: UiSounds by lazy { UiSounds(appContext, appearanceSettings.sounds, wordAudio, ambiencePlaying = { ambience.playing }) }

    override fun openAmbienceOutput(): AmbienceOutput? = AndroidAmbienceOutput.open(appContext)
    override fun heardInPrivate(): Boolean = AndroidAmbienceOutput.inPrivate(appContext)

    override val wordAudio: WordAudio by lazy {
        WordAudio(
            voice = { ankiSettings.voice { deviceVoice } ?: deviceVoice },
            dir = File(appContext.cacheDir, "listen"),
            sentenceVoice = { deviceVoice },
            sentenceRate = { ankiSettings.sentenceSpeed.value.rate },
            focus = DuckingFocus(appContext.getSystemService(AudioManager::class.java)),
        )
    }

    /** Each book's audiobook pairing and the subtitle matching, on this phone only (reader menu → Audiobook). */
    val audiobookStore: AudiobookStore by lazy { AudiobookStore(deviceStore, File(appContext.filesDir, "audiobook")) }
    val sessionModes: SessionModes by lazy { SessionModes(audiobookStore::lastMode, audiobookStore::saveLastMode) }
    val audiobookLoader: AudiobookLoader by lazy { AudiobookLoader(audiobookStore) }

    /** Makes generated audiobooks (Google voice, one request per sentence) into `files/audiobook/generated`. */
    val audiobookMaker: AudiobookMaker by lazy { AudiobookMaker(File(appContext.filesDir, "audiobook/generated"), audiobookStore) }

    override suspend fun sentenceClip(bookId: Long?, bookTitle: String?, sentence: String): File? =
        sentenceClips.clip(bookId, bookTitle, sentence)

    /** Saves a book's audiobook (audio and subtitles) into a folder the reader picks. */
    val audiobookExporter: AudiobookExporter by lazy {
        val resolver = appContext.contentResolver
        AudiobookExporter(
            store = audiobookStore,
            maker = audiobookMaker,
            openAudio = { resolver.openInputStream(Uri.parse(it)) },
            audioInfo = { address ->
                val uri = Uri.parse(address)
                val name = try {
                    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                        ?.use { if (it.moveToFirst()) it.getString(0) else null }
                } catch (_: Exception) {
                    null
                }
                AudioInfo(name, try { resolver.getType(uri) } catch (_: Exception) { null })
            },
            openTree = { tree ->
                try {
                    ResolverDocumentTree(resolver, tree)
                } catch (_: IllegalArgumentException) {
                    // Not a tree address.
                    null
                }
            },
            openOutput = { resolver.openOutputStream(it, "wt") },
        )
    }

    override val audiobooks: LibraryAudiobooks by lazy {
        object : LibraryAudiobooks {
            override val changes: Flow<Int> get() = sessionModes.changes

            override fun canExport(bookHash: String): Boolean = audiobookExporter.canExport(bookHash)

            override suspend fun export(bookHash: String, title: String, folder: String): AudiobookExportResult =
                audiobookExporter.export(bookHash, title, Uri.parse(folder))

            override fun continueListening(bookHash: String): Boolean =
                sessionModes.continueListening(bookHash, audiobookStore.pairing(bookHash) != null, audiobookStore.position(bookHash))

            override fun armAutoplay(bookHash: String) = sessionModes.armAutoplay(bookHash, SystemClock.elapsedRealtime())

            override suspend fun forget(bookHash: String) {
                val pairedAudio = audiobookStore.pairing(bookHash)?.audio
                audiobookStore.forget(bookHash)
                if (pairedAudio != null) AudiobookSession.releaseIfUnused(appContext, audiobookStore, pairedAudio)
                // A generated audiobook: stop the job, then delete generated/<hash>/ (and its pairing).
                audiobookScheduler.cancel(bookHash)
                audiobookMaker.delete(bookHash)
            }
        }
    }

    /** What the audiobook worker needs; the worker is created by WorkManager, so it asks for this. */
    val audiobookEnvironment: AudiobookEnvironment by lazy {
        AudiobookEnvironment(
            maker = audiobookMaker,
            voice = { name -> ankiSettings.googleKey()?.let { GoogleSentenceVoice(it, name) } },
            title = { hash -> bookDao.findByHash(hash)?.title },
        )
    }

    val audiobookScheduler: AudiobookScheduler by lazy { WorkManagerAudiobookScheduler(appContext, audiobookMaker) }

    /** Sentence audio cut from a book's paired audiobook, for Anki cards (null: the voice speaks). */
    val sentenceClips: SentenceClips by lazy {
        SentenceClips(
            store = audiobookStore,
            loader = audiobookLoader,
            cutter = MediaClipCutter(appContext),
            audioStamp = ::audioStamp,
            book = { id, title ->
                val book = id?.let { bookDao.find(it) }
                    ?: title?.let { bookDao.findByTitle(it).singleOrNull() }
                book?.let {
                    val file = bookImporter.bookFile(it)
                    ClipBook(it.contentHash, epub = true) {
                        if (it.format == BookFormat.EPUB) EpubPositions.countedText(file) else EpubPositions.countedPlainText(file)
                    }
                }
            },
        )
    }

    /** The audio file's size and modified time as "size-modified" ("" if the provider tells neither). */
    private fun audioStamp(audio: String): String = try {
        appContext.contentResolver.query(
            Uri.parse(audio),
            arrayOf(OpenableColumns.SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED),
            null, null, null,
        )?.use { c -> if (c.moveToFirst()) "${c.getLong(0)}-${c.getLong(1)}" else "" } ?: ""
    } catch (e: Exception) {
        ""
    }

    /** Starts again the audiobook jobs that wait for Honmani to open ([AudiobookScheduler.resumeWaitingForApp]). */
    fun resumeAudiobooks() {
        applicationScope.launch(Dispatchers.IO) { runCatching { audiobookScheduler.resumeWaitingForApp() } }
    }

    override val dictionaryImportScheduler: DictionaryImportScheduler by lazy {
        WorkManagerDictionaryImportScheduler(appContext)
    }

    override val pdfOcrScheduler: PdfOcrScheduler by lazy { WorkManagerPdfOcrScheduler(appContext, applicationScope) }

    override val mangaOcrScheduler: MangaOcrScheduler by lazy { WorkManagerMangaOcrScheduler(appContext, applicationScope) }

    override fun scheduleGrading() = DifficultyWorker.schedule(appContext)

    internal companion object {
        /** Shared preferences files; the backup rules in `res/xml` name them as `<name>.xml`. */
        const val SETTINGS = "settings"
        const val DEVICE_SETTINGS = "device"

        /** A message up to this long shows for the shorter of Android's two times. */
        private const val SHORT_MESSAGE = 60
    }
}
