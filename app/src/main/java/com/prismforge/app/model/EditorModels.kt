package com.prismforge.app.model

import android.net.Uri
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Immutable

enum class EditorTab(val label: String, val compactLabel: String) {
    AUTO_ENHANCE("Auto Enhance", "Auto"),
    ADJUST("Adjust", "Adjust"),
    AI_PROMPT("AI Prompt", "Prompt"),
    UPSCALE("Upscale", "Upscale"),
    HISTORY("History", "History")
}

enum class AdjustSubTab(val label: String) {
    LIGHT("Light"),
    COLOR("Color"),
    DETAIL("Detail"),
    EFFECTS("Effects"),
    OPTICS("Optics")
}

enum class GalleryFilter(val label: String) {
    ALL("All"),
    RAW_DNG("RAW / DNG"),
    JPEG("JPEG"),
    WEBP("WebP")
}

enum class GallerySort(val label: String) {
    RECENT("Most recent"),
    NAME("Filename"),
    RESOLUTION("Resolution")
}

enum class UpscaleEngine(
    val title: String,
    val subtitle: String,
    val metaLine: String,
    val buttonLabel: String,
    val scaleFactor: Int,
    val estimatedSeconds: Float
) {
    REAL_ESRGAN_2X(
        title = "Standard 2x (Balanced)",
        subtitle = "Denoise + sharp detail. Recommended.",
        metaLine = "~1.2s • Real-ESRGAN Fast",
        buttonLabel = "Process with Real-ESRGAN 2x",
        scaleFactor = 2,
        estimatedSeconds = 1.2f
    ),
    REAL_ESRGAN_4X(
        title = "Ultra 4x (Max Detail)",
        subtitle = "For large prints or heavy crops.",
        metaLine = "~3.5s • Real-ESRGAN v4",
        buttonLabel = "Process with Real-ESRGAN 4x",
        scaleFactor = 4,
        estimatedSeconds = 3.5f
    ),
    OPENCV_FAST(
        title = "Fast Sharpen (OpenCV)",
        subtitle = "Instant contrast and edge sharpening.",
        metaLine = "~0.1s • Low battery",
        buttonLabel = "Process with OpenCV Fast",
        scaleFactor = 1,
        estimatedSeconds = 0.1f
    )
}

enum class ExportFormat(val label: String, val extension: String, val mimeType: String, val supportsQuality: Boolean) {
    JPEG("JPEG", "jpg", "image/jpeg", true),
    PNG("PNG", "png", "image/png", false),
    WEBP("WebP", "webp", "image/webp", true)
}

@Immutable
data class GalleryPhoto(
    val id: String,
    val fileName: String,
    val formatBadge: String,
    val resolutionLabel: String,
    val relativeDate: String,
    val megapixels: Float,
    val sortOrder: Int,
    val width: Int = 4032,
    val height: Int = 5040,
    val exifSummary: String = "24mm • f/1.8 • ISO 80",
    @param:DrawableRes val sampleDrawableRes: Int? = null,
    val uri: Uri? = null,
    val contentDescription: String = fileName
)

@Immutable
data class PhotoMetadata(
    val fileName: String = "IMG_20261108_1422.RAW",
    val width: Int = 4032,
    val height: Int = 5040,
    val exifSummary: String = "24mm • f/1.8 • ISO 80",
    val formatLabel: String = "RAW"
) {
    val dimensionsLabel: String
        get() = "${width}×${height}"

    val megapixelsLabel: String
        get() {
            val mp = (width.toLong() * height.toLong()) / 1_000_000.0
            return String.format(java.util.Locale.US, "%.1f MP", mp)
        }
}

@Immutable
data class AutoEnhanceToggles(
    val shadowRecovery: Boolean = true,
    val dehaze: Boolean = true,
    val colorPop: Boolean = true,
    val denoise: Boolean = true
)

@Immutable
data class EditSnapshot(
    val id: String,
    val title: String,
    val subtitle: String,
    val timestamp: String,
    val params: EditParams
)

@Immutable
data class HistogramData(
    val red: FloatArray = FloatArray(32),
    val green: FloatArray = FloatArray(32),
    val blue: FloatArray = FloatArray(32),
    val luma: FloatArray = FloatArray(32)
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is HistogramData) return false
        return red.contentEquals(other.red) &&
            green.contentEquals(other.green) &&
            blue.contentEquals(other.blue) &&
            luma.contentEquals(other.luma)
    }

    override fun hashCode(): Int {
        var result = red.contentHashCode()
        result = 31 * result + green.contentHashCode()
        result = 31 * result + blue.contentHashCode()
        result = 31 * result + luma.contentHashCode()
        return result
    }

    companion object {
        val Empty = HistogramData()
    }
}

@Immutable
data class ExportSettings(
    val format: ExportFormat = ExportFormat.JPEG,
    val quality: Int = 95,
    val stripExif: Boolean = true,
    val keepSrgb: Boolean = true,
    val saveFolderLabel: String = "Save to Camera Roll / PrismForge/"
)

enum class EmbeddedLlmStatus {
    NOT_INSTALLED,
    LOADING,
    READY,
    ERROR
}

@Immutable
data class EmbeddedLlmState(
    val status: EmbeddedLlmStatus = EmbeddedLlmStatus.NOT_INSTALLED,
    val activeModelName: String = "Instant Heuristics (No LLM downloaded)",
    val backendLabel: String = "Heuristics",
    val modelInstalled: Boolean = false,
    val lastLatencyLabel: String = "instant",
    val lastError: String? = null,
    val isGenerating: Boolean = false
)

@Immutable
data class LocalModelInfo(
    val id: String,
    val name: String,
    val metaLine: String,
    val statusLabel: String,
    val isReady: Boolean,
    val verifyStatus: String? = null,
    val isActive: Boolean = false
)

@Immutable
data class ActiveEngineStatus(
    val colorEngineLabel: String = "ColorMatrix",
    val denoiseEngineLabel: String = "Raw Sliders",
    val upscaleEngineLabel: String = "OpenCV Sharpen Fallback",
    val hardwareLabel: String = "CPU",
    val isInferenceRunning: Boolean = false,
    val activeTaskLabel: String? = null,
    val lastInferenceMs: Long = 0L,
    val lastCompletedLabel: String? = null,
    val lastModelError: String? = null
) {
    fun summaryPillText(): String = when {
        isInferenceRunning && !activeTaskLabel.isNullOrBlank() -> activeTaskLabel
        lastCompletedLabel != null && lastInferenceMs > 0L -> "Done in ${lastInferenceMs}ms • $lastCompletedLabel"
        colorEngineLabel == "ColorMatrix" -> "Active: ColorMatrix • Raw Sliders"
        else -> {
            val shortColor = colorEngineLabel.replace(" Fallback", "")
            val shortDenoise = denoiseEngineLabel.replace(" Fallback", "")
            "Active: $shortColor + $shortDenoise • $hardwareLabel"
        }
    }
}

@Immutable
data class ProcessingState(
    val isRunning: Boolean = false,
    val title: String = "Tiled Inference Active",
    val engineName: String = "Real-ESRGAN 2x",
    val currentTile: Int = 0,
    val totalTiles: Int = 9,
    val elapsedLabel: String = "0.0s",
    val description: String = ""
) {
    val progress: Float
        get() = if (totalTiles <= 0) 0f else (currentTile.toFloat() / totalTiles.toFloat()).coerceIn(0f, 1f)
    val percent: Int
        get() = (progress * 100f).toInt()
}

enum class BatchEditMode(val label: String) {
    AUTO_ENHANCE("Auto Enhance"),
    CURRENT_EDITS("Current Edits"),
    RECIPE("Saved Recipe")
}

enum class BatchItemStatus {
    PENDING,
    PROCESSING,
    DONE,
    FAILED
}

@Immutable
data class BatchPhotoItem(
    val id: String,
    val fileName: String,
    val uri: Uri? = null,
    val sampleDrawableRes: Int? = null,
    val width: Int = 4032,
    val height: Int = 3024,
    val formatBadge: String = "JPG",
    val status: BatchItemStatus = BatchItemStatus.PENDING,
    val outputPath: String? = null,
    val error: String? = null
)

@Immutable
data class BatchEditState(
    val items: List<BatchPhotoItem> = emptyList(),
    val mode: BatchEditMode = BatchEditMode.AUTO_ENHANCE,
    val autoEnhanceStrength: Int = EditParams.STARTUP_AUTO_ENHANCE_STRENGTH,
    val selectedRecipeId: String? = null,
    val isRunning: Boolean = false,
    val currentIndex: Int = 0,
    val completedCount: Int = 0,
    val failedCount: Int = 0,
    val summaryMessage: String? = null
) {
    val totalCount: Int
        get() = items.size

    val processedCount: Int
        get() = completedCount + failedCount

    val progress: Float
        get() = if (totalCount <= 0) 0f else (processedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
}
