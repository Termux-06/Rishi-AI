package com.example

import android.app.Application
import com.example.agent.AgentOrchestrator
import com.example.ai.LocalLlmBridge
import com.example.ai.LocalNluEngine
import com.example.ai.VoiceAssistantBridge
import com.example.data.local.RishiDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.RishiRepository
import com.example.integrations.CalendarAndRemindersAdapter
import com.example.integrations.ContactsAndCallsAdapter
import com.example.integrations.FilesAndDriveAdapter
import com.example.integrations.MessagingAndEmailAdapter
import com.example.integrations.SystemAndWebAdapter

class RishiApplication : Application() {
  lateinit var database: RishiDatabase
    private set
  lateinit var repository: RishiRepository
    private set
  lateinit var preferences: UserPreferencesRepository
    private set
  lateinit var orchestrator: AgentOrchestrator
    private set
  lateinit var contactsAdapter: ContactsAndCallsAdapter
    private set
  lateinit var calendarAdapter: CalendarAndRemindersAdapter
    private set
  lateinit var messagingAdapter: MessagingAndEmailAdapter
    private set
  lateinit var filesAdapter: FilesAndDriveAdapter
    private set
  lateinit var systemAdapter: SystemAndWebAdapter
    private set
  lateinit var voiceBridge: VoiceAssistantBridge
    private set
  lateinit var localLlmBridge: LocalLlmBridge
    private set

  override fun onCreate() {
    super.onCreate()
    database = RishiDatabase.getInstance(this)
    repository = RishiRepository(database)
    preferences = UserPreferencesRepository(this)
    contactsAdapter = ContactsAndCallsAdapter(this)
    calendarAdapter = CalendarAndRemindersAdapter(this)
    messagingAdapter = MessagingAndEmailAdapter(this)
    filesAdapter = FilesAndDriveAdapter(this)
    systemAdapter = SystemAndWebAdapter(this)
    localLlmBridge = LocalLlmBridge(
      serverBaseUrl = BuildConfig.RISHI_LOCAL_SERVER_URL,
      bearerToken = BuildConfig.RISHI_LOCAL_SERVER_TOKEN
    )
    voiceBridge = VoiceAssistantBridge(this, localLlmBridge)
    orchestrator = AgentOrchestrator(
      context = this,
      repository = repository,
      nluEngine = LocalNluEngine(),
      contactsAndCalls = contactsAdapter,
      calendarAndReminders = calendarAdapter,
      messagingAndEmail = messagingAdapter,
      filesAndDrive = filesAdapter,
      systemAndWeb = systemAdapter,
      localLlmBridge = localLlmBridge
    )
  }

  override fun onTerminate() {
    voiceBridge.destroy()
    super.onTerminate()
  }
}
