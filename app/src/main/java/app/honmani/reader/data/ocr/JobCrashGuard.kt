package app.honmani.reader.data.ocr

import android.content.Context
import java.io.File

/**
 * Stops a background job that ends the app again and again: a crash in native code can't be caught, and WorkManager
 * starts the job again with each start of the app. [file] exists only while a job runs, so finding one means that the
 * app ended in the middle of it.
 */
class JobCrashGuard(private val file: File) {
    private var starts = 0
    private var furthest = 0

    /** False once [job] ended the app [MAX_STARTS] times without getting any further; asking again starts anew. */
    fun mayStart(job: String): Boolean {
        val before = runCatching { file.readLines() }.getOrNull()?.takeIf { it.size == 3 && it[2] == key(job) }
        starts = (before?.get(0)?.toIntOrNull() ?: 0) + 1
        furthest = before?.get(1)?.toIntOrNull() ?: 0
        if (starts > MAX_STARTS) {
            ended()
            return false
        }
        save(job)
        return true
    }

    /** [pages] of [job] are done; those done before a crash don't count as getting further. */
    fun progressed(job: String, pages: Int) {
        if (pages <= furthest) return
        furthest = pages
        starts = 1
        save(job)
    }

    /** The job ended by itself or was cancelled, not with the app. */
    fun ended() {
        file.delete()
    }

    private fun save(job: String) {
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText("$starts\n$furthest\n${key(job)}")
        }
    }

    private fun key(job: String) = job.replace('\n', ' ')

    companion object {
        const val MAX_STARTS = 3

        fun of(context: Context, name: String) = JobCrashGuard(File(context.noBackupFilesDir, "running-jobs/$name"))
    }
}
