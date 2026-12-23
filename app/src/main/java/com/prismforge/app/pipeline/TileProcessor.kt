package com.prismforge.app.pipeline

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.min

/**
 * Coordinates for a single overlapping inference tile.
 * Pure Kotlin so tile layout math is JVM-unit-testable without an Android device.
 */
data class TileSpec(
    val index: Int,
    val row: Int,
    val col: Int,
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
) {
    val right: Int get() = left + width
    val bottom: Int get() = top + height
}

/**
 * Memory-safe overlapping tile planner and stitcher for large photos (4000×3000+).
 * Prevents Vulkan/GPU OOM crashes when running ONNX Runtime / LiteRT models on-device.
 */
object TileProcessor {

    const val DEFAULT_TILE_SIZE = 512
    const val DEFAULT_OVERLAP = 32

    fun computeTiles(
        imageWidth: Int,
        imageHeight: Int,
        tileSize: Int = DEFAULT_TILE_SIZE,
        overlap: Int = DEFAULT_OVERLAP
    ): List<TileSpec> {
        require(imageWidth > 0 && imageHeight > 0) { "Image dimensions must be positive." }
        require(tileSize > 0) { "tileSize must be positive." }
        require(overlap in 0 until tileSize) { "overlap must be in 0 until tileSize." }

        val stride = tileSize - overlap
        val tiles = mutableListOf<TileSpec>()
        var row = 0
        var top = 0
        var index = 0

        while (true) {
            val tileHeight = min(tileSize, imageHeight - top)
            var col = 0
            var left = 0

            while (true) {
                val tileWidth = min(tileSize, imageWidth - left)
                tiles += TileSpec(
                    index = index++,
                    row = row,
                    col = col,
                    left = left,
                    top = top,
                    width = tileWidth,
                    height = tileHeight
                )
                if (left + tileWidth >= imageWidth) break
                left += stride
                col++
            }

            if (top + tileHeight >= imageHeight) break
            top += stride
            row++
        }

        return tiles
    }

    /**
     * Executes [transform] tile-by-tile and stitches outputs into a target Bitmap.
     * Each source tile is recycled immediately after processing to keep peak RAM bounded.
     */
    suspend fun processTiled(
        source: Bitmap,
        scaleFactor: Int = 1,
        tileSize: Int = DEFAULT_TILE_SIZE,
        overlap: Int = DEFAULT_OVERLAP,
        onTileProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
        transform: suspend (tile: Bitmap, spec: TileSpec) -> Bitmap
    ): Bitmap {
        require(scaleFactor >= 1) { "scaleFactor must be >= 1." }
        val specs = computeTiles(source.width, source.height, tileSize, overlap)
        val outWidth = source.width * scaleFactor
        val outHeight = source.height * scaleFactor
        val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val trimHalf = (overlap * scaleFactor) / 2

        specs.forEachIndexed { idx, spec ->
            val crop = Bitmap.createBitmap(source, spec.left, spec.top, spec.width, spec.height)
            val processed = transform(crop, spec)
            if (crop !== source) crop.recycle()

            // Normalize processed tile size if a model outputs a different scale factor (e.g., 4x model in 2x/1x slot).
            val expectedW = spec.width * scaleFactor
            val expectedH = spec.height * scaleFactor
            val normalized = if (processed.width != expectedW || processed.height != expectedH) {
                val scaled = Bitmap.createScaledBitmap(processed, expectedW, expectedH, true)
                if (scaled !== processed && processed !== source) processed.recycle()
                scaled
            } else {
                processed
            }

            // Trim half the overlap on interior edges to avoid seam artifacts.
            val cropLeft = if (spec.left > 0) trimHalf else 0
            val cropTop = if (spec.top > 0) trimHalf else 0
            val cropRightTrim = if (spec.right < source.width) trimHalf else 0
            val cropBottomTrim = if (spec.bottom < source.height) trimHalf else 0

            val drawW = (normalized.width - cropLeft - cropRightTrim).coerceAtLeast(1)
            val drawH = (normalized.height - cropTop - cropBottomTrim).coerceAtLeast(1)

            val trimmed = if (cropLeft != 0 || cropTop != 0 || cropRightTrim != 0 || cropBottomTrim != 0) {
                Bitmap.createBitmap(normalized, cropLeft, cropTop, drawW, drawH)
            } else {
                normalized
            }

            canvas.drawBitmap(
                trimmed,
                (spec.left * scaleFactor + cropLeft).toFloat(),
                (spec.top * scaleFactor + cropTop).toFloat(),
                paint
            )

            if (trimmed !== normalized) trimmed.recycle()
            if (normalized !== source) normalized.recycle()

            onTileProgress(idx + 1, specs.size)
        }

        return output
    }
}
