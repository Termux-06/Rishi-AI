package com.example.integrations

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.RishiApplication
import com.example.ai.WakeWordDetector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.concurrent.thread

/**
 * Low-power, on-device wake-word ("Rishi") foreground microphone service for Android 14.
 *
 * Privacy & OS Limitations:
 * - Processes 16kHz PCM16 frames strictly in RAM via [WakeWordDetector]; never writes background
 *   microphone audio to disk or uploads it to any cloud service.
 * - Requires `RECORD_AUDIO` permission and `FOREGROUND_SERVICE_MICROPHONE` on Android 14.
 * - Cannot run after an explicit Android "Force Stop" until the user manually re-opens the app
 *   (Android OS security policy).
 */
class RishiWakeWordService : Service() {

  companion object {
    const val CHANNEL_ID = "rishi_wake_word_channel"
    const val NOTIFICATION_ID = 4401
    const val ACTION_START = "com.example.rishi.WAKE_WORD_START"
    const val ACTION_STOP = "com.example.rishi.WAKE_WORD_STOP"
    const val ACTION_PAUSE = "com.example.rishi.WAKE_WORD_PAUSE"
    const val ACTION_RESUME = "com.example.rishi.WAKE_WORD_RESUME"

    private val _isListeningForWakeWord = MutableStateFlow(false)
    val isListeningForWakeWord: StateFlow<Boolean> = _isListeningForWakeWord.asStateFlow()

    fun start(context: Context) {
      if (!PermissionChecker.hasPermission(context, Manifest.permission.RECORD_AUDIO)) return
      val intent = Intent(context, RishiWakeWordService::class.java).apply { action = ACTION_START }
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          context.startForegroundService(intent)
        } else {
          context.startService(intent)
        }
      }
    }

    fun stop(context: Context) {
      runCatching {
        context.stopService(Intent(context, RishiWakeWordService::class.java))
      }
    }
  }

  private val detector = WakeWordDetector()

  @Volatile
  private var running = false

  @Volatile
  private var paused = false

  private var listenerThread: Thread? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_STOP -> {
        stopLoop()
        stopSelf()
        return START_NOT_STICKY
      }
      ACTION_PAUSE -> {
        paused = true
        return START_STICKY
      }
      ACTION_RESUME -> {
        paused = false
        return START_STICKY
      }
      else -> {
        if (!PermissionChecker.hasPermission(this, Manifest.permission.RECORD_AUDIO)) {
          stopSelf()
          return START_NOT_STICKY
        }
        startAsForeground()
        startLoop()
        return START_STICKY
      }
    }
  }

  private fun startAsForeground() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val mgr = getSystemService(NotificationManager::class.java)
      if (mgr?.getNotificationChannel(CHANNEL_ID) == null) {
        mgr?.createNotificationChannel(
          NotificationChannel(
            CHANNEL_ID,
            "RISHI Wake-Word Listener",
            NotificationManager.IMPORTANCE_LOW
          ).apply {
            description = "On-device low-power listener for the 'Rishi' wake phrase"
          }
        )
      }
    }

    val openIntent = PendingIntent.getActivity(
      this,
      0,
      Intent(this, MainActivity::class.java),
      PendingIntent.FLAG_IMMUTABLE
    )

    val notif = NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle("RISHI AI Voice Ready")
      .setContentText("Say \"Rishi\" for hands-free local assistance")
      .setOngoing(true)
      .setContentIntent(openIntent)
      .build()

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(NOTIFICATION_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
    } else {
      startForeground(NOTIFICATION_ID, notif)
    }
  }

  @SuppressLint("MissingPermission")
  private fun startLoop() {
    if (running) {
      paused = false
      return
    }
    running = true
    paused = false
    _isListeningForWakeWord.value = true

    listenerThread = thread(start = true, name = "rishi-wake-word") {
      val sampleRate = 16000
      val minBuf = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
      ).coerceAtLeast(3200)

      val recorder = runCatching {
        AudioRecord(
          MediaRecorder.AudioSource.VOICE_RECOGNITION,
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          minBuf * 2
        )
      }.getOrNull()

      if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
        running = false
        _isListeningForWakeWord.value = false
        recorder?.release()
        stopSelf()
        return@thread
      }

      val frame = ShortArray(640) // 40ms @ 16kHz
      try {
        recorder.startRecording()
        while (running) {
          if (paused) {
            Thread.sleep(120)
            continue
          }
          val read = recorder.read(frame, 0, frame.size)
          if (read <= 0) continue

          if (detector.processFrame(frame)) {
            playActivationChime()
            paused = true
            val app = applicationContext as? RishiApplication
            app?.voiceBridge?.onWakeWordDetected()
          }
        }
      } catch (_: InterruptedException) {
        // Normal shutdown
      } finally {
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
        running = false
        _isListeningForWakeWord.value = false
      }
    }
  }

  private fun playActivationChime() {
    runCatching {
      val tone = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 55)
      tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 140)
      Thread.sleep(160)
      tone.release()
    }
  }

  private fun stopLoop() {
    running = false
    _isListeningForWakeWord.value = false
    listenerThread?.interrupt()
    listenerThread = null
  }

  override fun onDestroy() {
    stopLoop()
    super.onDestroy()
  }
}
