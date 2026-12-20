package com.example.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.entity.AgentTaskEntity
import com.example.data.local.entity.CallRecordEntity
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MemoryItemEntity
import com.example.data.local.entity.PrivacyAuditEntity
import com.example.data.local.entity.ScheduledActionEntity
import com.example.data.local.entity.TaskStepEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ConversationDao {
  @Query("SELECT * FROM conversations ORDER BY timestampMillis ASC")
  fun observeAllMessages(): Flow<List<ConversationEntity>>

  @Query("SELECT * FROM conversations ORDER BY timestampMillis DESC LIMIT :limit")
  suspend fun getRecentMessages(limit: Int = 10): List<ConversationEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertMessage(message: ConversationEntity): Long

  @Query("DELETE FROM conversations")
  suspend fun clearAll()
}

@Dao
interface AgentTaskDao {
  @Query("SELECT * FROM agent_tasks ORDER BY createdAtMillis DESC")
  fun observeAllTasks(): Flow<List<AgentTaskEntity>>

  @Query("SELECT * FROM agent_tasks WHERE id = :taskId")
  fun observeTaskById(taskId: Long): Flow<AgentTaskEntity?>

  @Query("SELECT * FROM agent_tasks WHERE id = :taskId")
  suspend fun getTaskById(taskId: Long): AgentTaskEntity?

  @Query("SELECT * FROM task_steps ORDER BY taskId DESC, orderIndex ASC")
  fun observeAllSteps(): Flow<List<TaskStepEntity>>

  @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY orderIndex ASC")
  fun observeStepsForTask(taskId: Long): Flow<List<TaskStepEntity>>

  @Query("SELECT * FROM task_steps WHERE taskId = :taskId ORDER BY orderIndex ASC")
  suspend fun getStepsForTask(taskId: Long): List<TaskStepEntity>

  @Query("SELECT * FROM task_steps WHERE id = :stepId")
  suspend fun getStepById(stepId: Long): TaskStepEntity?

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertTask(task: AgentTaskEntity): Long

  @Update
  suspend fun updateTask(task: AgentTaskEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSteps(steps: List<TaskStepEntity>): List<Long>

  @Update
  suspend fun updateStep(step: TaskStepEntity)

  @Query("DELETE FROM task_steps WHERE taskId = :taskId")
  suspend fun deleteStepsForTask(taskId: Long)

  @Query("DELETE FROM agent_tasks WHERE id = :taskId")
  suspend fun deleteTaskById(taskId: Long)

  @Query("DELETE FROM task_steps")
  suspend fun clearAllSteps()

  @Query("DELETE FROM agent_tasks")
  suspend fun clearAllTasks()
}

@Dao
interface MemoryDao {
  @Query("SELECT * FROM memory_items ORDER BY updatedAtMillis DESC")
  fun observeAllMemories(): Flow<List<MemoryItemEntity>>

  @Query("SELECT * FROM memory_items ORDER BY updatedAtMillis DESC")
  suspend fun getAllMemoriesOnce(): List<MemoryItemEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsertMemory(item: MemoryItemEntity): Long

  @Query("DELETE FROM memory_items WHERE id = :id")
  suspend fun deleteMemoryById(id: Long)

  @Query("DELETE FROM memory_items")
  suspend fun clearAll()
}

@Dao
interface ScheduledActionDao {
  @Query("SELECT * FROM scheduled_actions ORDER BY triggerAtMillis ASC")
  fun observeAllScheduled(): Flow<List<ScheduledActionEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertScheduled(action: ScheduledActionEntity): Long

  @Query("UPDATE scheduled_actions SET status = :status WHERE id = :id")
  suspend fun updateStatus(id: Long, status: String)

  @Query("DELETE FROM scheduled_actions WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM scheduled_actions")
  suspend fun clearAll()
}

@Dao
interface PrivacyAuditDao {
  @Query("SELECT * FROM privacy_audit ORDER BY timestampMillis DESC LIMIT 100")
  fun observeAuditLogs(): Flow<List<PrivacyAuditEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLog(log: PrivacyAuditEntity): Long

  @Query("DELETE FROM privacy_audit")
  suspend fun clearAll()
}

@Dao
interface CallRecordDao {
  @Query("SELECT * FROM call_records ORDER BY timestampMillis DESC")
  fun observeAllCallRecords(): Flow<List<CallRecordEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertCallRecord(record: CallRecordEntity): Long

  @Query("DELETE FROM call_records WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM call_records")
  suspend fun clearAll()
}
