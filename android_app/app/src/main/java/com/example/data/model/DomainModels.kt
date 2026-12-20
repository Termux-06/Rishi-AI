package com.example.data.model

enum class DetectedLanguage(val badge: String, val displayName: String) {
  ENGLISH("EN", "English"),
  TAMIL("TA", "தமிழ்"),
  THANGLISH("TH", "Thanglish")
}

enum class LanguagePreference(val label: String) {
  AUTO("Auto-Detect (EN / TA / Thanglish)"),
  ENGLISH("English Primary"),
  TAMIL("Tamil (தமிழ்)"),
  THANGLISH("Thanglish")
}

enum class TaskDomain(val label: String) {
  CALENDAR("Calendar & Reminders"),
  WHATSAPP("WhatsApp & Messaging"),
  GMAIL("Gmail & Email"),
  CALLS("Calls & Contacts"),
  SMS("SMS Messaging"),
  DRIVE_FILES("Drive & Documents"),
  SYSTEM("Android System"),
  WEB_AGENT("Web Agent"),
  MEMORY("Local Memory"),
  GENERAL("Assistant")
}

enum class StepStatus(val label: String) {
  PENDING("Pending"),
  NEEDS_APPROVAL("Awaiting Approval"),
  APPROVED("Approved"),
  EXECUTING("Executing"),
  VERIFIED("Completed & Verified"),
  USER_ASSISTED("User-Assisted Handoff"),
  FAILED("Failed"),
  SKIPPED("Skipped")
}

enum class TaskOverallStatus(val label: String) {
  PLANNED("Planned"),
  AWAITING_APPROVAL("Needs Approval"),
  RUNNING("In Progress"),
  COMPLETED("Completed"),
  PARTIAL("Partially Completed"),
  FAILED("Failed")
}

enum class MemoryCategory(val label: String) {
  CONTACT_ALIAS("Contact Alias"),
  PREFERENCE("Preference"),
  FACT("Personal Fact"),
  ROUTINE("Routine")
}

enum class AiOrbState(val label: String, val hint: String) {
  IDLE("Ready to assist", "Tap the orb to speak or type below"),
  LISTENING("Listening...", "Speak in English, தமிழ், or Thanglish"),
  THINKING("Planning & Analyzing...", "Building your offline execution plan"),
  SPEAKING("Speaking...", "Tap orb to stop voice playback")
}

enum class AiModelProfile(val label: String, val description: String) {
  BALANCED("RISHI Neural Core v2 (Balanced)", "Full Tamil, English & Thanglish NLU + Memory Recall"),
  FAST("RISHI Nano Parser (Fast)", "Ultra-low latency direct command routing"),
  VERBOSE("RISHI Conversational Pro", "Detailed bilingual explanations & step summaries")
}

data class ThemePaletteOverride(
  val logoUri: String? = null,
  val primaryHex: Long? = null,
  val secondaryHex: Long? = null,
  val tertiaryHex: Long? = null
)

data class ContactMatch(
  val id: String,
  val displayName: String,
  val phoneNumber: String?,
  val email: String?
)

data class CallLogEntry(
  val id: String,
  val number: String,
  val displayName: String,
  val callType: String, // INCOMING, OUTGOING, MISSED, REJECTED
  val isUnknown: Boolean,
  val durationSeconds: Int,
  val timestampMillis: Long
)

data class SystemHealthSnapshot(
  val batteryPercent: Int,
  val isCharging: Boolean,
  val batteryHealthLabel: String,
  val freeStorageGb: Double,
  val totalStorageGb: Double,
  val ramTotalGb: Double,
  val ramAvailableGb: Double,
  val deviceModel: String,
  val androidVersion: String
)

data class CapturedNotificationItem(
  val id: String,
  val packageName: String,
  val appLabel: String,
  val title: String,
  val body: String,
  val timestampMillis: Long,
  val isMessagingApp: Boolean
)

data class LocalDocumentItem(
  val name: String,
  val path: String,
  val sizeBytes: Long,
  val lastModifiedMillis: Long,
  val summaryPreview: String
)

data class IntegrationCapability(
  val id: String,
  val title: String,
  val domain: TaskDomain,
  val integrationMode: String,
  val isInstalledOrAvailable: Boolean,
  val permissionGranted: Boolean,
  val capabilities: List<String>,
  val limitationNote: String
)
