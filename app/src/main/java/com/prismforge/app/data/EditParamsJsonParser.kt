package com.prismforge.app.data

import com.prismforge.app.model.EditParams
import org.json.JSONObject

/**
 * Shared strict-JSON schema prompt and parser translating on-device LLM outputs
 * into clamped, non-destructive [EditParams].
 */
object EditParamsJsonParser {

    val SYSTEM_PROMPT: String = """
        You are PrismForge's offline photo adjustment engine.
        Translate the user's plain-language edit request into STRICT RAW JSON only.
        Do not include markdown, explanations, or extra keys.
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
