package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.prismforge.app.model.ProcessingState
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.SurfaceHighest
import com.prismforge.app.ui.theme.VioletAccent

/**
 * Overlay shown during tiled ONNX/LiteRT inference matching tiled_processing_llm_fallback/screen.png.
 */
@Composable
fun TiledProcessingOverlay(
    state: ProcessingState,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!state.isRunning) return

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xB80D0E12)),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 32.dp),
            shape = RoundedCornerShape(20.dp),
            color = CardSurface,
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Memory,
                            contentDescription = null,
                            tint = Primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = state.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = OnSurface
                        )
                    }
                    Text(
                        text = "${state.percent}%",
                        style = MonoSm,
                        color = Primary
                    )
                }

                Text(
                    text = state.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant
                )

                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = VioletAccent,
                    trackColor = SurfaceHighest
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Tile ${state.currentTile} of ${state.totalTiles} • NPU/GPU • ${state.elapsedLabel}",
                        style = MonoSm,
                        color = OnSurfaceVariant
                    )
                    TextButton(
                        onClick = onCancel,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelMedium,
                            color = OnSurface
                        )
                    }
                }
            }
        }
    }
}
