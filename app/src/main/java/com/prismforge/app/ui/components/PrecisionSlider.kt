package com.prismforge.app.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.dp
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OutlineColor
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.SurfaceHighest
import com.prismforge.app.ui.theme.VioletAccent
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Precision dark-room slider with optional midpoint tick mark, active fill drawn from center
 * (or left edge for 0..max sliders), and exact tabular monospace value readout.
 */
@Composable
fun PrecisionSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    bipolar: Boolean = true,
    onDragStart: () -> Unit = {},
    onDragEnd: () -> Unit = {}
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
    val anchor = if (bipolar) 0.5f else 0f

    var widthPx by remember { mutableIntStateOf(1) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = OnSurface
            )
            Text(
                text = valueText,
                style = MonoSm,
                color = if (abs(fraction - anchor) > 0.001f) Primary else OutlineColor
            )
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(26.dp)
                .onSizeChanged { widthPx = it.width.coerceAtLeast(1) }
                .pointerInput(valueRange) {
                    detectTapGestures { offset ->
                        onDragStart()
                        val tapped = (offset.x / widthPx.toFloat()).coerceIn(0f, 1f)
                        onValueChange(valueRange.start + tapped * span)
                        onDragEnd()
                    }
                }
                .pointerInput(valueRange) {
                    detectHorizontalDragGestures(
                        onDragStart = { onDragStart() },
                        onDragEnd = { onDragEnd() },
                        onDragCancel = { onDragEnd() },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val frac = (change.position.x / widthPx.toFloat()).coerceIn(0f, 1f)
                            onValueChange(valueRange.start + frac * span)
                        }
                    )
                }
        ) {
            val trackHeight = 4.dp.toPx()
            val thumbRadius = 7.dp.toPx()
            val trackLeft = thumbRadius
            val trackRight = size.width - thumbRadius
            val trackWidth = (trackRight - trackLeft).coerceAtLeast(1f)
            val centerY = size.height / 2f

            // Background track
            drawRoundRect(
                color = SurfaceHighest,
                topLeft = Offset(trackLeft, centerY - trackHeight / 2f),
                size = Size(trackWidth, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
            )

            // Active range fill from anchor (midpoint for bipolar, left edge otherwise)
            val startX = trackLeft + min(anchor, fraction) * trackWidth
            val endX = trackLeft + max(anchor, fraction) * trackWidth
            if (endX > startX) {
                drawRoundRect(
                    color = VioletAccent,
                    topLeft = Offset(startX, centerY - trackHeight / 2f),
                    size = Size(endX - startX, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
                )
            }

            // Midpoint tick mark for bipolar sliders
            if (bipolar) {
                val midX = trackLeft + trackWidth * 0.5f
                drawRect(
                    color = OutlineColor,
                    topLeft = Offset(midX - 0.75.dp.toPx(), centerY - 5.dp.toPx()),
                    size = Size(1.5.dp.toPx(), 10.dp.toPx())
                )
            }

            // Thumb
            val thumbX = trackLeft + fraction * trackWidth
            drawCircle(
                color = VioletAccent,
                radius = thumbRadius,
                center = Offset(thumbX, centerY)
            )
            drawCircle(
                color = OnSurface,
                radius = thumbRadius - 2.dp.toPx(),
                center = Offset(thumbX, centerY)
            )
        }
    }
}
