package app.honmani.reader.data.ocr

import app.honmani.reader.data.dictionary.DictionaryDownloader
import app.honmani.reader.data.replaceFileAtomically
import app.honmani.reader.diagnostics.NetworkPurpose
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Combined download progress across all NDLOCR-Lite v2 models. */
data class OcrDownloadProgress(
    val modelIndex: Int,
    val modelCount: Int,
    val currentModelId: String,
    val bytesDone: Long,
    val bytesTotal: Long,
) {
    val fraction: Float
        get() = if (bytesTotal > 0L) (bytesDone.toFloat() / bytesTotal.toFloat()).coerceIn(0f, 1f) else 0f
}

/**
 * Manages the on-device NDLOCR-Lite v2 ONNX models under `<baseDir>/ocr-models/ndlocr-lite-v2/`.
 * Downloads are resumable via [DictionaryDownloader] `.part` files and verified against exact
 * byte length and SHA-256 before being moved atomically into place.
 */
class OcrModelStore(
    baseDir: File,
    private val downloader: DictionaryDownloader = DictionaryDownloader(),
    private val models: List<OcrModelSpec> = OcrModelCatalog.models,
) {
    val modelsDir: File = File(File(baseDir, "ocr-models"), "ndlocr-lite-v2")

    private val _isInstalled = MutableStateFlow(checkInstalledInternal())
    val isInstalled: StateFlow<Boolean> = _isInstalled.asStateFlow()

    fun modelFile(spec: OcrModelSpec): File = File(modelsDir, spec.fileName)

    /** Checks whether every pinned model is present on disk with its expected byte size. */
    fun checkInstalled(): Boolean {
        val installed = checkInstalledInternal()
        _isInstalled.value = installed
        return installed
    }

    /** Total bytes currently occupied by installed model files on disk. */
    fun installedBytes(): Long = models.sumOf { spec ->
        val file = modelFile(spec)
        if (file.isFile) file.length() else 0L
    }

    private val downloading = Mutex()

    /**
     * Downloads any missing or invalid NDLOCR-Lite models, verifying exact size and SHA-256
     * before atomic promotion. Resumes interrupted transfers via `.part` files.
     */
    suspend fun downloadAll(
        onProgress: suspend (OcrDownloadProgress) -> Unit = {},
    ) = withContext(Dispatchers.IO) {
        // Settings and a waiting conversion may both ask: the second finds the files in place.
        downloading.withLock {
            modelsDir.mkdirs()
            DictionaryDownloader.sweepStalePartials(modelsDir)

            val totalBytes = models.sumOf { it.sizeBytes }
            var completedBytes = 0L

            try {
                models.forEachIndexed { index, spec ->
                    ensureActive()
                    val destination = modelFile(spec)
                    if (isVerifiedFile(destination, spec)) {
                        completedBytes += spec.sizeBytes
                        onProgress(
                            OcrDownloadProgress(
                                modelIndex = index,
                                modelCount = models.size,
                                currentModelId = spec.id,
                                bytesDone = completedBytes.coerceAtMost(totalBytes),
                                bytesTotal = totalBytes,
                            ),
                        )
                        return@forEachIndexed
                    }
                    if (destination.exists()) {
                        destination.delete()
                    }

                    val partial = DictionaryDownloader.partialFile(modelsDir, spec.url)
                    val staged = File(modelsDir, "${spec.fileName}.staging")
                    staged.delete()

                    val baseDone = completedBytes
                    try {
                        downloader.download(
                            url = spec.url,
                            destination = staged,
                            purpose = NetworkPurpose.OCR_MODELS,
                            partial = partial,
                            onProgress = { bytesDone, _ ->
                                val overallDone = (baseDone + bytesDone.coerceAtMost(spec.sizeBytes))
                                    .coerceAtMost(totalBytes)
                                onProgress(
                                    OcrDownloadProgress(
                                        modelIndex = index,
                                        modelCount = models.size,
                                        currentModelId = spec.id,
                                        bytesDone = overallDone,
                                        bytesTotal = totalBytes,
                                    ),
                                )
                            },
                        )
                        ensureActive()
                        verifyOrThrow(staged, spec)
                        moveAtomically(staged, destination)
                    } catch (e: Throwable) {
                        if (staged.exists()) {
                            staged.delete()
                        }
                        if (e is OcrModelVerificationException) {
                            DictionaryDownloader.discardPartial(partial)
                        }
                        throw e
                    }

                    completedBytes += spec.sizeBytes
                    onProgress(
                        OcrDownloadProgress(
                            modelIndex = index,
                            modelCount = models.size,
                            currentModelId = spec.id,
                            bytesDone = completedBytes.coerceAtMost(totalBytes),
                            bytesTotal = totalBytes,
                        ),
                    )
                }
                deleteOutdatedModels(modelsDir, models.map { it.fileName })
            } finally {
                _isInstalled.value = checkInstalledInternal()
            }
        }
    }

    /** Deletes all downloaded model files, staging files, and partial downloads. Not while a download runs. */
    fun deleteAll() {
        if (!downloading.tryLock()) return
        try {
            modelsDir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    file.delete()
                }
            }
            _isInstalled.value = false
        } finally {
            downloading.unlock()
        }
    }

    private fun checkInstalledInternal(): Boolean =
        models.isNotEmpty() && models.all { spec ->
            val file = modelFile(spec)
            file.isFile && file.length() == spec.sizeBytes
        }

    private fun isVerifiedFile(file: File, spec: OcrModelSpec): Boolean =
        file.isFile &&
            file.length() == spec.sizeBytes &&
            computeSha256(file).equals(spec.sha256, ignoreCase = true)

    private fun verifyOrThrow(file: File, spec: OcrModelSpec) {
        val actualSize = file.length()
        if (actualSize != spec.sizeBytes) {
            throw OcrModelVerificationException(
                "Size mismatch for ${spec.fileName}: expected ${spec.sizeBytes} bytes, got $actualSize",
            )
        }
        val actualHash = computeSha256(file)
        if (!actualHash.equals(spec.sha256, ignoreCase = true)) {
            throw OcrModelVerificationException(
                "SHA-256 mismatch for ${spec.fileName}: expected ${spec.sha256}, got $actualHash",
            )
        }
    }

    private fun moveAtomically(staged: File, destination: File) {
        if (replaceFileAtomically(staged, destination)) return
        staged.delete()
        throw IOException("Could not move verified model into place: ${destination.name}")
    }
}

/** Thrown when a downloaded OCR model fails size or SHA-256 verification. */
class OcrModelVerificationException(message: String) : IOException(message)

/** Deletes the models an earlier version of the app used from [dir], once the [current] ones are in place. */
internal fun deleteOutdatedModels(dir: File, current: List<String>) {
    dir.listFiles { file -> file.isFile && file.name.endsWith(".onnx") && file.name !in current }?.forEach { it.delete() }
}
