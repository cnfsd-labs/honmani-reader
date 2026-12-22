package app.honmani.reader.data.manga

import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.dictionary.DownloadException
import app.honmani.reader.data.ocr.deleteOutdatedModels
import app.honmani.reader.data.replaceFileAtomically
import app.honmani.reader.diagnostics.NetworkPurpose
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Aggregate progress reported while downloading manga OCR model weights. */
data class MangaOcrDownloadProgress(
    val spec: MangaOcrModelSpec,
    val fileIndex: Int,
    val fileCount: Int,
    val fileBytesDone: Long,
    val fileBytesTotal: Long,
    val totalBytesDone: Long,
    val totalBytes: Long,
)

/**
 * Manages on-device manga OCR ONNX model files under `<noBackupDir>/ocr-models/manga-ocr/`.
 * Downloads are resumable via [DictionaryDownloader] `.part` files and verified against exact
 * byte size and SHA-256 before atomic installation.
 */
class MangaOcrModelStore(
    noBackupDir: File,
    private val downloader: DictionaryDownloader = DictionaryDownloader(),
    private val specs: List<MangaOcrModelSpec> = MangaOcrModelCatalog.ALL,
) {
    val modelsDir: File = File(File(noBackupDir, "ocr-models"), "manga-ocr")

    private val _isInstalled = MutableStateFlow(false)

    /** Reactive state reflecting whether all required model files are present with expected sizes. */
    val isInstalled: StateFlow<Boolean> = _isInstalled.asStateFlow()

    init {
        _isInstalled.value = checkInstalledInternal()
    }

    /** Returns the local path for [spec]. */
    fun modelFile(spec: MangaOcrModelSpec): File = File(modelsDir, spec.fileName)

    /** Re-checks disk presence and exact byte lengths of all models, updating [isInstalled]. */
    fun checkInstalled(): Boolean {
        val installed = checkInstalledInternal()
        _isInstalled.value = installed
        return installed
    }

    /** Full integrity check including SHA-256 verification of every installed model file. */
    fun verifyIntegrity(): Boolean {
        val valid = specs.all { spec ->
            val file = modelFile(spec)
            file.isFile && file.length() == spec.sizeBytes && sha256Of(file).equals(spec.sha256, ignoreCase = true)
        }
        _isInstalled.value = valid
        return valid
    }

    /** Total bytes currently occupied on disk by installed model files. */
    fun installedBytes(): Long = specs.sumOf { spec ->
        val file = modelFile(spec)
        if (file.isFile) file.length() else 0L
    }

    private val downloading = Mutex()

    /**
     * Downloads any missing or corrupt model files, resuming interrupted `.part` transfers when
     * supported by the server. Verifies exact size and SHA-256 before moving each model into place.
     */
    suspend fun downloadAll(
        onProgress: suspend (MangaOcrDownloadProgress) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        // Settings and a waiting conversion may both ask: the second finds the files in place.
        downloading.withLock {
            modelsDir.mkdirs()
            DictionaryDownloader.sweepStalePartials(modelsDir)
            val totalBytes = specs.sumOf { it.sizeBytes }
            var completedBytes = 0L

            try {
                for ((index, spec) in specs.withIndex()) {
                    ensureActive()
                    val target = modelFile(spec)
                    if (target.isFile && target.length() == spec.sizeBytes &&
                        sha256Of(target).equals(spec.sha256, ignoreCase = true)
                    ) {
                        completedBytes += spec.sizeBytes
                        onProgress(
                            MangaOcrDownloadProgress(
                                spec = spec,
                                fileIndex = index,
                                fileCount = specs.size,
                                fileBytesDone = spec.sizeBytes,
                                fileBytesTotal = spec.sizeBytes,
                                totalBytesDone = completedBytes,
                                totalBytes = totalBytes,
                            ),
                        )
                        continue
                    }

                    val partial = DictionaryDownloader.partialFile(modelsDir, spec.url)
                    val staging = File(modelsDir, "${spec.fileName}.staging")
                    if (staging.exists()) staging.delete()

                    try {
                        val baseDone = completedBytes
                        downloader.download(
                            url = spec.url,
                            destination = staging,
                            purpose = NetworkPurpose.MANGA_OCR_MODELS,
                            partial = partial,
                            onProgress = { done, total ->
                                val effectiveTotal = if (total > 0) total else spec.sizeBytes
                                onProgress(
                                    MangaOcrDownloadProgress(
                                        spec = spec,
                                        fileIndex = index,
                                        fileCount = specs.size,
                                        fileBytesDone = done,
                                        fileBytesTotal = effectiveTotal,
                                        totalBytesDone = (baseDone + done).coerceAtMost(totalBytes),
                                        totalBytes = totalBytes,
                                    ),
                                )
                            },
                        )

                        val actualSize = staging.length()
                        if (actualSize != spec.sizeBytes) {
                            DictionaryDownloader.discardPartial(partial)
                            throw DownloadException(
                                "Downloaded ${spec.fileName} has unexpected size ($actualSize vs ${spec.sizeBytes} bytes)",
                            )
                        }
                        val actualHash = sha256Of(staging)
                        if (!actualHash.equals(spec.sha256, ignoreCase = true)) {
                            DictionaryDownloader.discardPartial(partial)
                            throw DownloadException("Checksum mismatch for ${spec.fileName}")
                        }

                        moveIntoPlace(staging, target)
                        completedBytes += spec.sizeBytes
                        onProgress(
                            MangaOcrDownloadProgress(
                                spec = spec,
                                fileIndex = index,
                                fileCount = specs.size,
                                fileBytesDone = spec.sizeBytes,
                                fileBytesTotal = spec.sizeBytes,
                                totalBytesDone = completedBytes,
                                totalBytes = totalBytes,
                            ),
                        )
                    } finally {
                        if (staging.exists()) staging.delete()
                    }
                }
                deleteOutdatedModels(modelsDir, specs.map { it.fileName })
            } finally {
                _isInstalled.value = checkInstalledInternal()
            }
        }
    }

    /** Deletes all downloaded manga OCR models, staging files, and partial transfers. */
    fun deleteAll() {
        modelsDir.listFiles()?.forEach { file ->
            file.deleteRecursively()
        }
        _isInstalled.value = false
    }

    private fun checkInstalledInternal(): Boolean = specs.all { spec ->
        val file = modelFile(spec)
        file.isFile && file.length() == spec.sizeBytes
    }

    private fun moveIntoPlace(staging: File, target: File) {
        if (!replaceFileAtomically(staging, target)) {
            staging.copyTo(target, overwrite = true)
            staging.delete()
        }
    }

    companion object {
        /** Computes lowercase hex SHA-256 of [file] using streaming 64 KB chunks. */
        fun sha256Of(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            FileInputStream(file).use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
