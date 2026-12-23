package com.prismforge.app.pipeline

import android.content.Context
import com.prismforge.app.model.LocalModelInfo
import java.io.File
import java.util.Locale

data class ModelSpec(
    val id: String,
    val name: String,
    val fileName: String,
    val runtime: String,
    val approxSizeLabel: String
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
            approxSizeLabel = "12.4 MB"
        ),
        ModelSpec(
            id = "nafnet",
            name = "NAFNet (Denoise)",
            fileName = "nafnet_denoise.onnx",
            runtime = "ONNX",
            approxSizeLabel = "28.1 MB"
        ),
        ModelSpec(
            id = "realesrgan_fast",
            name = "Real-ESRGAN Fast (2x)",
            fileName = "realesrgan_fast_x2.onnx",
            runtime = "ONNX",
            approxSizeLabel = "16.8 MB"
        ),
        ModelSpec(
            id = "realesrgan_v4",
            name = "Real-ESRGAN v4 (4x)",
            fileName = "realesrgan_x4.onnx",
            runtime = "ONNX",
            approxSizeLabel = "64.0 MB"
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

    fun formatFileSize(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}
