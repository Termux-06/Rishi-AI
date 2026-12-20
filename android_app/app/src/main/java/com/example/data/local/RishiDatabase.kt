package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.local.dao.AgentTaskDao
import com.example.data.local.dao.CallRecordDao
import com.example.data.local.dao.ConversationDao
import com.example.data.local.dao.MemoryDao
import com.example.data.local.dao.PrivacyAuditDao
import com.example.data.local.dao.ScheduledActionDao
import com.example.data.local.entity.AgentTaskEntity
import com.example.data.local.entity.CallRecordEntity
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MemoryItemEntity
import com.example.data.local.entity.PrivacyAuditEntity
import com.example.data.local.entity.ScheduledActionEntity
import com.example.data.local.entity.TaskStepEntity

@Database(
  entities = [
    ConversationEntity::class,
    AgentTaskEntity::class,
    TaskStepEntity::class,
    MemoryItemEntity::class,
    ScheduledActionEntity::class,
    PrivacyAuditEntity::class,
    CallRecordEntity::class
  ],
  version = 2,
  exportSchema = false
)
abstract class RishiDatabase : RoomDatabase() {
  abstract fun conversationDao(): ConversationDao
  abstract fun agentTaskDao(): AgentTaskDao
  abstract fun memoryDao(): MemoryDao
  abstract fun scheduledActionDao(): ScheduledActionDao
  abstract fun privacyAuditDao(): PrivacyAuditDao
  abstract fun callRecordDao(): CallRecordDao

  companion object {
    @Volatile
    private var INSTANCE: RishiDatabase? = null

    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `call_records` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `phoneNumber` TEXT NOT NULL,
            `callerName` TEXT NOT NULL,
            `direction` TEXT NOT NULL,
            `aiScriptSpoken` TEXT NOT NULL,
            `callerTranscript` TEXT NOT NULL,
            `audioFilePath` TEXT NOT NULL,
            `durationSeconds` INTEGER NOT NULL,
            `status` TEXT NOT NULL,
            `timestampMillis` INTEGER NOT NULL
          )
          """.trimIndent()
        )
      }
    }

    fun getInstance(context: Context): RishiDatabase {
      return INSTANCE ?: synchronized(this) {
        INSTANCE ?: Room.databaseBuilder(
          context.applicationContext,
          RishiDatabase::class.java,
          "rishi_ai_local.db"
        )
          .addMigrations(MIGRATION_1_2)
          .build()
          .also { INSTANCE = it }
      }
    }
  }
}
