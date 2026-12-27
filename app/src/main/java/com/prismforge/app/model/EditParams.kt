package com.prismforge.app.model

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Immutable, non-destructive edit state matching ARCHITECTURE.md.
 *
 * Core pipeline parameters:
 *  - exposure: -2.0f .. +2.0f EV
 *  - highlights: -100 .. +100
 *  - shadows: -100 .. +100
 *  - contrast: -100 .. +100
 *  - clarity: -100 .. +100
 *  - warmth: -100 .. +100
 *  - dehaze: 0 .. 100
 *  - denoise: 0 .. 100
 *  - enhancementStrength: 0 .. 100
 */
@Immutable
data class EditParams(
    val exposure: Float = 0f,
    val highlights: Int = 0,
    val shadows: Int = 0,
    val contrast: Int = 0,
    val clarity: Int = 0,
    val warmth: Int = 0,
    val dehaze: Int = 0,
    val denoise: Int = 0,
    val enhancementStrength: Int = 0,
    // Secondary controls for Adjust sub-tabs (Color, Detail, Effects, Optics)
    val tint: Int = 0,
    val vibrance: Int = 0,
    val saturation: Int = 0,
    val sharpen: Int = 0,
    val vignette: Int = 0,
    val grain: Int = 0,
    val chromaticAberration: Int = 0,
    val distortion: Int = 0
) {
    fun clamped(): EditParams = copy(
        exposure = exposure.coerceIn(-2.0f, 2.0f),
        highlights = highlights.coerceIn(-100, 100),
        shadows = shadows.coerceIn(-100, 100),
        contrast = contrast.coerceIn(-100, 100),
        clarity = clarity.coerceIn(-100, 100),
        warmth = warmth.coerceIn(-100, 100),
        dehaze = dehaze.coerceIn(0, 100),
        denoise = denoise.coerceIn(0, 100),
        enhancementStrength = enhancementStrength.coerceIn(0, 100),
        tint = tint.coerceIn(-100, 100),
        vibrance = vibrance.coerceIn(-100, 100),
        saturation = saturation.coerceIn(-100, 100),
        sharpen = sharpen.coerceIn(0, 100),
        vignette = vignette.coerceIn(-100, 100),
        grain = grain.coerceIn(0, 100),
        chromaticAberration = chromaticAberration.coerceIn(0, 100),
        distortion = distortion.coerceIn(-100, 100)
    )

    val isDefault: Boolean
        get() = this == Default

    fun summaryLine(): String {
        val parts = mutableListOf<String>()
        if (exposure != 0f) parts += "exposure ${formatEv(exposure)}"
        if (shadows != 0) parts += "shadows ${formatSigned(shadows)}"
        if (highlights != 0) parts += "highlights ${formatSigned(highlights)}"
        if (contrast != 0) parts += "contrast ${formatSigned(contrast)}"
        if (clarity != 0) parts += "clarity ${formatSigned(clarity)}"
        if (warmth != 0) parts += "warmth ${formatSigned(warmth)}"
        if (dehaze > 0) parts += "dehaze +$dehaze"
        if (denoise > 0) parts += "denoise +$denoise"
        return if (parts.isEmpty()) "unmodified source" else parts.take(3).joinToString(" • ")
    }

    fun compactReadout(): String {
        return "${formatEv(exposure)} EV • SH ${formatSigned(shadows)}"
    }

    /**
     * Applies an Auto Enhance strength (0..100) by scaling [AutoEnhancePreset],
     * matching the editor slider behavior across screens and batch edits.
     */
    fun applyAutoEnhanceStrength(strength: Int): EditParams {
        val clamped = strength.coerceIn(0, 100)
        if (clamped == 0) {
            return copy(
                enhancementStrength = 0,
                exposure = 0f,
                highlights = 0,
                shadows = 0,
                contrast = 0,
                clarity = 0,
                warmth = 0,
                dehaze = 0,
                denoise = 0,
                vibrance = 0
            )
        }
        val ratio = clamped / AutoEnhancePreset.enhancementStrength.toFloat()
        return copy(
            enhancementStrength = clamped,
            exposure = (AutoEnhancePreset.exposure * ratio).coerceIn(0f, 1.0f),
            highlights = (AutoEnhancePreset.highlights * ratio).roundToInt().coerceIn(-60, 0),
            shadows = (AutoEnhancePreset.shadows * ratio).roundToInt().coerceIn(0, 60),
            contrast = (AutoEnhancePreset.contrast * ratio).roundToInt().coerceIn(0, 45),
            clarity = (AutoEnhancePreset.clarity * ratio).roundToInt().coerceIn(0, 45),
            warmth = (AutoEnhancePreset.warmth * ratio).roundToInt().coerceIn(0, 30),
            dehaze = (AutoEnhancePreset.dehaze * ratio).roundToInt().coerceIn(0, 50),
            denoise = (AutoEnhancePreset.denoise * ratio).roundToInt().coerceIn(0, 40),
            vibrance = (AutoEnhancePreset.vibrance * ratio).roundToInt().coerceIn(0, 40)
        )
    }

    companion object {
        const val STARTUP_AUTO_ENHANCE_STRENGTH = 75

        val Default = EditParams()

        /** Balanced offline preset approximating punchy Auto-Enhance without washing out shadows. */
        val AutoEnhancePreset = EditParams(
            exposure = 0.12f,
            highlights = -18,
            shadows = 14,
            contrast = 16,
            clarity = 14,
            warmth = 6,
            dehaze = 18,
            denoise = 10,
            enhancementStrength = 55,
            vibrance = 14
        )

        /** Default Auto Enhance parameters scaled to [strength] (0..100). */
        fun autoEnhanceAtStrength(strength: Int = STARTUP_AUTO_ENHANCE_STRENGTH): EditParams =
            Default.applyAutoEnhanceStrength(strength)

        /** Initial Auto Enhance state used on app startup (75%). */
        val StartupAutoEnhance = autoEnhanceAtStrength(STARTUP_AUTO_ENHANCE_STRENGTH)

        fun formatEv(value: Float): String {
            val rounded = (value * 100f).roundToInt() / 100f
            return if (rounded > 0f) {
                String.format(Locale.US, "+%.2f", rounded)
            } else {
                String.format(Locale.US, "%.2f", rounded)
            }
        }

        fun formatSigned(value: Int): String = if (value > 0) "+$value" else value.toString()
    }
}
