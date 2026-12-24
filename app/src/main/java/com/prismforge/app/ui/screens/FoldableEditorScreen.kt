package com.prismforge.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prismforge.app.model.AdjustSubTab
import com.prismforge.app.model.EditParams
import com.prismforge.app.model.EditSnapshot
import com.prismforge.app.model.EditorTab
import com.prismforge.app.model.EmbeddedLlmStatus
import com.prismforge.app.pipeline.EditRecipe
import com.prismforge.app.pipeline.SavedLutInfo
import com.prismforge.app.ui.components.BeforeAfterCanvas
import com.prismforge.app.ui.components.ConnectedStatusPill
import com.prismforge.app.ui.components.PrismPrimaryButton
import com.prismforge.app.ui.theme.CardBorder
import com.prismforge.app.ui.theme.CardSurface
import com.prismforge.app.ui.theme.ErrorColor
import com.prismforge.app.ui.theme.MonoSm
import com.prismforge.app.ui.theme.MonoXs
import com.prismforge.app.ui.theme.ObsidianBg
import com.prismforge.app.ui.theme.OnSurface
import com.prismforge.app.ui.theme.OnSurfaceVariant
import com.prismforge.app.ui.theme.Primary
import com.prismforge.app.ui.theme.SheetSurface
import com.prismforge.app.ui.theme.SurfaceHigh
import com.prismforge.app.ui.theme.VioletAccent
import com.prismforge.app.viewmodel.EditorUiState
import kotlin.math.roundToInt

/**
 * Adaptive expanded/unfolded two-pane layout tailored for the Pixel 10 Pro Fold
 * matching foldable_unfolded_workspace/screen.png.
 */
@Composable
fun FoldableEditorScreen(
    uiState: EditorUiState,
    onBack: () -> Unit,
    onCompareToggle: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onOpenExport: () -> Unit,
    onSplitChange: (Float) -> Unit,
    onTabSelect: (EditorTab) -> Unit,
    onOpenUpscaleScreen: () -> Unit,
    onAdjustSubTabChange: (AdjustSubTab) -> Unit,
    onParamChange: ((EditParams) -> EditParams) -> Unit,
    onCommitStep: (String, EditParams) -> Unit,
    onToggleAutoFeature: (String) -> Unit,
    onResetAdjustments: () -> Unit,
    onSelectSnapshot: (EditSnapshot) -> Unit,
    onPromptChange: (String) -> Unit,
    onApplyPrompt: (String) -> Unit,
    onDownloadLlm: () -> Unit = {},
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
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Unified Wide Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = OnSurface
                    )
                }
                Text(
                    text = "PrismForge",
                    style = MaterialTheme.typography.titleMedium,
                    color = OnSurface
                )
                Text(
                    text = uiState.metadata.fileName,
                    style = MonoSm,
                    color = OnSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val isReady = uiState.llmState.status == EmbeddedLlmStatus.READY
                ConnectedStatusPill(
                    label = when (uiState.llmState.status) {
                        EmbeddedLlmStatus.READY -> "Built-In LLM • ${uiState.llmState.backendLabel}"
                        EmbeddedLlmStatus.LOADING -> "Built-In LLM • Loading"
                        EmbeddedLlmStatus.ERROR -> "Heuristics Fallback"
                        EmbeddedLlmStatus.NOT_INSTALLED -> "Built-In AI • Heuristics"
                    },
                    isConnected = isReady
                )
                Surface(
                    onClick = onCompareToggle,
                    shape = CircleShape,
                    color = if (uiState.compareEnabled) SurfaceHigh else Color.Transparent,
                    modifier = Modifier.size(32.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Compare,
                            contentDescription = "Compare",
                            tint = if (uiState.compareEnabled) Primary else OnSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(onClick = onUndo, enabled = uiState.canUndo, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.Undo,
                        contentDescription = "Undo",
                        tint = if (uiState.canUndo) OnSurface else OnSurfaceVariant.copy(alpha = 0.35f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onRedo, enabled = uiState.canRedo, modifier = Modifier.size(32.dp)) {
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
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 7.dp)
                )
            }
        }

        // Two-Pane Adaptive Workspace
        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left Pane: Large Photo Canvas + Compact Telemetry Strip
            Column(
                modifier = Modifier
                    .weight(1.18f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                BeforeAfterCanvas(
                    originalBitmap = uiState.originalPreview,
                    adjustedBitmap = uiState.adjustedPreview,
                    splitPosition = uiState.splitPosition,
                    compareEnabled = uiState.compareEnabled,
                    onSplitChange = onSplitChange,
                    histogram = uiState.histogram,
                    showHistogram = uiState.showHistogram,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = CardSurface,
                    border = BorderStroke(1.dp, CardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${uiState.metadata.width} × ${uiState.metadata.height} • ${uiState.activeEngineStatus.summaryPillText()}",
                            style = MonoXs,
                            color = if (uiState.activeEngineStatus.isInferenceRunning) Primary else OnSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        )
                        Text(
                            text = uiState.editParams.compactReadout(),
                            style = MonoXs,
                            color = Primary
                        )
                    }
                }

                if (!uiState.activeEngineStatus.lastModelError.isNullOrBlank()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, ErrorColor.copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.activeEngineStatus.lastModelError,
                                style = MonoXs,
                                color = ErrorColor,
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

            // Right Pane: Docked Controls Sheet + Inline Prompt Box
            Surface(
                modifier = Modifier
                    .weight(0.82f)
                    .fillMaxHeight(),
                shape = RoundedCornerShape(20.dp),
                color = SheetSurface,
                border = BorderStroke(1.dp, CardBorder)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Compact Header Tabs
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                EditorTab.entries.forEach { tab ->
                                    val selected = tab == uiState.activeTab
                                    Column(
                                        modifier = Modifier
                                            .clickable {
                                                if (tab == EditorTab.UPSCALE) {
                                                    onOpenUpscaleScreen()
                                                } else {
                                                    onTabSelect(tab)
                                                }
                                            }
                                            .padding(horizontal = 4.dp, vertical = 4.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = tab.compactLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (selected) OnSurface else OnSurfaceVariant
                                        )
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 6.dp)
                                                .height(2.dp)
                                                .fillMaxWidth(0.75f)
                                                .background(if (selected) VioletAccent else Color.Transparent)
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = CardBorder, thickness = 1.dp)
                        }

                        // Tool Content (Auto Enhance and AI Prompt are strictly mutually exclusive)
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
                                    useGrid = true,
                                    bypassClaheAndModels = uiState.bypassClaheAndModels,
                                    onToggleStageBypass = onToggleStageBypass
                                )
                            }

                            EditorTab.AI_PROMPT -> {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = CardSurface,
                                    border = BorderStroke(1.dp, CardBorder)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "AI Prompt Mode",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = OnSurface
                                        )
                                        Text(
                                            text = "Describe your edit below to adjust sliders directly without running Auto Enhance first.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnSurfaceVariant
                                        )
                                    }
                                }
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

                            EditorTab.UPSCALE -> Unit
                        }
                    }

                    // Bottom Docked Prompt Input
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, VioletAccent.copy(alpha = 0.7f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            BasicTextField(
                                value = uiState.promptDraft,
                                onValueChange = onPromptChange,
                                textStyle = MaterialTheme.typography.bodySmall.copy(color = OnSurface),
                                cursorBrush = SolidColor(Primary),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (uiState.promptDraft.isEmpty()) {
                                        Text(
                                            text = "Enhance foreground rocks & warm sunset…",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = OnSurfaceVariant
                                        )
                                    }
                                    inner()
                                }
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "${uiState.llmState.backendLabel} • ${uiState.llmState.lastLatencyLabel}",
                                        style = MonoXs,
                                        color = OnSurfaceVariant
                                    )
                                    if (!uiState.llmState.modelInstalled) {
                                        Surface(
                                            onClick = onDownloadLlm,
                                            shape = CircleShape,
                                            color = CardSurface,
                                            border = BorderStroke(1.dp, VioletAccent.copy(alpha = 0.7f))
                                        ) {
                                            Text(
                                                text = "Download LLM",
                                                style = MonoXs,
                                                color = Primary,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                                PrismPrimaryButton(
                                    text = "Apply",
                                    onClick = { onApplyPrompt(uiState.promptDraft) },
                                    enabled = uiState.promptDraft.isNotBlank() && !uiState.llmState.isGenerating,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
