package com.prismforge.app.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.SurfaceLowest
import com.prismforge.app.ui.theme.VioletAccent
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Interactive Before/After split comparison canvas supporting:
 * - Reliable single-finger horizontal dragging on the vertical split line (`48.dp` touch target)
 * - Unzoomed (`scale <= 1.01f`): any horizontal drag moves the split divider smoothly
 * - Zoomed (`scale > 1.01f`): dragging within `32.dp` of the divider moves the split line;
 *   dragging elsewhere pans the zoomed image; two-finger gestures pinch-to-zoom (`1f..5f`)
 * - Double-tap toggle between `1x` fit and `2x` detail zoom
 * - Quick **Hold to Compare** button to flash 100% `BEFORE`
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
    val density = LocalDensity.current
    val dividerGrabRadiusPx = with(density) { 32.dp.toPx() }
    val touchTargetWidthPx = with(density) { 48.dp.toPx() }

    var containerWidthPx by remember { mutableIntStateOf(1) }
    var containerHeightPx by remember { mutableIntStateOf(1) }
    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var holdingBefore by remember { mutableStateOf(false) }
    var handleDragX by remember { mutableFloatStateOf(0f) }

    val clampedSplit = splitPosition.coerceIn(0.05f, 0.95f)
    val latestSplit by rememberUpdatedState(clampedSplit)
    val latestCompare by rememberUpdatedState(compareEnabled)
    val latestOnSplitChange by rememberUpdatedState(onSplitChange)
    val latestWidth by rememberUpdatedState(containerWidthPx)
    val latestHeight by rememberUpdatedState(containerHeightPx)

    fun clampPan(offset: Offset, currentScale: Float): Offset {
        if (currentScale <= 1.01f) return Offset.Zero
        val maxX = ((currentScale - 1f) * latestWidth) / 2f
        val maxY = ((currentScale - 1f) * latestHeight) / 2f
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
            // Consolidated gesture loop:
            // - Unzoomed: horizontal drags (|dx| > |dy|) drag split line; vertical drags stay unconsumed for parent scroll.
            // - Zoomed: drags near divider move split; elsewhere pans; 2+ fingers pinch-to-zoom.
            .pointerInput(Unit) {
                awaitEachGesture {
                    val touchSlop = viewConfiguration.touchSlop
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val startPos = down.position
                    val startDividerX = latestWidth * latestSplit
                    var mode = when {
                        !latestCompare && scale > 1.01f -> GestureMode.PAN
                        latestCompare && scale > 1.01f && abs(startPos.x - startDividerX) <= dividerGrabRadiusPx -> GestureMode.SPLIT
                        scale > 1.01f -> GestureMode.PAN
                        else -> GestureMode.UNDECIDED
                    }

                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            // Two-finger pinch-to-zoom takes priority immediately.
                            mode = GestureMode.PINCH
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
                            scale = nextScale
                            panOffset = clampPan(panOffset + panChange, nextScale)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        } else if (mode == GestureMode.UNDECIDED) {
                            val change = pressed.first()
                            val dx = change.position.x - startPos.x
                            val dy = change.position.y - startPos.y
                            if (abs(dx) > touchSlop || abs(dy) > touchSlop) {
                                if (latestCompare && abs(dx) > abs(dy)) {
                                    mode = GestureMode.SPLIT
                                    val frac = (change.position.x / latestWidth.toFloat()).coerceIn(0.05f, 0.95f)
                                    latestOnSplitChange(frac)
                                    change.consume()
                                } else {
                                    // Vertical drag: leave unconsumed so parent EditorScreen verticalScroll handles it.
                                    mode = GestureMode.YIELD
                                }
                            }
                        } else if (mode == GestureMode.SPLIT && latestCompare) {
                            val change = pressed.first()
                            if (change.positionChanged()) {
                                val frac = (change.position.x / latestWidth.toFloat()).coerceIn(0.05f, 0.95f)
                                latestOnSplitChange(frac)
                                change.consume()
                            }
                        } else if (mode == GestureMode.PAN && scale > 1.01f) {
                            val panChange = event.calculatePan()
                            if (panChange != Offset.Zero) {
                                panOffset = clampPan(panOffset + panChange, scale)
                                event.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } else if (mode == GestureMode.PINCH) {
                            // Ignore trailing single-finger lift right after a pinch gesture.
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (mode != GestureMode.YIELD && event.changes.any { it.pressed })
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
        val showOnlyBefore = holdingBefore && originalBitmap != null

        // Right side: adjustedBitmap clipped to right of splitPosition (or full frame when compare is off)
        if (!showOnlyBefore && afterBmp != null) {
            val afterImage = remember(afterBmp) { afterBmp.asImageBitmap() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (compareEnabled && originalBitmap != null) {
                            Modifier.drawWithContent {
                                clipRect(left = size.width * clampedSplit) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                        } else Modifier
                    )
            ) {
                Image(
                    bitmap = afterImage,
                    contentDescription = "Enhanced photo preview",
                    contentScale = ContentScale.Crop,
                    modifier = zoomModifier
                )
            }
        }

        // Left side: originalBitmap clipped to left of splitPosition (or full frame while Holding to Compare)
        if ((compareEnabled || showOnlyBefore) && originalBitmap != null) {
            val beforeImage = remember(originalBitmap) { originalBitmap.asImageBitmap() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (!showOnlyBefore) {
                            Modifier.drawWithContent {
                                clipRect(right = size.width * clampedSplit) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                        } else Modifier
                    )
            ) {
                Image(
                    bitmap = beforeImage,
                    contentDescription = "Original photo before edits",
                    contentScale = ContentScale.Crop,
                    modifier = zoomModifier
                )
            }
        }

        // Split handle & divider line
        if (compareEnabled && originalBitmap != null && !showOnlyBefore) {
            val lineX = (containerWidthPx * clampedSplit).roundToInt()
            // Dedicated 48.dp hit-zone centered on the divider takes priority over scroll/canvas gestures
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .offset { IntOffset(lineX - (touchTargetWidthPx / 2f).roundToInt(), 0) }
                    .width(48.dp)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = {
                                handleDragX = latestWidth * latestSplit
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                val minX = latestWidth * 0.05f
                                val maxX = latestWidth * 0.95f
                                handleDragX = (handleDragX + dragAmount).coerceIn(minX, maxX)
                                latestOnSplitChange((handleDragX / latestWidth.toFloat()).coerceIn(0.05f, 0.95f))
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(2.dp)
                        .background(OnSurface.copy(alpha = 0.92f))
                )
                Box(
                    modifier = Modifier
                        .width(12.dp)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(OnSurface)
                        .border(1.5.dp, VioletAccent, CircleShape)
                )
            }

            // BEFORE pill (top-left)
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

            // AFTER pill (top-right, tucked under histogram if visible)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(
                        top = if (showHistogram && histogram != null) 54.dp else 10.dp,
                        end = 10.dp
                    )
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xCC0D0E12))
                    .border(1.dp, afterLabelBorderColor, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(text = afterLabel, style = MonoXs, color = OnSurface)
            }
        } else if (showOnlyBefore) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xDD0D0E12))
                    .border(1.dp, VioletAccent, RoundedCornerShape(6.dp))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(text = "$beforeLabel (HOLD)", style = MonoXs, color = Primary)
            }
        }

        // Zoom badge (bottom-left)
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

        // Hold to Compare button (bottom-right)
        if (originalBitmap != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(CircleShape)
                    .background(if (holdingBefore) VioletAccent else Color(0xCC0D0E12))
                    .border(1.dp, if (holdingBefore) Primary else CardBorder, CircleShape)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onPress = {
                                holdingBefore = true
                                tryAwaitRelease()
                                holdingBefore = false
                            }
                        )
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Compare,
                        contentDescription = "Hold to compare original",
                        tint = OnSurface,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (holdingBefore) "Original" else "Hold",
                        style = MonoXs,
                        color = OnSurface
                    )
                }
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

private enum class GestureMode {
    UNDECIDED,
    SPLIT,
    PAN,
    PINCH,
    YIELD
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
