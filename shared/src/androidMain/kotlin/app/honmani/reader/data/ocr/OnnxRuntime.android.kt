package app.honmani.reader.data.ocr

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtException
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.LongBuffer

actual object OnnxRuntime {
    actual fun openSession(modelFile: File, intraOpThreads: Int): OnnxSession {
        // Official ONNX Runtime builds report to Microsoft where the system allows it.
        val env = OrtEnvironment.getEnvironment().apply { setTelemetry(false) }
        val options = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(intraOpThreads.coerceAtLeast(1))
            setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
        }
        val session = try {
            env.createSession(modelFile.absolutePath, options)
        } finally {
            options.close()
        }
        return AndroidOnnxSession(env, session)
    }
}

private class AndroidOnnxSession(
    private val env: OrtEnvironment,
    private val session: OrtSession,
) : OnnxSession {
    override val inputNames: List<String> = session.inputNames.toList()
    override val outputNames: List<String> = session.outputNames.toList()

    override fun inputShape(name: String): LongArray? = (session.inputInfo[name]?.info as? TensorInfo)?.shape

    override fun run(inputs: Map<String, OnnxTensorValue>): Map<String, OnnxTensorValue> {
        val created = ArrayList<OnnxTensor>(inputs.size)
        val feed = LinkedHashMap<String, OnnxTensor>(inputs.size)
        try {
            for ((name, value) in inputs) {
                val tensor = when (value) {
                    is OnnxTensorValue.FloatTensor ->
                        OnnxTensor.createTensor(env, direct(value.data), value.shape)
                    is OnnxTensorValue.LongTensor ->
                        OnnxTensor.createTensor(env, LongBuffer.wrap(value.data), value.shape)
                    is OnnxTensorValue.IntTensor ->
                        OnnxTensor.createTensor(env, IntBuffer.wrap(value.data), value.shape)
                }
                created.add(tensor)
                feed[name] = tensor
            }
            session.run(feed).use { result ->
                val outputs = LinkedHashMap<String, OnnxTensorValue>(result.size())
                for ((name, raw) in result) {
                    val tensor = raw as? OnnxTensor ?: continue
                    val info = tensor.info as? TensorInfo ?: continue
                    val shape = info.shape.copyOf()
                    val converted = when (info.type) {
                        OnnxJavaType.FLOAT -> {
                            val buf = tensor.floatBuffer
                            val data = FloatArray(buf.remaining())
                            buf.get(data)
                            OnnxTensorValue.FloatTensor(data, shape)
                        }
                        OnnxJavaType.INT64 -> {
                            val buf = tensor.longBuffer
                            val data = LongArray(buf.remaining())
                            buf.get(data)
                            OnnxTensorValue.LongTensor(data, shape)
                        }
                        OnnxJavaType.INT32 -> {
                            val buf = tensor.intBuffer
                            val data = IntArray(buf.remaining())
                            buf.get(data)
                            OnnxTensorValue.IntTensor(data, shape)
                        }
                        else -> null
                    }
                    if (converted != null) {
                        outputs[name] = converted
                    }
                }
                return outputs
            }
        } catch (e: OrtException) {
            throw TextRecognitionException(e)
        } finally {
            for (tensor in created) {
                runCatching { tensor.close() }
            }
        }
    }

    override fun close() {
        session.close()
    }

    /** ONNX Runtime copies any other buffer number by number, a second for a page on a phone; this one it uses as it is. */
    private fun direct(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data)
            rewind()
        }
}
