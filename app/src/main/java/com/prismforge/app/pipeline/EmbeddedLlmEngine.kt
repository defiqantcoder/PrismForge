package com.prismforge.app.pipeline

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LiteRtLmJniException
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import com.prismforge.app.data.EditParamsJsonParser
import com.prismforge.app.model.EditParams
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

sealed class EmbeddedLlmResult {
    data class Success(
        val params: EditParams,
        val latencyMs: Long,
        val backendLabel: String,
        val rawOutput: String,
        val usedHeuristics: Boolean
    ) : EmbeddedLlmResult()

    data class Fallback(
        val params: EditParams,
        val latencyMs: Long,
        val reason: String
    ) : EmbeddedLlmResult()
}

data class EmbeddedLlmProbe(
    val modelInstalled: Boolean,
    val isLoaded: Boolean,
    val modelName: String,
    val backendLabel: String,
    val lastError: String?
)

/**
 * Embedded on-device LLM engine powered by Google's LiteRT-LM Kotlin API.
 *
 * Strict lifecycle guarantees:
 * - All `Engine` and `Conversation` operations execute on one dedicated single-thread executor.
 * - Loads strictly from `filesDir/models/prompt_llm.litertlm` (never `assets/`).
 * - Tries `Backend.GPU()` first when GPU acceleration is enabled, falling back cleanly to `Backend.CPU()`.
 * - Stores the `Engine` reference only after `initialize()` succeeds; never closes an uninitialized engine.
 * - Closes `Conversation` before `Engine`, each at most once, guarded by [AtomicBoolean].
 */
class EmbeddedLlmEngine(
    private val context: Context,
    private val useGpuProvider: () -> Boolean = { true }
) {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "PrismForge-LiteRT-LM").apply { isDaemon = true }
    }

    private val isClosed = AtomicBoolean(false)

    // Engine is mutated strictly on [executor]; marked @Volatile for probeStatus() reads.
    @Volatile
    private var engine: Engine? = null
    private var loadedFilePath: String? = null
    private var loadedLastModified: Long = 0L
    private var loadedUseGpu: Boolean = false

    @Volatile
    private var activeBackendLabel: String = "Heuristics"

    @Volatile
    private var lastErrorMessage: String? = null

    fun modelFileOrNull(): File? =
        LocalModelRegistry.resolvePrivateModelFile(context, MODEL_FILE)

    fun hasInstalledModel(): Boolean = modelFileOrNull() != null

    fun probeStatus(): EmbeddedLlmProbe {
        val file = modelFileOrNull()
        val manifest = LocalModelRegistry.loadManifest(File(context.filesDir, LocalModelRegistry.ASSETS_MODELS_DIR))
        val entry = manifest[MODEL_SLOT_ID]
        val displayName = when {
            file == null -> "Instant Heuristics (No LLM downloaded)"
            !entry?.repoId.isNullOrBlank() -> entry.repoId.substringAfter('/', entry.repoId)
            else -> file.name
        }
        return EmbeddedLlmProbe(
            modelInstalled = file != null,
            isLoaded = engine != null && file != null,
            modelName = displayName,
            backendLabel = if (file != null) activeBackendLabel else "Heuristics",
            lastError = lastErrorMessage
        )
    }

    /**
     * Generates clamped [EditParams] from a plain-language photo edit request.
     * Falls back immediately to [LocalPromptHeuristics] if no model is installed or if
     * LiteRT-LM fails to initialize/generate valid JSON.
     */
    suspend fun generateAdjustments(
        prompt: String,
        currentParams: EditParams
    ): EmbeddedLlmResult {
        val start = System.currentTimeMillis()
        val file = modelFileOrNull()
        if (file == null || isClosed.get()) {
            val heuristic = LocalPromptHeuristics.interpret(prompt, currentParams)
            return EmbeddedLlmResult.Success(
                params = heuristic,
                latencyMs = System.currentTimeMillis() - start,
                backendLabel = "Heuristics",
                rawOutput = "",
                usedHeuristics = true
            )
        }

        val deferred = CompletableDeferred<EmbeddedLlmResult>()
        try {
            executor.execute {
                if (isClosed.get()) {
                    val heuristic = LocalPromptHeuristics.interpret(prompt, currentParams)
                    deferred.complete(
                        EmbeddedLlmResult.Fallback(
                            params = heuristic,
                            latencyMs = System.currentTimeMillis() - start,
                            reason = "LLM engine already closed."
                        )
                    )
                    return@execute
                }

                try {
                    val activeEngine = ensureEngineLocked(file, useGpuProvider())
                    if (activeEngine == null) {
                        val heuristic = LocalPromptHeuristics.interpret(prompt, currentParams)
                        deferred.complete(
                            EmbeddedLlmResult.Fallback(
                                params = heuristic,
                                latencyMs = System.currentTimeMillis() - start,
                                reason = lastErrorMessage ?: "Could not initialize built-in LLM."
                            )
                        )
                        return@execute
                    }

                    val convConfig = ConversationConfig(
                        systemInstruction = Contents.of(EditParamsJsonParser.SYSTEM_PROMPT),
                        samplerConfig = SamplerConfig(
                            topK = 20,
                            topP = 0.9,
                            temperature = 0.15
                        )
                    )
                    val userMessage = "Current params: ${EditParamsJsonParser.paramsToJson(currentParams)}\nRequest: $prompt"
                    // Use a fresh Conversation per prompt so chat history never overflows MAX_TOKENS.
                    val responseMsg = activeEngine.createConversation(convConfig).use { conv ->
                        try {
                            conv.sendMessage(
                                contents = Contents.of(userMessage),
                                thinkingConfig = ThinkingConfig(enableThinking = false)
                            )
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Throwable) {
                            // Retry once without explicit ThinkingConfig for models/runtimes that don't accept it.
                            conv.sendMessage(Contents.of(userMessage))
                        }
                    }

                    val rawText = responseMsg.contents.contents
                        .filterIsInstance<Content.Text>()
                        .joinToString("") { it.text }
                        .ifBlank { responseMsg.toString() }

                    val parsed = EditParamsJsonParser.parseEditParamsJson(rawText, currentParams)
                    val elapsed = System.currentTimeMillis() - start
                    if (parsed != null) {
                        lastErrorMessage = null
                        deferred.complete(
                            EmbeddedLlmResult.Success(
                                params = parsed,
                                latencyMs = elapsed,
                                backendLabel = activeBackendLabel,
                                rawOutput = rawText,
                                usedHeuristics = false
                            )
                        )
                    } else {
                        Log.w(LOG_TAG, "LLM returned non-JSON output; using heuristics fallback.")
                        lastErrorMessage = "Model output wasn't valid JSON — applied heuristics fallback."
                        val heuristic = LocalPromptHeuristics.interpret(prompt, currentParams)
                        deferred.complete(
                            EmbeddedLlmResult.Fallback(
                                params = heuristic,
                                latencyMs = elapsed,
                                reason = lastErrorMessage!!
                            )
                        )
                    }
                } catch (e: CancellationException) {
                    deferred.cancel(e)
                    throw e
                } catch (t: Throwable) {
                    val msg = "LiteRT-LM inference failed: ${t.javaClass.simpleName}: ${t.message}"
                    Log.e(LOG_TAG, msg, t)
                    lastErrorMessage = msg
                    resetResourcesLocked()
                    val heuristic = LocalPromptHeuristics.interpret(prompt, currentParams)
                    deferred.complete(
                        EmbeddedLlmResult.Fallback(
                            params = heuristic,
                            latencyMs = System.currentTimeMillis() - start,
                            reason = msg
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            val heuristic = LocalPromptHeuristics.interpret(prompt, currentParams)
            deferred.complete(
                EmbeddedLlmResult.Fallback(
                    params = heuristic,
                    latencyMs = System.currentTimeMillis() - start,
                    reason = "LLM executor unavailable: ${t.message}"
                )
            )
        }

        return deferred.await()
    }

    /**
     * Releases the currently loaded model/conversation on the dedicated executor (e.g., when
     * the user replaces or deletes `prompt_llm.litertlm`), keeping the executor reusable.
     */
    fun invalidateAsync() {
        if (isClosed.get()) return
        try {
            executor.execute {
                resetResourcesLocked()
                lastErrorMessage = null
                activeBackendLabel = if (hasInstalledModel()) "CPU" else "Heuristics"
            }
        } catch (_: Throwable) {
        }
    }

    /**
     * Final teardown called from `ViewModel.onCleared()`.
     * Runs strictly on this engine's own executor (never inside `viewModelScope`).
     */
    fun closeAsync() {
        if (!isClosed.compareAndSet(false, true)) return
        runCatching {
            executor.execute {
                resetResourcesLocked()
                executor.shutdown()
            }
        }.onFailure {
            executor.shutdown()
        }
    }

    private fun ensureEngineLocked(modelFile: File, preferGpu: Boolean): Engine? {
        val currentFileMatch = loadedFilePath == modelFile.absolutePath &&
            loadedLastModified == modelFile.lastModified() &&
            loadedUseGpu == preferGpu

        if (currentFileMatch && engine != null) {
            return engine
        }

        resetResourcesLocked()

        val initialized = initializeEngineWithFallbackLocked(modelFile, preferGpu) ?: return null
        engine = initialized.first
        activeBackendLabel = initialized.second
        loadedFilePath = modelFile.absolutePath
        loadedLastModified = modelFile.lastModified()
        loadedUseGpu = preferGpu
        lastErrorMessage = null
        return initialized.first
    }

    private fun initializeEngineWithFallbackLocked(
        modelFile: File,
        preferGpu: Boolean
    ): Pair<Engine, String>? {
        val cacheDir = context.cacheDir.absolutePath
        val candidates = if (preferGpu) {
            listOf(Backend.GPU() to "GPU", Backend.CPU() to "CPU")
        } else {
            listOf(Backend.CPU() to "CPU")
        }

        var lastErr: Throwable? = null
        for ((backend, label) in candidates) {
            try {
                val cfg = EngineConfig(
                    modelPath = modelFile.absolutePath,
                    backend = backend,
                    maxNumTokens = MAX_TOKENS,
                    cacheDir = cacheDir
                )
                val candidateEngine = Engine(cfg)
                candidateEngine.initialize()
                // Store / return ONLY after initialize() succeeded.
                Log.d(LOG_TAG, "LiteRT-LM initialized on $label for ${modelFile.name}")
                return candidateEngine to label
            } catch (e: LiteRtLmJniException) {
                Log.w(LOG_TAG, "LiteRT-LM $label init JNI error: ${e.message}")
                lastErr = e
            } catch (t: Throwable) {
                Log.w(LOG_TAG, "LiteRT-LM $label init failed: ${t.javaClass.simpleName}: ${t.message}")
                lastErr = t
            }
        }

        lastErrorMessage = "LiteRT-LM init failed: ${lastErr?.javaClass?.simpleName}: ${lastErr?.message}"
        return null
    }

    private fun resetResourcesLocked() {
        val eng = engine
        engine = null
        loadedFilePath = null
        loadedLastModified = 0L
        if (eng != null) {
            try { eng.close() } catch (_: Throwable) {}
        }
    }

    companion object {
        private const val LOG_TAG = "PrismForgeLLM"
        const val MODEL_SLOT_ID = "prompt_llm"
        const val MODEL_FILE = "prompt_llm.litertlm"
        private const val MAX_TOKENS = 1024
    }
}
