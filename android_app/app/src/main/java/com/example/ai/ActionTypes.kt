package com.example.ai

import com.example.data.model.DetectedLanguage
import com.example.data.model.TaskDomain

object ActionTypes {
  const val CALENDAR_CREATE = "CALENDAR_CREATE"
  const val CALENDAR_LIST_TODAY = "CALENDAR_LIST_TODAY"
  const val CALENDAR_DELETE = "CALENDAR_DELETE"
  const val REMINDER_SCHEDULE = "REMINDER_SCHEDULE"

  const val WHATSAPP_SEND = "WHATSAPP_SEND"
  const val WHATSAPP_SUMMARY = "WHATSAPP_SUMMARY"
  const val WHATSAPP_SCHEDULE = "WHATSAPP_SCHEDULE"

  const val SMS_SEND = "SMS_SEND"
  const val GMAIL_COMPOSE = "GMAIL_COMPOSE"

  const val CALL_MAKE = "CALL_MAKE"
  const val CALL_SCHEDULE = "CALL_SCHEDULE"
  const val CONTACT_LOOKUP = "CONTACT_LOOKUP"

  const val DRIVE_SEARCH = "DRIVE_SEARCH"
  const val DRIVE_CREATE_NOTE = "DRIVE_CREATE_NOTE"
  const val DRIVE_SUMMARIZE_DOC = "DRIVE_SUMMARIZE_DOC"
  const val DRIVE_SHARE_FILE = "DRIVE_SHARE_FILE"

  const val SYSTEM_OPEN_APP = "SYSTEM_OPEN_APP"
  const val SYSTEM_SET_ALARM = "SYSTEM_SET_ALARM"
  const val SYSTEM_SET_TIMER = "SYSTEM_SET_TIMER"
  const val SYSTEM_DEVICE_INFO = "SYSTEM_DEVICE_INFO"
  const val SYSTEM_SETTINGS_SHORTCUT = "SYSTEM_SETTINGS_SHORTCUT"
  const val SYSTEM_NOTIFICATIONS_SUMMARY = "SYSTEM_NOTIFICATIONS_SUMMARY"

  const val WEB_SEARCH = "WEB_SEARCH"
  const val MEMORY_SAVE = "MEMORY_SAVE"
  const val MEMORY_LIST = "MEMORY_LIST"
  const val GENERAL_HELP = "GENERAL_HELP"
}

data class PlannedStepDraft(
  val domain: TaskDomain,
  val title: String,
  val actionType: String,
  val targetDisplay: String = "",
  val targetPhone: String = "",
  val targetEmail: String = "",
  val messageBody: String = "",
  val scheduledTimeMillis: Long? = null,
  val extraPayload: String = "",
  val requiredPermission: String = "",
  val isSensitive: Boolean
)

data class NluPlanResult(
  val detectedLanguage: DetectedLanguage,
  val planSummary: String,
  val assistantReply: String,
  val requiresInternet: Boolean,
  val steps: List<PlannedStepDraft>,
  val extractedMemoryFact: Pair<String, String>? = null
)

data class ConversationContextSnapshot(
  val lastContactName: String? = null,
  val lastEventTitle: String? = null,
  val lastEventTimeText: String? = null
)
