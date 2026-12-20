package com.example.data.model

enum class CapabilitySupport {
    SUPPORTED,
    UNSUPPORTED,
    RUNTIME_MISSING
}

data class CapabilityCheckResult(
    val id: String,
    val label: String,
    val status: CapabilitySupport,
    val detail: String
)

data class RuntimeCapabilities(
    val supportsText: Boolean = false,
    val supportsEmbedding: Boolean = false,
    val supportsVision: Boolean = false,
    val supportsVideo: Boolean = false,
    val supportsAudio: Boolean = false,
    val supportsFiles: Boolean = false,
    val inspectedMethods: List<String> = emptyList()
)

data class ModelCapabilities(
    val isProbed: Boolean = false,
    val isModelLoaded: Boolean = false,
    val supportsText: Boolean = false,
    val supportsImage: Boolean = false,
    val supportsVideo: Boolean = false,
    val supportsAudio: Boolean = false,
    val supportsFiles: Boolean = false,
    val supportsThinking: Boolean = false,
    val supportsToolCalling: Boolean = false,
    val modelDeclaresVision: Boolean = false,
    val modelDeclaresVideo: Boolean = false,
    val modelDeclaresAudio: Boolean = false,
    val modelDeclaresFiles: Boolean = false,
    val mmprojFileFound: Boolean = false,
    val mmprojFileName: String? = null,
    val runtimeSupportsMultimodal: Boolean = false,
    val tokenizerLatencyMs: Long? = null,
    val probeTimestampMs: Long = 0L,
    val checks: List<CapabilityCheckResult> = emptyList()
) {
    /**
     * Strictly gates the chat composer upload/attach button:
     * remains disabled unless a model is loaded, backend probing finished,
     * AND at least one media/file modality is genuinely supported end-to-end.
     */
    val canAttachAnyMedia: Boolean
        get() = isModelLoaded && isProbed && (
            supportsImage || supportsVideo || supportsAudio || supportsFiles
        )

    val disabledAttachmentReason: String
        get() = when {
            !isModelLoaded -> "No model loaded"
            !isProbed -> "Testing model capabilities…"
            modelDeclaresVision && !runtimeSupportsMultimodal ->
                "Model supports vision, but active llama.cpp runtime lacks multimodal projector support"
            modelDeclaresAudio && !runtimeSupportsMultimodal ->
                "Model supports audio, but active llama.cpp runtime lacks audio projector support"
            modelDeclaresVideo && !runtimeSupportsMultimodal ->
                "Model supports video, but active llama.cpp runtime lacks video input support"
            else -> "Loaded model is text-only (photo, video & file input not supported)"
        }

    val supportedCount: Int
        get() = checks.count { it.status == CapabilitySupport.SUPPORTED }
}
