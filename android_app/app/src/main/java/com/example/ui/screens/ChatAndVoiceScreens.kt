package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ai.VoiceEngineState
import com.example.data.local.entity.ConversationEntity
import com.example.data.model.DetectedLanguage
import com.example.integrations.PermissionChecker
import com.example.ui.components.CommandComposerBar
import com.example.ui.components.FuturisticBackdrop
import com.example.ui.components.FuturisticOrbRing
import com.example.ui.components.LanguagePill
import com.example.ui.components.RishiCard
import com.example.ui.components.RishiTopBar

@Composable
fun ChatScreen(
  userName: String,
  messages: List<ConversationEntity>,
  isBusy: Boolean,
  onSendMessage: (String) -> Unit,
  onOpenVoice: () -> Unit,
  onOpenTaskExecution: (Long) -> Unit,
  onClearChat: () -> Unit,
  onBack: (() -> Unit)? = null
) {
  var input by rememberSaveable { mutableStateOf("") }
  val listState = rememberLazyListState()
  val displayName = userName.trim().ifBlank { "Friend" }

  LaunchedEffect(messages.size) {
    if (messages.isNotEmpty()) {
      listState.animateScrollToItem(messages.lastIndex)
    }
  }

  val suggestions = listOf(
    "Tomorrow 10 AM meeting schedule pannu. Karthik-ku WhatsApp message send pannu.",
    "Check my battery and storage",
    "Set alarm for 6:30 AM",
    "Remember that my sister is Priya"
  )

  FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
      topBar = {
        RishiTopBar(
          title = "AI Chat",
          subtitle = "English • தமிழ் • Thanglish (Offline)",
          onBack = onBack,
          actions = {
            if (messages.isNotEmpty()) {
              IconButton(
                onClick = onClearChat,
                modifier = Modifier.testTag("chat_clear_button")
              ) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "Clear conversation")
              }
            }
          }
        )
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .navigationBarsPadding()
          .imePadding(),
        contentAlignment = Alignment.TopCenter
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 680.dp)
        ) {
          if (isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
          }

          LazyColumn(
            state = listState,
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            if (messages.isEmpty()) {
              item {
                RishiCard(
                  highlightBorder = true,
                  containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                ) {
                  Text(
                    "Vanakkam $displayName! Start a conversation",
                    style = MaterialTheme.typography.titleMedium
                  )
                  Spacer(modifier = Modifier.height(6.dp))
                  Text(
                    "Type or speak naturally. RISHI detects English, தமிழ், or Thanglish, builds a multi-step plan, and asks approval before sending or calling.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                  )
                  Spacer(modifier = Modifier.height(12.dp))
                  LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(suggestions) { s ->
                      Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier
                          .clip(RoundedCornerShape(12.dp))
                          .clickable { onSendMessage(s) }
                      ) {
                        Text(
                          text = s,
                          style = MaterialTheme.typography.bodySmall,
                          modifier = Modifier
                            .widthIn(max = 220.dp)
                            .padding(12.dp)
                        )
                      }
                    }
                  }
                }
              }
            }

            items(messages, key = { it.id }) { msg ->
              val lang = runCatching { DetectedLanguage.valueOf(msg.detectedLanguage) }
                .getOrDefault(DetectedLanguage.ENGLISH)

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (msg.isFromUser) Arrangement.End else Arrangement.Start
              ) {
                Surface(
                  shape = RoundedCornerShape(
                    topStart = 20.dp,
                    topEnd = 20.dp,
                    bottomStart = if (msg.isFromUser) 20.dp else 6.dp,
                    bottomEnd = if (msg.isFromUser) 6.dp else 20.dp
                  ),
                  color = if (msg.isFromUser) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.94f),
                  border = if (msg.isFromUser) null else BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outline
                  ),
                  modifier = Modifier.widthIn(max = 330.dp)
                ) {
                  Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                      Text(
                        text = if (msg.isFromUser) displayName else "RISHI AI",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (msg.isFromUser) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.primary
                      )
                      LanguagePill(language = lang)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                      text = msg.text,
                      style = MaterialTheme.typography.bodyMedium,
                      color = if (msg.isFromUser) MaterialTheme.colorScheme.onPrimary
                      else MaterialTheme.colorScheme.onSurface
                    )
                    if (msg.linkedTaskId != null) {
                      Spacer(modifier = Modifier.height(10.dp))
                      OutlinedButton(
                        onClick = { onOpenTaskExecution(msg.linkedTaskId) },
                        modifier = Modifier
                          .height(48.dp)
                          .testTag("chat_open_task_${msg.linkedTaskId}"),
                        shape = RoundedCornerShape(12.dp)
                      ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("View Execution & Approvals")
                      }
                    }
                  }
                }
              }
            }
          }

          CommandComposerBar(
            value = input,
            onValueChange = { input = it },
            onSend = {
              val text = input
              input = ""
              onSendMessage(text)
            },
            onVoiceClick = onOpenVoice,
            isBusy = isBusy,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
          )
        }
      }
    }
  }
}

@Composable
fun VoiceAssistantScreen(
  userName: String,
  voiceState: VoiceEngineState,
  lastCreatedTaskId: Long?,
  voiceSpeakBackEnabled: Boolean,
  createSystemSpeechIntent: (String) -> Intent,
  onSystemVoiceTranscript: (String) -> Unit,
  onToggleSpeakBack: (Boolean) -> Unit,
  onStartListening: (String) -> Unit,
  onStopListening: () -> Unit,
  onStopSpeaking: () -> Unit,
  onSimulateSampleVoice: (String) -> Unit,
  onOpenTaskExecution: (Long) -> Unit,
  onBack: () -> Unit
) {
  val context = LocalContext.current
  val displayName = userName.trim().ifBlank { "Friend" }
  var selectedLocale by remember { mutableStateOf("en-IN") }
  var hasMicPerm by remember {
    mutableStateOf(PermissionChecker.hasPermission(context, Manifest.permission.RECORD_AUDIO))
  }
  var systemSpeechFallbackError by remember { mutableStateOf<String?>(null) }

  val systemSpeechLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.StartActivityForResult()
  ) { result ->
    if (result.resultCode == Activity.RESULT_OK) {
      val spoken = result.data
        ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
        ?.firstOrNull()
        ?.trim()
      if (!spoken.isNullOrBlank()) {
        systemSpeechFallbackError = null
        onSystemVoiceTranscript(spoken)
      }
    }
  }

  val micPermissionLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.RequestPermission()
  ) { granted ->
    hasMicPerm = granted
    if (granted) onStartListening(selectedLocale)
  }

  fun launchSystemSpeechDialog() {
    runCatching {
      systemSpeechLauncher.launch(createSystemSpeechIntent(selectedLocale))
    }.onFailure {
      systemSpeechFallbackError = "Android voice dialog unavailable on this device."
    }
  }

  val pulse = rememberInfiniteTransition(label = "voice_orb")
  val baseScale by pulse.animateFloat(
    initialValue = 1f,
    targetValue = if (voiceState.isListening) 1.12f else 1.03f,
    animationSpec = infiniteRepeatable(
      animation = tween(700),
      repeatMode = RepeatMode.Reverse
    ),
    label = "orb_scale"
  )

  FuturisticBackdrop {
    Scaffold(
      containerColor = Color.Transparent,
      contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
      topBar = {
        RishiTopBar(
          title = "Voice Assistant",
          subtitle = "Dual-Engine SpeechRecognizer + TTS",
          onBack = onBack,
          actions = {
            IconButton(
              onClick = { onToggleSpeakBack(!voiceSpeakBackEnabled) },
              modifier = Modifier.testTag("voice_tts_toggle")
            ) {
              Icon(
                imageVector = if (voiceSpeakBackEnabled) Icons.AutoMirrored.Filled.VolumeUp
                else Icons.AutoMirrored.Filled.VolumeOff,
                contentDescription = "Toggle voice response"
              )
            }
          }
        )
      }
    ) { innerPadding ->
      Box(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding)
          .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter
      ) {
        Column(
          modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 600.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
          // Recognition Language Selector
          Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
          ) {
            FilterChip(
              selected = selectedLocale == "en-IN",
              onClick = { selectedLocale = "en-IN" },
              label = { Text("English / Thanglish") },
              modifier = Modifier.testTag("voice_locale_en")
            )
            FilterChip(
              selected = selectedLocale == "ta-IN",
              onClick = { selectedLocale = "ta-IN" },
              label = { Text("தமிழ் (ta-IN)") },
              modifier = Modifier.testTag("voice_locale_ta")
            )
          }

          // Futuristic Multi-Ring Acoustic Orb
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 6.dp)
          ) {
            val dynamicScale = baseScale + (voiceState.rmsLevel * 0.2f)
            Box(
              modifier = Modifier
                .size(200.dp)
                .scale(dynamicScale),
              contentAlignment = Alignment.Center
            ) {
              FuturisticOrbRing(
                size = 200.dp,
                isActive = voiceState.isListening,
                rmsLevel = voiceState.rmsLevel
              )
              Surface(
                modifier = Modifier
                  .size(120.dp)
                  .clip(CircleShape)
                  .clickable {
                    if (voiceState.isListening) {
                      onStopListening()
                    } else if (hasMicPerm) {
                      if (voiceState.isRecognizerAvailable) {
                        onStartListening(selectedLocale)
                      } else {
                        launchSystemSpeechDialog()
                      }
                    } else {
                      micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                  }
                  .testTag("voice_orb_button"),
                shape = CircleShape,
                color = if (voiceState.isListening) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                shadowElevation = 6.dp
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(
                    imageVector = if (voiceState.isListening) Icons.Default.Stop else Icons.Default.Mic,
                    contentDescription = if (voiceState.isListening) "Stop listening" else "Start listening",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(44.dp)
                  )
                }
              }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
              text = when {
                voiceState.isListening -> "Listening for you, $displayName ($selectedLocale)..."
                !hasMicPerm -> "$displayName, tap orb to allow Microphone access"
                !voiceState.isRecognizerAvailable -> "Use System Voice Mic or quick triggers below, $displayName"
                else -> "Tap the orb and speak, $displayName"
              },
              style = MaterialTheme.typography.titleMedium,
              textAlign = TextAlign.Center
            )
          }

          if (voiceState.partialTranscript.isNotBlank()) {
            RishiCard(highlightBorder = true) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
              ) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("Recognized Transcript", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
              }
              Spacer(modifier = Modifier.height(6.dp))
              Text(voiceState.partialTranscript, style = MaterialTheme.typography.bodyLarge)
            }
          }

          val errorToShow = voiceState.errorMessage ?: systemSpeechFallbackError
          if (!errorToShow.isNullOrBlank()) {
            RishiCard(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f)) {
              Text(
                text = errorToShow,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Start
              )
            }
          }

          // Reliable Android System Voice Dialog Fallback (works across Redmi / HyperOS)
          OutlinedButton(
            onClick = { launchSystemSpeechDialog() },
            modifier = Modifier
              .fillMaxWidth()
              .height(50.dp)
              .testTag("voice_system_dialog_button"),
            shape = RoundedCornerShape(16.dp)
          ) {
            Icon(Icons.Default.RecordVoiceOver, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text("System Voice Mic (Reliable Fallback)")
          }

          if (voiceState.isSpeaking) {
            OutlinedButton(
              onClick = onStopSpeaking,
              modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
              shape = RoundedCornerShape(14.dp)
            ) {
              Text("Stop Voice Playback")
            }
          }

          if (lastCreatedTaskId != null) {
            Button(
              onClick = { onOpenTaskExecution(lastCreatedTaskId) },
              modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("voice_open_latest_task"),
              shape = RoundedCornerShape(16.dp)
            ) {
              Text("Open Latest Planned Task")
            }
          }

          RishiCard {
            Text("Quick Spoken Phrase Triggers", style = MaterialTheme.typography.titleSmall)
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onSimulateSampleVoice("Naalaikku 10 AM meeting schedule pannu") },
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("voice_sample_thanglish"),
                shape = RoundedCornerShape(12.dp)
              ) {
                Text("Thanglish Plan", maxLines = 1)
              }
              OutlinedButton(
                onClick = { onSimulateSampleVoice("Check battery and storage") },
                modifier = Modifier
                  .weight(1f)
                  .height(48.dp)
                  .testTag("voice_sample_system"),
                shape = RoundedCornerShape(12.dp)
              ) {
                Text("Device Check", maxLines = 1)
              }
            }
          }
        }
      }
    }
  }
}
