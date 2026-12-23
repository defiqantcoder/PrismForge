package com.prismforge.app.pipeline

import android.graphics.Bitmap
import android.graphics.Color
import com.prismforge.app.model.EditParams
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Pure-Kotlin CIELAB color space math (sRGB <-> XYZ D65 <-> LAB) with
 * CLAHE on the L* channel and skin-safe A/B vibrance grading.
 *
 * All pixel math operates on FloatArrays so core algorithms are JVM-unit-testable
 * without an Android device or OpenCV native binaries.
 */
object LabColorMath {

    // D65 reference white
    private const val XN = 0.95047f
    private const val YN = 1.00000f
    private const val ZN = 1.08883f
    private const val DELTA = 6f / 29f
    private const val DELTA_SQ = DELTA * DELTA
    private const val DELTA_CU = DELTA_SQ * DELTA

    fun srgbToLinear(c: Float): Float {
        val v = c.coerceIn(0f, 1f)
        return if (v <= 0.04045f) v / 12.92f else ((v + 0.055f) / 1.055f).pow(2.4f)
    }

    fun linearToSrgb(c: Float): Float {
        val v = c.coerceIn(0f, 1f)
        return if (v <= 0.0031308f) v * 12.92f else 1.055f * v.pow(1f / 2.4f) - 0.055f
    }

    private fun fLab(t: Float): Float =
        if (t > DELTA_CU) cbrt(t) else (t / (3f * DELTA_SQ)) + (4f / 29f)

    private fun fLabInv(t: Float): Float =
        if (t > DELTA) t * t * t else 3f * DELTA_SQ * (t - 4f / 29f)

    /**
     * Converts packed ARGB pixel into (L*, a*, b*) where L* in [0,100], a*,b* approx [-128,127].
     */
    fun rgbToLab(r: Int, g: Int, b: Int, out: FloatArray) {
        val rl = srgbToLinear(r / 255f)
        val gl = srgbToLinear(g / 255f)
        val bl = srgbToLinear(b / 255f)

        val x = (0.4124564f * rl + 0.3575761f * gl + 0.1804375f * bl) / XN
        val y = (0.2126729f * rl + 0.7151522f * gl + 0.0721750f * bl) / YN
        val z = (0.0193339f * rl + 0.1191920f * gl + 0.9503041f * bl) / ZN

        val fx = fLab(x)
        val fy = fLab(y)
        val fz = fLab(z)

        out[0] = (116f * fy - 16f).coerceIn(0f, 100f)
        out[1] = 500f * (fx - fy)
        out[2] = 200f * (fy - fz)
    }

    fun labToRgb(lStar: Float, aStar: Float, bStar: Float): Int {
        val fy = (lStar + 16f) / 116f
        val fx = fy + aStar / 500f
        val fz = fy - bStar / 200f

        val x = XN * fLabInv(fx)
        val y = YN * fLabInv(fy)
        val z = ZN * fLabInv(fz)

        val rl = 3.2404542f * x - 1.5371385f * y - 0.4985314f * z
        val gl = -0.9692660f * x + 1.8760108f * y + 0.0415560f * z
        val bl = 0.0556434f * x - 0.2040259f * y + 1.0572252f * z

        val r = (linearToSrgb(rl) * 255f).roundToInt().coerceIn(0, 255)
        val g = (linearToSrgb(gl) * 255f).roundToInt().coerceIn(0, 255)
        val b = (linearToSrgb(bl) * 255f).roundToInt().coerceIn(0, 255)
        return Color.argb(255, r, g, b)
    }

    /**
     * Pure RGB IntArray variant (returns [r, g, b]) so JVM unit tests run without Android Color stub.
     */
    fun labToRgbArray(lStar: Float, aStar: Float, bStar: Float, out: IntArray) {
        val fy = (lStar + 16f) / 116f
        val fx = fy + aStar / 500f
        val fz = fy - bStar / 200f

        val x = XN * fLabInv(fx)
        val y = YN * fLabInv(fy)
        val z = ZN * fLabInv(fz)

        val rl = 3.2404542f * x - 1.5371385f * y - 0.4985314f * z
        val gl = -0.9692660f * x + 1.8760108f * y + 0.0415560f * z
        val bl = 0.0556434f * x - 0.2040259f * y + 1.0572252f * z

        out[0] = (linearToSrgb(rl) * 255f).roundToInt().coerceIn(0, 255)
        out[1] = (linearToSrgb(gl) * 255f).roundToInt().coerceIn(0, 255)
        out[2] = (linearToSrgb(bl) * 255f).roundToInt().coerceIn(0, 255)
    }

    /**
     * Applies Contrast Limited Adaptive Histogram Equalization (CLAHE) to the L* channel
     * using bilinear interpolation between tile CDFs to prevent block seam artifacts.
     */
    fun applyClaheLChannel(
        lChannel: FloatArray,
        width: Int,
        height: Int,
        tilesX: Int = 8,
        tilesY: Int = 8,
        clipLimitFactor: Float = 2.0f
    ): FloatArray {
        if (width <= 0 || height <= 0 || lChannel.size != width * height) return lChannel
        val bins = 256
        val gx = tilesX.coerceIn(1, width)
        val gy = tilesY.coerceIn(1, height)
        val tileW = width.toFloat() / gx
        val tileH = height.toFloat() / gy

        val cdfs = Array(gy) { Array(gx) { FloatArray(bins) } }

        for (ty in 0 until gy) {
            val y0 = (ty * tileH).toInt().coerceIn(0, height - 1)
            val y1 = ((ty + 1) * tileH).toInt().coerceIn(y0 + 1, height)
            for (tx in 0 until gx) {
                val x0 = (tx * tileW).toInt().coerceIn(0, width - 1)
                val x1 = ((tx + 1) * tileW).toInt().coerceIn(x0 + 1, width)

                val hist = IntArray(bins)
                var count = 0
                for (y in y0 until y1) {
                    val rowOff = y * width
                    for (x in x0 until x1) {
                        val bin = ((lChannel[rowOff + x] / 100f) * 255f).roundToInt().coerceIn(0, 255)
                        hist[bin]++
                        count++
                    }
                }

                // Contrast clipping & uniform redistribution
                val clipLimit = max(1, (clipLimitFactor * (count.toFloat() / bins)).roundToInt())
                var excess = 0
                for (i in 0 until bins) {
                    if (hist[i] > clipLimit) {
                        excess += hist[i] - clipLimit
                        hist[i] = clipLimit
                    }
                }
                val redist = excess / bins
                val rem = excess % bins
                for (i in 0 until bins) {
                    hist[i] += redist + if (i < rem) 1 else 0
                }

                // Normalized cumulative distribution function mapping bin -> L* [0..100]
                var cumulative = 0f
                val denom = max(1, count).toFloat()
                val cdf = cdfs[ty][tx]
                for (i in 0 until bins) {
                    cumulative += hist[i]
                    cdf[i] = (cumulative / denom) * 100f
                }
            }
        }

        // Bilinear interpolation across neighboring tile CDFs
        val out = FloatArray(lChannel.size)
        for (y in 0 until height) {
            val fy = ((y + 0.5f) / tileH) - 0.5f
            val ty0 = fy.toInt().coerceIn(0, gy - 1)
            val ty1 = (ty0 + 1).coerceIn(0, gy - 1)
            val wy = (fy - ty0).coerceIn(0f, 1f)
            val rowOff = y * width

            for (x in 0 until width) {
                val fx = ((x + 0.5f) / tileW) - 0.5f
                val tx0 = fx.toInt().coerceIn(0, gx - 1)
                val tx1 = (tx0 + 1).coerceIn(0, gx - 1)
                val wx = (fx - tx0).coerceIn(0f, 1f)

                val bin = ((lChannel[rowOff + x] / 100f) * 255f).roundToInt().coerceIn(0, 255)
                val v00 = cdfs[ty0][tx0][bin]
                val v10 = cdfs[ty0][tx1][bin]
                val v01 = cdfs[ty1][tx0][bin]
                val v11 = cdfs[ty1][tx1][bin]

                val top = v00 + (v10 - v00) * wx
                val bot = v01 + (v11 - v01) * wx
                out[rowOff + x] = (top + (bot - top) * wy).coerceIn(0f, 100f)
            }
        }
        return out
    }

    /**
     * Computes skin-safe vibrance scale for a LAB pixel.
     * Boosts low-saturation pixels more strongly while attenuating boost on skin-tone hues
     * (typical hue angle ~20° to ~70° in the LAB a-b plane).
     */
    fun skinSafeVibranceScale(aStar: Float, bStar: Float, vibranceAmount: Float): Float {
        if (vibranceAmount == 0f) return 1f
        val chroma = sqrt(aStar * aStar + bStar * bStar)
        val normSat = (chroma / 80f).coerceIn(0f, 1f)
        // Prefer boosting low-saturation pixels
        var weight = 1f - normSat * 0.72f
        if (aStar > 2f && bStar > 4f && vibranceAmount > 0f) {
            val hueDeg = Math.toDegrees(atan2(bStar.toDouble(), aStar.toDouble())).toFloat()
            if (hueDeg in 18f..72f) {
                val distFromCenter = abs(hueDeg - 45f) / 27f
                // Attenuate up to 65% around human skin-tone angles
                weight *= (0.35f + 0.65f * distFromCenter.coerceIn(0f, 1f))
            }
        }
        return (1f + vibranceAmount * 0.48f * weight).coerceIn(0.2f, 1.85f)
    }
}

/**
 * Phase 4 Google Photos-style Auto-Enhance engine using CIELAB CLAHE on L*,
 * gentle gray-world white-balance normalization, and skin-safe A/B vibrance grading.
 *
 * Implements [ColorEnhancer] so OpenCV native bindings can be swapped in transparently later.
 */
class CielabClaheEnhancer(
    private val nafnetDenoiser: OnnxNafnetDenoiser? = null,
    private val zeroDceRunner: LiteRtZeroDceRunner? = null
) : ColorEnhancer {

    override val id: String = "cielab-clahe-v1"

    override fun enhance(source: Bitmap, params: EditParams): Bitmap {
        if (params.isDefault) {
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val width = source.width
        val height = source.height
        val count = width * height
        val pixels = IntArray(count)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val lOrig = FloatArray(count)
        val aOrig = FloatArray(count)
        val bOrig = FloatArray(count)
        val tmp = FloatArray(3)

        var sumA = 0.0
        var sumB = 0.0
        var neutralCount = 0

        for (i in 0 until count) {
            val p = pixels[i]
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            LabColorMath.rgbToLab(r, g, b, tmp)
            val l = tmp[0]
            val a = tmp[1]
            val bb = tmp[2]
            lOrig[i] = l
            aOrig[i] = a
            bOrig[i] = bb

            // Sample near-neutral midtones for gentle gray-world white balance
            if (l in 20f..85f && abs(a) < 18f && abs(bb) < 18f) {
                sumA += a
                sumB += bb
                neutralCount++
            }
        }

        // Apply CLAHE on L* only when auto-enhancement strength or dehaze is active
        val claheBlend = ((params.enhancementStrength / 100f) * 0.42f + (params.dehaze / 100f) * 0.18f)
            .coerceIn(0f, 0.55f)
        val lClahe = if (claheBlend > 0.01f) {
            val clipLimit = 1.6f + (params.dehaze / 100f) * 1.1f
            LabColorMath.applyClaheLChannel(
                lChannel = lOrig,
                width = width,
                height = height,
                tilesX = 6,
                tilesY = 6,
                clipLimitFactor = clipLimit
            )
        } else {
            lOrig
        }

        // Subtle gray-world white-balance shift scaled by enhancementStrength
        val wbStrength = (params.enhancementStrength / 100f) * 0.35f
        val shiftA = if (neutralCount > count / 20) {
            (-(sumA / neutralCount).toFloat() * wbStrength).coerceIn(-6f, 6f)
        } else 0f
        val shiftB = if (neutralCount > count / 20) {
            (-(sumB / neutralCount).toFloat() * wbStrength).coerceIn(-6f, 6f)
        } else 0f

        val evDeltaL = params.exposure * 14f
        val shadowLift = (params.shadows / 100f) * 20f
        val highlightRecover = (params.highlights / 100f) * 16f
        val contrastFactor = 1f + (params.contrast / 100f) * 0.38f + (params.clarity / 100f) * 0.12f
        val dehazeDeepen = (params.dehaze / 100f) * 8f

        // Compute mean scene luminance to drive automatic Zero-DCE low-light curve recovery.
        // Uses LiteRT `zero_dce.tflite` when installed in filesDir/models/, otherwise pure-Kotlin curve.
        val meanL = if (count > 0) (lOrig.sum() / count) else 50f
        val zeroDceAlpha = if (params.enhancementStrength > 0 && meanL < 50f) {
            val strengthScale = params.enhancementStrength / 100f
            val predictedAlpha = zeroDceRunner?.estimateCurveAlpha(source)
                ?: LowLightDenoiseStage.autoZeroDceAlpha(meanL)
            predictedAlpha * strengthScale
        } else 0f

        val warmthShift = (params.warmth / 100f) * 14f
        val tintShift = (params.tint / 100f) * 12f
        val vibranceAmt = params.vibrance / 100f
        val satScale = (1f + (params.saturation / 100f) * 0.65f).coerceIn(0f, 2f)

        val outPixels = IntArray(count)
        for (i in 0 until count) {
            val l0 = lOrig[i]
            // Blend original L* with CLAHE L*
            var l = l0 + (lClahe[i] - l0) * claheBlend

            // Zero-DCE iterative low-light curve pass (lifts dark scenes naturally without clipping)
            if (zeroDceAlpha > 0.01f) {
                l = LowLightDenoiseStage.zeroDceCurve(l / 100f, zeroDceAlpha, iterations = 3) * 100f
            }

            // Tone shaping (exposure, shadows, highlights, contrast, dehaze)
            l += evDeltaL
            val shadowMask = ((55f - l) / 55f).coerceIn(0f, 1f)
            val highlightMask = ((l - 45f) / 55f).coerceIn(0f, 1f)
            l += shadowLift * shadowMask * shadowMask
            l += highlightRecover * highlightMask * highlightMask
            l -= dehazeDeepen * shadowMask
            l = 50f + (l - 50f) * contrastFactor
            l = l.coerceIn(0f, 100f)

            // A/B channels: WB normalization + warmth/tint + skin-safe vibrance + saturation
            var a = aOrig[i] + shiftA + tintShift + warmthShift * 0.18f
            var bb = bOrig[i] + shiftB + warmthShift
            val vibScale = LabColorMath.skinSafeVibranceScale(a, bb, vibranceAmt)
            a *= vibScale * satScale
            bb *= vibScale * satScale

            outPixels[i] = LabColorMath.labToRgb(l, a, bb)
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(outPixels, 0, width, 0, 0, width, height)

        // Use ONNX NAFNet tiled inference when `nafnet_denoise.onnx` is installed in filesDir/models/,
        // falling back cleanly to edge-preserving bilateral denoise if missing or unsupported.
        val denoised = if (params.denoise > 0) {
            val d = nafnetDenoiser?.denoiseBlockingOrNull(result, params.denoise)
                ?: LowLightDenoiseStage.applyDenoise(result, params.denoise)
            if (d !== result) result.recycle()
            d
        } else {
            result
        }

        // Apply optional vignette cleanly via shared Canvas overlay
        return if (params.vignette != 0) {
            val withVignette = ImagePreviewPipeline.applyParams(
                denoised,
                EditParams(vignette = params.vignette)
            )
            if (withVignette !== denoised) denoised.recycle()
            withVignette
        } else {
            denoised
        }
    }
}
