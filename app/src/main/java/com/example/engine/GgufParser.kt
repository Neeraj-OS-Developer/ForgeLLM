package com.example.engine

import com.example.data.model.GgufMetadata
import java.io.BufferedInputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Pure-Kotlin binary GGUF header parser (v1, v2, v3).
 * Safely reads metadata KV pairs from the file header without loading tensor weights into RAM.
 */
object GgufParser {

    data class GgufCapabilityScan(
        val architecture: String = "unknown",
        val modelName: String = "",
        val hasVisionMetadata: Boolean = false,
        val hasVideoMetadata: Boolean = false,
        val hasAudioMetadata: Boolean = false,
        val hasFileMetadata: Boolean = false,
        val hasThinkingTemplate: Boolean = false,
        val hasToolCallTemplate: Boolean = false,
        val mmprojFileName: String? = null,
        val detectedSignals: List<String> = emptyList()
    )

    private const val GGUF_MAGIC = 0x46554747 // "GGUF" little-endian
    private const val MAX_METADATA_KV_SCAN = 256
    private const val MAX_CAPABILITY_KV_SCAN = 512
    private const val MAX_STRING_BYTES = 16_384
    private const val MAX_ARRAY_ELEMENTS_TO_SKIP = 512_000L

    private const val TYPE_UINT8 = 0
    private const val TYPE_INT8 = 1
    private const val TYPE_UINT16 = 2
    private const val TYPE_INT16 = 3
    private const val TYPE_UINT32 = 4
    private const val TYPE_INT32 = 5
    private const val TYPE_FLOAT32 = 6
    private const val TYPE_BOOL = 7
    private const val TYPE_STRING = 8
    private const val TYPE_ARRAY = 9
    private const val TYPE_UINT64 = 10
    private const val TYPE_INT64 = 11
    private const val TYPE_FLOAT64 = 12

    fun parse(file: File): GgufMetadata {
        val fallbackName = file.nameWithoutExtension.replace('_', ' ').trim()
        val fallbackQuant = inferQuantFromFileName(file.name)
        val fileSize = file.length()

        return runCatching {
            BufferedInputStream(FileInputStream(file), 64 * 1024).use { stream ->
                val magic = readIntLE(stream)
                if (magic != GGUF_MAGIC) {
                    return fallbackMetadata(fallbackName, fallbackQuant, fileSize)
                }

                val version = readIntLE(stream)
                val tensorCount = if (version >= 2) readLongLE(stream) else readIntLE(stream).toLong()
                val kvCount = if (version >= 2) readLongLE(stream) else readIntLE(stream).toLong()

                val kvMap = HashMap<String, Any>()
                val limit = kvCount.coerceIn(0L, MAX_METADATA_KV_SCAN.toLong()).toInt()

                for (i in 0 until limit) {
                    val key = readGgufString(stream, version) ?: break
                    val type = readIntLE(stream)

                    val keepValue = key == "general.name" ||
                        key == "general.architecture" ||
                        key == "general.file_type" ||
                        key.endsWith(".context_length") ||
                        key.endsWith(".block_count") ||
                        key.endsWith(".embedding_length") ||
                        key.endsWith(".attention.head_count") ||
                        key.endsWith(".attention.head_count_kv")

                    val value = readGgufValue(stream, type, version, store = keepValue)
                    if (keepValue && value != null) {
                        kvMap[key] = value
                    }
                    // Stop once we hit large tokenizer arrays if we already collected key architecture metadata
                    if (key.startsWith("tokenizer.ggml.tokens") && kvMap.containsKey("general.architecture")) {
                        break
                    }
                }

                val arch = (kvMap["general.architecture"] as? String).orEmpty().ifBlank { "llama" }
                val name = (kvMap["general.name"] as? String).orEmpty().ifBlank { fallbackName }
                val fileTypeCode = (kvMap["general.file_type"] as? Number)?.toInt()
                val quant = fileTypeCode?.let { fileTypeToQuantName(it) } ?: fallbackQuant
                val ctxLen = (kvMap["$arch.context_length"] as? Number)?.toInt() ?: 4096
                val blocks = (kvMap["$arch.block_count"] as? Number)?.toInt() ?: 32
                val embLen = (kvMap["$arch.embedding_length"] as? Number)?.toInt() ?: 2048
                val heads = (kvMap["$arch.attention.head_count"] as? Number)?.toInt() ?: 16
                val kvHeads = (kvMap["$arch.attention.head_count_kv"] as? Number)?.toInt() ?: heads

                GgufMetadata(
                    modelName = name,
                    architecture = arch,
                    quantization = quant,
                    ggufVersion = version,
                    tensorCount = tensorCount,
                    contextLength = ctxLen,
                    blockCount = blocks,
                    embeddingLength = embLen,
                    headCount = heads,
                    headCountKv = kvHeads,
                    fileSizeBytes = fileSize
                )
            }
        }.getOrElse {
            fallbackMetadata(fallbackName, fallbackQuant, fileSize)
        }
    }

    /**
     * Deep metadata & companion-projector scan for backend capability probing.
     * Reads only GGUF header metadata (never tensor weights) and checks sibling mmproj files.
     */
    fun scanCapabilities(file: File): GgufCapabilityScan {
        val lowerName = file.name.lowercase()
        val signals = mutableListOf<String>()
        var arch = ""
        var modelName = file.nameWithoutExtension
        var chatTemplate = ""
        var description = ""
        var visionKeyHit = false
        var videoKeyHit = false
        var audioKeyHit = false
        var fileKeyHit = false

        runCatching {
            BufferedInputStream(FileInputStream(file), 64 * 1024).use { stream ->
                val magic = readIntLE(stream)
                if (magic != GGUF_MAGIC) return@use

                val version = readIntLE(stream)
                if (version >= 2) readLongLE(stream) else readIntLE(stream).toLong()
                val kvCount = if (version >= 2) readLongLE(stream) else readIntLE(stream).toLong()
                val limit = kvCount.coerceIn(0L, MAX_CAPABILITY_KV_SCAN.toLong()).toInt()

                for (i in 0 until limit) {
                    val key = readGgufString(stream, version) ?: break
                    val lowerKey = key.lowercase()
                    val type = readIntLE(stream)

                    if (lowerKey.startsWith("clip.vision.") ||
                        lowerKey.startsWith("vision.") ||
                        lowerKey.startsWith("llava.") ||
                        lowerKey.startsWith("qwen2vl.") ||
                        lowerKey.startsWith("mllama.vision.") ||
                        lowerKey.contains(".vision.") ||
                        lowerKey.contains("mmproj")
                    ) {
                        visionKeyHit = true
                        if (signals.size < 8) signals.add("kv:$key")
                    }
                    if (lowerKey.contains(".video.") || lowerKey.startsWith("video.")) {
                        videoKeyHit = true
                        if (signals.size < 8) signals.add("kv:$key")
                    }
                    if (lowerKey.startsWith("clip.audio.") ||
                        lowerKey.startsWith("audio.") ||
                        lowerKey.startsWith("whisper.") ||
                        lowerKey.contains(".audio.")
                    ) {
                        audioKeyHit = true
                        if (signals.size < 8) signals.add("kv:$key")
                    }
                    if (lowerKey.contains(".document.") || lowerKey.contains(".file_input.")) {
                        fileKeyHit = true
                        if (signals.size < 8) signals.add("kv:$key")
                    }

                    val keepValue = lowerKey == "general.architecture" ||
                        lowerKey == "general.name" ||
                        lowerKey == "general.description" ||
                        lowerKey == "tokenizer.chat_template"

                    val value = readGgufValue(stream, type, version, store = keepValue)
                    if (keepValue && value is String) {
                        when (lowerKey) {
                            "general.architecture" -> arch = value.lowercase()
                            "general.name" -> modelName = value
                            "general.description" -> description = value.lowercase()
                            "tokenizer.chat_template" -> chatTemplate = value.lowercase()
                        }
                    }

                    if (lowerKey.startsWith("tokenizer.ggml.tokens") && arch.isNotEmpty() && chatTemplate.isNotEmpty()) {
                        break
                    }
                }
            }
        }

        // Check for companion mmproj projector file in the same directory
        val mmprojMatch = runCatching {
            val baseStem = file.nameWithoutExtension
                .lowercase()
                .replace(Regex("(iq[1-4]_[a-z0-9]+|q[2-8]_k_[sml]|q[2-8]_k|q[4-8]_0|q[4-8]_1|bf16|f16|f32)"), "")
                .trim('-', '_', ' ')
            file.parentFile?.listFiles()?.firstOrNull { sibling ->
                val sibName = sibling.name.lowercase()
                sibling.isFile &&
                    sibName.endsWith(".gguf") &&
                    sibName.contains("mmproj") &&
                    sibling.absolutePath != file.absolutePath &&
                    (baseStem.length < 4 || sibName.contains(baseStem.take(10)))
            }?.name
        }.getOrNull()

        if (mmprojMatch != null) {
            visionKeyHit = true
            signals.add("projector:$mmprojMatch")
        }

        val combinedText = "$arch ${modelName.lowercase()} $lowerName $description"
        val visionArchHints = listOf(
            "llava", "qwen2vl", "qwen2_5_vl", "qwen2.5-vl", "qwen-vl",
            "gemma3", "gemma-3", "minicpm-v", "minicpmv", "pixtral", "mllama",
            "internvl", "smolvlm", "moondream", "clip", "vision"
        )
        val videoHints = listOf("video-llava", "llava-video", "qwen2vl", "qwen2.5-vl", "qwen2_5_vl", "internvideo")
        val audioHints = listOf("whisper", "qwen2-audio", "qwen2audio", "ultravox", "voxtral", "omni")
        val thinkingHints = listOf("deepseek-r1", "r1-", "qwq", "qwen3", "thinking", "reasoning")

        val templateHasImage = chatTemplate.contains("<image>") ||
            chatTemplate.contains("<|image|>") ||
            chatTemplate.contains("<|vision_start|>") ||
            chatTemplate.contains("[img]") ||
            chatTemplate.contains("image_url")
        val templateHasVideo = chatTemplate.contains("<video>") || chatTemplate.contains("<|video|>")
        val templateHasAudio = chatTemplate.contains("<audio>") || chatTemplate.contains("<|audio|>")
        val templateHasThink = chatTemplate.contains("<think>") || chatTemplate.contains("</think>")
        val templateHasTools = chatTemplate.contains("<tool_call>") ||
            chatTemplate.contains("\"tool_calls\"") ||
            chatTemplate.contains("<|python_tag|>")

        if (templateHasImage) signals.add("tpl:image")
        if (templateHasVideo) signals.add("tpl:video")
        if (templateHasAudio) signals.add("tpl:audio")
        if (templateHasThink) signals.add("tpl:think")
        if (templateHasTools) signals.add("tpl:tools")

        val hasVision = visionKeyHit || templateHasImage || visionArchHints.any { combinedText.contains(it) }
        val hasVideo = videoKeyHit || templateHasVideo || videoHints.any { combinedText.contains(it) }
        val hasAudio = audioKeyHit || templateHasAudio || audioHints.any { combinedText.contains(it) }
        val hasFiles = fileKeyHit || chatTemplate.contains("<document>") || chatTemplate.contains("<file>")
        val hasThinking = templateHasThink || thinkingHints.any { combinedText.contains(it) }

        return GgufCapabilityScan(
            architecture = arch.ifBlank { "llama" },
            modelName = modelName,
            hasVisionMetadata = hasVision,
            hasVideoMetadata = hasVideo,
            hasAudioMetadata = hasAudio,
            hasFileMetadata = hasFiles,
            hasThinkingTemplate = hasThinking,
            hasToolCallTemplate = templateHasTools,
            mmprojFileName = mmprojMatch,
            detectedSignals = signals.distinct()
        )
    }

    private fun fallbackMetadata(name: String, quant: String, sizeBytes: Long) = GgufMetadata(
        modelName = name,
        architecture = "gguf",
        quantization = quant,
        ggufVersion = 0,
        tensorCount = 0L,
        contextLength = 4096,
        blockCount = 32,
        embeddingLength = 2048,
        headCount = 16,
        headCountKv = 8,
        fileSizeBytes = sizeBytes
    )

    private fun readGgufValue(
        stream: InputStream,
        type: Int,
        version: Int,
        store: Boolean
    ): Any? = when (type) {
        TYPE_UINT8 -> readUByte(stream)
        TYPE_INT8 -> readUByte(stream).toByte().toInt()
        TYPE_UINT16 -> readShortLE(stream).toInt() and 0xFFFF
        TYPE_INT16 -> readShortLE(stream).toInt()
        TYPE_UINT32 -> readIntLE(stream).toLong() and 0xFFFFFFFFL
        TYPE_INT32 -> readIntLE(stream)
        TYPE_FLOAT32 -> java.lang.Float.intBitsToFloat(readIntLE(stream))
        TYPE_BOOL -> readUByte(stream) != 0
        TYPE_UINT64 -> readLongLE(stream)
        TYPE_INT64 -> readLongLE(stream)
        TYPE_FLOAT64 -> java.lang.Double.longBitsToDouble(readLongLE(stream))
        TYPE_STRING -> readGgufString(stream, version, keep = store)
        TYPE_ARRAY -> {
            val elemType = readIntLE(stream)
            val count = if (version >= 2) readLongLE(stream) else readIntLE(stream).toLong()
            if (count in 0..MAX_ARRAY_ELEMENTS_TO_SKIP) {
                skipArray(stream, elemType, count, version)
            }
            null
        }
        else -> null
    }

    private fun skipArray(stream: InputStream, elemType: Int, count: Long, version: Int) {
        val fixedSize = when (elemType) {
            TYPE_UINT8, TYPE_INT8, TYPE_BOOL -> 1L
            TYPE_UINT16, TYPE_INT16 -> 2L
            TYPE_UINT32, TYPE_INT32, TYPE_FLOAT32 -> 4L
            TYPE_UINT64, TYPE_INT64, TYPE_FLOAT64 -> 8L
            else -> -1L
        }
        if (fixedSize > 0) {
            skipFully(stream, fixedSize * count)
        } else {
            for (i in 0 until count) {
                readGgufValue(stream, elemType, version, store = false)
            }
        }
    }

    private fun readGgufString(stream: InputStream, version: Int, keep: Boolean = true): String? {
        val len = if (version >= 2) readLongLE(stream) else readIntLE(stream).toLong()
        if (len < 0L || len > 10_000_000L) return null
        if (!keep || len > MAX_STRING_BYTES) {
            skipFully(stream, len)
            return if (keep) "" else null
        }
        val bytes = readBytesFully(stream, len.toInt())
        return String(bytes, Charsets.UTF_8)
    }

    private fun readUByte(stream: InputStream): Int {
        val b = stream.read()
        if (b < 0) throw EOFException()
        return b
    }

    private fun readShortLE(stream: InputStream): Short {
        val b = readBytesFully(stream, 2)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).short
    }

    private fun readIntLE(stream: InputStream): Int {
        val b = readBytesFully(stream, 4)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun readLongLE(stream: InputStream): Long {
        val b = readBytesFully(stream, 8)
        return ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).long
    }

    private fun readBytesFully(stream: InputStream, count: Int): ByteArray {
        val buf = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = stream.read(buf, offset, count - offset)
            if (read < 0) throw EOFException()
            offset += read
        }
        return buf
    }

    private fun skipFully(stream: InputStream, bytesToSkip: Long) {
        var remaining = bytesToSkip
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                if (stream.read() < 0) throw EOFException()
                remaining -= 1
            }
        }
    }

    fun inferQuantFromFileName(fileName: String): String {
        val regex = Regex(
            "(IQ[1-4]_[A-Z0-9]+|Q[2-8]_K_[SML]|Q[2-8]_K|Q[4-8]_0|Q[4-8]_1|BF16|F16|F32)",
            RegexOption.IGNORE_CASE
        )
        return regex.find(fileName)?.value?.uppercase() ?: "GGUF"
    }

    private fun fileTypeToQuantName(code: Int): String = when (code) {
        0 -> "F32"
        1 -> "F16"
        2 -> "Q4_0"
        3 -> "Q4_1"
        7 -> "Q8_0"
        8 -> "Q5_0"
        9 -> "Q5_1"
        10 -> "Q2_K"
        11 -> "Q3_K_S"
        12 -> "Q3_K_M"
        13 -> "Q3_K_L"
        14 -> "Q4_K_S"
        15 -> "Q4_K_M"
        16 -> "Q5_K_S"
        17 -> "Q5_K_M"
        18 -> "Q6_K"
        19 -> "IQ2_XXS"
        20 -> "IQ2_XS"
        21 -> "Q2_K_S"
        22 -> "IQ3_XS"
        23 -> "IQ3_XXS"
        24 -> "IQ1_S"
        25 -> "IQ4_NL"
        26 -> "IQ3_S"
        27 -> "IQ3_M"
        28 -> "IQ2_S"
        29 -> "IQ2_M"
        30 -> "IQ4_XS"
        31 -> "IQ1_M"
        32 -> "BF16"
        else -> "TYPE_$code"
    }
}
