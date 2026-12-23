package com.prismforge.app.data

import com.prismforge.app.pipeline.LocalModelRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

sealed class HfVerifyResult {
    data class Success(val username: String) : HfVerifyResult()
    data class Failure(val message: String) : HfVerifyResult()
}

sealed class HfDownloadResult {
    data class Success(val file: File, val bytesWritten: Long) : HfDownloadResult()
    data class Failure(val message: String) : HfDownloadResult()
}

/**
 * Strictly opt-in HTTPS-only Hugging Face Hub client used exclusively from Settings when
 * the user explicitly taps **Verify Token** or **Download**.
 *
 * Security guarantees:
 * - Enforces HTTPS (`ConnectionSpec.MODERN_TLS`).
 * - Validates every request and redirect hop against [ALLOWED_HOSTS].
 * - Streams model files atomically via `.tmp` inside `filesDir/models/` and rejects HTML pages.
 * - Never logs tokens or Authorization headers.
 */
class HuggingFaceModelClient {

    private val allowlistInterceptor = Interceptor { chain ->
        val req = chain.request()
        val url = req.url
        if (!url.isHttps || url.host.lowercase() !in ALLOWED_HOSTS) {
            throw SecurityException("Blocked non-allowlisted host: ${url.host}")
        }
        chain.proceed(req)
    }

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
        .addNetworkInterceptor(allowlistInterceptor)
        .followRedirects(true)
        .followSslRedirects(true)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun verifyToken(token: String): HfVerifyResult = withContext(Dispatchers.IO) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            return@withContext HfVerifyResult.Failure("Enter a Hugging Face token first.")
        }

        val request = Request.Builder()
            .url(WHOAMI_ENDPOINT)
            .header("Authorization", "Bearer $trimmed")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401 -> "Invalid or expired Hugging Face token (HTTP 401)."
                        403 -> "Token lacks required permissions (HTTP 403)."
                        else -> "Verification failed (HTTP ${response.code})."
                    }
                    return@withContext HfVerifyResult.Failure(msg)
                }

                val body = response.body.string()
                val username = parseUsername(body)
                    ?: return@withContext HfVerifyResult.Failure("Unexpected response from Hugging Face.")
                HfVerifyResult.Success(username)
            }
        } catch (e: SecurityException) {
            HfVerifyResult.Failure(e.message ?: "Blocked by host allowlist.")
        } catch (e: Exception) {
            HfVerifyResult.Failure("Could not reach Hugging Face. Check your connection.")
        }
    }

    suspend fun downloadModel(
        url: String,
        modelId: String,
        modelsDir: File,
        token: String?,
        onProgress: (bytesRead: Long, totalBytes: Long) -> Unit
    ): HfDownloadResult = withContext(Dispatchers.IO) {
        val trimmedUrl = url.trim()
        if (!isAllowedDownloadUrl(trimmedUrl)) {
            return@withContext HfDownloadResult.Failure(
                "Only HTTPS URLs on huggingface.co or official HF CDN hosts are permitted."
            )
        }

        val spec = LocalModelRegistry.supportedModels.firstOrNull { it.id == modelId }
            ?: return@withContext HfDownloadResult.Failure("Unknown model id: $modelId")

        modelsDir.mkdirs()
        val tempFile = File(modelsDir, "${spec.fileName}.tmp")
        val destFile = File(modelsDir, spec.fileName)

        val requestBuilder = Request.Builder()
            .url(trimmedUrl)
            .get()
        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer ${token.trim()}")
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401, 403 -> "Access denied (HTTP ${response.code}). Check your HF token & repo license."
                        404 -> "Model file not found at that URL (HTTP 404)."
                        else -> "Download failed (HTTP ${response.code})."
                    }
                    return@withContext HfDownloadResult.Failure(msg)
                }

                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html")) {
                    return@withContext HfDownloadResult.Failure(
                        "Server returned an HTML page instead of a model binary. Use the direct /resolve/main/ URL."
                    )
                }

                val body = response.body
                val totalBytes = body.contentLength()
                var bytesReadTotal = 0L
                var checkedMagic = false

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_BYTES)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (read == 0) continue

                            if (!checkedMagic) {
                                checkedMagic = true
                                val head = String(buffer, 0, minOf(read, 64), Charsets.UTF_8).trimStart().lowercase()
                                if (head.startsWith("<!doctype") || head.startsWith("<html")) {
                                    throw IllegalStateException(
                                        "Downloaded payload looks like HTML rather than a model file."
                                    )
                                }
                            }

                            output.write(buffer, 0, read)
                            bytesReadTotal += read
                            onProgress(bytesReadTotal, totalBytes)
                        }
                    }
                }

                if (bytesReadTotal <= 0L) {
                    tempFile.delete()
                    return@withContext HfDownloadResult.Failure("Downloaded file was empty.")
                }

                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }
                HfDownloadResult.Success(destFile, bytesReadTotal)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: SecurityException) {
            tempFile.delete()
            HfDownloadResult.Failure(e.message ?: "Blocked non-allowlisted redirect host.")
        } catch (e: Exception) {
            tempFile.delete()
            HfDownloadResult.Failure(e.message ?: "Model download failed.")
        }
    }

    internal fun parseUsername(rawJson: String): String? = runCatching {
        val obj = JSONObject(rawJson)
        obj.optString("name").takeIf { it.isNotBlank() }
            ?: obj.optString("fullname").takeIf { it.isNotBlank() }
    }.getOrNull()

    companion object {
        private const val WHOAMI_ENDPOINT = "https://huggingface.co/api/whoami-v2"
        private const val DEFAULT_BUFFER_BYTES = 32 * 1024

        val ALLOWED_HOSTS: Set<String> = setOf(
            "huggingface.co",
            "cdn-lfs.huggingface.co",
            "cdn-lfs-us-1.huggingface.co",
            "hf.co",
            "cas-bridge.xethub.hf.co"
        )

        fun isAllowedDownloadUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return false
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "https") return false
            val host = uri.host?.lowercase() ?: return false
            return host in ALLOWED_HOSTS
        }
    }
}
