package com.prismforge.app.pipeline

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import ai.onnxruntime.providers.NNAPIFlags
import android.content.Context
import android.graphics.Bitmap
import com.prismforge.app.model.UpscaleEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import java.nio.FloatBuffer
import java.nio.ShortBuffer
import java.util.EnumSet
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin NCHW `[1, 3, H, W]` <-> ARGB conversion helpers, IEEE-754 FP16 codecs,
 * and replicate-edge padding helpers for ONNX vision models.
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

    fun argbToNchwHalf(pixels: IntArray, width: Int, height: Int): ShortArray {
        val floats = argbToNchwFloat(pixels, width, height)
        return ShortArray(floats.size) { idx -> floatToHalf(floats[idx]) }
    }

    fun nchwHalfToArgb(tensor: ShortArray, width: Int, height: Int): IntArray {
        val planeSize = width * height
        require(tensor.size >= 3 * planeSize) {
            "Expected at least ${3 * planeSize} tensor halfs, got ${tensor.size}."
        }
        val floats = FloatArray(3 * planeSize) { idx -> halfToFloat(tensor[idx]) }
        return nchwFloatToArgb(floats, width, height)
    }

    /**
     * Converts a 32-bit IEEE-754 float into a 16-bit IEEE-754 half-precision bit pattern.
     */
    fun floatToHalf(value: Float): Short {
        val fbits = java.lang.Float.floatToRawIntBits(value)
        val sign = (fbits ushr 16) and 0x8000
        var exp = ((fbits ushr 23) and 0xFF) - 127 + 15
        var mant = fbits and 0x007FFFFF

        return when {
            exp <= 0 -> {
                if (exp < -10) {
                    sign.toShort()
                } else {
                    mant = (mant or 0x00800000) shr (1 - exp)
                    // Round to nearest
                    if ((mant and 0x00001000) != 0) mant += 0x00002000
                    (sign or (mant shr 13)).toShort()
                }
            }
            exp == 0xFF - 127 + 15 -> {
                if (mant == 0) (sign or 0x7C00).toShort() else (sign or 0x7E00).toShort()
            }
            else -> {
                if ((mant and 0x00001000) != 0) {
                    mant += 0x00002000
                    if ((mant and 0x00800000) != 0) {
                        mant = 0
                        exp++
                    }
                }
                if (exp > 30) {
                    (sign or 0x7C00).toShort()
                } else {
                    (sign or (exp shl 10) or (mant shr 13)).toShort()
                }
            }
        }
    }

    /**
     * Converts a 16-bit IEEE-754 half-precision bit pattern back to a 32-bit float.
     */
    fun halfToFloat(half: Short): Float {
        val h = half.toInt() and 0xFFFF
        val sign = (h and 0x8000) shl 16
        var exp = (h ushr 10) and 0x1F
        var mant = h and 0x03FF

        val fbits = when (exp) {
            0 -> {
                if (mant == 0) {
                    sign
                } else {
                    while ((mant and 0x0400) == 0) {
                        mant = mant shl 1
                        exp--
                    }
                    exp++
                    mant = mant and 0x03FF
                    sign or ((exp + (127 - 15)) shl 23) or (mant shl 13)
                }
            }
            31 -> sign or 0x7F800000 or (mant shl 13)
            else -> sign or ((exp + (127 - 15)) shl 23) or (mant shl 13)
        }
        return java.lang.Float.intBitsToFloat(fbits)
    }

    /**
     * Replicate-edge pads an ARGB pixel buffer from [srcW]x[srcH] up to [targetW]x[targetH].
     */
    fun padReplicateEdgePixels(
        src: IntArray,
        srcW: Int,
        srcH: Int,
        targetW: Int,
        targetH: Int
    ): IntArray {
        require(src.size == srcW * srcH) { "Expected ${srcW * srcH} pixels, got ${src.size}." }
        val outW = targetW.coerceAtLeast(srcW)
        val outH = targetH.coerceAtLeast(srcH)
        if (outW == srcW && outH == srcH) return src

        val dst = IntArray(outW * outH)
        for (y in 0 until outH) {
            val sy = min(y, srcH - 1)
            val srcRow = sy * srcW
            val dstRow = y * outW
            for (x in 0 until outW) {
                val sx = min(x, srcW - 1)
                dst[dstRow + x] = src[srcRow + sx]
            }
        }
        return dst
    }
}

/**
 * Shared ONNX Runtime NCHW tile inference helper handling:
 * - Dynamic and fixed-spatial-dimension inputs (e.g., SwinIR `64x64` / `128x128`) via
 *   replicate-edge padding and proportional output cropping
 * - Both `FLOAT` (FP32) and `FLOAT16` (IEEE-754 half) input/output tensors
 */
object OnnxTileInference {

    data class InputSignature(
        val inputName: String,
        val fixedHeight: Int,
        val fixedWidth: Int,
        val javaType: OnnxJavaType
    )

    fun inspectInput(session: OrtSession): InputSignature? {
        val inputName = session.inputNames.firstOrNull() ?: return null
        val info = session.inputInfo[inputName]?.info as? TensorInfo
        val shape = info?.shape
        val fixedH = if (shape != null && shape.size >= 4 && shape[2] > 0L) shape[2].toInt() else 0
        val fixedW = if (shape != null && shape.size >= 4 && shape[3] > 0L) shape[3].toInt() else 0
        val javaType = info?.type ?: OnnxJavaType.FLOAT
        return InputSignature(inputName, fixedH, fixedW, javaType)
    }

    /**
     * Returns a tile size compatible with fixed-size models (e.g., 64 or 128 for SwinIR)
     * or null when the model accepts dynamic spatial dimensions.
     */
    fun fixedTileSizeOrNull(session: OrtSession): Int? {
        val sig = inspectInput(session) ?: return null
        val minFixed = listOf(sig.fixedWidth, sig.fixedHeight).filter { it > 0 }.minOrNull()
        return minFixed
    }

    fun runTile(session: OrtSession, tile: Bitmap): Bitmap? {
        val env = OrtEnvironment.getEnvironment()
        val sig = inspectInput(session) ?: return null
        val origW = tile.width
        val origH = tile.height

        val targetW = if (sig.fixedWidth > 0) sig.fixedWidth else origW
        val targetH = if (sig.fixedHeight > 0) sig.fixedHeight else origH

        // If a fixed-size model (e.g. SwinIR 64x64 or 128x128) receives a larger tile,
        // process it cleanly in sub-tiles so we preserve detail rather than shrinking the image.
        if (origW > targetW || origH > targetH) {
            return runFixedSubTiled(env, session, sig, tile, targetW, targetH)
        }

        val padded = runSinglePadded(env, session, sig, tile, targetW, targetH) ?: return null
        if (targetW == origW && targetH == origH) return padded

        val scaleX = padded.width.toFloat() / targetW.toFloat()
        val scaleY = padded.height.toFloat() / targetH.toFloat()
        val cropW = (origW * scaleX).roundToInt().coerceIn(1, padded.width)
        val cropH = (origH * scaleY).roundToInt().coerceIn(1, padded.height)
        val cropped = Bitmap.createBitmap(padded, 0, 0, cropW, cropH)
        if (cropped !== padded) padded.recycle()
        return cropped
    }

    private fun runFixedSubTiled(
        env: OrtEnvironment,
        session: OrtSession,
        sig: InputSignature,
        source: Bitmap,
        fixedW: Int,
        fixedH: Int
    ): Bitmap? {
        val subTileSize = min(fixedW, fixedH).coerceAtLeast(16)
        val overlap = min(16, subTileSize / 4)
        val specs = TileProcessor.computeTiles(source.width, source.height, subTileSize, overlap)

        var output: Bitmap? = null
        var canvas: android.graphics.Canvas? = null
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        var detectedScale = 1

        specs.forEach { spec ->
            val crop = Bitmap.createBitmap(source, spec.left, spec.top, spec.width, spec.height)
            val ran = runSinglePadded(env, session, sig, crop, fixedW, fixedH)
            if (crop !== source) crop.recycle()
            if (ran == null) {
                output?.recycle()
                return null
            }

            if (output == null) {
                detectedScale = (ran.width.toFloat() / fixedW.toFloat()).roundToInt().coerceAtLeast(1)
                val created = Bitmap.createBitmap(
                    source.width * detectedScale,
                    source.height * detectedScale,
                    Bitmap.Config.ARGB_8888
                )
                output = created
                canvas = android.graphics.Canvas(created)
            }

            val trimHalf = (overlap * detectedScale) / 2
            val validW = (spec.width * detectedScale).coerceIn(1, ran.width)
            val validH = (spec.height * detectedScale).coerceIn(1, ran.height)
            val cropLeft = if (spec.left > 0) trimHalf else 0
            val cropTop = if (spec.top > 0) trimHalf else 0
            val cropRightTrim = if (spec.right < source.width) trimHalf else 0
            val cropBottomTrim = if (spec.bottom < source.height) trimHalf else 0

            val drawW = (validW - cropLeft - cropRightTrim).coerceAtLeast(1)
            val drawH = (validH - cropTop - cropBottomTrim).coerceAtLeast(1)
            val trimmed = Bitmap.createBitmap(ran, cropLeft, cropTop, drawW, drawH)
            canvas?.drawBitmap(
                trimmed,
                (spec.left * detectedScale + cropLeft).toFloat(),
                (spec.top * detectedScale + cropTop).toFloat(),
                paint
            )
            if (trimmed !== ran) trimmed.recycle()
            ran.recycle()
        }

        return output
    }

    private fun runSinglePadded(
        env: OrtEnvironment,
        session: OrtSession,
        sig: InputSignature,
        tile: Bitmap,
        targetW: Int,
        targetH: Int
    ): Bitmap? {
        val w = tile.width
        val h = tile.height
        val rawPixels = IntArray(w * h)
        tile.getPixels(rawPixels, 0, w, 0, 0, w, h)
        val inputPixels = if (w != targetW || h != targetH) {
            OnnxTensorMath.padReplicateEdgePixels(rawPixels, w, h, targetW, targetH)
        } else {
            rawPixels
        }

        val shape = longArrayOf(1L, 3L, targetH.toLong(), targetW.toLong())
        val inputTensor = when (sig.javaType) {
            OnnxJavaType.FLOAT16 -> {
                val nchwHalf = OnnxTensorMath.argbToNchwHalf(inputPixels, targetW, targetH)
                OnnxTensor.createTensor(env, ShortBuffer.wrap(nchwHalf), shape, OnnxJavaType.FLOAT16)
            }
            else -> {
                val nchwFloat = OnnxTensorMath.argbToNchwFloat(inputPixels, targetW, targetH)
                OnnxTensor.createTensor(env, FloatBuffer.wrap(nchwFloat), shape)
            }
        }

        return inputTensor.use { tensor ->
            session.run(mapOf(sig.inputName to tensor)).use { outputs ->
                val outTensor = outputs.get(0) as? OnnxTensor ?: return@use null
                val outShape = outTensor.info.shape
                if (outShape.size != 4 || outShape[1] != 3L) return@use null

                val outH = outShape[2].toInt()
                val outW = outShape[3].toInt()
                if (outW <= 0 || outH <= 0) return@use null

                val outPixels = when (outTensor.info.type) {
                    OnnxJavaType.FLOAT16 -> {
                        val sb = outTensor.shortBuffer ?: return@use null
                        val halfs = ShortArray(sb.remaining())
                        sb.get(halfs)
                        OnnxTensorMath.nchwHalfToArgb(halfs, outW, outH)
                    }
                    else -> {
                        val fb = outTensor.floatBuffer ?: return@use null
                        val floats = FloatArray(fb.remaining())
                        fb.get(floats)
                        OnnxTensorMath.nchwFloatToArgb(floats, outW, outH)
                    }
                }

                Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).apply {
                    setPixels(outPixels, 0, outW, 0, 0, outW, outH)
                }
            }
        }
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

    private fun runOnnxTile(session: OrtSession, tile: Bitmap): Bitmap? =
        OnnxTileInference.runTile(session, tile)
}
