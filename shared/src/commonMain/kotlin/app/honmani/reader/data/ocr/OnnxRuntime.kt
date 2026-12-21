package app.honmani.reader.data.ocr

import java.io.File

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

    fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue>
}

/** Opens CPU-backed ONNX Runtime sessions on Android and JVM desktop. */
expect object OnnxRuntime {
    fun openSession(modelFile: File, intraOpThreads: Int = 2): OnnxSession
}
