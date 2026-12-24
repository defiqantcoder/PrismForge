package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.prismforge.app.model.ExportFormat
import com.prismforge.app.model.ExportSettings
import com.prismforge.app.model.PhotoMetadata
import com.prismforge.app.pipeline.ExportManager
import com.prismforge.app.ui.components.ObsidianToggle
import com.prismforge.app.ui.components.PrecisionSlider
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.OfflineDot
import com.prismforge.app.ui.theme.OnPrimaryContainer
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.PrimaryContainer
import com.prismforge.app.ui.theme.SheetSurface
import com.prismforge.app.ui.theme.VioletAccent
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    metadata: PhotoMetadata,
    settings: ExportSettings,
    isExporting: Boolean,
    feedbackMessage: String?,
    onFormatChange: (ExportFormat) -> Unit,
    onQualityChange: (Int) -> Unit,
    onStripExifChange: (Boolean) -> Unit,
    onKeepSrgbChange: (Boolean) -> Unit,
    onShareDirectly: () -> Unit,
    onSaveToDevice: () -> Unit,
    onDismiss: () -> Unit,
    recipeFeedbackMessage: String? = null,
    onSaveAsRecipe: (String) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var recipeNameDraft by remember { mutableStateOf("") }
    val estSizeMb = ExportManager.estimateFileSizeMb(metadata, settings)
    val estSizeLabel = ExportManager.formatEstimatedSize(estSizeMb)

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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Export Photo",
                        style = MaterialTheme.typography.titleLarge,
                        color = OnSurface
                    )
                    Text(
                        text = "${metadata.width} × ${metadata.height} • ${metadata.megapixelsLabel} • $estSizeLabel",
                        style = MonoSm,
                        color = OnSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close export sheet",
                        tint = OnSurfaceVariant
                    )
                }
            }

            // Format Segmented Selector
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Format",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Row(modifier = Modifier.padding(3.dp)) {
                        ExportFormat.entries.forEach { format ->
                            val selected = format == settings.format
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { onFormatChange(format) },
                                shape = CircleShape,
                                color = if (selected) PrimaryContainer else CardSurface
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = format.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (selected) OnPrimaryContainer else OnSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quality Slider
            if (settings.format.supportsQuality) {
                val tier = when {
                    settings.quality >= 90 -> "High Quality"
                    settings.quality >= 75 -> "Balanced"
                    else -> "Compact"
                }
                PrecisionSlider(
                    label = "Quality",
                    valueText = "${settings.quality}% ($tier, $estSizeLabel)",
                    value = settings.quality.toFloat(),
                    valueRange = 50f..100f,
                    bipolar = false,
                    onValueChange = { onQualityChange(it.roundToInt()) }
                )
            } else {
                Text(
                    text = "PNG exports are lossless ($estSizeLabel estimated).",
                    style = MaterialTheme.typography.bodySmall,
                    color = OnSurfaceVariant
                )
            }

            // Metadata & Privacy Card
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Metadata & Privacy",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnSurfaceVariant
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp)
                            ) {
                                Text(
                                    text = "Remove EXIF Data (Location & Camera)",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = OnSurface
                                )
                                Text(
                                    text = "Recommended for sharing",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnSurfaceVariant
                                )
                            }
                            ObsidianToggle(
                                checked = settings.stripExif,
                                onCheckedChange = onStripExifChange
                            )
                        }

                        HorizontalDivider(color = CardBorder, thickness = 1.dp)

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Keep Color Profile (sRGB)",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnSurface,
                                modifier = Modifier.weight(1f)
                            )
                            ObsidianToggle(
                                checked = settings.keepSrgb,
                                onCheckedChange = onKeepSrgbChange
                            )
                        }
                    }
                }
            }

            // Save Location Row
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Save Location",
                    style = MaterialTheme.typography.labelMedium,
                    color = OnSurfaceVariant
                )
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Folder,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = settings.saveFolderLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = OnSurface
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                            contentDescription = null,
                            tint = OnSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Save Reusable Local Recipe (EditParams + optional active .cube LUT + thumbnails)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                color = CardSurface,
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.BookmarkAdd,
                        contentDescription = null,
                        tint = Primary,
                        modifier = Modifier.size(18.dp)
                    )
                    OutlinedTextField(
                        value = recipeNameDraft,
                        onValueChange = { recipeNameDraft = it },
                        singleLine = true,
                        placeholder = { Text("Save as recipe…", color = OnSurfaceVariant) },
                        textStyle = MonoSm.copy(color = OnSurface),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = ObsidianBg,
                            unfocusedContainerColor = ObsidianBg,
                            focusedBorderColor = VioletAccent,
                            unfocusedBorderColor = CardBorder,
                            focusedTextColor = OnSurface,
                            unfocusedTextColor = OnSurface
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = {
                            onSaveAsRecipe(recipeNameDraft)
                            recipeNameDraft = ""
                        },
                        shape = CircleShape,
                        border = BorderStroke(1.dp, CardBorder),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Save", style = MaterialTheme.typography.labelMedium, color = OnSurface)
                    }
                }
            }

            if (!recipeFeedbackMessage.isNullOrBlank()) {
                Text(
                    text = recipeFeedbackMessage,
                    style = MonoSm,
                    color = OfflineDot
                )
            }

            if (feedbackMessage != null) {
                Text(
                    text = feedbackMessage,
                    style = MonoSm,
                    color = if (feedbackMessage.startsWith("Saved")) OfflineDot else MaterialTheme.colorScheme.error
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onShareDirectly,
                    enabled = !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, CardBorder),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(
                        text = "Share directly",
                        style = MaterialTheme.typography.labelLarge,
                        color = OnSurface
                    )
                }

                PrismPrimaryButton(
                    text = if (isExporting) "Saving…" else "Save to Device",
                    onClick = onSaveToDevice,
                    enabled = !isExporting,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    leadingIcon = if (isExporting) {
                        {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = OnPrimaryContainer
                            )
                        }
                    } else null
                )
            }
        }
    }
}
