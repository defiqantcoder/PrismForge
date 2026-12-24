package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Hd
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismforge.app.model.AdjustSubTab
import com.prismforge.app.model.AutoEnhanceToggles
import com.prismforge.app.model.EditParams
import com.prismforge.app.model.EditSnapshot
import com.prismforge.app.model.EditorTab
import com.prismforge.app.pipeline.EditRecipe
import com.prismforge.app.pipeline.SavedLutInfo
import com.prismforge.app.ui.components.BeforeAfterCanvas
import com.prismforge.app.ui.components.ObsidianToggle
import com.prismforge.app.ui.components.PrecisionSlider
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.components.StatusPill
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.SurfaceHigh
import com.prismforge.app.ui.theme.VioletAccent
import com.prismforge.app.viewmodel.EditorUiState
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    uiState: EditorUiState,
    onBack: () -> Unit,
    onCompareToggle: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenExport: () -> Unit,
    onSplitChange: (Float) -> Unit,
    onTabSelect: (EditorTab) -> Unit,
    onOpenUpscaleScreen: () -> Unit,
    onOpenAiPromptSheet: () -> Unit,
    onAdjustSubTabChange: (AdjustSubTab) -> Unit,
    onParamChange: ((EditParams) -> EditParams) -> Unit,
    onCommitStep: (String, EditParams) -> Unit,
    onToggleAutoFeature: (String) -> Unit,
    onResetAdjustments: () -> Unit,
    onSelectSnapshot: (EditSnapshot) -> Unit,
    onToggleStageBypass: () -> Unit = {},
    onSaveRecipe: (String) -> Unit = {},
    onApplyRecipe: (EditRecipe) -> Unit = {},
    onDeleteRecipe: (String) -> Unit = {},
    onImportCubeLut: () -> Unit = {},
    onSelectLut: (SavedLutInfo?) -> Unit = {},
    onLutIntensityChange: (Int) -> Unit = {},
    onDismissModelError: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isAdjustOrHistory = uiState.activeTab == EditorTab.ADJUST || uiState.activeTab == EditorTab.HISTORY

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back to gallery",
                        tint = OnSurface
                    )
                }
                Column(modifier = Modifier.padding(start = 2.dp, end = 6.dp)) {
                    Text(
                        text = uiState.metadata.fileName,
                        style = MonoSm,
                        color = OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = uiState.metadata.exifSummary,
                        style = com.prismforge.app.ui.theme.MonoXs,
                        color = OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Surface(
                    onClick = onCompareToggle,
                    shape = CircleShape,
                    color = if (uiState.compareEnabled) SurfaceHigh else Color.Transparent,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Compare,
                            contentDescription = "Toggle split comparison",
                            tint = if (uiState.compareEnabled) Primary else OnSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onUndo,
                    enabled = uiState.canUndo,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Undo,
                        contentDescription = "Undo",
                        tint = if (uiState.canUndo) OnSurface else OnSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onRedo,
                    enabled = uiState.canRedo,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Redo,
                        contentDescription = "Redo",
                        tint = if (uiState.canRedo) OnSurface else OnSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                PrismPrimaryButton(
                    text = "Export",
                    onClick = onOpenExport,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        horizontal = 14.dp,
                        vertical = 6.dp
                    ),
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }

        // Scrollable Workspace Body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 4:5 Interactive Photo Canvas (slightly compact when Adjust/History open)
            BeforeAfterCanvas(
                originalBitmap = uiState.originalPreview,
                adjustedBitmap = uiState.adjustedPreview,
                splitPosition = uiState.splitPosition,
                compareEnabled = uiState.compareEnabled,
                onSplitChange = onSplitChange,
                histogram = uiState.histogram,
                showHistogram = uiState.showHistogram && !isAdjustOrHistory,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isAdjustOrHistory) {
                            Modifier.height(250.dp)
                        } else {
                            Modifier.aspectRatio(4f / 4.6f)
                        }
                    )
            )

            // Live Active Engine Status Pill + Fallback Banner
            if (!isAdjustOrHistory) {
                val engineStatus = uiState.activeEngineStatus
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (engineStatus.isInferenceRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(14.dp),
                            strokeWidth = 2.dp,
                            color = Primary
                        )
                    }
                    StatusPill(
                        label = engineStatus.summaryPillText(),
                        dotColor = if (engineStatus.isInferenceRunning) Primary else com.prismforge.app.ui.theme.OfflineDot
                    )
                }

                if (!engineStatus.lastModelError.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, com.prismforge.app.ui.theme.ErrorColor.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = engineStatus.lastModelError,
                                style = com.prismforge.app.ui.theme.MonoXs,
                                color = com.prismforge.app.ui.theme.ErrorColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = onDismissModelError) {
                                Text("Dismiss", style = MaterialTheme.typography.labelSmall, color = OnSurface)
                            }
                        }
                    }
                }
            }

            // Segmented Editor Tabs
            EditorTabBar(
                activeTab = uiState.activeTab,
                onTabSelect = { tab ->
                    when (tab) {
                        EditorTab.UPSCALE -> onOpenUpscaleScreen()
                        EditorTab.AI_PROMPT -> onOpenAiPromptSheet()
                        else -> onTabSelect(tab)
                    }
                }
            )

            // Active Tool Panel
            when (uiState.activeTab) {
                EditorTab.AUTO_ENHANCE -> {
                    AutoEnhancePanel(
                        params = uiState.editParams,
                        toggles = uiState.autoEnhanceToggles,
                        onStrengthChange = { v ->
                            val ratio = v / 55f
                            onParamChange { current ->
                                if (v == 0) {
                                    current.copy(
                                        enhancementStrength = 0,
                                        exposure = 0f,
                                        highlights = 0,
                                        shadows = 0,
                                        contrast = 0,
                                        clarity = 0,
                                        warmth = 0,
                                        dehaze = 0,
                                        denoise = 0,
                                        vibrance = 0
                                    )
                                } else {
                                    current.copy(
                                        enhancementStrength = v,
                                        exposure = (EditParams.AutoEnhancePreset.exposure * ratio).coerceIn(0f, 1.0f),
                                        highlights = (EditParams.AutoEnhancePreset.highlights * ratio).roundToInt().coerceIn(-60, 0),
                                        shadows = (EditParams.AutoEnhancePreset.shadows * ratio).roundToInt().coerceIn(0, 60),
                                        contrast = (EditParams.AutoEnhancePreset.contrast * ratio).roundToInt().coerceIn(0, 45),
                                        clarity = (EditParams.AutoEnhancePreset.clarity * ratio).roundToInt().coerceIn(0, 45),
                                        warmth = (EditParams.AutoEnhancePreset.warmth * ratio).roundToInt().coerceIn(0, 30),
                                        dehaze = (EditParams.AutoEnhancePreset.dehaze * ratio).roundToInt().coerceIn(0, 50),
                                        denoise = (EditParams.AutoEnhancePreset.denoise * ratio).roundToInt().coerceIn(0, 40),
                                        vibrance = (EditParams.AutoEnhancePreset.vibrance * ratio).roundToInt().coerceIn(0, 40)
                                    )
                                }
                            }
                        },
                        onCommitStep = onCommitStep,
                        onToggleFeature = onToggleAutoFeature,
                        bypassClaheAndModels = uiState.bypassClaheAndModels,
                        onToggleStageBypass = onToggleStageBypass
                    )
                }

                EditorTab.ADJUST -> {
                    AdjustPanel(
                        params = uiState.editParams,
                        activeSubTab = uiState.activeAdjustSubTab,
                        onSubTabChange = onAdjustSubTabChange,
                        onParamChange = onParamChange,
                        onCommitStep = onCommitStep,
                        onReset = onResetAdjustments,
                        onDone = { onTabSelect(EditorTab.AUTO_ENHANCE) },
                        showFooterButtons = true,
                        savedRecipes = uiState.savedRecipes,
                        savedLuts = uiState.savedLuts,
                        activeLutInfo = uiState.activeLutInfo,
                        activeLutIntensity = uiState.activeLutIntensity,
                        recipeFeedbackMessage = uiState.recipeFeedbackMessage,
                        onSaveRecipe = onSaveRecipe,
                        onApplyRecipe = onApplyRecipe,
                        onDeleteRecipe = onDeleteRecipe,
                        onImportCubeLut = onImportCubeLut,
                        onSelectLut = onSelectLut,
                        onLutIntensityChange = onLutIntensityChange
                    )
                }

                EditorTab.HISTORY -> {
                    HistorySheet(
                        snapshots = uiState.snapshots,
                        activeSnapshotId = uiState.activeSnapshotId,
                        onSelectSnapshot = onSelectSnapshot,
                        onRevertToOriginal = onResetAdjustments,
                        onDone = { onTabSelect(EditorTab.AUTO_ENHANCE) },
                        showFooterButtons = true
                    )
                }

                else -> Unit
            }
        }

        // Bottom Low-Profile Prompt Bar (visible on Auto Enhance)
        if (uiState.activeTab == EditorTab.AUTO_ENHANCE) {
            Surface(
                onClick = onOpenAiPromptSheet,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                shape = CircleShape,
                color = CardSurface,
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoFixHigh,
                        contentDescription = null,
                        tint = Primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (uiState.promptDraft.isBlank()) {
                            "Prompt PrismForge to fix something…"
                        } else {
                            uiState.promptDraft
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (uiState.promptDraft.isBlank()) OnSurfaceVariant else OnSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = CircleShape,
                        color = SurfaceHigh,
                        modifier = Modifier.size(30.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.ArrowUpward,
                                contentDescription = "Open AI prompt",
                                tint = OnSurface,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EditorTabBar(
    activeTab: EditorTab,
    onTabSelect: (EditorTab) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            EditorTab.entries.forEach { tab ->
                val selected = tab == activeTab
                val icon: ImageVector = when (tab) {
                    EditorTab.AUTO_ENHANCE -> Icons.Outlined.AutoFixHigh
                    EditorTab.ADJUST -> Icons.Outlined.Tune
                    EditorTab.AI_PROMPT -> Icons.Outlined.EditNote
                    EditorTab.UPSCALE -> Icons.Outlined.Hd
                    EditorTab.HISTORY -> Icons.Outlined.History
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onTabSelect(tab) }
                        .padding(top = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = tab.label,
                        tint = if (selected) Primary else OnSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) OnSurface else OnSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp)
                            .height(2.dp)
                            .background(if (selected) VioletAccent else Color.Transparent)
                    )
                }
            }
        }
        HorizontalDivider(color = CardBorder, thickness = 1.dp)
    }
}

@Composable
internal fun AutoEnhancePanel(
    params: EditParams,
    toggles: AutoEnhanceToggles,
    onStrengthChange: (Int) -> Unit,
    onCommitStep: (String, EditParams) -> Unit,
    onToggleFeature: (String) -> Unit,
    useGrid: Boolean = false,
    bypassClaheAndModels: Boolean = false,
    onToggleStageBypass: () -> Unit = {}
) {
    var dragStartParams by remember { mutableStateOf<EditParams?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // A/B Stage Bypass chip: isolate Raw Sliders Only vs Full Pipeline (CIELAB / Zero-DCE / NAFNet)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Pipeline Mode",
                style = MaterialTheme.typography.labelMedium,
                color = OnSurfaceVariant
            )
            Surface(
                onClick = onToggleStageBypass,
                shape = CircleShape,
                color = if (bypassClaheAndModels) VioletAccent.copy(alpha = 0.2f) else CardSurface,
                border = BorderStroke(1.dp, if (bypassClaheAndModels) VioletAccent else CardBorder)
            ) {
                Text(
                    text = if (bypassClaheAndModels) "Raw Sliders Only" else "Full Pipeline",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (bypassClaheAndModels) Primary else OnSurface,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        PrecisionSlider(
            label = "Enhancement Strength",
            valueText = "+${params.enhancementStrength}",
            value = params.enhancementStrength.toFloat(),
            valueRange = 0f..100f,
            bipolar = false,
            onDragStart = { dragStartParams = params },
            onValueChange = { v -> onStrengthChange(v.roundToInt()) },
            onDragEnd = {
                dragStartParams?.let { onCommitStep("Auto Enhance Strength", it) }
                dragStartParams = null
            }
        )

        if (useGrid) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EnhanceFeatureCard(
                        valueText = EditParams.formatSigned(params.shadows),
                        label = "Shadow\nRecovery",
                        checked = toggles.shadowRecovery,
                        onToggle = { onToggleFeature("shadow") },
                        modifier = Modifier.weight(1f)
                    )
                    EnhanceFeatureCard(
                        valueText = "+${params.dehaze}",
                        label = "Dehaze",
                        checked = toggles.dehaze,
                        onToggle = { onToggleFeature("dehaze") },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EnhanceFeatureCard(
                        valueText = EditParams.formatSigned(params.vibrance),
                        label = "Color Pop",
                        checked = toggles.colorPop,
                        onToggle = { onToggleFeature("color") },
                        modifier = Modifier.weight(1f)
                    )
                    EnhanceFeatureCard(
                        valueText = "+${params.denoise}",
                        label = "Denoise",
                        checked = toggles.denoise,
                        onToggle = { onToggleFeature("denoise") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EnhanceFeatureCard(
                    valueText = EditParams.formatSigned(params.shadows),
                    label = "Shadow\nRecovery",
                    checked = toggles.shadowRecovery,
                    onToggle = { onToggleFeature("shadow") },
                    modifier = Modifier.width(126.dp)
                )
                EnhanceFeatureCard(
                    valueText = "+${params.dehaze}",
                    label = "Dehaze",
                    checked = toggles.dehaze,
                    onToggle = { onToggleFeature("dehaze") },
                    modifier = Modifier.width(116.dp)
                )
                EnhanceFeatureCard(
                    valueText = EditParams.formatSigned(params.vibrance),
                    label = "Color Pop",
                    checked = toggles.colorPop,
                    onToggle = { onToggleFeature("color") },
                    modifier = Modifier.width(116.dp)
                )
                EnhanceFeatureCard(
                    valueText = "+${params.denoise}",
                    label = "Denoise",
                    checked = toggles.denoise,
                    onToggle = { onToggleFeature("denoise") },
                    modifier = Modifier.width(116.dp)
                )
            }
        }
    }
}

@Composable
private fun EnhanceFeatureCard(
    valueText: String,
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onToggle,
        modifier = modifier.height(92.dp),
        shape = RoundedCornerShape(16.dp),
        color = CardSurface,
        border = BorderStroke(
            width = if (checked) 1.5.dp else 1.dp,
            color = if (checked) VioletAccent else CardBorder
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = valueText,
                    style = MonoSm,
                    color = if (checked) OnSurface else OnSurfaceVariant
                )
                ObsidianToggle(
                    checked = checked,
                    onCheckedChange = { onToggle() }
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = if (checked) OnSurface else OnSurfaceVariant,
                maxLines = 2
            )
        }
    }
}
