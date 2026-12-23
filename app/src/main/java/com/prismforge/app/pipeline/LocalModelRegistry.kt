package com.prismforge.app.pipeline

import android.content.Context
import android.net.Uri
import com.prismforge.app.data.HfFormatFilter
import com.prismforge.app.model.LocalModelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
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

/**
 * Inspects app assets (`assets/models/`) and app-private storage (`filesDir/models/`)
 * for locally installed ONNX / LiteRT model weights. Never fetches from the network.
 */
object LocalModelRegistry {

    const val ASSETS_MODELS_DIR = "models"

    val supportedModels: List<ModelSpec> = listOf(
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

    fun inspectModels(context: Context): List<LocalModelInfo> {
        val assetFiles = runCatching {
            context.assets.list(ASSETS_MODELS_DIR)?.toSet().orEmpty()
        }.getOrDefault(emptySet())
        val privateDir = File(context.filesDir, ASSETS_MODELS_DIR)

        return supportedModels.map { spec ->
            val privateFile = File(privateDir, spec.fileName)
            val inPrivate = privateFile.exists() && privateFile.length() > 0L
            val inAssets = spec.fileName in assetFiles

            val sizeLabel = if (inPrivate) {
                formatFileSize(privateFile.length())
            } else {
                spec.approxSizeLabel
            }

            val status = when {
                inPrivate -> "Installed"
                inAssets -> "Bundled"
                else -> "Fallback active"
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
            destFile
        }
    }

    fun removePrivateModel(context: Context, modelId: String): Boolean {
        val spec = supportedModels.firstOrNull { it.id == modelId } ?: return false
        val file = File(File(context.filesDir, ASSETS_MODELS_DIR), spec.fileName)
        return file.exists() && file.delete()
    }

    fun formatFileSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
