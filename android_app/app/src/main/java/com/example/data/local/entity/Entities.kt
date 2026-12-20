package com.example.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversations")
data class ConversationEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val sessionId: String = "default",
  val isFromUser: Boolean,
  val text: String,
  val detectedLanguage: String,
  val linkedTaskId: Long? = null,
  val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "agent_tasks")
data class AgentTaskEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val rawInstruction: String,
  val detectedLanguage: String,
  val planSummary: String,
  val overallStatus: String,
  val requiresInternet: Boolean = false,
  val createdAtMillis: Long = System.currentTimeMillis(),
  val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_steps")
data class TaskStepEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val taskId: Long,
  val orderIndex: Int,
  val domain: String,
  val title: String,
  val actionType: String,
  val targetDisplay: String = "",
  val targetPhone: String = "",
  val targetEmail: String = "",
  val messageBody: String = "",
  val scheduledTimeMillis: Long? = null,
  val extraPayload: String = "",
  val requiredPermission: String = "",
  val isSensitive: Boolean,
  val status: String,
  val verificationMessage: String = "",
  val errorReason: String = ""
)

@Entity(tableName = "memory_items")
data class MemoryItemEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val category: String,
  val memoryKey: String,
  val memoryValue: String,
  val source: String = "USER",
  val updatedAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "scheduled_actions")
data class ScheduledActionEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val title: String,
  val domain: String,
  val targetDisplay: String = "",
  val payloadText: String = "",
  val triggerAtMillis: Long,
  val status: String = "SCHEDULED",
  val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "privacy_audit")
data class PrivacyAuditEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val actionTitle: String,
  val category: String,
  val detail: String,
  val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "call_records")
data class CallRecordEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val phoneNumber: String,
  val callerName: String,
  val direction: String, // INCOMING_AI, OUTGOING_AI, MANUAL_RECORDING
  val aiScriptSpoken: String = "",
  val callerTranscript: String = "",
  val audioFilePath: String = "",
  val durationSeconds: Int = 0,
  val status: String = "ATTENDED_BY_AI",
  val timestampMillis: Long = System.currentTimeMillis()
)
