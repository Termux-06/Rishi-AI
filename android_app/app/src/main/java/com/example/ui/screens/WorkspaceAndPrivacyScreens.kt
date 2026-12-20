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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.MemoryItemEntity
import com.example.data.local.entity.PrivacyAuditEntity
import com.example.data.model.AiModelProfile
import com.example.data.model.LanguagePreference
import com.example.data.model.MemoryCategory
import com.example.data.preferences.RishiUserSettings
import com.example.integrations.PermissionStatusItem
import com.example.ui.components.LogoAvatar
import com.example.ui.components.RishiCard
import com.example.ui.components.RishiTopBar
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun MemoryManagementScreen(
  memories: List<MemoryItemEntity>,
  onSaveMemory: (MemoryCategory, String, String) -> Unit,
  onDeleteMemory: (Long) -> Unit,
  onBack: () -> Unit
) {
  var searchQuery by remember { mutableStateOf("") }
  var showAddDialog by remember { mutableStateOf(false) }

  val filtered = remember(memories, searchQuery) {
    if (searchQuery.isBlank()) memories
    else memories.filter {
      it.memoryKey.contains(searchQuery, ignoreCase = true) ||
        it.memoryValue.contains(searchQuery, ignoreCase = true)
    }
  }

  com.example.ui.components.FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        RishiTopBar(
          title = "Memory Management",
          subtitle = "Local-only personal facts & contact aliases",
          onBack = onBack
        )
      },
      floatingActionButton = {
        FloatingActionButton(
          onClick = { showAddDialog = true },
          modifier = Modifier.testTag("memory_add_fab")
        ) {
          Icon(Icons.Default.Add, contentDescription = "Add local memory")
        }
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
        contentAlignment = Alignment.TopCenter
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
        ) {
      OutlinedTextField(
        value = searchQuery,
        onValueChange = { searchQuery = it },
        label = { Text("Search saved memories or aliases") },
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp)
          .testTag("memory_search_field")
      )

      if (filtered.isEmpty()) {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
          contentAlignment = Alignment.Center
        ) {
          RishiCard {
            Text("No local memories saved yet", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              "Tap + to add contact aliases (like Anna → Karthik) or say \"Remember that my office is in Chennai\".",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      } else {
        LazyColumn(
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          items(filtered, key = { it.id }) { item ->
            val cat = runCatching { MemoryCategory.valueOf(item.category) }
              .getOrDefault(MemoryCategory.FACT)
            RishiCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = cat.label.uppercase(Locale.US),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(item.memoryKey, style = MaterialTheme.typography.titleMedium)
                  Text(
                    item.memoryValue,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                IconButton(
                  onClick = { onDeleteMemory(item.id) },
                  modifier = Modifier.testTag("delete_memory_${item.id}")
                ) {
                  Icon(Icons.Default.DeleteOutline, contentDescription = "Delete memory")
                }
              }
            }
          }
        }
      }
    }
  }
}
}

  if (showAddDialog) {
    var selectedCategory by remember { mutableStateOf(MemoryCategory.CONTACT_ALIAS) }
    var keyText by remember { mutableStateOf("") }
    var valText by remember { mutableStateOf("") }

    AlertDialog(
      onDismissRequest = { showAddDialog = false },
      title = { Text("Add Local Memory") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(MemoryCategory.entries) { cat ->
              FilterChip(
                selected = selectedCategory == cat,
                onClick = { selectedCategory = cat },
                label = { Text(cat.label) }
              )
            }
          }
          OutlinedTextField(
            value = keyText,
            onValueChange = { keyText = it },
            label = { Text("Key / Alias (e.g., Anna)") },
            singleLine = true,
            modifier = Modifier.testTag("memory_dialog_key")
          )
          OutlinedTextField(
            value = valText,
            onValueChange = { valText = it },
            label = { Text("Value (e.g., Karthik)") },
            modifier = Modifier.testTag("memory_dialog_value")
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            if (keyText.isNotBlank() && valText.isNotBlank()) {
              onSaveMemory(selectedCategory, keyText, valText)
              showAddDialog = false
            }
          },
          modifier = Modifier.testTag("memory_dialog_save")
        ) {
          Text("Save")
        }
      },
      dismissButton = {
        TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
      }
    )
  }
}

@Composable
fun SettingsScreen(
  settings: RishiUserSettings,
  memoryCount: Int = 0,
  onUpdateUserName: (String) -> Unit = {},
  onSelectLanguage: (LanguagePreference) -> Unit,
  onToggleDarkTheme: (Boolean) -> Unit = {},
  onToggleSpeakBack: (Boolean) -> Unit,
  onChangeTtsRate: (Float) -> Unit,
  onSelectVoiceLocale: (String) -> Unit = {},
  onSelectAiModelProfile: (AiModelProfile) -> Unit = {},
  onToggleTrustedLowRisk: (Boolean) -> Unit,
  onToggleWebAgent: (Boolean) -> Unit,
  onClearChats: () -> Unit = {},
  onClearHistory: () -> Unit = {},
  onClearCallRecords: () -> Unit = {},
  onWipeAllData: () -> Unit = {},
  onOpenMemory: () -> Unit = {},
  onOpenPrivacy: () -> Unit,
  onOpenPermissions: () -> Unit,
  onBack: (() -> Unit)?
) {
  var nameDraft by remember(settings.userDisplayName) { mutableStateOf(settings.userDisplayName) }
  var showWipeConfirm by remember { mutableStateOf(false) }

  com.example.ui.components.FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
      topBar = {
        RishiTopBar(
          title = "Settings",
          subtitle = "Language, Theme, Voice, AI Model & Privacy",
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
            .widthIn(max = 680.dp)
            .testTag("settings_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          // Brand Identity & User Profile (Logo locked to authentic RISHI AI emblem)
          item {
            RishiCard(highlightBorder = true) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
              ) {
                LogoAvatar(size = 52.dp)
                Column(modifier = Modifier.weight(1f)) {
                  Text("RISHI AI Profile", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "Personal offline assistant configured for ${settings.userDisplayName.ifBlank { "Friend" }}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
              }
              Spacer(modifier = Modifier.height(10.dp))
              OutlinedTextField(
                value = nameDraft,
                onValueChange = { nameDraft = it },
                label = { Text("Your Name") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("settings_name_input")
              )
              Spacer(modifier = Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                  onClick = { onUpdateUserName(nameDraft) },
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("settings_save_name_button"),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Save Name")
                }
                OutlinedButton(
                  onClick = onOpenMemory,
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("settings_open_memory"),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Memories ($memoryCount)")
                }
              }
            }
          }

          // Language Selection (Tamil, English, Thanglish, Auto)
          item {
            RishiCard {
              Text("Language Selection", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(6.dp))
              LanguagePreference.entries.forEach { pref ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  RadioButton(
                    selected = settings.languagePreference == pref,
                    onClick = { onSelectLanguage(pref) }
                  )
                  Text(pref.label, style = MaterialTheme.typography.bodyMedium)
                }
              }
            }
          }

          // Light / Dark Theme
          item {
            RishiCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Dark Futuristic Theme", style = MaterialTheme.typography.titleMedium)
                  Text(
                    if (settings.darkThemeEnabled) "Dark HUD active" else "Light Futuristic theme active (Default)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                Switch(
                  checked = settings.darkThemeEnabled,
                  onCheckedChange = onToggleDarkTheme,
                  modifier = Modifier.testTag("settings_dark_theme_switch")
                )
              }
            }
          }

          // Voice Settings
          item {
            RishiCard {
              Text("Voice Settings", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(8.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Text("Voice Speak-Back (TTS)", style = MaterialTheme.typography.titleSmall)
                Switch(
                  checked = settings.voiceSpeakBackEnabled,
                  onCheckedChange = onToggleSpeakBack,
                  modifier = Modifier.testTag("settings_tts_switch")
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Speech Rate: ${String.format(Locale.US, "%.1fx", settings.ttsSpeechRate)}",
                style = MaterialTheme.typography.bodySmall
              )
              Slider(
                value = settings.ttsSpeechRate,
                onValueChange = onChangeTtsRate,
                valueRange = 0.6f..1.5f
              )
              Spacer(modifier = Modifier.height(6.dp))
              Text("Speech Recognition Locale", style = MaterialTheme.typography.labelMedium)
              Spacer(modifier = Modifier.height(6.dp))
              LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val locales = listOf("en-IN" to "English (India)", "ta-IN" to "தமிழ் (India)", "en-US" to "English (US)")
                items(locales) { (code, label) ->
                  FilterChip(
                    selected = settings.voiceLocale == code,
                    onClick = { onSelectVoiceLocale(code) },
                    label = { Text(label) }
                  )
                }
              }
            }
          }

          // AI Model Settings
          item {
            RishiCard {
              Text("AI Model Settings (Local On-Device)", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(6.dp))
              AiModelProfile.entries.forEach { profile ->
                Row(
                  modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  RadioButton(
                    selected = settings.aiModelProfile == profile,
                    onClick = { onSelectAiModelProfile(profile) }
                  )
                  Column {
                    Text(profile.label, style = MaterialTheme.typography.bodyMedium)
                    Text(
                      profile.description,
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
              }
            }
          }

          // Offline Mode & Security Policy
          item {
            RishiCard {
              Text("Offline Mode & Automation", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(10.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Strict 100% Offline Mode", style = MaterialTheme.typography.titleSmall)
                  Text(
                    "Blocks all external browser/web lookups. Turn OFF to allow opt-in Web Research.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                Switch(
                  checked = !settings.webAgentEnabled,
                  onCheckedChange = { offline -> onToggleWebAgent(!offline) },
                  modifier = Modifier.testTag("settings_web_agent_switch")
                )
              }
              Spacer(modifier = Modifier.height(12.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Trusted Low-Risk Automations", style = MaterialTheme.typography.titleSmall)
                  Text(
                    "Auto-run read-only device checks & reminders. Calls, SMS, WhatsApp & Email ALWAYS require approval.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                Switch(
                  checked = settings.trustedLowRiskAutomations,
                  onCheckedChange = onToggleTrustedLowRisk,
                  modifier = Modifier.testTag("settings_trusted_switch")
                )
              }
            }
          }

          // Privacy, Local Storage & App Permissions
          item {
            RishiCard {
              Text("Privacy, Storage & App Permissions", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(10.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                  onClick = onOpenPermissions,
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("settings_open_permissions"),
                  shape = RoundedCornerShape(14.dp)
                ) {
                  Text("App Permissions")
                }
                OutlinedButton(
                  onClick = onOpenPrivacy,
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("settings_open_privacy"),
                  shape = RoundedCornerShape(14.dp)
                ) {
                  Text("Privacy & Storage")
                }
              }
            }
          }

          // Delete Personal Data
          item {
            RishiCard(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f)) {
              Text("Delete Personal Data", style = MaterialTheme.typography.titleMedium, color = ErrorCrimson)
              Spacer(modifier = Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = onClearChats,
                  modifier = Modifier.weight(1f).height(48.dp),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Clear Chats")
                }
                OutlinedButton(
                  onClick = onClearCallRecords,
                  modifier = Modifier.weight(1f).height(48.dp),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Clear Calls")
                }
              }
              Spacer(modifier = Modifier.height(8.dp))
              Button(
                onClick = { showWipeConfirm = true },
                colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("settings_wipe_all_button"),
                shape = RoundedCornerShape(12.dp)
              ) {
                Icon(Icons.Default.DeleteForever, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Delete All Personal Data")
              }
            }
          }
        }
      }
    }
  }

  if (showWipeConfirm) {
    AlertDialog(
      onDismissRequest = { showWipeConfirm = false },
      title = { Text("Delete All Personal Data?") },
      text = {
        Text("This permanently deletes all saved chats, memories, call recordings, tasks, and reminders from this device.")
      },
      confirmButton = {
        Button(
          onClick = {
            onWipeAllData()
            showWipeConfirm = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson)
        ) {
          Text("Delete All")
        }
      },
      dismissButton = {
        TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
      }
    )
  }
}

@Composable
fun PrivacyDashboardScreen(
  messageCount: Int,
  taskCount: Int,
  memoryCount: Int,
  capturedNotifCount: Int,
  permissions: List<PermissionStatusItem>,
  auditLogs: List<PrivacyAuditEntity>,
  onExportJsonUri: (Uri) -> Unit,
  onClearChats: () -> Unit,
  onClearHistory: () -> Unit,
  onClearNotifs: () -> Unit,
  onWipeAll: () -> Unit,
  onBack: () -> Unit
) {
  var showWipeConfirm by remember { mutableStateOf(false) }

  val exportLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json")
  ) { uri ->
    uri?.let { onExportJsonUri(it) }
  }

  val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
  val grantedCount = permissions.count { it.isGranted }

  com.example.ui.components.FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      topBar = {
        RishiTopBar(
          title = "Privacy Dashboard",
          subtitle = "Zero-Cloud On-Device Audit & Wipe",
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
        RishiCard(containerColor = VerifiedEmeraldBg.copy(alpha = 0.6f)) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Lock, contentDescription = "Privacy Verified", tint = VerifiedEmerald)
            Text("On-Device Storage Guaranteed", style = MaterialTheme.typography.titleMedium, color = VerifiedEmerald)
          }
          Spacer(modifier = Modifier.height(6.dp))
          Text(
            "All conversations, NLU planning, memories, and task logs reside exclusively in local SQLite/DataStore. Zero cloud uploads or OAuth tokens.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
          )
        }
      }

      item {
        RishiCard {
          Text("Local Data Footprint", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(10.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            FootprintMetric("Messages", messageCount.toString())
            FootprintMetric("Tasks", taskCount.toString())
            FootprintMetric("Memories", memoryCount.toString())
            FootprintMetric("Alerts", capturedNotifCount.toString())
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            "Active Permissions: $grantedCount of ${permissions.size}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }

      item {
        RishiCard {
          Text("Data Inspection & Deletion Controls", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(10.dp))
          OutlinedButton(
            onClick = { exportLauncher.launch("rishi_ai_local_export.json") },
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("privacy_export_button"),
            shape = RoundedCornerShape(12.dp)
          ) {
            Icon(Icons.Default.Download, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Export Local Archive (JSON)")
          }
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = onClearChats,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("privacy_clear_chats"),
              shape = RoundedCornerShape(12.dp)
            ) {
              Text("Clear Chats")
            }
            OutlinedButton(
              onClick = onClearHistory,
              modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("privacy_clear_tasks"),
              shape = RoundedCornerShape(12.dp)
            ) {
              Text("Clear Tasks")
            }
          }
          if (capturedNotifCount > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
              onClick = onClearNotifs,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
              shape = RoundedCornerShape(12.dp)
            ) {
              Text("Clear Notification Vault")
            }
          }
          Spacer(modifier = Modifier.height(10.dp))
          Button(
            onClick = { showWipeConfirm = true },
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("privacy_wipe_all_button"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson)
          ) {
            Icon(Icons.Default.DeleteForever, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Wipe All Local Data")
          }
        }
      }

      item {
        Text("Recent Local Audit Trail", style = MaterialTheme.typography.titleMedium)
      }

      if (auditLogs.isEmpty()) {
        item {
          Text(
            "No audit events recorded yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      } else {
        items(auditLogs.take(25), key = { it.id }) { log ->
          RishiCard(contentPadding = PaddingValues(12.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(log.actionTitle, style = MaterialTheme.typography.titleSmall)
              Text(
                fmt.format(Date(log.timestampMillis)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
            Spacer(modifier = Modifier.height(2.dp))
            Text(log.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }
  }
}
}

  if (showWipeConfirm) {
    AlertDialog(
      onDismissRequest = { showWipeConfirm = false },
      title = { Text("Wipe All Local Data?") },
      text = {
        Text("This permanently deletes all saved chats, memories, task logs, and reminders from this device. Settings remain intact.")
      },
      confirmButton = {
        Button(
          onClick = {
            onWipeAll()
            showWipeConfirm = false
          },
          colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
          modifier = Modifier.testTag("privacy_confirm_wipe_button")
        ) {
          Text("Wipe Everything")
        }
      },
      dismissButton = {
        TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
      }
    )
  }
}

@Composable
private fun FootprintMetric(label: String, value: String) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
  }
}
