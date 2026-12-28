package app.honmani.reader.anki

import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.dictionary.DownloadException
import app.honmani.reader.data.dictionary.FailureReason
import app.honmani.reader.data.net.USER_AGENT
import app.honmani.reader.data.readBytesAtMost
import app.honmani.reader.data.replaceFileAtomically
import app.honmani.reader.diagnostics.NetworkLog
import app.honmani.reader.diagnostics.NetworkPurpose
import app.honmani.reader.diagnostics.logWarning
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Words spoken by people, before any made voice: the recordings of Kanji alive (one archive, downloaded once if the
 * reader wants it) and, for the rest, an address of the reader's own that answers with recordings as Yomitan's do.
 */
class WordRecordings(
    /** Where the archive is kept. */
    private val dir: File,
    /** Single recordings, taken out of the archive or fetched; may go at any time. */
    private val cacheDir: File,
    private val downloader: DictionaryDownloader,
    /** The lines of [LIST]: word, reading, name of the recording. */
    private val list: () -> String?,
    /** The reader's own address with {term} and {reading}; null for none. */
    private val address: () -> String?,
    private val networkLog: NetworkLog = NetworkLog.shared,
    private val pack: Pack = KANJI_ALIVE,
    private val now: () -> Long = System::currentTimeMillis,
) {
    data class Pack(val url: String, val bytes: Long, val sha256: String, val folder: String, val extension: String)

    private val archive = File(dir, "recordings.zip")
    private val _isInstalled = MutableStateFlow(archive.length() == pack.bytes)
    val isInstalled: StateFlow<Boolean> = _isInstalled.asStateFlow()

    val sizeBytes: Long get() = pack.bytes

    private val names: Map<Pair<String, String>, String> by lazy {
        list().orEmpty().lineSequence().filter { !it.startsWith("#") }.map { it.split('\t') }.filter { it.size == 3 }
            .associate { (word, reading, name) -> (word to reading) to name }
    }

    private val taking = Mutex()

    /** Asked for since the start without an answer: not asked again for every tap. */
    private val missing = ConcurrentHashMap.newKeySet<String>()

    /** The address could not be reached: left alone until then, so that a hundred cards don't each wait for it. */
    @Volatile
    private var quietUntil = 0L

    /** Fetches the archive; an interrupted download goes on where it stopped. */
    suspend fun download(onFraction: (Float) -> Unit) = withContext(Dispatchers.IO) {
        if (archive.length() == pack.bytes) return@withContext
        dir.mkdirs()
        val partial = DictionaryDownloader.partialFile(dir, pack.url)
        val fresh = File(dir, "recordings.new")
        downloader.download(pack.url, fresh, NetworkPurpose.WORD_RECORDINGS, partial) { done, _ -> onFraction(done.toFloat() / pack.bytes) }
        if (fresh.length() != pack.bytes || sha256(fresh) != pack.sha256) {
            fresh.delete()
            throw DownloadException("The recordings did not arrive as expected", reason = FailureReason.OTHER)
        }
        if (!replaceFileAtomically(fresh, archive)) throw IOException("Could not move the recordings into place")
        _isInstalled.value = true
    }

    suspend fun delete() = withContext(Dispatchers.IO) {
        taking.withLock {
            dir.deleteRecursively()
            cacheDir.listFiles()?.filter { !it.name.startsWith(FETCHED) }?.forEach { it.delete() }
            _isInstalled.value = false
        }
    }

    /**
     * The recording of [expression] read as [reading]; null if there is none. Without [online] the reader's address is
     * not asked, only what it answered before is used. Never throws but for a cancellation.
     */
    suspend fun find(expression: String, reading: String, online: Boolean): File? = withContext(Dispatchers.IO) {
        val word = expression.trim()
        val said = hiragana(reading.trim().ifEmpty { word })
        if (word.isEmpty()) return@withContext null
        try {
            taking.withLock { fromArchive(word, said) } ?: fromAddress(word, said, online)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logWarning(TAG, "Finding a recording failed", e)
            null
        }
    }

    private fun fromArchive(word: String, said: String): File? {
        if (!_isInstalled.value) return null
        val name = names[word to said] ?: return null
        // The names hold brackets and the like, but nothing that leads out of the folder.
        val file = File(cacheDir, "$name.${pack.extension}")
        if (file.length() > 0) return file.also { it.setLastModified(System.currentTimeMillis()) }
        val bytes = ZipFile(archive).use { zip ->
            zip.getEntry("${pack.folder}/$name.${pack.extension}")?.let { entry -> zip.getInputStream(entry).use { it.readBytesAtMost(MAX_BYTES) } }
        } ?: return null
        return keep(file, bytes)
    }

    private fun fromAddress(word: String, said: String, online: Boolean): File? {
        val url = address()?.let { fill(it, word, said) } ?: return null
        val name = FETCHED + sha1(url)
        cacheDir.listFiles { file -> file.nameWithoutExtension == name && file.extension != "part" }?.firstOrNull()?.let {
            it.setLastModified(System.currentTimeMillis())
            return it
        }
        if (!online || url in missing || now() < quietUntil) return null
        val bytes = try {
            recordingAt(url)
        } catch (e: IOException) {
            quietUntil = now() + QUIET_MS
            throw e
        }
        val extension = bytes?.let(::kindOf)
        if (extension == null) {
            missing += url
            return null
        }
        return keep(File(cacheDir, "$name.$extension"), bytes)
    }

    /** What [url] answers for one word, for the reader who has just entered an address: whether a recording came. */
    suspend fun tryAddress(template: String): Boolean = withContext(Dispatchers.IO) {
        val url = fill(template, "食べる", "たべる") ?: return@withContext false
        try {
            recordingAt(url)?.let(::kindOf) != null
        } catch (e: IOException) {
            false
        }
    }

    /** The recording at [url], or the first one that a list there names; null if there is none. */
    private fun recordingAt(url: String): ByteArray? {
        val answer = get(url) ?: return null
        if (answer.firstOrNull() != '{'.code.toByte()) return answer
        val listed = try {
            val root = Json.parseToJsonElement(answer.decodeToString()) as? JsonObject
            root?.get("audioSources")?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
        } catch (e: IllegalArgumentException) {
            null
        }
        return listed?.takeIf(::isWeb)?.let(::get)
    }

    private fun get(url: String): ByteArray? {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            val status = try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.responseCode
            } catch (e: IOException) {
                networkLog.failed(NetworkPurpose.WORD_RECORDINGS, url, e)
                throw e
            }
            networkLog.answered(NetworkPurpose.WORD_RECORDINGS, url, status, connection.contentLengthLong)
            if (status != HttpURLConnection.HTTP_OK) return null
            return connection.inputStream.use { it.readBytesAtMost(MAX_BYTES) }.takeIf { it.isNotEmpty() && sha256(it) != NOT_AVAILABLE }
        } finally {
            connection.disconnect()
        }
    }

    private fun keep(file: File, bytes: ByteArray): File? {
        cacheDir.mkdirs()
        val part = File(cacheDir, file.name + ".part")
        part.writeBytes(bytes)
        if (!replaceFileAtomically(part, file)) return null
        cacheDir.listFiles()?.takeIf { it.size > MAX_FILES }?.sortedByDescending { it.lastModified() }?.drop(MAX_FILES)?.forEach { it.delete() }
        return file
    }

    companion object {
        private const val TAG = "Honmani.recordings"

        /** Made from Kanji alive's own list (language-data/ka_data.csv); words listed with two readings are left out. */
        const val LIST = "word-recordings.txt"

        /** https://github.com/kanjialive/kanji-data-media, CC BY 4.0. */
        val KANJI_ALIVE = Pack(
            url = "https://media.kanjialive.com/examples_audio/audio-aac.zip",
            bytes = 74_094_640,
            sha256 = "31bf95b8e873af4ea8cdb3d80e4d2cd5298664004fb1011ec0d5fceabd9b3299",
            folder = "audio-aac",
            extension = "aac",
        )

        private const val FETCHED = "own-"
        private const val MAX_FILES = 500
        private const val MAX_BYTES = 2 shl 20
        private const val TIMEOUT_MS = 5_000
        private const val QUIET_MS = 60_000L

        /** The spoken "not available" that JapanesePod101's address gives instead of an error. */
        private const val NOT_AVAILABLE = "ae6398b5a27bc8c0a771df6c907ade794be15518174773c58c7c7ddd17098906"

        /** Whether [template] can be asked for a word. */
        fun isAddress(template: String): Boolean = fill(template.trim(), "語", "ご") != null

        private fun fill(template: String, word: String, said: String): String? {
            if ("{term}" !in template && "{reading}" !in template) return null
            fun encoded(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
            return template.replace("{term}", encoded(word)).replace("{reading}", encoded(said)).takeIf(::isWeb)
        }

        private fun isWeb(url: String): Boolean = try {
            URI(url).let { (it.scheme.equals("http", true) || it.scheme.equals("https", true)) && !it.host.isNullOrEmpty() }
        } catch (e: java.net.URISyntaxException) {
            false
        }

        /** The kind of sound file by its first bytes; null if it is none (an error page, say). */
        internal fun kindOf(bytes: ByteArray): String? {
            fun at(i: Int) = bytes.getOrElse(i) { 0 }.toInt() and 0xFF
            fun text(from: Int, length: Int) = bytes.drop(from).take(length).map { it.toInt().toChar() }.joinToString("")
            return when {
                text(0, 3) == "ID3" -> "mp3"
                at(0) == 0xFF && at(1) and 0xF6 == 0xF0 -> "aac"
                at(0) == 0xFF && at(1) and 0xE0 == 0xE0 -> "mp3"
                text(0, 4) == "OggS" -> "ogg"
                text(0, 4) == "RIFF" -> "wav"
                text(4, 4) == "ftyp" -> "m4a"
                else -> null
            }
        }

        private fun hiragana(text: String): String =
            text.map { if (it in 'ァ'..'ヶ') it - ('ァ' - 'ぁ') else it }.joinToString("")

        private fun hex(digest: ByteArray) = digest.joinToString("") { "%02x".format(it) }

        private fun sha1(text: String) = hex(MessageDigest.getInstance("SHA-1").digest(text.toByteArray())).take(20)

        private fun sha256(bytes: ByteArray) = hex(MessageDigest.getInstance("SHA-256").digest(bytes))

        private fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(1 shl 16)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return hex(digest.digest())
        }
    }
}
