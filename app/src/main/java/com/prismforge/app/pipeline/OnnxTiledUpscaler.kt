package com.prismforge.app.pipeline

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.providers.NNAPIFlags
import android.content.Context
import android.graphics.Bitmap
import com.prismforge.app.model.UpscaleEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.util.EnumSet
import kotlin.math.roundToInt

/**
 * Pure-Kotlin NCHW `[1, 3, H, W]` <-> ARGB conversion helpers for ONNX vision models.
 * Isolated here so tensor math is JVM-unit-testable without native libraries.
 */
object OnnxTensorMath {

    fun argbToNchwFloat(pixels: IntArray, width: Int, height: Int): FloatArray {
        val planeSize = width * height
        require(pixels.size == planeSize) { "Expected $planeSize pixels, got ${pixels.size}." }
        val tensor = FloatArray(3 * planeSize)
        val gOffset = planeSize
        val bOffset = planeSize * 2

        for (i in 0 until planeSize) {
            val p = pixels[i]
            tensor[i] = ((p ushr 16) and 0xFF) / 255f
            tensor[gOffset + i] = ((p ushr 8) and 0xFF) / 255f
            tensor[bOffset + i] = (p and 0xFF) / 255f
        }
        return tensor
    }

    fun nchwFloatToArgb(tensor: FloatArray, width: Int, height: Int): IntArray {
        val planeSize = width * height
        require(tensor.size >= 3 * planeSize) {
            "Expected at least ${3 * planeSize} tensor floats, got ${tensor.size}."
        }
        val pixels = IntArray(planeSize)
        val gOffset = planeSize
        val bOffset = planeSize * 2

        for (i in 0 until planeSize) {
            val r = (tensor[i].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            val g = (tensor[gOffset + i].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            val b = (tensor[bOffset + i].coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
            pixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return pixels
    }
}

/**
 * Thread-safe cache of native [OrtSession] instances keyed by model file path, modification
 * timestamp, and acceleration mode. Always close from `ViewModel.onCleared()`.
 */
class OnnxSessionCache : Closeable {

    private data class CacheKey(
        val path: String,
        val lastModified: Long,
        val useNnapi: Boolean
    )

    private val lock = Any()
    private val sessions = mutableMapOf<CacheKey, OrtSession>()
    @Volatile
    var lastError: String? = null
        private set

    @Synchronized
    fun getOrCreate(modelFile: File, useNnapi: Boolean): OrtSession? {
        if (!modelFile.exists() || modelFile.length() <= 0L) return null
        val key = CacheKey(
            path = modelFile.absolutePath,
            lastModified = modelFile.lastModified(),
            useNnapi = useNnapi
        )

        synchronized(lock) {
            sessions[key]?.let { return it }

            // Evict stale entries for the same file path if the user replaced weights.
            val staleKeys = sessions.keys.filter { it.path == key.path && it != key }
            staleKeys.forEach { stale ->
                try { sessions.remove(stale)?.close() } catch (_: Throwable) {}
            }

            val env = try {
                OrtEnvironment.getEnvironment()
            } catch (t: Throwable) {
                lastError = "ONNX Runtime init failed: ${t.javaClass.simpleName}: ${t.message}"
                return null
            }
            val session = createSessionWithFallback(env, modelFile, useNnapi) ?: return null
            sessions[key] = session
            lastError = null
            return session
        }
    }

    fun invalidateByPath(path: String) {
        synchronized(lock) {
            val matching = sessions.keys.filter { it.path == path }
            matching.forEach { key ->
                try { sessions.remove(key)?.close() } catch (_: Throwable) {}
            }
        }
    }

    override fun close() {
        synchronized(lock) {
            sessions.values.forEach { session ->
                try { session.close() } catch (_: Throwable) {}
            }
            sessions.clear()
        }
    }

    private fun createSessionWithFallback(
        env: OrtEnvironment,
        modelFile: File,
        useNnapi: Boolean
    ): OrtSession? {
        if (useNnapi) {
            try {
                val options = OrtSession.SessionOptions().apply {
                    setOptimizationLevel(OrtSession.SessionOptions.OptLevel.BASIC_OPT)
                    addNnapi(EnumSet.of(NNAPIFlags.USE_FP16))
                }
                return options.use { env.createSession(modelFile.absolutePath, it) }
            } catch (_: Throwable) {
                // Fall back to CPU session below.
            }
        }

        return try {
            val cpuOptions = OrtSession.SessionOptions().apply {
                setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            }
            cpuOptions.use { env.createSession(modelFile.absolutePath, it) }
        } catch (t: Throwable) {
            lastError = "ONNX model load failed (${modelFile.name}): ${t.javaClass.simpleName}: ${t.message}"
            null
        }
    }
}

/**
 * On-device ONNX Runtime tiled upscaler supporting `realesrgan_fast_x2.onnx` and
 * `realesrgan_x4.onnx` stored in app-private `filesDir/models/`.
 *
 * Falls back transparently to [TiledSharpenUpscaler] if weights are missing or inference fails.
 */
class OnnxTiledUpscaler(
    private val context: Context,
    override val engine: UpscaleEngine,
    private val sessionCache: OnnxSessionCache,
    private val useHardwareAccelerationProvider: () -> Boolean = { true }
) : TiledUpscaler {

    private val fallbackUpscaler = TiledSharpenUpscaler(engine)

    private val expectedFileName: String? = when (engine) {
        UpscaleEngine.REAL_ESRGAN_2X -> "realesrgan_fast_x2.onnx"
        UpscaleEngine.REAL_ESRGAN_4X -> "realesrgan_x4.onnx"
        UpscaleEngine.OPENCV_FAST -> null
    }

    @Volatile
    var lastError: String? = null
        private set

    fun hasInstalledWeights(): Boolean {
        val fileName = expectedFileName ?: return false
        return LocalModelRegistry.resolvePrivateModelFile(context, fileName) != null
    }

    override suspend fun upscaleTile(tile: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        lastError = null
        val fileName = expectedFileName ?: return@withContext fallbackUpscaler.upscaleTile(tile)
        val modelFile = LocalModelRegistry.resolvePrivateModelFile(context, fileName)
            ?: return@withContext fallbackUpscaler.upscaleTile(tile)

        val session = sessionCache.getOrCreate(modelFile, useHardwareAccelerationProvider())
            ?: run {
                lastError = sessionCache.lastError ?: "Could not load $fileName."
                return@withContext fallbackUpscaler.upscaleTile(tile)
            }

        val result = try {
            runOnnxTile(session, tile)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (t: Throwable) {
            lastError = "ONNX upscale failed ($fileName): ${t.javaClass.simpleName}: ${t.message}"
            null
        }

        result ?: fallbackUpscaler.upscaleTile(tile)
    }

    private fun runOnnxTile(session: OrtSession, tile: Bitmap): Bitmap? {
        val env = OrtEnvironment.getEnvironment()
        val inputName = session.inputNames.firstOrNull() ?: return null
        val w = tile.width
        val h = tile.height

        val argb = IntArray(w * h)
        tile.getPixels(argb, 0, w, 0, 0, w, h)
        val nchw = OnnxTensorMath.argbToNchwFloat(argb, w, h)
        val shape = longArrayOf(1L, 3L, h.toLong(), w.toLong())

        return OnnxTensor.createTensor(env, FloatBuffer.wrap(nchw), shape).use { inputTensor ->
            session.run(mapOf(inputName to inputTensor)).use { outputs ->
                val outTensor = outputs.get(0) as? OnnxTensor ?: return@use null
                val outShape = outTensor.info.shape
                if (outShape.size != 4 || outShape[1] != 3L) return@use null

                val outH = outShape[2].toInt()
                val outW = outShape[3].toInt()
                if (outW <= 0 || outH <= 0) return@use null

                val floatBuffer = outTensor.floatBuffer ?: return@use null
                val outFloats = FloatArray(floatBuffer.remaining())
                floatBuffer.get(outFloats)

                val outPixels = OnnxTensorMath.nchwFloatToArgb(outFloats, outW, outH)
                Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
                    setPixels(outPixels, 0, outW, 0, 0, outW, outH)
                }
            }
        }
    }
}
