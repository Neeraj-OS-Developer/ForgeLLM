package com.example.data.local

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class ConversationSearchResult(
    @Embedded val conversation: ConversationEntity,
    val matchedSnippet: String? = null
)

@Dao
interface ChatDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeConversations(): Flow<List<ConversationEntity>>

    @Query(
        """
        SELECT c.*, (
            SELECT m.content FROM messages m
            WHERE m.conversationId = c.id AND m.content LIKE '%' || :escapedQuery || '%' ESCAPE '\'
            ORDER BY m.timestamp DESC LIMIT 1
        ) AS matchedSnippet
        FROM conversations c
        WHERE c.title LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR c.modelName LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           OR EXISTS (
               SELECT 1 FROM messages m
               WHERE m.conversationId = c.id AND m.content LIKE '%' || :escapedQuery || '%' ESCAPE '\'
           )
        ORDER BY c.updatedAt DESC
        """
    )
    fun searchConversations(escapedQuery: String): Flow<List<ConversationSearchResult>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversation(id: Long): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ConversationEntity): Long

    @Update
    suspend fun updateConversation(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: Long)

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY timestamp ASC, id ASC")
    suspend fun getMessagesOnce(conversationId: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Query("UPDATE messages SET content = :content, tokensPerSec = :tokPerSec WHERE id = :id")
    suspend fun updateMessageContent(id: Long, content: String, tokPerSec: Double)

    @Query("UPDATE conversations SET updatedAt = :updatedAt WHERE id = :id")
    suspend fun touchConversation(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Query("UPDATE conversations SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateConversationTitle(id: Long, title: String, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun clearMessages(conversationId: Long)
}

@Dao
interface ModelDao {
    @Query("SELECT * FROM imported_models ORDER BY importedAt DESC")
    fun observeModels(): Flow<List<ModelEntity>>

    @Query("SELECT * FROM imported_models WHERE id = :id LIMIT 1")
    suspend fun getModelById(id: Long): ModelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertModel(model: ModelEntity): Long

    @Query("DELETE FROM imported_models WHERE id = :id")
    suspend fun deleteModelById(id: Long)
}

@Dao
interface PromptTemplateDao {
    @Query("SELECT * FROM prompt_templates ORDER BY updatedAt DESC, id ASC")
    fun observeTemplates(): Flow<List<PromptTemplateEntity>>

    @Query("SELECT COUNT(*) FROM prompt_templates")
    suspend fun countTemplates(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTemplate(template: PromptTemplateEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(templates: List<PromptTemplateEntity>)

    @Update
    suspend fun updateTemplate(template: PromptTemplateEntity)

    @Query("DELETE FROM prompt_templates WHERE id = :id")
    suspend fun deleteTemplateById(id: Long)
}
