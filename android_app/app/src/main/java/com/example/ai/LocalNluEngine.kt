package com.example.ai

import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MemoryItemEntity
import com.example.data.model.DetectedLanguage
import com.example.data.model.LanguagePreference
import com.example.data.model.TaskDomain
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class LocalNluEngine {

  private val thanglishMarkers = setOf(
    "pannu", "pannunga", "anuppu", "anuppunga", "vai", "vainga", "sollu", "sollunga",
    "kaattu", "kaattunga", "eduthu", "podu", "podunga", "naalaikku", "nalaikku",
    "innaikku", "iniku", "kalai", "maalai", "iravu", "mani", "nimisham",
    "vanakkam", "epdi", "apram", "appuram", "kitta", "kooda", "la", "ku",
    "theriyuma", "irukka", "venum", "poga", "kelu", "pesu", "pesunga", "marakkama"
  )

  private val tamilKeywordMap = mapOf(
    "நாளைக்கு" to "tomorrow",
    "நாளை" to "tomorrow",
    "இன்று" to "today",
    "இன்னைக்கு" to "today",
    "காலை" to "morning",
    "மாலை" to "evening",
    "இரவு" to "night",
    "மணி" to "am_or_oclock",
    "நிமிடம்" to "minutes",
    "நிமிஷம்" to "minutes",
    "மீட்டிங்" to "meeting",
    "சந்திப்பு" to "meeting",
    "கால்" to "call",
    "அழைப்பு" to "call",
    "அனுப்பு" to "send",
    "வாட்ஸ்அப்" to "whatsapp",
    "ஜிமெயில்" to "gmail",
    "மெயில்" to "email",
    "அலாரம்" to "alarm",
    "டைமர்" to "timer",
    "பேட்டரி" to "battery",
    "ஸ்டோரேஜ்" to "storage",
    "சேமிப்பகம்" to "storage",
    "நினைவூட்டல்" to "reminder",
    "நினைவுபடுத்து" to "reminder",
    "திற" to "open",
    "தேடு" to "search",
    "சுருக்கம்" to "summarize",
    "வணக்கம்" to "hello",
    "நன்றி" to "thanks",
    "அப்புறம்" to "then",
    "செய்தி" to "message",
    "கோப்பு" to "file",
    "டிரைவ்" to "drive"
  )

  fun detectLanguage(input: String, preference: LanguagePreference = LanguagePreference.AUTO): DetectedLanguage {
    if (preference == LanguagePreference.ENGLISH) return DetectedLanguage.ENGLISH
    if (preference == LanguagePreference.TAMIL) return DetectedLanguage.TAMIL
    if (preference == LanguagePreference.THANGLISH) return DetectedLanguage.THANGLISH

    val hasTamilScript = input.any { it in '\u0B80'..'\u0BFF' }
    if (hasTamilScript) return DetectedLanguage.TAMIL

    val lowerTokens = input.lowercase(Locale.ROOT)
      .replace(Regex("[^a-z0-9\\s-]"), " ")
      .split(Regex("\\s+"))
      .filter { it.isNotBlank() }

    val hasThanglishWord = lowerTokens.any { token ->
      token in thanglishMarkers ||
        token.endsWith("-ku") || token.endsWith("-la") || token.endsWith("-kitta") ||
        token.endsWith("-oda")
    }
    return if (hasThanglishWord) DetectedLanguage.THANGLISH else DetectedLanguage.ENGLISH
  }

  fun plan(
    rawInput: String,
    memories: List<MemoryItemEntity> = emptyList(),
    recentMessages: List<ConversationEntity> = emptyList(),
    context: ConversationContextSnapshot = ConversationContextSnapshot(),
    preference: LanguagePreference = LanguagePreference.AUTO,
    userName: String = "",
    nowMillis: Long = System.currentTimeMillis()
  ): NluPlanResult {
    val trimmed = rawInput.trim()
    val detectedLang = detectLanguage(trimmed, preference)
    val callName = userName.trim().ifBlank { "Friend" }

    if (trimmed.isBlank()) {
      return NluPlanResult(
        detectedLanguage = detectedLang,
        planSummary = "No instruction provided",
        assistantReply = replyFor(
          detectedLang,
          "$callName, please tell me what task you'd like me to plan.",
          "$callName, நீங்கள் செய்ய விரும்பும் பணியைச் சொல்லுங்கள்.",
          "$callName, enna task pannanum nu sollunga."
        ),
        requiresInternet = false,
        steps = emptyList()
      )
    }

    // Check greetings / conversational help first if no action verbs
    if (isPureGreeting(trimmed)) {
      return NluPlanResult(
        detectedLanguage = detectedLang,
        planSummary = "Greeting & capabilities overview",
        assistantReply = replyFor(
          detectedLang,
          "Hello $callName! I'm RISHI AI, running 100% locally on your device. Try: \"Tomorrow 10 AM meeting schedule, WhatsApp Karthik, and email details\" or ask about battery, alarms, contacts, or local notes.",
          "வணக்கம் $callName! நான் RISHI AI — உங்கள் சாதனத்திலேயே முழுமையாக ஆஃப்லைனில் இயங்குகிறேன். மீட்டிங், வாட்ஸ்அப், கால், அலாரம் அல்லது பேட்டரி நிலவரம் பற்றி கேளுங்கள்.",
          "Vanakkam $callName! Naan RISHI AI — 100% offline-la unga phone-la work aaguren. Meeting schedule pannu, Karthik-ku WhatsApp anuppu, alarm vai, illa battery check pannu nu sollunga!"
        ),
        requiresInternet = false,
        steps = emptyList()
      )
    }

    // Check explicit memory save ("Remember that ...", "Note panniko ...", "My brother is Karthik")
    val memoryExtract = extractMemoryInstruction(trimmed)
    if (memoryExtract != null) {
      val (memKey, memVal) = memoryExtract
      val step = PlannedStepDraft(
        domain = TaskDomain.MEMORY,
        title = "Save local memory: $memKey → $memVal",
        actionType = ActionTypes.MEMORY_SAVE,
        targetDisplay = memKey,
        messageBody = memVal,
        isSensitive = false
      )
      return NluPlanResult(
        detectedLanguage = detectedLang,
        planSummary = "Store 1 local memory item",
        assistantReply = replyFor(
          detectedLang,
          "Got it, $callName. I'll remember \"$memKey = $memVal\" locally on your device.",
          "புரிந்தது $callName. \"$memKey = $memVal\" என்பதை உங்கள் சாதனத்தில் சேமிக்கிறேன்.",
          "Seri $callName, \"$memKey = $memVal\" nu local memory-la save panniduren."
        ),
        requiresInternet = false,
        steps = listOf(step),
        extractedMemoryFact = memKey to memVal
      )
    }

    // Check memory / previous conversation recall queries
    val recallReply = tryAnswerMemoryRecall(trimmed, memories, recentMessages, detectedLang, callName)
    if (recallReply != null) {
      return NluPlanResult(
        detectedLanguage = detectedLang,
        planSummary = "Recalled from local memory & chat history",
        assistantReply = recallReply,
        requiresInternet = false,
        steps = emptyList()
      )
    }

    val clauses = splitClauses(trimmed)
    val aliasMap = memories.associate { it.memoryKey.lowercase(Locale.ROOT) to it.memoryValue }

    var sharedEventSummary: String? = context.lastEventTitle
    var sharedEventTimeMillis: Long? = null
    var sharedTimeLabel: String? = context.lastEventTimeText
    var sharedContact: String? = context.lastContactName

    val steps = mutableListOf<PlannedStepDraft>()
    var requiresInternet = false

    for (clause in clauses) {
      val normalized = normalizeText(clause)
      val parsedTime = parseDateTime(normalized, nowMillis)
      if (parsedTime != null) {
        sharedEventTimeMillis = parsedTime.first
        sharedTimeLabel = parsedTime.second
      }

      val extractedName = extractContactName(clause, aliasMap) ?: sharedContact
      if (extractedName != null) {
        sharedContact = extractedName
      }

      val step = classifyClause(
        rawClause = clause,
        normalized = normalized,
        resolvedContact = extractedName,
        resolvedTimeMillis = parsedTime?.first ?: sharedEventTimeMillis,
        resolvedTimeLabel = parsedTime?.second ?: sharedTimeLabel,
        sharedEventSummary = sharedEventSummary
      )

      if (step != null) {
        if (step.domain == TaskDomain.CALENDAR && step.title.isNotBlank()) {
          sharedEventSummary = step.targetDisplay.ifBlank { "Meeting" }
        }
        if (step.domain == TaskDomain.WEB_AGENT) {
          requiresInternet = true
        }
        val isDuplicateDeviceInfo = step.actionType == ActionTypes.SYSTEM_DEVICE_INFO &&
          steps.any { it.actionType == ActionTypes.SYSTEM_DEVICE_INFO }
        if (!isDuplicateDeviceInfo) {
          steps.add(step)
        }
      }
    }

    if (steps.isEmpty()) {
      return NluPlanResult(
        detectedLanguage = detectedLang,
        planSummary = "No actionable device intent recognized",
        assistantReply = replyFor(
          detectedLang,
          "I couldn't map that to a device action yet. Try specifying Calendar, WhatsApp, Gmail, Call, SMS, Alarm, Battery, App launch, or Web search.",
          "இதை எந்தச் செயலாக மாற்றுவது என்று தெளிவாக இல்லை. காலண்டர், வாட்ஸ்அப், கால், அலாரம், பேட்டரி அல்லது கோப்பு தேடல் எனக் குறிப்பிடுங்கள்.",
          "Idha enna action-a pannanum nu konjam clear-a sollunga (Calendar, WhatsApp, Gmail, Call, Alarm, Battery, illa App open)."
        ),
        requiresInternet = false,
        steps = emptyList()
      )
    }

    val sensitiveCount = steps.count { it.isSensitive }
    val summary = "${steps.size} step(s) planned" +
      if (sensitiveCount > 0) " • $sensitiveCount need approval" else " • ready to execute"

    val reply = when (detectedLang) {
      DetectedLanguage.ENGLISH -> buildString {
        append("$callName, I prepared a ${steps.size}-step execution plan: ")
        append(steps.joinToString(" → ") { it.title })
        if (sensitiveCount > 0) {
          append(". Please review and approve the sensitive step(s) below before I send or call anything.")
        }
      }
      DetectedLanguage.TAMIL -> buildString {
        append("$callName, ${steps.size} படிநிலைத் திட்டம் தயார்: ")
        append(steps.joinToString(" → ") { it.title })
        if (sensitiveCount > 0) {
          append(". முக்கியமான செயல்களை இயக்கும் முன் உங்கள் அனுமதியைத் தாருங்கள்.")
        }
      }
      DetectedLanguage.THANGLISH -> buildString {
        append("$callName, ${steps.size} step plan ready pannitten: ")
        append(steps.joinToString(" → ") { it.title })
        if (sensitiveCount > 0) {
          append(". Message/Email/Call send pannum munnaadi approval kudunga.")
        }
      }
    }

    return NluPlanResult(
      detectedLanguage = detectedLang,
      planSummary = summary,
      assistantReply = reply,
      requiresInternet = requiresInternet,
      steps = steps
    )
  }

  private fun normalizeText(input: String): String {
    var text = input.lowercase(Locale.ROOT)
    tamilKeywordMap.forEach { (ta, en) ->
      if (text.contains(ta)) {
        text = text.replace(ta, " $en ")
      }
    }
    return text
      .replace("naalaikku", "tomorrow")
      .replace("nalaikku", "tomorrow")
      .replace("innaikku", "today")
      .replace("iniku", "today")
      .replace("naalannikku", "day after tomorrow")
      .replace("kalai", "morning")
      .replace("maalai", "evening")
      .replace("iravu", "night")
      .replace("nimisham", "minutes")
      .replace("mani", "oclock")
      .replace(Regex("\\s+"), " ")
      .trim()
  }

  private fun splitClauses(input: String): List<String> {
    val primary = input
      .split(Regex("[.\\n;]+"))
      .flatMap { segment ->
        segment.split(Regex("(?i)\\b(?:and then|then|apram|appuram|அப்புறம்)\\b"))
      }
      .map { it.trim().trimEnd(',') }
      .filter { it.isNotBlank() }

    // Also split on ", " or " and " when both sides contain distinct domain keywords
    val refined = mutableListOf<String>()
    for (part in primary) {
      val commaSplit = part.split(Regex(",\\s+|\\s+(?i)and\\s+"))
      val isCallSpeechSentence = commaSplit.size == 2 &&
        Regex("(?i)\\b(call|dial|phone)\\b").containsMatchIn(commaSplit[0]) &&
        Regex("(?i)^(?:tell|say|ask|inform|let\\s+\\w+\\s+know)\\b").containsMatchIn(commaSplit[1].trim())
      if (!isCallSpeechSentence && commaSplit.size > 1 && commaSplit.count { containsActionDomainCue(normalizeText(it)) } >= 2) {
        refined.addAll(commaSplit.map { it.trim() }.filter { it.isNotBlank() })
      } else {
        refined.add(part)
      }
    }
    return refined
  }

  private fun containsActionDomainCue(norm: String): Boolean {
    val cues = listOf(
      "schedule", "meeting", "calendar", "event", "reminder", "whatsapp", "gmail", "email",
      "mail", "sms", "call", "dial", "alarm", "timer", "battery", "storage", "open",
      "launch", "search", "drive", "file", "summarize", "share", "settings", "notification",
      "pannu", "anuppu", "vai", "kaattu", "podu"
    )
    return cues.any { norm.contains(it) }
  }

  private fun classifyClause(
    rawClause: String,
    normalized: String,
    resolvedContact: String?,
    resolvedTimeMillis: Long?,
    resolvedTimeLabel: String?,
    sharedEventSummary: String?
  ): PlannedStepDraft? {
    val contactLabel = resolvedContact ?: "Recipient"

    // 1. WhatsApp / Messaging
    if (normalized.contains("whatsapp") || normalized.contains("wa ")) {
      return when {
        normalized.contains("summar") || normalized.contains("read") || normalized.contains("padichu") ->
          PlannedStepDraft(
            domain = TaskDomain.WHATSAPP,
            title = "Summarize recent WhatsApp notifications",
            actionType = ActionTypes.WHATSAPP_SUMMARY,
            targetDisplay = resolvedContact ?: "All WhatsApp chats",
            isSensitive = false
          )
        normalized.contains("schedule") && resolvedTimeMillis != null ->
          PlannedStepDraft(
            domain = TaskDomain.WHATSAPP,
            title = "Schedule WhatsApp reminder for $contactLabel (${resolvedTimeLabel ?: "soon"})",
            actionType = ActionTypes.WHATSAPP_SCHEDULE,
            targetDisplay = contactLabel,
            messageBody = buildContextualMessage(rawClause, sharedEventSummary, resolvedTimeLabel),
            scheduledTimeMillis = resolvedTimeMillis,
            isSensitive = true
          )
        else ->
          PlannedStepDraft(
            domain = TaskDomain.WHATSAPP,
            title = "Compose WhatsApp message to $contactLabel",
            actionType = ActionTypes.WHATSAPP_SEND,
            targetDisplay = contactLabel,
            messageBody = buildContextualMessage(rawClause, sharedEventSummary, resolvedTimeLabel),
            requiredPermission = "android.permission.READ_CONTACTS",
            isSensitive = true
          )
      }
    }

    // 2. Gmail / Email
    if (normalized.contains("gmail") || normalized.contains("email") || normalized.contains("e-mail") || normalized.contains("mail")) {
      return PlannedStepDraft(
        domain = TaskDomain.GMAIL,
        title = "Compose Gmail to $contactLabel",
        actionType = ActionTypes.GMAIL_COMPOSE,
        targetDisplay = contactLabel,
        extraPayload = sharedEventSummary ?: "Meeting Details",
        messageBody = buildContextualEmailBody(rawClause, sharedEventSummary, resolvedTimeLabel, resolvedContact),
        requiredPermission = "android.permission.READ_CONTACTS",
        isSensitive = true
      )
    }

    // 3. Calendar & Reminders
    if (normalized.contains("delete") && (normalized.contains("meeting") || normalized.contains("event") || normalized.contains("calendar"))) {
      return PlannedStepDraft(
        domain = TaskDomain.CALENDAR,
        title = "Delete calendar event",
        actionType = ActionTypes.CALENDAR_DELETE,
        targetDisplay = extractEventTitle(rawClause),
        requiredPermission = "android.permission.WRITE_CALENDAR",
        isSensitive = true
      )
    }

    if (normalized.contains("today") && (normalized.contains("schedule") || normalized.contains("summary") || normalized.contains("calendar") || normalized.contains("meeting"))) {
      if (!normalized.contains("add") && !normalized.contains("create") && !normalized.contains("set") && !normalized.contains("pannu") && !normalized.contains("book")) {
        return PlannedStepDraft(
          domain = TaskDomain.CALENDAR,
          title = "Summarize today's calendar schedule",
          actionType = ActionTypes.CALENDAR_LIST_TODAY,
          requiredPermission = "android.permission.READ_CALENDAR",
          isSensitive = false
        )
      }
    }

    val isCallSpeechClause = (normalized.contains("call") || normalized.contains("dial") || normalized.contains("phone pannu")) &&
      !normalized.contains("schedule") && !normalized.contains("calendar") &&
      extractAiCallSpeech(rawClause, contactLabel).isNotBlank()

    if (!isCallSpeechClause && (normalized.contains("meeting") || normalized.contains("calendar") || normalized.contains("schedule") || normalized.contains("event"))) {
      val eventTitle = extractEventTitle(rawClause)
      val whenMillis = resolvedTimeMillis ?: defaultTomorrowTenAm()
      val whenLabel = resolvedTimeLabel ?: formatShortDateTime(whenMillis)
      return PlannedStepDraft(
        domain = TaskDomain.CALENDAR,
        title = "Schedule \"$eventTitle\" ($whenLabel)",
        actionType = ActionTypes.CALENDAR_CREATE,
        targetDisplay = eventTitle,
        scheduledTimeMillis = whenMillis,
        messageBody = "Scheduled via RISHI AI",
        requiredPermission = "android.permission.WRITE_CALENDAR",
        isSensitive = false
      )
    }

    if (normalized.contains("remind") || normalized.contains("reminder")) {
      val whenMillis = resolvedTimeMillis ?: (System.currentTimeMillis() + 30 * 60_000L)
      val whenLabel = resolvedTimeLabel ?: formatShortDateTime(whenMillis)
      val reminderTitle = extractReminderTitle(rawClause)
      return PlannedStepDraft(
        domain = TaskDomain.CALENDAR,
        title = "Set local reminder: \"$reminderTitle\" ($whenLabel)",
        actionType = ActionTypes.REMINDER_SCHEDULE,
        targetDisplay = reminderTitle,
        scheduledTimeMillis = whenMillis,
        messageBody = reminderTitle,
        requiredPermission = "android.permission.POST_NOTIFICATIONS",
        isSensitive = false
      )
    }

    // 4. SMS
    if (normalized.contains("sms") || normalized.contains("text message")) {
      return PlannedStepDraft(
        domain = TaskDomain.SMS,
        title = "Send SMS to $contactLabel",
        actionType = ActionTypes.SMS_SEND,
        targetDisplay = contactLabel,
        messageBody = buildContextualMessage(rawClause, sharedEventSummary, resolvedTimeLabel),
        requiredPermission = "android.permission.SEND_SMS",
        isSensitive = true
      )
    }

    // 5. Calls & Contacts
    if (normalized.contains("call") || normalized.contains("dial") || normalized.contains("phone pannu") || normalized.contains("pesu")) {
      val callScript = extractAiCallSpeech(rawClause, contactLabel)
      return if (callScript.isBlank() && resolvedTimeMillis != null && (normalized.contains("schedule") || normalized.contains("later") || normalized.contains("tomorrow") || normalized.contains("at "))) {
        PlannedStepDraft(
          domain = TaskDomain.CALLS,
          title = "Schedule call reminder for $contactLabel (${resolvedTimeLabel ?: ""})".trim(),
          actionType = ActionTypes.CALL_SCHEDULE,
          targetDisplay = contactLabel,
          scheduledTimeMillis = resolvedTimeMillis,
          requiredPermission = "android.permission.POST_NOTIFICATIONS",
          isSensitive = false
        )
      } else {
        PlannedStepDraft(
          domain = TaskDomain.CALLS,
          title = if (callScript.isNotBlank()) "AI Call $contactLabel & speak message" else "Call $contactLabel",
          actionType = ActionTypes.CALL_MAKE,
          targetDisplay = contactLabel,
          messageBody = callScript,
          requiredPermission = "android.permission.CALL_PHONE",
          isSensitive = true
        )
      }
    }

    if (normalized.contains("contact") || normalized.contains("number") || normalized.contains("lookup")) {
      return PlannedStepDraft(
        domain = TaskDomain.CALLS,
        title = "Lookup contact: ${resolvedContact ?: extractSearchTopic(rawClause)}",
        actionType = ActionTypes.CONTACT_LOOKUP,
        targetDisplay = resolvedContact ?: extractSearchTopic(rawClause),
        requiredPermission = "android.permission.READ_CONTACTS",
        isSensitive = false
      )
    }

    // 6. Alarms & Timers
    if (normalized.contains("alarm")) {
      val targetTime = resolvedTimeMillis ?: defaultTomorrowSevenAm()
      val cal = Calendar.getInstance().apply { timeInMillis = targetTime }
      val hour = cal.get(Calendar.HOUR_OF_DAY)
      val min = cal.get(Calendar.MINUTE)
      return PlannedStepDraft(
        domain = TaskDomain.SYSTEM,
        title = "Set alarm for ${String.format(Locale.US, "%02d:%02d", hour, min)}",
        actionType = ActionTypes.SYSTEM_SET_ALARM,
        targetDisplay = "RISHI Alarm",
        scheduledTimeMillis = targetTime,
        extraPayload = "$hour:$min",
        isSensitive = false
      )
    }

    if (normalized.contains("timer")) {
      val seconds = extractDurationSeconds(normalized) ?: 300
      val mins = seconds / 60
      val label = if (mins > 0) "${mins}m" else "${seconds}s"
      return PlannedStepDraft(
        domain = TaskDomain.SYSTEM,
        title = "Set timer for $label",
        actionType = ActionTypes.SYSTEM_SET_TIMER,
        targetDisplay = "RISHI Timer",
        extraPayload = seconds.toString(),
        isSensitive = false
      )
    }

    // 7. Battery / Storage / System Diagnostics
    if (normalized.contains("battery") || normalized.contains("storage") || normalized.contains("ram") || normalized.contains("device info") || normalized.contains("space")) {
      return PlannedStepDraft(
        domain = TaskDomain.SYSTEM,
        title = "Inspect battery, RAM & storage health",
        actionType = ActionTypes.SYSTEM_DEVICE_INFO,
        isSensitive = false
      )
    }

    if (normalized.contains("notification") && (normalized.contains("read") || normalized.contains("summary") || normalized.contains("check") || normalized.contains("show") || normalized.contains("kaattu"))) {
      return PlannedStepDraft(
        domain = TaskDomain.SYSTEM,
        title = "Summarize recent notifications",
        actionType = ActionTypes.SYSTEM_NOTIFICATIONS_SUMMARY,
        isSensitive = false
      )
    }

    if (normalized.contains("wifi") || normalized.contains("bluetooth") || normalized.contains("settings")) {
      val target = when {
        normalized.contains("wifi") -> "WIFI"
        normalized.contains("bluetooth") -> "BLUETOOTH"
        else -> "SETTINGS"
      }
      return PlannedStepDraft(
        domain = TaskDomain.SYSTEM,
        title = "Open $target settings",
        actionType = ActionTypes.SYSTEM_SETTINGS_SHORTCUT,
        targetDisplay = target,
        isSensitive = false
      )
    }

    // 8. Drive / Documents
    if (normalized.contains("share") && (normalized.contains("file") || normalized.contains("doc") || normalized.contains("pdf"))) {
      return PlannedStepDraft(
        domain = TaskDomain.DRIVE_FILES,
        title = "Share local document via system sheet",
        actionType = ActionTypes.DRIVE_SHARE_FILE,
        targetDisplay = extractSearchTopic(rawClause),
        isSensitive = true
      )
    }

    if (normalized.contains("summar") && (normalized.contains("doc") || normalized.contains("file") || normalized.contains("note") || normalized.contains("text"))) {
      return PlannedStepDraft(
        domain = TaskDomain.DRIVE_FILES,
        title = "Summarize local workspace document",
        actionType = ActionTypes.DRIVE_SUMMARIZE_DOC,
        targetDisplay = extractSearchTopic(rawClause),
        isSensitive = false
      )
    }

    if (normalized.contains("create note") || normalized.contains("save file") || normalized.contains("create file") || normalized.contains("create folder")) {
      val name = extractSearchTopic(rawClause).ifBlank { "rishi_note.txt" }
      return PlannedStepDraft(
        domain = TaskDomain.DRIVE_FILES,
        title = "Create workspace document: $name",
        actionType = ActionTypes.DRIVE_CREATE_NOTE,
        targetDisplay = name,
        messageBody = rawClause,
        isSensitive = false
      )
    }

    if (normalized.contains("drive") || normalized.contains("file") || normalized.contains("document")) {
      return PlannedStepDraft(
        domain = TaskDomain.DRIVE_FILES,
        title = "Search local workspace & Drive files",
        actionType = ActionTypes.DRIVE_SEARCH,
        targetDisplay = extractSearchTopic(rawClause),
        isSensitive = false
      )
    }

    // 9. Open App
    if (normalized.contains("open ") || normalized.contains("launch ") || normalized.endsWith(" open") || normalized.contains("open pannu")) {
      val appTarget = extractAppName(rawClause)
      return PlannedStepDraft(
        domain = TaskDomain.SYSTEM,
        title = "Open $appTarget",
        actionType = ActionTypes.SYSTEM_OPEN_APP,
        targetDisplay = appTarget,
        isSensitive = false
      )
    }

    // 10. Web Agent (Opt-in)
    if (normalized.contains("search") || normalized.contains("google") || normalized.contains("research") || normalized.contains("compare") || normalized.contains("price") || normalized.contains("weather") || normalized.contains("news") || normalized.contains("book")) {
      val query = extractSearchTopic(rawClause).ifBlank { rawClause }
      val isBooking = normalized.contains("book") || normalized.contains("buy") || normalized.contains("order")
      return PlannedStepDraft(
        domain = TaskDomain.WEB_AGENT,
        title = if (isBooking) "Open supervised web workflow: $query" else "Web lookup: $query",
        actionType = ActionTypes.WEB_SEARCH,
        targetDisplay = query,
        isSensitive = isBooking
      )
    }

    // 11. Generic message intent if contact found
    if (normalized.contains("message") || normalized.contains("send")) {
      return PlannedStepDraft(
        domain = TaskDomain.WHATSAPP,
        title = "Compose message to $contactLabel",
        actionType = ActionTypes.WHATSAPP_SEND,
        targetDisplay = contactLabel,
        messageBody = buildContextualMessage(rawClause, sharedEventSummary, resolvedTimeLabel),
        isSensitive = true
      )
    }

    return null
  }

  private fun isPureGreeting(input: String): Boolean {
    val norm = input.lowercase(Locale.ROOT).trim()
    val greetings = setOf("hi", "hello", "hey", "vanakkam", "வணக்கம்", "help", "what can you do", "ennavellam pannuva", "good morning", "good evening")
    return greetings.any { norm == it || norm.startsWith("$it ") && norm.split(" ").size <= 4 }
  }

  private fun extractMemoryInstruction(input: String): Pair<String, String>? {
    val rememberMy = Regex("(?i)(?:remember|note|save to memory|nyaabagam vachiko|nyabagam vachiko|note panniko)\\s+(?:that\\s+)?(?:my|ennoda)\\s+([a-zA-Z0-9_ ]+?)\\s+(?:is\\s+(?:in\\s+|at\\s+)?|name\\s+is\\s+)(.+)")
    rememberMy.find(input)?.let { m ->
      return m.groupValues[1].trim() to m.groupValues[2].trim().trimEnd('.')
    }

    val rememberLive = Regex("(?i)(?:remember\\s+that\\s+|remember\\s+)?I\\s+(?:live|stay|work|am from)\\s+(?:in|at|from)\\s+(.+)")
    rememberLive.find(input)?.let { m ->
      val key = if (input.contains("work", ignoreCase = true)) "workplace" else "city"
      return key to m.groupValues[1].trim().trimEnd('.')
    }

    val directPersonal = Regex("(?i)^(?:my|ennoda)\\s+(office|home|house|city|birthday|sister|brother|mom|mother|dad|father|friend|boss|doctor|email|number|goal|project|favorite\\s+[a-zA-Z]+)\\s+(?:name\\s+)?(?:is|=)\\s+(?:in\\s+|at\\s+)?(.+)")
    directPersonal.find(input.trim())?.let { m ->
      return m.groupValues[1].trim() to m.groupValues[2].trim().trimEnd('.')
    }

    val rememberFact = Regex("(?i)(?:remember|note panniko|nyaabagam vachiko|nyabagam vachiko|save memory)\\s+(?:that\\s+|this[:\\s]+)?(.+)")
    rememberFact.find(input)?.let { m ->
      val fact = m.groupValues[1].trim().trimEnd('.')
      if (fact.length >= 3 && !fact.lowercase(Locale.ROOT).startsWith("to ")) {
        val parts = fact.split(Regex("\\s+is\\s+"), limit = 2)
        return if (parts.size == 2) parts[0].trim() to parts[1].trim() else "note" to fact
      }
    }

    val aliasPattern = Regex("(?i)(?:call|alias)\\s+([a-zA-Z]+)\\s+(?:as|means|=)\\s+([a-zA-Z0-9 ]+)")
    aliasPattern.find(input)?.let { m ->
      return m.groupValues[1].trim() to m.groupValues[2].trim().trimEnd('.')
    }
    return null
  }

  private fun tryAnswerMemoryRecall(
    input: String,
    memories: List<MemoryItemEntity>,
    recentMessages: List<ConversationEntity>,
    lang: DetectedLanguage,
    callName: String
  ): String? {
    val norm = input.lowercase(Locale.ROOT)
    val isQuestionCue = norm.contains("what ") || norm.contains("who ") || norm.contains("where ") ||
      norm.contains("remember") || norm.contains("memory") || norm.contains("memories") ||
      norm.contains("enna") || norm.contains("yaaru") || norm.contains("enga") ||
      norm.contains("nyabagam") || norm.contains("nyaabagam") || norm.contains("previous") ||
      norm.contains("last time") || norm.contains("earlier") || norm.contains("munnaadi") ||
      norm.contains("நினைவு")

    if (!isQuestionCue) return null

    // Prevent intercepting "remember that ..." writes (handled above)
    if (norm.startsWith("remember that") || norm.startsWith("remember my")) return null

    // Ask about user's own name
    if (norm.contains("my name") || norm.contains("ennoda peru") || norm.contains("who am i") || norm.contains("yen peru")) {
      return replyFor(
        lang,
        "Your name is $callName — saved locally on this device.",
        "உங்கள் பெயர் $callName — இது உங்கள் சாதனத்தில் சேமிக்கப்பட்டுள்ளது.",
        "Unga peru $callName — naan adha local-la save panni vechirukken!"
      )
    }

    // Search specific memory keys mentioned in the question
    val matchedMemory = memories.firstOrNull { mem ->
      val keyLower = mem.memoryKey.lowercase(Locale.ROOT)
      keyLower.length >= 2 && norm.contains(keyLower)
    }
    if (matchedMemory != null) {
      return replyFor(
        lang,
        "$callName, from your saved memory: ${matchedMemory.memoryKey} is ${matchedMemory.memoryValue}.",
        "$callName, உங்கள் சேமித்த நினைவிலிருந்து: ${matchedMemory.memoryKey} → ${matchedMemory.memoryValue}.",
        "$callName, neenga munnaadi sonnadhu nyabagam irukku: ${matchedMemory.memoryKey} = ${matchedMemory.memoryValue}."
      )
    }

    // General memory / previous conversation dump
    val asksOverview = norm.contains("what do you remember") || norm.contains("my memor") ||
      norm.contains("show memor") || norm.contains("previous") || norm.contains("munnaadi") ||
      norm.contains("earlier") || norm.contains("what did i") || norm.contains("last conversation")
    if (asksOverview) {
      val memLines = memories.take(5).map { "${it.memoryKey}: ${it.memoryValue}" }
      val prevUserMsgs = recentMessages
        .filter { it.isFromUser && !it.text.equals(input, ignoreCase = true) }
        .take(3)
        .map { it.text }

      if (memLines.isEmpty() && prevUserMsgs.isEmpty()) {
        return replyFor(
          lang,
          "$callName, we don't have saved personal facts yet. Tell me something like \"My office is in Chennai\" and I'll store it permanently.",
          "$callName, இன்னும் சேமித்த தகவல்கள் இல்லை. \"Remember my office is in Chennai\" எனச் சொல்லுங்கள்.",
          "$callName, innum memory store aagala. \"My office is in Chennai\" nu sollunga, save panniduren."
        )
      }

      return buildString {
        append("$callName, here is what I remember locally:\n")
        if (memLines.isNotEmpty()) {
          append("• Saved Memories: ${memLines.joinToString(" | ")}\n")
        }
        if (prevUserMsgs.isNotEmpty()) {
          append("• Recent Requests: ${prevUserMsgs.joinToString(" → ")}")
        }
      }.trim()
    }

    return null
  }

  private fun extractAiCallSpeech(rawClause: String, contactLabel: String): String {
    val quoted = Regex("\"([^\"]+)\"").find(rawClause)?.groupValues?.get(1)
    if (!quoted.isNullOrBlank()) return quoted

    val tellRegex = Regex("(?i)(?:and\\s+(?:tell|say|ask|inform)|panni\\s+|saying|nu\\s+sollu)\\s+(.+)")
    tellRegex.find(rawClause)?.let { m ->
      val body = m.groupValues[1]
        .replace(Regex("(?i)\\b(nu sollu|nu pesu|sollu|pesu|pannu)\\b"), "")
        .trim()
      if (body.length >= 4) {
        return "Hi $contactLabel, I am RISHI AI calling with a message: $body"
      }
    }
    return ""
  }

  private fun extractContactName(clause: String, aliasMap: Map<String, String>): String? {
    // Match Thanglish "<Name>-ku" or "<Name> ku" or "<Name>-kitta"
    val thanglishSuffix = Regex("([A-Za-z][A-Za-z0-9]{1,20})(?:-ku|-kitta|-oda|\\s+ku\\b|\\s+kitta\\b)", RegexOption.IGNORE_CASE)
    thanglishSuffix.find(clause)?.let { m ->
      val candidate = m.groupValues[1].trim()
      val blocked = setOf("meeting", "gmail", "whatsapp", "calendar", "tomorrow", "today", "naalaikku", "innaikku", "details", "message", "mail", "email", "office", "morning", "evening")
      if (candidate.lowercase(Locale.ROOT) !in blocked) {
        return aliasMap[candidate.lowercase(Locale.ROOT)] ?: candidate.replaceFirstChar { it.uppercase() }
      }
    }

    // Match English "to <Name>", "call <Name>", "message <Name>", "whatsapp <Name>", "email <Name>"
    val englishTarget = Regex("(?:to|call|dial|message|msg|whatsapp|email|gmail|text|ping)\\s+([A-Z][a-zA-Z]{1,20}|[a-z]{2,15})", RegexOption.IGNORE_CASE)
    englishTarget.findAll(clause).forEach { m ->
      val candidate = m.groupValues[1].trim()
      val blocked = setOf("me", "my", "the", "a", "an", "details", "message", "whatsapp", "gmail", "email", "meeting", "schedule", "tomorrow", "today", "about", "for", "send", "pannu", "la", "ku", "him", "her")
      if (candidate.lowercase(Locale.ROOT) !in blocked) {
        return aliasMap[candidate.lowercase(Locale.ROOT)] ?: candidate.replaceFirstChar { it.uppercase() }
      }
    }
    return null
  }

  private fun parseDateTime(norm: String, nowMillis: Long): Pair<Long, String>? {
    val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
    var hasDayCue = false
    if (norm.contains("day after tomorrow")) {
      cal.add(Calendar.DAY_OF_YEAR, 2)
      hasDayCue = true
    } else if (norm.contains("tomorrow")) {
      cal.add(Calendar.DAY_OF_YEAR, 1)
      hasDayCue = true
    } else if (norm.contains("today")) {
      hasDayCue = true
    }

    // Relative minutes ("in 15 minutes", "10 minutes")
    val minRegex = Regex("(?:in\\s+)?(\\d{1,3})\\s*(?:min|mins|minute|minutes)")
    minRegex.find(norm)?.let { m ->
      val mins = m.groupValues[1].toIntOrNull() ?: 10
      val target = nowMillis + mins * 60_000L
      return target to formatShortDateTime(target)
    }

    // Explicit time ("10 AM", "10:30 pm", "9 oclock")
    val timeRegex = Regex("(\\d{1,2})(?::(\\d{2}))?\\s*(am|pm|oclock)?\\b")
    var matchedHour: Int? = null
    var matchedMin = 0
    for (match in timeRegex.findAll(norm)) {
      val hr = match.groupValues[1].toIntOrNull() ?: continue
      val mn = match.groupValues[2].toIntOrNull() ?: 0
      val ampm = match.groupValues[3]
      if (ampm.isNotBlank() || match.groupValues[2].isNotBlank()) {
        if (hr in 1..23 && mn in 0..59) {
          var h24 = hr
          if (ampm == "pm" && h24 < 12) h24 += 12
          if (ampm == "am" && h24 == 12) h24 = 0
          if (ampm == "oclock" && norm.contains("evening") && h24 < 12) h24 += 12
          if (ampm == "oclock" && norm.contains("night") && h24 < 12) h24 += 12
          matchedHour = h24
          matchedMin = mn
          break
        }
      }
    }

    if (!hasDayCue && matchedHour == null) return null

    if (matchedHour != null) {
      cal.set(Calendar.HOUR_OF_DAY, matchedHour)
      cal.set(Calendar.MINUTE, matchedMin)
      cal.set(Calendar.SECOND, 0)
      cal.set(Calendar.MILLISECOND, 0)
      if (!hasDayCue && cal.timeInMillis <= nowMillis) {
        cal.add(Calendar.DAY_OF_YEAR, 1)
      }
    } else {
      cal.set(Calendar.HOUR_OF_DAY, 10)
      cal.set(Calendar.MINUTE, 0)
      cal.set(Calendar.SECOND, 0)
      cal.set(Calendar.MILLISECOND, 0)
    }

    return cal.timeInMillis to formatShortDateTime(cal.timeInMillis)
  }

  private fun extractDurationSeconds(norm: String): Int? {
    Regex("(\\d{1,3})\\s*(?:hr|hour|hours)").find(norm)?.let {
      return (it.groupValues[1].toIntOrNull() ?: 1) * 3600
    }
    Regex("(\\d{1,3})\\s*(?:min|mins|minute|minutes)").find(norm)?.let {
      return (it.groupValues[1].toIntOrNull() ?: 5) * 60
    }
    Regex("(\\d{1,4})\\s*(?:sec|secs|second|seconds)").find(norm)?.let {
      return it.groupValues[1].toIntOrNull() ?: 30
    }
    return null
  }

  private fun extractEventTitle(rawClause: String): String {
    val cleaned = rawClause
      .replace(Regex("(?i)\\b(tomorrow|today|naalaikku|nalaikku|innaikku|schedule|create|add|set|book|pannu|pannunga|calendar|la|at|for)\\b"), " ")
      .replace(Regex("(?i)\\b\\d{1,2}(:\\d{2})?\\s*(am|pm|mani|oclock)?\\b"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
      .trim('.', ',', '-')
    return if (cleaned.length >= 3) cleaned.replaceFirstChar { it.uppercase() } else "Meeting"
  }

  private fun extractReminderTitle(rawClause: String): String {
    val cleaned = rawClause
      .replace(Regex("(?i)\\b(remind me|set a reminder|reminder|set reminder|to|about|naalaikku|innaikku|tomorrow|today|vai|pannu)\\b"), " ")
      .replace(Regex("(?i)\\b(in\\s+)?\\d{1,3}\\s*(min|mins|minute|minutes|am|pm)\\b"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
    return if (cleaned.length >= 3) cleaned.replaceFirstChar { it.uppercase() } else "Personal Reminder"
  }

  private fun extractAppName(rawClause: String): String {
    val cleaned = rawClause
      .replace(Regex("(?i)\\b(open|launch|start|pannu|app|application|please)\\b"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
    return cleaned.ifBlank { "Settings" }
  }

  private fun extractSearchTopic(rawClause: String): String {
    return rawClause
      .replace(Regex("(?i)\\b(search|google|research|compare|look up|find|for|on|in|drive|files|file|summarize|share|pannu|kaattu|please)\\b"), " ")
      .replace(Regex("\\s+"), " ")
      .trim()
  }

  private fun buildContextualMessage(rawClause: String, eventSummary: String?, timeLabel: String?): String {
    val quoted = Regex("\"([^\"]+)\"").find(rawClause)?.groupValues?.get(1)
    if (!quoted.isNullOrBlank()) return quoted

    val saying = Regex("(?i)(?:saying|that|message)\\s+(.+)").find(rawClause)?.groupValues?.get(1)
    if (!saying.isNullOrBlank() && !saying.contains("send pannu", ignoreCase = true)) {
      return saying.trim()
    }

    return if (!eventSummary.isNullOrBlank() || !timeLabel.isNullOrBlank()) {
      val ev = eventSummary ?: "our meeting"
      val tm = timeLabel?.let { " at $it" } ?: ""
      "Hi, sharing a quick update about $ev$tm."
    } else {
      "Hi, quick message sent via RISHI AI."
    }
  }

  private fun buildContextualEmailBody(
    rawClause: String,
    eventSummary: String?,
    timeLabel: String?,
    contact: String?
  ): String {
    val greeting = if (!contact.isNullOrBlank()) "Hi $contact," else "Hello,"
    val ev = eventSummary ?: "our upcoming meeting"
    val tm = timeLabel ?: "the scheduled time"
    return "$greeting\n\nHere are the details for $ev scheduled for $tm.\n\nReference note: $rawClause\n\nBest regards"
  }

  private fun defaultTomorrowTenAm(): Long {
    return Calendar.getInstance().apply {
      add(Calendar.DAY_OF_YEAR, 1)
      set(Calendar.HOUR_OF_DAY, 10)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  private fun defaultTomorrowSevenAm(): Long {
    return Calendar.getInstance().apply {
      add(Calendar.DAY_OF_YEAR, 1)
      set(Calendar.HOUR_OF_DAY, 7)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
      set(Calendar.MILLISECOND, 0)
    }.timeInMillis
  }

  private fun formatShortDateTime(millis: Long): String {
    val fmt = SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault())
    return fmt.format(Date(millis))
  }

  private fun replyFor(lang: DetectedLanguage, en: String, ta: String, th: String): String {
    return when (lang) {
      DetectedLanguage.ENGLISH -> en
      DetectedLanguage.TAMIL -> ta
      DetectedLanguage.THANGLISH -> th
    }
  }
}
