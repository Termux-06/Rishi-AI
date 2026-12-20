package com.example.ai

import android.util.Base64
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * Privacy-locked LAN client for RISHI AI's Speech-to-Speech (`POST /voice/s2s`) endpoint.
 * Sends raw 16kHz PCM16 WAV audio to the user's own PC RISHI server and receives spoken audio bytes.
 * Never contacts any external cloud AI host.
 */
class SpeechToSpeechClient(
  private val llmBridge: LocalLlmBridge,
  private val connectTimeoutMs: Int = 1500,
  private val readTimeoutMs: Int = 60000
) {

  data class S2SResponse(
    val audioBytes: ByteArray,
    val audioFormat: String,
    val ttsBackend: String,
    val replyText: String,
    val transcript: String,
    val language: String,
    val actionStatus: String? = null,
    val usedTool: String? = null
  )

  fun sendAudioTurn(
    wavBytes: ByteArray,
    languageHint: String? = null,
    confirmed: Boolean = false
  ): S2SResponse? {
    val base = llmBridge.serverBaseUrl.trim().trimEnd('/')
    if (base.isEmpty() || !llmBridge.isPrivateLocalUrl(base)) return null
    if (wavBytes.size < 44) return null

    return runCatching {
      val url = URL("$base/voice/s2s")
      val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = connectTimeoutMs
        readTimeout = readTimeoutMs
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        if (llmBridge.bearerToken.isNotBlank()) {
          setRequestProperty("Authorization", "Bearer ${llmBridge.bearerToken}")
        }
      }

      val b64 = Base64.encodeToString(wavBytes, Base64.NO_WRAP)
      val payload = JSONObject()
        .put("audio_base64", b64)
        .put("confirmed", confirmed)
        .apply { if (!languageHint.isNullOrBlank()) put("language_hint", languageHint) }
        .toString()

      OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
      if (conn.responseCode !in 200..299) {
        conn.disconnect()
        return null
      }

      val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
      conn.disconnect()

      val json = JSONObject(body)
      val audioB64 = json.optString("audio_base64", "")
      val audioBytes = if (audioB64.isNotBlank()) Base64.decode(audioB64, Base64.DEFAULT) else ByteArray(0)
      S2SResponse(
        audioBytes = audioBytes,
        audioFormat = json.optString("audio_format", "mp3"),
        ttsBackend = json.optString("tts_backend", "unknown"),
        replyText = json.optString("reply_text", ""),
        transcript = json.optString("transcript", ""),
        language = json.optString("language", "en"),
        actionStatus = json.optString("action_status", "").takeIf { it.isNotBlank() },
        usedTool = json.optString("used_tool", "").takeIf { it.isNotBlank() }
      )
    }.getOrNull()
  }
}
