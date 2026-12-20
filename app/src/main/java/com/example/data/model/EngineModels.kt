package com.example.data.model

enum class KvCacheType(
    val label: String,
    val shortLabel: String,
    val description: String,
    val bytesPerElement: Double,
    val nativeCode: Int,
    val savingsPercentVsF16: Int
) {
    F16(
        label = "F16",
        shortLabel = "16-bit",
        description = "Full half-precision · Highest fidelity",
        bytesPerElement = 2.0,
        nativeCode = 0,
        savingsPercentVsF16 = 0
    ),
    Q8_0(
        label = "Q8_0",
        shortLabel = "8-bit",
        description = "~47% less KV RAM · Minimal quality loss",
        bytesPerElement = 1.0625,
        nativeCode = 1,
        savingsPercentVsF16 = 47
    ),
    Q4_0(
        label = "Q4_0",
        shortLabel = "4-bit",
        description = "~72% less KV RAM · Best for 4K–8K context",
        bytesPerElement = 0.5625,
        nativeCode = 2,
        savingsPercentVsF16 = 72
    );

    companion object {
        fun fromCode(code: Int): KvCacheType = entries.firstOrNull { it.nativeCode == code } ?: Q8_0
    }
}

enum class BubbleAccentPreset(
    val label: String,
    val accentHex: String,
    val storageKey: String
) {
    INDIGO("Indigo", "#6C8CFF", "indigo"),
    MINT("Mint", "#39E5B6", "mint"),
    CYAN("Cyan", "#38BDF8", "cyan"),
    VIOLET("Violet", "#A78BFA", "violet"),
    AMBER("Amber", "#FBBF24", "amber"),
    ROSE("Rose", "#FB7185", "rose"),
    CUSTOM("Custom", "#6C8CFF", "custom");

    companion object {
        fun fromStorageKey(key: String?): BubbleAccentPreset =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) } ?: INDIGO
    }
}

data class EngineConfig(
    val contextSize: Int = 2048,
    val batchSize: Int = 256,
    val cpuThreads: Int = 4,
    val cpuThreadsBatch: Int = 6,
    val gpuLayers: Int = 0,
    val kvCacheType: KvCacheType = KvCacheType.Q8_0,
    val flashAttention: Boolean = true,
    val temperature: Float = 0.7f,
    val topP: Float = 0.9f,
    val topK: Int = 40,
    val repeatPenalty: Float = 1.1f,
    val maxTokens: Int = 1024,
    val criticalRamMarginMb: Int = 512,
    val systemPrompt: String = SystemPromptPresets.DEFAULT.prompt,
    val autoScrollEnabled: Boolean = false,
    val thinkModeEnabled: Boolean = false,
    val researchModeEnabled: Boolean = false,
    val bubbleAccentPreset: BubbleAccentPreset = BubbleAccentPreset.INDIGO,
    val customBubbleAccentHex: String = "#38BDF8",
    val fontScale: Float = 1.0f,
    val autoCompressOnLoad: Boolean = true
)

enum class SystemPromptPresets(val title: String, val badge: String, val prompt: String) {
    DEFAULT(
        title = "General Assistant",
        badge = "Default",
        prompt = "You are a helpful, concise, and accurate on-device AI assistant. Format code in fenced Markdown blocks with language tags."
    ),
    CODER(
        title = "Systems Engineer",
        badge = "Code",
        prompt = "You are a senior software engineer. Provide crisp, production-grade code with brief explanations, edge cases, and time/space complexity notes."
    ),
    CONCISE(
        title = "Fast & Brief",
        badge = "Brief",
        prompt = "Answer directly in 2-4 crisp bullet points or one short paragraph. Skip fluff and disclaimers."
    ),
    TUTOR(
        title = "Concept Tutor",
        badge = "Tutor",
        prompt = "Explain concepts step by step using concrete mental models and minimal jargon. End with a single practical takeaway."
    )
}

enum class RamPressure { NORMAL, ELEVATED, CRITICAL }

data class RamTelemetry(
    val usedMb: Long = 0,
    val freeMb: Long = 0,
    val totalMb: Long = 0,
    val criticalThresholdMb: Long = 512,
    val isLowMemoryFlag: Boolean = false,
    val pressure: RamPressure = RamPressure.NORMAL
) {
    val usedFraction: Float
        get() = if (totalMb > 0) (usedMb.toFloat() / totalMb.toFloat()).coerceIn(0f, 1f) else 0f
}

data class HardwareProfile(
    val totalRamMb: Long,
    val availableRamMb: Long,
    val totalCpuCores: Int,
    val performanceCores: Int,
    val efficiencyCores: Int,
    val maxCpuFreqMhz: Int,
    val socName: String,
    val primaryAbi: String,
    val vulkanSupported: Boolean,
    val recommendedConfig: EngineConfig,
    val profileTier: String
)

data class GgufMetadata(
    val modelName: String,
    val architecture: String,
    val quantization: String,
    val ggufVersion: Int,
    val tensorCount: Long,
    val contextLength: Int,
    val blockCount: Int,
    val embeddingLength: Int,
    val headCount: Int,
    val headCountKv: Int,
    val fileSizeBytes: Long
) {
    fun estimateKvCacheMb(nCtx: Int, kvCacheType: KvCacheType): Double {
        val effLayers = if (blockCount > 0) blockCount else 32
        val effEmb = if (embeddingLength > 0) embeddingLength else 2048
        val effHeads = if (headCount > 0) headCount else 16
        val effKvHeads = if (headCountKv > 0) headCountKv else effHeads
        val kvDim = effEmb.toDouble() * (effKvHeads.toDouble() / effHeads.toDouble())
        val kvBytes = 2.0 * effLayers * kvDim * nCtx * kvCacheType.bytesPerElement
        return kvBytes / (1024.0 * 1024.0)
    }

    fun estimateRamMb(nCtx: Int, kvCacheType: KvCacheType): Long {
        val modelMb = fileSizeBytes / (1024.0 * 1024.0)
        val kvMb = estimateKvCacheMb(nCtx, kvCacheType)
        val computeOverheadMb = 220.0 + (modelMb * 0.08)
        return (modelMb * 0.78 + kvMb + computeOverheadMb).toLong().coerceAtLeast(180L)
    }
}

sealed interface ImportProgress {
    data object Idle : ImportProgress
    data class Copying(
        val fileName: String,
        val bytesCopied: Long,
        val totalBytes: Long,
        val percent: Int
    ) : ImportProgress
    data class Parsing(val fileName: String) : ImportProgress
    data class Done(val modelName: String) : ImportProgress
    data class Failed(val error: String) : ImportProgress
}

data class StorageSummary(
    val modelsUsedBytes: Long = 0,
    val deviceFreeBytes: Long = 0,
    val deviceTotalBytes: Long = 0
)

enum class AppScreen(val label: String) {
    CHAT("Console"),
    MODELS("Models"),
    SETTINGS("Engine")
}
