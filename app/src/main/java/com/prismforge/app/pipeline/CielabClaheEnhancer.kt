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

data class EnhanceTelemetry(
    val colorEngineLabel: String,
    val denoiseEngineLabel: String,
    val fallbackError: String? = null
)

/**
 * Phase 4 Google Photos-style Auto-Enhance engine using memory-safe, in-place CIELAB CLAHE on L*,
 * gentle gray-world white-balance normalization, and skin-safe A/B vibrance grading.
 *
 * Implements [ColorEnhancer] so OpenCV native bindings can be swapped in transparently later.
 */
class CielabClaheEnhancer(
    private val nafnetDenoiser: OnnxNafnetDenoiser? = null,
    private val zeroDceRunner: LiteRtZeroDceRunner? = null,
    private val onTelemetry: ((EnhanceTelemetry) -> Unit)? = null
) : ColorEnhancer {

    override val id: String = "cielab-clahe-v1"

    override fun enhance(source: Bitmap, params: EditParams): Bitmap {
        if (params.isDefault) {
            onTelemetry?.invoke(
                EnhanceTelemetry(
                    colorEngineLabel = "CIELAB CLAHE Fallback",
                    denoiseEngineLabel = if (nafnetDenoiser?.hasInstalledWeights() == true) "NAFNet ONNX" else "Bilateral Fallback"
                )
            )
            return source.copy(Bitmap.Config.ARGB_8888, false)
        }

        val width = source.width
        val height = source.height
        val count = width * height
        val pixels = IntArray(count)
        source.getPixels(pixels, 0, width, 0, 0, width, height)

        val tmp = FloatArray(3)
        val evDeltaL = params.exposure * 14f
        val shadowLift = (params.shadows / 100f) * 20f
        val highlightRecover = (params.highlights / 100f) * 16f
        val contrastFactor = 1f + (params.contrast / 100f) * 0.38f + (params.clarity / 100f) * 0.12f
        val dehazeDeepen = (params.dehaze / 100f) * 8f
        val warmthShift = (params.warmth / 100f) * 14f
        val tintShift = (params.tint / 100f) * 12f
        val vibranceAmt = params.vibrance / 100f
        val satScale = (1f + (params.saturation / 100f) * 0.65f).coerceIn(0f, 2f)

        var usedColorLabel = "CIELAB CLAHE Fallback"
        var usedDenoiseLabel = "Bilateral Fallback"
        var fallbackErr: String? = null

        val useClahePass = params.enhancementStrength > 0 || params.dehaze > 0

        if (!useClahePass) {
            // Zero-extra-array single-pass path: reuses `pixels` in-place with only a 3-float scratch buffer.
            for (i in 0 until count) {
                val p = pixels[i]
                LabColorMath.rgbToLab((p ushr 16) and 0xFF, (p ushr 8) and 0xFF, p and 0xFF, tmp)
                var l = tmp[0] + evDeltaL
                val shadowMask = ((55f - l) / 55f).coerceIn(0f, 1f)
                val highlightMask = ((l - 45f) / 55f).coerceIn(0f, 1f)
                l += shadowLift * shadowMask * shadowMask
                l += highlightRecover * highlightMask * highlightMask
                l = (50f + (l - 50f) * contrastFactor).coerceIn(0f, 100f)

                var a = tmp[1] + tintShift + warmthShift * 0.18f
                var bb = tmp[2] + warmthShift
                val vibScale = LabColorMath.skinSafeVibranceScale(a, bb, vibranceAmt)
                a *= vibScale * satScale
                bb *= vibScale * satScale
                pixels[i] = LabColorMath.labToRgb(l, a, bb)
            }
        } else {
            // Memory-safe CLAHE pass: subsample for stats/CLAHE when image is large (> 1.5 MP)
            // and never allocate aOrig, bOrig, or a second output IntArray.
            val useDownsampledGrid = count > LARGE_IMAGE_THRESHOLD_PX
            val gridScale = if (useDownsampledGrid) {
                kotlin.math.sqrt(count.toDouble() / 400_000.0).toInt().coerceAtLeast(2)
            } else 1
            val gridW = max(1, (width + gridScale - 1) / gridScale)
            val gridH = max(1, (height + gridScale - 1) / gridScale)
            val lGrid = FloatArray(gridW * gridH)

            var sumA = 0.0
            var sumB = 0.0
            var sumL = 0.0
            var neutralCount = 0

            for (gy in 0 until gridH) {
                val srcY = min(height - 1, gy * gridScale)
                val srcRow = srcY * width
                val dstRow = gy * gridW
                for (gx in 0 until gridW) {
                    val srcX = min(width - 1, gx * gridScale)
                    val p = pixels[srcRow + srcX]
                    LabColorMath.rgbToLab((p ushr 16) and 0xFF, (p ushr 8) and 0xFF, p and 0xFF, tmp)
                    val l = tmp[0]
                    lGrid[dstRow + gx] = l
                    sumL += l
                    if (l in 20f..85f && abs(tmp[1]) < 18f && abs(tmp[2]) < 18f) {
                        sumA += tmp[1]
                        sumB += tmp[2]
                        neutralCount++
                    }
                }
            }

            val claheBlend = ((params.enhancementStrength / 100f) * 0.22f + (params.dehaze / 100f) * 0.12f)
                .coerceIn(0f, 0.28f)
            val lClaheGrid = if (claheBlend > 0.01f) {
                val clipLimit = (1.25f + (params.dehaze / 100f) * 0.55f).coerceIn(1.25f, 1.8f)
                LabColorMath.applyClaheLChannel(
                    lChannel = lGrid,
                    width = gridW,
                    height = gridH,
                    tilesX = 6,
                    tilesY = 6,
                    clipLimitFactor = clipLimit
                )
            } else {
                lGrid
            }

            val gridCount = lGrid.size
            val wbStrength = (params.enhancementStrength / 100f) * 0.35f
            val shiftA = if (neutralCount > gridCount / 20) {
                (-(sumA / neutralCount).toFloat() * wbStrength).coerceIn(-6f, 6f)
            } else 0f
            val shiftB = if (neutralCount > gridCount / 20) {
                (-(sumB / neutralCount).toFloat() * wbStrength).coerceIn(-6f, 6f)
            } else 0f

            // Compute mean scene luminance to drive Zero-DCE low-light curve recovery.
            // When Zero-DCE LiteRT weights are installed, allow activation up to meanL < 78f
            // (gently attenuated above 50f) so normal indoor/daylight shots visibly use the model.
            val meanL = if (gridCount > 0) (sumL / gridCount).toFloat() else 50f
            val hasZeroDceWeights = zeroDceRunner?.hasInstalledWeights() == true
            val zeroDceAlpha = if (params.enhancementStrength > 0 && (meanL < 50f || (hasZeroDceWeights && meanL < 78f))) {
                val strengthScale = params.enhancementStrength / 100f
                val runnerAlpha = if (hasZeroDceWeights) {
                    try {
                        zeroDceRunner.estimateCurveAlpha(source)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        fallbackErr = "Zero-DCE LiteRT fallback: ${t.javaClass.simpleName}: ${t.message}"
                        null
                    }
                } else null
                val attenuation = if (meanL <= 50f) 1f else ((78f - meanL) / 28f).coerceIn(0f, 1f)
                val predictedAlpha = if (runnerAlpha != null) {
                    usedColorLabel = "Zero-DCE LiteRT"
                    runnerAlpha * attenuation
                } else if (meanL < 50f) {
                    zeroDceRunner?.lastError?.let { fallbackErr = it }
                    LowLightDenoiseStage.autoZeroDceAlpha(meanL)
                } else {
                    zeroDceRunner?.lastError?.let { fallbackErr = it }
                    0f
                }
                predictedAlpha * strengthScale
            } else 0f

            // Single in-place write pass overwriting `pixels` directly (reduces peak heap by >60%).
            for (y in 0 until height) {
                val gy = min(gridH - 1, y / gridScale)
                val gridRow = gy * gridW
                val rowOff = y * width
                for (x in 0 until width) {
                    val idx = rowOff + x
                    val p = pixels[idx]
                    LabColorMath.rgbToLab((p ushr 16) and 0xFF, (p ushr 8) and 0xFF, p and 0xFF, tmp)
                    val l0 = tmp[0]
                    val gIdx = gridRow + min(gridW - 1, x / gridScale)
                    // Preserve deep blacks and avoid lifting dark pixels into milky gray haze.
                    val blackAnchor = ((l0 - 4f) / 22f).coerceIn(0f, 1f)
                    val claheDelta = (lClaheGrid[gIdx] - lGrid[gIdx]) * claheBlend * blackAnchor
                    var l = (l0 + claheDelta).coerceIn(0f, 100f)

                    if (zeroDceAlpha > 0.01f) {
                        val dceL = LowLightDenoiseStage.zeroDceCurve(l / 100f, zeroDceAlpha, iterations = 3) * 100f
                        l = l + (dceL - l) * blackAnchor
                    }

                    l += evDeltaL
                    val shadowMask = ((52f - l) / 52f).coerceIn(0f, 1f) * blackAnchor
                    val highlightMask = ((l - 48f) / 52f).coerceIn(0f, 1f)
                    l += shadowLift * shadowMask * shadowMask
                    l += highlightRecover * highlightMask * highlightMask
                    l -= dehazeDeepen * ((60f - l) / 60f).coerceIn(0f, 1f)

                    // Gentle S-curve keeping midtones and shadows punchy when enhancement/dehaze is active.
                    val normL = (l / 100f).coerceIn(0f, 1f)
                    val sCurveStrength = ((params.enhancementStrength / 100f) * 0.14f + (params.dehaze / 100f) * 0.08f)
                        .coerceIn(0f, 0.20f)
                    val sCurveDelta = (normL * normL * (3f - 2f * normL) - normL) * 100f * sCurveStrength
                    l = (l + sCurveDelta).coerceIn(0f, 100f)
                    l = (50f + (l - 50f) * contrastFactor).coerceIn(0f, 100f)

                    var a = tmp[1] + shiftA + tintShift + warmthShift * 0.18f
                    var bb = tmp[2] + shiftB + warmthShift
                    val vibScale = LabColorMath.skinSafeVibranceScale(a, bb, vibranceAmt)
                    a *= vibScale * satScale
                    bb *= vibScale * satScale

                    pixels[idx] = LabColorMath.labToRgb(l, a, bb)
                }
            }
        }

        val result = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        result.setPixels(pixels, 0, width, 0, 0, width, height)

        // Use ONNX NAFNet tiled inference when `nafnet_denoise.onnx` is installed;
        // catch Exception, OutOfMemoryError, and UnsatisfiedLinkError cleanly.
        val denoised = if (params.denoise > 0) {
            val nativeResult = try {
                nafnetDenoiser?.denoiseBlockingOrNull(result, params.denoise)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (t: Throwable) {
                fallbackErr = "NAFNet ONNX fallback: ${t.javaClass.simpleName}: ${t.message}"
                null
            }
            val d = if (nativeResult != null) {
                usedDenoiseLabel = "NAFNet ONNX"
                nativeResult
            } else {
                nafnetDenoiser?.lastError?.let { fallbackErr = it }
                LowLightDenoiseStage.applyDenoise(result, params.denoise)
            }
            if (d !== result) result.recycle()
            d
        } else {
            usedDenoiseLabel = if (nafnetDenoiser?.hasInstalledWeights() == true) {
                "NAFNet ONNX"
            } else {
                "Bilateral Fallback"
            }
            result
        }

        onTelemetry?.invoke(
            EnhanceTelemetry(
                colorEngineLabel = usedColorLabel,
                denoiseEngineLabel = usedDenoiseLabel,
                fallbackError = fallbackErr
            )
        )

        var current = if (params.vignette != 0) {
            val withVignette = ImagePreviewPipeline.applyParams(
                denoised,
                EditParams(vignette = params.vignette)
            )
            if (withVignette !== denoised) denoised.recycle()
            withVignette
        } else {
            denoised
        }

        if (params.sharpen > 0) {
            val sharpened = TiledSharpenUpscaler.applyUnsharpMask(
                current,
                (params.sharpen / 100f) * 0.85f
            )
            if (sharpened !== current) current.recycle()
            current = sharpened
        }

        if (params.grain > 0) {
            val grained = applyLuminanceGrain(current, params.grain)
            if (grained !== current) current.recycle()
            current = grained
        }

        return current
    }

    /**
     * Applies subtle, deterministic luminance film grain so previews stay stable across frames.
     */
    private fun applyLuminanceGrain(source: Bitmap, grainAmount: Int): Bitmap {
        val w = source.width
        val h = source.height
        val count = w * h
        val px = IntArray(count)
        source.getPixels(px, 0, w, 0, 0, w, h)
        val strength = (grainAmount / 100f) * 26f

        for (i in 0 until count) {
            // Fast deterministic integer hash (LCG/xor-shift) mapped to [-1f, 1f]
            var hash = (i + 1) * 374761393
            hash = (hash xor (hash ushr 13)) * 1274126177
            hash = hash xor (hash ushr 16)
            val noise = (((hash and 0xFFFF) / 32767.5f) - 1f) * strength

            val c = px[i]
            val r = (((c ushr 16) and 0xFF) + noise).roundToInt().coerceIn(0, 255)
            val g = (((c ushr 8) and 0xFF) + noise).roundToInt().coerceIn(0, 255)
            val b = ((c and 0xFF) + noise).roundToInt().coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(px, 0, w, 0, 0, w, h)
        }
    }

    companion object {
        const val LARGE_IMAGE_THRESHOLD_PX = 1_500_000
    }
}
