package com.example.integrations

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.RishiDatabase
import com.example.data.local.entity.CallRecordEntity
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

data class LiveCallStatus(
  val isActive: Boolean = false,
  val mode: String = "",
  val targetName: String = "",
  val phoneNumber: String = "",
  val statusText: String = "",
  val liveTranscript: String = ""
)

object RishiCallCoordinator {
  private val _liveStatus = MutableStateFlow(LiveCallStatus())
  val liveStatus: StateFlow<LiveCallStatus> = _liveStatus.asStateFlow()

  @Volatile
  var pendingOutgoingName: String = ""
    private set

  @Volatile
  var pendingOutgoingNumber: String = ""
    private set

  @Volatile
  var pendingOutgoingScript: String = ""
    private set

  @Volatile
  var lastIncomingNumber: String = ""
    private set

  fun armOutgoingAiCall(name: String, number: String, script: String) {
    pendingOutgoingName = name
    pendingOutgoingNumber = number
    pendingOutgoingScript = script
    _liveStatus.value = LiveCallStatus(
      isActive = true,
      mode = "OUTGOING_AI",
      targetName = name,
      phoneNumber = number,
      statusText = "Armed AI speaker & recorder for call to $name"
    )
  }

  fun clearPendingOutgoing() {
    pendingOutgoingName = ""
    pendingOutgoingNumber = ""
    pendingOutgoingScript = ""
  }

  fun noteIncomingNumber(number: String) {
    if (number.isNotBlank()) {
      lastIncomingNumber = number
    }
  }

  fun updateStatus(status: LiveCallStatus) {
    _liveStatus.value = status
  }

  fun clearStatus() {
    _liveStatus.value = LiveCallStatus()
  }
}

class IncomingCallReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
    val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
    val incomingNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER).orEmpty()
    if (incomingNumber.isNotBlank()) {
      RishiCallCoordinator.noteIncomingNumber(incomingNumber)
    }

    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val settings = UserPreferencesRepository(context).settingsFlow.first()
        when (state) {
          TelephonyManager.EXTRA_STATE_RINGING -> {
            val number = incomingNumber.ifBlank { RishiCallCoordinator.lastIncomingNumber }.ifBlank { "Unknown Caller" }
            if (settings.autoAttendIncomingCalls &&
              Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
              PermissionChecker.hasPermission(context, Manifest.permission.ANSWER_PHONE_CALLS)
            ) {
              val answered = tryAcceptRingingCall(context)
              val personalizedScript = settings.aiCallGreetingScript
                .replace("{name}", settings.userDisplayName.ifBlank { "Friend" })

              val serviceIntent = Intent(context, RishiCallAssistantService::class.java).apply {
                action = RishiCallAssistantService.ACTION_START_CALL_SESSION
                putExtra(RishiCallAssistantService.EXTRA_DIRECTION, "INCOMING_AI")
                putExtra(RishiCallAssistantService.EXTRA_CALLER_NAME, number)
                putExtra(RishiCallAssistantService.EXTRA_PHONE_NUMBER, number)
                putExtra(RishiCallAssistantService.EXTRA_SCRIPT, personalizedScript)
                putExtra(RishiCallAssistantService.EXTRA_ANSWERED, answered)
                putExtra(RishiCallAssistantService.EXTRA_LOCALE, settings.voiceLocale)
              }
              startForegroundCompat(context, serviceIntent)
            }
          }

          TelephonyManager.EXTRA_STATE_OFFHOOK -> {
            if (RishiCallCoordinator.pendingOutgoingScript.isNotBlank()) {
              val serviceIntent = Intent(context, RishiCallAssistantService::class.java).apply {
                action = RishiCallAssistantService.ACTION_START_CALL_SESSION
                putExtra(RishiCallAssistantService.EXTRA_DIRECTION, "OUTGOING_AI")
                putExtra(RishiCallAssistantService.EXTRA_CALLER_NAME, RishiCallCoordinator.pendingOutgoingName)
                putExtra(RishiCallAssistantService.EXTRA_PHONE_NUMBER, RishiCallCoordinator.pendingOutgoingNumber)
                putExtra(RishiCallAssistantService.EXTRA_SCRIPT, RishiCallCoordinator.pendingOutgoingScript)
                putExtra(RishiCallAssistantService.EXTRA_ANSWERED, true)
                putExtra(RishiCallAssistantService.EXTRA_LOCALE, settings.voiceLocale)
              }
              RishiCallCoordinator.clearPendingOutgoing()
              startForegroundCompat(context, serviceIntent)
            }
          }

          TelephonyManager.EXTRA_STATE_IDLE -> {
            if (RishiCallCoordinator.liveStatus.value.isActive) {
              val stopIntent = Intent(context, RishiCallAssistantService::class.java).apply {
                action = RishiCallAssistantService.ACTION_STOP_AND_SAVE
              }
              runCatching { context.startService(stopIntent) }
            }
          }
        }
      } finally {
        pendingResult.finish()
      }
    }
  }

  @SuppressLint("MissingPermission")
  private fun tryAcceptRingingCall(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
    return runCatching {
      val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
      @Suppress("DEPRECATION")
      tm?.acceptRingingCall()
      true
    }.getOrDefault(false)
  }

  private fun startForegroundCompat(context: Context, intent: Intent) {
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.startForegroundService(intent)
      } else {
        context.startService(intent)
      }
    }
  }
}

class RishiCallScreeningService : CallScreeningService() {
  override fun onScreenCall(callDetails: Call.Details) {
    val number = callDetails.handle?.schemeSpecificPart.orEmpty()
    if (number.isNotBlank()) {
      RishiCallCoordinator.noteIncomingNumber(number)
    }
    respondToCall(callDetails, CallResponse.Builder().build())
  }
}

class RishiCallAssistantService : Service() {

  companion object {
    const val ACTION_START_CALL_SESSION = "com.example.action.START_CALL_SESSION"
    const val ACTION_STOP_AND_SAVE = "com.example.action.STOP_CALL_SESSION"
    const val EXTRA_DIRECTION = "direction"
    const val EXTRA_CALLER_NAME = "caller_name"
    const val EXTRA_PHONE_NUMBER = "phone_number"
    const val EXTRA_SCRIPT = "script"
    const val EXTRA_ANSWERED = "answered"
    const val EXTRA_LOCALE = "locale"
    private const val CHANNEL_ID = "rishi_call_assistant_channel"
    private const val NOTIF_ID = 4401
  }

  private val mainHandler = Handler(Looper.getMainLooper())
  private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
  private val isStopping = AtomicBoolean(false)

  private var mediaRecorder: MediaRecorder? = null
  private var tts: TextToSpeech? = null
  private var speechRecognizer: SpeechRecognizer? = null

  private var currentAudioFile: File? = null
  private var sessionStartMillis: Long = 0L
  private var direction: String = "INCOMING_AI"
  private var callerName: String = "Caller"
  private var phoneNumber: String = ""
  private var aiScript: String = ""
  private var answeredByAi: Boolean = true
  private var voiceLocale: String = "en-IN"
  private val transcriptChunks = mutableListOf<String>()

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP_AND_SAVE -> {
        finishAndSaveRecording()
      }
      ACTION_START_CALL_SESSION -> {
        isStopping.set(false)
        direction = intent.getStringExtra(EXTRA_DIRECTION) ?: "INCOMING_AI"
        callerName = intent.getStringExtra(EXTRA_CALLER_NAME).orEmpty().ifBlank { "Caller" }
        phoneNumber = intent.getStringExtra(EXTRA_PHONE_NUMBER).orEmpty()
        aiScript = intent.getStringExtra(EXTRA_SCRIPT).orEmpty()
        answeredByAi = intent.getBooleanExtra(EXTRA_ANSWERED, true)
        voiceLocale = intent.getStringExtra(EXTRA_LOCALE) ?: "en-IN"
        transcriptChunks.clear()
        sessionStartMillis = System.currentTimeMillis()

        promoteToForeground()
        startCallAutomationFlow()
      }
    }
    return START_NOT_STICKY
  }

  private fun promoteToForeground() {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val ch = NotificationChannel(
        CHANNEL_ID,
        "RISHI AI Call Assistant",
        NotificationManager.IMPORTANCE_LOW
      )
      nm.createNotificationChannel(ch)
    }

    val openIntent = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java),
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val stopIntent = PendingIntent.getService(
      this,
      1,
      Intent(this, RishiCallAssistantService::class.java).apply { action = ACTION_STOP_AND_SAVE },
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.rishi_logo_mark)
      .setContentTitle("RISHI AI Call Assistant Active")
      .setContentText("$callerName • Speaking & recording response locally")
      .setContentIntent(openIntent)
      .addAction(0, "Stop & Save", stopIntent)
      .setOngoing(true)
      .build()

    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
      } else {
        startForeground(NOTIF_ID, notification)
      }
    }
  }

  private fun startCallAutomationFlow() {
    RishiCallCoordinator.updateStatus(
      LiveCallStatus(
        isActive = true,
        mode = direction,
        targetName = callerName,
        phoneNumber = phoneNumber,
        statusText = "Routing speakerphone & preparing AI voice..."
      )
    )

    mainHandler.postDelayed({
      enableSpeakerphone(true)
      startAudioRecording()
      speakAiScriptAndListen()
    }, if (direction == "OUTGOING_AI") 2200L else 1200L)
  }

  private fun enableSpeakerphone(enabled: Boolean) {
    runCatching {
      val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
      am?.mode = if (enabled) AudioManager.MODE_IN_COMMUNICATION else AudioManager.MODE_NORMAL
      @Suppress("DEPRECATION")
      am?.isSpeakerphoneOn = enabled
    }
  }

  private fun startAudioRecording() {
    if (!PermissionChecker.hasPermission(this, Manifest.permission.RECORD_AUDIO)) {
      RishiCallCoordinator.updateStatus(
        RishiCallCoordinator.liveStatus.value.copy(
          statusText = "Speaking AI script (grant RECORD_AUDIO to save call audio)"
        )
      )
      return
    }

    val dir = File(filesDir, "call_recordings").apply { mkdirs() }
    val file = File(dir, "rishi_call_${System.currentTimeMillis()}.m4a")

    val sources = listOf(
      MediaRecorder.AudioSource.VOICE_COMMUNICATION,
      MediaRecorder.AudioSource.MIC
    )

    for (src in sources) {
      val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        MediaRecorder(this)
      } else {
        @Suppress("DEPRECATION")
        MediaRecorder()
      }
      val started = runCatching {
        recorder.setAudioSource(src)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        recorder.setAudioEncodingBitRate(96000)
        recorder.setAudioSamplingRate(44100)
        recorder.setOutputFile(file.absolutePath)
        recorder.prepare()
        recorder.start()
        true
      }.getOrElse {
        runCatching { recorder.release() }
        false
      }

      if (started) {
        mediaRecorder = recorder
        currentAudioFile = file
        RishiCallCoordinator.updateStatus(
          RishiCallCoordinator.liveStatus.value.copy(statusText = "Recording voice locally...")
        )
        return
      }
    }
  }

  private fun speakAiScriptAndListen() {
    if (aiScript.isBlank()) {
      startCallerTranscription()
      return
    }

    tts?.shutdown()
    tts = TextToSpeech(this) { status ->
      if (status == TextToSpeech.SUCCESS) {
        val locale = Locale.forLanguageTag(voiceLocale)
        tts?.language = locale
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
          override fun onStart(utteranceId: String?) {
            RishiCallCoordinator.updateStatus(
              RishiCallCoordinator.liveStatus.value.copy(statusText = "RISHI AI speaking on call...")
            )
          }

          override fun onDone(utteranceId: String?) {
            mainHandler.post { startCallerTranscription() }
          }

          @Deprecated("Deprecated in Java")
          override fun onError(utteranceId: String?) {
            mainHandler.post { startCallerTranscription() }
          }
        })
        tts?.speak(aiScript, TextToSpeech.QUEUE_FLUSH, null, "rishi_call_script")
      } else {
        mainHandler.post { startCallerTranscription() }
      }
    }
  }

  private fun startCallerTranscription() {
    if (!PermissionChecker.hasPermission(this, Manifest.permission.RECORD_AUDIO) ||
      !SpeechRecognizer.isRecognitionAvailable(this)
    ) {
      return
    }
    mainHandler.post {
      runCatching {
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
          setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
              RishiCallCoordinator.updateStatus(
                RishiCallCoordinator.liveStatus.value.copy(statusText = "Listening & recording what is spoken...")
              )
            }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {}
            override fun onResults(results: Bundle?) {
              val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
              if (!text.isNullOrBlank()) {
                transcriptChunks.add(text)
                RishiCallCoordinator.updateStatus(
                  RishiCallCoordinator.liveStatus.value.copy(
                    liveTranscript = transcriptChunks.joinToString(" ")
                  )
                )
              }
            }
            override fun onPartialResults(partialResults: Bundle?) {
              val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
              if (!partial.isNullOrBlank()) {
                RishiCallCoordinator.updateStatus(
                  RishiCallCoordinator.liveStatus.value.copy(
                    liveTranscript = (transcriptChunks + partial).joinToString(" ")
                  )
                )
              }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
          })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
          putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
          putExtra(RecognizerIntent.EXTRA_LANGUAGE, voiceLocale)
          putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        speechRecognizer?.startListening(intent)
      }
    }
  }

  private fun finishAndSaveRecording() {
    if (!isStopping.compareAndSet(false, true)) return

    mainHandler.post {
      runCatching { speechRecognizer?.stopListening() }
      runCatching { speechRecognizer?.destroy() }
      speechRecognizer = null
    }
    runCatching { tts?.stop() }
    runCatching { tts?.shutdown() }
    tts = null

    val recordedPath = runCatching {
      mediaRecorder?.stop()
      mediaRecorder?.release()
      mediaRecorder = null
      currentAudioFile?.takeIf { it.exists() && it.length() > 0L }?.absolutePath.orEmpty()
    }.getOrElse {
      runCatching { mediaRecorder?.release() }
      mediaRecorder = null
      ""
    }

    enableSpeakerphone(false)

    val durationSec = ((System.currentTimeMillis() - sessionStartMillis) / 1000L).toInt().coerceAtLeast(1)
    val finalTranscript = transcriptChunks.joinToString(" ").ifBlank {
      if (recordedPath.isNotBlank()) "Audio recorded locally ($durationSec s). Tap Play to listen."
      else "Call session completed."
    }

    val finalStatus = when {
      !answeredByAi -> "MISSED"
      recordedPath.isBlank() && direction != "MANUAL_RECORDING" -> "HARDWARE_RESTRICTED"
      direction == "OUTGOING_AI" -> "OUTGOING_SPOKEN"
      else -> "ATTENDED_BY_AI"
    }

    val record = CallRecordEntity(
      phoneNumber = phoneNumber,
      callerName = callerName,
      direction = direction,
      aiScriptSpoken = aiScript,
      callerTranscript = finalTranscript,
      audioFilePath = recordedPath,
      durationSeconds = durationSec,
      status = finalStatus
    )

    serviceScope.launch {
      RishiDatabase.getInstance(applicationContext).callRecordDao().insertCallRecord(record)
      RishiCallCoordinator.clearStatus()
      mainHandler.post {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
      }
    }
  }

  override fun onDestroy() {
    runCatching { mediaRecorder?.release() }
    runCatching { tts?.shutdown() }
    runCatching { speechRecognizer?.destroy() }
    enableSpeakerphone(false)
    super.onDestroy()
  }
}

class CallAudioPlayer {
  private var player: MediaPlayer? = null
  private val _playingId = MutableStateFlow<Long?>(null)
  val playingId: StateFlow<Long?> = _playingId.asStateFlow()

  fun togglePlay(recordId: Long, filePath: String, onError: (String) -> Unit = {}) {
    if (_playingId.value == recordId) {
      stop()
      return
    }
    stop()
    if (filePath.isBlank() || !File(filePath).exists()) {
      onError("Audio file not available on device.")
      return
    }
    runCatching {
      player = MediaPlayer().apply {
        setDataSource(filePath)
        setOnCompletionListener { stop() }
        prepare()
        start()
      }
      _playingId.value = recordId
    }.onFailure {
      stop()
      onError("Unable to play recording: ${it.message}")
    }
  }

  fun stop() {
    runCatching { player?.stop() }
    runCatching { player?.release() }
    player = null
    _playingId.value = null
  }
}
