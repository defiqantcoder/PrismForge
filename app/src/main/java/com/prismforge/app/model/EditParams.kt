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

    companion object {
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
