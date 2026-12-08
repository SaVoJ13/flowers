package com.flowers.app.data.local.dao

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import com.flowers.app.data.local.entity.MessageRole
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "lia_conversation_messages", indices = [Index("conversationId")])
data class LiaConversationMessage(
    @PrimaryKey val id: String,
    val conversationId: String,
    val role: MessageRole,
    val content: String,
    val timestamp: Long
)

data class LiaConversationPreview(
    val conversationId: String,
    val title: String,
    val excerpt: String,
    val timestamp: Long
)

data class LiaPlantChatPreview(
    val plantId: Long,
    val title: String,
    val excerpt: String,
    val timestamp: Long
)

@Dao
interface LiaConversationDao {
    @Insert
    suspend fun insertTurn(messages: List<LiaConversationMessage>)

    @Query("SELECT * FROM lia_conversation_messages WHERE conversationId = :id ORDER BY timestamp, id")
    fun observeMessages(id: String): Flow<List<LiaConversationMessage>>

    @Query("SELECT * FROM (SELECT * FROM lia_conversation_messages WHERE conversationId = :id ORDER BY timestamp DESC, id DESC LIMIT :limit) ORDER BY timestamp, id")
    suspend fun recentMessages(id: String, limit: Int): List<LiaConversationMessage>

    @Query("""
        SELECT m.conversationId, (
            SELECT first.content FROM lia_conversation_messages first
            WHERE first.conversationId = m.conversationId ORDER BY first.timestamp, first.id LIMIT 1
        ) AS title, m.content AS excerpt, m.timestamp
        FROM lia_conversation_messages m
        WHERE m.id = (
            SELECT latest.id FROM lia_conversation_messages latest WHERE latest.conversationId = m.conversationId
            ORDER BY latest.timestamp DESC, latest.id DESC LIMIT 1
        )
        ORDER BY m.timestamp DESC, m.id DESC
    """)
    fun observeConversations(): Flow<List<LiaConversationPreview>>

    @Query("""
        SELECT p.id AS plantId, p.customName AS title, m.content AS excerpt, m.timestamp
        FROM plants p INNER JOIN chat_messages m ON m.plantId = p.id
        WHERE p.isArchived = 0 AND m.id = (
            SELECT latest.id FROM chat_messages latest WHERE latest.plantId = p.id AND latest.status = 'SENT'
            ORDER BY latest.timestamp DESC, latest.id DESC LIMIT 1
        )
        ORDER BY m.timestamp DESC, m.id DESC
    """)
    fun observePlantChats(): Flow<List<LiaPlantChatPreview>>

    @Query("DELETE FROM lia_conversation_messages WHERE conversationId = :id")
    suspend fun deleteConversation(id: String)
}
