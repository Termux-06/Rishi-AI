package com.example.ai

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.example.integrations.PermissionChecker
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.math.sqrt

/**
 * Raw 16kHz PCM16 microphone capture with Voice Activity Detection (VAD) and barge-in monitoring.
 * Does not depend on Android SpeechRecognizer. Discards audio immediately after utterance ends.
 */
class AudioCaptureEngine(
  private val context: Context,
  private val sampleRate: Int = 16000
) {

  @Volatile
  var isCapturing: Boolean = false
    private set

  @Volatile
  var isMonitoringBargeIn: Boolean = false
    private set

  private var workerThread: Thread? = null
  private var bargeInThread: Thread? = null

  fun hasMicPermission(): Boolean =
    PermissionChecker.hasPermission(context, Manifest.permission.RECORD_AUDIO)

  @SuppressLint("MissingPermission")
  fun captureUtterance(
    silenceStopMs: Long = 1100L,
    maxDurationMs: Long = 12000L,
    onRms: (Float) -> Unit,
    onComplete: (ByteArray?) -> Unit
  ) {
    if (!hasMicPermission()) {
      onComplete(null)
      return
    }
    stopAll()
    isCapturing = true

    workerThread = thread(start = true, name = "rishi-audio-capture") {
      val minBuf = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
      ).coerceAtLeast(3200)

      val recorder = runCatching {
        AudioRecord(
          MediaRecorder.AudioSource.VOICE_COMMUNICATION,
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          minBuf * 2
        )
      }.getOrNull()

      if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
        isCapturing = false
        recorder?.release()
        onComplete(null)
        return@thread
      }

      val frame = ShortArray(640) // 40ms @ 16kHz
      val pcmOut = ByteArrayOutputStream()
      var speechDetected = false
      var lastSpeechMs = System.currentTimeMillis()
      val startedMs = lastSpeechMs

      try {
        recorder.startRecording()
        while (isCapturing) {
          val read = recorder.read(frame, 0, frame.size)
          if (read <= 0) continue

          val rms = computeRms(frame, read)
          onRms((rms * 8f).coerceIn(0f, 1f))

          if (rms >= 0.018f) {
            speechDetected = true
            lastSpeechMs = System.currentTimeMillis()
          }

          val bb = ByteBuffer.allocate(read * 2).order(ByteOrder.LITTLE_ENDIAN)
          for (i in 0 until read) bb.putShort(frame[i])
          pcmOut.write(bb.array())

          val now = System.currentTimeMillis()
          if (speechDetected && (now - lastSpeechMs) >= silenceStopMs) break
          if ((now - startedMs) >= maxDurationMs) break
        }
      } finally {
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
        isCapturing = false
        onRms(0f)
      }

      val rawBytes = pcmOut.toByteArray()
      if (!speechDetected || rawBytes.size < sampleRate / 4) {
        onComplete(null)
      } else {
        onComplete(pcmBytesToWav(rawBytes, sampleRate))
      }
    }
  }

  /**
   * Monitors mic energy while RISHI is speaking; triggers [onBargeIn] if the user speaks loudly
   * enough to interrupt playback.
   */
  @SuppressLint("MissingPermission")
  fun startBargeInMonitor(onBargeIn: () -> Unit) {
    if (!hasMicPermission() || isMonitoringBargeIn) return
    isMonitoringBargeIn = true

    bargeInThread = thread(start = true, name = "rishi-barge-in") {
      val minBuf = AudioRecord.getMinBufferSize(
        sampleRate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT
      ).coerceAtLeast(3200)

      val recorder = runCatching {
        AudioRecord(
          MediaRecorder.AudioSource.VOICE_COMMUNICATION,
          sampleRate,
          AudioFormat.CHANNEL_IN_MONO,
          AudioFormat.ENCODING_PCM_16BIT,
          minBuf
        )
      }.getOrNull()

      if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
        isMonitoringBargeIn = false
        recorder?.release()
        return@thread
      }

      val frame = ShortArray(640)
      var consecutiveLoud = 0
      try {
        recorder.startRecording()
        while (isMonitoringBargeIn) {
          val read = recorder.read(frame, 0, frame.size)
          if (read <= 0) continue
          val rms = computeRms(frame, read)
          if (rms >= 0.055f) {
            consecutiveLoud++
            if (consecutiveLoud >= 3) { // ~120ms sustained speech to avoid transient clicks
              isMonitoringBargeIn = false
              onBargeIn()
              break
            }
          } else {
            consecutiveLoud = 0
          }
        }
      } finally {
        runCatching { recorder.stop() }
        runCatching { recorder.release() }
        isMonitoringBargeIn = false
      }
    }
  }

  fun stopBargeInMonitor() {
    isMonitoringBargeIn = false
  }

  fun stopAll() {
    isCapturing = false
    isMonitoringBargeIn = false
  }

  companion object {
    fun computeRms(frame: ShortArray, count: Int = frame.size): Float {
      if (count <= 0) return 0f
      var sum = 0.0
      for (i in 0 until count) {
        val v = frame[i] / 32768.0
        sum += v * v
      }
      return sqrt(sum / count).toFloat()
    }

    fun pcmBytesToWav(pcmData: ByteArray, sampleRate: Int = 16000): ByteArray {
      val out = ByteArray(44 + pcmData.size)
      val byteRate = sampleRate * 2
      val totalDataLen = 36 + pcmData.size
      val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
      header.put("RIFF".toByteArray(Charsets.US_ASCII))
      header.putInt(totalDataLen)
      header.put("WAVE".toByteArray(Charsets.US_ASCII))
      header.put("fmt ".toByteArray(Charsets.US_ASCII))
      header.putInt(16) // PCM chunk size
      header.putShort(1) // PCM format
      header.putShort(1) // Mono
      header.putInt(sampleRate)
      header.putInt(byteRate)
      header.putShort(2) // Block align
      header.putShort(16) // Bits per sample
      header.put("data".toByteArray(Charsets.US_ASCII))
      header.putInt(pcmData.size)
      System.arraycopy(header.array(), 0, out, 0, 44)
      System.arraycopy(pcmData, 0, out, 44, pcmData.size)
      return out
    }
  }
}
