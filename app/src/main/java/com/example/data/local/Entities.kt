package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.data.model.GgufMetadata
import com.example.data.model.KvCacheType

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val modelName: String,
    val systemPrompt: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("conversationId")]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val conversationId: Long,
    val role: String, // "user" | "assistant" | "system_notice"
    val content: String,
    val tokensPerSec: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "imported_models",
    indices = [Index(value = ["filePath"], unique = true)]
)
data class ModelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val fileName: String,
    val displayName: String,
    val filePath: String,
    val fileSizeBytes: Long,
    val architecture: String,
    val quantization: String,
    val ggufVersion: Int,
    val tensorCount: Long,
    val contextLength: Int,
    val blockCount: Int,
    val embeddingLength: Int,
    val headCount: Int,
    val headCountKv: Int,
    val importedAt: Long = System.currentTimeMillis()
) {
    fun toGgufMetadata(): GgufMetadata = GgufMetadata(
        modelName = displayName,
        architecture = architecture,
        quantization = quantization,
        ggufVersion = ggufVersion,
        tensorCount = tensorCount,
        contextLength = contextLength,
        blockCount = blockCount,
        embeddingLength = embeddingLength,
        headCount = headCount,
        headCountKv = headCountKv,
        fileSizeBytes = fileSizeBytes
    )

    fun estimatedRamMb(nCtx: Int, kvCacheType: KvCacheType): Long =
        toGgufMetadata().estimateRamMb(nCtx, kvCacheType)
}

@Entity(tableName = "prompt_templates")
data class PromptTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val badge: String,
    val prompt: String,
    val isBuiltIn: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)
