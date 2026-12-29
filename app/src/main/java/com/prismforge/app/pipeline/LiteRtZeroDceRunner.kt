package com.prismforge.app.pipeline

import android.content.Context
import android.graphics.Bitmap
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import org.tensorflow.lite.Interpreter
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Cached LiteRT runner for `filesDir/models/zero_dce.tflite`.
 *
 * LiteRT 2.4.1 removed the legacy Java `org.tensorflow.lite.gpu.GpuDelegate` class in favor
 * of [CompiledModel] with [Accelerator.GPU]. When hardware acceleration is enabled we try
 * [CompiledModel] GPU first, falling back cleanly to multi-threaded CPU [Interpreter].
 * Always close from `ViewModel.onCleared()` to release native memory.
 */
class LiteRtZeroDceRunner(
    private val context: Context,
    private val useHardwareAccelerationProvider: () -> Boolean = { true }
) : Closeable {

    private var cachedPath: String? = null
    private var cachedLastModified: Long = 0L
    private var cachedUseGpu: Boolean = false
    private var interpreter: Interpreter? = null
    private var compiledModel: CompiledModel? = null
    private var cachedInShape: IntArray? = null
    private var cachedOutShape: IntArray? = null
    @Volatile
    var lastError: String? = null
        private set

    fun hasInstalledWeights(): Boolean =
        LocalModelRegistry.resolvePrivateModelFile(context, MODEL_FILE) != null

    /**
     * Runs `zero_dce.tflite` on a resized preview frame and returns an estimated positive
     * Zero-DCE curve alpha in `[0f, 0.65f]`, or `null` if weights are unavailable or fail.
     */
    @Synchronized
    fun estimateCurveAlpha(source: Bitmap): Float? {
        if (source.isRecycled) return null
        lastError = null
        val modelFile = LocalModelRegistry.resolvePrivateModelFile(context, MODEL_FILE) ?: return null
        val useGpu = useHardwareAccelerationProvider()
        if (!ensureLoaded(modelFile, useGpu)) return null

        return try {
            val inShape = cachedInShape ?: return null // Expected NHWC: [1, H, W, 3]
            val outShape = cachedOutShape ?: return null
            if (inShape.size != 4 || inShape[3] != 3) return null

            val inH = inShape[1].coerceAtLeast(1)
            val inW = inShape[2].coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(source, inW, inH, true)

            val pixels = IntArray(inW * inH)
            resized.getPixels(pixels, 0, inW, 0, 0, inW, inH)
            if (resized !== source) resized.recycle()

            val inputFloats = FloatArray(inW * inH * 3)
            var inLumaSum = 0.0
            var offset = 0
            for (p in pixels) {
                val r = ((p ushr 16) and 0xFF) / 255f
                val g = ((p ushr 8) and 0xFF) / 255f
                val b = (p and 0xFF) / 255f
                inputFloats[offset++] = r
                inputFloats[offset++] = g
                inputFloats[offset++] = b
                inLumaSum += (0.299 * r + 0.587 * g + 0.114 * b)
            }

            val outCount = outShape.fold(1) { acc, dim -> acc * dim.coerceAtLeast(1) }
            val outFloats = runInference(inputFloats, outCount) ?: return null

            val channels = outShape.lastOrNull() ?: 3
            if (channels == 3) {
                val planePixels = outCount / 3
                var outLumaSum = 0.0
                for (i in 0 until planePixels) {
                    val base = i * 3
                    val r = outFloats[base].coerceIn(0f, 1f)
                    val g = outFloats[base + 1].coerceIn(0f, 1f)
                    val b = outFloats[base + 2].coerceIn(0f, 1f)
                    outLumaSum += (0.299 * r + 0.587 * g + 0.114 * b)
                }
                val meanIn = (inLumaSum / pixels.size).toFloat().coerceIn(0.01f, 0.99f)
                val meanOut = (outLumaSum / planePixels).toFloat().coerceIn(0f, 1f)
                val lift = (meanOut - meanIn).coerceAtLeast(0f)
                (lift / (meanIn * (1f - meanIn)).coerceAtLeast(0.05f)).coerceIn(0f, 0.65f)
            } else {
                var sumAlpha = 0.0
                for (i in 0 until outCount) {
                    sumAlpha += abs(outFloats[i].toDouble())
                }
                (sumAlpha / outCount).toFloat().coerceIn(0f, 0.65f)
            }
        } catch (t: Throwable) {
            lastError = "Zero-DCE LiteRT inference failed: ${t.javaClass.simpleName}: ${t.message}"
            null
        }
    }

    private fun runInference(inputFloats: FloatArray, outCount: Int): FloatArray? {
        val cm = compiledModel
        if (cm != null) {
            return try {
                val inBuffers = cm.createInputBuffers(0)
                val outBuffers = cm.createOutputBuffers(0)
                try {
                    inBuffers.first().writeFloat(inputFloats)
                    cm.run(inBuffers, outBuffers, 0)
                    outBuffers.first().readFloat()
                } finally {
                    inBuffers.forEach { try { it.close() } catch (_: Throwable) {} }
                    outBuffers.forEach { try { it.close() } catch (_: Throwable) {} }
                }
            } catch (_: Throwable) {
                // Fall back to Interpreter if CompiledModel GPU run throws.
                runViaInterpreter(inputFloats, outCount)
            }
        }
        return runViaInterpreter(inputFloats, outCount)
    }

    private fun runViaInterpreter(inputFloats: FloatArray, outCount: Int): FloatArray? {
        val interp = interpreter ?: return null
        val inputBuffer = ByteBuffer.allocateDirect(4 * inputFloats.size).order(ByteOrder.nativeOrder())
        inputBuffer.asFloatBuffer().put(inputFloats)
        inputBuffer.rewind()

        val outBuffer = ByteBuffer.allocateDirect(4 * outCount).order(ByteOrder.nativeOrder())
        interp.run(inputBuffer, outBuffer)
        outBuffer.rewind()
        val result = FloatArray(outCount)
        outBuffer.asFloatBuffer().get(result)
        return result
    }

    @Synchronized
    fun invalidate() {
        close()
    }

    @Synchronized
    private fun ensureLoaded(modelFile: File, useGpu: Boolean): Boolean {
        if (
            (interpreter != null || compiledModel != null) &&
            cachedPath == modelFile.absolutePath &&
            cachedLastModified == modelFile.lastModified() &&
            cachedUseGpu == useGpu
        ) {
            return true
        }

        close()

        // Load CPU Interpreter first to inspect exact input/output tensor shapes reliably.
        val cpuInterp = try {
            val options = Interpreter.Options().apply {
                setNumThreads(4)
            }
            Interpreter(modelFile, options)
        } catch (t: Throwable) {
            lastError = "LiteRT load failed (${modelFile.name}): ${t.javaClass.simpleName}: ${t.message}"
            return false
        }

        cachedInShape = runCatching { cpuInterp.getInputTensor(0).shape() }.getOrNull()
        cachedOutShape = runCatching { cpuInterp.getOutputTensor(0).shape() }.getOrNull()
        interpreter = cpuInterp
        cachedPath = modelFile.absolutePath
        cachedLastModified = modelFile.lastModified()
        cachedUseGpu = useGpu
        lastError = null

        if (useGpu) {
            try {
                compiledModel = CompiledModel.create(
                    modelFile.absolutePath,
                    CompiledModel.Options(Accelerator.GPU)
                )
            } catch (_: Throwable) {
                compiledModel = null
            }
        }
        return true
    }

    @Synchronized
    override fun close() {
        try { compiledModel?.close() } catch (_: Throwable) {}
        compiledModel = null
        try { interpreter?.close() } catch (_: Throwable) {}
        interpreter = null
        cachedInShape = null
        cachedOutShape = null
        cachedPath = null
        cachedLastModified = 0L
    }

    companion object {
        const val MODEL_FILE = "zero_dce.tflite"
    }
}
