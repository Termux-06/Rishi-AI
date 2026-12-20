package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentOrchestrator
import com.example.data.local.RishiDatabase
import com.example.data.local.entity.CallRecordEntity
import com.example.data.model.MemoryCategory
import com.example.data.model.StepStatus
import com.example.data.model.TaskOverallStatus
import com.example.data.preferences.RishiUserSettings
import com.example.data.repository.RishiRepository
import com.example.integrations.FilesAndDriveAdapter
import com.example.ui.navigation.RishiRoutes
import com.example.ui.theme.RishiTheme
import com.example.ui.viewmodel.RishiViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RishiRobolectricTest {

  @get:Rule
  val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var db: RishiDatabase
  private lateinit var repository: RishiRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    db = Room.inMemoryDatabaseBuilder(context, RishiDatabase::class.java)
      .allowMainThreadQueries()
      .build()
    repository = RishiRepository(db)
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun `app name matches RISHI AI`() {
    assertEquals("RISHI AI", context.getString(R.string.app_name))
  }

  @Test
  fun `orchestrator gates sensitive actions and executes local device diagnostics`() = runBlocking {
    val orchestrator = AgentOrchestrator(context = context, repository = repository)
    val settings = RishiUserSettings(trustedLowRiskAutomations = true, webAgentEnabled = false)

    // Low-risk local diagnostic executes and verifies
    val (diagTaskId, _) = orchestrator.planAndOptionallyExecute("Check battery and storage", settings)
    val diagSteps = repository.getStepsForTask(diagTaskId!!)
    assertEquals(1, diagSteps.size)
    assertEquals(StepStatus.VERIFIED.name, diagSteps.first().status)
    assertTrue(diagSteps.first().verificationMessage.contains("Battery:"))

    // Sensitive compound command pauses WhatsApp & Gmail at NEEDS_APPROVAL
    val (multiTaskId, _) = orchestrator.planAndOptionallyExecute(
      "Karthik-ku WhatsApp message send pannu. Meeting details Gmail-la send pannu.",
      settings
    )
    val multiSteps = repository.getStepsForTask(multiTaskId!!)
    assertEquals(2, multiSteps.size)
    assertTrue(multiSteps.all { it.status == StepStatus.NEEDS_APPROVAL.name })

    // Task cancellation skips remaining steps and marks task PARTIAL cleanly
    repository.cancelTask(multiTaskId)
    val cancelled = repository.observeTask(multiTaskId).first()
    assertEquals(TaskOverallStatus.PARTIAL.name, cancelled?.overallStatus)
  }

  @Test
  fun `offline mode blocks web agent until explicitly enabled`() = runBlocking {
    val orchestrator = AgentOrchestrator(context = context, repository = repository)
    val offlineSettings = RishiUserSettings(trustedLowRiskAutomations = true, webAgentEnabled = false)

    val (taskId, _) = orchestrator.planAndOptionallyExecute("Search android 14 features", offlineSettings)
    val steps = repository.getStepsForTask(taskId!!)
    assertEquals(StepStatus.FAILED.name, steps.first().status)
    assertTrue(steps.first().errorReason.contains("Offline-Only"))
  }

  @Test
  fun `privacy wipe removes all stored memories, messages, tasks, and call records`() = runBlocking {
    repository.saveMemory(MemoryCategory.CONTACT_ALIAS, "Anna", "Karthik")
    repository.addMessage(true, "Hello RISHI", com.example.data.model.DetectedLanguage.ENGLISH)
    repository.saveCallRecord(
      CallRecordEntity(
        phoneNumber = "+919876543210",
        callerName = "Karthik",
        direction = "INCOMING_AI",
        aiScriptSpoken = "Hi, RISHI AI speaking",
        callerTranscript = "Call me back at 5 PM",
        audioFilePath = "",
        durationSeconds = 12,
        status = "COMPLETED"
      )
    )
    assertEquals(1, repository.memories.first().size)
    assertEquals(1, repository.messages.first().size)
    assertEquals(1, repository.callRecords.first().size)

    repository.wipeAllLocalData()

    assertEquals(0, repository.memories.first().size)
    assertEquals(0, repository.messages.first().size)
    assertEquals(0, repository.tasks.first().size)
    assertEquals(0, repository.callRecords.first().size)
  }

  @Test
  fun `files adapter creates and summarizes local workspace notes offline`() {
    val adapter = FilesAndDriveAdapter(context)
    val res = adapter.createWorkspaceNote(
      "meeting_notes",
      "RISHI AI quarterly review will happen tomorrow at 10 AM. Action items include battery optimization and Tamil NLU validation. Please share the summary with Karthik."
    )
    assertTrue(res.success)
    val summaryRes = adapter.summarizeWorkspaceOrQuery("meeting_notes")
    assertTrue(summaryRes.success)
    assertTrue(summaryRes.verificationMessage.contains("Offline summary"))
  }

  @Test
  fun `five tab navigation works across Home, Tasks, Calls, Apps, and Settings without logo replace option`() {
    val app = context.applicationContext as RishiApplication
    val viewModel = RishiViewModel(app)

    composeTestRule.setContent {
      RishiTheme {
        RishiRootApp(viewModel = viewModel, startRoute = RishiRoutes.DASHBOARD)
      }
    }
    composeTestRule.waitForIdle()

    // Home screen centerpiece AI Orb and composer
    composeTestRule.onNodeWithTag("ai_hero_orb").assertIsDisplayed()
    composeTestRule.onNodeWithTag("dashboard_voice_button").performScrollTo().assertIsDisplayed()

    // Tasks tab
    composeTestRule.onNodeWithTag("nav_tasks").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("history_filter_ALL").assertIsDisplayed()
    composeTestRule.onNodeWithTag("history_filter_SCHEDULED").assertIsDisplayed()

    // Calls tab
    composeTestRule.onNodeWithTag("nav_calls").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("calls_auto_attend_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("calls_list").performScrollToNode(hasTestTag("calls_place_ai_call_button"))
    composeTestRule.onNodeWithTag("calls_place_ai_call_button").assertIsDisplayed()

    // Apps tab
    composeTestRule.onNodeWithTag("nav_apps").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("apps_action_whatsapp").assertIsDisplayed()

    // Settings tab (logo replacement option must not exist)
    composeTestRule.onNodeWithTag("nav_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("settings_name_input").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_dark_theme_switch"))
    composeTestRule.onNodeWithTag("settings_dark_theme_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("settings_pick_logo_button").assertDoesNotExist()
  }

  @Test
  fun `onboarding captures user name and dashboard addresses user personally`() {
    val app = context.applicationContext as RishiApplication
    val viewModel = RishiViewModel(app)

    composeTestRule.setContent {
      RishiTheme {
        RishiRootApp(viewModel = viewModel, startRoute = RishiRoutes.ONBOARDING)
      }
    }
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("onboarding_name_input").performTextInput("Rohith")
    composeTestRule.onNodeWithTag("onboarding_next_button").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("onboarding_skip_button").performClick()
    composeTestRule.waitForIdle()

    composeTestRule.onNodeWithTag("dashboard_greeting").assertTextContains("Rohith", substring = true)

    composeTestRule.onNodeWithTag("nav_calls").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("calls_test_recorder_button").performScrollTo().assertIsDisplayed()
  }
}
