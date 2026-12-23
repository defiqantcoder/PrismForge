package com.prismforge.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.prismforge.app.model.HistogramData
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.HistBlue
import com.prismforge.app.ui.theme.HistGreen
import com.prismforge.app.ui.theme.HistLuma
import com.prismforge.app.ui.theme.HistRed
import com.prismforge.app.ui.theme.MonoXs
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.SurfaceLowest
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive Before/After split comparison canvas supporting:
 * - Single-finger horizontal drag to slide the BEFORE / AFTER divider
 * - Multi-touch pinch-to-zoom (`1f..5f`) and drag-to-pan when zoomed in
 * - Double-tap toggle between `1x` fit and `2x` detail zoom
 * - Optional live RGB histogram overlay
 */
@Composable
fun BeforeAfterCanvas(
    originalBitmap: Bitmap?,
    adjustedBitmap: Bitmap?,
    splitPosition: Float,
    compareEnabled: Boolean,
    onSplitChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    histogram: HistogramData? = null,
    showHistogram: Boolean = false,
    beforeLabel: String = "BEFORE",
    afterLabel: String = "AFTER",
    afterLabelBorderColor: Color = CardBorder
) {
    var containerWidthPx by remember { mutableIntStateOf(1) }
    var containerHeightPx by remember { mutableIntStateOf(1) }
    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val clampedSplit = splitPosition.coerceIn(0.05f, 0.95f)

    fun clampPan(offset: Offset, currentScale: Float): Offset {
        if (currentScale <= 1.01f) return Offset.Zero
        val maxX = ((currentScale - 1f) * containerWidthPx) / 2f
        val maxY = ((currentScale - 1f) * containerHeightPx) / 2f
        return Offset(
            x = offset.x.coerceIn(-maxX, maxX),
            y = offset.y.coerceIn(-maxY, maxY)
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceLowest)
            .border(1.dp, CardBorder, RoundedCornerShape(16.dp))
            .onSizeChanged {
                containerWidthPx = it.width.coerceAtLeast(1)
                containerHeightPx = it.height.coerceAtLeast(1)
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (scale > 1.05f) {
                            scale = 1f
                            panOffset = Offset.Zero
                        } else {
                            scale = 2f
                        }
                    }
                )
            }
            .pointerInput(compareEnabled, containerWidthPx, containerHeightPx) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    val nearDivider = compareEnabled &&
                        abs(centroid.x - containerWidthPx * clampedSplit) <= 64f

                    if (zoom != 1f) {
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        panOffset = clampPan(panOffset + pan, nextScale)
                    } else if (scale > 1.01f && !nearDivider) {
                        panOffset = clampPan(panOffset + pan, scale)
                    } else if (compareEnabled) {
                        val deltaFrac = pan.x / containerWidthPx.toFloat()
                        onSplitChange((clampedSplit + deltaFrac).coerceIn(0.05f, 0.95f))
                    }
                }
            }
    ) {
        val zoomModifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = panOffset.x
                translationY = panOffset.y
            }

        val afterBmp = adjustedBitmap ?: originalBitmap
        if (afterBmp != null) {
            val afterImage = remember(afterBmp) { afterBmp.asImageBitmap() }
            Image(
                bitmap = afterImage,
                contentDescription = "Enhanced photo preview",
                contentScale = ContentScale.Crop,
                modifier = zoomModifier
            )
        }

        if (compareEnabled && originalBitmap != null) {
            val beforeImage = remember(originalBitmap) { originalBitmap.asImageBitmap() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .drawWithContent {
                        clipRect(right = size.width * clampedSplit) {
                            this@drawWithContent.drawContent()
                        }
                    }
            ) {
                Image(
                    bitmap = beforeImage,
                    contentDescription = "Original photo before edits",
                    contentScale = ContentScale.Crop,
                    modifier = zoomModifier
                )
            }

            // Vertical split divider line & thumb pill
            val lineX = (containerWidthPx * clampedSplit).roundToInt()
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .offset { IntOffset(lineX - 1, 0) }
                    .width(2.dp)
                    .background(OnSurface.copy(alpha = 0.88f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset { IntOffset(lineX - 12, 0) }
                    .width(10.dp)
                    .height(28.dp)
                    .clip(CircleShape)
                    .background(OnSurface)
                    .border(1.5.dp, ObsidianBg, CircleShape)
            )

            // BEFORE / AFTER badges
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC0D0E12))
                    .border(1.dp, CardBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(text = beforeLabel, style = MonoXs, color = OnSurface)
            }

            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset((containerWidthPx * clampedSplit).roundToInt() + 10, 0) }
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC0D0E12))
                    .border(1.dp, afterLabelBorderColor, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(text = afterLabel, style = MonoXs, color = OnSurface)
            }
        }

        if (scale > 1.05f) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC0D0E12))
                    .border(1.dp, CardBorder, RoundedCornerShape(6.dp))
                    .padding(horizontal = 7.dp, vertical = 3.dp)
            ) {
                Text(
                    text = String.format(java.util.Locale.US, "%.1fx", scale),
                    style = MonoXs,
                    color = OnSurface
                )
            }
        }

        if (showHistogram && histogram != null) {
            RgbHistogramOverlay(
                histogram = histogram,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .width(96.dp)
                    .height(38.dp)
            )
        }
    }
}

@Composable
fun RgbHistogramOverlay(
    histogram: HistogramData,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xB80D0E12))
            .border(1.dp, CardBorder, RoundedCornerShape(8.dp))
            .padding(horizontal = 5.dp, vertical = 4.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            fun drawChannel(values: FloatArray, strokeColor: Color, fillAlpha: Float) {
                if (values.isEmpty()) return
                val path = Path()
                val stepX = size.width / (values.size - 1).coerceAtLeast(1)
                path.moveTo(0f, size.height)
                values.forEachIndexed { idx, v ->
                    val x = idx * stepX
                    val y = size.height * (1f - v.coerceIn(0f, 1f))
                    path.lineTo(x, y)
                }
                path.lineTo(size.width, size.height)
                path.close()
                drawPath(path = path, color = strokeColor.copy(alpha = fillAlpha))
                drawPath(path = path, color = strokeColor.copy(alpha = 0.72f), style = Stroke(width = 1.dp.toPx()))
            }

            drawChannel(histogram.red, HistRed, 0.16f)
            drawChannel(histogram.green, HistGreen, 0.16f)
            drawChannel(histogram.blue, HistBlue, 0.16f)
            drawChannel(histogram.luma, HistLuma, 0.10f)
        }
    }
}
