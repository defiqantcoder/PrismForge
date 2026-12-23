package com.prismforge.app.data

import com.prismforge.app.model.EditParams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.util.concurrent.TimeUnit

sealed class PocketPalResult {
    data class Success(
        val params: EditParams,
        val latencyMs: Long,
        val rawJson: String
    ) : PocketPalResult()

    data class Failure(
        val message: String,
        val isUnreachable: Boolean = true
    ) : PocketPalResult()
}

data class PocketPalPingResult(
    val isConnected: Boolean,
    val modelName: String?,
    val latencyMs: Long,
    val error: String? = null
)

/**
 * Strictly loopback-only HTTP client for PocketPal AI's OpenAI-compatible local server.
 *
 * Security guarantee:
 * - Rejects any non-loopback host (only 127.0.0.1 and localhost are allowed).
 * - Paired with res/xml/network_security_config.xml blocking all other cleartext traffic.
 */
class PocketPalClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val systemPrompt = """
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

    suspend fun ping(baseUrl: String): PocketPalPingResult = withContext(Dispatchers.IO) {
        val normalized = normalizeAndValidateLoopback(baseUrl)
            ?: return@withContext PocketPalPingResult(
                isConnected = false,
                modelName = null,
                latencyMs = 0L,
                error = "Only local loopback addresses (127.0.0.1 or localhost) are allowed."
            )

        val start = System.currentTimeMillis()
        try {
            val request = Request.Builder()
                .url("$normalized/models")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - start
                if (!response.isSuccessful) {
                    return@withContext PocketPalPingResult(
                        isConnected = false,
                        modelName = null,
                        latencyMs = elapsed,
                        error = "Local server returned HTTP ${response.code}"
                    )
                }

                val body = response.body?.string().orEmpty()
                val modelId = parseFirstModelId(body)
                PocketPalPingResult(
                    isConnected = true,
                    modelName = modelId,
                    latencyMs = elapsed
                )
            }
        } catch (e: Exception) {
            PocketPalPingResult(
                isConnected = false,
                modelName = null,
                latencyMs = System.currentTimeMillis() - start,
                error = e.message ?: "Could not reach local PocketPal server."
            )
        }
    }

    suspend fun requestAdjustments(
        baseUrl: String,
        prompt: String,
        currentParams: EditParams,
        modelName: String
    ): PocketPalResult = withContext(Dispatchers.IO) {
        val normalized = normalizeAndValidateLoopback(baseUrl)
            ?: return@withContext PocketPalResult.Failure(
                message = "Only 127.0.0.1 / localhost endpoints are permitted for privacy.",
                isUnreachable = false
            )

        val start = System.currentTimeMillis()
        val payload = JSONObject().apply {
            if (modelName.isNotBlank()) put("model", modelName)
            put("temperature", 0.2)
            put("max_tokens", 220)
            put(
                "messages",
                JSONArray().apply {
                    put(
                        JSONObject().apply {
                            put("role", "system")
                            put("content", systemPrompt)
                        }
                    )
                    put(
                        JSONObject().apply {
                            put("role", "user")
                            put(
                                "content",
                                "Current params: ${paramsToJson(currentParams)}\nRequest: $prompt"
                            )
                        }
                    )
                }
            )
        }

        val request = Request.Builder()
            .url("$normalized/chat/completions")
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        try {
            client.newCall(request).execute().use { response ->
                val elapsed = System.currentTimeMillis() - start
                if (!response.isSuccessful) {
                    return@withContext PocketPalResult.Failure(
                        message = "PocketPal returned HTTP ${response.code}. Falling back to offline controls.",
                        isUnreachable = true
                    )
                }

                val responseBody = response.body?.string().orEmpty()
                val content = extractMessageContent(responseBody)
                val parsed = parseEditParamsJson(content, currentParams)
                    ?: return@withContext PocketPalResult.Failure(
                        message = "Local model did not return valid JSON parameters.",
                        isUnreachable = false
                    )

                PocketPalResult.Success(
                    params = parsed.clamped(),
                    latencyMs = elapsed,
                    rawJson = content
                )
            }
        } catch (e: Exception) {
            PocketPalResult.Failure(
                message = "Could not reach local server at ${extractHostPort(normalized)}.",
                isUnreachable = true
            )
        }
    }

    fun isLoopbackUrl(url: String): Boolean = normalizeAndValidateLoopback(url) != null

    private fun normalizeAndValidateLoopback(rawUrl: String): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "http" && scheme != "https") return null
        val host = uri.host?.lowercase() ?: return null
        if (host != "127.0.0.1" && host != "localhost" && host != "::1" && host != "[::1]") return null
        return trimmed
    }

    private fun extractHostPort(normalizedUrl: String): String {
        val uri = runCatching { URI(normalizedUrl) }.getOrNull() ?: return "127.0.0.1:8080"
        return if (uri.port > 0) "${uri.host}:${uri.port}" else uri.host.orEmpty()
    }

    private fun parseFirstModelId(body: String): String? = runCatching {
        val root = JSONObject(body)
        val data = root.optJSONArray("data") ?: return@runCatching null
        if (data.length() > 0) data.getJSONObject(0).optString("id").takeIf { it.isNotBlank() } else null
    }.getOrNull()

    private fun extractMessageContent(responseBody: String): String {
        val root = JSONObject(responseBody)
        val choices = root.optJSONArray("choices") ?: return responseBody
        if (choices.length() == 0) return responseBody
        return choices.getJSONObject(0)
            .optJSONObject("message")
            ?.optString("content")
            .orEmpty()
    }

    internal fun parseEditParamsJson(rawContent: String, fallback: EditParams): EditParams? {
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

    private fun paramsToJson(params: EditParams): String = JSONObject().apply {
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
