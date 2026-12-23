package com.prismforge.app.pipeline

import android.content.Context
import android.net.Uri
import com.prismforge.app.data.HfFormatFilter
import com.prismforge.app.model.LocalModelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

data class ModelSpec(
    val id: String,
    val name: String,
    val fileName: String,
    val runtime: String,
    val approxSizeLabel: String,
    val defaultHfQuery: String,
    val defaultHfFilter: HfFormatFilter,
    val recommendedRepoId: String,
    val recommendedFileName: String
)

data class RecommendedModel(
    val displayName: String,
    val targetSlotId: String,
    val slotBadge: String,
    val repoId: String,
    val fileName: String,
    val downloadUrl: String,
    val sizeHint: String,
    val runtimeLabel: String,
    val tileHint: String,
    val description: String,
    val isGated: Boolean = false,
    val quantLabel: String = ""
)

data class ModelManifestEntry(
    val slotId: String,
    val repoId: String,
    val fileName: String,
    val bytesDownloaded: Long,
    val sha256Prefix: String,
    val downloadedAtEpochMs: Long
)

data class ModelVerifyResult(
    val isValid: Boolean,
    val message: String,
    val sha256Prefix: String? = null
)

/**
 * Inspects app assets (`assets/models/`) and app-private storage (`filesDir/models/`)
 * for locally installed ONNX / LiteRT model weights. Never fetches from the network.
 */
object LocalModelRegistry {

    const val ASSETS_MODELS_DIR = "models"
    const val MANIFEST_FILE_NAME = "models_manifest.json"
    const val MIN_MODEL_BYTES = 100L * 1024L // Reject tiny ONNX HTML/redirect stubs (< 100 KB)
    const val MIN_TFLITE_BYTES = 16L * 1024L // Compact LiteRT FlatBuffer models (magic verified)
    const val MIN_LITERTLM_BYTES = 10L * 1024L * 1024L // Reject incomplete LiteRT-LM bundles (< 10 MB)

    val supportedModels: List<ModelSpec> = listOf(
        ModelSpec(
            id = "prompt_llm",
            name = "Built-In Prompt AI (LLM)",
            fileName = "prompt_llm.litertlm",
            runtime = "LiteRT-LM",
            approxSizeLabel = "~328 MB",
            defaultHfQuery = "litertlm",
            defaultHfFilter = HfFormatFilter.LITERTLM,
            recommendedRepoId = "litert-community/Qwen3-0.6B",
            recommendedFileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm"
        ),
        ModelSpec(
            id = "zero_dce",
            name = "Zero-DCE (Low-Light)",
            fileName = "zero_dce.tflite",
            runtime = "LiteRT",
            approxSizeLabel = "12.4 MB",
            defaultHfQuery = "zero-dce litert",
            defaultHfFilter = HfFormatFilter.ALL,
            recommendedRepoId = "mlboydaisuke/zero-dce-litert",
            recommendedFileName = "zerodce_512.tflite"
        ),
        ModelSpec(
            id = "nafnet",
            name = "NAFNet (Denoise)",
            fileName = "nafnet_denoise.onnx",
            runtime = "ONNX",
            approxSizeLabel = "28.1 MB",
            defaultHfQuery = "nafnet onnx",
            defaultHfFilter = HfFormatFilter.ALL,
            recommendedRepoId = "kurzemnieks/nafnet-gopro-onnx",
            recommendedFileName = "nafnet_gopro_width64.onnx"
        ),
        ModelSpec(
            id = "realesrgan_fast",
            name = "Real-ESRGAN Fast (2x)",
            fileName = "realesrgan_fast_x2.onnx",
            runtime = "ONNX",
            approxSizeLabel = "16.8 MB",
            defaultHfQuery = "realesrgan onnx",
            defaultHfFilter = HfFormatFilter.ALL,
            recommendedRepoId = "Heliosoph/realesrgan-onnx",
            recommendedFileName = "realesr-general-x4v3.onnx"
        ),
        ModelSpec(
            id = "realesrgan_v4",
            name = "Real-ESRGAN v4 (4x)",
            fileName = "realesrgan_x4.onnx",
            runtime = "ONNX",
            approxSizeLabel = "64.0 MB",
            defaultHfQuery = "realesrgan x4plus",
            defaultHfFilter = HfFormatFilter.ALL,
            recommendedRepoId = "othytenk/realesrgan-x4plus",
            recommendedFileName = "realesrgan_x4plus_fp16.onnx"
        )
    )

    val recommendedModels: List<RecommendedModel> = listOf(
        RecommendedModel(
            displayName = "Qwen3 0.6B (Fast Built-In Prompt AI)",
            targetSlotId = "prompt_llm",
            slotBadge = "LLM",
            repoId = "litert-community/Qwen3-0.6B",
            fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm?download=true",
            sizeHint = "~328 MB",
            runtimeLabel = "LiteRT-LM",
            tileHint = "GPU/CPU • thinking off",
            description = "Fast, lightweight on-device LLM that converts plain-language photo edit prompts into exact adjustment sliders completely offline.",
            isGated = false,
            quantLabel = "INT4 • GPU Ops"
        ),
        RecommendedModel(
            displayName = "Qwen2.5 1.5B Instruct (High-Accuracy Prompt AI)",
            targetSlotId = "prompt_llm",
            slotBadge = "LLM",
            repoId = "litert-community/Qwen2.5-1.5B-Instruct",
            fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm?download=true",
            sizeHint = "~1.6 GB",
            runtimeLabel = "LiteRT-LM",
            tileHint = "GPU/CPU • 4K ctx",
            description = "Higher-accuracy Q8 quantized instruction model for nuanced multi-step lighting, mood, and color grading prompts on-device.",
            isGated = false,
            quantLabel = "Q8"
        ),
        RecommendedModel(
            displayName = "Zero-DCE (Fast Low-Light Recovery)",
            targetSlotId = "zero_dce",
            slotBadge = "Low-Light",
            repoId = "mlboydaisuke/zero-dce-litert",
            fileName = "zerodce_512.tflite",
            downloadUrl = "https://huggingface.co/mlboydaisuke/zero-dce-litert/resolve/main/zerodce_512.tflite?download=true",
            sizeHint = "~0.2 MB",
            runtimeLabel = "LiteRT FP16 GPU",
            tileHint = "512x512",
            description = "Tiny GPU-native model that brightens dark shadows and dim indoor shots using smooth tone curves without blowing out highlights."
        ),
        RecommendedModel(
            displayName = "NAFNet GoPro (Fast Denoise & Deblur)",
            targetSlotId = "nafnet",
            slotBadge = "Denoise",
            repoId = "kurzemnieks/nafnet-gopro-onnx",
            fileName = "nafnet_gopro_width64.onnx",
            downloadUrl = "https://huggingface.co/kurzemnieks/nafnet-gopro-onnx/resolve/main/nafnet_gopro_width64.onnx?download=true",
            sizeHint = "~68 MB",
            runtimeLabel = "ONNX",
            tileHint = "[1, 3, H, W] dynamic",
            description = "Cleans up grain, mild motion blur, and low-light speckles while keeping textures crisp instead of smearing skin."
        ),
        RecommendedModel(
            displayName = "Real-ESRGAN General v3 (Balanced Fast Upscale)",
            targetSlotId = "realesrgan_fast",
            slotBadge = "Upscale",
            repoId = "Heliosoph/realesrgan-onnx",
            fileName = "realesr-general-x4v3.onnx",
            downloadUrl = "https://huggingface.co/Heliosoph/realesrgan-onnx/resolve/main/realesr-general-x4v3.onnx?download=true",
            sizeHint = "~4.9 MB",
            runtimeLabel = "ONNX",
            tileHint = "dynamic tile",
            description = "Best everyday upscaler for real photos—sharpens edges and recovers fine detail without over-sharpening skin or adding weird artifacts."
        ),
        RecommendedModel(
            displayName = "Real-ESRGAN x4plus FP16 (Max-Detail 4x Upscale)",
            targetSlotId = "realesrgan_v4",
            slotBadge = "Upscale",
            repoId = "othytenk/realesrgan-x4plus",
            fileName = "realesrgan_x4plus_fp16.onnx",
            downloadUrl = "https://huggingface.co/othytenk/realesrgan-x4plus/resolve/main/realesrgan_x4plus_fp16.onnx?download=true",
            sizeHint = "~34 MB",
            runtimeLabel = "ONNX FP16",
            tileHint = "dynamic tile",
            description = "More aggressive 4x enhancement for heavy crops or prints where you want maximum crispness."
        ),
        RecommendedModel(
            displayName = "SwinIR Color Denoise 25 (Alternative Denoiser)",
            targetSlotId = "nafnet",
            slotBadge = "Denoise",
            repoId = "Heliosoph/swinir-onnx",
            fileName = "swinir_denoising_color_25.onnx",
            downloadUrl = "https://huggingface.co/Heliosoph/swinir-onnx/resolve/main/swinir_denoising_color_25.onnx?download=true",
            sizeHint = "~45 MB",
            runtimeLabel = "ONNX",
            tileHint = "fixed 128x128 tile (slower on mobile)",
            description = "Swin Transformer reference denoiser trained for uniform Gaussian noise. Slower than NAFNet, great for testing cleaner flat areas."
        ),
        RecommendedModel(
            displayName = "SwinIR Real-SR x4 (Alternative Heavy Restoration)",
            targetSlotId = "realesrgan_v4",
            slotBadge = "Upscale",
            repoId = "Heliosoph/swinir-onnx",
            fileName = "swinir_realsr_x4.onnx",
            downloadUrl = "https://huggingface.co/Heliosoph/swinir-onnx/resolve/main/swinir_realsr_x4.onnx?download=true",
            sizeHint = "~110 MB",
            runtimeLabel = "ONNX",
            tileHint = "fixed 64x64 tile (slower on mobile)",
            description = "Heavyweight transformer upscaler that removes compression artifacts, sensor noise, and mild blur while upscaling 4x."
        ),
        RecommendedModel(
            displayName = "Swin2SR Real-World x4 (Alternative Compressed-Photo SR)",
            targetSlotId = "realesrgan_v4",
            slotBadge = "Upscale",
            repoId = "onnx-community/swin2SR-realworld-sr-x4-64-bsrgan-psnr-ONNX",
            fileName = "onnx/model.onnx",
            downloadUrl = "https://huggingface.co/onnx-community/swin2SR-realworld-sr-x4-64-bsrgan-psnr-ONNX/resolve/main/onnx/model.onnx?download=true",
            sizeHint = "~48 MB",
            runtimeLabel = "ONNX SwinV2",
            tileHint = "SwinV2 Transformer",
            description = "Trained on real-world compressed and noisy images to produce natural-looking textures without harsh oversharpening."
        )
    )

    fun inspectModels(context: Context): List<LocalModelInfo> {
        val assetFiles = runCatching {
            context.assets.list(ASSETS_MODELS_DIR)?.toSet().orEmpty()
        }.getOrDefault(emptySet())
        val privateDir = File(context.filesDir, ASSETS_MODELS_DIR)
        val manifest = loadManifest(privateDir)

        return supportedModels.map { spec ->
            val privateFile = File(privateDir, spec.fileName)
            val inPrivate = privateFile.exists() && privateFile.length() > 0L
            val inAssets = spec.fileName in assetFiles
            val manifestEntry = manifest[spec.id]

            val sizeLabel = if (inPrivate) {
                formatFileSize(privateFile.length())
            } else {
                spec.approxSizeLabel
            }

            val status = when {
                inPrivate -> {
                    val sha = manifestEntry?.sha256Prefix?.takeIf { it.isNotBlank() }
                        ?: computeSha256Prefix(privateFile)
                    if (sha != null) "Installed • $sizeLabel • SHA: $sha" else "Installed • $sizeLabel"
                }
                inAssets -> "Bundled • $sizeLabel"
                else -> "Fallback active • Not downloaded"
            }

            LocalModelInfo(
                id = spec.id,
                name = spec.name,
                metaLine = "$sizeLabel • ${spec.runtime} • ${spec.fileName}",
                statusLabel = status,
                isReady = inPrivate || inAssets
            )
        }
    }

    fun saveManifestEntry(modelsDir: File, entry: ModelManifestEntry) {
        modelsDir.mkdirs()
        val current = loadManifest(modelsDir).toMutableMap()
        current[entry.slotId] = entry
        writeManifest(modelsDir, current.values.toList())
    }

    fun removeManifestEntry(modelsDir: File, slotId: String) {
        val current = loadManifest(modelsDir).toMutableMap()
        if (current.remove(slotId) != null) {
            writeManifest(modelsDir, current.values.toList())
        }
    }

    fun loadManifest(modelsDir: File): Map<String, ModelManifestEntry> {
        val file = File(modelsDir, MANIFEST_FILE_NAME)
        if (!file.exists()) return emptyMap()
        return runCatching {
            val array = JSONArray(file.readText(Charsets.UTF_8))
            buildMap {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val slotId = obj.optString("slotId")
                    if (slotId.isBlank()) continue
                    put(
                        slotId,
                        ModelManifestEntry(
                            slotId = slotId,
                            repoId = obj.optString("repoId"),
                            fileName = obj.optString("fileName"),
                            bytesDownloaded = obj.optLong("bytesDownloaded", 0L),
                            sha256Prefix = obj.optString("sha256Prefix"),
                            downloadedAtEpochMs = obj.optLong("downloadedAt", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyMap())
    }

    private fun writeManifest(modelsDir: File, entries: List<ModelManifestEntry>) {
        val array = JSONArray()
        entries.forEach { e ->
            array.put(
                JSONObject().apply {
                    put("slotId", e.slotId)
                    put("repoId", e.repoId)
                    put("fileName", e.fileName)
                    put("bytesDownloaded", e.bytesDownloaded)
                    put("sha256Prefix", e.sha256Prefix)
                    put("downloadedAt", e.downloadedAtEpochMs)
                }
            )
        }
        val target = File(modelsDir, MANIFEST_FILE_NAME)
        val tmp = File(modelsDir, "$MANIFEST_FILE_NAME.tmp")
        tmp.writeText(array.toString(), Charsets.UTF_8)
        if (target.exists()) target.delete()
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

    /**
     * Checks header bytes and minimum size for an `.onnx` or `.tflite` model file.
     * Pure JVM helper so unit tests verify corruption detection directly.
     */
    fun validateModelHeader(file: File, expectedFileName: String): String? {
        if (!file.exists()) return "File missing"
        val size = file.length()
        val isTflite = expectedFileName.endsWith(".tflite", ignoreCase = true)
        val isLiteRtLm = expectedFileName.endsWith(".litertlm", ignoreCase = true)
        val minBytes = when {
            isLiteRtLm -> MIN_LITERTLM_BYTES
            isTflite -> MIN_TFLITE_BYTES
            else -> MIN_MODEL_BYTES
        }
        if (size < minBytes) {
            return "File too small (${formatFileSize(size)}) — likely an incomplete redirect or error page"
        }
        val head = ByteArray(64)
        val read = runCatching {
            file.inputStream().use { it.read(head) }
        }.getOrDefault(0)
        if (read < 8) return "Unreadable header"

        val headText = String(head, 0, read, Charsets.UTF_8).trimStart().lowercase(Locale.US)
        if (headText.startsWith("<!doctype") || headText.startsWith("<html") || headText.startsWith("{\"error\"")) {
            return "File contains HTML/JSON text instead of binary weights"
        }

        if (expectedFileName.endsWith(".tflite", ignoreCase = true)) {
            // FlatBuffer TFLite identifier sits at bytes 4..7 ("TFL3").
            val magic = String(head, 4, 4, Charsets.US_ASCII)
            if (magic != "TFL3") {
                return "Invalid TFLite header (expected TFL3, got $magic)"
            }
        }
        return null
    }

    fun computeSha256Prefix(file: File): String? = runCatching {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(32 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        digest.digest().take(4).joinToString("") { "%02x".format(it) }
    }.getOrNull()

    fun verifyInstalledModel(context: Context, modelId: String): ModelVerifyResult {
        val spec = supportedModels.firstOrNull { it.id == modelId }
            ?: return ModelVerifyResult(false, "Unknown model slot")
        val modelsDir = File(context.filesDir, ASSETS_MODELS_DIR)
        val file = File(modelsDir, spec.fileName)
        val headerErr = validateModelHeader(file, spec.fileName)
        if (headerErr != null) {
            return ModelVerifyResult(false, "Corrupted — Re-download ($headerErr)")
        }
        val sha = computeSha256Prefix(file)
        return ModelVerifyResult(
            isValid = true,
            message = "Valid • ${formatFileSize(file.length())}${sha?.let { " • SHA: $it" }.orEmpty()}",
            sha256Prefix = sha
        )
    }

    /** Returns the on-disk File for a sideloaded model weight, if present in filesDir/models/. */
    fun resolvePrivateModelFile(context: Context, fileName: String): File? {
        val file = File(File(context.filesDir, ASSETS_MODELS_DIR), fileName)
        return if (file.exists() && file.length() > 0L) file else null
    }

    /**
     * Copies a user-selected local `.onnx` or `.tflite` file into app-private `filesDir/models/`
     * atomically via a temp file so PrismForge never touches the network or leaves partial weights.
     */
    suspend fun importModelFromUri(
        context: Context,
        sourceUri: Uri,
        modelId: String
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val spec = supportedModels.firstOrNull { it.id == modelId }
                ?: error("Unknown model id: $modelId")
            val dir = File(context.filesDir, ASSETS_MODELS_DIR).apply { mkdirs() }
            val tempFile = File(dir, "${spec.fileName}.tmp")
            val destFile = File(dir, spec.fileName)

            val input = context.contentResolver.openInputStream(sourceUri)
                ?: error("Could not open selected file.")

            input.use { stream ->
                FileOutputStream(tempFile).use { out ->
                    stream.copyTo(out)
                }
            }

            if (tempFile.length() <= 0L) {
                tempFile.delete()
                error("Selected model file is empty.")
            }

            if (destFile.exists()) destFile.delete()
            if (!tempFile.renameTo(destFile)) {
                tempFile.copyTo(destFile, overwrite = true)
                tempFile.delete()
            }
            val shaPrefix = computeSha256Prefix(destFile).orEmpty()
            saveManifestEntry(
                dir,
                ModelManifestEntry(
                    slotId = spec.id,
                    repoId = "local-import",
                    fileName = spec.fileName,
                    bytesDownloaded = destFile.length(),
                    sha256Prefix = shaPrefix,
                    downloadedAtEpochMs = System.currentTimeMillis()
                )
            )
            destFile
        }
    }

    fun removePrivateModel(context: Context, modelId: String): Boolean {
        val spec = supportedModels.firstOrNull { it.id == modelId } ?: return false
        val dir = File(context.filesDir, ASSETS_MODELS_DIR)
        val file = File(dir, spec.fileName)
        removeManifestEntry(dir, modelId)
        return file.exists() && file.delete()
    }

    fun formatFileSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
