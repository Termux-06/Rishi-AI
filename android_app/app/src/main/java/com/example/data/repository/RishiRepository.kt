package com.example.data.repository

import com.example.data.local.RishiDatabase
import com.example.data.local.entity.AgentTaskEntity
import com.example.data.local.entity.CallRecordEntity
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MemoryItemEntity
import com.example.data.local.entity.PrivacyAuditEntity
import com.example.data.local.entity.ScheduledActionEntity
import com.example.data.local.entity.TaskStepEntity
import com.example.data.model.DetectedLanguage
import com.example.data.model.MemoryCategory
import com.example.data.model.StepStatus
import com.example.data.model.TaskOverallStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class RishiRepository(private val db: RishiDatabase) {

  private val conversationDao = db.conversationDao()
  private val taskDao = db.agentTaskDao()
  private val memoryDao = db.memoryDao()
  private val scheduledDao = db.scheduledActionDao()
  private val auditDao = db.privacyAuditDao()
  private val callRecordDao = db.callRecordDao()

  val messages: Flow<List<ConversationEntity>> = conversationDao.observeAllMessages()
  val tasks: Flow<List<AgentTaskEntity>> = taskDao.observeAllTasks()
  val allSteps: Flow<List<TaskStepEntity>> = taskDao.observeAllSteps()
  val memories: Flow<List<MemoryItemEntity>> = memoryDao.observeAllMemories()
  val scheduledActions: Flow<List<ScheduledActionEntity>> = scheduledDao.observeAllScheduled()
  val auditLogs: Flow<List<PrivacyAuditEntity>> = auditDao.observeAuditLogs()
  val callRecords: Flow<List<CallRecordEntity>> = callRecordDao.observeAllCallRecords()

  fun observeTask(taskId: Long): Flow<AgentTaskEntity?> = taskDao.observeTaskById(taskId)
  fun observeStepsForTask(taskId: Long): Flow<List<TaskStepEntity>> = taskDao.observeStepsForTask(taskId)

  suspend fun getTaskById(taskId: Long): AgentTaskEntity? = taskDao.getTaskById(taskId)
  suspend fun getStepsForTask(taskId: Long): List<TaskStepEntity> = taskDao.getStepsForTask(taskId)
  suspend fun getStepById(stepId: Long): TaskStepEntity? = taskDao.getStepById(stepId)
  suspend fun getAllMemoriesOnce(): List<MemoryItemEntity> = memoryDao.getAllMemoriesOnce()
  suspend fun getRecentMessages(limit: Int = 8): List<ConversationEntity> = conversationDao.getRecentMessages(limit)

  suspend fun addMessage(
    isFromUser: Boolean,
    text: String,
    language: DetectedLanguage,
    linkedTaskId: Long? = null
  ): Long {
    return conversationDao.insertMessage(
      ConversationEntity(
        isFromUser = isFromUser,
        text = text,
        detectedLanguage = language.name,
        linkedTaskId = linkedTaskId
      )
    )
  }

  suspend fun createTaskWithSteps(
    task: AgentTaskEntity,
    steps: List<TaskStepEntity>
  ): Pair<Long, List<TaskStepEntity>> {
    val taskId = taskDao.insertTask(task)
    val attachedSteps = steps.mapIndexed { idx, s -> s.copy(taskId = taskId, orderIndex = idx) }
    val stepIds = taskDao.insertSteps(attachedSteps)
    val persisted = attachedSteps.zip(stepIds).map { (step, id) -> step.copy(id = id) }
    logPrivacyEvent(
      action = "Task Planned",
      category = "PLANNER",
      detail = "${attachedSteps.size} step(s) created locally (${task.detectedLanguage})"
    )
    return taskId to persisted
  }

  suspend fun updateStep(step: TaskStepEntity) {
    taskDao.updateStep(step)
    refreshTaskOverallStatus(step.taskId)
  }

  suspend fun refreshTaskOverallStatus(taskId: Long) {
    val task = taskDao.getTaskById(taskId) ?: return
    val steps = taskDao.getStepsForTask(taskId)
    if (steps.isEmpty()) return

    val statuses = steps.mapNotNull { runCatching { StepStatus.valueOf(it.status) }.getOrNull() }
    val overall = when {
      statuses.any { it == StepStatus.EXECUTING } -> TaskOverallStatus.RUNNING
      statuses.any { it == StepStatus.NEEDS_APPROVAL || it == StepStatus.APPROVED } ->
        TaskOverallStatus.AWAITING_APPROVAL
      statuses.all { it == StepStatus.VERIFIED || it == StepStatus.USER_ASSISTED || it == StepStatus.SKIPPED } ->
        if (statuses.all { it == StepStatus.SKIPPED }) TaskOverallStatus.PARTIAL else TaskOverallStatus.COMPLETED
      statuses.all { it == StepStatus.FAILED || it == StepStatus.SKIPPED } -> TaskOverallStatus.FAILED
      statuses.any { it == StepStatus.VERIFIED || it == StepStatus.USER_ASSISTED } -> TaskOverallStatus.PARTIAL
      else -> TaskOverallStatus.PLANNED
    }
    taskDao.updateTask(
      task.copy(
        overallStatus = overall.name,
        updatedAtMillis = System.currentTimeMillis()
      )
    )
  }

  suspend fun saveMemory(
    category: MemoryCategory,
    key: String,
    value: String,
    source: String = "USER"
  ): Long {
    val existing = memoryDao.getAllMemoriesOnce().firstOrNull {
      it.memoryKey.equals(key.trim(), ignoreCase = true) && it.category == category.name
    }
    val id = memoryDao.upsertMemory(
      MemoryItemEntity(
        id = existing?.id ?: 0L,
        category = category.name,
        memoryKey = key.trim(),
        memoryValue = value.trim(),
        source = source,
        updatedAtMillis = System.currentTimeMillis()
      )
    )
    logPrivacyEvent("Memory Saved", "MEMORY", "Stored local ${category.label}: ${key.trim()}")
    return id
  }

  suspend fun deleteMemory(id: Long) {
    memoryDao.deleteMemoryById(id)
    logPrivacyEvent("Memory Deleted", "PRIVACY", "Removed local memory #$id")
  }

  suspend fun saveScheduledAction(action: ScheduledActionEntity): Long {
    val id = scheduledDao.insertScheduled(action)
    logPrivacyEvent("Reminder Scheduled", "SCHEDULER", "Local alert: ${action.title}")
    return id
  }

  suspend fun cancelScheduledAction(id: Long) {
    scheduledDao.updateStatus(id, "CANCELLED")
  }

  suspend fun deleteTask(taskId: Long) {
    taskDao.deleteStepsForTask(taskId)
    taskDao.deleteTaskById(taskId)
    logPrivacyEvent("Task Deleted", "PRIVACY", "Deleted local task #$taskId")
  }

  suspend fun cancelTask(taskId: Long) {
    val steps = taskDao.getStepsForTask(taskId)
    steps.forEach { step ->
      if (step.status == StepStatus.NEEDS_APPROVAL.name ||
        step.status == StepStatus.PENDING.name ||
        step.status == StepStatus.APPROVED.name ||
        step.status == StepStatus.EXECUTING.name
      ) {
        taskDao.updateStep(step.copy(status = StepStatus.SKIPPED.name, verificationMessage = "Cancelled by user."))
      }
    }
    refreshTaskOverallStatus(taskId)
    logPrivacyEvent("Task Cancelled", "PLANNER", "Cancelled pending steps for task #$taskId")
  }

  suspend fun saveCallRecord(record: CallRecordEntity): Long {
    val id = callRecordDao.insertCallRecord(record)
    logPrivacyEvent(
      "AI Call Logged",
      "CALLS",
      "${record.direction}: ${record.callerName.ifBlank { record.phoneNumber }} (${record.durationSeconds}s)"
    )
    return id
  }

  suspend fun deleteCallRecord(id: Long) {
    callRecordDao.deleteById(id)
    logPrivacyEvent("Call Record Deleted", "PRIVACY", "Deleted local call recording #$id")
  }

  suspend fun clearCallRecords() {
    callRecordDao.clearAll()
    logPrivacyEvent("Call Recordings Cleared", "PRIVACY", "Cleared all local AI call transcripts & recordings")
  }

  suspend fun logPrivacyEvent(action: String, category: String, detail: String) {
    auditDao.insertLog(
      PrivacyAuditEntity(
        actionTitle = action,
        category = category,
        detail = detail
      )
    )
  }

  suspend fun clearConversations() {
    conversationDao.clearAll()
    logPrivacyEvent("Chat Cleared", "PRIVACY", "All conversation messages wiped from device")
  }

  suspend fun clearTaskHistory() {
    taskDao.clearAllSteps()
    taskDao.clearAllTasks()
    logPrivacyEvent("History Cleared", "PRIVACY", "All task plans and logs wiped from device")
  }

  suspend fun clearAllMemories() {
    memoryDao.clearAll()
    logPrivacyEvent("Memory Wiped", "PRIVACY", "All local memories wiped from device")
  }

  suspend fun wipeAllLocalData() {
    conversationDao.clearAll()
    taskDao.clearAllSteps()
    taskDao.clearAllTasks()
    memoryDao.clearAll()
    scheduledDao.clearAll()
    callRecordDao.clearAll()
    auditDao.clearAll()
    logPrivacyEvent("Full Data Reset", "PRIVACY", "User executed complete local privacy wipe")
  }

  suspend fun buildLocalPrivacyExportJson(): String {
    val allMsgs = messages.first()
    val allTasks = tasks.first()
    val allMems = memories.first()
    val allSched = scheduledActions.first()
    fun esc(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n")
    return buildString {
      append("{\n")
      append("  \"exportedAtMillis\": ${System.currentTimeMillis()},\n")
      append("  \"storageMode\": \"LOCAL_ON_DEVICE_ONLY\",\n")
      append("  \"counts\": {\"messages\": ${allMsgs.size}, \"tasks\": ${allTasks.size}, \"memories\": ${allMems.size}, \"scheduled\": ${allSched.size}},\n")
      append("  \"memories\": [\n")
      allMems.forEachIndexed { idx, m ->
        append("    {\"category\": \"${esc(m.category)}\", \"key\": \"${esc(m.memoryKey)}\", \"value\": \"${esc(m.memoryValue)}\"}")
        if (idx < allMems.lastIndex) append(",")
        append("\n")
      }
      append("  ],\n")
      append("  \"tasks\": [\n")
      allTasks.forEachIndexed { idx, t ->
        append("    {\"id\": ${t.id}, \"instruction\": \"${esc(t.rawInstruction)}\", \"language\": \"${esc(t.detectedLanguage)}\", \"status\": \"${esc(t.overallStatus)}\"}")
        if (idx < allTasks.lastIndex) append(",")
        append("\n")
      }
      append("  ]\n")
      append("}\n")
    }
  }
}
