package com.prismforge.app.pipeline

import android.content.Context
import android.graphics.Bitmap
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.gpu.GpuDelegate
import java.io.Closeable
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/**
 * Cached LiteRT `Interpreter` runner for `filesDir/models/zero_dce.tflite`.
 *
 * Uses optional GPU delegate when hardware acceleration is enabled, falling back cleanly
 * to CPU threads. Always close from `ViewModel.onCleared()` to release native memory.
 */
class LiteRtZeroDceRunner(
    private val context: Context,
    private val useHardwareAccelerationProvider: () -> Boolean = { true }
) : Closeable {

    private var cachedPath: String? = null
    private var cachedLastModified: Long = 0L
    private var cachedUseGpu: Boolean = false
    private var interpreter: Interpreter? = null
    private var gpuDelegate: GpuDelegate? = null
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
        lastError = null
        val modelFile = LocalModelRegistry.resolvePrivateModelFile(context, MODEL_FILE) ?: return null
        val useGpu = useHardwareAccelerationProvider()
        val interp = getOrCreateInterpreter(modelFile, useGpu) ?: return null

        return try {
            val inTensor = interp.getInputTensor(0)
            val inShape = inTensor.shape() // Expected NHWC: [1, H, W, 3]
            if (inShape.size != 4 || inShape[3] != 3) return null

            val inH = inShape[1].coerceAtLeast(1)
            val inW = inShape[2].coerceAtLeast(1)
            val resized = Bitmap.createScaledBitmap(source, inW, inH, true)

            val inputBuffer = ByteBuffer.allocateDirect(4 * inW * inH * 3).order(ByteOrder.nativeOrder())
            val pixels = IntArray(inW * inH)
            resized.getPixels(pixels, 0, inW, 0, 0, inW, inH)
            if (resized !== source) resized.recycle()

            var inLumaSum = 0.0
            for (p in pixels) {
                val r = ((p ushr 16) and 0xFF) / 255f
                val g = ((p ushr 8) and 0xFF) / 255f
                val b = (p and 0xFF) / 255f
                inputBuffer.putFloat(r)
                inputBuffer.putFloat(g)
                inputBuffer.putFloat(b)
                inLumaSum += (0.299 * r + 0.587 * g + 0.114 * b)
            }
            inputBuffer.rewind()

            val outTensor = interp.getOutputTensor(0)
            val outShape = outTensor.shape()
            val outCount = outShape.fold(1) { acc, dim -> acc * dim.coerceAtLeast(1) }
            val outBuffer = ByteBuffer.allocateDirect(4 * outCount).order(ByteOrder.nativeOrder())

            interp.run(inputBuffer, outBuffer)
            outBuffer.rewind()

            val channels = outShape.lastOrNull() ?: 3
            if (channels == 3) {
                // Enhanced RGB output tensor: derive effective curve alpha from luminance lift.
                val planePixels = outCount / 3
                var outLumaSum = 0.0
                for (i in 0 until planePixels) {
                    val r = outBuffer.float.coerceIn(0f, 1f)
                    val g = outBuffer.float.coerceIn(0f, 1f)
                    val b = outBuffer.float.coerceIn(0f, 1f)
                    outLumaSum += (0.299 * r + 0.587 * g + 0.114 * b)
                }
                val meanIn = (inLumaSum / pixels.size).toFloat().coerceIn(0.01f, 0.99f)
                val meanOut = (outLumaSum / planePixels).toFloat().coerceIn(0f, 1f)
                val lift = (meanOut - meanIn).coerceAtLeast(0f)
                (lift / (meanIn * (1f - meanIn)).coerceAtLeast(0.05f)).coerceIn(0f, 0.65f)
            } else {
                // Direct curve-parameter map output (e.g., 24-channel Zero-DCE alpha stack).
                var sumAlpha = 0.0
                for (i in 0 until outCount) {
                    sumAlpha += abs(outBuffer.float.toDouble())
                }
                (sumAlpha / outCount).toFloat().coerceIn(0f, 0.65f)
            }
        } catch (t: Throwable) {
            lastError = "Zero-DCE LiteRT inference failed: ${t.javaClass.simpleName}: ${t.message}"
            null
        }
    }

    @Synchronized
    fun invalidate() {
        close()
    }

    @Synchronized
    private fun getOrCreateInterpreter(modelFile: File, useGpu: Boolean): Interpreter? {
        if (
            interpreter != null &&
            cachedPath == modelFile.absolutePath &&
            cachedLastModified == modelFile.lastModified() &&
            cachedUseGpu == useGpu
        ) {
            return interpreter
        }

        close()

        if (useGpu) {
            try {
                val delegate = GpuDelegate()
                val options = Interpreter.Options().apply {
                    addDelegate(delegate)
                }
                val created = Interpreter(modelFile, options)
                gpuDelegate = delegate
                interpreter = created
                cachedPath = modelFile.absolutePath
                cachedLastModified = modelFile.lastModified()
                cachedUseGpu = true
                lastError = null
                return created
            } catch (_: Throwable) {
                // Fall back to CPU interpreter below.
            }
        }

        return try {
            val options = Interpreter.Options().apply {
                setNumThreads(4)
            }
            val created = Interpreter(modelFile, options)
            interpreter = created
            cachedPath = modelFile.absolutePath
            cachedLastModified = modelFile.lastModified()
            cachedUseGpu = false
            lastError = null
            created
        } catch (t: Throwable) {
            lastError = "LiteRT load failed (${modelFile.name}): ${t.javaClass.simpleName}: ${t.message}"
            null
        }
    }

    @Synchronized
    override fun close() {
        try { interpreter?.close() } catch (_: Throwable) {}
        interpreter = null
        try { gpuDelegate?.close() } catch (_: Throwable) {}
        gpuDelegate = null
        cachedPath = null
        cachedLastModified = 0L
    }

    companion object {
        const val MODEL_FILE = "zero_dce.tflite"
    }
}
