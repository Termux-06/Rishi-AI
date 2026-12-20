package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CapturedNotificationItem
import com.example.data.model.IntegrationCapability
import com.example.data.model.LocalDocumentItem
import com.example.data.preferences.RishiUserSettings
import com.example.integrations.PermissionChecker
import com.example.ui.components.FuturisticBackdrop
import com.example.ui.components.RishiCard
import com.example.ui.components.RishiTopBar
import com.example.ui.theme.ApprovalAmber
import com.example.ui.theme.ApprovalAmberBg
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg

private data class AppHubEntry(
  val id: String,
  val title: String,
  val subtitle: String,
  val icon: ImageVector,
  val packageName: String?,
  val actionLabel: String,
  val quickPrompt: String?
)

@Composable
fun AppIntegrationsScreen(
  capabilities: List<IntegrationCapability>,
  workspaceDocs: List<LocalDocumentItem>,
  lastDocumentSummary: String?,
  capturedNotifications: List<CapturedNotificationItem>,
  recentCalls: List<String>,
  onImportDocumentUri: (Uri) -> Unit,
  onCreateNote: (String, String) -> Unit,
  onShareDocument: (String) -> Unit,
  onQuickCommand: (String) -> Unit = {},
  onLaunchApp: (String) -> Unit = {},
  onOpenPermissions: () -> Unit,
  onBack: (() -> Unit)? = null
) {
  val context = LocalContext.current
  val docPicker = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    uri?.let { onImportDocumentUri(it) }
  }

  var noteTitle by remember { mutableStateOf("") }
  var noteBody by remember { mutableStateOf("") }

  val appHubEntries = listOf(
    AppHubEntry(
      id = "whatsapp",
      title = "WhatsApp",
      subtitle = "Compose & send messages, read notification summaries",
      icon = Icons.AutoMirrored.Filled.Chat,
      packageName = "com.whatsapp",
      actionLabel = "Open WhatsApp",
      quickPrompt = "Summarize recent WhatsApp notifications"
    ),
    AppHubEntry(
      id = "sms",
      title = "SMS Messaging",
      subtitle = "Send approved SMS texts & open default Messages",
      icon = Icons.Default.Sms,
      packageName = null,
      actionLabel = "Draft SMS",
      quickPrompt = "Send SMS message"
    ),
    AppHubEntry(
      id = "gmail",
      title = "Gmail",
      subtitle = "Compose & send pre-filled emails without OAuth",
      icon = Icons.Default.Email,
      packageName = "com.google.android.gm",
      actionLabel = "Open Gmail",
      quickPrompt = "Send meeting details via Gmail"
    ),
    AppHubEntry(
      id = "drive",
      title = "Google Drive & Docs",
      subtitle = "Pick files via Android SAF & summarize locally offline",
      icon = Icons.Default.CloudQueue,
      packageName = "com.google.android.apps.docs",
      actionLabel = "Open Drive",
      quickPrompt = null
    ),
    AppHubEntry(
      id = "calendar",
      title = "Calendar",
      subtitle = "Schedule meetings, create events & summarize today",
      icon = Icons.Default.CalendarMonth,
      packageName = "com.google.android.calendar",
      actionLabel = "Today's Schedule",
      quickPrompt = "Summarize today's calendar schedule"
    ),
    AppHubEntry(
      id = "reminders",
      title = "Reminders & Alarms",
      subtitle = "Local exact reminders, timers & Clock alarms",
      icon = Icons.Default.Alarm,
      packageName = "com.google.android.deskclock",
      actionLabel = "Set 6:30 AM Alarm",
      quickPrompt = "Set alarm for 6:30 AM"
    ),
    AppHubEntry(
      id = "others",
      title = "Other Supported Apps",
      subtitle = "Device battery/RAM telemetry, Chrome lookup & System settings",
      icon = Icons.Default.Widgets,
      packageName = "com.android.chrome",
      actionLabel = "Device Check",
      quickPrompt = "Check battery and storage"
    )
  )

  FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = if (onBack == null) WindowInsets(0, 0, 0, 0) else WindowInsets(0, 0, 0, 0),
      topBar = {
        RishiTopBar(
          title = "Connected Apps",
          subtitle = "WhatsApp, SMS, Gmail, Drive, Calendar & System",
          onBack = onBack
        )
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter
      ) {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          // Dedicated App Integration Cards
          items(appHubEntries, key = { it.id }) { app ->
            val installed = app.packageName?.let { PermissionChecker.isPackageInstalled(context, it) } ?: true
            RishiCard(highlightBorder = app.id in listOf("whatsapp", "gmail", "drive")) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(12.dp),
                  modifier = Modifier.weight(1f)
                ) {
                  Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(42.dp)
                  ) {
                    Box(contentAlignment = Alignment.Center) {
                      Icon(
                        imageVector = app.icon,
                        contentDescription = app.title,
                        tint = MaterialTheme.colorScheme.primary
                      )
                    }
                  }
                  Column {
                    Text(app.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Text(
                      text = app.subtitle,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
                Surface(
                  shape = RoundedCornerShape(50),
                  color = if (installed) VerifiedEmeraldBg else ApprovalAmberBg
                ) {
                  Text(
                    text = if (installed) "Ready" else "Intent Fallback",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (installed) VerifiedEmerald else ApprovalAmber,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                  )
                }
              }

              Spacer(modifier = Modifier.height(10.dp))

              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (app.quickPrompt != null) {
                  OutlinedButton(
                    onClick = { onQuickCommand(app.quickPrompt) },
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .testTag("apps_action_${app.id}"),
                    shape = RoundedCornerShape(12.dp)
                  ) {
                    Text(app.actionLabel)
                  }
                }
                if (app.id == "drive") {
                  Button(
                    onClick = { docPicker.launch(arrayOf("text/*", "application/*")) },
                    modifier = Modifier
                      .weight(1f)
                      .height(48.dp)
                      .testTag("integrations_import_doc_button"),
                    shape = RoundedCornerShape(12.dp)
                  ) {
                    Text("Import & Summarize")
                  }
                }
                if (app.packageName != null) {
                  OutlinedButton(
                    onClick = { onLaunchApp(app.title) },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                  ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Launch ${app.title}", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Launch")
                  }
                }
              }
            }
          }

          if (!lastDocumentSummary.isNullOrBlank()) {
            item {
              RishiCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.4f)) {
                Text("Offline Document Summary", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                Text(lastDocumentSummary, style = MaterialTheme.typography.bodySmall)
              }
            }
          }

          // Local Workspace Notes
          item {
            RishiCard {
              Text("Local Workspace Notes", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
                value = noteTitle,
                onValueChange = { noteTitle = it },
                label = { Text("Note file name (e.g., meeting_notes)") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("workspace_note_title")
              )
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
                value = noteBody,
                onValueChange = { noteBody = it },
                label = { Text("Content to save locally") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("workspace_note_body")
              )
              Spacer(modifier = Modifier.height(10.dp))
              Button(
                onClick = {
                  if (noteTitle.isNotBlank() && noteBody.isNotBlank()) {
                    onCreateNote(noteTitle, noteBody)
                    noteTitle = ""
                    noteBody = ""
                  }
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("workspace_save_note_button"),
                shape = RoundedCornerShape(12.dp)
              ) {
                Text("Save Local Workspace Note")
              }
            }
          }

          if (workspaceDocs.isNotEmpty()) {
            items(workspaceDocs, key = { it.path }) { doc ->
              RishiCard(contentPadding = PaddingValues(12.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween
                ) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                  ) {
                    Icon(Icons.Default.Description, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                      Text(doc.name, style = MaterialTheme.typography.titleSmall)
                      Text(
                        doc.summaryPreview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2
                      )
                    }
                  }
                  IconButton(onClick = { onShareDocument(doc.name) }) {
                    Icon(Icons.Default.Share, contentDescription = "Share ${doc.name}")
                  }
                }
              }
            }
          }

          if (capturedNotifications.isNotEmpty()) {
            item {
              RishiCard {
                Text("Captured Alerts (${capturedNotifications.size})", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                capturedNotifications.take(4).forEach { n ->
                  Text("• [${n.appLabel}] ${n.title}: ${n.body}", style = MaterialTheme.typography.bodySmall)
                }
              }
            }
          }

          item {
            OutlinedButton(
              onClick = onOpenPermissions,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
              shape = RoundedCornerShape(14.dp)
            ) {
              Text("Review App Permissions & Notification Reader")
            }
          }
        }
      }
    }
  }
}

@Composable
fun ConnectedAccountsScreen(
  settings: RishiUserSettings,
  onUpdateDisplayName: (String) -> Unit,
  onLaunchApp: (String) -> Unit,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  var nameInput by remember(settings.userDisplayName) { mutableStateOf(settings.userDisplayName) }

  val bridges = listOf(
    Triple("WhatsApp", "com.whatsapp", "Pre-filled chat & share intents"),
    Triple("Gmail", "com.google.android.gm", "No-OAuth mailto compose drafts"),
    Triple("Google Drive", "com.google.android.apps.docs", "SAF picker & app handoff"),
    Triple("Google Calendar", "com.google.android.calendar", "Local CalendarContract provider"),
    Triple("Clock / Alarms", "com.google.android.deskclock", "AlarmClock system intents"),
    Triple("Chrome Browser", "com.android.chrome", "Opt-in Web Research target")
  )

  FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        RishiTopBar(
          title = "Connected Accounts & Bridges",
          subtitle = "Zero OAuth • Device-local profile",
          onBack = onBack
        )
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter
      ) {
        LazyColumn(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          item {
            RishiCard(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)) {
              Text("No-OAuth Privacy Architecture", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                "RISHI AI never stores Google passwords, OAuth tokens, or cloud credentials. External apps are bridged safely via Android system Intents and device ContentProviders.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }

          item {
            RishiCard {
              Text("Local Device Profile", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("Your preferred name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
              )
              Spacer(modifier = Modifier.height(10.dp))
              Button(
                onClick = { onUpdateDisplayName(nameInput) },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("accounts_save_name_button"),
                shape = RoundedCornerShape(14.dp)
              ) {
                Text("Save Local Profile Name")
              }
            }
          }

          items(bridges) { (label, pkg, mode) ->
            val installed = PermissionChecker.isPackageInstalled(context, pkg)
            RishiCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(label, style = MaterialTheme.typography.titleMedium)
                  Text(mode, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  Text(
                    text = if (installed) "Installed ($pkg)" else "Not detected (System fallback active)",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (installed) VerifiedEmerald else ApprovalAmber
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                  onClick = { onLaunchApp(label) },
                  modifier = Modifier
                    .height(48.dp)
                    .testTag("launch_bridge_$label"),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open $label")
                  Spacer(modifier = Modifier.width(4.dp))
                  Text("Open")
                }
              }
            }
          }
        }
      }
    }
  }
}
