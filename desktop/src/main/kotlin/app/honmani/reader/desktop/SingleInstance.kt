package app.honmani.reader.desktop

import app.honmani.reader.platform.HonmaniLog
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.ClosedWatchServiceException
import java.nio.file.StandardWatchEventKinds
import kotlin.concurrent.thread

/**
 * Lets only one Honmani run on a data folder: two would write over each other's settings and progress. A second start
 * asks the one running to show its window. [dir] holds nothing but the lock and that request.
 */
class SingleInstance(private val dir: File) : AutoCloseable {
    enum class Start {
        /** This one runs. */
        FIRST,

        /** Another one runs and has shown its window. */
        SHOWN_ELSEWHERE,

        /** Another one holds the data and does not answer, as while it ends. */
        BUSY,
    }

    private var file: RandomAccessFile? = null
    private var lock: FileLock? = null
    private val request = File(dir, "show")

    /** Waits up to [waitMs] for a running Honmani to answer, or to end. */
    fun start(waitMs: Long = ANSWER_TIMEOUT_MS): Start {
        try {
            dir.mkdirs()
            if (acquire()) {
                request.delete()
                return Start.FIRST
            }
            request.writeText("")
            val end = System.nanoTime() + waitMs * 1_000_000
            while (System.nanoTime() < end) {
                if (acquire()) {
                    request.delete()
                    return Start.FIRST
                }
                if (!request.exists()) return Start.SHOWN_ELSEWHERE
                Thread.sleep(POLL_MS)
            }
            request.delete()
            return Start.BUSY
        } catch (e: IOException) {
            // A folder that knows no locks: better two at once than none.
            HonmaniLog.w(TAG, "No lock on the data folder", e)
            return Start.FIRST
        }
    }

    private fun acquire(): Boolean {
        val opened = RandomAccessFile(File(dir, "lock"), "rw")
        val held = try {
            opened.channel.tryLock()
        } catch (_: OverlappingFileLockException) {
            null
        } catch (e: IOException) {
            opened.close()
            throw e
        }
        if (held == null) {
            opened.close()
            return false
        }
        file = opened
        lock = held
        return true
    }

    /** Calls [show] (on a thread of its own) whenever Honmani is started again; false from it leaves the request open. */
    fun onStartedAgain(show: () -> Boolean) {
        val watch = try {
            dir.toPath().fileSystem.newWatchService().also {
                dir.toPath().register(it, StandardWatchEventKinds.ENTRY_CREATE, StandardWatchEventKinds.ENTRY_MODIFY)
            }
        } catch (e: IOException) {
            HonmaniLog.w(TAG, "Can't notice a second start", e)
            return
        }
        thread(isDaemon = true, name = "second-start") {
            try {
                while (true) {
                    val key = watch.take()
                    key.pollEvents()
                    if (request.exists() && show()) request.delete()
                    if (!key.reset()) break
                }
            } catch (_: InterruptedException) {
            } catch (_: ClosedWatchServiceException) {
            }
        }
    }

    override fun close() {
        runCatching { lock?.release() }
        runCatching { file?.close() }
        lock = null
        file = null
    }

    private companion object {
        const val TAG = "Honmani.instance"

        /** Longer than the last writes of one that is just ending may take. */
        const val ANSWER_TIMEOUT_MS = 10_000L
        const val POLL_MS = 50L
    }
}
