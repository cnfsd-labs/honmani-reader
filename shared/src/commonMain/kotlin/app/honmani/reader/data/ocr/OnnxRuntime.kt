package app.honmani.reader.data.ocr

import java.io.File
import java.io.IOException

/** A typed dense tensor passed into or returned from an [OnnxSession]. */
sealed class OnnxTensorValue {
    abstract val shape: LongArray

    class FloatTensor(val data: FloatArray, override val shape: LongArray) : OnnxTensorValue()
    class LongTensor(val data: LongArray, override val shape: LongArray) : OnnxTensorValue()
    class IntTensor(val data: IntArray, override val shape: LongArray) : OnnxTensorValue()
}

/** A loaded ONNX Runtime inference session bound to a single local model file. */
interface OnnxSession : AutoCloseable {
    val inputNames: List<String>
    val outputNames: List<String>

    /** The size the model wants for the input [name], -1 where any goes; null if it doesn't say. */
    fun inputShape(name: String): LongArray? = null

    fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue>
}

/** The recognition engine failed. Its own message (codes, tensor sizes) is the [cause]: for the log, not for readers. */
class TextRecognitionException(cause: Throwable) : IOException("The text recognition failed on this page.", cause)

/** Opens CPU-backed ONNX Runtime sessions on Android and JVM desktop. */
expect object OnnxRuntime {
    fun openSession(modelFile: File, intraOpThreads: Int = 2): OnnxSession
}
