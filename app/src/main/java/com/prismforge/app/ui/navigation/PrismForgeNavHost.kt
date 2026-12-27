package com.prismforge.app.ui.navigation

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.prismforge.app.ui.screens.AiPromptSheet
import com.prismforge.app.ui.screens.BatchEditScreen
import com.prismforge.app.ui.screens.EditorScreen
import com.prismforge.app.ui.screens.ExportSheet
import com.prismforge.app.ui.screens.FoldableEditorScreen
import com.prismforge.app.ui.screens.FullGalleryScreen
import com.prismforge.app.ui.screens.HfModelBrowserSheet
import com.prismforge.app.ui.screens.HomeScreen
import com.prismforge.app.ui.screens.SettingsScreen
import com.prismforge.app.ui.screens.TiledProcessingOverlay
import com.prismforge.app.ui.screens.UpscalePanel
import com.prismforge.app.viewmodel.MainEditorViewModel

object Routes {
    const val HOME = "home"
    const val FULL_GALLERY = "full_gallery"
    const val EDITOR = "editor"
    const val BATCH_EDIT = "batch_edit"
    const val UPSCALE = "upscale"
    const val SETTINGS = "settings"
}

@Composable
fun PrismForgeNavHost(
    widthSizeClass: WindowWidthSizeClass,
    viewModel: MainEditorViewModel = viewModel()
) {
    val navController = rememberNavController()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Real Android Photo Picker (no broad storage permission required)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.loadPickedUri(uri)
            navController.navigate(Routes.EDITOR) {
                launchSingleTop = true
            }
        }
    }

    // Multi-photo Android Photo Picker for Batch Edit
    val batchPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
            }
            viewModel.addBatchUris(uris)
            navController.navigate(Routes.BATCH_EDIT) {
                launchSingleTop = true
            }
        }
    }

    // Offline local model weight picker (.litertlm / .onnx / .tflite copied into filesDir/models/)
    var pendingModelImportId by remember { mutableStateOf<String?>(null) }
    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val modelId = pendingModelImportId
        pendingModelImportId = null
        if (uri != null && modelId != null) {
            viewModel.importLocalModel(modelId, uri)
        }
    }

    // Offline 3D .cube LUT importer (copied into filesDir/recipes/luts/)
    val lutPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCubeLutFromUri(uri)
        }
    }

    val useExpandedFoldableLayout =
        widthSizeClass == WindowWidthSizeClass.Expanded ||
            widthSizeClass == WindowWidthSizeClass.Medium ||
            uiState.previewUnfoldedLayout

    Box(modifier = Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.HOME
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    recentPhotos = uiState.recentPhotos,
                    onPickFromGallery = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onStartBatchEdit = {
                        navController.navigate(Routes.BATCH_EDIT) {
                            launchSingleTop = true
                        }
                    },
                    onOpenPhoto = { photo ->
                        viewModel.loadGalleryPhoto(photo)
                        navController.navigate(Routes.EDITOR) {
                            launchSingleTop = true
                        }
                    },
                    onSeeAllClick = {
                        navController.navigate(Routes.FULL_GALLERY)
                    },
                    onOpenSettings = {
                        navController.navigate(Routes.SETTINGS)
                    }
                )
            }

            composable(Routes.FULL_GALLERY) {
                FullGalleryScreen(
                    photos = uiState.recentPhotos,
                    onBack = { navController.popBackStack() },
                    onOpenPhoto = { photo ->
                        viewModel.loadGalleryPhoto(photo)
                        navController.navigate(Routes.EDITOR) {
                            launchSingleTop = true
                        }
                    },
                    onOpenBatchEdit = {
                        navController.navigate(Routes.BATCH_EDIT) {
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(Routes.BATCH_EDIT) {
                BatchEditScreen(
                    state = uiState.batchEditState,
                    currentEditorParams = uiState.editParams,
                    savedRecipes = uiState.savedRecipes,
                    exportSettings = uiState.exportSettings,
                    bypassClaheAndModels = uiState.bypassClaheAndModels,
                    onBack = { navController.popBackStack() },
                    onAddPhotos = {
                        batchPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRemoveItem = viewModel::removeBatchItem,
                    onClearItems = viewModel::clearBatchItems,
                    onModeChange = viewModel::setBatchEditMode,
                    onAutoStrengthChange = viewModel::setBatchAutoEnhanceStrength,
                    onSelectRecipe = viewModel::selectBatchRecipe,
                    onToggleStageBypass = viewModel::toggleStageBypass,
                    onFormatChange = viewModel::updateExportFormat,
                    onQualityChange = viewModel::updateExportQuality,
                    onStripExifChange = viewModel::toggleStripExif,
                    onStartBatch = viewModel::runBatchEdit,
                    onCancelBatch = viewModel::cancelBatchEdit
                )
            }

            composable(Routes.EDITOR) {
                if (useExpandedFoldableLayout) {
                    FoldableEditorScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onCompareToggle = viewModel::toggleCompare,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onOpenExport = { viewModel.setExportSheetVisible(true) },
                        onSplitChange = viewModel::setSplitPosition,
                        onTabSelect = viewModel::setActiveTab,
                        onOpenUpscaleScreen = { navController.navigate(Routes.UPSCALE) },
                        onAdjustSubTabChange = viewModel::setActiveAdjustSubTab,
                        onParamChange = { transform -> viewModel.updateParams(transform) },
                        onCommitStep = viewModel::commitEditStep,
                        onToggleAutoFeature = viewModel::toggleAutoFeature,
                        onResetAdjustments = viewModel::resetAdjustments,
                        onSelectSnapshot = viewModel::selectSnapshot,
                        onPromptChange = viewModel::updatePromptDraft,
                        onApplyPrompt = { prompt -> viewModel.submitAiPrompt(prompt) },
                        onDownloadLlm = { viewModel.openHfBrowserForSlot("prompt_llm") },
                        onToggleStageBypass = viewModel::toggleStageBypass,
                        onSaveRecipe = viewModel::saveCurrentRecipe,
                        onApplyRecipe = viewModel::applyRecipe,
                        onDeleteRecipe = viewModel::deleteRecipe,
                        onImportCubeLut = { lutPickerLauncher.launch(arrayOf("*/*")) },
                        onSelectLut = viewModel::selectSavedLut,
                        onLutIntensityChange = viewModel::updateLutIntensity,
                        onDismissModelError = viewModel::dismissModelError
                    )
                } else {
                    EditorScreen(
                        uiState = uiState,
                        onBack = { navController.popBackStack() },
                        onCompareToggle = viewModel::toggleCompare,
                        onUndo = viewModel::undo,
                        onRedo = viewModel::redo,
                        onOpenExport = { viewModel.setExportSheetVisible(true) },
                        onSplitChange = viewModel::setSplitPosition,
                        onTabSelect = viewModel::setActiveTab,
                        onOpenUpscaleScreen = { navController.navigate(Routes.UPSCALE) },
                        onOpenAiPromptSheet = { viewModel.setAiPromptSheetVisible(true) },
                        onAdjustSubTabChange = viewModel::setActiveAdjustSubTab,
                        onParamChange = { transform -> viewModel.updateParams(transform) },
                        onCommitStep = viewModel::commitEditStep,
                        onToggleAutoFeature = viewModel::toggleAutoFeature,
                        onResetAdjustments = viewModel::resetAdjustments,
                        onSelectSnapshot = viewModel::selectSnapshot,
                        onToggleStageBypass = viewModel::toggleStageBypass,
                        onSaveRecipe = viewModel::saveCurrentRecipe,
                        onApplyRecipe = viewModel::applyRecipe,
                        onDeleteRecipe = viewModel::deleteRecipe,
                        onImportCubeLut = { lutPickerLauncher.launch(arrayOf("*/*")) },
                        onSelectLut = viewModel::selectSavedLut,
                        onLutIntensityChange = viewModel::updateLutIntensity,
                        onDismissModelError = viewModel::dismissModelError
                    )
                }
            }

            composable(Routes.UPSCALE) {
                UpscalePanel(
                    metadata = uiState.metadata,
                    originalBitmap = uiState.originalPreview,
                    adjustedBitmap = uiState.adjustedPreview,
                    selectedEngine = uiState.selectedUpscaleEngine,
                    onSelectEngine = viewModel::selectUpscaleEngine,
                    onProcessClick = {
                        viewModel.runUpscaleProcessing(
                            onFinished = { navController.popBackStack() }
                        )
                    },
                    onBack = { navController.popBackStack() }
                )
            }

            composable(Routes.SETTINGS) {
                SettingsScreen(
                    llmState = uiState.llmState,
                    localModels = uiState.localModels,
                    modelImportFeedback = uiState.modelImportFeedback,
                    gpuAccelerationEnabled = uiState.gpuAccelerationEnabled,
                    tiledInferenceEnabled = uiState.tiledInferenceEnabled,
                    stripExifByDefault = uiState.exportSettings.stripExif,
                    previewUnfoldedLayout = uiState.previewUnfoldedLayout,
                    fullPipelineEnabled = !uiState.bypassClaheAndModels,
                    hfTokenSet = uiState.hfTokenSet,
                    hfTokenMasked = uiState.hfTokenMasked,
                    hfTokenStatus = uiState.hfTokenStatus,
                    hfTokenVerified = uiState.hfTokenVerified,
                    hfTokenError = uiState.hfTokenError,
                    hfTokenBusy = uiState.hfTokenBusy,
                    hfDownloadProgress = uiState.hfDownloadProgress,
                    hfDownloadBytesLabel = uiState.hfDownloadBytesLabel,
                    activeDownloadModelId = uiState.activeDownloadModelId,
                    lastModelError = uiState.activeEngineStatus.lastModelError,
                    lastCrashLog = uiState.lastCrashLog,
                    onBrowseLlmModels = { viewModel.openHfBrowserForSlot("prompt_llm") },
                    onSaveHfToken = viewModel::saveHfToken,
                    onVerifyHfToken = viewModel::verifyHfToken,
                    onClearHfToken = viewModel::clearHfToken,
                    onBrowseHfModel = viewModel::openHfBrowserForSlot,
                    onCancelModelDownload = viewModel::cancelModelDownload,
                    onVerifyModel = viewModel::verifyLocalModel,
                    onImportModel = { modelId ->
                        pendingModelImportId = modelId
                        modelPickerLauncher.launch(arrayOf("*/*"))
                    },
                    onRemoveModel = viewModel::removeLocalModel,
                    onClearCrashLog = viewModel::clearLastCrashLog,
                    onGpuToggle = viewModel::toggleGpuAcceleration,
                    onTiledToggle = viewModel::toggleTiledInference,
                    onStripExifToggle = viewModel::toggleStripExif,
                    onPreviewUnfoldedToggle = viewModel::togglePreviewUnfoldedLayout,
                    onFullPipelineToggle = { viewModel.toggleStageBypass() },
                    onBack = { navController.popBackStack() }
                )
            }
        }

        // Modal Bottom Sheet: AI Model Library (LiteRT-LM / ONNX / TFLite)
        if (uiState.hfBrowserState.isOpen) {
            HfModelBrowserSheet(
                state = uiState.hfBrowserState,
                localModels = uiState.localModels,
                activeDownloadModelId = uiState.activeDownloadModelId,
                downloadProgress = uiState.hfDownloadProgress,
                downloadBytesLabel = uiState.hfDownloadBytesLabel,
                onQueryChange = viewModel::updateHfBrowserQuery,
                onFilterChange = { filter -> viewModel.searchHfModels(filter = filter) },
                onSearch = { viewModel.searchHfModels() },
                onSelectRepo = viewModel::selectHfRepo,
                onDownloadFile = viewModel::downloadHfFile,
                onCancelDownload = viewModel::cancelModelDownload,
                onVerifyModel = viewModel::verifyLocalModel,
                onDeleteModel = viewModel::removeLocalModel,
                onDismiss = viewModel::closeHfBrowser
            )
        }

        // Modal Bottom Sheet: Built-In AI Assistant (exclusive AI_PROMPT mode)
        if (uiState.activeTab == com.prismforge.app.model.EditorTab.AI_PROMPT && uiState.showAiPromptSheet) {
            AiPromptSheet(
                promptDraft = uiState.promptDraft,
                llmState = uiState.llmState,
                statusMessage = uiState.promptStatusMessage,
                onPromptChange = viewModel::updatePromptDraft,
                onApplyPrompt = { prompt -> viewModel.submitAiPrompt(prompt) },
                onOpenModelDownload = {
                    viewModel.setAiPromptSheetVisible(false)
                    viewModel.openHfBrowserForSlot("prompt_llm")
                },
                onDismiss = { viewModel.setAiPromptSheetVisible(false) }
            )
        }

        // Modal Bottom Sheet: Export Photo
        if (uiState.showExportSheet) {
            ExportSheet(
                metadata = uiState.metadata,
                settings = uiState.exportSettings,
                isExporting = uiState.isExporting,
                feedbackMessage = uiState.exportFeedbackMessage,
                onFormatChange = viewModel::updateExportFormat,
                onQualityChange = viewModel::updateExportQuality,
                onStripExifChange = viewModel::toggleStripExif,
                onKeepSrgbChange = viewModel::toggleKeepSrgb,
                onShareDirectly = {
                    viewModel.prepareShareIntent { shareIntent ->
                        context.startActivity(Intent.createChooser(shareIntent, "Share exported photo"))
                    }
                },
                onSaveToDevice = viewModel::saveExportToDevice,
                onDismiss = { viewModel.setExportSheetVisible(false) },
                recipeFeedbackMessage = uiState.recipeFeedbackMessage,
                onSaveAsRecipe = viewModel::saveCurrentRecipe
            )
        }

        // Overlay: Tiled ONNX / LiteRT Inference Progress
        TiledProcessingOverlay(
            state = uiState.processingState,
            onCancel = viewModel::cancelTiledProcessing
        )
    }
}
