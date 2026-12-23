package com.prismforge.app.data

import android.util.Log
import androidx.compose.runtime.Immutable
import com.prismforge.app.pipeline.LocalModelRegistry
import com.prismforge.app.pipeline.ModelManifestEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.ConnectionSpec
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

enum class HfFormatFilter(val label: String, val apiFilter: String?) {
    ALL("All", null),
    LITERTLM("LLM (.litertlm)", "litertlm"),
    ONNX("ONNX", "onnx"),
    TFLITE("TFLite", "tflite")
}

@Immutable
data class HfModelRepo(
    val id: String,
    val author: String,
    val modelName: String,
    val downloads: Long,
    val likes: Long = 0L,
    val isGated: Boolean = false
)

@Immutable
data class HfModelFile(
    val rfilename: String,
    val sizeBytes: Long? = null
)

sealed class HfVerifyResult {
    data class Success(val username: String) : HfVerifyResult()
    data class Failure(val message: String) : HfVerifyResult()
}

sealed class HfDownloadResult {
    data class Success(
        val file: File,
        val bytesWritten: Long,
        val sha256Prefix: String
    ) : HfDownloadResult()
    data class Failure(val message: String) : HfDownloadResult()
}

/**
 * Strictly opt-in HTTPS-only Hugging Face Hub client used exclusively from Settings when
 * the user explicitly taps **Verify Token**, **Browse HF**, or **Download**.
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
        val host = url.host.lowercase()
        if (!url.isHttps || !isAllowedHost(host)) {
            Log.d(LOG_TAG, "Blocked redirect/request host=$host https=${url.isHttps}")
            throw SecurityException("Blocked non-allowlisted host: ${url.host}")
        }
        Log.d(LOG_TAG, "Request host=$host path=${url.encodedPath}")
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

    suspend fun searchModels(
        query: String,
        token: String?,
        filter: HfFormatFilter = HfFormatFilter.ALL
    ): Result<List<HfModelRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedQuery = query.trim()
            val urlBuilder = API_MODELS_BASE.toHttpUrl().newBuilder()
                .addQueryParameter("sort", "downloads")
                .addQueryParameter("direction", "-1")
                .addQueryParameter("limit", "15")

            if (trimmedQuery.isNotEmpty()) {
                urlBuilder.addQueryParameter("search", trimmedQuery)
            }
            if (filter.apiFilter != null) {
                urlBuilder.addQueryParameter("filter", filter.apiFilter)
            }

            val reqBuilder = Request.Builder()
                .url(urlBuilder.build())
                .get()
            if (!token.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${token.trim()}")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Hugging Face search failed (HTTP ${response.code}).")
                }
                parseSearchResults(response.body.string())
            }
        }
    }

    suspend fun listModelFiles(
        repoId: String,
        token: String?
    ): Result<List<HfModelFile>> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanRepoId = repoId.trim().trim('/')
            require(isValidRepoId(cleanRepoId)) { "Invalid repository id: $repoId" }

            val urlBuilder = API_MODELS_BASE.toHttpUrl().newBuilder()
            cleanRepoId.split('/').forEach { segment ->
                urlBuilder.addPathSegment(segment)
            }
            urlBuilder.addQueryParameter("blobs", "true")

            val reqBuilder = Request.Builder()
                .url(urlBuilder.build())
                .get()
            if (!token.isNullOrBlank()) {
                reqBuilder.header("Authorization", "Bearer ${token.trim()}")
            }

            client.newCall(reqBuilder.build()).execute().use { response ->
                if (!response.isSuccessful) {
                    val hint = if (response.code == 401 || response.code == 403) {
                        " (Check your HF token or accept the repo license)"
                    } else ""
                    error("Could not list model files (HTTP ${response.code})$hint.")
                }
                parseModelFiles(response.body.string())
            }
        }
    }

    suspend fun downloadModel(
        url: String,
        modelId: String,
        modelsDir: File,
        token: String?,
        repoId: String = "",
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
        Log.d(LOG_TAG, "Starting download modelId=$modelId url=$trimmedUrl")

        val requestBuilder = Request.Builder()
            .url(trimmedUrl)
            .get()
        if (!token.isNullOrBlank()) {
            requestBuilder.header("Authorization", "Bearer ${token.trim()}")
        }

        try {
            client.newCall(requestBuilder.build()).execute().use { response ->
                val contentLength = response.header("Content-Length") ?: "-1"
                Log.d(LOG_TAG, "HTTP ${response.code} modelId=$modelId contentLength=$contentLength finalHost=${response.request.url.host}")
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
                        "Server returned an HTML page instead of a model binary."
                    )
                }

                val body = response.body
                val totalBytes = body.contentLength()
                var bytesReadTotal = 0L
                var checkedMagic = false
                val digest = MessageDigest.getInstance("SHA-256")

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_BYTES)
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            if (read == 0) continue

                            if (!checkedMagic && (bytesReadTotal + read) >= 8) {
                                checkedMagic = true
                                val head = String(buffer, 0, minOf(read, 64), Charsets.UTF_8).trimStart().lowercase()
                                if (head.startsWith("<!doctype") || head.startsWith("<html") || head.startsWith("{\"error\"")) {
                                    throw IllegalStateException(
                                        "Downloaded payload looks like HTML/JSON rather than a model binary."
                                    )
                                }
                            }

                            digest.update(buffer, 0, read)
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

                val headerErr = LocalModelRegistry.validateModelHeader(tempFile, spec.fileName)
                if (headerErr != null) {
                    tempFile.delete()
                    return@withContext HfDownloadResult.Failure("Download verification failed: $headerErr")
                }

                if (destFile.exists()) destFile.delete()
                if (!tempFile.renameTo(destFile)) {
                    tempFile.copyTo(destFile, overwrite = true)
                    tempFile.delete()
                }
                val shaPrefix = digest.digest().take(4).joinToString("") { "%02x".format(it) }
                Log.d(LOG_TAG, "Download success modelId=$modelId file=${destFile.name} bytes=$bytesReadTotal sha=$shaPrefix")
                LocalModelRegistry.saveManifestEntry(
                    modelsDir,
                    ModelManifestEntry(
                        slotId = spec.id,
                        repoId = repoId,
                        fileName = spec.fileName,
                        bytesDownloaded = bytesReadTotal,
                        sha256Prefix = shaPrefix,
                        downloadedAtEpochMs = System.currentTimeMillis()
                    )
                )
                HfDownloadResult.Success(destFile, bytesReadTotal, shaPrefix)
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            tempFile.delete()
            Log.d(LOG_TAG, "Download cancelled modelId=$modelId")
            throw e
        } catch (e: SecurityException) {
            tempFile.delete()
            Log.d(LOG_TAG, "Download blocked modelId=$modelId error=${e.message}")
            HfDownloadResult.Failure(e.message ?: "Blocked non-allowlisted redirect host.")
        } catch (e: Exception) {
            tempFile.delete()
            Log.d(LOG_TAG, "Download failed modelId=$modelId error=${e.javaClass.simpleName}: ${e.message}")
            HfDownloadResult.Failure(e.message ?: "Model download failed.")
        }
    }

    internal fun parseUsername(rawJson: String): String? = runCatching {
        val obj = JSONObject(rawJson)
        obj.optString("name").takeIf { it.isNotBlank() }
            ?: obj.optString("fullname").takeIf { it.isNotBlank() }
    }.getOrNull()

    internal fun parseSearchResults(rawJson: String): List<HfModelRepo> {
        val array = JSONArray(rawJson)
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() }
                    ?: obj.optString("modelId").takeIf { it.isNotBlank() }
                    ?: continue
                val author = obj.optString("author").takeIf { it.isNotBlank() }
                    ?: id.substringBefore('/', "")
                val name = id.substringAfter('/', id)
                val gatedValue = obj.opt("gated")
                val isGated = gatedValue == true || (gatedValue is String && gatedValue != "false" && gatedValue.isNotBlank())

                add(
                    HfModelRepo(
                        id = id,
                        author = author,
                        modelName = name,
                        downloads = obj.optLong("downloads", 0L),
                        likes = obj.optLong("likes", 0L),
                        isGated = isGated
                    )
                )
            }
        }
    }

    internal fun parseModelFiles(rawJson: String): List<HfModelFile> {
        val root = JSONObject(rawJson)
        val siblings = root.optJSONArray("siblings") ?: return emptyList()
        return buildList {
            for (i in 0 until siblings.length()) {
                val obj = siblings.optJSONObject(i) ?: continue
                val filename = obj.optString("rfilename")
                if (filename.isBlank()) continue
                val lower = filename.lowercase()
                if (!lower.endsWith(".onnx") && !lower.endsWith(".tflite") && !lower.endsWith(".litertlm")) continue

                val directSize = if (obj.has("size") && !obj.isNull("size")) obj.optLong("size", -1L) else -1L
                val lfsSize = obj.optJSONObject("lfs")?.optLong("size", -1L) ?: -1L
                val resolvedSize = when {
                    directSize > 0L -> directSize
                    lfsSize > 0L -> lfsSize
                    else -> null
                }

                add(HfModelFile(rfilename = filename, sizeBytes = resolvedSize))
            }
        }.sortedBy { it.rfilename.lowercase() }
    }

    companion object {
        private const val LOG_TAG = "PrismForgeHF"
        private const val WHOAMI_ENDPOINT = "https://huggingface.co/api/whoami-v2"
        private const val API_MODELS_BASE = "https://huggingface.co/api/models"
        private const val DEFAULT_BUFFER_BYTES = 32 * 1024

        fun isAllowedHost(rawHost: String): Boolean {
            val host = rawHost.trim().lowercase().trimEnd('.')
            if (host.isEmpty()) return false
            return host == "huggingface.co" ||
                host == "hf.co" ||
                host.endsWith(".huggingface.co") ||
                host.endsWith(".hf.co") ||
                host.endsWith(".amazonaws.com")
        }

        fun isValidRepoId(repoId: String): Boolean {
            val parts = repoId.split('/')
            return parts.size in 1..2 && parts.all { part ->
                part.isNotBlank() && part != "." && part != ".." && !part.contains('\\')
            }
        }

        fun buildResolveUrl(repoId: String, rfilename: String): String {
            val cleanRepo = repoId.trim().trim('/')
            val cleanFile = rfilename.trim().trimStart('/')
            require(isValidRepoId(cleanRepo)) { "Invalid repoId: $repoId" }
            require(cleanFile.isNotEmpty() && !cleanFile.contains("..")) { "Invalid filename: $rfilename" }

            val builder = "https://huggingface.co".toHttpUrl().newBuilder()
            cleanRepo.split('/').forEach { builder.addPathSegment(it) }
            builder.addPathSegment("resolve")
            builder.addPathSegment("main")
            cleanFile.split('/').forEach { builder.addPathSegment(it) }
            builder.addQueryParameter("download", "true")
            return builder.build().toString()
        }

        fun isAllowedDownloadUrl(rawUrl: String): Boolean {
            val trimmed = rawUrl.trim()
            if (trimmed.isEmpty()) return false
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "https") return false
            val host = uri.host?.lowercase() ?: return false
            return isAllowedHost(host)
        }
    }
}
