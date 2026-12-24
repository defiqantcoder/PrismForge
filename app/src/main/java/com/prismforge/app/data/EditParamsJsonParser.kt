package com.prismforge.app.data

import com.prismforge.app.model.EditParams
import org.json.JSONObject

/**
 * Shared strict-JSON schema prompt and parser translating on-device LLM outputs
 * into clamped, non-destructive [EditParams].
 *
 * Keeps image bytes strictly out of LLM prompts; uses restrained text-only few-shot
 * examples so small quantized models produce punchy, non-washed-out slider values.
 */
object EditParamsJsonParser {

    val SYSTEM_PROMPT: String = """
        You are PrismForge's offline photo adjustment engine.
        Translate the user's plain-language edit request into STRICT RAW JSON only.
        Do not include markdown, explanations, or extra keys.
        Keep edits restrained and natural—preserve deep blacks and avoid washed-out shadows.
        Return a single JSON object with these numeric keys and ranges:
        {
          "exposure": float (-2.0 to 2.0),
          "highlights": int (-100 to 100),
          "shadows": int (-100 to 100),
          "contrast": int (-100 to 100),
          "clarity": int (-100 to 100),
          "warmth": int (-100 to 100),
          "dehaze": int (0 to 100),
          "denoise": int (0 to 100),
          "enhancementStrength": int (0 to 100)
        }

        Examples (text-only few-shot guidance):
        Request: "Brighten this dim indoor low-light photo without washing it out"
        {"exposure": 0.25, "highlights": -16, "shadows": 18, "contrast": 14, "clarity": 8, "warmth": 4, "dehaze": 10, "denoise": 22, "enhancementStrength": 45}

        Request: "Cut through the morning haze and give the mountains crisp punch"
        {"exposure": 0.05, "highlights": -22, "shadows": 10, "contrast": 18, "clarity": 16, "warmth": 2, "dehaze": 28, "denoise": 8, "enhancementStrength": 50}

        Request: "Soft natural portrait with warm skin tones and gentle contrast"
        {"exposure": 0.1, "highlights": -14, "shadows": 12, "contrast": 6, "clarity": -6, "warmth": 8, "dehaze": 6, "denoise": 14, "enhancementStrength": 35}
    """.trimIndent()

    fun parseEditParamsJson(rawContent: String, fallback: EditParams): EditParams? {
        val startIdx = rawContent.indexOf('{')
        val endIdx = rawContent.lastIndexOf('}')
        if (startIdx < 0 || endIdx <= startIdx) return null
        val jsonSlice = rawContent.substring(startIdx, endIdx + 1)

        return runCatching {
            val obj = JSONObject(jsonSlice)
            fallback.copy(
                exposure = if (obj.has("exposure")) obj.getDouble("exposure").toFloat() else fallback.exposure,
                highlights = if (obj.has("highlights")) obj.getInt("highlights") else fallback.highlights,
                shadows = if (obj.has("shadows")) obj.getInt("shadows") else fallback.shadows,
                contrast = if (obj.has("contrast")) obj.getInt("contrast") else fallback.contrast,
                clarity = if (obj.has("clarity")) obj.getInt("clarity") else fallback.clarity,
                warmth = if (obj.has("warmth")) obj.getInt("warmth") else fallback.warmth,
                dehaze = if (obj.has("dehaze")) obj.getInt("dehaze") else fallback.dehaze,
                denoise = if (obj.has("denoise")) obj.getInt("denoise") else fallback.denoise,
                enhancementStrength = if (obj.has("enhancementStrength")) {
                    obj.getInt("enhancementStrength")
                } else {
                    fallback.enhancementStrength
                }
            ).clamped()
        }.getOrNull()
    }

    fun paramsToJson(params: EditParams): String = JSONObject().apply {
        put("exposure", params.exposure.toDouble())
        put("highlights", params.highlights)
        put("shadows", params.shadows)
        put("contrast", params.contrast)
        put("clarity", params.clarity)
        put("warmth", params.warmth)
        put("dehaze", params.dehaze)
        put("denoise", params.denoise)
        put("enhancementStrength", params.enhancementStrength)
    }.toString()
}
