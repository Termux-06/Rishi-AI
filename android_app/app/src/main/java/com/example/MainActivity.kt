package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.CheckCircleOutline
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ui.components.FloatingPillBottomBar
import com.example.ui.components.PillNavDestination
import com.example.ui.navigation.RishiRoutes
import com.example.ui.screens.AppIntegrationsScreen
import com.example.ui.screens.CallsScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.ConnectedAccountsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MemoryManagementScreen
import com.example.ui.screens.OnboardingScreen
import com.example.ui.screens.PermissionSetupScreen
import com.example.ui.screens.PrivacyDashboardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.screens.TaskExecutionScreen
import com.example.ui.screens.TaskHistoryScreen
import com.example.ui.screens.VoiceAssistantScreen
import com.example.ui.theme.RishiTheme
import com.example.ui.viewmodel.RishiViewModel

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      val viewModel: RishiViewModel = viewModel()
      val settings by viewModel.settings.collectAsStateWithLifecycle()

      RishiTheme(darkTheme = settings.darkThemeEnabled) {
        RishiRootApp(viewModel = viewModel)
      }
    }
  }
}

@Composable
fun RishiRootApp(
  viewModel: RishiViewModel,
  startRoute: String = RishiRoutes.SPLASH
) {
  val navController = rememberNavController()
  val navBackStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = navBackStackEntry?.destination?.route

  val settings by viewModel.settings.collectAsStateWithLifecycle()
  val messages by viewModel.messages.collectAsStateWithLifecycle()
  val tasks by viewModel.tasks.collectAsStateWithLifecycle()
  val memories by viewModel.memories.collectAsStateWithLifecycle()
  val scheduledActions by viewModel.scheduledActions.collectAsStateWithLifecycle()
  val auditLogs by viewModel.auditLogs.collectAsStateWithLifecycle()
  val capturedNotifications by viewModel.capturedNotifications.collectAsStateWithLifecycle()
  val voiceState by viewModel.voiceState.collectAsStateWithLifecycle()
  val orbState by viewModel.orbState.collectAsStateWithLifecycle()
  val isBusy by viewModel.isProcessing.collectAsStateWithLifecycle()
  val systemHealth by viewModel.systemHealth.collectAsStateWithLifecycle()
  val todayEvents by viewModel.todayEvents.collectAsStateWithLifecycle()
  val permissionStatuses by viewModel.permissionStatuses.collectAsStateWithLifecycle()
  val workspaceDocs by viewModel.workspaceDocs.collectAsStateWithLifecycle()
  val lastDocSummary by viewModel.lastDocumentSummary.collectAsStateWithLifecycle()
  val recentCalls by viewModel.recentCallsSummary.collectAsStateWithLifecycle()
  val callRecords by viewModel.callRecords.collectAsStateWithLifecycle()
  val liveCallStatus by viewModel.liveCallStatus.collectAsStateWithLifecycle()
  val playingCallRecordId by viewModel.playingCallRecordId.collectAsStateWithLifecycle()
  val callLogEntries by viewModel.callLogEntries.collectAsStateWithLifecycle()
  val deviceContacts by viewModel.deviceContacts.collectAsStateWithLifecycle()
  val lastCreatedTaskId by viewModel.lastCreatedTaskId.collectAsStateWithLifecycle()
  val latestReply by viewModel.latestReply.collectAsStateWithLifecycle()
  val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }

  LaunchedEffect(snackbarMessage) {
    if (!snackbarMessage.isNullOrBlank()) {
      snackbarHostState.showSnackbar(snackbarMessage!!)
      viewModel.clearSnackbar()
    }
  }

  val topDestinations = remember {
    listOf(
      PillNavDestination(RishiRoutes.DASHBOARD, "Home", Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
      PillNavDestination(RishiRoutes.HISTORY, "Tasks", Icons.Filled.CheckCircle, Icons.Outlined.CheckCircleOutline, "nav_tasks"),
      PillNavDestination(RishiRoutes.CALLS, "Calls", Icons.Filled.Call, Icons.Outlined.Call, "nav_calls"),
      PillNavDestination(RishiRoutes.INTEGRATIONS, "Apps", Icons.Filled.Apps, Icons.Outlined.Apps, "nav_apps"),
      PillNavDestination(RishiRoutes.SETTINGS, "Settings", Icons.Filled.Settings, Icons.Outlined.Settings, "nav_settings")
    )
  }

  val showChrome = currentRoute in topDestinations.map { it.route }

  fun navigateTopLevel(route: String) {
    navController.navigate(route) {
      popUpTo(RishiRoutes.DASHBOARD) { saveState = true }
      launchSingleTop = true
      restoreState = true
    }
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 680.dp

    Scaffold(
      snackbarHost = { SnackbarHost(snackbarHostState) },
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      bottomBar = {
        if (showChrome && !useRail) {
          FloatingPillBottomBar(
            destinations = topDestinations,
            currentRoute = currentRoute,
            onNavigate = ::navigateTopLevel
          )
        }
      }
    ) { innerPadding ->
      Row(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
      ) {
        if (showChrome && useRail) {
          NavigationRail {
            topDestinations.forEach { dest ->
              val selected = currentRoute == dest.route
              NavigationRailItem(
                selected = selected,
                onClick = { navigateTopLevel(dest.route) },
                icon = {
                  Icon(
                    imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                    contentDescription = dest.label
                  )
                },
                label = { Text(dest.label) },
                modifier = Modifier.testTag(dest.testTag)
              )
            }
          }
        }

        NavHost(
          navController = navController,
          startDestination = startRoute,
          modifier = Modifier.weight(1f),
          enterTransition = {
            fadeIn(animationSpec = tween(220)) +
              slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.Start, tween(220))
          },
          exitTransition = {
            fadeOut(animationSpec = tween(180))
          },
          popEnterTransition = {
            fadeIn(animationSpec = tween(200)) +
              slideIntoContainer(AnimatedContentTransitionScope.SlideDirection.End, tween(200))
          },
          popExitTransition = {
            fadeOut(animationSpec = tween(180))
          }
        ) {
          composable(RishiRoutes.SPLASH) {
            SplashScreen(
              isSettingsLoaded = settings.isLoaded,
              onboardingCompleted = settings.onboardingCompleted,
              hasSetUserName = settings.hasSetUserName,
              onNavigateNext = { ready ->
                val target = if (ready) RishiRoutes.DASHBOARD else RishiRoutes.ONBOARDING
                navController.navigate(target) {
                  popUpTo(RishiRoutes.SPLASH) { inclusive = true }
                }
              }
            )
          }

          composable(RishiRoutes.ONBOARDING) {
            OnboardingScreen(
              initialName = settings.userDisplayName,
              onFinishOnboarding = { userName ->
                viewModel.completeOnboarding(userName)
                navController.navigate(RishiRoutes.DASHBOARD) {
                  popUpTo(RishiRoutes.ONBOARDING) { inclusive = true }
                }
              },
              onOpenPermissions = { userName ->
                viewModel.completeOnboarding(userName)
                navController.navigate(RishiRoutes.PERMISSIONS) {
                  popUpTo(RishiRoutes.ONBOARDING) { inclusive = true }
                }
              }
            )
          }

          composable(RishiRoutes.PERMISSIONS) {
            PermissionSetupScreen(
              permissions = permissionStatuses,
              onRefreshPermissions = { viewModel.refreshDeviceSnapshot() },
              onOpenNotificationListenerSettings = { viewModel.openNotificationListenerSettings() },
              onBack = if (navController.previousBackStackEntry != null) {
                { navController.popBackStack() }
              } else null,
              onContinueToDashboard = {
                navController.navigate(RishiRoutes.DASHBOARD) {
                  popUpTo(RishiRoutes.PERMISSIONS) { inclusive = true }
                }
              }
            )
          }

          composable(RishiRoutes.DASHBOARD) {
            DashboardScreen(
              settings = settings,
              orbState = orbState,
              voiceState = voiceState,
              latestReply = latestReply,
              systemHealth = systemHealth,
              todayEvents = todayEvents,
              recentTasks = tasks,
              scheduledActions = scheduledActions,
              memoryCount = memories.size,
              isBusy = isBusy,
              createSystemSpeechIntent = { locale -> viewModel.createSystemSpeechIntent(locale) },
              onSystemVoiceTranscript = { transcript -> viewModel.onSystemVoiceResult(transcript) },
              onStartListening = { locale -> viewModel.startVoiceListening(locale) },
              onStopListening = { viewModel.stopVoiceListening() },
              onStopSpeaking = { viewModel.stopSpeaking() },
              onSubmitInstruction = { cmd ->
                viewModel.submitInstruction(cmd) { taskId ->
                  navController.navigate(RishiRoutes.taskExecution(taskId))
                }
              },
              onOpenCalls = { navigateTopLevel(RishiRoutes.CALLS) },
              onOpenChat = { navController.navigate(RishiRoutes.CHAT) },
              onOpenApps = { navigateTopLevel(RishiRoutes.INTEGRATIONS) },
              onOpenTasks = { navigateTopLevel(RishiRoutes.HISTORY) },
              onOpenTaskExecution = { id -> navController.navigate(RishiRoutes.taskExecution(id)) },
              onOpenMemory = { navController.navigate(RishiRoutes.MEMORY) },
              onOpenPrivacy = { navController.navigate(RishiRoutes.PRIVACY) },
              onOpenSettings = { navigateTopLevel(RishiRoutes.SETTINGS) }
            )
          }

          composable(RishiRoutes.HISTORY) {
            TaskHistoryScreen(
              tasks = tasks,
              scheduledActions = scheduledActions,
              onOpenTaskExecution = { id -> navController.navigate(RishiRoutes.taskExecution(id)) },
              onRerunInstruction = { cmd ->
                viewModel.submitInstruction(cmd) { newId ->
                  navController.navigate(RishiRoutes.taskExecution(newId))
                }
              },
              onCancelTask = { viewModel.cancelTask(it) },
              onCancelScheduled = { viewModel.cancelScheduledAction(it) },
              onDeleteTask = { viewModel.deleteTask(it) },
              onClearAllHistory = { viewModel.clearTaskHistory() }
            )
          }

          composable(RishiRoutes.CALLS) {
            CallsScreen(
              settings = settings,
              callRecords = callRecords,
              liveCallStatus = liveCallStatus,
              playingRecordId = playingCallRecordId,
              callLogEntries = callLogEntries,
              contacts = deviceContacts,
              scheduledActions = scheduledActions,
              onToggleAutoAttend = { viewModel.updateAutoAttendCalls(it) },
              onSaveAiScript = { viewModel.updateAiCallScript(it) },
              onPlaceAiCall = { name, phone, script -> viewModel.placeAiCall(name, phone, script) },
              onScheduleCall = { name, phone, trigger, note ->
                viewModel.scheduleCallReminder(name, phone, trigger, note)
              },
              onCancelScheduledCall = { viewModel.cancelScheduledAction(it) },
              onStartTestRecording = { script -> viewModel.startTestCallVoiceSession(script) },
              onStopActiveRecording = { viewModel.stopActiveCallRecording() },
              onTogglePlayRecord = { viewModel.togglePlayCallRecord(it) },
              onDeleteCallRecord = { viewModel.deleteCallRecord(it) },
              onOpenPermissions = { navController.navigate(RishiRoutes.PERMISSIONS) }
            )
          }

          composable(RishiRoutes.INTEGRATIONS) {
            AppIntegrationsScreen(
              capabilities = viewModel.getCapabilities(),
              workspaceDocs = workspaceDocs,
              lastDocumentSummary = lastDocSummary,
              capturedNotifications = capturedNotifications,
              recentCalls = recentCalls,
              onImportDocumentUri = { viewModel.importAndSummarizeDocument(it) },
              onCreateNote = { title, body -> viewModel.createWorkspaceNote(title, body) },
              onShareDocument = { viewModel.shareWorkspaceDoc(it) },
              onQuickCommand = { cmd ->
                viewModel.submitInstruction(cmd) { taskId ->
                  navController.navigate(RishiRoutes.taskExecution(taskId))
                }
              },
              onLaunchApp = { viewModel.openExternalApp(it) },
              onOpenPermissions = { navController.navigate(RishiRoutes.PERMISSIONS) },
              onBack = null
            )
          }

          composable(RishiRoutes.SETTINGS) {
            SettingsScreen(
              settings = settings,
              memoryCount = memories.size,
              onUpdateUserName = { viewModel.updateUserName(it) },
              onSelectLanguage = { viewModel.updateLanguagePreference(it) },
              onToggleDarkTheme = { viewModel.updateDarkTheme(it) },
              onToggleSpeakBack = { viewModel.updateVoiceSpeakBack(it) },
              onChangeTtsRate = { viewModel.updateTtsRate(it) },
              onSelectVoiceLocale = { viewModel.updateVoiceLocale(it) },
              onSelectAiModelProfile = { viewModel.updateAiModelProfile(it) },
              onToggleTrustedLowRisk = { viewModel.updateTrustedLowRisk(it) },
              onToggleWebAgent = { viewModel.updateWebAgentEnabled(it) },
              onClearChats = { viewModel.clearConversations() },
              onClearHistory = { viewModel.clearTaskHistory() },
              onClearCallRecords = { viewModel.clearCallRecords() },
              onWipeAllData = { viewModel.wipeAllData() },
              onOpenMemory = { navController.navigate(RishiRoutes.MEMORY) },
              onOpenPrivacy = { navController.navigate(RishiRoutes.PRIVACY) },
              onOpenPermissions = { navController.navigate(RishiRoutes.PERMISSIONS) },
              onBack = null
            )
          }

          composable(RishiRoutes.CHAT) {
            ChatScreen(
              userName = settings.userDisplayName,
              messages = messages,
              isBusy = isBusy,
              onSendMessage = { cmd -> viewModel.submitInstruction(cmd) },
              onOpenVoice = { navController.navigate(RishiRoutes.VOICE) },
              onOpenTaskExecution = { id -> navController.navigate(RishiRoutes.taskExecution(id)) },
              onClearChat = { viewModel.clearConversations() },
              onBack = { navController.popBackStack() }
            )
          }

          composable(RishiRoutes.VOICE) {
            VoiceAssistantScreen(
              userName = settings.userDisplayName,
              voiceState = voiceState,
              lastCreatedTaskId = lastCreatedTaskId,
              voiceSpeakBackEnabled = settings.voiceSpeakBackEnabled,
              createSystemSpeechIntent = { locale -> viewModel.createSystemSpeechIntent(locale) },
              onSystemVoiceTranscript = { transcript -> viewModel.onSystemVoiceResult(transcript) },
              onToggleSpeakBack = { viewModel.updateVoiceSpeakBack(it) },
              onStartListening = { locale -> viewModel.startVoiceListening(locale) },
              onStopListening = { viewModel.stopVoiceListening() },
              onStopSpeaking = { viewModel.stopSpeaking() },
              onSimulateSampleVoice = { phrase ->
                viewModel.submitInstruction(phrase, speakBackIfEnabled = true)
              },
              onOpenTaskExecution = { id -> navController.navigate(RishiRoutes.taskExecution(id)) },
              onBack = { navController.popBackStack() }
            )
          }

          composable(
            route = RishiRoutes.TASK_EXECUTION,
            arguments = listOf(navArgument("taskId") { type = NavType.LongType })
          ) { entry ->
            val taskId = entry.arguments?.getLong("taskId") ?: 0L
            val task by viewModel.observeTask(taskId).collectAsStateWithLifecycle(initialValue = null)
            val steps by viewModel.observeStepsForTask(taskId).collectAsStateWithLifecycle(initialValue = emptyList())

            TaskExecutionScreen(
              task = task,
              steps = steps,
              onApproveStep = { stepId, phone, email, body ->
                viewModel.approveAndExecuteStep(stepId, phone, email, body)
              },
              onSkipStep = { stepId -> viewModel.skipStep(stepId) },
              onRetryStep = { stepId -> viewModel.retryStep(stepId) },
              onOpenPermissions = { navController.navigate(RishiRoutes.PERMISSIONS) },
              onBack = { navController.popBackStack() }
            )
          }

          composable(RishiRoutes.CONNECTED_ACCOUNTS) {
            ConnectedAccountsScreen(
              settings = settings,
              onUpdateDisplayName = { viewModel.updateUserName(it) },
              onLaunchApp = { viewModel.openExternalApp(it) },
              onBack = { navController.popBackStack() }
            )
          }

          composable(RishiRoutes.MEMORY) {
            MemoryManagementScreen(
              memories = memories,
              onSaveMemory = { cat, k, v -> viewModel.saveMemory(cat, k, v) },
              onDeleteMemory = { viewModel.deleteMemory(it) },
              onBack = { navController.popBackStack() }
            )
          }

          composable(RishiRoutes.PRIVACY) {
            PrivacyDashboardScreen(
              messageCount = messages.size,
              taskCount = tasks.size,
              memoryCount = memories.size,
              capturedNotifCount = capturedNotifications.size,
              permissions = permissionStatuses,
              auditLogs = auditLogs,
              onExportJsonUri = { viewModel.exportPrivacyJsonToUri(it) },
              onClearChats = { viewModel.clearConversations() },
              onClearHistory = { viewModel.clearTaskHistory() },
              onClearNotifs = { viewModel.clearNotificationVault() },
              onWipeAll = { viewModel.wipeAllData() },
              onBack = { navController.popBackStack() }
            )
          }
        }
      }
    }
  }
}
