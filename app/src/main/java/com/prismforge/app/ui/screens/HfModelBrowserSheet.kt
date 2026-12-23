package com.prismforge.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismforge.app.data.HfFormatFilter
import com.prismforge.app.data.HfModelFile
import com.prismforge.app.data.HfModelRepo
import com.prismforge.app.model.LocalModelInfo
import com.prismforge.app.pipeline.LocalModelRegistry
import com.prismforge.app.pipeline.RecommendedModel
import com.prismforge.app.ui.components.FormatBadge
import com.prismforge.app.ui.components.PrismPrimaryButton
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
import com.prismforge.app.ui.theme.SheetSurface
import com.prismforge.app.ui.theme.SurfaceHighest
import com.prismforge.app.ui.theme.VioletAccent
import java.util.Locale

@Immutable
data class HfBrowserState(
    val isOpen: Boolean = false,
    val targetModelId: String = "",
    val targetModelName: String = "",
    val targetFileName: String = "",
    val query: String = "",
    val filter: HfFormatFilter = HfFormatFilter.ALL,
    val isSearching: Boolean = false,
    val searchError: String? = null,
    val repos: List<HfModelRepo> = emptyList(),
    val expandedRepoId: String? = null,
    val isLoadingFiles: Boolean = false,
    val filesByRepo: Map<String, List<HfModelFile>> = emptyMap(),
    val filesError: String? = null,
    val downloadError: String? = null,
    val downloadSuccessMessage: String? = null,
    val activeDownloadRepoFileKey: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HfModelBrowserSheet(
    state: HfBrowserState,
    localModels: List<LocalModelInfo>,
    activeDownloadModelId: String?,
    downloadProgress: Float,
    downloadBytesLabel: String,
    onQueryChange: (String) -> Unit,
    onFilterChange: (HfFormatFilter) -> Unit,
    onSearch: () -> Unit,
    onSelectRepo: (String) -> Unit,
    onDownloadFile: (repoId: String, fileName: String, targetModelId: String) -> Unit,
    onCancelDownload: () -> Unit,
    onVerifyModel: (String) -> Unit,
    onDeleteModel: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val installedBySlot = localModels.associateBy { it.id }
    val activeDownloadingName = activeDownloadModelId?.let { id ->
        LocalModelRegistry.supportedModels.firstOrNull { it.id == id }?.name ?: id
    }
    val pct = (downloadProgress * 100f).toInt().coerceIn(0, 100)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SheetSurface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 420.dp, max = 680.dp)
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "AI Model Library",
                        style = MaterialTheme.typography.titleMedium,
                        color = OnSurface
                    )
                    Text(
                        text = "${state.targetModelName} → ${state.targetFileName}",
                        style = MonoXs,
                        color = Primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close model library",
                        tint = OnSurfaceVariant
                    )
                }
            }

            // Search bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    placeholder = {
                        Text("Search .litertlm / .onnx / .tflite…", color = OnSurfaceVariant)
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = OnSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = OnSurface),
                    shape = RoundedCornerShape(12.dp),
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

                PrismPrimaryButton(
                    text = "Search",
                    onClick = onSearch,
                    enabled = !state.isSearching,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
                )
            }

            // Category / Format Filter Chips
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HfFormatFilter.entries.forEach { filter ->
                    val selected = filter == state.filter
                    Surface(
                        modifier = Modifier.clickable { onFilterChange(filter) },
                        shape = CircleShape,
                        color = if (selected) PrimaryContainer else CardSurface,
                        border = if (selected) null else BorderStroke(1.dp, CardBorder)
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) OnPrimaryContainer else OnSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Top Active Download Progress Banner (always visible regardless of scroll position)
            if (activeDownloadModelId != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, VioletAccent)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LinearProgressIndicator(
                            progress = { downloadProgress },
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
                                text = "Downloading ${activeDownloadingName ?: "model"} • $downloadBytesLabel ($pct%)",
                                style = MonoSm,
                                color = OnSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp)
                            )
                            TextButton(
                                onClick = onCancelDownload,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Cancel", color = ErrorColor)
                            }
                        }
                    }
                }
            }

            if (!state.downloadError.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CardSurface,
                    border = BorderStroke(1.5.dp, ErrorColor)
                ) {
                    Text(
                        text = state.downloadError,
                        style = MonoSm,
                        color = ErrorColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            if (!state.downloadSuccessMessage.isNullOrBlank()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CardSurface,
                    border = BorderStroke(1.5.dp, OfflineDot)
                ) {
                    Text(
                        text = state.downloadSuccessMessage,
                        style = MonoSm,
                        color = OfflineDot,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            // Filter curated Featured presets according to active chip, prioritizing the active slot.
            val filteredRecommended = LocalModelRegistry.recommendedModels
                .filter { model ->
                    when (state.filter) {
                        HfFormatFilter.ALL -> true
                        HfFormatFilter.LITERTLM -> model.fileName.endsWith(".litertlm", ignoreCase = true)
                        HfFormatFilter.ONNX -> model.fileName.endsWith(".onnx", ignoreCase = true)
                        HfFormatFilter.TFLITE -> model.fileName.endsWith(".tflite", ignoreCase = true)
                    }
                }
                .sortedByDescending { it.targetSlotId == state.targetModelId }

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                if (filteredRecommended.isNotEmpty()) {
                    item(key = "recommended_header") {
                        Text(
                            text = "Featured • Ready to Download",
                            style = MaterialTheme.typography.titleSmall,
                            color = OnSurface,
                            modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                        )
                    }

                    items(
                        items = filteredRecommended,
                        key = { "rec_${it.targetSlotId}_${it.repoId}_${it.fileName}" }
                    ) { model ->
                        val targetSpec = LocalModelRegistry.supportedModels.firstOrNull { it.id == model.targetSlotId }
                        val slotInfo = installedBySlot[model.targetSlotId]
                        val itemKey = "${model.repoId}/${model.fileName}"
                        val isDownloadingThis = activeDownloadModelId == model.targetSlotId &&
                            (state.activeDownloadRepoFileKey == null || state.activeDownloadRepoFileKey == itemKey)

                        RecommendedModelCard(
                            model = model,
                            targetLocalFileName = targetSpec?.fileName ?: model.targetSlotId,
                            slotInfo = slotInfo,
                            isForActiveSlot = model.targetSlotId == state.targetModelId,
                            isDownloadBusy = activeDownloadModelId != null,
                            isDownloadingThis = isDownloadingThis,
                            downloadProgress = downloadProgress,
                            downloadBytesLabel = downloadBytesLabel,
                            onDownload = {
                                onDownloadFile(model.repoId, model.fileName, model.targetSlotId)
                            },
                            onCancelDownload = onCancelDownload,
                            onVerify = { onVerifyModel(model.targetSlotId) },
                            onDelete = { onDeleteModel(model.targetSlotId) }
                        )
                    }
                }

                item(key = "search_results_header") {
                    Column(
                        modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        HorizontalDivider(color = CardBorder, thickness = 1.dp)
                        Text(
                            text = "Hugging Face Hub Results",
                            style = MaterialTheme.typography.titleSmall,
                            color = OnSurface,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                when {
                    state.isSearching -> {
                        item(key = "search_loading") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 20.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Primary
                                )
                                Text(
                                    text = "  Searching Hugging Face Hub…",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = OnSurfaceVariant
                                )
                            }
                        }
                    }

                    !state.searchError.isNullOrBlank() -> {
                        item(key = "search_error") {
                            Text(
                                text = state.searchError,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorColor,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }

                    state.repos.isEmpty() -> {
                        item(key = "search_empty") {
                            Text(
                                text = "No matching repositories found. Try a broader query or switch the format filter to All.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSurfaceVariant,
                                modifier = Modifier.padding(vertical = 8.dp)
                            )
                        }
                    }

                    else -> {
                        items(state.repos, key = { it.id }) { repo ->
                            val isExpanded = state.expandedRepoId == repo.id
                            val files = state.filesByRepo[repo.id]
                            HfRepoCard(
                                repo = repo,
                                isExpanded = isExpanded,
                                isLoadingFiles = isExpanded && state.isLoadingFiles,
                                filesError = if (isExpanded) state.filesError else null,
                                files = files,
                                activeDownloadRepoFileKey = state.activeDownloadRepoFileKey,
                                isDownloadBusy = activeDownloadModelId != null,
                                downloadProgress = downloadProgress,
                                downloadBytesLabel = downloadBytesLabel,
                                onToggleExpand = { onSelectRepo(repo.id) },
                                onDownloadFile = { fileName ->
                                    val inferredSlot = inferTargetSlot(fileName, state.targetModelId)
                                    onDownloadFile(repo.id, fileName, inferredSlot)
                                },
                                onCancelDownload = onCancelDownload
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecommendedModelCard(
    model: RecommendedModel,
    targetLocalFileName: String,
    slotInfo: LocalModelInfo?,
    isForActiveSlot: Boolean,
    isDownloadBusy: Boolean,
    isDownloadingThis: Boolean,
    downloadProgress: Float,
    downloadBytesLabel: String,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onVerify: () -> Unit,
    onDelete: () -> Unit
) {
    val isInstalled = slotInfo?.statusLabel?.startsWith("Installed") == true
    val pct = (downloadProgress * 100f).toInt().coerceIn(0, 100)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CardSurface,
        border = BorderStroke(
            width = if (isForActiveSlot || isDownloadingThis) 1.5.dp else 1.dp,
            color = when {
                isDownloadingThis -> VioletAccent
                isForActiveSlot -> VioletAccent
                else -> CardBorder
            }
        )
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = model.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = OnSurface,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 8.dp)
                )
                FormatBadge(text = model.slotBadge)
            }

            // Badges row: Quantization / Format, No Token vs Token Required, Installed / Active
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val fmtBadge = when {
                    model.fileName.endsWith(".litertlm", true) -> "LITERTLM"
                    model.fileName.endsWith(".tflite", true) -> "TFLITE"
                    else -> "ONNX"
                }
                FormatBadge(text = if (model.quantLabel.isNotBlank()) "$fmtBadge • ${model.quantLabel}" else fmtBadge)

                TokenAccessPill(isGated = model.isGated)

                if (isInstalled) {
                    Surface(
                        shape = CircleShape,
                        color = ObsidianBg,
                        border = BorderStroke(1.dp, OfflineDot.copy(alpha = 0.7f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = OfflineDot,
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = if (slotInfo.isActive) "Active" else "Installed",
                                style = MonoXs,
                                color = OfflineDot
                            )
                        }
                    }
                }
            }

            Text(
                text = model.description,
                style = MaterialTheme.typography.bodySmall,
                color = OnSurfaceVariant
            )

            Text(
                text = "${model.runtimeLabel} • ${model.sizeHint} • ${model.tileHint}",
                style = MonoXs,
                color = Primary
            )

            if (!slotInfo?.verifyStatus.isNullOrBlank()) {
                Text(
                    text = slotInfo.verifyStatus,
                    style = MonoXs,
                    color = if (slotInfo.verifyStatus.startsWith("Valid")) OfflineDot else ErrorColor
                )
            }

            if (isDownloadingThis) {
                LinearProgressIndicator(
                    progress = { downloadProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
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
                        text = "$downloadBytesLabel ($pct%)",
                        style = MonoXs,
                        color = OnSurfaceVariant
                    )
                    TextButton(
                        onClick = onCancelDownload,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("Cancel", style = MaterialTheme.typography.labelSmall, color = ErrorColor)
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Slot: $targetLocalFileName",
                        style = MonoXs,
                        color = OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isInstalled) {
                            OutlinedButton(
                                onClick = onVerify,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, CardBorder),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.VerifiedUser,
                                    contentDescription = "Verify",
                                    tint = Primary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = " Verify",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = OnSurface
                                )
                            }
                            IconButton(
                                onClick = onDelete,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Delete model",
                                    tint = ErrorColor,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        PrismPrimaryButton(
                            text = if (isInstalled) "Replace" else "Download",
                            onClick = onDownload,
                            enabled = !isDownloadBusy,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Outlined.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HfRepoCard(
    repo: HfModelRepo,
    isExpanded: Boolean,
    isLoadingFiles: Boolean,
    filesError: String?,
    files: List<HfModelFile>?,
    activeDownloadRepoFileKey: String?,
    isDownloadBusy: Boolean,
    downloadProgress: Float,
    downloadBytesLabel: String,
    onToggleExpand: () -> Unit,
    onDownloadFile: (String) -> Unit,
    onCancelDownload: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CardSurface,
        border = BorderStroke(
            width = if (isExpanded) 1.5.dp else 1.dp,
            color = if (isExpanded) VioletAccent else CardBorder
        )
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = repo.id,
                        style = MonoSm,
                        color = OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatDownloadCount(repo.downloads)} downloads",
                            style = MaterialTheme.typography.bodySmall,
                            color = OnSurfaceVariant
                        )
                        TokenAccessPill(isGated = repo.isGated)
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                    contentDescription = if (isExpanded) "Collapse files" else "View files",
                    tint = OnSurfaceVariant
                )
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = CardBorder, thickness = 1.dp)

                    when {
                        isLoadingFiles -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(vertical = 8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp,
                                    color = Primary
                                )
                                Text(
                                    text = "Listing .litertlm / .onnx / .tflite files…",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = OnSurfaceVariant
                                )
                            }
                        }

                        !filesError.isNullOrBlank() -> {
                            Text(
                                text = filesError,
                                style = MaterialTheme.typography.bodySmall,
                                color = ErrorColor
                            )
                        }

                        files.isNullOrEmpty() -> {
                            Text(
                                text = "No .litertlm, .onnx, or .tflite files found in this repo.",
                                style = MaterialTheme.typography.bodySmall,
                                color = OnSurfaceVariant
                            )
                        }

                        else -> {
                            files.forEach { file ->
                                val itemKey = "${repo.id}/${file.rfilename}"
                                val isDownloadingThis = activeDownloadRepoFileKey == itemKey
                                val pct = (downloadProgress * 100f).toInt().coerceIn(0, 100)

                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .padding(end = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Text(
                                                text = file.rfilename,
                                                style = MonoXs,
                                                color = OnSurface,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                FormatBadge(text = detectFormatQuantBadge(file.rfilename))
                                                Text(
                                                    text = file.sizeBytes?.let { LocalModelRegistry.formatFileSize(it) }
                                                        ?: "Size unknown",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = OnSurfaceVariant
                                                )
                                            }
                                        }

                                        if (!isDownloadingThis) {
                                            PrismPrimaryButton(
                                                text = "Download",
                                                onClick = { onDownloadFile(file.rfilename) },
                                                enabled = !isDownloadBusy,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Outlined.Download,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                }
                                            )
                                        }
                                    }

                                    if (isDownloadingThis) {
                                        LinearProgressIndicator(
                                            progress = { downloadProgress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(5.dp)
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
                                                text = "$downloadBytesLabel ($pct%)",
                                                style = MonoXs,
                                                color = OnSurfaceVariant
                                            )
                                            TextButton(
                                                onClick = onCancelDownload,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("Cancel", style = MaterialTheme.typography.labelSmall, color = ErrorColor)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TokenAccessPill(isGated: Boolean) {
    Surface(
        shape = CircleShape,
        color = ObsidianBg,
        border = BorderStroke(1.dp, if (isGated) Primary.copy(alpha = 0.6f) else CardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (isGated) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = Primary,
                    modifier = Modifier.size(10.dp)
                )
            }
            Text(
                text = if (isGated) "Token Required" else "No Token",
                style = MonoXs,
                color = if (isGated) Primary else OnSurfaceVariant
            )
        }
    }
}

private fun detectFormatQuantBadge(filename: String): String {
    val lower = filename.lowercase(Locale.US)
    val format = when {
        lower.endsWith(".litertlm") -> "LITERTLM"
        lower.endsWith(".tflite") -> "TFLITE"
        else -> "ONNX"
    }
    val quant = when {
        "q8" in lower -> "Q8"
        "q4" in lower || "int4" in lower -> "INT4"
        "fp16" in lower || "f16" in lower -> "FP16"
        "fp32" in lower || "f32" in lower -> "FP32"
        "int8" in lower -> "INT8"
        else -> ""
    }
    return if (quant.isNotEmpty()) "$format • $quant" else format
}

private fun inferTargetSlot(filename: String, defaultSlotId: String): String {
    val lower = filename.lowercase(Locale.US)
    return if (lower.endsWith(".litertlm")) "prompt_llm" else defaultSlotId
}

private fun formatDownloadCount(count: Long): String = when {
    count >= 1_000_000 -> String.format(Locale.US, "%.1fM", count / 1_000_000.0)
    count >= 1_000 -> String.format(Locale.US, "%.1fK", count / 1_000.0)
    else -> count.toString()
}
