package app.honmani.reader.data.ocr

import java.io.File

/**
 * Deletes what cancelled or failed PDF conversions left behind: copies of picked PDFs in [pendingDir] after a day (one
 * picked again is copied anew) and half-finished work in [jobsDir] after 30 days, until when picking the PDF again goes
 * on where it stopped. [inUse] names the files and folders of conversions still to come.
 */
fun sweepAbandonedConversions(
    pendingDir: File,
    jobsDir: File,
    now: Long = System.currentTimeMillis(),
    inUse: (File) -> Boolean = { false },
) {
    fun File.untouchedFor(ms: Long) = now - maxOf(lastModified(), listFiles()?.maxOfOrNull { it.lastModified() } ?: 0L) > ms
    pendingDir.listFiles()?.filter { it.isFile && it.untouchedFor(DAY_MS) && !inUse(it) }?.forEach { it.delete() }
    jobsDir.listFiles()?.filter { it.isDirectory && it.untouchedFor(30 * DAY_MS) && !inUse(it) }?.forEach { it.deleteRecursively() }
}

private const val DAY_MS = 24L * 60 * 60 * 1000
