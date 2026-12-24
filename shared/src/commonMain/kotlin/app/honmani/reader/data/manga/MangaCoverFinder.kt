package app.honmani.reader.data.manga

import app.honmani.reader.platform.HonmaniLog
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Looks online, if the reader switched it on, for the covers of the manga on this device that have none of their own.
 * One title after the other, slowly, as the server asks; each manga once, and again after [ASK_AGAIN_MS] if none was found.
 */
class MangaCoverFinder(
    private val scope: CoroutineScope,
    private val enabled: () -> Boolean,
    private val store: MangaLibraryStore,
    private val source: MangaCoverSource,
    /** Saves a cover for a series and returns its path; null if it is no picture. */
    private val write: (seriesId: String, bytes: ByteArray) -> String?,
    /** Deletes the online covers. */
    private val deleteAll: () -> Unit,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()

    /** Looks for what is missing, after what is running. */
    fun wake(): Job = scope.launch(Dispatchers.IO) { mutex.withLock { work() } }

    /** Switched off: the covers go, and nothing is remembered. */
    fun clear(): Job = scope.launch(Dispatchers.IO) {
        mutex.withLock {
            if (enabled()) return@withLock
            store.forgetOnlineCovers()
            deleteAll()
        }
    }

    private suspend fun work() {
        try {
            for (id in store.withoutCover(now() - ASK_AGAIN_MS)) {
                if (!enabled()) return
                val series = store.seriesById(id) ?: continue
                var path: String? = null
                for (title in (listOf(series.title) + series.altTitles).take(MAX_TITLES)) {
                    val url = asking { source.find(title) } ?: continue
                    if (!enabled()) return
                    path = write(id, asking { source.download(url) })
                    break
                }
                if (!enabled()) return
                store.setOnlineCover(id, path, now())
            }
        } catch (e: IOException) {
            // No connection or a server in trouble: the next scan or start tries again.
            HonmaniLog.w("Honmani.manga.covers", "Stopped looking for covers", e)
        }
    }

    private suspend fun <T> asking(request: suspend () -> T): T {
        val answer = try {
            request()
        } catch (e: CoverServerBusyException) {
            if (e.seconds > MAX_WAIT_S) throw e
            delay(e.seconds.coerceAtLeast(1) * 1000)
            if (!enabled()) throw e
            request()
        }
        delay(PAUSE_MS)
        return answer
    }

    companion object {
        /** AniList allows 30 requests a minute. */
        const val PAUSE_MS = 2_100L
        const val MAX_WAIT_S = 120L
        const val MAX_TITLES = 3
        const val ASK_AGAIN_MS = 30L * 24 * 60 * 60 * 1000
    }
}
