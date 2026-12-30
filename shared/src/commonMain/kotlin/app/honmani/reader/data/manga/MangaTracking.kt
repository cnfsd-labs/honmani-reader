package app.honmani.reader.data.manga

import app.honmani.reader.data.opds.CredentialCipher
import app.honmani.reader.data.opds.CredentialException
import app.honmani.reader.data.writeTextAtomically
import app.honmani.reader.platform.HonmaniLog
import app.honmani.reader.platform.KeyValueStore
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Tells the reader's list on AniList, if they signed in, how far they read each manga. Only this way round, and only ever
 * further: nothing is taken from there, and what the list has already is left alone.
 *
 * What is still to be sent is not kept anywhere: it is what the shelf has beyond [Notes.told], so a chapter finished
 * without a connection goes out the next time. The token stays encrypted on this device and is in no backup.
 */
class MangaTracking(
    private val scope: CoroutineScope,
    private val library: () -> StateFlow<MangaLibrarySnapshot>,
    private val preferences: KeyValueStore,
    private val cipher: CredentialCipher,
    private val tracker: MangaTracker,
    private val file: File,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** The entry a series goes to. */
    @Serializable
    data class Link(val id: Int, val title: String)

    @Serializable
    data class Notes(
        /** The reader's name on AniList; null: not signed in. */
        val name: String? = null,
        /** AniList refused the token; nothing is sent until the reader signs in again. */
        val signInEnded: Boolean = false,
        val links: Map<String, Link> = emptyMap(),
        /** How far each series was when it was last sent, or when the reader signed in: that alone sends nothing. */
        val told: Map<String, MangaMark> = emptyMap(),
        /** No entry has the title of these, or several do; the reader can choose one. */
        val notFound: Set<String> = emptySet(),
        /** Not to be sent, the reader said. */
        val skipped: Set<String> = emptySet(),
    )

    enum class SignIn { IDLE, CHECKING, REFUSED, NO_CONNECTION, NOT_SAVED }

    private val mutex = Mutex()
    private val _notes = MutableStateFlow(read())
    val notes: StateFlow<Notes> = _notes.asStateFlow()

    private val _signIn = MutableStateFlow(SignIn.IDLE)
    val signIn: StateFlow<SignIn> = _signIn.asStateFlow()

    /** Watches the shelf from now on. */
    fun start(): Job = scope.launch(Dispatchers.IO) {
        if (notes.value.name == null) notes.first { it.name != null }
        library().collect {
            sendWhatIsNew()
            delay(PAUSE_MS)
        }
    }

    /** The page of AniList where the reader allows it is about to be opened. */
    fun signInOpened() {
        _signIn.value = SignIn.IDLE
        preferences.edit { putLong(KEY_ASKED, now()) }
    }

    /**
     * AniList sent the reader back to the app with [address]. Only within [ANSWER_MS] of [signInOpened]: any page could
     * open such an address, and with it send what the reader reads to somebody else's list.
     */
    fun returned(address: String): Job? {
        if (!address.startsWith(RETURN_ADDRESS)) return null
        val asked = preferences.getLong(KEY_ASKED, 0L)
        if (asked == 0L || now() - asked !in 0..ANSWER_MS) return null
        preferences.edit { remove(KEY_ASKED) }
        val token = tokenIn(address)
        if (token == null) {
            _signIn.value = SignIn.REFUSED
            return null
        }
        return signIn(token)
    }

    /** Signs in with [token], from AniList's answer or pasted from its page. */
    fun signIn(token: String): Job = scope.launch(Dispatchers.IO) {
        mutex.withLock {
            _signIn.value = SignIn.CHECKING
            _signIn.value = try {
                // Pasted: maybe the whole address, or with a line break in it.
                val clean = (tokenIn(token) ?: token).filterNot { it.isWhitespace() }
                if (clean.isEmpty() || clean.any { it.code !in 33..126 }) throw SignInEndedException()
                val name = tracker.name(clean)
                val encrypted = cipher.encrypt(clean)
                preferences.edit { putString(KEY_TOKEN, encrypted) }
                val before = notes.value
                // The same account again, after a year: what was read meanwhile is still to be sent.
                if (before.name == name) change { it.copy(signInEnded = false) } else change { Notes(name = name, told = marks()) }
                SignIn.IDLE
            } catch (_: SignInEndedException) {
                SignIn.REFUSED
            } catch (e: CredentialException) {
                HonmaniLog.w(TAG, "Could not keep the token", e)
                SignIn.NOT_SAVED
            } catch (e: IOException) {
                HonmaniLog.w(TAG, "Could not sign in", e)
                SignIn.NO_CONNECTION
            }
        }
        sendWhatIsNew()
    }

    /** Forgets the account and which series goes where; the list on AniList stays as it is. */
    @Synchronized
    fun signOut() {
        preferences.edit {
            remove(KEY_TOKEN)
            remove(KEY_ASKED)
        }
        _signIn.value = SignIn.IDLE
        _notes.value = Notes()
        file.delete()
    }

    suspend fun search(title: String): List<TrackerManga> = tracker.search(title)

    /** The reader chose the entry of a series: how far it was read goes there now. */
    fun choose(seriesId: String, manga: TrackerManga): Job {
        change {
            it.copy(
                links = it.links + (seriesId to Link(manga.id, manga.native ?: manga.title)),
                told = it.told - seriesId,
                notFound = it.notFound - seriesId,
                skipped = it.skipped - seriesId,
            )
        }
        return scope.launch(Dispatchers.IO) { sendWhatIsNew() }
    }

    fun skip(seriesId: String) = change { it.copy(links = it.links - seriesId, notFound = it.notFound - seriesId, skipped = it.skipped + seriesId) }

    /** Sends every series read further than was told; stops at the first failure, the rest stays to be sent. */
    suspend fun sendWhatIsNew() = mutex.withLock {
        val start = notes.value
        if (start.name == null || start.signInEnded) return@withLock
        val ahead = marks().filter { (id, mark) -> id !in start.skipped && id !in start.notFound && mark.isAheadOf(start.told[id] ?: MangaMark()) }
        if (ahead.isEmpty()) return@withLock
        val token = preferences.getString(KEY_TOKEN, null)?.let(cipher::decrypt)
        if (token == null) {
            change { it.copy(signInEnded = true) }
            return@withLock
        }
        try {
            for ((id, mark) in ahead) {
                val link = notes.value.links[id] ?: find(id) ?: continue
                // Signed out or skipped meanwhile.
                if (notes.value.name == null || id in notes.value.skipped) continue
                send(token, link, mark)
                change { if (it.name == null) it else it.copy(links = it.links + (id to (it.links[id] ?: link)), told = it.told + (id to mark)) }
            }
        } catch (e: SignInEndedException) {
            HonmaniLog.w(TAG, "The sign-in ended", e)
            change { if (it.name == null) it else it.copy(signInEnded = true) }
        } catch (e: IOException) {
            HonmaniLog.w(TAG, "Not sent yet", e)
        }
    }

    private suspend fun find(id: String): Link? {
        val series = library().value.series.firstOrNull { it.seriesId == id } ?: return null
        val titles = listOf(series.title) + series.altTitles
        for (title in titles.take(MAX_TITLES)) {
            val found = AniListTracker.matching(asking { tracker.search(title) }, titles) ?: continue
            return Link(found.id, found.native ?: found.title)
        }
        change { if (it.name == null) it else it.copy(notFound = it.notFound + id) }
        return null
    }

    private suspend fun send(token: String, link: Link, mark: MangaMark) {
        val entry = asking { tracker.entry(token, link.id) }
        val known = MangaMark(entry.chapters?.let(mark.chapter::coerceAtMost) ?: mark.chapter, entry.volumes?.let(mark.volume::coerceAtMost) ?: mark.volume)
        if (!known.isAheadOf(entry.mark)) return
        val furthest = known.furthest(entry.mark)
        val finished = (entry.chapters != null && furthest.chapter >= entry.chapters) || (entry.volumes != null && furthest.volume >= entry.volumes)
        val status = when {
            // One the reader called finished stays so, though a volume is new to the list.
            finished || entry.status == "COMPLETED" -> "COMPLETED"
            entry.status == "REPEATING" -> "REPEATING"
            else -> "CURRENT"
        }
        asking { tracker.save(token, link.id, furthest, status) }
    }

    private suspend fun <T> asking(request: suspend () -> T): T {
        val answer = try {
            request()
        } catch (e: ServerBusyException) {
            if (e.seconds > MangaCoverFinder.MAX_WAIT_S) throw e
            delay(e.seconds.coerceAtLeast(1) * 1000)
            request()
        }
        delay(MangaCoverFinder.PAUSE_MS)
        return answer
    }

    /** How far each manga of the shelf was read; a volume counts only where no chapter has a number. */
    private fun marks(): Map<String, MangaMark> {
        val shelf = library().value
        val volumes = HashMap<String, Int>()
        for (chapter in shelf.chapters) {
            if (chapter.status != MangaReadStatus.COMPLETED || chapter.chapterNumber != null) continue
            val number = chapter.volume?.toFloatOrNull()?.toInt() ?: continue
            volumes[chapter.seriesId] = maxOf(volumes[chapter.seriesId] ?: 0, number)
        }
        return shelf.series.associate { series ->
            val chapter = series.highestChapterRead?.toInt() ?: 0
            series.seriesId to MangaMark(chapter, if (chapter > 0) 0 else volumes[series.seriesId] ?: 0)
        }.filterValues { it != MangaMark() }
    }

    @Synchronized
    private fun change(transform: (Notes) -> Notes) {
        val before = _notes.value
        val next = transform(before)
        if (next == before) return
        _notes.value = next
        if (!writeTextAtomically(file, json.encodeToString(Notes.serializer(), next))) HonmaniLog.w(TAG, "Could not save what was sent")
    }

    private fun read(): Notes = try {
        if (file.isFile) json.decodeFromString(Notes.serializer(), file.readText()) else Notes()
    } catch (e: Exception) {
        HonmaniLog.w(TAG, "Could not read what was sent", e)
        Notes()
    }

    companion object {
        private const val TAG = "Honmani.manga.tracking"
        private const val KEY_TOKEN = "anilist_token"
        private const val KEY_ASKED = "anilist_sign_in_opened"
        private const val PAUSE_MS = 3_000L
        private const val ANSWER_MS = 30L * 60 * 1000
        private const val MAX_TITLES = 3
        private val json = Json { ignoreUnknownKeys = true }

        /** Where AniList sends the reader back to the phone's app; registered there and in the app's manifest. */
        const val RETURN_ADDRESS = "honmani://anilist"

        /**
         * The app's numbers at AniList, public ones: the phone's app gets its answer at [RETURN_ADDRESS], the
         * computer's shows the token on a page to copy. Empty: not registered yet, and everything about it stays hidden.
         */
        private const val PHONE_APP = "62177"
        private const val COMPUTER_APP = "62178"

        /** The page where the reader signs in and allows Honmani; null while the app is not registered. */
        fun signInPage(isDesktop: Boolean): String? = (if (isDesktop) COMPUTER_APP else PHONE_APP).takeIf { it.isNotEmpty() }
            ?.let { "https://anilist.co/api/v2/oauth/authorize?client_id=$it&response_type=token" }

        /** The token in the address AniList sends the reader back to; it is behind the #, which no server sees. */
        internal fun tokenIn(address: String): String? = address.substringAfter('#', "").split('&')
            .firstOrNull { it.startsWith("access_token=") }
            ?.substringAfter('=')?.let { runCatching { URLDecoder.decode(it, "UTF-8") }.getOrNull() }?.takeIf { it.isNotBlank() }
    }
}
