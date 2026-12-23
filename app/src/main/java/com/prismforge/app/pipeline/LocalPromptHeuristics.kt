package com.prismforge.app.pipeline

import com.prismforge.app.model.EditParams
import java.util.Locale

/**
 * Instant, zero-model offline prompt interpreter so plain-language adjustments work
 * immediately before the user downloads a `.litertlm` model into `filesDir/models/`.
 */
object LocalPromptHeuristics {

    fun interpret(prompt: String, current: EditParams): EditParams {
        val text = prompt.trim().lowercase(Locale.US)
        if (text.isEmpty()) return current

        if (containsAny(text, "reset", "original", "unmodified", "clear edits")) {
            return EditParams.Default
        }

        var exposure = current.exposure
        var highlights = current.highlights
        var shadows = current.shadows
        var contrast = current.contrast
        var clarity = current.clarity
        var warmth = current.warmth
        var dehaze = current.dehaze
        var denoise = current.denoise
        var strength = current.enhancementStrength
        var vibrance = current.vibrance
        var saturation = current.saturation

        var matched = false

        if (containsAny(text, "golden", "sunset", "warm", "cozy", "amber")) {
            warmth += 20
            highlights -= 14
            vibrance += 10
            matched = true
        }
        if (containsAny(text, "cool", "cold", "blue", "crisp winter", "icy")) {
            warmth -= 20
            dehaze += 8
            matched = true
        }
        if (containsAny(text, "bright", "lighter", "lift", "expose")) {
            exposure += 0.30f
            shadows += 16
            matched = true
        }
        if (containsAny(text, "dark", "moody", "dim", "dramatic", "deep shadow")) {
            exposure -= 0.18f
            contrast += 20
            shadows -= 10
            highlights -= 15
            matched = true
        }
        if (containsAny(text, "shadow", "foreground", "rock", "underexposed", "dark area")) {
            shadows += 24
            clarity += 12
            matched = true
        }
        if (containsAny(text, "highlight", "sky", "blow", "glare", "clouds")) {
            highlights -= 28
            dehaze += 12
            matched = true
        }
        if (containsAny(text, "dehaze", "haze", "fog", "mist", "punch", "pop", "contrast")) {
            dehaze += 22
            contrast += 14
            clarity += 10
            matched = true
        }
        if (containsAny(text, "sharp", "crisp", "detail", "texture", "clarity")) {
            clarity += 20
            contrast += 8
            matched = true
        }
        if (containsAny(text, "denoise", "noise", "grain", "smooth", "clean", "night", "low light")) {
            denoise += 28
            shadows += 14
            matched = true
        }
        if (containsAny(text, "vibrant", "color", "colorful", "vivid", "rich")) {
            vibrance += 22
            saturation += 6
            matched = true
        }
        if (containsAny(text, "muted", "desaturate", "soft", "pastel", "matte")) {
            saturation -= 18
            contrast -= 10
            matched = true
        }
        if (containsAny(text, "black and white", "b&w", "monochrome", "grayscale")) {
            saturation = -100
            contrast += 18
            clarity += 12
            matched = true
        }
        if (containsAny(text, "portrait", "skin", "face")) {
            highlights -= 10
            shadows += 10
            warmth += 6
            clarity -= 6
            denoise += 12
            matched = true
        }

        if (!matched) {
            // Balanced mild enhancement when phrasing isn't recognized by keywords
            strength = maxOf(strength, 55)
            contrast += 8
            clarity += 8
            dehaze += 12
            highlights -= 10
            shadows += 10
        } else if (strength == 0) {
            strength = 35
        }

        return current.copy(
            exposure = exposure,
            highlights = highlights,
            shadows = shadows,
            contrast = contrast,
            clarity = clarity,
            warmth = warmth,
            dehaze = dehaze,
            denoise = denoise,
            enhancementStrength = strength,
            vibrance = vibrance,
            saturation = saturation
        ).clamped()
    }

    private fun containsAny(text: String, vararg terms: String): Boolean =
        terms.any { text.contains(it) }
}
