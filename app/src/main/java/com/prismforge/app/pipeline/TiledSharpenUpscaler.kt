package com.prismforge.app.pipeline

import android.graphics.Bitmap
import com.prismforge.app.model.UpscaleEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Real pure-Kotlin tiled upscaler & edge-aware unsharp-mask sharpener implementing [TiledUpscaler].
 *
 * Used immediately for [UpscaleEngine.OPENCV_FAST] and as the graceful offline tiled fallback
 * for Real-ESRGAN 2x/4x until `.onnx` weights are dropped into `assets/models/` or `filesDir/models/`
 * and `onnxruntime-android` is uncommented in `app/build.gradle.kts`.
 */
class TiledSharpenUpscaler(
    override val engine: UpscaleEngine
) : TiledUpscaler {

    private val sharpenAmount: Float = when (engine) {
        UpscaleEngine.OPENCV_FAST -> 0.55f
        UpscaleEngine.REAL_ESRGAN_2X -> 0.45f
        UpscaleEngine.REAL_ESRGAN_4X -> 0.60f
    }

    override suspend fun upscaleTile(tile: Bitmap): Bitmap = withContext(Dispatchers.Default) {
        val targetW = max(1, tile.width * engine.scaleFactor)
        val targetH = max(1, tile.height * engine.scaleFactor)
        val scaled = if (engine.scaleFactor > 1) {
            Bitmap.createScaledBitmap(tile, targetW, targetH, true)
        } else {
            tile.copy(Bitmap.Config.ARGB_8888, false)
        }

        val sharpened = applyUnsharpMask(scaled, sharpenAmount)
        if (scaled !== sharpened && scaled !== tile) scaled.recycle()
        sharpened
    }

    companion object {
        /**
         * Fast 3×3 box-blur unsharp mask sharpening preserving alpha.
         */
        fun applyUnsharpMask(source: Bitmap, amount: Float): Bitmap {
            val w = source.width
            val h = source.height
            if (w < 3 || h < 3 || amount <= 0f) {
                return source.copy(Bitmap.Config.ARGB_8888, false)
            }

            val src = IntArray(w * h)
            val dst = IntArray(w * h)
            source.getPixels(src, 0, w, 0, 0, w, h)

            for (y in 0 until h) {
                val yPrev = max(0, y - 1)
                val yNext = min(h - 1, y + 1)
                for (x in 0 until w) {
                    val xPrev = max(0, x - 1)
                    val xNext = min(w - 1, x + 1)

                    var sumR = 0
                    var sumG = 0
                    var sumB = 0

                    for (ky in intArrayOf(yPrev, y, yNext)) {
                        val rowOff = ky * w
                        for (kx in intArrayOf(xPrev, x, xNext)) {
                            val px = src[rowOff + kx]
                            sumR += (px ushr 16) and 0xFF
                            sumG += (px ushr 8) and 0xFF
                            sumB += px and 0xFF
                        }
                    }

                    val center = src[y * w + x]
                    val a = (center ushr 24) and 0xFF
                    val r = (center ushr 16) and 0xFF
                    val g = (center ushr 8) and 0xFF
                    val b = center and 0xFF

                    val blurR = sumR / 9f
                    val blurG = sumG / 9f
                    val blurB = sumB / 9f

                    val outR = (r + (r - blurR) * amount).roundToInt().coerceIn(0, 255)
                    val outG = (g + (g - blurG) * amount).roundToInt().coerceIn(0, 255)
                    val outB = (b + (b - blurB) * amount).roundToInt().coerceIn(0, 255)

                    dst[y * w + x] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }

            val output = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            output.setPixels(dst, 0, w, 0, 0, w, h)
            return output
        }
    }
}
