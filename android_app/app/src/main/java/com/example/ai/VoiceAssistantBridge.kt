package com.example.ai

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.example.data.model.DetectedLanguage
import com.example.integrations.RishiWakeWordService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.Locale
import kotlin.concurrent.thread

data class VoiceEngineState(
  val isListening: Boolean = false,
  val isSpeaking: Boolean = false,
  val isRecognizerAvailable: Boolean = false,
  val partialTranscript: String = "",
  val rmsLevel: Float = 0f,
  val errorMessage: String? = null,
  val suggestSystemVoicePopup: Boolean = false
)

/**
 * Unified Voice Engine for RISHI AI supporting:
 * 1. Raw-audio Speech-to-Speech via [AudioCaptureEngine] + [SpeechToSpeechClient] (private LAN).
 * 2. Automatic offline fallback to Android [SpeechRecognizer] + on-device [TextToSpeech].
 * 3. Real-time barge-in interruption (stops RISHI speech when user speaks).
 * 4. "Rishi" wake-word activation & hands-free multi-turn loop.
 * 5. Mute, stop speaking, and resume listening controls.
 */
class VoiceAssistantBridge(
  private val context: Context,
  private val localLlmBridge: LocalLlmBridge? = null
) {

  private val mainHandler = Handler(Looper.getMainLooper())
  private val audioCapture = AudioCaptureEngine(context)
  private val s2sClient = localLlmBridge?.let { SpeechToSpeechClient(it) }

  private val _state = MutableStateFlow(
    VoiceEngineState(
      isRecognizerAvailable = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
    )
  )
  val state: StateFlow<VoiceEngineState> = _state.asStateFlow()

  private var speechRecognizer: SpeechRecognizer? = null
  private var tts: TextToSpeech? = null
  private var ttsReady = false
  private var mediaPlayer: MediaPlayer? = null

  @Volatile
  var isMuted: Boolean = false
    private set

  @Volatile
  var handsFreeLoopEnabled: Boolean = false

  @Volatile
  var activeLocaleTag: String = "en-IN"
    private set

  @Volatile
  private var lastFinalCallback: ((String) -> Unit)? = null

  init {
    runCatching {
      tts = TextToSpeech(context.applicationContext) { status ->
        ttsReady = (status == TextToSpeech.SUCCESS)
        if (ttsReady) {
          tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
              _state.value = _state.value.copy(isSpeaking = true)
              startBargeInIfPermitted()
            }

            override fun onDone(utteranceId: String?) {
              audioCapture.stopBargeInMonitor()
              _state.value = _state.value.copy(isSpeaking = false)
              maybeContinueHandsFreeLoop()
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
              audioCapture.stopBargeInMonitor()
              _state.value = _state.value.copy(isSpeaking = false)
            }
          })
        }
      }
    }
  }

  fun setMuted(muted: Boolean) {
    isMuted = muted
    if (muted) {
      stopListening()
      stopSpeaking()
      RishiWakeWordService.stop(context)
    }
  }

  fun setWakeWordEnabled(enabled: Boolean) {
    if (enabled && !isMuted) {
      RishiWakeWordService.start(context)
    } else {
      RishiWakeWordService.stop(context)
    }
  }

  fun onWakeWordDetected() {
    if (isMuted) return
    handsFreeLoopEnabled = true
    val cb = lastFinalCallback ?: return
    startListening(activeLocaleTag, cb)
  }

  fun createSystemSpeechIntent(localeTag: String = "en-IN", promptText: String = "Speak to RISHI AI"): Intent {
    return Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
      putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, localeTag)
      putExtra(RecognizerIntent.EXTRA_PROMPT, promptText)
      putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
    }
  }

  fun startListening(
    localeTag: String = "en-IN",
    onFinalResult: (String) -> Unit
  ) {
    if (isMuted) return
    activeLocaleTag = localeTag
    lastFinalCallback = onFinalResult
    stopSpeaking()

    // Pause background wake-word loop while actively capturing a turn
    runCatching {
      context.startService(
        Intent(context, RishiWakeWordService::class.java).apply { action = RishiWakeWordService.ACTION_PAUSE }
      )
    }

    // Primary path: Raw audio capture -> Local LAN Speech-to-Speech when server is configured & reachable
    if (s2sClient != null && localLlmBridge?.serverBaseUrl?.isNotBlank() == true && audioCapture.hasMicPermission()) {
      thread(start = true, name = "rishi-s2s-probe") {
        val lanOnline = localLlmBridge.checkHealth()
        if (lanOnline) {
          startRawAudioS2STurn(localeTag, onFinalResult)
        } else {
          startAndroidRecognizerTurn(localeTag, onFinalResult)
        }
      }
      return
    }

    startAndroidRecognizerTurn(localeTag, onFinalResult)
  }

  private fun startRawAudioS2STurn(localeTag: String, onFinalResult: (String) -> Unit) {
    _state.value = _state.value.copy(
      isListening = true,
      errorMessage = null,
      suggestSystemVoicePopup = false,
      partialTranscript = ""
    )
    audioCapture.captureUtterance(
      onRms = { rms -> _state.value = _state.value.copy(rmsLevel = rms) },
      onComplete = { wavBytes ->
        _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
        if (wavBytes == null) {
          resumeWakeWordIfNeeded()
          return@captureUtterance
        }
        val langHint = when {
          localeTag.startsWith("ta", ignoreCase = true) -> "ta"
          else -> null
        }
        val s2s = s2sClient?.sendAudioTurn(wavBytes, languageHint = langHint)
        if (s2s == null) {
          // Graceful fallback to on-device recognizer if LAN S2S failed
          mainHandler.post {
            _state.value = _state.value.copy(errorMessage = "LAN Speech-to-Speech unavailable; using on-device voice.")
          }
          resumeWakeWordIfNeeded()
          return@captureUtterance
        }
        if (s2s.transcript.isNotBlank()) {
          _state.value = _state.value.copy(partialTranscript = s2s.transcript)
        }
        if (s2s.audioBytes.isNotEmpty()) {
          playAudioBytes(s2s.audioBytes, s2s.audioFormat)
        } else if (s2s.replyText.isNotBlank()) {
          val lang = when (s2s.language) {
            "ta" -> DetectedLanguage.TAMIL
            "thanglish" -> DetectedLanguage.THANGLISH
            else -> DetectedLanguage.ENGLISH
          }
          speak(s2s.replyText, lang)
        }
        if (s2s.transcript.isNotBlank()) {
          mainHandler.post { onFinalResult(s2s.transcript) }
        }
      }
    )
  }

  private fun playAudioBytes(audioBytes: ByteArray, format: String) {
    val tmpFile = runCatching {
      File.createTempFile("rishi_tts_", ".$format", context.cacheDir).apply {
        writeBytes(audioBytes)
      }
    }.getOrNull() ?: return

    mainHandler.post {
      stopMediaPlayerOnly()
      runCatching {
        val player = MediaPlayer().apply {
          setDataSource(tmpFile.absolutePath)
          setOnCompletionListener {
            audioCapture.stopBargeInMonitor()
            _state.value = _state.value.copy(isSpeaking = false)
            runCatching { tmpFile.delete() }
            stopMediaPlayerOnly()
            maybeContinueHandsFreeLoop()
          }
          setOnErrorListener { _, _, _ ->
            audioCapture.stopBargeInMonitor()
            _state.value = _state.value.copy(isSpeaking = false)
            runCatching { tmpFile.delete() }
            stopMediaPlayerOnly()
            true
          }
          prepare()
          start()
        }
        mediaPlayer = player
        _state.value = _state.value.copy(isSpeaking = true)
        startBargeInIfPermitted()
      }.onFailure {
        runCatching { tmpFile.delete() }
        _state.value = _state.value.copy(isSpeaking = false)
      }
    }
  }

  private fun startBargeInIfPermitted() {
    if (!audioCapture.hasMicPermission()) return
    audioCapture.startBargeInMonitor {
      // User spoke while RISHI was speaking -> interrupt immediately and listen
      mainHandler.post {
        stopSpeaking()
        val cb = lastFinalCallback
        if (!isMuted && cb != null) {
          startListening(activeLocaleTag, cb)
        }
      }
    }
  }

  private fun maybeContinueHandsFreeLoop() {
    if (handsFreeLoopEnabled && !isMuted && lastFinalCallback != null) {
      mainHandler.postDelayed({
        if (handsFreeLoopEnabled && !isMuted && !_state.value.isSpeaking && !_state.value.isListening) {
          resumeWakeWordIfNeeded()
        }
      }, 300L)
    } else {
      resumeWakeWordIfNeeded()
    }
  }

  private fun resumeWakeWordIfNeeded() {
    if (!isMuted) {
      runCatching {
        context.startService(
          Intent(context, RishiWakeWordService::class.java).apply { action = RishiWakeWordService.ACTION_RESUME }
        )
      }
    }
  }

  private fun startAndroidRecognizerTurn(
    localeTag: String,
    onFinalResult: (String) -> Unit
  ) {
    mainHandler.post {
      val available = runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)
      if (!available) {
        _state.value = _state.value.copy(
          isRecognizerAvailable = false,
          isListening = false,
          suggestSystemVoicePopup = true,
          errorMessage = "Inline speech service unavailable. Tap \"System Voice Mic\" below to use Android Voice Input."
        )
        return@post
      }

      stopListeningInternal()

      val recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
      if (recognizer == null) {
        _state.value = _state.value.copy(
          isListening = false,
          suggestSystemVoicePopup = true,
          errorMessage = "Could not bind speech recognizer. Try \"System Voice Mic\" below."
        )
        return@post
      }

      speechRecognizer = recognizer
      _state.value = _state.value.copy(
        isListening = true,
        errorMessage = null,
        suggestSystemVoicePopup = false,
        partialTranscript = ""
      )

      recognizer.setRecognitionListener(object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
          _state.value = _state.value.copy(isListening = true, errorMessage = null)
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
          val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
          _state.value = _state.value.copy(rmsLevel = normalized)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
          _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
        }

        override fun onError(error: Int) {
          val (msg, suggestPopup) = when (error) {
            SpeechRecognizer.ERROR_NO_MATCH ->
              "No speech recognized. Speak closer or try System Voice Mic." to true
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
              "Listening timed out. Tap the orb or try System Voice Mic." to true
            SpeechRecognizer.ERROR_AUDIO ->
              "Microphone audio capture failed." to true
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
              "Microphone permission is required." to false
            SpeechRecognizer.ERROR_NETWORK,
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT,
            SpeechRecognizer.ERROR_SERVER ->
              "Speech service needs online/downloaded voice pack. Try System Voice Mic." to true
            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
            SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
              "Language pack ($localeTag) unavailable offline. Try en-IN or System Voice Mic." to true
            else ->
              "Voice recognizer error ($error). Try System Voice Mic." to true
          }
          _state.value = _state.value.copy(
            isListening = false,
            rmsLevel = 0f,
            errorMessage = msg,
            suggestSystemVoicePopup = suggestPopup
          )
          stopListeningInternal()
          resumeWakeWordIfNeeded()
        }

        override fun onResults(results: Bundle?) {
          val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
          _state.value = _state.value.copy(
            isListening = false,
            partialTranscript = text,
            rmsLevel = 0f,
            errorMessage = null,
            suggestSystemVoicePopup = false
          )
          if (text.isNotBlank()) onFinalResult(text)
        }

        override fun onPartialResults(partialResults: Bundle?) {
          val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()
          if (text.isNotBlank()) {
            _state.value = _state.value.copy(partialTranscript = text)
          }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
      })

      val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
      }

      runCatching {
        recognizer.startListening(intent)
      }.onFailure { err ->
        _state.value = _state.value.copy(
          isListening = false,
          suggestSystemVoicePopup = true,
          errorMessage = err.message ?: "Failed to start voice listener."
        )
        stopListeningInternal()
        resumeWakeWordIfNeeded()
      }
    }
  }

  fun setExternalTranscript(text: String) {
    _state.value = _state.value.copy(
      isListening = false,
      partialTranscript = text,
      errorMessage = null,
      suggestSystemVoicePopup = false
    )
  }

  fun stopListening() {
    audioCapture.stopAll()
    mainHandler.post { stopListeningInternal() }
  }

  private fun stopListeningInternal() {
    runCatching {
      speechRecognizer?.stopListening()
      speechRecognizer?.cancel()
      speechRecognizer?.destroy()
    }
    speechRecognizer = null
    _state.value = _state.value.copy(isListening = false, rmsLevel = 0f)
  }

  fun speak(text: String, language: DetectedLanguage, speechRate: Float = 1.0f) {
    if (isMuted || !ttsReady || text.isBlank()) return
    val locale = when (language) {
      DetectedLanguage.TAMIL -> Locale.forLanguageTag("ta-IN")
      DetectedLanguage.ENGLISH, DetectedLanguage.THANGLISH -> Locale.forLanguageTag("en-IN")
    }
    runCatching {
      tts?.language = locale
      tts?.setSpeechRate(speechRate)
      tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "rishi_tts_${System.currentTimeMillis()}")
      _state.value = _state.value.copy(isSpeaking = true)
    }
  }

  private fun stopMediaPlayerOnly() {
    runCatching {
      mediaPlayer?.stop()
      mediaPlayer?.release()
    }
    mediaPlayer = null
  }

  fun stopSpeaking() {
    audioCapture.stopBargeInMonitor()
    stopMediaPlayerOnly()
    runCatching { tts?.stop() }
    _state.value = _state.value.copy(isSpeaking = false)
  }

  fun destroy() {
    audioCapture.stopAll()
    stopMediaPlayerOnly()
    mainHandler.post { stopListeningInternal() }
    runCatching {
      tts?.stop()
      tts?.shutdown()
    }
    tts = null
  }
}
