package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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
    indices = [Index(value = ["conversationId"])]
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: Long,
    val role: String, // "user", "assistant", "system"
    val content: String,
    val reasoningContent: String = "",
    val modelId: String = "",
    val latencyMs: Long? = null,
    val tokensPerSecond: Float? = null,
    val totalTokens: Int? = null,
    val isError: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val imagePathsCsv: String = ""
) {
    val imagePaths: List<String>
        get() = imagePathsCsv
            .split("\n")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
}
