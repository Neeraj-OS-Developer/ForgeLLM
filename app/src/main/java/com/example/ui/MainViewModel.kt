package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.AppContainer
import com.example.data.local.ConversationEntity
import com.example.data.local.ConversationSearchResult
import com.example.data.local.MessageEntity
import com.example.data.local.ModelEntity
import com.example.data.local.PromptTemplateEntity
import com.example.data.model.AppScreen
import com.example.data.model.BubbleAccentPreset
import com.example.data.model.EngineConfig
import com.example.data.model.HardwareProfile
import com.example.data.model.ImportProgress
import com.example.data.model.KvCacheType
import com.example.data.model.ModelCapabilities
import com.example.data.model.RamTelemetry
import com.example.data.model.StorageSummary
import com.example.engine.ModelCapabilityProbe
import com.example.engine.StreamEvent
import com.example.service.InferenceService
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EngineStatus(
    val isNativeAvailable: Boolean = false,
    val nativeUnavailableReason: String? = null,
    val backendInfo: String = "Precompiled",
    val activeModel: ModelEntity? = null,
    val isLoadingModel: Boolean = false,
    val isGenerating: Boolean = false,
    val tokensPerSec: Double = 0.0,
    val peakTokensPerSec: Double = 0.0,
    val generatedTokens: Int = 0,
    val contextUsed: Int = 0,
    val contextSize: Int = 2048,
    val warningMessage: String? = null,
    val isProbingCapabilities: Boolean = false,
    val capabilities: ModelCapabilities = ModelCapabilities()
) {
    val contextUsagePercent: Int
        get() = if (contextSize > 0) ((contextUsed * 100f) / contextSize).toInt().coerceIn(0, 100) else 0
}

data class BannerMessage(
    val text: String,
    val isError: Boolean = false,
    val id: Long = System.currentTimeMillis()
)

class MainViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val llamaBridge = container.llamaBridge
    private val memoryGuard = container.memoryGuard
    private val storageManager = container.storageManager
    private val chatRepo = container.chatRepository
    private val modelRepo = container.modelRepository
    private val promptTemplateRepo = container.promptTemplateRepository
    private val settingsRepo = container.settingsRepository

    val hardwareProfile: HardwareProfile = container.initialHardwareProfile
    val engineConfig: StateFlow<EngineConfig> = settingsRepo.config
    val ramTelemetry: StateFlow<RamTelemetry> = memoryGuard.telemetry

    private val _currentScreen = MutableStateFlow(AppScreen.CHAT)
    val currentScreen: StateFlow<AppScreen> = _currentScreen.asStateFlow()

    private val _activeConversationId = MutableStateFlow<Long?>(null)
    val activeConversationId: StateFlow<Long?> = _activeConversationId.asStateFlow()

    private val _historySearchQuery = MutableStateFlow("")
    val historySearchQuery: StateFlow<String> = _historySearchQuery.asStateFlow()

    val conversations: StateFlow<List<ConversationEntity>> = chatRepo.conversations
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchedConversations: StateFlow<List<ConversationSearchResult>> = _historySearchQuery
        .flatMapLatest { raw ->
            val q = raw.trim()
            if (q.isEmpty()) {
                chatRepo.conversations.map { list ->
                    list.map { ConversationSearchResult(conversation = it, matchedSnippet = null) }
                }
            } else {
                chatRepo.searchConversations(q)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun updateHistorySearchQuery(query: String) {
        _historySearchQuery.value = query
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val activeMessages: StateFlow<List<MessageEntity>> = _activeConversationId
        .flatMapLatest { convId ->
            if (convId == null) flowOf(emptyList()) else chatRepo.observeMessages(convId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val models: StateFlow<List<ModelEntity>> = modelRepo.models
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val promptTemplates: StateFlow<List<PromptTemplateEntity>> = promptTemplateRepo.templates
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _storageSummary = MutableStateFlow(storageManager.getStorageSummary())
    val storageSummary: StateFlow<StorageSummary> = _storageSummary.asStateFlow()

    private val _importProgress = MutableStateFlow<ImportProgress>(ImportProgress.Idle)
    val importProgress: StateFlow<ImportProgress> = _importProgress.asStateFlow()

    private val _engineStatus = MutableStateFlow(
        EngineStatus(
            isNativeAvailable = llamaBridge.isNativeAvailable,
            nativeUnavailableReason = llamaBridge.loadFailureReason,
            backendInfo = llamaBridge.getBackendInfo(),
            contextSize = settingsRepo.config.value.contextSize
        )
    )
    val engineStatus: StateFlow<EngineStatus> = _engineStatus.asStateFlow()

    private val _bannerMessage = MutableStateFlow<BannerMessage?>(null)
    val bannerMessage: StateFlow<BannerMessage?> = _bannerMessage.asStateFlow()

    private var importJob: Job? = null
    private var generationJob: Job? = null

    init {
        memoryGuard.setCriticalMarginMb(engineConfig.value.criticalRamMarginMb)
        memoryGuard.startMonitoring(viewModelScope, intervalMs = 1000L)
        refreshStorage()
        viewModelScope.launch {
            promptTemplateRepo.ensureSeeded()
        }
    }

    fun navigateTo(screen: AppScreen) {
        _currentScreen.value = screen
        if (screen == AppScreen.MODELS) {
            refreshStorage()
        }
    }

    fun dismissBanner() {
        _bannerMessage.value = null
    }

    private fun showBanner(text: String, isError: Boolean = false) {
        _bannerMessage.value = BannerMessage(text = text, isError = isError)
    }

    fun refreshStorage() {
        _storageSummary.value = storageManager.getStorageSummary()
    }

    // --- SAF Model Import ---

    fun importModelFromUri(uri: Uri) {
        importJob?.cancel()
        importJob = viewModelScope.launch {
            storageManager.importFromSafUri(uri) { imported ->
                modelRepo.saveImportedModel(imported.file, imported.metadata)
            }.collect { progress ->
                _importProgress.value = progress
                when (progress) {
                    is ImportProgress.Done -> {
                        refreshStorage()
                        showBanner("Imported ${progress.modelName}")
                    }
                    is ImportProgress.Failed -> {
                        showBanner(progress.error, isError = true)
                    }
                    else -> Unit
                }
            }
        }
    }

    fun cancelImport() {
        importJob?.cancel()
        importJob = null
        _importProgress.value = ImportProgress.Idle
        refreshStorage()
        showBanner("Model import cancelled.")
    }

    fun clearImportProgress() {
        _importProgress.value = ImportProgress.Idle
    }

    // --- Model Lifecycle ---

    fun loadModel(model: ModelEntity) {
        if (_engineStatus.value.isLoadingModel) return
        val cfg = engineConfig.value

        // Pre-flight RAM safety check
        val ram = memoryGuard.refreshNow()
        val estMb = model.estimatedRamMb(cfg.contextSize, cfg.kvCacheType)
        if (!llamaBridge.isNativeAvailable) {
            _engineStatus.update {
                it.copy(
                    warningMessage = llamaBridge.loadFailureReason
                )
            }
            showBanner(
                llamaBridge.loadFailureReason ?: "Precompiled llama.cpp engine unavailable on this device ABI.",
                isError = true
            )
            return
        }

        if (estMb > ram.freeMb + 256L) {
            showBanner(
                "Low RAM warning: ${model.displayName} needs ~${estMb} MB, free RAM is ${ram.freeMb} MB. Using mmap + Q4_0 KV cache recommended.",
                isError = true
            )
        }

        viewModelScope.launch {
            _engineStatus.update { it.copy(isLoadingModel = true, warningMessage = null) }
            InferenceService.updateStatus(
                appContext,
                "Loading ${model.displayName}",
                "Smart mmap active · ${cfg.kvCacheType.label} KV · ${cfg.contextSize} ctx",
                showStop = false
            )

            val result = llamaBridge.loadModel(model.filePath, cfg, freeRamMb = ram.freeMb)
            result.onSuccess { loadRes ->
                _engineStatus.update {
                    it.copy(
                        activeModel = model,
                        isLoadingModel = false,
                        backendInfo = loadRes.backendLabel,
                        contextUsed = 0,
                        contextSize = loadRes.appliedContextSize,
                        tokensPerSec = 0.0,
                        peakTokensPerSec = 0.0,
                        generatedTokens = 0,
                        warningMessage = loadRes.compressionNote,
                        isProbingCapabilities = true,
                        capabilities = ModelCapabilities(isModelLoaded = true, isProbed = false)
                    )
                }
                InferenceService.updateStatus(
                    appContext,
                    "${model.displayName} Loaded",
                    "${loadRes.backendLabel} · Testing model capabilities…",
                    showStop = false
                )
                val probed = ModelCapabilityProbe.probeLoadedModel(
                    model = model,
                    llamaBridge = llamaBridge,
                    freeRamMb = memoryGuard.refreshNow().freeMb
                )
                _engineStatus.update { current ->
                    if (current.activeModel?.id == model.id) {
                        current.copy(
                            isProbingCapabilities = false,
                            capabilities = probed
                        )
                    } else {
                        current
                    }
                }
                InferenceService.updateStatus(
                    appContext,
                    "${model.displayName} Loaded",
                    "${loadRes.backendLabel} · ${probed.supportedCount} capabilities verified · Ready",
                    showStop = false
                )
                val compressSummary = if (loadRes.usedCompressionFallback) {
                    " (${loadRes.compressionNote ?: "Auto-compressed"})"
                } else {
                    ""
                }
                val attachNote = if (probed.canAttachAnyMedia) {
                    "Media enabled"
                } else {
                    "Text-only"
                }
                showBanner("Loaded ${model.displayName}$compressSummary · $attachNote")
            }.onFailure { err ->
                _engineStatus.update {
                    it.copy(
                        isLoadingModel = false,
                        isProbingCapabilities = false,
                        capabilities = ModelCapabilities(),
                        warningMessage = err.message
                    )
                }
                InferenceService.stop(appContext)
                showBanner(err.message ?: "Failed to load model.", isError = true)
            }
        }
    }

    fun rerunCapabilityProbe() {
        val activeModel = _engineStatus.value.activeModel ?: return
        if (_engineStatus.value.isProbingCapabilities || _engineStatus.value.isGenerating) return
        viewModelScope.launch {
            _engineStatus.update { it.copy(isProbingCapabilities = true) }
            val probed = ModelCapabilityProbe.probeLoadedModel(
                model = activeModel,
                llamaBridge = llamaBridge,
                freeRamMb = memoryGuard.refreshNow().freeMb
            )
            _engineStatus.update { current ->
                if (current.activeModel?.id == activeModel.id) {
                    current.copy(isProbingCapabilities = false, capabilities = probed)
                } else {
                    current
                }
            }
            showBanner(
                "Tested ${activeModel.displayName}: ${probed.supportedCount} supported" +
                    if (probed.canAttachAnyMedia) " · Upload enabled" else " · Upload locked"
            )
        }
    }

    fun unloadModel() {
        generationJob?.cancel()
        viewModelScope.launch {
            llamaBridge.unloadModel()
            _engineStatus.update {
                it.copy(
                    activeModel = null,
                    isGenerating = false,
                    isLoadingModel = false,
                    isProbingCapabilities = false,
                    tokensPerSec = 0.0,
                    peakTokensPerSec = 0.0,
                    generatedTokens = 0,
                    contextUsed = 0,
                    capabilities = ModelCapabilities()
                )
            }
            InferenceService.stop(appContext)
            showBanner("Model unloaded · Native memory freed.")
        }
    }

    fun deleteModel(model: ModelEntity) {
        viewModelScope.launch {
            if (_engineStatus.value.activeModel?.id == model.id) {
                unloadModel()
            }
            val deleted = storageManager.deleteModelFile(model.filePath)
            if (deleted) {
                modelRepo.deleteModel(model.id)
                refreshStorage()
                showBanner("Deleted ${model.displayName}")
            } else {
                showBanner("Could not remove model file from disk.", isError = true)
            }
        }
    }

    // --- Conversations & Streaming Chat ---

    fun startNewChat() {
        generationJob?.cancel()
        llamaBridge.abortGeneration()
        viewModelScope.launch {
            llamaBridge.clearKvCache()
            _activeConversationId.value = null
            _engineStatus.update {
                it.copy(
                    isGenerating = false,
                    contextUsed = 0,
                    tokensPerSec = 0.0,
                    peakTokensPerSec = 0.0,
                    generatedTokens = 0,
                    warningMessage = null
                )
            }
        }
    }

    fun selectConversation(conversation: ConversationEntity) {
        generationJob?.cancel()
        llamaBridge.abortGeneration()
        _activeConversationId.value = conversation.id
        _currentScreen.value = AppScreen.CHAT
        viewModelScope.launch {
            llamaBridge.clearKvCache()
            _engineStatus.update {
                it.copy(
                    isGenerating = false,
                    contextUsed = 0,
                    generatedTokens = 0,
                    tokensPerSec = 0.0,
                    peakTokensPerSec = 0.0
                )
            }
        }
    }

    fun deleteConversation(conversationId: Long) {
        viewModelScope.launch {
            chatRepo.deleteConversation(conversationId)
            if (_activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
            showBanner("Conversation deleted.")
        }
    }

    fun updateSystemPrompt(prompt: String) {
        settingsRepo.update { it.copy(systemPrompt = prompt) }
        showBanner("System prompt updated.")
    }

    fun savePromptTemplate(
        id: Long?,
        title: String,
        badge: String,
        prompt: String,
        applyImmediately: Boolean = false
    ) {
        viewModelScope.launch {
            promptTemplateRepo.saveTemplate(
                id = id,
                title = title,
                badge = badge,
                prompt = prompt
            )
            if (applyImmediately && prompt.isNotBlank()) {
                settingsRepo.update { it.copy(systemPrompt = prompt.trim()) }
            }
            showBanner(if (id == null) "Saved prompt template \"$title\"" else "Updated \"$title\"")
        }
    }

    fun applyPromptTemplate(template: PromptTemplateEntity) {
        settingsRepo.update { it.copy(systemPrompt = template.prompt) }
        showBanner("Applied \"${template.title}\" system prompt")
    }

    fun deletePromptTemplate(template: PromptTemplateEntity) {
        viewModelScope.launch {
            promptTemplateRepo.deleteTemplate(template.id)
            showBanner("Deleted template \"${template.title}\"")
        }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _engineStatus.value.isGenerating) return

        val cfg = engineConfig.value
        val activeModel = _engineStatus.value.activeModel

        viewModelScope.launch {
            val isNewConv = _activeConversationId.value == null
            val convId = _activeConversationId.value ?: chatRepo.createConversation(
                title = text.replace("\n", " ").take(48),
                modelName = activeModel?.displayName ?: "No model loaded",
                systemPrompt = cfg.systemPrompt
            ).also { _activeConversationId.value = it }

            val priorHistory = if (isNewConv) {
                emptyList()
            } else {
                activeMessages.value.filter { it.role == "user" || it.role == "assistant" }
            }
            chatRepo.addMessage(convId, role = "user", content = text)

            if (!llamaBridge.isNativeAvailable || activeModel == null) {
                val notice = if (!llamaBridge.isNativeAvailable) {
                    llamaBridge.loadFailureReason
                        ?: "The bundled precompiled `llama.cpp` runtime could not load on this device architecture."
                } else {
                    "No `.gguf` model is currently loaded. Open the **Models** tab, import a `.gguf` file via Storage Access Framework, and tap **Load** to begin on-device streaming inference."
                }
                chatRepo.addMessage(convId, role = "system_notice", content = notice)
                return@launch
            }

            // Build ChatML prompt from recent history with automatic context shifting
            val effectiveSystemPrompt = buildString {
                append(cfg.systemPrompt.trim())
                if (cfg.thinkModeEnabled) {
                    append("\n\n[Thinking Mode ON] Reason carefully step by step inside <think>...</think> tags before writing your final concise answer.")
                }
                if (cfg.researchModeEnabled) {
                    append("\n\n[Deep Research Mode ON] Provide a thorough, well-structured analysis covering key facts, trade-offs, edge cases, and practical takeaways. Because you run offline without web access, clearly note any details that need live verification.")
                }
            }.trim()

            val formattedPrompt = buildChatMlPromptWithContextShift(
                systemPrompt = effectiveSystemPrompt,
                history = priorHistory,
                latestUserText = text,
                contextSize = cfg.contextSize,
                reservedGenTokens = cfg.maxTokens.coerceAtMost(cfg.contextSize / 3)
            )

            // Pre-flight Memory Guard check
            val criticalReason = memoryGuard.checkCriticalAbortReason()
            if (criticalReason != null) {
                chatRepo.addMessage(convId, role = "system_notice", content = criticalReason)
                _engineStatus.update { it.copy(warningMessage = criticalReason) }
                showBanner("Memory Guard blocked generation due to critical free RAM.", isError = true)
                return@launch
            }

            val assistantMsgId = chatRepo.addMessage(convId, role = "assistant", content = "")
            _engineStatus.update {
                it.copy(
                    isGenerating = true,
                    tokensPerSec = 0.0,
                    peakTokensPerSec = 0.0,
                    generatedTokens = 0,
                    warningMessage = null
                )
            }
            InferenceService.updateStatus(
                appContext,
                "Generating · ${activeModel.displayName}",
                "Memory Guard active · Streaming tokens",
                showStop = true
            )

            val buffer = StringBuilder()
            var lastDbWriteMs = 0L

            generationJob = launch {
                llamaBridge.generateStream(
                    formattedPrompt = formattedPrompt,
                    config = cfg,
                    isNewConversation = isNewConv,
                    abortReasonProvider = { memoryGuard.checkCriticalAbortReason() }
                ).collect { event ->
                    when (event) {
                        is StreamEvent.Token -> {
                            buffer.append(event.text)
                            _engineStatus.update {
                                it.copy(
                                    tokensPerSec = event.tokPerSec,
                                    peakTokensPerSec = maxOf(it.peakTokensPerSec, event.tokPerSec),
                                    generatedTokens = event.generatedTokens,
                                    contextUsed = event.contextUsed,
                                    contextSize = if (event.contextSize > 0) event.contextSize else it.contextSize
                                )
                            }
                            val now = System.currentTimeMillis()
                            if (now - lastDbWriteMs >= 65L) {
                                lastDbWriteMs = now
                                chatRepo.updateMessage(assistantMsgId, buffer.toString(), event.tokPerSec)
                            }
                        }
                        is StreamEvent.Completed -> {
                            chatRepo.updateMessage(assistantMsgId, buffer.toString().trimEnd(), event.tokPerSec)
                            _engineStatus.update {
                                it.copy(
                                    isGenerating = false,
                                    tokensPerSec = event.tokPerSec,
                                    peakTokensPerSec = maxOf(it.peakTokensPerSec, event.tokPerSec),
                                    generatedTokens = event.totalTokens.coerceAtLeast(it.generatedTokens),
                                    contextUsed = event.contextUsed
                                )
                            }
                            InferenceService.updateStatus(
                                appContext,
                                "${activeModel.displayName} Loaded",
                                "Idle · Last run ${"%.1f".format(event.tokPerSec)} t/s",
                                showStop = false
                            )
                        }
                        is StreamEvent.Aborted -> {
                            val finalContent = buffer.toString().ifBlank { "_Generation stopped._" }
                            chatRepo.updateMessage(assistantMsgId, finalContent, _engineStatus.value.tokensPerSec)
                            _engineStatus.update {
                                it.copy(
                                    isGenerating = false,
                                    warningMessage = event.reason
                                )
                            }
                            showBanner(event.reason, isError = event.reason.contains("Memory Guard"))
                            InferenceService.updateStatus(
                                appContext,
                                "${activeModel.displayName} Loaded",
                                "Paused · Memory Guard active",
                                showStop = false
                            )
                        }
                        is StreamEvent.Error -> {
                            chatRepo.updateMessage(
                                assistantMsgId,
                                if (buffer.isNotEmpty()) buffer.toString() else "Error: ${event.message}",
                                0.0
                            )
                            _engineStatus.update {
                                it.copy(
                                    isGenerating = false,
                                    warningMessage = event.message
                                )
                            }
                            showBanner(event.message, isError = true)
                        }
                    }
                }
            }
        }
    }

    fun stopGeneration() {
        llamaBridge.abortGeneration()
        generationJob?.cancel()
        generationJob = null
        _engineStatus.update { it.copy(isGenerating = false) }
        val activeModel = _engineStatus.value.activeModel
        if (activeModel != null) {
            InferenceService.updateStatus(
                appContext,
                "${activeModel.displayName} Loaded",
                "Stopped by user · Ready",
                showStop = false
            )
        }
    }

    // --- Engine Settings ---

    fun updateContextSize(nCtx: Int) {
        settingsRepo.update { it.copy(contextSize = nCtx.coerceIn(512, 8192)) }
        _engineStatus.update { it.copy(contextSize = nCtx.coerceIn(512, 8192)) }
    }

    fun updateBatchSize(nBatch: Int) {
        settingsRepo.update { it.copy(batchSize = nBatch.coerceIn(64, 1024)) }
    }

    fun updateCpuThreads(threads: Int) {
        val maxCores = hardwareProfile.totalCpuCores
        settingsRepo.update {
            val safe = threads.coerceIn(1, maxCores)
            it.copy(
                cpuThreads = safe,
                cpuThreadsBatch = it.cpuThreadsBatch.coerceAtLeast(safe)
            )
        }
    }

    fun updateGpuLayers(layers: Int) {
        settingsRepo.update { it.copy(gpuLayers = layers.coerceIn(0, 64)) }
    }

    fun updateKvCacheType(type: KvCacheType) {
        settingsRepo.update { it.copy(kvCacheType = type) }
        showBanner("KV cache set to ${type.shortLabel} (${type.label})")
    }

    fun updateAutoCompressOnLoad(enabled: Boolean) {
        settingsRepo.update { it.copy(autoCompressOnLoad = enabled) }
    }

    fun updateFlashAttention(enabled: Boolean) {
        settingsRepo.update { it.copy(flashAttention = enabled) }
    }

    fun updateTemperature(temp: Float) {
        settingsRepo.update { it.copy(temperature = temp.coerceIn(0f, 2f)) }
    }

    fun updateTopP(topP: Float) {
        settingsRepo.update { it.copy(topP = topP.coerceIn(0.05f, 1f)) }
    }

    fun updateTopK(topK: Int) {
        settingsRepo.update { it.copy(topK = topK.coerceIn(1, 100)) }
    }

    fun updateSystemPromptSettings(
        systemPrompt: String,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        maxTokens: Int
    ) {
        settingsRepo.update {
            it.copy(
                systemPrompt = systemPrompt.ifBlank { it.systemPrompt },
                temperature = temperature.coerceIn(0f, 2f),
                topP = topP.coerceIn(0.05f, 1f),
                topK = topK.coerceIn(1, 100),
                repeatPenalty = repeatPenalty.coerceIn(1.0f, 1.5f),
                maxTokens = maxTokens.coerceIn(128, 4096)
            )
        }
        showBanner("Updated system prompt & sampling settings")
    }

    fun updateCriticalRamMargin(marginMb: Int) {
        val safe = marginMb.coerceIn(256, 2048)
        settingsRepo.update { it.copy(criticalRamMarginMb = safe) }
        memoryGuard.setCriticalMarginMb(safe)
    }

    fun toggleAutoScroll() {
        val next = !engineConfig.value.autoScrollEnabled
        settingsRepo.update { it.copy(autoScrollEnabled = next) }
        showBanner(if (next) "Auto-scroll enabled" else "Auto-scroll disabled (manual scroll)")
    }

    fun toggleThinkMode() {
        val next = !engineConfig.value.thinkModeEnabled
        settingsRepo.update { it.copy(thinkModeEnabled = next) }
    }

    fun toggleResearchMode() {
        val next = !engineConfig.value.researchModeEnabled
        settingsRepo.update { it.copy(researchModeEnabled = next) }
    }

    fun updateBubbleAccentPreset(preset: BubbleAccentPreset) {
        settingsRepo.update { it.copy(bubbleAccentPreset = preset) }
    }

    fun updateCustomBubbleAccentHex(hex: String) {
        val normalized = if (hex.startsWith("#")) hex.uppercase() else "#${hex.uppercase()}"
        if (!normalized.matches(Regex("^#[0-9A-F]{6}$"))) return
        settingsRepo.update {
            it.copy(
                bubbleAccentPreset = BubbleAccentPreset.CUSTOM,
                customBubbleAccentHex = normalized
            )
        }
    }

    fun updateFontScale(scale: Float) {
        val safe = (kotlin.math.round(scale * 20f) / 20f).coerceIn(0.80f, 1.40f)
        settingsRepo.update { it.copy(fontScale = safe) }
    }

    fun resetAppearanceSettings() {
        settingsRepo.update {
            it.copy(
                bubbleAccentPreset = BubbleAccentPreset.INDIGO,
                customBubbleAccentHex = "#38BDF8",
                fontScale = 1.0f
            )
        }
        showBanner("Appearance reset to default.")
    }

    fun resetToRecommendedSettings() {
        settingsRepo.resetToRecommended(hardwareProfile)
        val rec = hardwareProfile.recommendedConfig
        memoryGuard.setCriticalMarginMb(rec.criticalRamMarginMb)
        _engineStatus.update { it.copy(contextSize = rec.contextSize) }
        showBanner("Applied ${hardwareProfile.profileTier} auto-recommended defaults.")
    }

    private fun buildChatMlPromptWithContextShift(
        systemPrompt: String,
        history: List<MessageEntity>,
        latestUserText: String,
        contextSize: Int,
        reservedGenTokens: Int
    ): String {
        val systemBlock = if (systemPrompt.isNotBlank()) {
            "<|im_start|>system\n$systemPrompt<|im_end|>\n"
        } else {
            ""
        }
        val latestBlock = "<|im_start|>user\n$latestUserText<|im_end|>\n<|im_start|>assistant\n"
        val charBudget = ((contextSize - reservedGenTokens).coerceAtLeast(256)) * 4
        var usedChars = systemBlock.length + latestBlock.length

        val keptTurns = ArrayDeque<String>()
        for (msg in history.asReversed()) {
            if (msg.content.isBlank()) continue
            val role = if (msg.role == "assistant") "assistant" else "user"
            val block = "<|im_start|>$role\n${msg.content.trim()}<|im_end|>\n"
            if (usedChars + block.length > charBudget) {
                break
            }
            keptTurns.addFirst(block)
            usedChars += block.length
        }

        return buildString(usedChars) {
            append(systemBlock)
            for (turn in keptTurns) {
                append(turn)
            }
            append(latestBlock)
        }
    }

    override fun onCleared() {
        memoryGuard.stopMonitoring()
        generationJob?.cancel()
        super.onCleared()
    }

    class Factory(
        private val application: Application,
        private val container: AppContainer
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return MainViewModel(application, container) as T
        }
    }
}
