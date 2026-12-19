package com.example.engine

import android.util.Log
import com.example.data.model.EngineConfig
import com.example.data.model.KvCacheType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Callback interface invoked from C++ native code for each streamed token.
 * Must be kept in sync with method signature in llama-jni.cpp.
 */
interface LlamaTokenCallback {
    fun onToken(piece: String, isEog: Boolean): Boolean
}

sealed interface StreamEvent {
    data class Token(val text: String, val tokPerSec: Double, val contextUsed: Int, val contextSize: Int) : StreamEvent
    data class Completed(val totalTokens: Int, val tokPerSec: Double, val contextUsed: Int) : StreamEvent
    data class Aborted(val reason: String) : StreamEvent
    data class Error(val message: String) : StreamEvent
}

/**
 * Clean JNI bridge wrapping libforgellm_jni.so (llama.cpp).
 * Gracefully reports availability when compiled without NDK/llama.cpp (e.g., cloud preview builds).
 */
class LlamaBridge {

    val isNativeAvailable: Boolean
    val loadFailureReason: String?

    private val backendInitialized = AtomicBoolean(false)
    private val abortFlag = AtomicBoolean(false)

    init {
        var loaded = false
        var reason: String? = null
        try {
            System.loadLibrary("forgellm_jni")
            loaded = true
            Log.i(TAG, "Successfully loaded libforgellm_jni.so")
        } catch (e: UnsatisfiedLinkError) {
            reason = "Native llama.cpp library is not bundled in this build. " +
                "Run the GitHub Actions workflow (.github/workflows/build-apk.yml) to compile arm64-v8a binaries."
            Log.w(TAG, reason, e)
        } catch (e: SecurityException) {
            reason = "Unable to load native engine library: ${e.message}"
            Log.e(TAG, reason, e)
        }
        isNativeAvailable = loaded
        loadFailureReason = reason
    }

    fun ensureBackendInitialized(): Boolean {
        if (!isNativeAvailable) return false
        if (backendInitialized.compareAndSet(false, true)) {
            return runCatching { nativeInitBackend() }.getOrElse {
                backendInitialized.set(false)
                false
            }
        }
        return true
    }

    suspend fun loadModel(
        modelPath: String,
        config: EngineConfig
    ): Result<String> = withContext(Dispatchers.IO) {
        if (!isNativeAvailable) {
            return@withContext Result.failure(
                IllegalStateException(loadFailureReason ?: "Native llama.cpp backend unavailable.")
            )
        }
        ensureBackendInitialized()
        val ok = nativeLoadModel(
            modelPath = modelPath,
            nCtx = config.contextSize,
            nBatch = config.batchSize,
            nThreads = config.cpuThreads,
            nThreadsBatch = config.cpuThreadsBatch,
            nGpuLayers = config.gpuLayers,
            kvCacheTypeCode = config.kvCacheType.nativeCode,
            flashAttn = config.flashAttention
        )
        if (ok) {
            Result.success(getBackendInfo())
        } else {
            val err = nativeGetLastError().ifBlank { "Unknown native model load error." }
            Result.failure(IllegalStateException(err))
        }
    }

    suspend fun unloadModel() = withContext(Dispatchers.IO) {
        if (!isNativeAvailable) return@withContext
        abortFlag.set(true)
        nativeUnloadModel()
    }

    suspend fun clearKvCache() = withContext(Dispatchers.IO) {
        if (!isNativeAvailable) return@withContext
        nativeClearKvCache()
    }

    fun abortGeneration() {
        abortFlag.set(true)
        if (isNativeAvailable) {
            nativeAbort()
        }
    }

    fun isModelLoaded(): Boolean {
        if (!isNativeAvailable) return false
        return runCatching { nativeIsModelLoaded() }.getOrDefault(false)
    }

    fun getContextUsed(): Int = if (isNativeAvailable) nativeGetContextUsed() else 0
    fun getContextSize(): Int = if (isNativeAvailable) nativeGetContextSize() else 0
    fun getLastSpeed(): Double = if (isNativeAvailable) nativeGetLastSpeed() else 0.0

    fun getBackendInfo(): String {
        return if (isNativeAvailable) {
            runCatching { nativeGetBackendInfo() }.getOrDefault("ARM64 CPU")
        } else {
            "NDK Pending (CI Build)"
        }
    }

    fun generateStream(
        formattedPrompt: String,
        config: EngineConfig,
        isNewConversation: Boolean,
        abortReasonProvider: () -> String?
    ): Flow<StreamEvent> = callbackFlow {
        if (!isNativeAvailable) {
            trySend(StreamEvent.Error(loadFailureReason ?: "Native llama.cpp engine unavailable."))
            close()
            return@callbackFlow
        }

        abortFlag.set(false)
        val startMs = System.currentTimeMillis()
        var localTokenCount = 0

        val callback = object : LlamaTokenCallback {
            override fun onToken(piece: String, isEog: Boolean): Boolean {
                val guardReason = abortReasonProvider()
                if (guardReason != null) {
                    trySend(StreamEvent.Aborted(guardReason))
                    return false
                }
                if (abortFlag.get()) {
                    return false
                }
                if (isEog) {
                    return false
                }
                localTokenCount++
                val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
                val speed = nativeGetLastSpeed().takeIf { it > 0.0 } ?: (localTokenCount / elapsedSec)
                trySend(
                    StreamEvent.Token(
                        text = piece,
                        tokPerSec = speed,
                        contextUsed = nativeGetContextUsed(),
                        contextSize = nativeGetContextSize()
                    )
                )
                return true
            }
        }

        val resultCode = try {
            nativeGenerate(
                prompt = formattedPrompt,
                maxTokens = config.maxTokens,
                temperature = config.temperature,
                topP = config.topP,
                topK = config.topK,
                repeatPenalty = config.repeatPenalty,
                isNewConversation = isNewConversation,
                callback = callback
            )
        } catch (ce: CancellationException) {
            nativeAbort()
            throw ce
        } catch (t: Throwable) {
            trySend(StreamEvent.Error(t.message ?: "Native generation error."))
            close()
            return@callbackFlow
        }

        val elapsedSec = ((System.currentTimeMillis() - startMs).coerceAtLeast(1L)) / 1000.0
        val finalSpeed = nativeGetLastSpeed().takeIf { it > 0.0 } ?: (localTokenCount / elapsedSec)

        when {
            resultCode < 0 -> {
                val err = nativeGetLastError().ifBlank { "Generation failed (code $resultCode)." }
                trySend(StreamEvent.Error(err))
            }
            abortFlag.get() -> {
                val reason = abortReasonProvider() ?: "Generation stopped by user."
                trySend(StreamEvent.Aborted(reason))
            }
            else -> {
                trySend(
                    StreamEvent.Completed(
                        totalTokens = resultCode,
                        tokPerSec = finalSpeed,
                        contextUsed = nativeGetContextUsed()
                    )
                )
            }
        }
        close()

        awaitClose {
            abortGeneration()
        }
    }.flowOn(Dispatchers.IO)

    fun shutdown() {
        if (!isNativeAvailable) return
        runCatching { nativeShutdown() }
        backendInitialized.set(false)
    }

    // Native JNI bindings (see app/src/main/cpp/llama-jni.cpp)
    private external fun nativeInitBackend(): Boolean
    private external fun nativeLoadModel(
        modelPath: String,
        nCtx: Int,
        nBatch: Int,
        nThreads: Int,
        nThreadsBatch: Int,
        nGpuLayers: Int,
        kvCacheTypeCode: Int,
        flashAttn: Boolean
    ): Boolean

    private external fun nativeUnloadModel()
    private external fun nativeClearKvCache()
    private external fun nativeAbort()
    private external fun nativeGenerate(
        prompt: String,
        maxTokens: Int,
        temperature: Float,
        topP: Float,
        topK: Int,
        repeatPenalty: Float,
        isNewConversation: Boolean,
        callback: LlamaTokenCallback
    ): Int

    private external fun nativeGetContextUsed(): Int
    private external fun nativeGetContextSize(): Int
    private external fun nativeGetLastSpeed(): Double
    private external fun nativeGetLastError(): String
    private external fun nativeGetBackendInfo(): String
    private external fun nativeIsModelLoaded(): Boolean
    private external fun nativeShutdown()

    companion object {
        private const val TAG = "LlamaBridge"

        fun kvCode(type: KvCacheType): Int = type.nativeCode
    }
}
