package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.prismforge.app.model.BatchEditMode
import com.prismforge.app.model.BatchEditState
import com.prismforge.app.model.BatchItemStatus
import com.prismforge.app.model.BatchPhotoItem
import com.prismforge.app.model.EditParams
import com.prismforge.app.model.ExportFormat
import com.prismforge.app.model.ExportSettings
import com.prismforge.app.pipeline.EditRecipe
import com.prismforge.app.ui.components.FormatBadge
import com.prismforge.app.ui.components.ObsidianToggle
import com.prismforge.app.ui.components.PrecisionSlider
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.components.StatusPill
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.ErrorColor
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.MonoXs
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.OfflineDot
import com.prismforge.app.ui.theme.OnPrimaryContainer
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.PrimaryContainer
import com.prismforge.app.ui.theme.SurfaceHigh
import com.prismforge.app.ui.theme.VioletAccent
import kotlin.math.roundToInt

@Composable
fun BatchEditScreen(
    state: BatchEditState,
    currentEditorParams: EditParams,
    savedRecipes: List<EditRecipe>,
    exportSettings: ExportSettings,
    bypassClaheAndModels: Boolean,
    onBack: () -> Unit,
    onAddPhotos: () -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearItems: () -> Unit,
    onModeChange: (BatchEditMode) -> Unit,
    onAutoStrengthChange: (Int) -> Unit,
    onSelectRecipe: (String?) -> Unit,
    onToggleStageBypass: () -> Unit,
    onFormatChange: (ExportFormat) -> Unit,
    onQualityChange: (Int) -> Unit,
    onStripExifChange: (Boolean) -> Unit,
    onStartBatch: () -> Unit,
    onCancelBatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, enabled = !state.isRunning) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = if (state.isRunning) OnSurfaceVariant else OnSurface
                    )
                }
                Column {
                    Text(
                        text = "Batch Edit",
                        style = MaterialTheme.typography.titleLarge,
                        color = OnSurface
                    )
                    Text(
                        text = "${state.totalCount} selected • on-device queue",
                        style = MonoXs,
                        color = OnSurfaceVariant
                    )
                }
            }

            StatusPill(
                label = if (state.isRunning) {
                    "${state.processedCount}/${state.totalCount}"
                } else {
                    "Offline"
                },
                dotColor = if (state.isRunning) Primary else OfflineDot
            )
        }

        // Scrollable Body
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Mode & Settings Card
            item(key = "batch_settings") {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Edit Preset",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnSurface
                            )
                            Surface(
                                onClick = { if (!state.isRunning) onToggleStageBypass() },
                                shape = CircleShape,
                                color = if (bypassClaheAndModels) VioletAccent.copy(alpha = 0.2f) else SurfaceHigh,
                                border = BorderStroke(1.dp, if (bypassClaheAndModels) VioletAccent else CardBorder)
                            ) {
                                Text(
                                    text = if (bypassClaheAndModels) "Raw Sliders" else "Full Pipeline",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (bypassClaheAndModels) Primary else OnSurface,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        // Mode Chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BatchEditMode.entries.forEach { mode ->
                                val selected = mode == state.mode
                                Surface(
                                    onClick = { if (!state.isRunning) onModeChange(mode) },
                                    shape = CircleShape,
                                    color = if (selected) PrimaryContainer else SurfaceHigh,
                                    border = if (selected) null else BorderStroke(1.dp, CardBorder)
                                ) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) OnPrimaryContainer else OnSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        // Mode-specific Controls
                        when (state.mode) {
                            BatchEditMode.AUTO_ENHANCE -> {
                                PrecisionSlider(
                                    label = "Enhancement Strength",
                                    valueText = "+${state.autoEnhanceStrength}",
                                    value = state.autoEnhanceStrength.toFloat(),
                                    valueRange = 0f..100f,
                                    bipolar = false,
                                    onValueChange = { v ->
                                        if (!state.isRunning) onAutoStrengthChange(v.roundToInt())
                                    }
                                )
                            }

                            BatchEditMode.CURRENT_EDITS -> {
                                Text(
                                    text = "Applies active editor settings: ${currentEditorParams.summaryLine()}",
                                    style = MonoXs,
                                    color = OnSurfaceVariant
                                )
                            }

                            BatchEditMode.RECIPE -> {
                                if (savedRecipes.isEmpty()) {
                                    Text(
                                        text = "No saved recipes yet. Save one from the editor Adjust tab or Export sheet.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = OnSurfaceVariant
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        savedRecipes.forEach { recipe ->
                                            val selected = recipe.id == state.selectedRecipeId
                                            Surface(
                                                onClick = { if (!state.isRunning) onSelectRecipe(recipe.id) },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (selected) VioletAccent.copy(alpha = 0.22f) else SurfaceHigh,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (selected) VioletAccent else CardBorder
                                                )
                                            ) {
                                                Text(
                                                    text = recipe.name,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = if (selected) OnSurface else OnSurfaceVariant,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Export Format Chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Output Format",
                                style = MaterialTheme.typography.labelMedium,
                                color = OnSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ExportFormat.entries.forEach { format ->
                                    val selected = format == exportSettings.format
                                    Surface(
                                        onClick = { if (!state.isRunning) onFormatChange(format) },
                                        shape = CircleShape,
                                        color = if (selected) PrimaryContainer else SurfaceHigh
                                    ) {
                                        Text(
                                            text = format.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) OnPrimaryContainer else OnSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        if (exportSettings.format.supportsQuality) {
                            PrecisionSlider(
                                label = "Quality",
                                valueText = "${exportSettings.quality}%",
                                value = exportSettings.quality.toFloat(),
                                valueRange = 50f..100f,
                                bipolar = false,
                                onValueChange = { v ->
                                    if (!state.isRunning) onQualityChange(v.roundToInt())
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Strip EXIF metadata",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSurface
                            )
                            ObsidianToggle(
                                checked = exportSettings.stripExif,
                                onCheckedChange = { if (!state.isRunning) onStripExifChange(it) }
                            )
                        }
                    }
                }
            }

            // Progress / Summary Banner
            if (state.isRunning || !state.summaryMessage.isNullOrBlank()) {
                item(key = "batch_progress") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = CardSurface,
                        border = BorderStroke(
                            1.dp,
                            if (state.isRunning) VioletAccent else CardBorder
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (state.isRunning) {
                                        val activeName = state.items.getOrNull(state.currentIndex)?.fileName.orEmpty()
                                        "Processing ${state.currentIndex + 1}/${state.totalCount}: $activeName"
                                    } else {
                                        state.summaryMessage.orEmpty()
                                    },
                                    style = MonoXs,
                                    color = if (state.isRunning) Primary else OnSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (state.isRunning) {
                                    TextButton(onClick = onCancelBatch) {
                                        Text("Cancel", color = ErrorColor, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                            if (state.isRunning) {
                                LinearProgressIndicator(
                                    progress = { state.progress },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(CircleShape),
                                    color = Primary,
                                    trackColor = SurfaceHigh
                                )
                            }
                        }
                    }
                }
            }

            // Queue Header
            item(key = "queue_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Queue (${state.totalCount})",
                        style = MaterialTheme.typography.titleSmall,
                        color = OnSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (state.items.isNotEmpty() && !state.isRunning) {
                            TextButton(onClick = onClearItems) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Clear queue",
                                    tint = OnSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text("Clear", color = OnSurfaceVariant, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        TextButton(onClick = onAddPhotos, enabled = !state.isRunning) {
                            Icon(
                                imageVector = Icons.Outlined.AddPhotoAlternate,
                                contentDescription = "Add photos",
                                tint = Primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Add Photos", color = Primary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Empty Queue State
            if (state.items.isEmpty()) {
                item(key = "empty_queue") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, CardBorder)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp, horizontal = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoLibrary,
                                contentDescription = null,
                                tint = Primary,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Select multiple photos to batch edit",
                                style = MaterialTheme.typography.titleSmall,
                                color = OnSurface
                            )
                            Text(
                                text = "All photos are processed locally and saved to Pictures/PrismForge/.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSurfaceVariant
                            )
                            Spacer(Modifier.height(4.dp))
                            OutlinedButton(
                                onClick = onAddPhotos,
                                border = BorderStroke(1.dp, VioletAccent.copy(alpha = 0.7f)),
                                shape = CircleShape
                            ) {
                                Text("Select Photos", color = Primary)
                            }
                        }
                    }
                }
            } else {
                items(state.items, key = { it.id }) { item ->
                    BatchQueueRow(
                        item = item,
                        canRemove = !state.isRunning,
                        onRemove = { onRemoveItem(item.id) }
                    )
                }
            }
        }

        // Bottom Action Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = ObsidianBg,
            border = BorderStroke(1.dp, CardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val recipeMissing = state.mode == BatchEditMode.RECIPE &&
                    (state.selectedRecipeId == null || savedRecipes.none { it.id == state.selectedRecipeId })
                PrismPrimaryButton(
                    text = if (state.isRunning) {
                        "Processing ${state.processedCount}/${state.totalCount}…"
                    } else if (state.totalCount == 0) {
                        "Add Photos to Start"
                    } else {
                        "Apply & Export ${state.totalCount} Photo${if (state.totalCount == 1) "" else "s"}"
                    },
                    onClick = if (state.totalCount == 0) onAddPhotos else onStartBatch,
                    enabled = !state.isRunning && !(state.totalCount > 0 && recipeMissing),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )
            }
        }
    }
}

@Composable
private fun BatchQueueRow(
    item: BatchPhotoItem,
    canRemove: Boolean,
    onRemove: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CardSurface,
        border = BorderStroke(
            1.dp,
            when (item.status) {
                BatchItemStatus.PROCESSING -> VioletAccent
                BatchItemStatus.FAILED -> ErrorColor.copy(alpha = 0.6f)
                else -> CardBorder
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceHigh)
            ) {
                if (item.uri != null) {
                    AsyncImage(
                        model = item.uri,
                        contentDescription = item.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (item.sampleDrawableRes != null) {
                    Image(
                        painter = painterResource(id = item.sampleDrawableRes),
                        contentDescription = item.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = item.fileName,
                    style = MonoSm,
                    color = OnSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FormatBadge(text = item.formatBadge)
                    val detailText = when (item.status) {
                        BatchItemStatus.PENDING -> "${item.width}×${item.height}"
                        BatchItemStatus.PROCESSING -> "Enhancing & saving…"
                        BatchItemStatus.DONE -> "Saved to PrismForge"
                        BatchItemStatus.FAILED -> item.error ?: "Failed"
                    }
                    Text(
                        text = detailText,
                        style = MonoXs,
                        color = when (item.status) {
                            BatchItemStatus.DONE -> OfflineDot
                            BatchItemStatus.FAILED -> ErrorColor
                            BatchItemStatus.PROCESSING -> Primary
                            BatchItemStatus.PENDING -> OnSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            when (item.status) {
                BatchItemStatus.PROCESSING -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = Primary
                    )
                }
                BatchItemStatus.DONE -> {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = "Saved",
                        tint = OfflineDot,
                        modifier = Modifier.size(20.dp)
                    )
                }
                BatchItemStatus.FAILED -> {
                    Icon(
                        imageVector = Icons.Outlined.ErrorOutline,
                        contentDescription = "Failed",
                        tint = ErrorColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                BatchItemStatus.PENDING -> {
                    if (canRemove) {
                        IconButton(onClick = onRemove, modifier = Modifier.size(28.dp)) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Remove from batch",
                                tint = OnSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
