package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.RishiApplication
import com.example.ai.VoiceEngineState
import com.example.data.local.entity.AgentTaskEntity
import com.example.data.local.entity.CallRecordEntity
import com.example.data.local.entity.ConversationEntity
import com.example.data.local.entity.MemoryItemEntity
import com.example.data.local.entity.PrivacyAuditEntity
import com.example.data.local.entity.ScheduledActionEntity
import com.example.data.local.entity.TaskStepEntity
import com.example.data.model.AiModelProfile
import com.example.data.model.AiOrbState
import com.example.data.model.CallLogEntry
import com.example.data.model.CapturedNotificationItem
import com.example.data.model.ContactMatch
import com.example.data.model.DetectedLanguage
import com.example.data.model.IntegrationCapability
import com.example.data.model.LanguagePreference
import com.example.data.model.LocalDocumentItem
import com.example.data.model.MemoryCategory
import com.example.data.model.SystemHealthSnapshot
import com.example.data.model.TaskDomain
import com.example.data.preferences.RishiUserSettings
import com.example.integrations.CallAudioPlayer
import com.example.integrations.LiveCallStatus
import com.example.integrations.NotificationVault
import com.example.integrations.PermissionChecker
import com.example.integrations.PermissionStatusItem
import com.example.integrations.RishiCallAssistantService
import com.example.integrations.RishiCallCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RishiViewModel(application: Application) : AndroidViewModel(application) {

  private val app = application as RishiApplication
  private val repository = app.repository
  private val preferences = app.preferences
  private val orchestrator = app.orchestrator
  private val filesAdapter = app.filesAdapter
  private val systemAdapter = app.systemAdapter
  private val calendarAdapter = app.calendarAdapter
  private val contactsAdapter = app.contactsAdapter
  private val voiceBridge = app.voiceBridge
  private val callAudioPlayer = CallAudioPlayer()

  val settings: StateFlow<RishiUserSettings> = preferences.settingsFlow
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RishiUserSettings())

  val messages: StateFlow<List<ConversationEntity>> = repository.messages
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val tasks: StateFlow<List<AgentTaskEntity>> = repository.tasks
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val allSteps: StateFlow<List<TaskStepEntity>> = repository.allSteps
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val memories: StateFlow<List<MemoryItemEntity>> = repository.memories
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val scheduledActions: StateFlow<List<ScheduledActionEntity>> = repository.scheduledActions
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val auditLogs: StateFlow<List<PrivacyAuditEntity>> = repository.auditLogs
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val callRecords: StateFlow<List<CallRecordEntity>> = repository.callRecords
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val liveCallStatus: StateFlow<LiveCallStatus> = RishiCallCoordinator.liveStatus
  val playingCallRecordId: StateFlow<Long?> = callAudioPlayer.playingId

  val capturedNotifications: StateFlow<List<CapturedNotificationItem>> = NotificationVault.items
  val voiceState: StateFlow<VoiceEngineState> = voiceBridge.state

  private val _isProcessing = MutableStateFlow(false)
  val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

  val orbState: StateFlow<AiOrbState> = combine(_isProcessing, voiceState) { processing, vs ->
    when {
      processing -> AiOrbState.THINKING
      vs.isListening -> AiOrbState.LISTENING
      vs.isSpeaking -> AiOrbState.SPEAKING
      else -> AiOrbState.IDLE
    }
  }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AiOrbState.IDLE)

  private val _systemHealth = MutableStateFlow(systemAdapter.getSystemHealth())
  val systemHealth: StateFlow<SystemHealthSnapshot> = _systemHealth.asStateFlow()

  private val _todayEvents = MutableStateFlow<List<String>>(emptyList())
  val todayEvents: StateFlow<List<String>> = _todayEvents.asStateFlow()

  private val _permissionStatuses = MutableStateFlow(PermissionChecker.getAllPermissionStatuses(app))
  val permissionStatuses: StateFlow<List<PermissionStatusItem>> = _permissionStatuses.asStateFlow()

  private val _workspaceDocs = MutableStateFlow<List<LocalDocumentItem>>(emptyList())
  val workspaceDocs: StateFlow<List<LocalDocumentItem>> = _workspaceDocs.asStateFlow()

  private val _lastDocumentSummary = MutableStateFlow<String?>(null)
  val lastDocumentSummary: StateFlow<String?> = _lastDocumentSummary.asStateFlow()

  private val _recentCallsSummary = MutableStateFlow<List<String>>(emptyList())
  val recentCallsSummary: StateFlow<List<String>> = _recentCallsSummary.asStateFlow()

  private val _callLogEntries = MutableStateFlow<List<CallLogEntry>>(emptyList())
  val callLogEntries: StateFlow<List<CallLogEntry>> = _callLogEntries.asStateFlow()

  private val _deviceContacts = MutableStateFlow<List<ContactMatch>>(emptyList())
  val deviceContacts: StateFlow<List<ContactMatch>> = _deviceContacts.asStateFlow()

  private val _snackbarMessage = MutableStateFlow<String?>(null)
  val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

  private val _lastCreatedTaskId = MutableStateFlow<Long?>(null)
  val lastCreatedTaskId: StateFlow<Long?> = _lastCreatedTaskId.asStateFlow()

  private val _latestReply = MutableStateFlow<String?>(null)
  val latestReply: StateFlow<String?> = _latestReply.asStateFlow()

  init {
    refreshDeviceSnapshot()
  }

  fun observeTask(taskId: Long): Flow<AgentTaskEntity?> = repository.observeTask(taskId)
  fun observeStepsForTask(taskId: Long): Flow<List<TaskStepEntity>> = repository.observeStepsForTask(taskId)

  fun refreshDeviceSnapshot() {
    viewModelScope.launch(Dispatchers.IO) {
      _systemHealth.value = systemAdapter.getSystemHealth()
      _permissionStatuses.value = PermissionChecker.getAllPermissionStatuses(app)
      _todayEvents.value = calendarAdapter.getTodayScheduleSummary().second
      _workspaceDocs.value = filesAdapter.listWorkspaceDocuments()
      _callLogEntries.value = contactsAdapter.fetchDetailedCallLog()
      _recentCallsSummary.value = contactsAdapter.fetchRecentUnknownOrMissedCalls()
      _deviceContacts.value = contactsAdapter.loadAllContacts()
    }
  }

  fun getCapabilities(): List<IntegrationCapability> {
    return orchestrator.buildIntegrationCapabilities(settings.value)
  }

  fun submitInstruction(
    instruction: String,
    speakBackIfEnabled: Boolean = false,
    onTaskCreated: ((Long) -> Unit)? = null
  ) {
    val clean = instruction.trim()
    if (clean.isBlank() || _isProcessing.value) return
    viewModelScope.launch {
      _isProcessing.value = true
      try {
        val currentSettings = settings.value
        val (taskId, reply) = orchestrator.planAndOptionallyExecute(clean, currentSettings)
        _lastCreatedTaskId.value = taskId
        _latestReply.value = reply
        if (speakBackIfEnabled && currentSettings.voiceSpeakBackEnabled) {
          val lang = when (currentSettings.languagePreference) {
            LanguagePreference.TAMIL -> DetectedLanguage.TAMIL
            LanguagePreference.ENGLISH -> DetectedLanguage.ENGLISH
            else -> DetectedLanguage.THANGLISH
          }
          voiceBridge.speak(reply.substringBefore("\n\nStatus:"), lang, currentSettings.ttsSpeechRate)
        }
        refreshDeviceSnapshot()
        if (taskId != null && onTaskCreated != null) {
          onTaskCreated(taskId)
        }
      } finally {
        _isProcessing.value = false
      }
    }
  }

  fun approveAndExecuteStep(
    stepId: Long,
    editedPhone: String? = null,
    editedEmail: String? = null,
    editedBody: String? = null
  ) {
    viewModelScope.launch {
      orchestrator.approveAndExecuteStep(
        stepId = stepId,
        editedTargetPhone = editedPhone,
        editedTargetEmail = editedEmail,
        editedBody = editedBody,
        settings = settings.value
      )
      refreshDeviceSnapshot()
    }
  }

  fun skipStep(stepId: Long) {
    viewModelScope.launch {
      orchestrator.skipStep(stepId)
    }
  }

  fun retryStep(stepId: Long) {
    viewModelScope.launch {
      orchestrator.retryStep(stepId, settings.value)
      refreshDeviceSnapshot()
    }
  }

  fun cancelTask(taskId: Long) {
    viewModelScope.launch {
      repository.cancelTask(taskId)
      _snackbarMessage.value = "Task cancelled."
    }
  }

  fun cancelScheduledAction(id: Long) {
    viewModelScope.launch {
      repository.cancelScheduledAction(id)
      _snackbarMessage.value = "Scheduled item cancelled."
    }
  }

  fun startVoiceListening(localeTag: String = settings.value.voiceLocale) {
    voiceBridge.startListening(localeTag) { transcript ->
      submitInstruction(transcript, speakBackIfEnabled = true)
    }
  }

  fun createSystemSpeechIntent(localeTag: String = settings.value.voiceLocale): Intent {
    val name = settings.value.userDisplayName.ifBlank { "Friend" }
    return voiceBridge.createSystemSpeechIntent(localeTag, "Speak to RISHI AI, $name")
  }

  fun onSystemVoiceResult(transcript: String) {
    val clean = transcript.trim()
    if (clean.isBlank()) return
    voiceBridge.setExternalTranscript(clean)
    submitInstruction(clean, speakBackIfEnabled = true)
  }

  fun stopVoiceListening() {
    voiceBridge.stopListening()
  }

  fun stopSpeaking() {
    voiceBridge.stopSpeaking()
  }

  // Calls & AI Call Recording controls
  fun updateAutoAttendCalls(enabled: Boolean) {
    viewModelScope.launch {
      preferences.setAutoAttendIncomingCalls(enabled)
      repository.logPrivacyEvent(
        action = if (enabled) "AI Auto-Attend Armed" else "AI Auto-Attend Paused",
        category = "CALLS",
        detail = if (enabled) "RISHI will answer incoming calls & record response locally" else "Manual call handling restored"
      )
      _snackbarMessage.value = if (enabled) "AI Call Auto-Attend enabled." else "AI Call Auto-Attend paused."
    }
  }

  fun updateAiCallScript(script: String) {
    viewModelScope.launch {
      preferences.setAiCallGreetingScript(script)
      _snackbarMessage.value = "Saved AI call voice script."
    }
  }

  fun placeAiCall(contactName: String, phoneNumber: String, scriptToSpeak: String) {
    val cleanPhone = phoneNumber.trim()
    val cleanName = contactName.trim().ifBlank { cleanPhone }
    val script = scriptToSpeak.trim().ifBlank {
      val owner = settings.value.userDisplayName.ifBlank { "Friend" }
      settings.value.aiCallGreetingScript.replace("{name}", owner)
    }
    val res = contactsAdapter.placeCall(cleanName, cleanPhone.ifBlank { null }, script)
    _snackbarMessage.value = if (res.success) res.verificationMessage else res.errorMessage
  }

  fun scheduleCallReminder(contactName: String, phoneNumber: String, triggerAtMillis: Long, note: String) {
    viewModelScope.launch {
      val title = "Call $contactName".trim()
      repository.saveScheduledAction(
        ScheduledActionEntity(
          title = title,
          domain = TaskDomain.CALLS.name,
          targetDisplay = phoneNumber.ifBlank { contactName },
          payloadText = note.ifBlank { "AI scheduled call reminder" },
          triggerAtMillis = triggerAtMillis
        )
      )
      calendarAdapter.scheduleLocalReminder(
        title = title,
        body = note.ifBlank { "Tap to start AI call to $contactName ($phoneNumber)" },
        triggerAtMillis = triggerAtMillis,
        requestCode = (System.currentTimeMillis() % 10000).toInt()
      )
      _snackbarMessage.value = "Scheduled call for $contactName."
    }
  }

  fun startTestCallVoiceSession(script: String) {
    val owner = settings.value.userDisplayName.ifBlank { "Friend" }
    val personalized = script.ifBlank { settings.value.aiCallGreetingScript }.replace("{name}", owner)
    val svc = Intent(app, RishiCallAssistantService::class.java).apply {
      action = RishiCallAssistantService.ACTION_START_CALL_SESSION
      putExtra(RishiCallAssistantService.EXTRA_DIRECTION, "MANUAL_RECORDING")
      putExtra(RishiCallAssistantService.EXTRA_CALLER_NAME, "AI Call Demo")
      putExtra(RishiCallAssistantService.EXTRA_PHONE_NUMBER, "On-Device Simulation")
      putExtra(RishiCallAssistantService.EXTRA_SCRIPT, personalized)
      putExtra(RishiCallAssistantService.EXTRA_ANSWERED, true)
      putExtra(RishiCallAssistantService.EXTRA_LOCALE, settings.value.voiceLocale)
    }
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        app.startForegroundService(svc)
      } else {
        app.startService(svc)
      }
      _snackbarMessage.value = "AI Call Assistant speaking & recording locally. Tap Stop & Save when finished."
    }.onFailure {
      _snackbarMessage.value = "Unable to start recording service: ${it.message}"
    }
  }

  fun stopActiveCallRecording() {
    val svc = Intent(app, RishiCallAssistantService::class.java).apply {
      action = RishiCallAssistantService.ACTION_STOP_AND_SAVE
    }
    runCatching { app.startService(svc) }
  }

  fun togglePlayCallRecord(record: CallRecordEntity) {
    callAudioPlayer.togglePlay(record.id, record.audioFilePath) { err ->
      _snackbarMessage.value = err
    }
  }

  fun deleteCallRecord(id: Long) {
    viewModelScope.launch {
      callAudioPlayer.stop()
      repository.deleteCallRecord(id)
      _snackbarMessage.value = "Call recording deleted."
    }
  }

  fun clearCallRecords() {
    viewModelScope.launch {
      callAudioPlayer.stop()
      repository.clearCallRecords()
      _snackbarMessage.value = "All call recordings cleared."
    }
  }

  // Onboarding & Settings
  fun completeOnboarding(userName: String? = null) {
    viewModelScope.launch {
      preferences.completeOnboardingWithProfile(userName.orEmpty())
      repository.logPrivacyEvent("Onboarding Complete", "SYSTEM", "Local offline profile initialized")
    }
  }

  fun updateLanguagePreference(pref: LanguagePreference) {
    viewModelScope.launch { preferences.setLanguagePreference(pref) }
  }

  fun updateVoiceSpeakBack(enabled: Boolean) {
    viewModelScope.launch { preferences.setVoiceSpeakBack(enabled) }
  }

  fun updateTtsRate(rate: Float) {
    viewModelScope.launch { preferences.setTtsSpeechRate(rate) }
  }

  fun updateVoiceLocale(locale: String) {
    viewModelScope.launch { preferences.setVoiceLocale(locale) }
  }

  fun updateDarkTheme(enabled: Boolean) {
    viewModelScope.launch { preferences.setDarkThemeEnabled(enabled) }
  }

  fun updateAiModelProfile(profile: AiModelProfile) {
    viewModelScope.launch { preferences.setAiModelProfile(profile) }
  }

  fun updateWebAgentEnabled(enabled: Boolean) {
    viewModelScope.launch {
      preferences.setWebAgentEnabled(enabled)
      repository.logPrivacyEvent(
        action = if (enabled) "Web Agent Enabled" else "Web Agent Disabled",
        category = "PRIVACY",
        detail = if (enabled) "Opt-in browser lookup unlocked" else "100% offline mode enforced"
      )
    }
  }

  fun updateTrustedLowRisk(enabled: Boolean) {
    viewModelScope.launch { preferences.setTrustedLowRiskAutomations(enabled) }
  }

  fun updateUserName(name: String) {
    viewModelScope.launch {
      preferences.setUserDisplayName(name)
      _snackbarMessage.value = "Updated name to ${name.trim().ifBlank { "Friend" }}."
    }
  }

  fun saveMemory(category: MemoryCategory, key: String, value: String) {
    if (key.isBlank() || value.isBlank()) return
    viewModelScope.launch {
      repository.saveMemory(category, key, value, "MANUAL")
      _snackbarMessage.value = "Saved \"$key\" locally."
    }
  }

  fun deleteMemory(id: Long) {
    viewModelScope.launch {
      repository.deleteMemory(id)
      _snackbarMessage.value = "Memory deleted."
    }
  }

  fun deleteTask(taskId: Long) {
    viewModelScope.launch {
      repository.deleteTask(taskId)
      _snackbarMessage.value = "Task deleted."
    }
  }

  fun importAndSummarizeDocument(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      val (name, summary) = filesAdapter.summarizePickedUriOffline(uri)
      _lastDocumentSummary.value = "$name:\n$summary"
      _workspaceDocs.value = filesAdapter.listWorkspaceDocuments()
      repository.logPrivacyEvent("Document Summarized", "DRIVE_FILES", "Offline summary generated for $name")
    }
  }

  fun createWorkspaceNote(title: String, body: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val res = filesAdapter.createWorkspaceNote(title, body)
      _workspaceDocs.value = filesAdapter.listWorkspaceDocuments()
      _snackbarMessage.value = if (res.success) res.verificationMessage else res.errorMessage
    }
  }

  fun shareWorkspaceDoc(name: String) {
    viewModelScope.launch {
      val res = withContext(Dispatchers.IO) { filesAdapter.shareDocumentWithApproval(name) }
      _snackbarMessage.value = if (res.success) res.verificationMessage else res.errorMessage
    }
  }

  fun openExternalApp(pkgOrName: String) {
    val res = systemAdapter.openInstalledApp(pkgOrName)
    if (!res.success) _snackbarMessage.value = res.errorMessage
  }

  fun openNotificationListenerSettings() {
    systemAdapter.openSettingsShortcut("NOTIFICATION_LISTENER")
  }

  fun clearConversations() {
    viewModelScope.launch {
      repository.clearConversations()
      _latestReply.value = null
      _snackbarMessage.value = "Chat history cleared."
    }
  }

  fun clearTaskHistory() {
    viewModelScope.launch {
      repository.clearTaskHistory()
      _snackbarMessage.value = "Task history cleared."
    }
  }

  fun clearAllMemories() {
    viewModelScope.launch {
      repository.clearAllMemories()
      _snackbarMessage.value = "All personal memories wiped."
    }
  }

  fun clearNotificationVault() {
    NotificationVault.clear()
    viewModelScope.launch {
      repository.logPrivacyEvent("Notifications Cleared", "PRIVACY", "Cleared captured notification summaries")
    }
    _snackbarMessage.value = "Captured notification summaries cleared."
  }

  fun wipeAllData() {
    viewModelScope.launch {
      callAudioPlayer.stop()
      NotificationVault.clear()
      repository.wipeAllLocalData()
      _lastDocumentSummary.value = null
      _latestReply.value = null
      _snackbarMessage.value = "All local conversations, memories, call recordings, and task logs wiped."
    }
  }

  fun exportPrivacyJsonToUri(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      val json = repository.buildLocalPrivacyExportJson()
      val ok = runCatching {
        app.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
        true
      }.getOrDefault(false)
      _snackbarMessage.value = if (ok) "Exported local privacy archive." else "Failed to write export file."
    }
  }

  fun clearSnackbar() {
    _snackbarMessage.value = null
  }

  override fun onCleared() {
    callAudioPlayer.stop()
    super.onCleared()
  }
}
