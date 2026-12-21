package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        ServerProfileEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        SystemPromptEntity::class,
        ModelProfileEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class LocalNodeDatabase : RoomDatabase() {
    abstract fun serverProfileDao(): ServerProfileDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun systemPromptDao(): SystemPromptDao
    abstract fun modelProfileDao(): ModelProfileDao

    companion object {
        @Volatile
        private var INSTANCE: LocalNodeDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN imagePathsCsv TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `system_prompts` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `isGlobalDefault` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `model_profiles` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `serverProfileId` INTEGER NOT NULL,
                        `modelId` TEXT NOT NULL,
                        `systemPromptId` INTEGER,
                        `customSystemPrompt` TEXT,
                        `temperature` REAL NOT NULL,
                        `topP` REAL NOT NULL,
                        `maxTokens` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        FOREIGN KEY(`serverProfileId`) REFERENCES `server_profiles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`systemPromptId`) REFERENCES `system_prompts`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_model_profiles_serverProfileId_modelId` ON `model_profiles` (`serverProfileId`, `modelId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_model_profiles_systemPromptId` ON `model_profiles` (`systemPromptId`)"
                )
            }
        }

        fun getInstance(context: Context): LocalNodeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalNodeDatabase::class.java,
                    "localnode_db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
