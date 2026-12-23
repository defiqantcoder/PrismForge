package com.prismforge.app.pipeline

import android.graphics.Bitmap
import com.prismforge.app.model.EditParams
import com.prismforge.app.model.UpscaleEngine

/**
 * Pluggable Phase 4 enhancement contracts.
 *
 * UI and ViewModel depend on these interfaces rather than concrete SDK classes so
 * OpenCV for Android (CIELAB CLAHE) and ONNX Runtime / LiteRT models can be dropped
 * in without rewriting screens.
 */
interface ColorEnhancer {
    val id: String
    fun enhance(source: Bitmap, params: EditParams): Bitmap
}

interface TiledUpscaler {
    val engine: UpscaleEngine
    suspend fun upscaleTile(tile: Bitmap): Bitmap
}

/**
 * Default Phase 3 fallback enhancer powered by Android ColorMatrix + optional vignette.
 * Swap with an OpenCV CIELAB CLAHE implementation in Phase 4.
 */
class ColorMatrixEnhancer : ColorEnhancer {
    override val id: String = "colormatrix-preview"

    override fun enhance(source: Bitmap, params: EditParams): Bitmap =
        ImagePreviewPipeline.applyParams(source, params)
}
