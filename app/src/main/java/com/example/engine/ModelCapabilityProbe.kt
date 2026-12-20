package com.example.engine

import android.util.Log
import com.example.data.local.ModelEntity
import com.example.data.model.CapabilityCheckResult
import com.example.data.model.CapabilitySupport
import com.example.data.model.ModelCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Automatic backend capability probe that runs every time a local GGUF model is loaded.
 *
 * Tests 5 independent layers honestly without faking multimodal support:
 *   1. Live native tokenizer micro-probe & latency measurement.
 *   2. Deep GGUF binary header / KV metadata / chat template inspection.
 *   3. Companion multimodal projector (`*mmproj*.gguf`) discovery on disk.
 *   4. Native runtime AAR API surface inspection via reflection.
 *   5. Combined end-to-end gating flags (`supportsImage`, `supportsVideo`, `supportsAudio`, `supportsFiles`).
 */
object ModelCapabilityProbe {

    private const val TAG = "ModelCapabilityProbe"

    suspend fun probeLoadedModel(
        model: ModelEntity,
        llamaBridge: LlamaBridge,
        freeRamMb: Long
    ): ModelCapabilities = withContext(Dispatchers.IO) {
        val modelFile = File(model.filePath)
        val scan = if (modelFile.exists() && modelFile.canRead()) {
            GgufParser.scanCapabilities(modelFile)
        } else {
            GgufParser.GgufCapabilityScan(architecture = model.architecture, modelName = model.displayName)
        }

        val runtime = llamaBridge.inspectRuntimeCapabilities()
        val tokenizerLatencyMs = llamaBridge.probeTokenizer("ForgeLLM probe")

        val textSupported = runtime.supportsText && tokenizerLatencyMs != null
        val runtimeHasMultimodal = runtime.supportsVision || runtime.supportsVideo || runtime.supportsAudio

        // End-to-end gating: BOTH model architecture/metadata AND runtime API must support the modality
        val imageSupported = scan.hasVisionMetadata && runtime.supportsVision
        val videoSupported = scan.hasVideoMetadata && runtime.supportsVideo
        val audioSupported = scan.hasAudioMetadata && runtime.supportsAudio
        val filesSupported = scan.hasFileMetadata && runtime.supportsFiles

        val checks = buildList {
            add(
                CapabilityCheckResult(
                    id = "text",
                    label = "Text Chat",
                    status = if (textSupported) CapabilitySupport.SUPPORTED else CapabilitySupport.RUNTIME_MISSING,
                    detail = if (textSupported) {
                        "Tokenizer verified (${tokenizerLatencyMs} ms)"
                    } else {
                        "Native tokenizer probe did not respond"
                    }
                )
            )
            add(
                CapabilityCheckResult(
                    id = "image",
                    label = "Photo / Vision",
                    status = when {
                        imageSupported -> CapabilitySupport.SUPPORTED
                        scan.hasVisionMetadata && !runtime.supportsVision -> CapabilitySupport.RUNTIME_MISSING
                        else -> CapabilitySupport.UNSUPPORTED
                    },
                    detail = when {
                        imageSupported -> "Vision metadata + runtime projector verified"
                        scan.hasVisionMetadata && scan.mmprojFileName != null ->
                            "Model + ${scan.mmprojFileName} found, but runtime AAR is text-only"
                        scan.hasVisionMetadata ->
                            "Model declares vision, but runtime AAR has no mmproj API"
                        else -> "No vision tensors or image template found"
                    }
                )
            )
            add(
                CapabilityCheckResult(
                    id = "video",
                    label = "Video Input",
                    status = when {
                        videoSupported -> CapabilitySupport.SUPPORTED
                        scan.hasVideoMetadata && !runtime.supportsVideo -> CapabilitySupport.RUNTIME_MISSING
                        else -> CapabilitySupport.UNSUPPORTED
                    },
                    detail = when {
                        videoSupported -> "Video encoder & runtime pipeline verified"
                        scan.hasVideoMetadata -> "Model declares video, but runtime AAR has no video API"
                        else -> "No video capability in GGUF metadata"
                    }
                )
            )
            add(
                CapabilityCheckResult(
                    id = "audio",
                    label = "Audio Input",
                    status = when {
                        audioSupported -> CapabilitySupport.SUPPORTED
                        scan.hasAudioMetadata && !runtime.supportsAudio -> CapabilitySupport.RUNTIME_MISSING
                        else -> CapabilitySupport.UNSUPPORTED
                    },
                    detail = when {
                        audioSupported -> "Audio input & runtime pipeline verified"
                        scan.hasAudioMetadata -> "Model declares audio, but runtime AAR has no audio API"
                        else -> "No audio capability in GGUF metadata"
                    }
                )
            )
            add(
                CapabilityCheckResult(
                    id = "files",
                    label = "File / Doc Input",
                    status = when {
                        filesSupported -> CapabilitySupport.SUPPORTED
                        scan.hasFileMetadata && !runtime.supportsFiles -> CapabilitySupport.RUNTIME_MISSING
                        else -> CapabilitySupport.UNSUPPORTED
                    },
                    detail = when {
                        filesSupported -> "Document ingestion template + runtime API verified"
                        scan.hasFileMetadata -> "Model declares file tags, but runtime lacks document API"
                        else -> "No native file-input pipeline in model"
                    }
                )
            )
            add(
                CapabilityCheckResult(
                    id = "thinking",
                    label = "Reasoning <think>",
                    status = if (scan.hasThinkingTemplate) CapabilitySupport.SUPPORTED else CapabilitySupport.UNSUPPORTED,
                    detail = if (scan.hasThinkingTemplate) {
                        "Detected reasoning tags or R1/Qwen3 architecture"
                    } else {
                        "No native <think> tags (prompt-guided mode available)"
                    }
                )
            )
            add(
                CapabilityCheckResult(
                    id = "tools",
                    label = "Tool Calling",
                    status = if (scan.hasToolCallTemplate) CapabilitySupport.SUPPORTED else CapabilitySupport.UNSUPPORTED,
                    detail = if (scan.hasToolCallTemplate) {
                        "Chat template exposes tool call tokens"
                    } else {
                        "No tool call markers in chat template"
                    }
                )
            )
        }

        val result = ModelCapabilities(
            isProbed = true,
            isModelLoaded = true,
            supportsText = textSupported,
            supportsImage = imageSupported,
            supportsVideo = videoSupported,
            supportsAudio = audioSupported,
            supportsFiles = filesSupported,
            supportsThinking = scan.hasThinkingTemplate,
            supportsToolCalling = scan.hasToolCallTemplate,
            modelDeclaresVision = scan.hasVisionMetadata,
            modelDeclaresVideo = scan.hasVideoMetadata,
            modelDeclaresAudio = scan.hasAudioMetadata,
            modelDeclaresFiles = scan.hasFileMetadata,
            mmprojFileFound = scan.mmprojFileName != null,
            mmprojFileName = scan.mmprojFileName,
            runtimeSupportsMultimodal = runtimeHasMultimodal,
            tokenizerLatencyMs = tokenizerLatencyMs,
            probeTimestampMs = System.currentTimeMillis(),
            checks = checks
        )

        Log.i(
            TAG,
            "Probed ${model.displayName} (arch=${scan.architecture}, ramFree=${freeRamMb}MB): " +
                "text=$textSupported, img=$imageSupported, vid=$videoSupported, aud=$audioSupported, " +
                "files=$filesSupported, think=${scan.hasThinkingTemplate}, mmproj=${scan.mmprojFileName}, " +
                "tokLatency=${tokenizerLatencyMs}ms, signals=${scan.detectedSignals}"
        )
        result
    }
}
