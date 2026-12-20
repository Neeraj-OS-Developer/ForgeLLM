package com.example.engine

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import com.example.data.model.EngineConfig
import com.example.data.model.KvCacheType
import com.example.data.model.RuntimeCapabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.nehuatl.llamacpp.LlamaAndroid
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

sealed interface StreamEvent {
    data class Token(
        val text: String,
        val tokPerSec: Double,
        val generatedTokens: Int,
        val contextUsed: Int,
        val contextSize: Int
    ) : StreamEvent
    data class Completed(val totalTokens: Int, val tokPerSec: Double, val contextUsed: Int) : StreamEvent
    data class Aborted(val reason: String) : StreamEvent
    data class Error(val message: String) : StreamEvent
}

data class ModelLoadResult(
    val backendLabel: String,
    val appliedContextSize: Int,
    val appliedBatchSize: Int,
    val appliedKvCacheType: KvCacheType,
    val usedCompressionFallback: Boolean,
    val compressionNote: String? = null
)

/**
 * Engine bridge backed by the precompiled Maven Central AAR:
 *   io.github.ljcamargo:llamacpp-kotlin:0.4.0 (org.nehuatl.llamacpp)
 *
 * Ships prebuilt native binaries for both arm64-v8a (dotprod/i8mm/v8.2/v8)
 * and x86_64 (Android emulator) — no local NDK/CMake build required.
 */
class LlamaBridge(context: Context) {

    private val appContext = context.applicationContext
    private val engineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private val abortFlag = AtomicBoolean(false)
    private val activeContextId = AtomicInteger(NO_CONTEXT)
    private val contextSizeRef = AtomicInteger(2048)
    private val contextUsedRef = AtomicInteger(0)
    private val lastSpeedBits = AtomicReference(0.0)
    private val lastErrorRef = AtomicReference("")
    private val backendInfoRef = AtomicReference("Initializing...")

    @Volatile
    private var modelPfd: ParcelFileDescriptor? = null

    @Volatile
    private var activeTokenListener: ((String) -> Unit)? = null

    private var llamaAndroid: LlamaAndroid? = null

    val isNativeAvailable: Boolean
    val loadFailureReason: String?

    init {
        var loaded = false
        var reason: String? = null
        try {
            // Trigger static initializer of LlamaContext to verify the prebuilt .so loads
            // for this device/emulator ABI (arm64-v8a or x86_64).
            Class.forName("org.nehuatl.llamacpp.LlamaContext")
            llamaAndroid = LlamaAndroid(appContext.contentResolver)
            loaded = true
            val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
            val backendLabel = when {
                abi.contains("arm64") -> "ARM64 CPU (Precompiled)"
                abi.contains("x86_64") -> "x86_64 CPU (Emulator)"
                else -> "CPU (Precompiled)"
            }
            backendInfoRef.set(backendLabel)
            Log.i(TAG, "Loaded precompiled llamacpp-kotlin engine for ABI=$abi")
        } catch (e: UnsatisfiedLinkError) {
            val abi = Build.SUPPORTED_ABIS.joinToString()
            reason = "Precompiled llama.cpp binary could not load for ABI [$abi]: ${e.message}"
            backendInfoRef.set("Unavailable ($abi)")
            Log.e(TAG, reason, e)
        } catch (e: Throwable) {
            reason = "Unable to initialize precompiled llama.cpp engine: ${e.message}"
            backendInfoRef.set("Engine Error")
            Log.e(TAG, reason, e)
        }
        isNativeAvailable = loaded
        loadFailureReason = reason
    }

    fun ensureBackendInitialized(): Boolean = isNativeAvailable && llamaAndroid != null

    private data class LoadAttemptProfile(
        val label: String,
        val nCtx: Int,
        val nBatch: Int,
        val nThreads: Int,
        val isFallback: Boolean
    )

    suspend fun loadModel(
        modelPath: String,
        config: EngineConfig,
        freeRamMb: Long = Long.MAX_VALUE
    ): Result<ModelLoadResult> = withContext(Dispatchers.IO) {
        val engine = llamaAndroid
        if (!isNativeAvailable || engine == null) {
            return@withContext Result.failure(
                IllegalStateException(loadFailureReason ?: "Precompiled llama.cpp engine unavailable.")
            )
        }

        val modelFile = File(modelPath)
        if (!modelFile.exists() || !modelFile.canRead()) {
            return@withContext Result.failure(
                IllegalArgumentException("Model file not found or unreadable: $modelPath")
            )
        }

        mutex.withLock {
            releaseLocked(engine)
            lastErrorRef.set("")

            // Build adaptive compression attempt plan so even large or unusual GGUF models load cleanly
            val modelSizeMb = modelFile.length() / (1024L * 1024L)
            val baseCtx = config.contextSize.coerceIn(512, 8192)
            val baseBatch = config.batchSize.coerceIn(64, baseCtx)
            val baseThreads = config.cpuThreads.coerceAtLeast(1)

            val tightRam = config.autoCompressOnLoad &&
                freeRamMb != Long.MAX_VALUE &&
                freeRamMb < modelSizeMb + 1200L

            val optimizedCtx = when {
                !config.autoCompressOnLoad -> baseCtx
                tightRam && config.kvCacheType == KvCacheType.Q4_0 -> baseCtx.coerceAtMost(2048)
                tightRam && config.kvCacheType == KvCacheType.Q8_0 -> baseCtx.coerceAtMost(1536)
                tightRam -> baseCtx.coerceAtMost(1024)
                else -> baseCtx
            }
            val optimizedBatch = when {
                tightRam -> baseBatch.coerceAtMost(128).coerceAtMost(optimizedCtx)
                config.autoCompressOnLoad && config.kvCacheType == KvCacheType.Q4_0 ->
                    baseBatch.coerceAtMost(256).coerceAtMost(optimizedCtx)
                else -> baseBatch.coerceAtMost(optimizedCtx)
            }

            val attempts = buildList {
                add(
                    LoadAttemptProfile(
                        label = if (tightRam) "RAM-compressed" else "Preferred",
                        nCtx = optimizedCtx,
                        nBatch = optimizedBatch,
                        nThreads = baseThreads,
                        isFallback = tightRam
                    )
                )
                if (config.autoCompressOnLoad) {
                    val midCtx = optimizedCtx.coerceAtMost(1024)
                    val midBatch = optimizedBatch.coerceAtMost(128).coerceAtMost(midCtx)
                    if (midCtx < optimizedCtx || midBatch < optimizedBatch) {
                        add(
                            LoadAttemptProfile(
                                label = "Compressed retry",
                                nCtx = midCtx,
                                nBatch = midBatch,
                                nThreads = baseThreads.coerceAtMost(4),
                                isFallback = true
                            )
                        )
                    }
                    if (midCtx > 512 || midBatch > 64) {
                        add(
                            LoadAttemptProfile(
                                label = "Ultra-safe universal",
                                nCtx = 512,
                                nBatch = 64,
                                nThreads = baseThreads.coerceAtMost(3),
                                isFallback = true
                            )
                        )
                    }
                }
            }

            val kvTypeName = when (config.kvCacheType) {
                KvCacheType.F16 -> "f16"
                KvCacheType.Q8_0 -> "q8_0"
                KvCacheType.Q4_0 -> "q4_0"
            }

            var lastFailure: Throwable? = null
            var loadedCtxId: Int? = null
            var loadedPfd: ParcelFileDescriptor? = null
            var winningAttempt: LoadAttemptProfile? = null

            for (attempt in attempts) {
                if (attempt.isFallback) {
                    System.gc()
                }
                val pfd = try {
                    ParcelFileDescriptor.open(modelFile, ParcelFileDescriptor.MODE_READ_ONLY)
                } catch (e: Throwable) {
                    lastFailure = e
                    continue
                }

                // Exact llama.cpp keys + KV cache quantization keys (safe if runtime ignores extra keys)
                val params = mapOf<String, Any>(
                    "model" to Uri.fromFile(modelFile).toString(),
                    "model_fd" to pfd.fd,
                    "embedding" to false,
                    "n_ctx" to attempt.nCtx,
                    "n_batch" to attempt.nBatch,
                    "n_threads" to attempt.nThreads,
                    "n_gpu_layers" to 0,
                    "use_mlock" to false,
                    "use_mmap" to true,
                    "vocab_only" to false,
                    "cache_type_k" to kvTypeName,
                    "cache_type_v" to kvTypeName,
                    "flash_attn" to config.flashAttention
                )

                val result = try {
                    engine.startEngine(params) { piece ->
                        activeTokenListener?.invoke(piece)
                    }
                } catch (e: Throwable) {
                    runCatching { pfd.close() }
                    lastFailure = e
                    Log.w(TAG, "Load attempt '${attempt.label}' failed (ctx=${attempt.nCtx}, batch=${attempt.nBatch}): ${e.message}")
                    continue
                }

                val ctxId = (result?.get("contextId") as? Number)?.toInt()
                if (ctxId == null) {
                    runCatching { pfd.close() }
                    lastFailure = IllegalStateException("Engine returned null contextId")
                    Log.w(TAG, "Load attempt '${attempt.label}' returned null contextId")
                    continue
                }

                loadedCtxId = ctxId
                loadedPfd = pfd
                winningAttempt = attempt
                break
            }

            if (loadedCtxId == null || loadedPfd == null || winningAttempt == null) {
                val msg = "Failed to load model after ${attempts.size} attempt(s): ${lastFailure?.message ?: "Check GGUF compatibility and free RAM."}"
                lastErrorRef.set(msg)
                Log.e(TAG, msg, lastFailure)
                return@withLock Result.failure(IllegalStateException(msg, lastFailure))
            }

            modelPfd = loadedPfd
            activeContextId.set(loadedCtxId)
            contextSizeRef.set(winningAttempt.nCtx)
            contextUsedRef.set(0)
            lastSpeedBits.set(0.0)

            val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()
            val archPrefix = if (abi.contains("x86_64")) "x86_64 CPU" else "ARM64 CPU"
            val label = "$archPrefix · mmap · ${config.kvCacheType.label} KV"
            val note = if (winningAttempt.isFallback) {
                "${winningAttempt.label}: ctx=${winningAttempt.nCtx}, batch=${winningAttempt.nBatch}, threads=${winningAttempt.nThreads}"
            } else {
                null
            }
            backendInfoRef.set(label)
            Log.i(
                TAG,
                "Loaded model via ${winningAttempt.label} (ctxId=$loadedCtxId, n_ctx=${winningAttempt.nCtx}, n_batch=${winningAttempt.nBatch}, threads=${winningAttempt.nThreads}, kv=$kvTypeName)"
            )
            Result.success(
                ModelLoadResult(
                    backendLabel = label,
                    appliedContextSize = winningAttempt.nCtx,
                    appliedBatchSize = winningAttempt.nBatch,
                    appliedKvCacheType = config.kvCacheType,
                    usedCompressionFallback = winningAttempt.isFallback,
                    compressionNote = note
                )
            )
        }
    }

    suspend fun unloadModel() = withContext(Dispatchers.IO) {
        val engine = llamaAndroid ?: return@withContext
        abortFlag.set(true)
        mutex.withLock {
            releaseLocked(engine)
        }
    }

    suspend fun clearKvCache() = withContext(Dispatchers.IO) {
        contextUsedRef.set(0)
    }

    fun abortGeneration() {
        abortFlag.set(true)
        val ctxId = activeContextId.get()
        val engine = llamaAndroid
        if (ctxId != NO_CONTEXT && engine != null) {
            engineScope.launch {
                runCatching { engine.stopCompletion(ctxId) }
            }
        }
    }

    fun isModelLoaded(): Boolean = activeContextId.get() != NO_CONTEXT

    fun getContextUsed(): Int = contextUsedRef.get()
    fun getContextSize(): Int = contextSizeRef.get()
    fun getLastSpeed(): Double = lastSpeedBits.get()
    fun getBackendInfo(): String = backendInfoRef.get()

    /**
     * Runs a real lightweight native tokenizer test against the currently loaded context.
     * Returns elapsed latency in milliseconds on success, or null if tokenization fails.
     */
    suspend fun probeTokenizer(sample: String = "ForgeLLM capability probe"): Long? =
        withContext(Dispatchers.IO) {
            val engine = llamaAndroid ?: return@withContext null
            val ctxId = activeContextId.get()
            if (!isNativeAvailable || ctxId == NO_CONTEXT) return@withContext null
            val startMs = System.currentTimeMillis()
            val ok = runCatching {
                val res = engine.tokenize(ctxId, sample).firstOrNull()
                val tokens = res?.get("tokens") as? List<*>
                tokens != null && tokens.isNotEmpty()
            }.getOrDefault(false)
            if (ok) (System.currentTimeMillis() - startMs).coerceAtLeast(1L) else null
        }

    /**
     * Inspects the loaded precompiled llama.cpp AAR API surface via reflection to verify
     * whether multimodal projector / image / video / audio / file APIs actually exist.
     */
    fun inspectRuntimeCapabilities(): RuntimeCapabilities {
        if (!isNativeAvailable) {
            return RuntimeCapabilities()
        }
        val methodNames = buildSet {
            runCatching {
                Class.forName("org.nehuatl.llamacpp.LlamaAndroid").methods.forEach { add(it.name) }
            }
            runCatching {
                Class.forName("org.nehuatl.llamacpp.LlamaContext").methods.forEach { add(it.name) }
            }
        }
        val lower = methodNames.map { it.lowercase() }
        val hasText = lower.any { it.contains("completion") || it.contains("launchcompletion") }
        val hasEmbed = lower.any { it.contains("embedding") }
        val hasVision = lower.any {
            it.contains("mmproj") || it.contains("multimodal") ||
                it.contains("vision") || it.contains("image") || it.contains("mtmd")
        }
        val hasVideo = lower.any { it.contains("video") }
        val hasAudio = lower.any { it.contains("audio") || it.contains("whisper") }
        val hasFiles = lower.any { it.contains("document") || it.contains("fileinput") }

        return RuntimeCapabilities(
            supportsText = hasText,
            supportsEmbedding = hasEmbed,
            supportsVision = hasVision,
            supportsVideo = hasVideo,
            supportsAudio = hasAudio,
            supportsFiles = hasFiles,
            inspectedMethods = methodNames.sorted()
        )
    }

    fun generateStream(
        formattedPrompt: String,
        config: EngineConfig,
        isNewConversation: Boolean,
        abortReasonProvider: () -> String?
    ): Flow<StreamEvent> = callbackFlow {
        val engine = llamaAndroid
        val ctxId = activeContextId.get()
        if (!isNativeAvailable || engine == null) {
            trySend(StreamEvent.Error(loadFailureReason ?: "Precompiled llama.cpp engine unavailable."))
            close()
            return@callbackFlow
        }
        if (ctxId == NO_CONTEXT) {
            trySend(StreamEvent.Error("No model loaded."))
            close()
            return@callbackFlow
        }

        if (isNewConversation) {
            contextUsedRef.set(0)
        }

        abortFlag.set(false)
        val startMs = System.currentTimeMillis()
        val tokenCount = AtomicInteger(0)
        val abortReasonSent = AtomicReference<String?>(null)

        val approxPromptTokens = runCatching {
            val tokenized = engine.tokenize(ctxId, formattedPrompt).firstOrNull()
            val list = tokenized?.get("tokens") as? List<*>
            list?.size ?: (formattedPrompt.length / 4).coerceAtLeast(1)
        }.getOrElse { (formattedPrompt.length / 4).coerceAtLeast(1) }

        val ctxLimit = contextSizeRef.get().coerceAtLeast(512)
        contextUsedRef.set(approxPromptTokens.coerceAtMost(ctxLimit))

        activeTokenListener = { piece ->
            if (!abortFlag.get()) {
                val guardReason = abortReasonProvider()
                if (guardReason != null) {
                    abortReasonSent.compareAndSet(null, guardReason)
                    abortFlag.set(true)
                    engineScope.launch {
                        runCatching { engine.stopCompletion(ctxId) }
                    }
                    trySend(StreamEvent.Aborted(guardReason))
                } else if (piece.isNotEmpty()) {
                    val count = tokenCount.incrementAndGet()
                    val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
                    val speed = count / elapsedSec
                    lastSpeedBits.set(speed)
                    val used = (approxPromptTokens + count).coerceAtMost(ctxLimit)
                    contextUsedRef.set(used)
                    trySend(
                        StreamEvent.Token(
                            text = piece,
                            tokPerSec = speed,
                            generatedTokens = count,
                            contextUsed = used,
                            contextSize = ctxLimit
                        )
                    )
                }
            }
        }

        // Match exact parameter keys & types expected by LlamaContext.completion(Map)
        val completionParams = mapOf<String, Any>(
            "prompt" to formattedPrompt,
            "n_predict" to config.maxTokens.coerceIn(16, 4096),
            "temperature" to config.temperature.toDouble(),
            "top_p" to config.topP.toDouble(),
            "top_k" to config.topK.coerceAtLeast(0),
            "penalty_last_n" to 64,
            "penalty_repeat" to config.repeatPenalty.toDouble(),
            "n_threads" to config.cpuThreads.coerceAtLeast(1),
            "ignore_eos" to false,
            "emit_partial_completion" to true,
            "stop" to DEFAULT_STOP_SEQUENCES
        )

        val completionResult = try {
            engine.launchCompletion(ctxId, completionParams)
        } catch (ce: CancellationException) {
            abortGeneration()
            activeTokenListener = null
            throw ce
        } catch (t: Throwable) {
            activeTokenListener = null
            val msg = t.message ?: "Inference error."
            lastErrorRef.set(msg)
            trySend(StreamEvent.Error(msg))
            close()
            return@callbackFlow
        } finally {
            activeTokenListener = null
        }

        val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
        val count = tokenCount.get()
        val finalSpeed = if (count > 0) count / elapsedSec else lastSpeedBits.get()
        lastSpeedBits.set(finalSpeed)

        when {
            abortReasonSent.get() != null -> Unit // Already emitted Aborted in callback
            abortFlag.get() -> {
                val reason = abortReasonProvider() ?: "Generation stopped by user."
                trySend(StreamEvent.Aborted(reason))
            }
            completionResult == null -> {
                val err = "Inference failed inside llama.cpp runtime. Verify model format and free RAM."
                lastErrorRef.set(err)
                trySend(StreamEvent.Error(err))
            }
            completionResult.containsKey("error") -> {
                val err = completionResult["error"]?.toString().orEmpty().ifBlank { "Generation failed." }
                lastErrorRef.set(err)
                trySend(StreamEvent.Error(err))
            }
            else -> {
                val finalText = (completionResult["text"] as? String).orEmpty()
                if (count == 0 && finalText.isNotEmpty()) {
                    val estTokens = (finalText.length / 4).coerceAtLeast(1)
                    val used = (approxPromptTokens + estTokens).coerceAtMost(ctxLimit)
                    contextUsedRef.set(used)
                    trySend(
                        StreamEvent.Token(
                            text = finalText,
                            tokPerSec = estTokens / elapsedSec,
                            generatedTokens = estTokens,
                            contextUsed = used,
                            contextSize = ctxLimit
                        )
                    )
                    trySend(StreamEvent.Completed(estTokens, estTokens / elapsedSec, used))
                } else {
                    trySend(StreamEvent.Completed(count, finalSpeed, contextUsedRef.get()))
                }
            }
        }
        close()

        awaitClose {
            activeTokenListener = null
            abortGeneration()
        }
    }.flowOn(Dispatchers.IO)

    fun shutdown() {
        abortFlag.set(true)
        activeTokenListener = null
        val engine = llamaAndroid ?: return
        engineScope.launch {
            mutex.withLock {
                releaseLocked(engine)
            }
        }
    }

    private fun releaseLocked(engine: LlamaAndroid) {
        val ctxId = activeContextId.getAndSet(NO_CONTEXT)
        if (ctxId != NO_CONTEXT) {
            runCatching { engine.releaseContext(ctxId) }
                .onFailure { Log.w(TAG, "Error releasing context $ctxId", it) }
        }
        modelPfd?.let { pfd ->
            runCatching { pfd.close() }
        }
        modelPfd = null
        contextUsedRef.set(0)
        lastSpeedBits.set(0.0)
        Log.i(TAG, "Released llama.cpp context and model FD cleanly.")
    }

    companion object {
        private const val TAG = "LlamaBridge"
        private const val NO_CONTEXT = -1
        private val DEFAULT_STOP_SEQUENCES = listOf("<|im_end|>", "<|eot_id|>", "</s>")

        fun kvCode(type: KvCacheType): Int = type.nativeCode
    }
}
