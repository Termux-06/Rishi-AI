package com.example.ai

import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

/**
 * Privacy-locked LAN client connecting the Android app to the user's own PC running `rishi/server.py`.
 *
 * Security policy:
 * - Strictly refuses ANY public/cloud host URL. Only loopback and RFC-1918 private LAN addresses are allowed.
 * - Zero external cloud API dependencies; gracefully returns null when offline or unreachable so
 *   on-device [LocalNluEngine] continues working seamlessly.
 */
class LocalLlmBridge(
  @Volatile var serverBaseUrl: String = "",
  @Volatile var bearerToken: String = "",
  private val connectTimeoutMs: Int = 1500,
  private val readTimeoutMs: Int = 45000
) {

  data class RemoteReply(
    val replyText: String,
    val detectedLanguage: String,
    val usedTool: String? = null
  )

  fun isPrivateLocalUrl(urlString: String): Boolean {
    if (urlString.isBlank()) return false
    return runCatching {
      val uri = URI(urlString.trim())
      val scheme = uri.scheme?.lowercase() ?: return false
      if (scheme != "http" && scheme != "https") return false
      val host = uri.host?.lowercase() ?: return false
      if (host == "localhost" || host == "127.0.0.1" || host == "::1") return true

      // Check numeric IPv4 RFC-1918 private ranges without DNS lookup to prevent cloud egress
      val ipv4Parts = host.split(".")
      if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
        val a = ipv4Parts[0].toInt()
        val b = ipv4Parts[1].toInt()
        if (a == 10) return true
        if (a == 172 && b in 16..31) return true
        if (a == 192 && b == 168) return true
        if (a == 127) return true
        return false
      }

      // Allow .local mDNS hostnames on home LAN only if they resolve to private/loopback
      if (host.endsWith(".local")) {
        val addr = InetAddress.getByName(host)
        return addr.isLoopbackAddress || addr.isSiteLocalAddress
      }
      false
    }.getOrDefault(false)
  }

  fun queryLocalServer(message: String): RemoteReply? {
    val base = serverBaseUrl.trim().trimEnd('/')
    if (base.isEmpty() || !isPrivateLocalUrl(base)) return null

    return runCatching {
      val url = URL("$base/chat")
      val conn = (url.openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        connectTimeout = connectTimeoutMs
        readTimeout = readTimeoutMs
        doOutput = true
        setRequestProperty("Content-Type", "application/json; charset=utf-8")
        if (bearerToken.isNotBlank()) {
          setRequestProperty("Authorization", "Bearer $bearerToken")
        }
      }
      val payload = JSONObject().put("message", message).put("confirmed", false).toString()
      OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }

      if (conn.responseCode !in 200..299) {
        conn.disconnect()
        return null
      }

      val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
      conn.disconnect()

      val json = JSONObject(body)
      val reply = json.optString("reply", "").trim()
      if (reply.isEmpty()) return null
      RemoteReply(
        replyText = reply,
        detectedLanguage = json.optString("language", "en"),
        usedTool = json.optString("used_tool", "").takeIf { it.isNotBlank() }
      )
    }.getOrNull()
  }

  fun checkHealth(): Boolean {
    val base = serverBaseUrl.trim().trimEnd('/')
    if (base.isEmpty() || !isPrivateLocalUrl(base)) return false
    return runCatching {
      val conn = (URL("$base/health").openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = connectTimeoutMs
        readTimeout = 3000
      }
      val ok = conn.responseCode == 200
      conn.disconnect()
      ok
    }.getOrDefault(false)
  }
}
