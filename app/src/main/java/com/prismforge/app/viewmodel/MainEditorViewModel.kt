package com.prismforge.app.viewmodel

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.prismforge.app.data.CrashLogStore
import com.prismforge.app.data.ExifUtils
import com.prismforge.app.data.HfDownloadResult
import com.prismforge.app.data.HfFormatFilter
import com.prismforge.app.data.HfTokenStore
import com.prismforge.app.data.HfVerifyResult
import com.prismforge.app.data.HistoryStore
import com.prismforge.app.data.HuggingFaceModelClient
import com.prismforge.app.data.PersistedPhotoRecord
import com.prismforge.app.ui.screens.HfBrowserState
import com.prismforge.app.data.SampleGallery
import com.prismforge.app.data.UserPreferencesRepository
import com.prismforge.app.model.ActiveEngineStatus
import com.prismforge.app.model.AdjustSubTab
import com.prismforge.app.model.AutoEnhanceToggles
import com.prismforge.app.model.BatchEditMode
import com.prismforge.app.model.BatchEditState
import com.prismforge.app.model.BatchItemStatus
import com.prismforge.app.model.BatchPhotoItem
import com.prismforge.app.model.EditParams
import com.prismforge.app.model.EditSnapshot
import com.prismforge.app.model.EditorTab
import com.prismforge.app.model.EmbeddedLlmState
import com.prismforge.app.model.EmbeddedLlmStatus
import com.prismforge.app.model.ExportFormat
import com.prismforge.app.model.ExportSettings
import com.prismforge.app.model.GalleryPhoto
import com.prismforge.app.model.HistogramData
import com.prismforge.app.model.LocalModelInfo
import com.prismforge.app.model.PhotoMetadata
import com.prismforge.app.model.ProcessingState
import com.prismforge.app.model.UpscaleEngine
import com.prismforge.app.pipeline.CielabClaheEnhancer
import com.prismforge.app.pipeline.ColorEnhancer
import com.prismforge.app.pipeline.ColorMatrixEnhancer
import com.prismforge.app.pipeline.CubeLut
import com.prismforge.app.pipeline.EditRecipe
import com.prismforge.app.pipeline.EmbeddedLlmEngine
import com.prismforge.app.pipeline.EmbeddedLlmResult
import com.prismforge.app.pipeline.EnhanceTelemetry
import com.prismforge.app.pipeline.ExportManager
import com.prismforge.app.pipeline.ImagePreviewPipeline
import com.prismforge.app.pipeline.LiteRtZeroDceRunner
import com.prismforge.app.pipeline.LocalModelRegistry
import com.prismforge.app.pipeline.LutRecipeStore
import com.prismforge.app.pipeline.OnnxNafnetDenoiser
import com.prismforge.app.pipeline.OnnxSessionCache
import com.prismforge.app.pipeline.OnnxTiledUpscaler
import com.prismforge.app.pipeline.SavedLutInfo
import com.prismforge.app.pipeline.TileProcessor
import com.prismforge.app.pipeline.TiledSharpenUpscaler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

data class EditorUiState(
    val selectedUri: Uri? = null,
    val selectedSampleRes: Int? = SampleGallery.items.first().sampleDrawableRes,
    val metadata: PhotoMetadata = PhotoMetadata(),
    val originalPreview: Bitmap? = null,
    val adjustedPreview: Bitmap? = null,
    val histogram: HistogramData = HistogramData.Empty,
    val recentPhotos: List<GalleryPhoto> = SampleGallery.items,

    // Non-destructive edit state
    val editParams: EditParams = EditParams.StartupAutoEnhance,
    val autoEnhanceToggles: AutoEnhanceToggles = AutoEnhanceToggles(),
    val splitPosition: Float = 0.5f,
    val compareEnabled: Boolean = true,
    val showHistogram: Boolean = true,
    val activeTab: EditorTab = EditorTab.AUTO_ENHANCE,
    val lastNonAiTab: EditorTab = EditorTab.AUTO_ENHANCE,
    val activeAdjustSubTab: AdjustSubTab = AdjustSubTab.LIGHT,

    // Undo / Redo + named snapshots
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val snapshots: List<EditSnapshot> = emptyList(),
    val activeSnapshotId: String? = null,

    // Upscale
    val selectedUpscaleEngine: UpscaleEngine = UpscaleEngine.REAL_ESRGAN_2X,
    val processingState: ProcessingState = ProcessingState(),

    // Embedded On-Device LLM (LiteRT-LM + instant heuristics fallback)
    val llmState: EmbeddedLlmState = EmbeddedLlmState(),
    val promptDraft: String = "",
    val promptStatusMessage: String? = null,

    // Sheets / dialogs
    val showAiPromptSheet: Boolean = false,
    val showExportSheet: Boolean = false,

    // Export
    val exportSettings: ExportSettings = ExportSettings(),
    val isExporting: Boolean = false,
    val exportFeedbackMessage: String? = null,

    // Settings & local models
    val localModels: List<LocalModelInfo> = SampleGallery.defaultLocalModels,
    val modelImportFeedback: String? = null,
    val gpuAccelerationEnabled: Boolean = true,
    val tiledInferenceEnabled: Boolean = true,
    val previewUnfoldedLayout: Boolean = false,

    // Optional BYOK Hugging Face Model Hub (encrypted via Android Keystore)
    val hfTokenSet: Boolean = false,
    val hfTokenMasked: String = "",
    val hfTokenStatus: String = "Not Set",
    val hfTokenVerified: Boolean = false,
    val hfTokenError: Boolean = false,
    val hfTokenBusy: Boolean = false,
    val hfDownloadProgress: Float = 0f,
    val hfDownloadBytesLabel: String = "",
    val activeDownloadModelId: String? = null,
    val hfBrowserState: HfBrowserState = HfBrowserState(),

    // Active engine telemetry & crash protection
    val activeEngineStatus: ActiveEngineStatus = ActiveEngineStatus(),
    val lastCrashLog: String? = null,

    // Pipeline stage isolation (default: Raw Sliders Only / ColorMatrix; Full Pipeline is opt-in)
    val bypassClaheAndModels: Boolean = true,

    // Local preset recipes & 3D .cube LUTs (filesDir/recipes/)
    val savedRecipes: List<EditRecipe> = emptyList(),
    val savedLuts: List<SavedLutInfo> = emptyList(),
    val activeLutInfo: SavedLutInfo? = null,
    val activeLutIntensity: Int = 100,
    val recipeFeedbackMessage: String? = null,

    // Batch editing queue & progress
    val batchEditState: BatchEditState = BatchEditState()
)

class MainEditorViewModel(application: Application) : AndroidViewModel(application) {

    private val embeddedLlmEngine = EmbeddedLlmEngine(
        context = application,
        useGpuProvider = { _uiState.value.gpuAccelerationEnabled }
    )
    private val hfTokenStore = HfTokenStore(application)
    private val hfModelClient = HuggingFaceModelClient()
    private val historyStore = HistoryStore(java.io.File(application.filesDir, HistoryStore.DIR_NAME))
    private val recipeStore = LutRecipeStore(java.io.File(application.filesDir, LutRecipeStore.DIR_NAME))
    private var activeCubeLut: CubeLut? = null
    private val preferencesRepository = UserPreferencesRepository(application)
    private var activePhotoId: String = SampleGallery.items.first().id
    private var modelDownloadJob: Job? = null
    private var hfSearchJob: Job? = null
    private val onnxSessionCache = OnnxSessionCache()
    private val nafnetDenoiser = OnnxNafnetDenoiser(
        context = application,
        sessionCache = onnxSessionCache,
        useHardwareAccelerationProvider = { _uiState.value.gpuAccelerationEnabled }
    )
    private val zeroDceRunner = LiteRtZeroDceRunner(
        context = application,
        useHardwareAccelerationProvider = { _uiState.value.gpuAccelerationEnabled }
    )
    private val fallbackMatrixEnhancer: ColorEnhancer = ColorMatrixEnhancer()
    private val colorEnhancer: ColorEnhancer = CielabClaheEnhancer(
        nafnetDenoiser = nafnetDenoiser,
        zeroDceRunner = zeroDceRunner,
        onTelemetry = { telemetry -> applyEnhanceTelemetry(telemetry) }
    )
    private var fullResUpscaled: Bitmap? = null
    private var interactivePreviewBase: Bitmap? = null
    private val undoStack = ArrayDeque<EditParams>()
    private val redoStack = ArrayDeque<EditParams>()

    private var previewJob: Job? = null
    private var settledPreviewJob: Job? = null
    private val previewMutex = Mutex()
    @Volatile
    private var lastCielabDurationMs: Long = 0L
    private var tileProcessingJob: Job? = null
    private var batchEditJob: Job? = null

    private val _uiState = MutableStateFlow(EditorUiState())
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    init {
        val models = decorateModelsWithActiveState(LocalModelRegistry.inspectModels(application))
        val llmProbe = embeddedLlmEngine.probeStatus()
        val hasSavedHfToken = hfTokenStore.hasToken()
        val lastCrash = CrashLogStore.readLastError(application)
        val maskedHfToken = if (hasSavedHfToken) {
            HfTokenStore.maskToken(hfTokenStore.readToken())
        } else {
            ""
        }
        val persistedPhotos = historyStore.loadRecentPhotos().mapIndexed { idx, record ->
            historyStore.toGalleryPhoto(record, sortOrder = idx - 100)
        }
        val combinedRecent = if (persistedPhotos.isNotEmpty()) {
            persistedPhotos + SampleGallery.items
        } else {
            SampleGallery.items
        }
        _uiState.update {
            it.copy(
                localModels = models,
                llmState = EmbeddedLlmState(
                    status = if (llmProbe.modelInstalled) EmbeddedLlmStatus.READY else EmbeddedLlmStatus.NOT_INSTALLED,
                    activeModelName = llmProbe.modelName,
                    backendLabel = llmProbe.backendLabel,
                    modelInstalled = llmProbe.modelInstalled,
                    lastError = llmProbe.lastError
                ),
                recentPhotos = combinedRecent,
                hfTokenSet = hasSavedHfToken,
                hfTokenMasked = maskedHfToken,
                hfTokenStatus = if (hasSavedHfToken) "Saved" else "Not Set",
                lastCrashLog = lastCrash,
                activeEngineStatus = computeBaselineEngineStatus(gpuEnabled = true, rawSlidersOnly = true)
            )
        }

        // Observe persisted DataStore preferences immediately on cold start.
        viewModelScope.launch {
            var isFirstEmission = true
            preferencesRepository.preferencesFlow.collect { prefs ->
                _uiState.update { state ->
                    val updatedEngineStatus = if (isFirstEmission) {
                        computeBaselineEngineStatus(prefs.gpuAccelerationEnabled, state.bypassClaheAndModels)
                    } else {
                        state.activeEngineStatus.copy(
                            hardwareLabel = if (prefs.gpuAccelerationEnabled) "GPU" else "CPU"
                        )
                    }
                    state.copy(
                        gpuAccelerationEnabled = prefs.gpuAccelerationEnabled,
                        tiledInferenceEnabled = prefs.tiledInferenceEnabled,
                        previewUnfoldedLayout = prefs.previewUnfoldedLayout,
                        activeEngineStatus = updatedEngineStatus,
                        exportSettings = state.exportSettings.copy(
                            format = prefs.lastExportFormat,
                            quality = prefs.lastExportQuality,
                            stripExif = prefs.stripExifByDefault,
                            keepSrgb = prefs.keepSrgbByDefault
                        )
                    )
                }
                isFirstEmission = false
            }
        }

        // Load saved local recipes & .cube LUTs off the main thread.
        viewModelScope.launch(Dispatchers.IO) {
            val recipes = recipeStore.loadRecipes()
            val luts = recipeStore.listCubeLuts()
            _uiState.update { state ->
                state.copy(savedRecipes = recipes, savedLuts = luts)
            }
        }

        val initialPhoto = combinedRecent.first()
        loadGalleryPhoto(initialPhoto)
    }

    fun loadPickedUri(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val bitmap = ImagePreviewPipeline.decodePreviewBitmap(
                context = context,
                uri = uri,
                sampleDrawableRes = null
            )
            val fallbackW = bitmap?.width ?: 4032
            val fallbackH = bitmap?.height ?: 3024
            val metadata = ExifUtils.readMetadata(context, uri, fallbackW, fallbackH)
            val photoId = "uri_${uri}"
            val mp = ((metadata.width.toLong() * metadata.height.toLong()) / 1_000_000f).coerceAtLeast(1f)

            val newGalleryItem = GalleryPhoto(
                id = photoId,
                fileName = metadata.fileName,
                formatBadge = metadata.formatLabel.take(4),
                resolutionLabel = metadata.megapixelsLabel.replace(" ", ""),
                relativeDate = "Just now",
                megapixels = mp,
                sortOrder = -1,
                width = metadata.width,
                height = metadata.height,
                exifSummary = metadata.exifSummary,
                sampleDrawableRes = null,
                uri = uri
            )

            activePhotoId = photoId
            fullResUpscaled = null
            interactivePreviewBase = bitmap?.let { capBitmapEdge(it, INTERACTIVE_PREVIEW_EDGE_PX) }
            withContext(Dispatchers.IO) {
                historyStore.upsertRecentPhoto(
                    PersistedPhotoRecord(
                        id = photoId,
                        fileName = metadata.fileName,
                        uriString = uri.toString(),
                        width = metadata.width,
                        height = metadata.height,
                        formatBadge = newGalleryItem.formatBadge,
                        exifSummary = metadata.exifSummary,
                        lastEditedEpochMs = System.currentTimeMillis(),
                        megapixels = mp
                    )
                )
            }

            // Keep Auto Enhance strictly opt-in: new gallery imports start from a clean EditParams.Default baseline.
            val initialParams = EditParams.Default
            resetStacksWithInitialSnapshots(metadata, initialParams)
            persistCurrentSnapshots()
            _uiState.update { state ->
                val deduped = state.recentPhotos.filterNot { it.uri == uri || it.id == photoId }
                state.copy(
                    selectedUri = uri,
                    selectedSampleRes = null,
                    metadata = metadata,
                    originalPreview = bitmap,
                    adjustedPreview = bitmap,
                    editParams = initialParams,
                    activeTab = EditorTab.AUTO_ENHANCE,
                    splitPosition = 0.5f,
                    compareEnabled = true,
                    recentPhotos = listOf(newGalleryItem) + deduped,
                    exportFeedbackMessage = null
                )
            }
            bitmap?.let { recomputePreviewAndHistogram(it, initialParams) }
        }
    }

    fun loadGalleryPhoto(photo: GalleryPhoto) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val bitmap = ImagePreviewPipeline.decodePreviewBitmap(
                context = context,
                uri = photo.uri,
                sampleDrawableRes = photo.sampleDrawableRes
            )

            // Handle revoked or deleted persisted URI gracefully without crashing.
            if (bitmap == null && photo.uri != null) {
                withContext(Dispatchers.IO) {
                    historyStore.removeRecentPhoto(photo.id)
                }
                val fallbackSample = SampleGallery.items.first()
                _uiState.update { state ->
                    state.copy(
                        recentPhotos = state.recentPhotos.filterNot { it.id == photo.id },
                        exportFeedbackMessage = "Photo permission expired or file was moved."
                    )
                }
                loadGalleryPhoto(fallbackSample)
                return@launch
            }

            activePhotoId = photo.id
            fullResUpscaled = null
            interactivePreviewBase = bitmap?.let { capBitmapEdge(it, INTERACTIVE_PREVIEW_EDGE_PX) }
            val metadata = PhotoMetadata(
                fileName = photo.fileName,
                width = photo.width,
                height = photo.height,
                exifSummary = photo.exifSummary,
                formatLabel = photo.formatBadge
            )

            val savedStack = withContext(Dispatchers.IO) {
                historyStore.loadSnapshotStack(photo.id)
            }
            val initialParams = if (savedStack != null) {
                val activeSnap = savedStack.snapshots.firstOrNull { it.id == savedStack.activeSnapshotId }
                    ?: savedStack.snapshots.first()
                undoStack.clear()
                redoStack.clear()
                _uiState.update {
                    it.copy(
                        snapshots = savedStack.snapshots,
                        activeSnapshotId = activeSnap.id,
                        canUndo = false,
                        canRedo = false
                    )
                }
                activeSnap.params
            } else {
                // Start with Auto Enhance at 75% on startup / new photos without saved edit history.
                val defaults = EditParams.StartupAutoEnhance
                resetStacksWithInitialSnapshots(metadata, defaults)
                defaults
            }

            _uiState.update { state ->
                state.copy(
                    selectedUri = photo.uri,
                    selectedSampleRes = photo.sampleDrawableRes,
                    metadata = metadata,
                    originalPreview = bitmap,
                    adjustedPreview = bitmap,
                    editParams = initialParams,
                    activeTab = EditorTab.AUTO_ENHANCE,
                    splitPosition = 0.5f,
                    compareEnabled = true,
                    exportFeedbackMessage = null
                )
            }
            bitmap?.let { recomputePreviewAndHistogram(it, initialParams) }
        }
    }

    private fun resetStacksWithInitialSnapshots(metadata: PhotoMetadata, activeParams: EditParams) {
        undoStack.clear()
        redoStack.clear()

        val initialSnapshots = if (activeParams.isDefault) {
            listOf(
                EditSnapshot(
                    id = UUID.randomUUID().toString(),
                    title = "Original Import",
                    subtitle = "${metadata.dimensionsLabel} • unmodified source",
                    timestamp = currentTimeLabel(),
                    params = EditParams.Default
                )
            )
        } else {
            undoStack.addLast(EditParams.Default)
            listOf(
                EditSnapshot(
                    id = UUID.randomUUID().toString(),
                    title = "Auto Enhance (${activeParams.enhancementStrength}%)",
                    subtitle = activeParams.summaryLine(),
                    timestamp = currentTimeLabel(),
                    params = activeParams
                ),
                EditSnapshot(
                    id = UUID.randomUUID().toString(),
                    title = "Original Import",
                    subtitle = "${metadata.dimensionsLabel} • unmodified source",
                    timestamp = currentTimeLabel(),
                    params = EditParams.Default
                )
            )
        }

        _uiState.update {
            it.copy(
                snapshots = initialSnapshots,
                activeSnapshotId = initialSnapshots.firstOrNull()?.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
    }

    // --- Live EditParams & Undo/Redo ---

    fun updateParams(
        transform: (EditParams) -> EditParams,
        recordSnapshot: Boolean = false,
        snapshotTitle: String? = null
    ) {
        val current = _uiState.value.editParams
        val next = transform(current).clamped()
        if (next == current && !recordSnapshot) return

        if (recordSnapshot) {
            pushUndo(current)
            addSnapshot(
                title = snapshotTitle ?: "Manual Adjust: ${_uiState.value.activeAdjustSubTab.label}",
                subtitle = next.summaryLine(),
                params = next
            )
        }

        _uiState.update {
            it.copy(
                editParams = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        _uiState.value.originalPreview?.let {
            recomputePreviewAndHistogram(it, next, isInteractive = !recordSnapshot)
        }
    }

    /** Called when user releases a slider drag to commit one clean undo step and settle full preview. */
    fun commitEditStep(label: String, previousParams: EditParams) {
        val current = _uiState.value.editParams
        if (current == previousParams) return
        pushUndo(previousParams)
        addSnapshot(
            title = label,
            subtitle = current.summaryLine(),
            params = current
        )
        _uiState.update {
            it.copy(
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, current, isInteractive = false) }
    }

    fun applyAutoEnhancePreset() {
        val current = _uiState.value.editParams
        val toggles = _uiState.value.autoEnhanceToggles
        val base = EditParams.AutoEnhancePreset
        val preset = base.copy(
            shadows = if (toggles.shadowRecovery) base.shadows else 0,
            dehaze = if (toggles.dehaze) base.dehaze else 0,
            vibrance = if (toggles.colorPop) base.vibrance else 0,
            denoise = if (toggles.denoise) base.denoise else 0
        )
        pushUndo(current)
        addSnapshot(
            title = "Auto Enhance (CIELAB CLAHE)",
            subtitle = "strength +${preset.enhancementStrength} • dehaze +${preset.dehaze} • skin-safe",
            params = preset
        )
        _uiState.update {
            it.copy(
                editParams = preset,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty(),
                promptStatusMessage = "Applied offline CIELAB preset"
            )
        }
        _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, preset) }
    }

    fun toggleAutoFeature(feature: String) {
        val previousParams = _uiState.value.editParams
        val base = EditParams.AutoEnhancePreset
        pushUndo(previousParams)
        _uiState.update { state ->
            val current = state.autoEnhanceToggles
            val updated = when (feature) {
                "shadow" -> current.copy(shadowRecovery = !current.shadowRecovery)
                "dehaze" -> current.copy(dehaze = !current.dehaze)
                "color" -> current.copy(colorPop = !current.colorPop)
                "denoise" -> current.copy(denoise = !current.denoise)
                else -> current
            }
            val nextParams = state.editParams.copy(
                shadows = if (feature == "shadow") (if (updated.shadowRecovery) base.shadows else 0) else state.editParams.shadows,
                dehaze = if (feature == "dehaze") (if (updated.dehaze) base.dehaze else 0) else state.editParams.dehaze,
                vibrance = if (feature == "color") (if (updated.colorPop) base.vibrance else 0) else state.editParams.vibrance,
                denoise = if (feature == "denoise") (if (updated.denoise) base.denoise else 0) else state.editParams.denoise
            )
            state.copy(
                autoEnhanceToggles = updated,
                editParams = nextParams,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, _uiState.value.editParams) }
    }

    fun toggleStageBypass() {
        val nextBypass = !_uiState.value.bypassClaheAndModels
        _uiState.update { state ->
            state.copy(
                bypassClaheAndModels = nextBypass,
                activeEngineStatus = computeBaselineEngineStatus(state.gpuAccelerationEnabled, nextBypass)
            )
        }
        _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, _uiState.value.editParams) }
    }

    // --- Local Preset Recipes & 3D .cube LUTs (Zero LLM) ---

    fun saveCurrentRecipe(rawName: String) {
        val state = _uiState.value
        val beforeBmp = state.originalPreview
        val afterBmp = state.adjustedPreview
        val lutInfo = state.activeLutInfo
        val lutIntensity = state.activeLutIntensity
        viewModelScope.launch(Dispatchers.IO) {
            val beforeBytes = beforeBmp?.takeIf { !it.isRecycled }?.let { LutRecipeStore.encodeThumbnailJpeg(it) }
            val afterBytes = afterBmp?.takeIf { !it.isRecycled }?.let { LutRecipeStore.encodeThumbnailJpeg(it) }
            val saved = recipeStore.saveRecipe(
                name = rawName,
                params = state.editParams,
                beforeThumbBytes = beforeBytes,
                afterThumbBytes = afterBytes,
                lutFileName = lutInfo?.fileName,
                lutTitle = lutInfo?.title,
                lutIntensity = lutIntensity
            )
            val refreshed = recipeStore.loadRecipes()
            _uiState.update {
                it.copy(
                    savedRecipes = refreshed,
                    recipeFeedbackMessage = "Saved recipe \"${saved.name}\""
                )
            }
        }
    }

    fun applyRecipe(recipe: EditRecipe) {
        val current = _uiState.value.editParams
        pushUndo(current)
        viewModelScope.launch {
            val loadedLut = recipe.lutFileName?.let { fileName ->
                withContext(Dispatchers.IO) { recipeStore.loadCubeLut(fileName) }
            }
            activeCubeLut = loadedLut
            val lutInfo = recipe.lutFileName?.let { fileName ->
                loadedLut?.let { SavedLutInfo(fileName, it.title, it.size) }
            }
            addSnapshot(
                title = "Recipe: ${recipe.name}",
                subtitle = buildString {
                    append(recipe.params.summaryLine())
                    if (lutInfo != null) append(" • LUT ${lutInfo.title} ${recipe.lutIntensity}%")
                },
                params = recipe.params
            )
            _uiState.update {
                it.copy(
                    editParams = recipe.params,
                    activeLutInfo = lutInfo,
                    activeLutIntensity = recipe.lutIntensity,
                    recipeFeedbackMessage = "Applied recipe \"${recipe.name}\"",
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
            _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, recipe.params) }
        }
    }

    fun deleteRecipe(recipeId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            recipeStore.deleteRecipe(recipeId)
            val refreshed = recipeStore.loadRecipes()
            _uiState.update {
                it.copy(
                    savedRecipes = refreshed,
                    recipeFeedbackMessage = "Deleted recipe."
                )
            }
        }
    }

    fun importCubeLutFromUri(uri: Uri) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val displayName = context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                        val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0 && c.moveToFirst()) c.getString(idx) else null
                    } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "imported.cube"

                    val text = context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Could not read selected .cube file.")

                    recipeStore.saveCubeLut(displayName, text).getOrThrow()
                }
            }

            result.fold(
                onSuccess = { (info, lut) ->
                    activeCubeLut = lut
                    val refreshedLuts = withContext(Dispatchers.IO) { recipeStore.listCubeLuts() }
                    _uiState.update {
                        it.copy(
                            savedLuts = refreshedLuts,
                            activeLutInfo = info,
                            activeLutIntensity = 100,
                            recipeFeedbackMessage = "Loaded LUT \"${info.title}\" (${info.size}³)"
                        )
                    }
                    _uiState.value.originalPreview?.let {
                        recomputePreviewAndHistogram(it, _uiState.value.editParams)
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(recipeFeedbackMessage = err.message ?: "Failed to parse .cube LUT.")
                    }
                }
            )
        }
    }

    fun selectSavedLut(info: SavedLutInfo?) {
        if (info == null) {
            activeCubeLut = null
            _uiState.update { it.copy(activeLutInfo = null, recipeFeedbackMessage = "Cleared 3D LUT.") }
            _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, _uiState.value.editParams) }
            return
        }
        viewModelScope.launch {
            val lut = withContext(Dispatchers.IO) { recipeStore.loadCubeLut(info.fileName) }
            if (lut != null) {
                activeCubeLut = lut
                _uiState.update {
                    it.copy(
                        activeLutInfo = info,
                        recipeFeedbackMessage = "Applied LUT \"${info.title}\""
                    )
                }
                _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, _uiState.value.editParams) }
            }
        }
    }

    fun updateLutIntensity(intensity: Int) {
        val clamped = intensity.coerceIn(0, 100)
        _uiState.update { it.copy(activeLutIntensity = clamped) }
        _uiState.value.originalPreview?.let {
            recomputePreviewAndHistogram(it, _uiState.value.editParams, isInteractive = true)
        }
    }

    fun clearRecipeFeedback() {
        _uiState.update { it.copy(recipeFeedbackMessage = null) }
    }

    fun resetAdjustments() {
        val current = _uiState.value.editParams
        if (current.isDefault) return
        pushUndo(current)
        addSnapshot(
            title = "Reverted to Original",
            subtitle = "${_uiState.value.metadata.dimensionsLabel} • unmodified source",
            params = EditParams.Default
        )
        _uiState.update {
            it.copy(
                editParams = EditParams.Default,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, EditParams.Default) }
    }

    fun selectSnapshot(snapshot: EditSnapshot) {
        val current = _uiState.value.editParams
        if (current != snapshot.params) {
            pushUndo(current)
        }
        _uiState.update {
            it.copy(
                editParams = snapshot.params,
                activeSnapshotId = snapshot.id,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        persistCurrentSnapshots()
        _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, snapshot.params) }
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        val current = _uiState.value.editParams
        val previous = undoStack.removeLast()
        redoStack.addLast(current)
        _uiState.update {
            it.copy(
                editParams = previous,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, previous) }
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        val current = _uiState.value.editParams
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        _uiState.update {
            it.copy(
                editParams = next,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, next) }
    }

    private fun pushUndo(params: EditParams) {
        if (undoStack.size >= 40) undoStack.removeFirst()
        undoStack.addLast(params)
        redoStack.clear()
    }

    private fun addSnapshot(title: String, subtitle: String, params: EditParams) {
        val snap = EditSnapshot(
            id = UUID.randomUUID().toString(),
            title = title,
            subtitle = subtitle,
            timestamp = currentTimeLabel(),
            params = params
        )
        _uiState.update { state ->
            state.copy(
                snapshots = (listOf(snap) + state.snapshots).take(20),
                activeSnapshotId = snap.id
            )
        }
        persistCurrentSnapshots()
    }

    private fun persistCurrentSnapshots() {
        val current = _uiState.value
        val photoId = activePhotoId
        viewModelScope.launch(Dispatchers.IO) {
            historyStore.saveSnapshotStack(photoId, current.snapshots, current.activeSnapshotId)
        }
    }

    // --- Canvas & Tabs ---

    fun setSplitPosition(position: Float) {
        _uiState.update { it.copy(splitPosition = position.coerceIn(0.05f, 0.95f)) }
    }

    fun toggleCompare() {
        _uiState.update { it.copy(compareEnabled = !it.compareEnabled) }
    }

    fun toggleHistogram() {
        _uiState.update { it.copy(showHistogram = !it.showHistogram) }
    }

    fun setActiveTab(tab: EditorTab) {
        // Strictly separate AI Prompt mode from Auto Enhance: entering AI_PROMPT never triggers Auto Enhance.
        _uiState.update { state ->
            if (tab == EditorTab.AI_PROMPT) {
                val prior = if (state.activeTab != EditorTab.AI_PROMPT) state.activeTab else state.lastNonAiTab
                state.copy(
                    activeTab = EditorTab.AI_PROMPT,
                    lastNonAiTab = prior,
                    showAiPromptSheet = true
                )
            } else {
                state.copy(
                    activeTab = tab,
                    lastNonAiTab = tab,
                    showAiPromptSheet = false
                )
            }
        }
    }

    fun setActiveAdjustSubTab(subTab: AdjustSubTab) {
        _uiState.update { it.copy(activeAdjustSubTab = subTab) }
    }

    fun setAiPromptSheetVisible(visible: Boolean) {
        _uiState.update { state ->
            if (visible) {
                val prior = if (state.activeTab != EditorTab.AI_PROMPT) state.activeTab else state.lastNonAiTab
                state.copy(
                    activeTab = EditorTab.AI_PROMPT,
                    lastNonAiTab = prior,
                    showAiPromptSheet = true
                )
            } else {
                // Close sheet and restore the exact prior non-AI tab without mutating editParams.
                state.copy(
                    showAiPromptSheet = false,
                    activeTab = if (state.activeTab == EditorTab.AI_PROMPT) {
                        state.lastNonAiTab
                    } else {
                        state.activeTab
                    }
                )
            }
        }
    }

    fun setExportSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showExportSheet = visible, exportFeedbackMessage = null) }
    }

    // --- Upscale & Tiled Processing Simulation ---

    fun selectUpscaleEngine(engine: UpscaleEngine) {
        _uiState.update { it.copy(selectedUpscaleEngine = engine) }
    }

    fun runUpscaleProcessing(onFinished: () -> Unit = {}) {
        val engine = _uiState.value.selectedUpscaleEngine
        // Upscale from ungraded originalPreview so export can apply colorEnhancer once without double-grading.
        val sourceBitmap = _uiState.value.originalPreview ?: return
        val dims = _uiState.value.metadata.dimensionsLabel
        val upscaler = OnnxTiledUpscaler(
            context = getApplication(),
            engine = engine,
            sessionCache = onnxSessionCache,
            useHardwareAccelerationProvider = { _uiState.value.gpuAccelerationEnabled }
        )
        val usingNativeWeights = upscaler.hasInstalledWeights()

        // Allow real 2x (~2560px) and 4x (~5120px) tiled output; preview stays capped at MAX_PREVIEW_EDGE_PX.
        val effectiveScale = when {
            engine.scaleFactor == 1 -> 1
            sourceBitmap.width * engine.scaleFactor > MAX_UPSCALE_EDGE_PX ||
                sourceBitmap.height * engine.scaleFactor > MAX_UPSCALE_EDGE_PX -> 1
            else -> engine.scaleFactor
        }

        tileProcessingJob?.cancel()
        tileProcessingJob = viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            val tiles = TileProcessor.computeTiles(
                imageWidth = sourceBitmap.width,
                imageHeight = sourceBitmap.height,
                tileSize = TileProcessor.DEFAULT_TILE_SIZE,
                overlap = TileProcessor.DEFAULT_OVERLAP
            )
            val backendLabel = if (usingNativeWeights) "ONNX Runtime" else "fallback sharpen"
            val shortUpscaleLabel = when (engine) {
                UpscaleEngine.REAL_ESRGAN_2X -> if (usingNativeWeights) "Real-ESRGAN v3 ONNX" else "OpenCV Sharpen Fallback"
                UpscaleEngine.REAL_ESRGAN_4X -> if (usingNativeWeights) "Real-ESRGAN x4 ONNX" else "OpenCV Sharpen Fallback"
                UpscaleEngine.OPENCV_FAST -> "OpenCV Sharpen"
            }
            _uiState.update {
                it.copy(
                    processingState = ProcessingState(
                        isRunning = true,
                        title = "Tiled Inference Active",
                        engineName = engine.title,
                        currentTile = 0,
                        totalTiles = tiles.size,
                        elapsedLabel = "0.0s",
                        description = "Processing ${engine.title} ($backendLabel) across $dims px in memory-safe 512px tiles."
                    ),
                    activeEngineStatus = it.activeEngineStatus.copy(
                        upscaleEngineLabel = shortUpscaleLabel,
                        isInferenceRunning = true,
                        activeTaskLabel = "Upscaling with $shortUpscaleLabel…"
                    )
                )
            }

            val tiledResult = withContext(Dispatchers.Default) {
                try {
                    TileProcessor.processTiled(
                        source = sourceBitmap,
                        scaleFactor = effectiveScale,
                        tileSize = TileProcessor.DEFAULT_TILE_SIZE,
                        overlap = TileProcessor.DEFAULT_OVERLAP,
                        onTileProgress = { completed, total ->
                            val elapsed = String.format(
                                Locale.US,
                                "%.1fs",
                                (System.currentTimeMillis() - startMs) / 1000f
                            )
                            _uiState.update {
                                it.copy(
                                    processingState = it.processingState.copy(
                                        currentTile = completed,
                                        totalTiles = total,
                                        elapsedLabel = elapsed
                                    )
                                )
                            }
                        },
                        transform = { tile, _ ->
                            if (effectiveScale == 1 && engine.scaleFactor > 1 && !usingNativeWeights) {
                                TiledSharpenUpscaler.applyUnsharpMask(tile, 0.50f)
                            } else {
                                upscaler.upscaleTile(tile)
                            }
                        }
                    )
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    System.gc()
                    CrashLogStore.recordError(getApplication(), "TiledUpscale", t)
                    recordModelFallbackError("Upscale fallback: ${t.javaClass.simpleName}: ${t.message}")
                    sourceBitmap.copy(Bitmap.Config.ARGB_8888, false)
                }
            }

            upscaler.lastError?.let { err ->
                CrashLogStore.recordMessage(getApplication(), err)
                recordModelFallbackError(err)
            }

            // Keep full-res upscaled copy separately for export; preview stays capped at <= 1280px.
            val prev = _uiState.value.editParams
            val boosted = prev.copy(
                clarity = (prev.clarity + 6).coerceAtMost(100),
                sharpen = (prev.sharpen + 18).coerceAtMost(100)
            )
            fullResUpscaled = tiledResult
            val previewBase = capBitmapEdge(tiledResult, MAX_PREVIEW_EDGE_PX)
            val previewCopy = withContext(Dispatchers.Default) {
                runFullPreviewPass(previewBase, boosted, updateDuration = true)
            }
            if (previewBase !== tiledResult && previewBase !== previewCopy) {
                previewBase.recycle()
            }
            val elapsedMs = System.currentTimeMillis() - startMs
            val histogram = ImagePreviewPipeline.computeHistogram(previewCopy)
            pushUndo(prev)
            addSnapshot(
                title = "Upscale: ${engine.title}",
                subtitle = "$dims • ${effectiveScale}x ($backendLabel, ${tiles.size} tiles)",
                params = boosted
            )

            _uiState.update {
                it.copy(
                    editParams = boosted,
                    adjustedPreview = previewCopy,
                    histogram = histogram,
                    processingState = ProcessingState(isRunning = false),
                    activeEngineStatus = it.activeEngineStatus.copy(
                        upscaleEngineLabel = shortUpscaleLabel,
                        isInferenceRunning = false,
                        activeTaskLabel = null,
                        lastInferenceMs = elapsedMs,
                        lastCompletedLabel = shortUpscaleLabel.replace(" Fallback", "")
                    ),
                    canUndo = undoStack.isNotEmpty(),
                    canRedo = redoStack.isNotEmpty()
                )
            }
            onFinished()
        }
    }

    fun cancelTiledProcessing() {
        tileProcessingJob?.cancel()
        _uiState.update { it.copy(processingState = ProcessingState(isRunning = false)) }
    }

    // --- Embedded On-Device LLM (LiteRT-LM + instant heuristics fallback) ---

    fun updatePromptDraft(prompt: String) {
        _uiState.update { it.copy(promptDraft = prompt) }
    }

    fun submitAiPrompt(overridePrompt: String? = null) {
        val prompt = (overridePrompt ?: _uiState.value.promptDraft).trim()
        if (prompt.isEmpty()) return

        val state = _uiState.value
        val hasLlm = embeddedLlmEngine.hasInstalledModel()
        _uiState.update {
            it.copy(
                promptDraft = prompt,
                promptStatusMessage = if (hasLlm) {
                    "Thinking locally via LiteRT-LM…"
                } else {
                    "Applying instant heuristics…"
                },
                llmState = it.llmState.copy(
                    status = if (hasLlm) EmbeddedLlmStatus.LOADING else EmbeddedLlmStatus.NOT_INSTALLED,
                    isGenerating = true,
                    lastError = null
                )
            )
        }

        viewModelScope.launch {
            when (
                val result = embeddedLlmEngine.generateAdjustments(
                    prompt = prompt,
                    currentParams = state.editParams
                )
            ) {
                is EmbeddedLlmResult.Success -> {
                    val latencyLabel = String.format(Locale.US, "%.1fs", result.latencyMs / 1000f)
                    val titlePrefix = if (result.usedHeuristics) "Prompt" else "AI Prompt"
                    val statusNote = if (result.usedHeuristics) {
                        "Applied via instant heuristics • $latencyLabel"
                    } else {
                        "Applied via LiteRT-LM (${result.backendLabel}) • $latencyLabel"
                    }
                    pushUndo(state.editParams)
                    addSnapshot(
                        title = "$titlePrefix: ${prompt.take(28)}",
                        subtitle = "${result.params.summaryLine()} • $latencyLabel",
                        params = result.params
                    )
                    val probe = embeddedLlmEngine.probeStatus()
                    _uiState.update {
                        it.copy(
                            editParams = result.params,
                            promptStatusMessage = statusNote,
                            showAiPromptSheet = false,
                            activeTab = it.lastNonAiTab,
                            llmState = it.llmState.copy(
                                status = if (probe.modelInstalled) EmbeddedLlmStatus.READY else EmbeddedLlmStatus.NOT_INSTALLED,
                                activeModelName = probe.modelName,
                                backendLabel = result.backendLabel,
                                modelInstalled = probe.modelInstalled,
                                isGenerating = false,
                                lastLatencyLabel = latencyLabel,
                                lastError = null
                            ),
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty()
                        )
                    }
                    _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, result.params) }
                }

                is EmbeddedLlmResult.Fallback -> {
                    val latencyLabel = String.format(Locale.US, "%.1fs", result.latencyMs / 1000f)
                    pushUndo(state.editParams)
                    addSnapshot(
                        title = "Prompt: ${prompt.take(28)}",
                        subtitle = "${result.params.summaryLine()} • heuristics fallback",
                        params = result.params
                    )
                    _uiState.update {
                        it.copy(
                            editParams = result.params,
                            promptStatusMessage = "Heuristics fallback used ($latencyLabel)",
                            showAiPromptSheet = false,
                            activeTab = it.lastNonAiTab,
                            llmState = it.llmState.copy(
                                status = EmbeddedLlmStatus.ERROR,
                                backendLabel = "Heuristics",
                                isGenerating = false,
                                lastLatencyLabel = latencyLabel,
                                lastError = result.reason
                            ),
                            canUndo = undoStack.isNotEmpty(),
                            canRedo = redoStack.isNotEmpty()
                        )
                    }
                    _uiState.value.originalPreview?.let { recomputePreviewAndHistogram(it, result.params) }
                }
            }
        }
    }

    // --- Export ---

    fun updateExportFormat(format: ExportFormat) {
        _uiState.update { it.copy(exportSettings = it.exportSettings.copy(format = format)) }
        viewModelScope.launch { preferencesRepository.setLastExportFormat(format) }
    }

    fun updateExportQuality(quality: Int) {
        val clamped = quality.coerceIn(50, 100)
        _uiState.update {
            it.copy(exportSettings = it.exportSettings.copy(quality = clamped))
        }
        viewModelScope.launch { preferencesRepository.setLastExportQuality(clamped) }
    }

    fun toggleStripExif(enabled: Boolean) {
        _uiState.update { it.copy(exportSettings = it.exportSettings.copy(stripExif = enabled)) }
        viewModelScope.launch { preferencesRepository.setStripExifByDefault(enabled) }
    }

    fun toggleKeepSrgb(enabled: Boolean) {
        _uiState.update { it.copy(exportSettings = it.exportSettings.copy(keepSrgb = enabled)) }
        viewModelScope.launch { preferencesRepository.setKeepSrgbByDefault(enabled) }
    }

    fun saveExportToDevice() {
        val state = _uiState.value
        val context = getApplication<Application>()
        _uiState.update { it.copy(isExporting = true, exportFeedbackMessage = null) }

        viewModelScope.launch {
            val savedUpscaled = fullResUpscaled
            val usingUpscaled = savedUpscaled != null && !savedUpscaled.isRecycled
            val baseBitmap = if (usingUpscaled) {
                savedUpscaled
            } else {
                ImagePreviewPipeline.decodeFullResBitmap(
                    context = context,
                    uri = state.selectedUri,
                    sampleDrawableRes = state.selectedSampleRes
                ) ?: state.originalPreview
            }

            if (baseBitmap == null) {
                _uiState.update {
                    it.copy(isExporting = false, exportFeedbackMessage = "No image loaded to export.")
                }
                return@launch
            }

            val rendered = withContext(Dispatchers.Default) {
                val base = if (state.bypassClaheAndModels) {
                    fallbackMatrixEnhancer.enhance(baseBitmap, state.editParams)
                } else {
                    colorEnhancer.enhance(baseBitmap, state.editParams)
                }
                applyActiveLutIfSet(base)
            }
            val result = ExportManager.saveToDevice(
                context = context,
                bitmap = rendered,
                metadata = state.metadata,
                settings = state.exportSettings
            )
            if (rendered !== baseBitmap) rendered.recycle()
            if (baseBitmap !== state.originalPreview && baseBitmap !== savedUpscaled) baseBitmap.recycle()

            _uiState.update {
                it.copy(
                    isExporting = false,
                    exportFeedbackMessage = if (result.success) {
                        val exifNote = if (state.exportSettings.stripExif) "EXIF stripped" else "EXIF kept"
                        "Saved to ${result.displayPath} ($exifNote)"
                    } else {
                        result.error ?: "Export failed."
                    }
                )
            }
        }
    }

    fun prepareShareIntent(onReady: (Intent) -> Unit) {
        val state = _uiState.value
        val context = getApplication<Application>()
        _uiState.update { it.copy(isExporting = true, exportFeedbackMessage = null) }
        viewModelScope.launch {
            val baseBitmap = state.originalPreview
            if (baseBitmap == null) {
                _uiState.update { it.copy(isExporting = false) }
                return@launch
            }
            val rendered = withContext(Dispatchers.Default) {
                val base = if (state.bypassClaheAndModels) {
                    fallbackMatrixEnhancer.enhance(baseBitmap, state.editParams)
                } else {
                    colorEnhancer.enhance(baseBitmap, state.editParams)
                }
                applyActiveLutIfSet(base)
            }
            val intent = ExportManager.createShareIntent(
                context = context,
                bitmap = rendered,
                metadata = state.metadata,
                settings = state.exportSettings
            )
            if (rendered !== baseBitmap) rendered.recycle()
            _uiState.update { it.copy(isExporting = false) }
            intent?.let(onReady)
        }
    }

    // --- Settings ---

    fun toggleGpuAcceleration(enabled: Boolean) {
        _uiState.update {
            it.copy(
                gpuAccelerationEnabled = enabled,
                activeEngineStatus = it.activeEngineStatus.copy(
                    hardwareLabel = if (enabled) "GPU" else "CPU"
                )
            )
        }
        viewModelScope.launch { preferencesRepository.setGpuAccelerationEnabled(enabled) }
    }

    fun toggleTiledInference(enabled: Boolean) {
        _uiState.update { it.copy(tiledInferenceEnabled = enabled) }
        viewModelScope.launch { preferencesRepository.setTiledInferenceEnabled(enabled) }
    }

    fun togglePreviewUnfoldedLayout(enabled: Boolean) {
        _uiState.update { it.copy(previewUnfoldedLayout = enabled) }
        viewModelScope.launch { preferencesRepository.setPreviewUnfoldedLayout(enabled) }
    }

    fun importLocalModel(modelId: String, sourceUri: Uri) {
        val context = getApplication<Application>()
        _uiState.update { it.copy(modelImportFeedback = "Importing local model weights…") }
        viewModelScope.launch {
            val result = LocalModelRegistry.importModelFromUri(context, sourceUri, modelId)
            result.onSuccess { file ->
                onnxSessionCache.invalidateByPath(file.absolutePath)
                if (modelId == "zero_dce") zeroDceRunner.invalidate()
                if (modelId == EmbeddedLlmEngine.MODEL_SLOT_ID) embeddedLlmEngine.invalidateAsync()
            }
            val refreshed = decorateModelsWithActiveState(LocalModelRegistry.inspectModels(context))
            val llmProbe = embeddedLlmEngine.probeStatus()
            _uiState.update {
                it.copy(
                    localModels = refreshed,
                    llmState = it.llmState.copy(
                        status = if (llmProbe.modelInstalled) EmbeddedLlmStatus.READY else EmbeddedLlmStatus.NOT_INSTALLED,
                        activeModelName = llmProbe.modelName,
                        backendLabel = llmProbe.backendLabel,
                        modelInstalled = llmProbe.modelInstalled,
                        lastError = llmProbe.lastError
                    ),
                    modelImportFeedback = result.fold(
                        onSuccess = { file -> "Installed ${file.name} (${LocalModelRegistry.formatFileSize(file.length())})" },
                        onFailure = { err -> err.message ?: "Model import failed." }
                    )
                )
            }
        }
    }

    fun removeLocalModel(modelId: String) {
        val context = getApplication<Application>()
        val spec = LocalModelRegistry.supportedModels.firstOrNull { it.id == modelId }
        spec?.let {
            val file = java.io.File(java.io.File(context.filesDir, LocalModelRegistry.ASSETS_MODELS_DIR), it.fileName)
            onnxSessionCache.invalidateByPath(file.absolutePath)
            if (modelId == "zero_dce") zeroDceRunner.invalidate()
            if (modelId == EmbeddedLlmEngine.MODEL_SLOT_ID) embeddedLlmEngine.invalidateAsync()
        }
        val removed = LocalModelRegistry.removePrivateModel(context, modelId)
        val refreshed = decorateModelsWithActiveState(LocalModelRegistry.inspectModels(context))
        val llmProbe = embeddedLlmEngine.probeStatus()
        _uiState.update {
            it.copy(
                localModels = refreshed,
                llmState = it.llmState.copy(
                    status = if (llmProbe.modelInstalled) EmbeddedLlmStatus.READY else EmbeddedLlmStatus.NOT_INSTALLED,
                    activeModelName = llmProbe.modelName,
                    backendLabel = llmProbe.backendLabel,
                    modelInstalled = llmProbe.modelInstalled,
                    lastError = llmProbe.lastError
                ),
                modelImportFeedback = if (removed) "Removed local model file." else null
            )
        }
    }

    // --- Optional BYOK Hugging Face Hub (encrypted via Android Keystore) ---

    fun saveHfToken(rawToken: String) {
        val trimmed = rawToken.trim()
        if (trimmed.isEmpty()) {
            _uiState.update {
                it.copy(
                    hfTokenStatus = "Enter a valid hf_ token first",
                    hfTokenVerified = false,
                    hfTokenError = true
                )
            }
            return
        }

        val saved = hfTokenStore.saveToken(trimmed)
        if (saved) {
            _uiState.update {
                it.copy(
                    hfTokenSet = true,
                    hfTokenMasked = HfTokenStore.maskToken(trimmed),
                    hfTokenStatus = "Saved",
                    hfTokenVerified = false,
                    hfTokenError = false
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    hfTokenStatus = "Failed to encrypt key",
                    hfTokenVerified = false,
                    hfTokenError = true
                )
            }
        }
    }

    fun verifyHfToken(candidateToken: String? = null) {
        val tokenToTest = candidateToken?.trim()?.takeIf { it.isNotEmpty() }
            ?: hfTokenStore.readToken()
        if (tokenToTest.isNullOrBlank()) {
            _uiState.update {
                it.copy(
                    hfTokenStatus = "Not Set",
                    hfTokenVerified = false,
                    hfTokenError = true
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                hfTokenBusy = true,
                hfTokenStatus = "Verifying…",
                hfTokenError = false
            )
        }

        viewModelScope.launch {
            when (val result = hfModelClient.verifyToken(tokenToTest)) {
                is HfVerifyResult.Success -> {
                    _uiState.update {
                        it.copy(
                            hfTokenBusy = false,
                            hfTokenVerified = true,
                            hfTokenError = false,
                            hfTokenStatus = "Verified (@${result.username})"
                        )
                    }
                }

                is HfVerifyResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            hfTokenBusy = false,
                            hfTokenVerified = false,
                            hfTokenError = true,
                            hfTokenStatus = result.message
                        )
                    }
                }
            }
        }
    }

    fun clearHfToken() {
        hfTokenStore.deleteToken()
        _uiState.update {
            it.copy(
                hfTokenSet = false,
                hfTokenMasked = "",
                hfTokenStatus = "Not Set",
                hfTokenVerified = false,
                hfTokenError = false,
                hfTokenBusy = false
            )
        }
    }

    fun openHfBrowserForSlot(modelId: String, defaultQuery: String? = null) {
        val spec = LocalModelRegistry.supportedModels.firstOrNull { it.id == modelId } ?: return
        val query = defaultQuery ?: spec.defaultHfQuery
        val filter = spec.defaultHfFilter
        _uiState.update {
            it.copy(
                hfBrowserState = HfBrowserState(
                    isOpen = true,
                    targetModelId = spec.id,
                    targetModelName = spec.name,
                    targetFileName = spec.fileName,
                    query = query,
                    filter = filter
                )
            )
        }
        searchHfModels(query, filter)
    }

    fun closeHfBrowser() {
        hfSearchJob?.cancel()
        _uiState.update { it.copy(hfBrowserState = it.hfBrowserState.copy(isOpen = false)) }
    }

    fun updateHfBrowserQuery(query: String) {
        _uiState.update { it.copy(hfBrowserState = it.hfBrowserState.copy(query = query)) }
    }

    fun searchHfModels(query: String? = null, filter: HfFormatFilter? = null) {
        val current = _uiState.value.hfBrowserState
        val resolvedQuery = (query ?: current.query).trim()
        val resolvedFilter = filter ?: current.filter
        val token = hfTokenStore.readToken()

        hfSearchJob?.cancel()
        _uiState.update {
            it.copy(
                hfBrowserState = it.hfBrowserState.copy(
                    query = resolvedQuery,
                    filter = resolvedFilter,
                    isSearching = true,
                    searchError = null,
                    expandedRepoId = null,
                    filesError = null
                )
            )
        }

        hfSearchJob = viewModelScope.launch {
            val result = hfModelClient.searchModels(
                query = resolvedQuery,
                token = token,
                filter = resolvedFilter
            )
            result.fold(
                onSuccess = { repos ->
                    _uiState.update {
                        it.copy(
                            hfBrowserState = it.hfBrowserState.copy(
                                isSearching = false,
                                repos = repos,
                                searchError = null
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            hfBrowserState = it.hfBrowserState.copy(
                                isSearching = false,
                                repos = emptyList(),
                                searchError = err.message ?: "Hugging Face search failed."
                            )
                        )
                    }
                }
            )
        }
    }

    fun selectHfRepo(repoId: String) {
        val current = _uiState.value.hfBrowserState
        if (current.expandedRepoId == repoId) {
            _uiState.update { it.copy(hfBrowserState = it.hfBrowserState.copy(expandedRepoId = null, filesError = null)) }
            return
        }

        val cached = current.filesByRepo[repoId]
        if (cached != null) {
            _uiState.update {
                it.copy(
                    hfBrowserState = it.hfBrowserState.copy(
                        expandedRepoId = repoId,
                        isLoadingFiles = false,
                        filesError = null
                    )
                )
            }
            return
        }

        val token = hfTokenStore.readToken()
        _uiState.update {
            it.copy(
                hfBrowserState = it.hfBrowserState.copy(
                    expandedRepoId = repoId,
                    isLoadingFiles = true,
                    filesError = null
                )
            )
        }

        viewModelScope.launch {
            val result = hfModelClient.listModelFiles(repoId, token)
            result.fold(
                onSuccess = { files ->
                    _uiState.update { state ->
                        state.copy(
                            hfBrowserState = state.hfBrowserState.copy(
                                isLoadingFiles = false,
                                filesByRepo = state.hfBrowserState.filesByRepo + (repoId to files),
                                filesError = null
                            )
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { state ->
                        state.copy(
                            hfBrowserState = state.hfBrowserState.copy(
                                isLoadingFiles = false,
                                filesError = err.message ?: "Could not load repository files."
                            )
                        )
                    }
                }
            )
        }
    }

    fun downloadHfFile(repoId: String, fileName: String, targetModelId: String) {
        val url = runCatching { HuggingFaceModelClient.buildResolveUrl(repoId, fileName) }.getOrNull()
        if (url == null) {
            _uiState.update { it.copy(modelImportFeedback = "Invalid Hugging Face file path.") }
            return
        }
        downloadLocalModel(
            modelId = targetModelId,
            url = url,
            repoId = repoId,
            repoFileKey = "$repoId/$fileName"
        )
    }

    fun downloadLocalModel(
        modelId: String,
        url: String,
        repoId: String = "",
        repoFileKey: String? = null
    ) {
        val context = getApplication<Application>()
        val modelsDir = java.io.File(context.filesDir, LocalModelRegistry.ASSETS_MODELS_DIR)
        val token = hfTokenStore.readToken()

        modelDownloadJob?.cancel()
        _uiState.update {
            it.copy(
                activeDownloadModelId = modelId,
                hfDownloadProgress = 0f,
                hfDownloadBytesLabel = "Connecting…",
                modelImportFeedback = null,
                hfBrowserState = it.hfBrowserState.copy(
                    downloadError = null,
                    downloadSuccessMessage = null,
                    activeDownloadRepoFileKey = repoFileKey
                )
            )
        }

        modelDownloadJob = viewModelScope.launch {
            val result = hfModelClient.downloadModel(
                url = url,
                modelId = modelId,
                modelsDir = modelsDir,
                token = token,
                repoId = repoId,
                onProgress = { read, total ->
                    val frac = if (total > 0L) (read.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                    val label = if (total > 0L) {
                        "${LocalModelRegistry.formatFileSize(read)} / ${LocalModelRegistry.formatFileSize(total)}"
                    } else {
                        LocalModelRegistry.formatFileSize(read)
                    }
                    _uiState.update {
                        it.copy(
                            hfDownloadProgress = frac,
                            hfDownloadBytesLabel = label
                        )
                    }
                }
            )

            when (result) {
                is HfDownloadResult.Success -> {
                    onnxSessionCache.invalidateByPath(result.file.absolutePath)
                    if (modelId == "zero_dce") zeroDceRunner.invalidate()
                    if (modelId == EmbeddedLlmEngine.MODEL_SLOT_ID) embeddedLlmEngine.invalidateAsync()
                    val refreshed = decorateModelsWithActiveState(LocalModelRegistry.inspectModels(context))
                    val llmProbe = embeddedLlmEngine.probeStatus()
                    val successMsg = "Installed ${result.file.name} (${LocalModelRegistry.formatFileSize(result.bytesWritten)} • SHA: ${result.sha256Prefix})"
                    _uiState.update {
                        it.copy(
                            localModels = refreshed,
                            llmState = it.llmState.copy(
                                status = if (llmProbe.modelInstalled) EmbeddedLlmStatus.READY else EmbeddedLlmStatus.NOT_INSTALLED,
                                activeModelName = llmProbe.modelName,
                                backendLabel = llmProbe.backendLabel,
                                modelInstalled = llmProbe.modelInstalled,
                                lastError = llmProbe.lastError
                            ),
                            activeDownloadModelId = null,
                            hfDownloadProgress = 0f,
                            hfDownloadBytesLabel = "",
                            activeEngineStatus = computeBaselineEngineStatus(
                                gpuEnabled = it.gpuAccelerationEnabled,
                                rawSlidersOnly = it.bypassClaheAndModels
                            ),
                            modelImportFeedback = successMsg,
                            hfBrowserState = it.hfBrowserState.copy(
                                downloadError = null,
                                downloadSuccessMessage = successMsg,
                                activeDownloadRepoFileKey = null
                            )
                        )
                    }
                }

                is HfDownloadResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            activeDownloadModelId = null,
                            hfDownloadProgress = 0f,
                            hfDownloadBytesLabel = "",
                            modelImportFeedback = result.message,
                            hfBrowserState = it.hfBrowserState.copy(
                                downloadError = result.message,
                                downloadSuccessMessage = null,
                                activeDownloadRepoFileKey = null
                            )
                        )
                    }
                }
            }
        }
    }

    fun cancelModelDownload() {
        modelDownloadJob?.cancel()
        modelDownloadJob = null
        _uiState.update {
            it.copy(
                activeDownloadModelId = null,
                hfDownloadProgress = 0f,
                hfDownloadBytesLabel = "",
                modelImportFeedback = "Model download cancelled.",
                hfBrowserState = it.hfBrowserState.copy(activeDownloadRepoFileKey = null)
            )
        }
    }

    fun verifyLocalModel(modelId: String) {
        val context = getApplication<Application>()
        viewModelScope.launch(Dispatchers.Default) {
            val check = LocalModelRegistry.verifyInstalledModel(context, modelId)
            val statusText = if (check.isValid) {
                "Valid"
            } else {
                check.message
            }
            if (!check.isValid) {
                recordModelFallbackError("$modelId: ${check.message}")
            }
            _uiState.update { state ->
                state.copy(
                    localModels = state.localModels.map { item ->
                        if (item.id == modelId) item.copy(verifyStatus = statusText) else item
                    },
                    modelImportFeedback = check.message
                )
            }
        }
    }

    fun dismissModelError() {
        _uiState.update {
            it.copy(activeEngineStatus = it.activeEngineStatus.copy(lastModelError = null))
        }
    }

    fun clearLastCrashLog() {
        CrashLogStore.clearLastError(getApplication())
        _uiState.update {
            it.copy(
                lastCrashLog = null,
                activeEngineStatus = it.activeEngineStatus.copy(lastModelError = null)
            )
        }
    }

    private fun applyEnhanceTelemetry(telemetry: EnhanceTelemetry) {
        if (telemetry.fallbackError != null) {
            CrashLogStore.recordMessage(getApplication(), telemetry.fallbackError)
        }
        _uiState.update { state ->
            state.copy(
                activeEngineStatus = state.activeEngineStatus.copy(
                    colorEngineLabel = telemetry.colorEngineLabel,
                    denoiseEngineLabel = telemetry.denoiseEngineLabel,
                    lastModelError = telemetry.fallbackError ?: state.activeEngineStatus.lastModelError
                )
            )
        }
    }

    private fun recordModelFallbackError(message: String) {
        _uiState.update { state ->
            state.copy(
                activeEngineStatus = state.activeEngineStatus.copy(lastModelError = message),
                lastCrashLog = CrashLogStore.readLastError(getApplication()) ?: message
            )
        }
    }

    private fun computeBaselineEngineStatus(
        gpuEnabled: Boolean,
        rawSlidersOnly: Boolean = _uiState.value.bypassClaheAndModels
    ): ActiveEngineStatus {
        val upscale = if (LocalModelRegistry.resolvePrivateModelFile(getApplication(), "realesrgan_fast_x2.onnx") != null) {
            "Real-ESRGAN v3 ONNX"
        } else {
            "OpenCV Sharpen Fallback"
        }
        if (rawSlidersOnly) {
            return ActiveEngineStatus(
                colorEngineLabel = "ColorMatrix",
                denoiseEngineLabel = "Raw Sliders",
                upscaleEngineLabel = upscale,
                hardwareLabel = if (gpuEnabled) "GPU" else "CPU"
            )
        }
        val color = if (zeroDceRunner.hasInstalledWeights()) "Zero-DCE LiteRT" else "CIELAB CLAHE Fallback"
        val denoise = if (nafnetDenoiser.hasInstalledWeights()) "NAFNet ONNX" else "Bilateral Fallback"
        return ActiveEngineStatus(
            colorEngineLabel = color,
            denoiseEngineLabel = denoise,
            upscaleEngineLabel = upscale,
            hardwareLabel = if (gpuEnabled) "GPU" else "CPU"
        )
    }

    private fun capBitmapEdge(bitmap: Bitmap, maxEdgePx: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxEdgePx) return bitmap
        val ratio = maxEdgePx.toFloat() / longest.toFloat()
        val targetW = maxOf(1, (bitmap.width * ratio).toInt())
        val targetH = maxOf(1, (bitmap.height * ratio).toInt())
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private fun decorateModelsWithActiveState(models: List<LocalModelInfo>): List<LocalModelInfo> =
        models.map { item ->
            item.copy(isActive = item.isReady && item.statusLabel.startsWith("Installed"))
        }

    private fun recomputePreviewAndHistogram(
        original: Bitmap,
        params: EditParams,
        isInteractive: Boolean = false
    ) {
        previewJob?.cancel()
        settledPreviewJob?.cancel()

        if (isInteractive) {
            // Fast, truly non-blocking slider drag path: 72ms debounce + cached 960px base.
            // Never waits on previewMutex for the fast ColorMatrix preview so dragging stays instant
            // even while a prior CIELAB/NAFNet pass finishes.
            val useFastColorMatrixFirst = lastCielabDurationMs > 120L
            previewJob = viewModelScope.launch {
                delay(72L)
                val dragInput = interactivePreviewBase?.takeIf { !it.isRecycled }
                    ?: capBitmapEdge(original, INTERACTIVE_PREVIEW_EDGE_PX).also {
                        interactivePreviewBase = it
                    }
                val rendered = if (useFastColorMatrixFirst || _uiState.value.bypassClaheAndModels) {
                    withContext(Dispatchers.Default) {
                        applyActiveLutIfSet(fallbackMatrixEnhancer.enhance(dragInput, params))
                    }
                } else {
                    runFullPreviewPass(dragInput, params, updateDuration = true)
                }
                val freshAdjusted = if (rendered === original || rendered === dragInput) {
                    rendered.copy(Bitmap.Config.ARGB_8888, false)
                } else {
                    rendered
                }
                val histogram = ImagePreviewPipeline.computeHistogram(freshAdjusted)
                _uiState.update {
                    it.copy(
                        adjustedPreview = freshAdjusted,
                        histogram = histogram
                    )
                }
            }

            if (useFastColorMatrixFirst) {
                settledPreviewJob = viewModelScope.launch {
                    delay(220L)
                    runSettledPreview(original, params)
                }
            }
            return
        }

        previewJob = viewModelScope.launch {
            delay(24L)
            runSettledPreview(original, params)
        }
    }

    private suspend fun runSettledPreview(original: Bitmap, params: EditParams) {
        val safeInput = capBitmapEdge(original, MAX_PREVIEW_EDGE_PX)
        val taskLabel = when {
            _uiState.value.bypassClaheAndModels -> "ColorMatrix preview…"
            params.denoise > 0 && nafnetDenoiser.hasInstalledWeights() -> "Enhancing with NAFNet…"
            params.enhancementStrength > 0 && zeroDceRunner.hasInstalledWeights() -> "Enhancing with Zero-DCE…"
            else -> "Enhancing photo…"
        }
        _uiState.update {
            it.copy(
                activeEngineStatus = it.activeEngineStatus.copy(
                    isInferenceRunning = true,
                    activeTaskLabel = taskLabel
                )
            )
        }

        val startMs = System.currentTimeMillis()
        val adjusted = runFullPreviewPass(safeInput, params, updateDuration = true)
        // Always assign a fresh Bitmap reference so Compose reliably recomposes the AFTER side.
        val freshAdjusted = if (adjusted === original || adjusted === safeInput) {
            adjusted.copy(Bitmap.Config.ARGB_8888, false)
        } else {
            adjusted
        }
        val elapsedMs = System.currentTimeMillis() - startMs
        val histogram = ImagePreviewPipeline.computeHistogram(freshAdjusted)
        _uiState.update {
            val activeName = when {
                it.bypassClaheAndModels -> "ColorMatrix"
                params.denoise > 0 && it.activeEngineStatus.denoiseEngineLabel.contains("NAFNet") ->
                    it.activeEngineStatus.denoiseEngineLabel
                else -> it.activeEngineStatus.colorEngineLabel.replace(" Fallback", "")
            }
            it.copy(
                adjustedPreview = freshAdjusted,
                histogram = histogram,
                activeEngineStatus = it.activeEngineStatus.copy(
                    isInferenceRunning = false,
                    activeTaskLabel = null,
                    lastInferenceMs = elapsedMs,
                    lastCompletedLabel = activeName
                )
            )
        }
    }

    private fun applyActiveLutIfSet(input: Bitmap): Bitmap {
        val lut = activeCubeLut ?: return input
        val intensity = _uiState.value.activeLutIntensity
        if (intensity <= 0) return input
        val out = lut.applyToBitmap(input, intensity)
        if (out !== input && input !== _uiState.value.originalPreview && input !== fullResUpscaled) {
            input.recycle()
        }
        return out
    }

    private suspend fun runFullPreviewPass(
        safeInput: Bitmap,
        params: EditParams,
        updateDuration: Boolean
    ): Bitmap = withContext(Dispatchers.Default) {
        previewMutex.withLock {
            val passStart = System.currentTimeMillis()
            val bypass = _uiState.value.bypassClaheAndModels
            val base = if (bypass) {
                fallbackMatrixEnhancer.enhance(safeInput, params)
            } else {
                try {
                    colorEnhancer.enhance(safeInput, params)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: OutOfMemoryError) {
                    System.gc()
                    val msg = "Low memory during CIELAB pass — fell back to ColorMatrix preview."
                    CrashLogStore.recordError(getApplication(), "PreviewOOM", e)
                    recordModelFallbackError(msg)
                    fallbackMatrixEnhancer.enhance(safeInput, params)
                } catch (t: Throwable) {
                    val msg = "Enhancer fallback: ${t.javaClass.simpleName}: ${t.message}"
                    CrashLogStore.recordError(getApplication(), "PreviewError", t)
                    recordModelFallbackError(msg)
                    fallbackMatrixEnhancer.enhance(safeInput, params)
                }
            }
            if (updateDuration && !bypass) {
                lastCielabDurationMs = System.currentTimeMillis() - passStart
            }
            applyActiveLutIfSet(base)
        }
    }

    private fun currentTimeLabel(): String =
        SimpleDateFormat("HH:mm", Locale.US).format(Date())

    // --- Batch Edit & Export ---

    fun addBatchUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()
        viewModelScope.launch {
            val newItems = withContext(Dispatchers.IO) {
                uris.mapNotNull { uri ->
                    val metadata = runCatching { ExifUtils.readMetadata(context, uri, 4032, 3024) }
                        .getOrNull() ?: return@mapNotNull null
                    BatchPhotoItem(
                        id = "uri_${uri}",
                        fileName = metadata.fileName,
                        uri = uri,
                        width = metadata.width,
                        height = metadata.height,
                        formatBadge = metadata.formatLabel.take(4)
                    )
                }
            }
            _uiState.update { state ->
                val existingIds = state.batchEditState.items.map { it.id }.toSet()
                val appended = newItems.filterNot { it.id in existingIds }
                state.copy(
                    batchEditState = state.batchEditState.copy(
                        items = state.batchEditState.items + appended,
                        summaryMessage = null
                    )
                )
            }
        }
    }

    fun addBatchGalleryPhotos(photos: List<GalleryPhoto>) {
        if (photos.isEmpty()) return
        _uiState.update { state ->
            val existingIds = state.batchEditState.items.map { it.id }.toSet()
            val appended = photos
                .filterNot { it.id in existingIds }
                .map { photo ->
                    BatchPhotoItem(
                        id = photo.id,
                        fileName = photo.fileName,
                        uri = photo.uri,
                        sampleDrawableRes = photo.sampleDrawableRes,
                        width = photo.width,
                        height = photo.height,
                        formatBadge = photo.formatBadge
                    )
                }
            state.copy(
                batchEditState = state.batchEditState.copy(
                    items = state.batchEditState.items + appended,
                    summaryMessage = null
                )
            )
        }
    }

    fun removeBatchItem(id: String) {
        _uiState.update { state ->
            if (state.batchEditState.isRunning) return@update state
            state.copy(
                batchEditState = state.batchEditState.copy(
                    items = state.batchEditState.items.filterNot { it.id == id },
                    summaryMessage = null
                )
            )
        }
    }

    fun clearBatchItems() {
        _uiState.update { state ->
            if (state.batchEditState.isRunning) return@update state
            state.copy(
                batchEditState = state.batchEditState.copy(
                    items = emptyList(),
                    completedCount = 0,
                    failedCount = 0,
                    currentIndex = 0,
                    summaryMessage = null
                )
            )
        }
    }

    fun setBatchEditMode(mode: BatchEditMode) {
        _uiState.update { state ->
            val defaultRecipeId = if (mode == BatchEditMode.RECIPE) {
                state.batchEditState.selectedRecipeId ?: state.savedRecipes.firstOrNull()?.id
            } else {
                state.batchEditState.selectedRecipeId
            }
            state.copy(
                batchEditState = state.batchEditState.copy(
                    mode = mode,
                    selectedRecipeId = defaultRecipeId,
                    summaryMessage = null
                )
            )
        }
    }

    fun setBatchAutoEnhanceStrength(strength: Int) {
        _uiState.update { state ->
            state.copy(
                batchEditState = state.batchEditState.copy(
                    autoEnhanceStrength = strength.coerceIn(0, 100),
                    summaryMessage = null
                )
            )
        }
    }

    fun selectBatchRecipe(recipeId: String?) {
        _uiState.update { state ->
            state.copy(
                batchEditState = state.batchEditState.copy(
                    selectedRecipeId = recipeId,
                    summaryMessage = null
                )
            )
        }
    }

    fun runBatchEdit() {
        val initialState = _uiState.value
        val batch = initialState.batchEditState
        if (batch.isRunning || batch.items.isEmpty()) return

        val context = getApplication<Application>()
        val selectedRecipe = if (batch.mode == BatchEditMode.RECIPE) {
            initialState.savedRecipes.firstOrNull { it.id == batch.selectedRecipeId }
        } else {
            null
        }
        val paramsToApply: EditParams = when (batch.mode) {
            BatchEditMode.AUTO_ENHANCE -> EditParams.autoEnhanceAtStrength(batch.autoEnhanceStrength)
            BatchEditMode.CURRENT_EDITS -> initialState.editParams
            BatchEditMode.RECIPE -> selectedRecipe?.params ?: EditParams.autoEnhanceAtStrength(batch.autoEnhanceStrength)
        }
        val exportSettings = initialState.exportSettings
        val bypass = initialState.bypassClaheAndModels

        batchEditJob?.cancel()
        batchEditJob = viewModelScope.launch {
            val resetItems = batch.items.map {
                it.copy(status = BatchItemStatus.PENDING, outputPath = null, error = null)
            }
            _uiState.update {
                it.copy(
                    batchEditState = it.batchEditState.copy(
                        items = resetItems,
                        isRunning = true,
                        currentIndex = 0,
                        completedCount = 0,
                        failedCount = 0,
                        summaryMessage = null
                    )
                )
            }

            val recipeLut = selectedRecipe?.lutFileName?.let { fileName ->
                withContext(Dispatchers.IO) { recipeStore.loadCubeLut(fileName) }
            }
            val lutToApply = if (batch.mode == BatchEditMode.RECIPE) recipeLut else activeCubeLut
            val lutIntensity = if (batch.mode == BatchEditMode.RECIPE) {
                selectedRecipe?.lutIntensity ?: 100
            } else {
                initialState.activeLutIntensity
            }

            var completed = 0
            var failed = 0

            for (index in resetItems.indices) {
                val item = resetItems[index]
                _uiState.update { state ->
                    val updatedItems = state.batchEditState.items.toMutableList()
                    if (index in updatedItems.indices) {
                        updatedItems[index] = updatedItems[index].copy(status = BatchItemStatus.PROCESSING)
                    }
                    state.copy(
                        batchEditState = state.batchEditState.copy(
                            items = updatedItems,
                            currentIndex = index
                        )
                    )
                }

                val itemOutcome = withContext(Dispatchers.Default) {
                    val baseBitmap = ImagePreviewPipeline.decodeFullResBitmap(
                        context = context,
                        uri = item.uri,
                        sampleDrawableRes = item.sampleDrawableRes
                    )
                    if (baseBitmap == null) {
                        return@withContext com.prismforge.app.pipeline.ExportResult(
                            success = false,
                            error = "Could not decode photo."
                        )
                    }
                    var enhanced: Bitmap? = null
                    var finalBitmap: Bitmap? = null
                    try {
                        enhanced = if (bypass) {
                            fallbackMatrixEnhancer.enhance(baseBitmap, paramsToApply)
                        } else {
                            colorEnhancer.enhance(baseBitmap, paramsToApply)
                        }
                        finalBitmap = if (lutToApply != null && lutIntensity > 0) {
                            lutToApply.applyToBitmap(enhanced, lutIntensity)
                        } else {
                            enhanced
                        }
                        val meta = PhotoMetadata(
                            fileName = item.fileName,
                            width = finalBitmap.width,
                            height = finalBitmap.height,
                            formatLabel = item.formatBadge
                        )
                        ExportManager.saveToDevice(
                            context = context,
                            bitmap = finalBitmap,
                            metadata = meta,
                            settings = exportSettings
                        )
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (t: Throwable) {
                        CrashLogStore.recordError(context, "BatchEdit", t)
                        com.prismforge.app.pipeline.ExportResult(
                            success = false,
                            error = t.message ?: "Processing failed."
                        )
                    } finally {
                        if (finalBitmap != null && finalBitmap !== enhanced && finalBitmap !== baseBitmap && !finalBitmap.isRecycled) {
                            finalBitmap.recycle()
                        }
                        if (enhanced != null && enhanced !== baseBitmap && !enhanced.isRecycled) {
                            enhanced.recycle()
                        }
                        if (!baseBitmap.isRecycled) {
                            baseBitmap.recycle()
                        }
                    }
                }

                if (itemOutcome.success) completed++ else failed++

                _uiState.update { state ->
                    val updatedItems = state.batchEditState.items.toMutableList()
                    if (index in updatedItems.indices) {
                        updatedItems[index] = updatedItems[index].copy(
                            status = if (itemOutcome.success) BatchItemStatus.DONE else BatchItemStatus.FAILED,
                            outputPath = itemOutcome.displayPath,
                            error = itemOutcome.error
                        )
                    }
                    state.copy(
                        batchEditState = state.batchEditState.copy(
                            items = updatedItems,
                            completedCount = completed,
                            failedCount = failed
                        )
                    )
                }
            }

            val summary = if (failed == 0) {
                "Saved $completed of ${resetItems.size} photos to Pictures/PrismForge/"
            } else {
                "Saved $completed of ${resetItems.size} photos ($failed failed)."
            }
            _uiState.update { state ->
                state.copy(
                    batchEditState = state.batchEditState.copy(
                        isRunning = false,
                        summaryMessage = summary
                    )
                )
            }
        }
    }

    fun cancelBatchEdit() {
        batchEditJob?.cancel()
        _uiState.update { state ->
            state.copy(
                batchEditState = state.batchEditState.copy(
                    isRunning = false,
                    summaryMessage = "Batch cancelled (${state.batchEditState.completedCount} saved)."
                )
            )
        }
    }

    override fun onCleared() {
        previewJob?.cancel()
        settledPreviewJob?.cancel()
        tileProcessingJob?.cancel()
        batchEditJob?.cancel()
        modelDownloadJob?.cancel()
        hfSearchJob?.cancel()
        embeddedLlmEngine.closeAsync()
        onnxSessionCache.close()
        zeroDceRunner.close()
        val orig = _uiState.value.originalPreview
        fullResUpscaled?.takeIf { !it.isRecycled && it !== orig }?.recycle()
        fullResUpscaled = null
        interactivePreviewBase?.takeIf { !it.isRecycled && it !== orig }?.recycle()
        interactivePreviewBase = null
        super.onCleared()
    }

    companion object {
        const val INTERACTIVE_PREVIEW_EDGE_PX = 960
        const val MAX_PREVIEW_EDGE_PX = 1280
        const val MAX_UPSCALE_EDGE_PX = 5120
    }
}
