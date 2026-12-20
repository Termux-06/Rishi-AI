package com.example

import com.example.ai.LocalLlmBridge
import com.sun.net.httpserver.HttpServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

class LocalLlmBridgeTest {

  private val bridge = LocalLlmBridge()

  @Test
  fun `allows only private LAN and loopback addresses`() {
    assertTrue(bridge.isPrivateLocalUrl("http://127.0.0.1:8765"))
    assertTrue(bridge.isPrivateLocalUrl("http://localhost:8765"))
    assertTrue(bridge.isPrivateLocalUrl("http://192.168.1.42:8765"))
    assertTrue(bridge.isPrivateLocalUrl("http://10.0.0.12:8765"))
    assertTrue(bridge.isPrivateLocalUrl("http://172.16.5.4:8765"))
  }

  @Test
  fun `blocks public cloud hosts to protect privacy`() {
    assertFalse(bridge.isPrivateLocalUrl("https://api.openai.com"))
    assertFalse(bridge.isPrivateLocalUrl("https://generativelanguage.googleapis.com"))
    assertFalse(bridge.isPrivateLocalUrl("http://8.8.8.8:8765"))
    assertFalse(bridge.isPrivateLocalUrl("http://172.32.0.1:8765"))
    assertFalse(bridge.isPrivateLocalUrl("ftp://192.168.1.2/chat"))
  }

  @Test
  fun `refuses to send queries to blocked public host`() {
    val publicBridge = LocalLlmBridge(serverBaseUrl = "https://example.com")
    assertNull(publicBridge.queryLocalServer("Hello"))
    assertFalse(publicBridge.checkHealth())
  }

  @Test
  fun `communicates with local HTTP server and recovers gracefully when disconnected`() {
    val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
    server.createContext("/health") { ex ->
      val bytes = """{"status":"ok","assistant":"RISHI AI"}""".toByteArray()
      ex.sendResponseHeaders(200, bytes.size.toLong())
      ex.responseBody.use { it.write(bytes) }
    }
    server.createContext("/chat") { ex ->
      val auth = ex.requestHeaders.getFirst("Authorization")
      if (auth != "Bearer secret-tok") {
        ex.sendResponseHeaders(401, -1)
        return@createContext
      }
      val bytes = """{"reply":"Naan RISHI AI.","language":"thanglish","used_tool":""}""".toByteArray()
      ex.sendResponseHeaders(200, bytes.size.toLong())
      ex.responseBody.use { it.write(bytes) }
    }
    server.start()

    try {
      val port = server.address.port
      val localBridge = LocalLlmBridge(
        serverBaseUrl = "http://127.0.0.1:$port",
        bearerToken = "secret-tok"
      )
      assertTrue(localBridge.checkHealth())
      val reply = localBridge.queryLocalServer("Nee yaaru?")
      assertNotNull(reply)
      assertEquals("Naan RISHI AI.", reply?.replyText)
      assertEquals("thanglish", reply?.detectedLanguage)
    } finally {
      server.stop(0)
    }

    // Disconnection recovery: returns null / false cleanly without throwing
    val disconnected = LocalLlmBridge(serverBaseUrl = "http://127.0.0.1:${server.address.port}")
    assertFalse(disconnected.checkHealth())
    assertNull(disconnected.queryLocalServer("Hello?"))
  }
}
