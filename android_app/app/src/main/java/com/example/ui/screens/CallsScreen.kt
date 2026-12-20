package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallMissed
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneCallback
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.entity.CallRecordEntity
import com.example.data.local.entity.ScheduledActionEntity
import com.example.data.model.CallLogEntry
import com.example.data.model.ContactMatch
import com.example.data.model.TaskDomain
import com.example.data.preferences.RishiUserSettings
import com.example.integrations.LiveCallStatus
import com.example.integrations.PermissionChecker
import com.example.ui.components.FuturisticBackdrop
import com.example.ui.components.RishiCard
import com.example.ui.components.RishiTopBar
import com.example.ui.theme.ApprovalAmber
import com.example.ui.theme.ApprovalAmberBg
import com.example.ui.theme.ErrorCrimson
import com.example.ui.theme.VerifiedEmerald
import com.example.ui.theme.VerifiedEmeraldBg
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CallsScreen(
  settings: RishiUserSettings,
  callRecords: List<CallRecordEntity>,
  liveCallStatus: LiveCallStatus,
  playingRecordId: Long?,
  callLogEntries: List<CallLogEntry>,
  contacts: List<ContactMatch>,
  scheduledActions: List<ScheduledActionEntity>,
  onToggleAutoAttend: (Boolean) -> Unit,
  onSaveAiScript: (String) -> Unit,
  onPlaceAiCall: (name: String, phone: String, script: String) -> Unit,
  onScheduleCall: (name: String, phone: String, triggerAtMillis: Long, note: String) -> Unit,
  onCancelScheduledCall: (Long) -> Unit,
  onStartTestRecording: (String) -> Unit,
  onStopActiveRecording: () -> Unit,
  onTogglePlayRecord: (CallRecordEntity) -> Unit,
  onDeleteCallRecord: (Long) -> Unit,
  onOpenPermissions: () -> Unit
) {
  val context = LocalContext.current
  var selectedSubTab by rememberSaveable { mutableStateOf("RECORDINGS") }
  var aiScriptDraft by remember(settings.aiCallGreetingScript) { mutableStateOf(settings.aiCallGreetingScript) }
  var outgoingTarget by rememberSaveable { mutableStateOf("") }
  var outgoingScript by rememberSaveable { mutableStateOf("") }
  var contactSearch by rememberSaveable { mutableStateOf("") }
  var scheduleMinutes by rememberSaveable { mutableStateOf("30") }
  var scheduleNote by rememberSaveable { mutableStateOf("") }

  val callPermLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestMultiplePermissions()
  ) { results ->
    val answerGranted = results[Manifest.permission.ANSWER_PHONE_CALLS] ?: true
    if (answerGranted) {
      onToggleAutoAttend(true)
    }
  }

  val scheduledCalls = remember(scheduledActions) {
    scheduledActions.filter { it.domain == TaskDomain.CALLS.name && it.status == "SCHEDULED" }
  }
  val unknownCalls = remember(callLogEntries) {
    callLogEntries.filter { it.isUnknown }
  }
  val filteredContacts = remember(contacts, contactSearch) {
    if (contactSearch.isBlank()) contacts
    else contacts.filter {
      it.displayName.contains(contactSearch, ignoreCase = true) ||
        (it.phoneNumber?.contains(contactSearch) == true)
    }
  }

  val fmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }

  FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = WindowInsets(0, 0, 0, 0),
      topBar = {
        RishiTopBar(
          title = "AI Calls & Voice Log",
          subtitle = "Auto-Attend, Outgoing AI Speaker & Recordings"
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
            .testTag("calls_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          // Live AI Call Recording Banner
          if (liveCallStatus.isActive) {
            item {
              RishiCard(
                highlightBorder = true,
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
              ) {
                Row(
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                  Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                  Text(
                    text = "LIVE AI CALL: ${liveCallStatus.targetName}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                  )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(liveCallStatus.statusText, style = MaterialTheme.typography.bodySmall)
                if (liveCallStatus.liveTranscript.isNotBlank()) {
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    text = "Heard: \"${liveCallStatus.liveTranscript}\"",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                  onClick = onStopActiveRecording,
                  colors = ButtonDefaults.buttonColors(containerColor = ErrorCrimson),
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("calls_stop_recording_button"),
                  shape = RoundedCornerShape(14.dp)
                ) {
                  Icon(Icons.Default.Stop, contentDescription = null)
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Stop & Save Call Recording")
                }
              }
            }
          }

          // AI Auto-Attend Control Card
          item {
            val hasPhonePerms = PermissionChecker.hasPermission(context, Manifest.permission.READ_PHONE_STATE) &&
              PermissionChecker.hasPermission(context, Manifest.permission.RECORD_AUDIO)

            RishiCard(highlightBorder = settings.autoAttendIncomingCalls) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = "AI Auto-Attend Incoming Calls",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                  )
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(
                    text = if (settings.autoAttendIncomingCalls) {
                      "ARMED: Incoming calls will be answered, RISHI speaks your greeting on speaker, and records caller audio locally."
                    } else {
                      "OFF: Turn on when you want RISHI to answer incoming calls for you."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                  checked = settings.autoAttendIncomingCalls,
                  onCheckedChange = { wantEnable ->
                    if (wantEnable && !hasPhonePerms) {
                      val perms = buildList {
                        add(Manifest.permission.READ_PHONE_STATE)
                        add(Manifest.permission.RECORD_AUDIO)
                        add(Manifest.permission.CALL_PHONE)
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                          add(Manifest.permission.ANSWER_PHONE_CALLS)
                        }
                      }.toTypedArray()
                      callPermLauncher.launch(perms)
                    } else {
                      onToggleAutoAttend(wantEnable)
                    }
                  },
                  modifier = Modifier.testTag("calls_auto_attend_switch")
                )
              }

              Spacer(modifier = Modifier.height(10.dp))

              OutlinedTextField(
                value = aiScriptDraft,
                onValueChange = { aiScriptDraft = it },
                label = { Text("AI Call Greeting / Instructions ({name} = your name)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("calls_ai_script_input")
              )

              Spacer(modifier = Modifier.height(8.dp))

              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                  onClick = { onSaveAiScript(aiScriptDraft) },
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("calls_save_script_button"),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Save Script")
                }
                OutlinedButton(
                  onClick = { onStartTestRecording(aiScriptDraft) },
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("calls_test_recorder_button"),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Icon(Icons.Default.RecordVoiceOver, contentDescription = null, modifier = Modifier.size(16.dp))
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Test Speak & Record")
                }
              }

              if (!hasPhonePerms) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                  onClick = onOpenPermissions,
                  modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                  shape = RoundedCornerShape(12.dp)
                ) {
                  Text("Grant Call, Auto-Answer & Mic Permissions")
                }
              }
            }
          }

          // Outgoing AI Call Composer
          item {
            RishiCard {
              Text("Make Outgoing AI Call", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
              Spacer(modifier = Modifier.height(4.dp))
              Text(
                "Enter contact name or phone number and tell RISHI what to speak when the call connects.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
                value = outgoingTarget,
                onValueChange = { outgoingTarget = it },
                label = { Text("Phone number or contact name") },
                singleLine = true,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("calls_outgoing_number_input")
              )
              Spacer(modifier = Modifier.height(8.dp))
              OutlinedTextField(
                value = outgoingScript,
                onValueChange = { outgoingScript = it },
                label = { Text("What should RISHI say? (optional)") },
                minLines = 2,
                maxLines = 3,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("calls_outgoing_script_input")
              )
              Spacer(modifier = Modifier.height(10.dp))
              Button(
                onClick = {
                  if (outgoingTarget.isNotBlank()) {
                    val matched = contacts.firstOrNull {
                      it.displayName.equals(outgoingTarget.trim(), ignoreCase = true) ||
                        it.displayName.contains(outgoingTarget.trim(), ignoreCase = true)
                    }
                    val phone = matched?.phoneNumber ?: outgoingTarget.trim()
                    val name = matched?.displayName ?: outgoingTarget.trim()
                    onPlaceAiCall(name, phone, outgoingScript)
                  }
                },
                enabled = outgoingTarget.isNotBlank(),
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("calls_place_ai_call_button"),
                shape = RoundedCornerShape(14.dp)
              ) {
                Icon(Icons.Default.Call, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Call with AI Assistant")
              }
            }
          }

          // Sub-Tabs covering Recordings, Recent Calls, Unknown Callers, Saved Contacts, Schedule Calls
          item {
            val subTabs = listOf(
              "RECORDINGS" to "Recordings (${callRecords.size})",
              "RECENT" to "Recent (${callLogEntries.size})",
              "UNKNOWN" to "Unknown (${unknownCalls.size})",
              "CONTACTS" to "Contacts (${contacts.size})",
              "SCHEDULE" to "Schedule (${scheduledCalls.size})"
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              items(subTabs) { (key, label) ->
                FilterChip(
                  selected = selectedSubTab == key,
                  onClick = { selectedSubTab = key },
                  label = { Text(label) },
                  modifier = Modifier.testTag("calls_tab_$key")
                )
              }
            }
          }

          when (selectedSubTab) {
            "RECORDINGS" -> {
              if (callRecords.isEmpty()) {
                item {
                  RishiCard {
                    Text("No AI Call Recordings Yet", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                      "When RISHI answers an incoming call or places an outgoing AI call, the spoken script, caller transcript, and recorded voice clip appear here.",
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                  }
                }
              } else {
                items(callRecords, key = { it.id }) { rec ->
                  val isPlaying = playingRecordId == rec.id
                  RishiCard(highlightBorder = isPlaying) {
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
                        Surface(
                          shape = CircleShape,
                          color = if (rec.direction == "INCOMING_AI") VerifiedEmeraldBg else MaterialTheme.colorScheme.primaryContainer,
                          modifier = Modifier.size(38.dp)
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            Icon(
                              imageVector = Icons.Default.PhoneCallback,
                              contentDescription = null,
                              tint = if (rec.direction == "INCOMING_AI") VerifiedEmerald else MaterialTheme.colorScheme.primary,
                              modifier = Modifier.size(18.dp)
                            )
                          }
                        }
                        Column {
                          Text(
                            text = rec.callerName.ifBlank { rec.phoneNumber },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                          )
                          Text(
                            text = "${rec.direction.replace('_', ' ')} • ${rec.durationSeconds}s • ${fmt.format(Date(rec.timestampMillis))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                          )
                        }
                      }

                      IconButton(
                        onClick = { onDeleteCallRecord(rec.id) },
                        modifier = Modifier.testTag("delete_call_rec_${rec.id}")
                      ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete recording")
                      }
                    }

                    if (rec.aiScriptSpoken.isNotBlank()) {
                      Spacer(modifier = Modifier.height(8.dp))
                      Text(
                        text = "AI Spoke: ${rec.aiScriptSpoken}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                      )
                    }

                    if (rec.callerTranscript.isNotBlank()) {
                      Spacer(modifier = Modifier.height(4.dp))
                      Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                      ) {
                        Text(
                          text = "What was spoken: ${rec.callerTranscript}",
                          style = MaterialTheme.typography.bodySmall,
                          modifier = Modifier.padding(10.dp)
                        )
                      }
                    }

                    if (rec.audioFilePath.isNotBlank()) {
                      Spacer(modifier = Modifier.height(10.dp))
                      Button(
                        onClick = { onTogglePlayRecord(rec) },
                        modifier = Modifier
                          .fillMaxWidth()
                          .height(48.dp)
                          .testTag("play_call_rec_${rec.id}"),
                        shape = RoundedCornerShape(12.dp)
                      ) {
                        Icon(
                          imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                          contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isPlaying) "Stop Playback" else "Play Recorded Voice (${rec.durationSeconds}s)")
                      }
                    }
                  }
                }
              }
            }

            "RECENT", "UNKNOWN" -> {
              val source = if (selectedSubTab == "UNKNOWN") unknownCalls else callLogEntries
              if (source.isEmpty()) {
                item {
                  RishiCard {
                    Text(
                      text = if (PermissionChecker.hasPermission(context, Manifest.permission.READ_CALL_LOG)) {
                        if (selectedSubTab == "UNKNOWN") "No unknown callers in recent history."
                        else "No recent call log entries found."
                      } else {
                        "Call Log permission is not granted yet. Grant READ_CALL_LOG to inspect recent & unknown callers."
                      },
                      style = MaterialTheme.typography.bodyMedium
                    )
                    if (!PermissionChecker.hasPermission(context, Manifest.permission.READ_CALL_LOG)) {
                      Spacer(modifier = Modifier.height(8.dp))
                      OutlinedButton(onClick = onOpenPermissions, modifier = Modifier.height(48.dp)) {
                        Text("Grant Call Log Access")
                      }
                    }
                  }
                }
              } else {
                items(source, key = { it.id }) { entry ->
                  RishiCard(contentPadding = PaddingValues(14.dp)) {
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
                        Surface(
                          shape = CircleShape,
                          color = if (entry.isUnknown) ApprovalAmberBg else MaterialTheme.colorScheme.surfaceVariant,
                          modifier = Modifier.size(36.dp)
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            Icon(
                              imageVector = when {
                                entry.isUnknown -> Icons.Default.WarningAmber
                                entry.callType == "MISSED" -> Icons.Default.CallMissed
                                entry.callType == "OUTGOING" -> Icons.AutoMirrored.Filled.CallMade
                                else -> Icons.AutoMirrored.Filled.CallReceived
                              },
                              contentDescription = entry.callType,
                              tint = if (entry.isUnknown) ApprovalAmber else MaterialTheme.colorScheme.primary,
                              modifier = Modifier.size(18.dp)
                            )
                          }
                        }
                        Column {
                          Text(entry.displayName, style = MaterialTheme.typography.titleSmall)
                          Text(
                            text = "${entry.number} • ${entry.callType} • ${fmt.format(Date(entry.timestampMillis))}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                          )
                        }
                      }
                      OutlinedButton(
                        onClick = { onPlaceAiCall(entry.displayName, entry.number, outgoingScript) },
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                      ) {
                        Text("Call")
                      }
                    }
                  }
                }
              }
            }

            "CONTACTS" -> {
              item {
                OutlinedTextField(
                  value = contactSearch,
                  onValueChange = { contactSearch = it },
                  label = { Text("Search saved contacts") },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth()
                )
              }
              if (filteredContacts.isEmpty()) {
                item {
                  RishiCard {
                    Text(
                      text = if (PermissionChecker.hasPermission(context, Manifest.permission.READ_CONTACTS)) {
                        "No matching contacts found."
                      } else {
                        "Contacts permission not granted. Grant READ_CONTACTS to browse saved contacts."
                      },
                      style = MaterialTheme.typography.bodyMedium
                    )
                  }
                }
              } else {
                items(filteredContacts, key = { it.id }) { contact ->
                  RishiCard(contentPadding = PaddingValues(14.dp)) {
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
                        Surface(
                          shape = CircleShape,
                          color = MaterialTheme.colorScheme.primaryContainer,
                          modifier = Modifier.size(36.dp)
                        ) {
                          Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                          }
                        }
                        Column {
                          Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                          Text(
                            text = contact.phoneNumber ?: "No phone number",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                          )
                        }
                      }
                      OutlinedButton(
                        onClick = {
                          outgoingTarget = contact.displayName
                          onPlaceAiCall(contact.displayName, contact.phoneNumber.orEmpty(), outgoingScript)
                        },
                        enabled = !contact.phoneNumber.isNullOrBlank(),
                        modifier = Modifier.height(48.dp),
                        shape = RoundedCornerShape(12.dp)
                      ) {
                        Text("AI Call")
                      }
                    }
                  }
                }
              }
            }

            "SCHEDULE" -> {
              item {
                RishiCard {
                  Text("Schedule a Call", style = MaterialTheme.typography.titleSmall)
                  Spacer(modifier = Modifier.height(8.dp))
                  OutlinedTextField(
                    value = outgoingTarget,
                    onValueChange = { outgoingTarget = it },
                    label = { Text("Who should we call?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                  )
                  Spacer(modifier = Modifier.height(8.dp))
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                      value = scheduleMinutes,
                      onValueChange = { scheduleMinutes = it.filter(Char::isDigit) },
                      label = { Text("In mins") },
                      singleLine = true,
                      modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                      value = scheduleNote,
                      onValueChange = { scheduleNote = it },
                      label = { Text("Call topic") },
                      singleLine = true,
                      modifier = Modifier.weight(2f)
                    )
                  }
                  Spacer(modifier = Modifier.height(10.dp))
                  Button(
                    onClick = {
                      if (outgoingTarget.isNotBlank()) {
                        val mins = scheduleMinutes.toIntOrNull()?.coerceAtLeast(1) ?: 30
                        onScheduleCall(
                          outgoingTarget.trim(),
                          outgoingTarget.trim(),
                          System.currentTimeMillis() + mins * 60_000L,
                          scheduleNote
                        )
                        scheduleNote = ""
                      }
                    },
                    enabled = outgoingTarget.isNotBlank(),
                    modifier = Modifier
                      .fillMaxWidth()
                      .height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                  ) {
                    Icon(Icons.Default.Schedule, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Schedule Call Reminder")
                  }
                }
              }

              items(scheduledCalls, key = { it.id }) { sched ->
                RishiCard(contentPadding = PaddingValues(14.dp)) {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text(sched.title, style = MaterialTheme.typography.titleSmall)
                      Text(
                        text = "${fmt.format(Date(sched.triggerAtMillis))} • ${sched.payloadText}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                      )
                    }
                    OutlinedButton(
                      onClick = { onCancelScheduledCall(sched.id) },
                      modifier = Modifier.height(48.dp),
                      shape = RoundedCornerShape(12.dp)
                    ) {
                      Text("Cancel")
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
}
