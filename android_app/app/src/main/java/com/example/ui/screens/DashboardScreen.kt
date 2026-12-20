package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.VoiceEngineState
import com.example.data.local.entity.AgentTaskEntity
import com.example.data.local.entity.ScheduledActionEntity
import com.example.data.model.AiOrbState
import com.example.data.model.SystemHealthSnapshot
import com.example.data.model.TaskOverallStatus
import com.example.data.preferences.RishiUserSettings
import com.example.integrations.PermissionChecker
import com.example.ui.components.AnimatedAudioWaveform
import com.example.ui.components.CommandComposerBar
import com.example.ui.components.FuturisticAiOrb
import com.example.ui.components.FuturisticBackdrop
import com.example.ui.components.LogoAvatar
import com.example.ui.components.RishiCard
import com.example.ui.theme.ApprovalAmber
import com.example.ui.theme.ApprovalAmberBg
import com.example.ui.theme.LogoCoralAccent
import com.example.ui.theme.LogoCyanAccent
import com.example.ui.theme.LogoIndigoPrimary
import com.example.ui.theme.LogoPurpleSecondary
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
  settings: RishiUserSettings,
  orbState: AiOrbState,
  voiceState: VoiceEngineState,
  latestReply: String?,
  systemHealth: SystemHealthSnapshot,
  todayEvents: List<String>,
  recentTasks: List<AgentTaskEntity>,
  scheduledActions: List<ScheduledActionEntity>,
  memoryCount: Int,
  isBusy: Boolean,
  createSystemSpeechIntent: (String) -> Intent,
  onSystemVoiceTranscript: (String) -> Unit,
  onStartListening: (String) -> Unit,
  onStopListening: () -> Unit,
  onStopSpeaking: () -> Unit,
  onSubmitInstruction: (String) -> Unit,
  onOpenCalls: () -> Unit,
  onOpenChat: () -> Unit,
  onOpenApps: () -> Unit,
  onOpenTasks: () -> Unit,
  onOpenTaskExecution: (Long) -> Unit,
  onOpenMemory: () -> Unit,
  onOpenPrivacy: () -> Unit,
  onOpenSettings: () -> Unit
) {
  val context = LocalContext.current
  var quickCommand by rememberSaveable { mutableStateOf("") }
  var showReminderDialog by rememberSaveable { mutableStateOf(false) }
  val displayName = settings.userDisplayName.trim().ifBlank { "Friend" }

  var hasMicPerm by remember {
    mutableStateOf(PermissionChecker.hasPermission(context, Manifest.permission.RECORD_AUDIO))
  }

  val systemSpeechLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      val spoken = result.data
        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        ?.firstOrNull()
        ?.trim()
      if (!spoken.isNullOrBlank()) {
        onSystemVoiceTranscript(spoken)
      }
    }
  }

  val micPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    hasMicPerm = granted
    if (granted) onStartListening(settings.voiceLocale)
  }

  fun handleOrbTap() {
    when (orbState) {
      AiOrbState.LISTENING -> onStopListening()
      AiOrbState.SPEAKING -> onStopSpeaking()
      AiOrbState.THINKING -> Unit
      AiOrbState.IDLE -> {
        if (!hasMicPerm) {
          micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else if (voiceState.isRecognizerAvailable) {
          onStartListening(settings.voiceLocale)
        } else {
          runCatching { systemSpeechLauncher.launch(createSystemSpeechIntent(settings.voiceLocale)) }
        }
      }
    }
  }

  val pendingApprovalCount = recentTasks.count { it.overallStatus == TaskOverallStatus.AWAITING_APPROVAL.name }
  val upcomingScheduled = scheduledActions.filter { it.status == "SCHEDULED" }.take(2)
  val timeFmt = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }

  FuturisticBackdrop {
    Box(
      modifier = Modifier
        .fillMaxSize()
        .statusBarsPadding(),
      contentAlignment = Alignment.TopCenter
    ) {
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .widthIn(max = 680.dp)
          .testTag("dashboard_list"),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
      ) {
        // Top Header: Authentic RISHI AI logo + Greeting + Bell + Gradient Profile/Settings Icon
        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.weight(1f)
            ) {
              LogoAvatar(size = 42.dp)
              Column {
                Text(
                  text = "RISHI AI",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                  text = "Hi $displayName! • ${if (settings.webAgentEnabled) "Hybrid" else "Offline Core"}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.testTag("dashboard_greeting")
                )
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
              IconButton(
                onClick = onOpenPrivacy,
                modifier = Modifier.testTag("dashboard_privacy_button")
              ) {
                BadgedBox(
                  badge = {
                    if (pendingApprovalCount > 0) {
                      Badge { Text(pendingApprovalCount.toString()) }
                    }
                  }
                ) {
                  Icon(
                    imageVector = Icons.Default.NotificationsNone,
                    contentDescription = "Alerts and Privacy"
                  )
                }
              }

              IconButton(
                onClick = onOpenSettings,
                modifier = Modifier.testTag("dashboard_settings_button")
              ) {
                Box(
                  modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .border(
                      width = 2.dp,
                      brush = Brush.sweepGradient(
                        listOf(LogoCyanAccent, LogoPurpleSecondary, LogoCoralAccent, LogoCyanAccent)
                      ),
                      shape = CircleShape
                    )
                    .background(MaterialTheme.colorScheme.surface),
                  contentAlignment = Alignment.Center
                ) {
                  Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Profile and Settings",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                  )
                }
              }
            }
          }
        }

        // Centerpiece: Large Animated AI Orb + States + Waveform + Prompt Title
        item {
          Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
          ) {
            FuturisticAiOrb(
              orbState = orbState,
              rmsLevel = voiceState.rmsLevel,
              orbSize = 168.dp,
              onClick = { handleOrbTap() }
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
              text = when (orbState) {
                AiOrbState.IDLE -> "How can I help you today?"
                AiOrbState.LISTENING -> "Listening to $displayName..."
                AiOrbState.THINKING -> "RISHI is planning..."
                AiOrbState.SPEAKING -> "RISHI is speaking..."
              },
              style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onBackground,
              textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
              text = voiceState.partialTranscript.takeIf { orbState == AiOrbState.LISTENING && it.isNotBlank() }
                ?: orbState.hint,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Mic Ring + System Fallback + Waveform row
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
              Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 4.dp,
                border = BorderStroke(
                  2.dp,
                  Brush.sweepGradient(
                    listOf(LogoCoralAccent, LogoPurpleSecondary, LogoCyanAccent, LogoCoralAccent)
                  )
                ),
                modifier = Modifier
                  .size(58.dp)
                  .clip(CircleShape)
                  .clickable { handleOrbTap() }
                  .testTag("dashboard_voice_button")
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (orbState == AiOrbState.LISTENING || orbState == AiOrbState.SPEAKING) {
                      Icons.Default.Stop
                    } else {
                      Icons.Default.Mic
                    },
                    contentDescription = "Tap to talk to RISHI",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                  )
                }
              }

              OutlinedButton(
                onClick = {
                  runCatching { systemSpeechLauncher.launch(createSystemSpeechIntent(settings.voiceLocale)) }
                },
                modifier = Modifier
                  .height(48.dp)
                  .testTag("dashboard_system_mic_button"),
                shape = RoundedCornerShape(24.dp)
              ) {
                Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (orbState == AiOrbState.IDLE) "Tap to Talk" else orbState.name.lowercase().replaceFirstChar { it.uppercase() })
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            AnimatedAudioWaveform(
              isActive = orbState == AiOrbState.LISTENING || orbState == AiOrbState.SPEAKING || orbState == AiOrbState.THINKING,
              rmsLevel = voiceState.rmsLevel
            )
          }
        }

        // Text Input Bar with Mic & Send Buttons
        item {
          CommandComposerBar(
            value = quickCommand,
            onValueChange = { quickCommand = it },
            onSend = {
              val cmd = quickCommand
              quickCommand = ""
              onSubmitInstruction(cmd)
            },
            onVoiceClick = { handleOrbTap() },
            isBusy = isBusy
          )
        }

        // Live AI Response Card (when RISHI just answered or executed something)
        item {
          AnimatedVisibility(visible = !latestReply.isNullOrBlank()) {
            RishiCard(
              highlightBorder = true,
              containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                  )
                  Text("RISHI Response", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                TextButton(onClick = onOpenChat) {
                  Text("Full Chat")
                }
              }
              Text(
                text = latestReply.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
              )
            }
          }
        }

        // Quick Actions (2x2 Futuristic Pill Grid matching reference)
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Quick Actions", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
              Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                modifier = Modifier
                  .clip(RoundedCornerShape(50))
                  .clickable { onOpenMemory() }
                  .testTag("dashboard_memory_pill")
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                  Icon(
                    imageVector = Icons.Default.Psychology,
                    contentDescription = "Local Memories",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(15.dp)
                  )
                  Text(
                    text = "$memoryCount Memories",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.secondary
                  )
                }
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              QuickActionPillCard(
                label = "Make a Call",
                icon = Icons.Default.Call,
                iconBg = Color(0xFFFFEDE8),
                iconTint = Color(0xFFEA580C),
                onClick = onOpenCalls,
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .testTag("quick_make_call")
              )
              QuickActionPillCard(
                label = "Send Message",
                icon = Icons.AutoMirrored.Filled.Chat,
                iconBg = Color(0xFFF3E8FF),
                iconTint = LogoPurpleSecondary,
                onClick = onOpenChat,
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .testTag("quick_send_message")
              )
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              QuickActionPillCard(
                label = "Set Reminder",
                icon = Icons.Default.Alarm,
                iconBg = Color(0xFFE0F2FE),
                iconTint = LogoIndigoPrimary,
                onClick = { showReminderDialog = true },
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .testTag("quick_set_reminder")
              )
              QuickActionPillCard(
                label = "Open Apps",
                icon = Icons.Default.Apps,
                iconBg = Color(0xFFDCFCE7),
                iconTint = VerifiedEmerald,
                onClick = onOpenApps,
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
                  .testTag("quick_open_apps")
              )
            }
          }
        }

        // Smart Tasks & Pending Approvals
        item {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text("Smart Tasks", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
              OutlinedButton(
                onClick = onOpenTasks,
                modifier = Modifier.height(36.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                shape = RoundedCornerShape(50)
              ) {
                Text("See all", style = MaterialTheme.typography.labelMedium)
              }
            }

            if (pendingApprovalCount > 0) {
              val firstPending = recentTasks.first { it.overallStatus == TaskOverallStatus.AWAITING_APPROVAL.name }
              RishiCard(
                containerColor = ApprovalAmberBg.copy(alpha = 0.72f),
                highlightBorder = true,
                modifier = Modifier
                  .clip(RoundedCornerShape(22.dp))
                  .clickable { onOpenTaskExecution(firstPending.id) }
                  .testTag("dashboard_pending_approval_card")
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = "$pendingApprovalCount Task(s) Awaiting Your Approval",
                      style = MaterialTheme.typography.labelLarge,
                      color = ApprovalAmber
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                      text = firstPending.rawInstruction,
                      style = MaterialTheme.typography.bodySmall,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis
                    )
                  }
                  Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Inspect pending approval",
                    tint = ApprovalAmber
                  )
                }
              }
            }

            Row(
              modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Max),
              horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
              val leftSubtitle = upcomingScheduled.firstOrNull()?.let {
                "Reminder • ${timeFmt.format(Date(it.triggerAtMillis))}"
              } ?: "Today • Schedule"
              val leftTitle = upcomingScheduled.firstOrNull()?.title
                ?: todayEvents.firstOrNull()
                ?: "No upcoming reminders"

              val rightSubtitle = "Device • ${systemHealth.batteryPercent}% Battery"
              val rightTitle = String.format(Locale.US, "%.1f GB Storage Free", systemHealth.freeStorageGb)

              SmartSummaryTile(
                badge = leftSubtitle,
                title = leftTitle,
                tint = Color(0xFFEFF6FF),
                accent = LogoIndigoPrimary,
                onClick = onOpenTasks,
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
              )
              SmartSummaryTile(
                badge = rightSubtitle,
                title = rightTitle,
                tint = Color(0xFFFFF7ED),
                accent = Color(0xFFEA580C),
                onClick = { onSubmitInstruction("Check battery and storage") },
                modifier = Modifier
                  .weight(1f)
                  .fillMaxHeight()
              )
            }
          }
        }

        // Recent Activity
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Recent Activity", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            if (recentTasks.isEmpty()) {
              RishiCard(contentPadding = PaddingValues(14.dp)) {
                Text(
                  text = "No task history yet, $displayName. Tap the AI Orb or try \"Check battery and storage\".",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant
                )
              }
            } else {
              recentTasks.take(3).forEach { task ->
                RishiCard(
                  contentPadding = PaddingValues(14.dp),
                  modifier = Modifier
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { onOpenTaskExecution(task.id) }
                    .testTag("dashboard_task_item_${task.id}")
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                  ) {
                    Surface(
                      shape = CircleShape,
                      color = if (task.overallStatus == TaskOverallStatus.COMPLETED.name) VerifiedEmeraldBg
                      else MaterialTheme.colorScheme.primaryContainer,
                      modifier = Modifier.size(34.dp)
                    ) {
                      Box(contentAlignment = Alignment.Center) {
                        Icon(
                          imageVector = if (task.overallStatus == TaskOverallStatus.COMPLETED.name) {
                            Icons.Default.CheckCircle
                          } else {
                            Icons.Default.Schedule
                          },
                          contentDescription = null,
                          tint = if (task.overallStatus == TaskOverallStatus.COMPLETED.name) VerifiedEmerald
                          else MaterialTheme.colorScheme.primary,
                          modifier = Modifier.size(18.dp)
                        )
                      }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                      Text(
                        text = task.rawInstruction,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                      Text(
                        text = task.planSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                      )
                    }
                    Text(
                      text = timeFmt.format(Date(task.updatedAtMillis)),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  if (showReminderDialog) {
    var reminderTitle by remember { mutableStateOf("") }
    var reminderMinutes by remember { mutableStateOf("15") }

    AlertDialog(
      onDismissRequest = { showReminderDialog = false },
      title = { Text("Quick Reminder") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          OutlinedTextField(
            value = reminderTitle,
            onValueChange = { reminderTitle = it },
            label = { Text("What should I remind you about?") },
            singleLine = true
          )
          OutlinedTextField(
            value = reminderMinutes,
            onValueChange = { reminderMinutes = it.filter(Char::isDigit) },
            label = { Text("In how many minutes?") },
            singleLine = true
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (reminderTitle.isNotBlank()) {
              val mins = reminderMinutes.toIntOrNull()?.coerceAtLeast(1) ?: 15
              onSubmitInstruction("Remind me to ${reminderTitle.trim()} in $mins minutes")
              showReminderDialog = false
            }
          }
        ) {
          Text("Set Reminder")
        }
      },
      dismissButton = {
        TextButton(onClick = { showReminderDialog = false }) { Text("Cancel") }
      }
    )
  }
}

@Composable
private fun QuickActionPillCard(
  label: String,
  icon: ImageVector,
  iconBg: Color,
  iconTint: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(18.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.weight(1f)
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = iconBg,
          modifier = Modifier.size(36.dp)
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = icon,
              contentDescription = label,
              tint = iconTint,
              modifier = Modifier.size(20.dp)
            )
          }
        }
        Text(
          text = label,
          style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis
        )
      }
      Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(16.dp)
      )
    }
  }
}

@Composable
private fun SmartSummaryTile(
  badge: String,
  title: String,
  tint: Color,
  accent: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier
) {
  Surface(
    modifier = modifier
      .clip(RoundedCornerShape(18.dp))
      .clickable(onClick = onClick),
    shape = RoundedCornerShape(18.dp),
    color = tint.copy(alpha = 0.85f),
    border = BorderStroke(1.dp, accent.copy(alpha = 0.22f))
  ) {
    Column(modifier = Modifier.padding(12.dp)) {
      Text(
        text = badge,
        style = MaterialTheme.typography.labelSmall,
        color = accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = title,
        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
        color = Color(0xFF0E1320),
        maxLines = 2,
        overflow = TextOverflow.Ellipsis
      )
    }
  }
}
