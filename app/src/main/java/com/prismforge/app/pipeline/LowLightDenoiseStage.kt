package com.prismforge.app.pipeline

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure-Kotlin offline fallbacks inspired by the two Phase 4 tone/denoise neural models:
 *  - Zero-DCE low-light curve enhancement (iterative quadratic light-enhancement curve)
 *  - NAFNet denoise fallback (edge-preserving 3×3 bilateral filter)
 *
 * All core array math is JVM-unit-testable without native runtimes or an Android device.
 */
object LowLightDenoiseStage {

    /**
     * Iterative Zero-DCE curve: x <- x + alpha * x * (1 - x).
     * Strictly monotonic and bounded in [0, 1] for alpha in [-1, 1].
     */
    fun zeroDceCurve(value: Float, alpha: Float, iterations: Int = 4): Float {
        var x = value.coerceIn(0f, 1f)
        val a = alpha.coerceIn(-1f, 1f)
        val steps = iterations.coerceIn(1, 8)
        repeat(steps) {
            x = (x + a * x * (1f - x)).coerceIn(0f, 1f)
        }
        return x
    }

    /**
     * Estimates an automatic positive Zero-DCE alpha from mean scene luminance (0..100).
     * Dark scenes receive a gentle lift; well-exposed scenes receive ~0.
     */
    fun autoZeroDceAlpha(meanLuminance: Float): Float {
        val target = 50f
        if (meanLuminance >= target) return 0f
        val deficit = ((target - meanLuminance) / target).coerceIn(0f, 1f)
        return (deficit * 0.65f).coerceIn(0f, 0.55f)
    }

    /**
     * Edge-preserving 3×3 bilateral filter operating on packed ARGB pixels.
     * Smooths flat noisy regions while respecting strong luminance edges.
     */
    fun bilateralDenoisePixels(
        src: IntArray,
        width: Int,
        height: Int,
        strength: Float
    ): IntArray {
        val clamped = strength.coerceIn(0f, 1f)
        if (clamped <= 0.01f || width < 3 || height < 3) return src.copyOf()

        val dst = IntArray(src.size)
        val rangeSigma = 14f + clamped * 38f
        val invTwoSigmaSq = 1f / (2f * rangeSigma * rangeSigma)

        // Spatial 3×3 Gaussian-like weights
        val spatial = floatArrayOf(
            0.6f, 0.85f, 0.6f,
            0.85f, 1.0f, 0.85f,
            0.6f, 0.85f, 0.6f
        )

        for (y in 0 until height) {
            for (x in 0 until width) {
                val center = src[y * width + x]
                val a = (center ushr 24) and 0xFF
                val cR = (center ushr 16) and 0xFF
                val cG = (center ushr 8) and 0xFF
                val cB = center and 0xFF

                var sumW = 0f
                var accR = 0f
                var accG = 0f
                var accB = 0f
                var kIdx = 0

                for (dy in -1..1) {
                    val ny = (y + dy).coerceIn(0, height - 1)
                    val rowOff = ny * width
                    for (dx in -1..1) {
                        val nx = (x + dx).coerceIn(0, width - 1)
                        val px = src[rowOff + nx]
                        val r = (px ushr 16) and 0xFF
                        val g = (px ushr 8) and 0xFF
                        val b = px and 0xFF

                        val dr = (r - cR).toFloat()
                        val dg = (g - cG).toFloat()
                        val db = (b - cB).toFloat()
                        val colorDistSq = dr * dr + dg * dg + db * db

                        val w = spatial[kIdx++] * exp((-colorDistSq * invTwoSigmaSq).toDouble()).toFloat()
                        accR += r * w
                        accG += g * w
                        accB += b * w
                        sumW += w
                    }
                }

                val filtR = accR / max(sumW, 1e-4f)
                val filtG = accG / max(sumW, 1e-4f)
                val filtB = accB / max(sumW, 1e-4f)

                val outR = (cR + (filtR - cR) * clamped).roundToInt().coerceIn(0, 255)
                val outG = (cG + (filtG - cG) * clamped).roundToInt().coerceIn(0, 255)
                val outB = (cB + (filtB - cB) * clamped).roundToInt().coerceIn(0, 255)
                dst[y * width + x] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
            }
        }
        return dst
    }

    fun applyDenoise(source: Bitmap, denoisePercent: Int): Bitmap {
        val strength = (denoisePercent / 100f).coerceIn(0f, 1f)
        if (strength <= 0.01f) return source.copy(Bitmap.Config.ARGB_8888, false)
        val w = source.width
        val h = source.height
        val src = IntArray(w * h)
        source.getPixels(src, 0, w, 0, 0, w, h)
        val dst = bilateralDenoisePixels(src, w, h, strength)
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(dst, 0, w, 0, 0, w, h)
        }
    }
}
