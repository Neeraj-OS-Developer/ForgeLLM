package com.example.data.repository

import android.content.Context
import com.example.data.local.ChatDao
import com.example.data.local.ConversationEntity
import com.example.data.local.ConversationSearchResult
import com.example.data.local.MessageEntity
import com.example.data.local.ModelDao
import com.example.data.local.ModelEntity
import com.example.data.local.PromptTemplateDao
import com.example.data.local.PromptTemplateEntity
import com.example.data.model.BubbleAccentPreset
import com.example.data.model.EngineConfig
import com.example.data.model.GgufMetadata
import com.example.data.model.HardwareProfile
import com.example.data.model.KvCacheType
import com.example.data.model.SystemPromptPresets
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

class ChatRepository(private val chatDao: ChatDao) {

    val conversations: Flow<List<ConversationEntity>> = chatDao.observeConversations()

    fun searchConversations(rawQuery: String): Flow<List<ConversationSearchResult>> {
        val escaped = rawQuery
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return chatDao.searchConversations(escaped)
    }

    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>> =
        chatDao.observeMessages(conversationId)

    suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity> =
        chatDao.getMessagesOnce(conversationId)

    suspend fun createConversation(
        title: String,
        modelName: String,
        systemPrompt: String
    ): Long = chatDao.insertConversation(
        ConversationEntity(
            title = title.take(60),
            modelName = modelName,
            systemPrompt = systemPrompt
        )
    )

    suspend fun addMessage(
        conversationId: Long,
        role: String,
        content: String,
        tokensPerSec: Double = 0.0
    ): Long {
        val id = chatDao.insertMessage(
            MessageEntity(
                conversationId = conversationId,
                role = role,
                content = content,
                tokensPerSec = tokensPerSec
            )
        )
        chatDao.touchConversation(conversationId)
        return id
    }

    suspend fun updateMessage(id: Long, content: String, tokensPerSec: Double) {
        chatDao.updateMessageContent(id, content, tokensPerSec)
    }

    suspend fun updateTitle(conversationId: Long, title: String) {
        chatDao.updateConversationTitle(conversationId, title.take(60))
    }

    suspend fun deleteConversation(conversationId: Long) {
        chatDao.deleteConversation(conversationId)
    }

    suspend fun getConversation(conversationId: Long): ConversationEntity? =
        chatDao.getConversation(conversationId)
}

class ModelRepository(private val modelDao: ModelDao) {

    val models: Flow<List<ModelEntity>> = modelDao.observeModels()

    suspend fun saveImportedModel(file: File, metadata: GgufMetadata): Long =
        modelDao.insertModel(
            ModelEntity(
                fileName = file.name,
                displayName = metadata.modelName,
                filePath = file.absolutePath,
                fileSizeBytes = metadata.fileSizeBytes,
                architecture = metadata.architecture,
                quantization = metadata.quantization,
                ggufVersion = metadata.ggufVersion,
                tensorCount = metadata.tensorCount,
                contextLength = metadata.contextLength,
                blockCount = metadata.blockCount,
                embeddingLength = metadata.embeddingLength,
                headCount = metadata.headCount,
                headCountKv = metadata.headCountKv
            )
        )

    suspend fun deleteModel(id: Long) = modelDao.deleteModelById(id)

    suspend fun getModelById(id: Long): ModelEntity? = modelDao.getModelById(id)
}

class PromptTemplateRepository(private val templateDao: PromptTemplateDao) {

    val templates: Flow<List<PromptTemplateEntity>> = templateDao.observeTemplates()

    suspend fun ensureSeeded() {
        if (templateDao.countTemplates() == 0) {
            val baseTime = System.currentTimeMillis()
            val defaults = SystemPromptPresets.entries.mapIndexed { idx, preset ->
                PromptTemplateEntity(
                    title = preset.title,
                    badge = preset.badge,
                    prompt = preset.prompt,
                    isBuiltIn = true,
                    updatedAt = baseTime - (idx * 1000L)
                )
            }
            templateDao.insertAll(defaults)
        }
    }

    suspend fun saveTemplate(
        id: Long?,
        title: String,
        badge: String,
        prompt: String
    ) {
        val cleanTitle = title.trim().ifBlank { "Untitled Template" }.take(48)
        val cleanBadge = badge.trim().ifBlank { "Custom" }.take(14)
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty()) return

        if (id == null || id == 0L) {
            templateDao.insertTemplate(
                PromptTemplateEntity(
                    title = cleanTitle,
                    badge = cleanBadge,
                    prompt = cleanPrompt,
                    isBuiltIn = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } else {
            templateDao.updateTemplate(
                PromptTemplateEntity(
                    id = id,
                    title = cleanTitle,
                    badge = cleanBadge,
                    prompt = cleanPrompt,
                    isBuiltIn = false,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    suspend fun deleteTemplate(id: Long) {
        templateDao.deleteTemplateById(id)
    }
}

class SettingsRepository(
    context: Context,
    hardwareProfile: HardwareProfile
) {
    private val prefs = context.getSharedPreferences("forgellm_engine_prefs", Context.MODE_PRIVATE)

    private val _config = MutableStateFlow(loadOrInit(hardwareProfile))
    val config: StateFlow<EngineConfig> = _config.asStateFlow()

    private fun loadOrInit(profile: HardwareProfile): EngineConfig {
        val initialized = prefs.getBoolean(KEY_INITIALIZED, false)
        if (!initialized) {
            // Auto-apply Hardware Profiler recommended defaults on very first launch
            val rec = profile.recommendedConfig
            persist(rec)
            return rec
        }
        val rec = profile.recommendedConfig
        return EngineConfig(
            contextSize = prefs.getInt(KEY_CTX, rec.contextSize).coerceIn(512, 8192),
            batchSize = prefs.getInt(KEY_BATCH, rec.batchSize).coerceIn(64, 1024),
            cpuThreads = prefs.getInt(KEY_THREADS, rec.cpuThreads).coerceIn(1, profile.totalCpuCores),
            cpuThreadsBatch = prefs.getInt(KEY_THREADS_BATCH, rec.cpuThreadsBatch).coerceIn(1, profile.totalCpuCores),
            gpuLayers = prefs.getInt(KEY_GPU_LAYERS, rec.gpuLayers).coerceIn(0, 80),
            kvCacheType = KvCacheType.fromCode(prefs.getInt(KEY_KV_TYPE, rec.kvCacheType.nativeCode)),
            flashAttention = prefs.getBoolean(KEY_FLASH_ATTN, rec.flashAttention),
            temperature = prefs.getFloat(KEY_TEMP, rec.temperature).coerceIn(0f, 2f),
            topP = prefs.getFloat(KEY_TOP_P, rec.topP).coerceIn(0.05f, 1f),
            topK = prefs.getInt(KEY_TOP_K, rec.topK).coerceIn(1, 120),
            repeatPenalty = prefs.getFloat(KEY_REPEAT_PENALTY, rec.repeatPenalty).coerceIn(1.0f, 1.5f),
            maxTokens = prefs.getInt(KEY_MAX_TOKENS, rec.maxTokens).coerceIn(128, 4096),
            criticalRamMarginMb = prefs.getInt(KEY_RAM_MARGIN, rec.criticalRamMarginMb).coerceIn(256, 2048),
            systemPrompt = prefs.getString(KEY_SYS_PROMPT, SystemPromptPresets.DEFAULT.prompt)
                ?: SystemPromptPresets.DEFAULT.prompt,
            autoScrollEnabled = prefs.getBoolean(KEY_AUTO_SCROLL, false),
            thinkModeEnabled = prefs.getBoolean(KEY_THINK_MODE, false),
            researchModeEnabled = prefs.getBoolean(KEY_RESEARCH_MODE, false),
            bubbleAccentPreset = BubbleAccentPreset.fromStorageKey(
                prefs.getString(KEY_BUBBLE_ACCENT_PRESET, BubbleAccentPreset.INDIGO.storageKey)
            ),
            customBubbleAccentHex = prefs.getString(KEY_CUSTOM_BUBBLE_ACCENT_HEX, "#38BDF8")
                ?.takeIf { it.matches(HEX_COLOR_REGEX) } ?: "#38BDF8",
            fontScale = prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.80f, 1.40f),
            autoCompressOnLoad = prefs.getBoolean(KEY_AUTO_COMPRESS_ON_LOAD, true)
        )
    }

    fun update(transform: (EngineConfig) -> EngineConfig) {
        val next = transform(_config.value)
        _config.value = next
        persist(next)
    }

    fun resetToRecommended(profile: HardwareProfile) {
        val rec = profile.recommendedConfig.copy(
            systemPrompt = _config.value.systemPrompt,
            autoScrollEnabled = _config.value.autoScrollEnabled,
            thinkModeEnabled = _config.value.thinkModeEnabled,
            researchModeEnabled = _config.value.researchModeEnabled,
            bubbleAccentPreset = _config.value.bubbleAccentPreset,
            customBubbleAccentHex = _config.value.customBubbleAccentHex,
            fontScale = _config.value.fontScale,
            autoCompressOnLoad = _config.value.autoCompressOnLoad
        )
        _config.value = rec
        persist(rec)
    }

    private fun persist(cfg: EngineConfig) {
        prefs.edit()
            .putBoolean(KEY_INITIALIZED, true)
            .putInt(KEY_CTX, cfg.contextSize)
            .putInt(KEY_BATCH, cfg.batchSize)
            .putInt(KEY_THREADS, cfg.cpuThreads)
            .putInt(KEY_THREADS_BATCH, cfg.cpuThreadsBatch)
            .putInt(KEY_GPU_LAYERS, cfg.gpuLayers)
            .putInt(KEY_KV_TYPE, cfg.kvCacheType.nativeCode)
            .putBoolean(KEY_FLASH_ATTN, cfg.flashAttention)
            .putFloat(KEY_TEMP, cfg.temperature)
            .putFloat(KEY_TOP_P, cfg.topP)
            .putInt(KEY_TOP_K, cfg.topK)
            .putFloat(KEY_REPEAT_PENALTY, cfg.repeatPenalty)
            .putInt(KEY_MAX_TOKENS, cfg.maxTokens)
            .putInt(KEY_RAM_MARGIN, cfg.criticalRamMarginMb)
            .putString(KEY_SYS_PROMPT, cfg.systemPrompt)
            .putBoolean(KEY_AUTO_SCROLL, cfg.autoScrollEnabled)
            .putBoolean(KEY_THINK_MODE, cfg.thinkModeEnabled)
            .putBoolean(KEY_RESEARCH_MODE, cfg.researchModeEnabled)
            .putString(KEY_BUBBLE_ACCENT_PRESET, cfg.bubbleAccentPreset.storageKey)
            .putString(KEY_CUSTOM_BUBBLE_ACCENT_HEX, cfg.customBubbleAccentHex)
            .putFloat(KEY_FONT_SCALE, cfg.fontScale.coerceIn(0.80f, 1.40f))
            .putBoolean(KEY_AUTO_COMPRESS_ON_LOAD, cfg.autoCompressOnLoad)
            .apply()
    }

    private companion object {
        val HEX_COLOR_REGEX = Regex("^#[0-9A-Fa-f]{6}$")
        const val KEY_INITIALIZED = "initialized"
        const val KEY_CTX = "n_ctx"
        const val KEY_BATCH = "n_batch"
        const val KEY_THREADS = "n_threads"
        const val KEY_THREADS_BATCH = "n_threads_batch"
        const val KEY_GPU_LAYERS = "n_gpu_layers"
        const val KEY_KV_TYPE = "kv_cache_type"
        const val KEY_FLASH_ATTN = "flash_attn"
        const val KEY_TEMP = "temperature"
        const val KEY_TOP_P = "top_p"
        const val KEY_TOP_K = "top_k"
        const val KEY_REPEAT_PENALTY = "repeat_penalty"
        const val KEY_MAX_TOKENS = "max_tokens"
        const val KEY_RAM_MARGIN = "critical_ram_margin_mb"
        const val KEY_SYS_PROMPT = "system_prompt"
        const val KEY_AUTO_SCROLL = "auto_scroll_enabled"
        const val KEY_THINK_MODE = "think_mode_enabled"
        const val KEY_RESEARCH_MODE = "research_mode_enabled"
        const val KEY_BUBBLE_ACCENT_PRESET = "bubble_accent_preset"
        const val KEY_CUSTOM_BUBBLE_ACCENT_HEX = "custom_bubble_accent_hex"
        const val KEY_FONT_SCALE = "font_scale"
        const val KEY_AUTO_COMPRESS_ON_LOAD = "auto_compress_on_load"
    }
}
