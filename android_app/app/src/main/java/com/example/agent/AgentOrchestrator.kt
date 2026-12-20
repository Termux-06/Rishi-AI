package com.example.agent

import android.Manifest
import android.content.Context
import com.example.ai.ActionTypes
import com.example.ai.ConversationContextSnapshot
import com.example.ai.LocalLlmBridge
import com.example.ai.LocalMathHelper
import com.example.ai.LocalNluEngine
import com.example.data.local.entity.AgentTaskEntity
import com.example.data.local.entity.MemoryItemEntity
import com.example.data.local.entity.TaskStepEntity
import com.example.data.model.ContactMatch
import com.example.data.model.IntegrationCapability
import com.example.data.model.StepStatus
import com.example.data.model.TaskDomain
import com.example.data.model.TaskOverallStatus
import com.example.data.preferences.RishiUserSettings
import com.example.data.repository.RishiRepository
import com.example.integrations.AdapterResult
import com.example.integrations.CalendarAndRemindersAdapter
import com.example.integrations.ContactsAndCallsAdapter
import com.example.integrations.FilesAndDriveAdapter
import com.example.integrations.MessagingAndEmailAdapter
import com.example.integrations.PermissionChecker
import com.example.integrations.SystemAndWebAdapter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

class AgentOrchestrator(
  private val context: Context,
  private val repository: RishiRepository,
  private val nluEngine: LocalNluEngine = LocalNluEngine(),
  private val contactsAndCalls: ContactsAndCallsAdapter = ContactsAndCallsAdapter(context),
  private val calendarAndReminders: CalendarAndRemindersAdapter = CalendarAndRemindersAdapter(context),
  private val messagingAndEmail: MessagingAndEmailAdapter = MessagingAndEmailAdapter(context),
  private val filesAndDrive: FilesAndDriveAdapter = FilesAndDriveAdapter(context),
  private val systemAndWeb: SystemAndWebAdapter = SystemAndWebAdapter(context),
  private val localLlmBridge: LocalLlmBridge? = null
) {

  private var sessionContext = ConversationContextSnapshot()

  suspend fun planAndOptionallyExecute(
    instruction: String,
    settings: RishiUserSettings
  ): Pair<Long?, String> = withContext(Dispatchers.IO) {
    val memories = repository.getAllMemoriesOnce()
    val recentMessages = repository.getRecentMessages(12)
    if (sessionContext.lastContactName == null) {
      val fallbackAlias = memories.firstOrNull { it.category == com.example.data.model.MemoryCategory.CONTACT_ALIAS.name }
      if (fallbackAlias != null) {
        sessionContext = sessionContext.copy(lastContactName = fallbackAlias.memoryValue)
      }
    }
    val planResult = nluEngine.plan(
      rawInput = instruction,
      memories = memories,
      recentMessages = recentMessages,
      context = sessionContext,
      preference = settings.languagePreference,
      userName = settings.userDisplayName
    )

    repository.addMessage(
      isFromUser = true,
      text = instruction,
      language = planResult.detectedLanguage
    )

    // Save extracted memory immediately if user explicitly asked to remember something
    planResult.extractedMemoryFact?.let { (k, v) ->
      repository.saveMemory(
        category = com.example.data.model.MemoryCategory.FACT,
        key = k,
        value = v,
        source = "CHAT"
      )
    }

    if (planResult.steps.isEmpty()) {
      // 1. Exact offline deterministic math fast-path
      val mathResult = LocalMathHelper.tryExtractAndEvaluate(instruction)
      val finalReply = if (mathResult != null) {
        when (planResult.detectedLanguage) {
          com.example.data.model.DetectedLanguage.TAMIL -> "கணக்கு பதில்: ${mathResult.expression} = ${mathResult.formatted}"
          com.example.data.model.DetectedLanguage.THANGLISH -> "${mathResult.expression} oda exact answer: ${mathResult.formatted}"
          com.example.data.model.DetectedLanguage.ENGLISH -> "${mathResult.expression} = ${mathResult.formatted}"
        }
      } else {
        // 2. Optional private-LAN PC RISHI model enrichment (never calls external cloud APIs)
        localLlmBridge?.queryLocalServer(instruction)?.replyText ?: planResult.assistantReply
      }
      repository.addMessage(
        isFromUser = false,
        text = finalReply,
        language = planResult.detectedLanguage
      )
      return@withContext null to finalReply
    }

    // Resolve contacts & assign initial approval status
    val stepEntities = planResult.steps.mapIndexed { idx, draft ->
      val resolvedContact = resolveBestContact(draft.targetDisplay, memories)
      if (resolvedContact != null) {
        sessionContext = sessionContext.copy(lastContactName = resolvedContact.displayName)
      }
      if (draft.domain == TaskDomain.CALENDAR && draft.targetDisplay.isNotBlank()) {
        sessionContext = sessionContext.copy(lastEventTitle = draft.targetDisplay)
      }

      val needsApproval = draft.isSensitive || !settings.trustedLowRiskAutomations
      TaskStepEntity(
        taskId = 0L,
        orderIndex = idx,
        domain = draft.domain.name,
        title = draft.title,
        actionType = draft.actionType,
        targetDisplay = resolvedContact?.displayName ?: draft.targetDisplay,
        targetPhone = resolvedContact?.phoneNumber.orEmpty(),
        targetEmail = resolvedContact?.email.orEmpty(),
        messageBody = draft.messageBody,
        scheduledTimeMillis = draft.scheduledTimeMillis,
        extraPayload = draft.extraPayload,
        requiredPermission = draft.requiredPermission,
        isSensitive = draft.isSensitive,
        status = if (needsApproval) StepStatus.NEEDS_APPROVAL.name else StepStatus.APPROVED.name
      )
    }

    val initialOverall = if (stepEntities.any { it.status == StepStatus.NEEDS_APPROVAL.name }) {
      TaskOverallStatus.AWAITING_APPROVAL.name
    } else {
      TaskOverallStatus.PLANNED.name
    }

    val (taskId, persistedSteps) = repository.createTaskWithSteps(
      task = AgentTaskEntity(
        rawInstruction = instruction,
        detectedLanguage = planResult.detectedLanguage.name,
        planSummary = planResult.planSummary,
        overallStatus = initialOverall,
        requiresInternet = planResult.requiresInternet
      ),
      steps = stepEntities
    )

    // Auto-run approved non-sensitive steps sequentially until an approval gate is reached
    executeApprovedStepsSequentially(taskId, settings)

    val refreshedSteps = repository.getStepsForTask(taskId)
    val statusReport = buildHonestStatusReport(planResult.assistantReply, refreshedSteps)
    repository.addMessage(
      isFromUser = false,
      text = statusReport,
      language = planResult.detectedLanguage,
      linkedTaskId = taskId
    )
    taskId to statusReport
  }

  suspend fun approveAndExecuteStep(
    stepId: Long,
    editedTargetPhone: String? = null,
    editedTargetEmail: String? = null,
    editedBody: String? = null,
    settings: RishiUserSettings
  ) = withContext(Dispatchers.IO) {
    val step = repository.getStepById(stepId) ?: return@withContext
    val updated = step.copy(
      targetPhone = editedTargetPhone ?: step.targetPhone,
      targetEmail = editedTargetEmail ?: step.targetEmail,
      messageBody = editedBody ?: step.messageBody,
      status = StepStatus.APPROVED.name,
      errorReason = ""
    )
    repository.updateStep(updated)
    repository.logPrivacyEvent("Step Approved", "SECURITY", "User approved: ${updated.title}")
    executeSingleStep(updated, settings)
  }

  suspend fun skipStep(stepId: Long) = withContext(Dispatchers.IO) {
    val step = repository.getStepById(stepId) ?: return@withContext
    repository.updateStep(
      step.copy(
        status = StepStatus.SKIPPED.name,
        verificationMessage = "Skipped by user."
      )
    )
  }

  suspend fun retryStep(stepId: Long, settings: RishiUserSettings) = withContext(Dispatchers.IO) {
    val step = repository.getStepById(stepId) ?: return@withContext
    val reset = step.copy(status = StepStatus.APPROVED.name, errorReason = "")
    repository.updateStep(reset)
    executeSingleStep(reset, settings)
  }

  suspend fun executeApprovedStepsSequentially(taskId: Long, settings: RishiUserSettings) {
    val steps = repository.getStepsForTask(taskId)
    for (step in steps) {
      if (step.status == StepStatus.APPROVED.name) {
        executeSingleStep(step, settings)
      }
    }
  }

  private suspend fun executeSingleStep(step: TaskStepEntity, settings: RishiUserSettings) {
    repository.updateStep(step.copy(status = StepStatus.EXECUTING.name))

    val result: AdapterResult = try {
      when (step.actionType) {
      ActionTypes.CALENDAR_CREATE -> calendarAndReminders.createCalendarEvent(
        title = step.targetDisplay.ifBlank { "Meeting" },
        description = step.messageBody.ifBlank { "Created by RISHI AI" },
        startTimeMillis = step.scheduledTimeMillis ?: (System.currentTimeMillis() + 3600_000L)
      )
      ActionTypes.CALENDAR_LIST_TODAY -> calendarAndReminders.getTodayScheduleSummary().first
      ActionTypes.CALENDAR_DELETE -> calendarAndReminders.deleteCalendarEventByTitle(step.targetDisplay)
      ActionTypes.REMINDER_SCHEDULE -> {
        val trigger = step.scheduledTimeMillis ?: (System.currentTimeMillis() + 30 * 60_000L)
        repository.saveScheduledAction(
          com.example.data.local.entity.ScheduledActionEntity(
            title = step.targetDisplay,
            domain = TaskDomain.CALENDAR.name,
            payloadText = step.messageBody,
            triggerAtMillis = trigger
          )
        )
        calendarAndReminders.scheduleLocalReminder(
          title = "RISHI Reminder",
          body = step.targetDisplay,
          triggerAtMillis = trigger,
          requestCode = step.id.toInt()
        )
      }
      ActionTypes.WHATSAPP_SEND -> messagingAndEmail.composeWhatsAppMessage(
        phoneNumber = step.targetPhone.ifBlank { null },
        recipientName = step.targetDisplay,
        message = step.messageBody
      )
      ActionTypes.WHATSAPP_SUMMARY -> messagingAndEmail.summarizeMessagingNotifications(filterWhatsAppOnly = true)
      ActionTypes.WHATSAPP_SCHEDULE -> {
        val trigger = step.scheduledTimeMillis ?: (System.currentTimeMillis() + 30 * 60_000L)
        repository.saveScheduledAction(
          com.example.data.local.entity.ScheduledActionEntity(
            title = "WhatsApp to ${step.targetDisplay}",
            domain = TaskDomain.WHATSAPP.name,
            targetDisplay = step.targetDisplay,
            payloadText = step.messageBody,
            triggerAtMillis = trigger
          )
        )
        calendarAndReminders.scheduleLocalReminder(
          title = "Scheduled WhatsApp to ${step.targetDisplay}",
          body = "Tap to review & send: ${step.messageBody}",
          triggerAtMillis = trigger,
          requestCode = (step.id + 1000).toInt()
        )
      }
      ActionTypes.SMS_SEND -> messagingAndEmail.sendSms(
        phoneNumber = step.targetPhone.ifBlank { null },
        recipientName = step.targetDisplay,
        message = step.messageBody
      )
      ActionTypes.GMAIL_COMPOSE -> messagingAndEmail.composeGmail(
        recipientEmail = step.targetEmail.ifBlank { null },
        recipientName = step.targetDisplay,
        subject = step.extraPayload.ifBlank { "Meeting Details" },
        body = step.messageBody
      )
      ActionTypes.CALL_MAKE -> contactsAndCalls.placeCall(
        phoneOrName = step.targetDisplay,
        resolvedPhone = step.targetPhone.ifBlank { null },
        aiScriptToSpeak = step.messageBody.ifBlank { null }
      )
      ActionTypes.CALL_SCHEDULE -> {
        val trigger = step.scheduledTimeMillis ?: (System.currentTimeMillis() + 30 * 60_000L)
        repository.saveScheduledAction(
          com.example.data.local.entity.ScheduledActionEntity(
            title = "Call ${step.targetDisplay}",
            domain = TaskDomain.CALLS.name,
            targetDisplay = step.targetDisplay,
            triggerAtMillis = trigger
          )
        )
        calendarAndReminders.scheduleLocalReminder(
          title = "Scheduled Call Reminder",
          body = "Time to call ${step.targetDisplay}",
          triggerAtMillis = trigger,
          requestCode = (step.id + 2000).toInt()
        )
      }
      ActionTypes.CONTACT_LOOKUP -> {
        val matches = contactsAndCalls.lookupContacts(step.targetDisplay)
        if (!PermissionChecker.hasPermission(context, Manifest.permission.READ_CONTACTS)) {
          AdapterResult(false, false, "", "READ_CONTACTS permission is required to search contacts.")
        } else if (matches.isEmpty()) {
          AdapterResult(true, false, "Searched Contacts: no match found for \"${step.targetDisplay}\".")
        } else {
          val summary = matches.joinToString("; ") { "${it.displayName} (${it.phoneNumber ?: it.email ?: "no number"})" }
          AdapterResult(true, false, "Found ${matches.size} contact(s): $summary")
        }
      }
      ActionTypes.DRIVE_CREATE_NOTE -> filesAndDrive.createWorkspaceNote(step.targetDisplay, step.messageBody)
      ActionTypes.DRIVE_SUMMARIZE_DOC -> filesAndDrive.summarizeWorkspaceOrQuery(step.targetDisplay)
      ActionTypes.DRIVE_SHARE_FILE -> filesAndDrive.shareDocumentWithApproval(step.targetDisplay)
      ActionTypes.DRIVE_SEARCH -> {
        val docs = filesAndDrive.listWorkspaceDocuments(step.targetDisplay)
        if (docs.isNotEmpty()) {
          AdapterResult(true, false, "Found ${docs.size} workspace document(s): ${docs.joinToString { it.name }}")
        } else {
          filesAndDrive.openGoogleDriveApp()
        }
      }
      ActionTypes.SYSTEM_OPEN_APP -> systemAndWeb.openInstalledApp(step.targetDisplay)
      ActionTypes.SYSTEM_SET_ALARM -> {
        val parts = step.extraPayload.split(":")
        val h = parts.getOrNull(0)?.toIntOrNull() ?: 7
        val m = parts.getOrNull(1)?.toIntOrNull() ?: 0
        systemAndWeb.setAlarm(h, m, step.targetDisplay)
      }
      ActionTypes.SYSTEM_SET_TIMER -> {
        val secs = step.extraPayload.toIntOrNull() ?: 300
        systemAndWeb.setTimer(secs, step.targetDisplay)
      }
      ActionTypes.SYSTEM_DEVICE_INFO -> {
        val health = systemAndWeb.getSystemHealth()
        AdapterResult(
          success = true,
          userAssisted = false,
          verificationMessage = String.format(
            Locale.US,
            "Battery: %d%% (%s, %s) • Storage: %.1f GB free / %.1f GB • RAM: %.1f GB free / %.1f GB",
            health.batteryPercent,
            if (health.isCharging) "Charging" else "Discharging",
            health.batteryHealthLabel,
            health.freeStorageGb,
            health.totalStorageGb,
            health.ramAvailableGb,
            health.ramTotalGb
          )
        )
      }
      ActionTypes.SYSTEM_SETTINGS_SHORTCUT -> systemAndWeb.openSettingsShortcut(step.targetDisplay)
      ActionTypes.SYSTEM_NOTIFICATIONS_SUMMARY -> messagingAndEmail.summarizeMessagingNotifications(filterWhatsAppOnly = false)
      ActionTypes.WEB_SEARCH -> systemAndWeb.launchWebLookup(step.targetDisplay, settings.webAgentEnabled)
      ActionTypes.MEMORY_SAVE -> AdapterResult(
        success = true,
        userAssisted = false,
        verificationMessage = "Saved \"${step.targetDisplay} = ${step.messageBody}\" to local memory."
      )
      else -> AdapterResult(false, false, "", "Unsupported action type: ${step.actionType}")
    }
    } catch (t: Throwable) {
      AdapterResult(
        success = false,
        userAssisted = false,
        verificationMessage = "",
        errorMessage = t.message ?: "Unexpected device execution error (${t.javaClass.simpleName})."
      )
    }

    val newStatus = when {
      result.success && result.userAssisted -> StepStatus.USER_ASSISTED.name
      result.success -> StepStatus.VERIFIED.name
      else -> StepStatus.FAILED.name
    }

    repository.updateStep(
      step.copy(
        status = newStatus,
        verificationMessage = result.verificationMessage,
        errorReason = result.errorMessage
      )
    )
    repository.logPrivacyEvent(
      action = if (result.success) "Step Executed" else "Step Failed",
      category = step.domain,
      detail = "${step.title} → ${result.verificationMessage.ifBlank { result.errorMessage }}"
    )
  }

  private fun resolveBestContact(targetName: String, memories: List<MemoryItemEntity>): ContactMatch? {
    if (targetName.isBlank() || targetName == "Recipient") return null
    val aliased = memories.firstOrNull {
      it.memoryKey.equals(targetName, ignoreCase = true)
    }?.memoryValue ?: targetName

    return contactsAndCalls.lookupContacts(aliased).firstOrNull()
  }

  private fun buildHonestStatusReport(baseReply: String, steps: List<TaskStepEntity>): String {
    val completed = steps.count { it.status == StepStatus.VERIFIED.name }
    val assisted = steps.count { it.status == StepStatus.USER_ASSISTED.name }
    val pending = steps.count { it.status == StepStatus.NEEDS_APPROVAL.name }
    val failed = steps.count { it.status == StepStatus.FAILED.name }

    return buildString {
      append(baseReply)
      append("\n\nStatus: ")
      val parts = mutableListOf<String>()
      if (completed > 0) parts.add("$completed verified")
      if (assisted > 0) parts.add("$assisted handed off")
      if (pending > 0) parts.add("$pending awaiting approval")
      if (failed > 0) parts.add("$failed failed")
      append(parts.joinToString(" • ").ifEmpty { "Ready" })
    }
  }

  fun buildIntegrationCapabilities(settings: RishiUserSettings): List<IntegrationCapability> {
    return listOf(
      IntegrationCapability(
        id = "calls_contacts",
        title = "Calls & Contacts",
        domain = TaskDomain.CALLS,
        integrationMode = "Native Android APIs",
        isInstalledOrAvailable = true,
        permissionGranted = PermissionChecker.hasPermission(context, Manifest.permission.READ_CONTACTS),
        capabilities = listOf("Contacts lookup", "Approved outgoing calls", "Dialer fallback", "Scheduled call reminders", "Recent call log assistant"),
        limitationNote = "Incoming call screening requires user Call Log permission or Default Dialer role."
      ),
      IntegrationCapability(
        id = "whatsapp",
        title = "WhatsApp & Messaging",
        domain = TaskDomain.WHATSAPP,
        integrationMode = "Official Intents + Opt-in Listener",
        isInstalledOrAvailable = PermissionChecker.isPackageInstalled(context, "com.whatsapp") ||
          PermissionChecker.isPackageInstalled(context, "com.whatsapp.w4b"),
        permissionGranted = PermissionChecker.isNotificationListenerEnabled(context),
        capabilities = listOf("Pre-filled WhatsApp compose", "SMS send / compose", "Scheduled message reminder triggers", "Local notification digest"),
        limitationNote = "WhatsApp requires you to tap Send inside WhatsApp for security."
      ),
      IntegrationCapability(
        id = "gmail",
        title = "Gmail & Email",
        domain = TaskDomain.GMAIL,
        integrationMode = "No-OAuth Mailto / Send Intents",
        isInstalledOrAvailable = PermissionChecker.isPackageInstalled(context, "com.google.android.gm"),
        permissionGranted = true,
        capabilities = listOf("Compose & send drafts via Gmail", "Pre-fill subject, recipient & meeting body", "Notification digest when listener enabled"),
        limitationNote = "Inbox search/reading via Gmail REST API is disabled in No-OAuth Local Mode."
      ),
      IntegrationCapability(
        id = "drive_files",
        title = "Google Drive & Documents",
        domain = TaskDomain.DRIVE_FILES,
        integrationMode = "Storage Access Framework + Workspace",
        isInstalledOrAvailable = PermissionChecker.isPackageInstalled(context, "com.google.android.apps.docs"),
        permissionGranted = true,
        capabilities = listOf("Import Drive/device files via SAF", "Offline text summarization", "Create & organize local notes", "Approved FileProvider sharing"),
        limitationNote = "Cloud Drive folder APIs are disabled in No-OAuth mode; SAF accesses any provider cleanly."
      ),
      IntegrationCapability(
        id = "calendar",
        title = "Calendar & Reminders",
        domain = TaskDomain.CALENDAR,
        integrationMode = "CalendarContract + AlarmManager",
        isInstalledOrAvailable = true,
        permissionGranted = PermissionChecker.hasPermission(context, Manifest.permission.WRITE_CALENDAR),
        capabilities = listOf("Create & verify events", "Daily schedule summaries", "Delete matching events with approval", "Local alarm notifications"),
        limitationNote = "Falls back to Calendar Intent compose if Calendar permission is skipped."
      ),
      IntegrationCapability(
        id = "system",
        title = "Android System Controls",
        domain = TaskDomain.SYSTEM,
        integrationMode = "Native System Services",
        isInstalledOrAvailable = true,
        permissionGranted = true,
        capabilities = listOf("Battery, RAM & Storage telemetry", "Alarms & Timers", "Open installed apps", "Settings shortcuts"),
        limitationNote = "Hardware toggles like Wi-Fi open the official Android Settings panel on Android 14."
      ),
      IntegrationCapability(
        id = "web_agent",
        title = "Web Research Agent",
        domain = TaskDomain.WEB_AGENT,
        integrationMode = if (settings.webAgentEnabled) "Browser Intent Active" else "Locked (Offline-Only)",
        isInstalledOrAvailable = settings.webAgentEnabled,
        permissionGranted = settings.webAgentEnabled,
        capabilities = listOf("Web search handoff", "Service comparison lookup", "Supervised web workflows"),
        limitationNote = "Disabled by default to guarantee 100% offline privacy until toggled ON in Settings."
      )
    )
  }
}
