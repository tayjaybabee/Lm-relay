package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerProfileDao {
    @Query("SELECT * FROM server_profiles ORDER BY isActive DESC, id ASC")
    fun observeAllProfiles(): Flow<List<ServerProfileEntity>>

    @Query("SELECT * FROM server_profiles WHERE isActive = 1 LIMIT 1")
    fun observeActiveProfile(): Flow<ServerProfileEntity?>

    @Query("SELECT * FROM server_profiles WHERE id = :id LIMIT 1")
    suspend fun getProfileById(id: Long): ServerProfileEntity?

    @Query("SELECT COUNT(*) FROM server_profiles")
    suspend fun countProfiles(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfile(profile: ServerProfileEntity): Long

    @Update
    suspend fun updateProfile(profile: ServerProfileEntity)

    @Delete
    suspend fun deleteProfile(profile: ServerProfileEntity)

    @Query("UPDATE server_profiles SET isActive = 0")
    suspend fun clearActiveFlags()

    @Query("UPDATE server_profiles SET isActive = 1 WHERE id = :id")
    suspend fun setActiveById(id: Long)

    @Transaction
    suspend fun activateProfile(id: Long) {
        clearActiveFlags()
        setActiveById(id)
    }

    @Query("DELETE FROM server_profiles")
    suspend fun deleteAllProfiles()
}

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    fun observeAllConversations(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    fun observeConversation(id: Long): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getConversationById(id: Long): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConversation(conversation: ConversationEntity): Long

    @Update
    suspend fun updateConversation(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversationById(id: Long)

    @Query("DELETE FROM conversations")
    suspend fun deleteAllConversations()
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    fun observeMessages(conversationId: Long): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAt ASC, id ASC")
    suspend fun getMessagesSnapshot(conversationId: Long): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity): Long

    @Update
    suspend fun updateMessage(message: MessageEntity)

    @Query("DELETE FROM messages WHERE id = :messageId")
    suspend fun deleteMessageById(messageId: Long)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun clearConversationMessages(conversationId: Long)
}

@Dao
interface SystemPromptDao {
    @Query("SELECT * FROM system_prompts ORDER BY isGlobalDefault DESC, name COLLATE NOCASE ASC")
    fun observeAllPrompts(): Flow<List<SystemPromptEntity>>

    @Query("SELECT * FROM system_prompts WHERE isGlobalDefault = 1 LIMIT 1")
    suspend fun getGlobalDefaultPrompt(): SystemPromptEntity?

    @Query("SELECT * FROM system_prompts WHERE id = :id LIMIT 1")
    suspend fun getPromptById(id: Long): SystemPromptEntity?

    @Query("SELECT COUNT(*) FROM system_prompts")
    suspend fun countPrompts(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrompt(prompt: SystemPromptEntity): Long

    @Update
    suspend fun updatePrompt(prompt: SystemPromptEntity)

    @Delete
    suspend fun deletePrompt(prompt: SystemPromptEntity)

    @Query("UPDATE system_prompts SET isGlobalDefault = 0")
    suspend fun clearGlobalDefaultFlags()

    @Query("UPDATE system_prompts SET isGlobalDefault = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setGlobalDefaultById(id: Long, updatedAt: Long = System.currentTimeMillis())

    @Transaction
    suspend fun setGlobalDefault(id: Long) {
        clearGlobalDefaultFlags()
        setGlobalDefaultById(id)
    }

    @Query("DELETE FROM system_prompts")
    suspend fun deleteAllPrompts()
}

@Dao
interface ModelProfileDao {
    @Query("SELECT * FROM model_profiles ORDER BY serverProfileId ASC, modelId COLLATE NOCASE ASC")
    fun observeAllModelProfiles(): Flow<List<ModelProfileEntity>>

    @Query("SELECT * FROM model_profiles WHERE serverProfileId = :serverProfileId AND modelId = :modelId LIMIT 1")
    suspend fun getModelProfile(serverProfileId: Long, modelId: String): ModelProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertModelProfile(profile: ModelProfileEntity): Long

    @Query("DELETE FROM model_profiles WHERE id = :id")
    suspend fun deleteModelProfileById(id: Long)

    @Query("DELETE FROM model_profiles WHERE serverProfileId = :serverProfileId AND modelId = :modelId")
    suspend fun deleteModelProfile(serverProfileId: Long, modelId: String)

    @Query("DELETE FROM model_profiles")
    suspend fun deleteAllModelProfiles()
}
