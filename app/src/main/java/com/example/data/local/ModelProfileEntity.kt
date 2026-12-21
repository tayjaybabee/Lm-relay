package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "model_profiles",
    foreignKeys = [
        ForeignKey(
            entity = ServerProfileEntity::class,
            parentColumns = ["id"],
            childColumns = ["serverProfileId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = SystemPromptEntity::class,
            parentColumns = ["id"],
            childColumns = ["systemPromptId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["serverProfileId", "modelId"], unique = true),
        Index(value = ["systemPromptId"])
    ]
)
data class ModelProfileEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serverProfileId: Long,
    val modelId: String,
    val systemPromptId: Long? = null,
    val customSystemPrompt: String? = null,
    val temperature: Float = 0.7f,
    val topP: Float = 0.95f,
    val maxTokens: Int = 2048,
    val updatedAt: Long = System.currentTimeMillis()
)
