package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterDrama
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.prismforge.app.data.SampleGallery
import com.prismforge.app.model.PocketPalConnectionStatus
import com.prismforge.app.model.PocketPalState
import com.prismforge.app.ui.components.ConnectedStatusPill
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.SheetSurface
import com.prismforge.app.ui.theme.VioletAccent

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiPromptSheet(
    promptDraft: String,
    pocketPalState: PocketPalState,
    statusMessage: String?,
    onPromptChange: (String) -> Unit,
    onApplyPrompt: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Local AI Assistant",
                        style = MaterialTheme.typography.titleMedium,
                        color = OnSurface
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Close Local AI Assistant",
                            tint = OnSurfaceVariant
                        )
                    }
                }

                val isConnected = pocketPalState.status == PocketPalConnectionStatus.CONNECTED
                ConnectedStatusPill(
                    label = if (isConnected) {
                        "PocketPal Local LLM • Connected"
                    } else {
                        "PocketPal Local LLM • Offline"
                    },
                    isConnected = isConnected
                )
            }

            Text(
                text = "Describe natural adjustments in plain language. Models run entirely on-device via 127.0.0.1:8080.",
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )

            // 2x2 Suggestion Chips Grid
            val suggestions = SampleGallery.defaultPromptSuggestions
            val icons = listOf(
                Icons.Outlined.WbSunny,
                Icons.Outlined.AutoFixHigh,
                Icons.Outlined.FilterDrama,
                Icons.Outlined.LightMode
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PromptSuggestionChip(
                        text = suggestions[0],
                        icon = icons[0],
                        onClick = { onPromptChange(suggestions[0]) },
                        modifier = Modifier.weight(1f)
                    )
                    PromptSuggestionChip(
                        text = suggestions[1],
                        icon = icons[1],
                        onClick = { onPromptChange(suggestions[1]) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PromptSuggestionChip(
                        text = suggestions[2],
                        icon = icons[2],
                        onClick = { onPromptChange(suggestions[2]) },
                        modifier = Modifier.weight(1f)
                    )
                    PromptSuggestionChip(
                        text = suggestions[3],
                        icon = icons[3],
                        onClick = { onPromptChange(suggestions[3]) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Input container with violet outline + inline Apply button
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = CardSurface,
                border = BorderStroke(1.5.dp, VioletAccent)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BasicTextField(
                        value = promptDraft,
                        onValueChange = onPromptChange,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = OnSurface),
                        cursorBrush = SolidColor(Primary),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp, max = 96.dp),
                        decorationBox = { inner ->
                            if (promptDraft.isEmpty()) {
                                Text(
                                    text = "Enhance the foreground rocks and bring out the golden sunset colors…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OnSurfaceVariant.copy(alpha = 0.7f)
                                )
                            }
                            inner()
                        }
                    )

                    PrismPrimaryButton(
                        text = "Apply",
                        onClick = { onApplyPrompt(promptDraft) },
                        enabled = !pocketPalState.isGenerating && promptDraft.isNotBlank(),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                        leadingIcon = if (pocketPalState.isGenerating) {
                            {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        } else null
                    )
                }
            }

            // Status Feedback Line
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(horizontal = 2.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Sync,
                    contentDescription = null,
                    tint = Primary,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = statusMessage ?: "Analyzing tone curves via local LLM • ${pocketPalState.lastLatencyLabel}",
                    style = MonoSm,
                    color = OnSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PromptSuggestionChip(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
        color = CardSurface,
        border = BorderStroke(1.dp, CardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Primary,
                modifier = Modifier
                    .size(16.dp)
                    .padding(top = 1.dp)
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = OnSurface
            )
        }
    }
}
