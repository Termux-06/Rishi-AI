package com.example.integrations

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.model.LocalDocumentItem
import java.io.File

class FilesAndDriveAdapter(private val context: Context) {

  private fun workspaceDir(): File {
    val dir = File(context.filesDir, "workspace")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun listWorkspaceDocuments(query: String = ""): List<LocalDocumentItem> {
    val files = workspaceDir().listFiles()?.sortedByDescending { it.lastModified() }.orEmpty()
    val filtered = if (query.isBlank()) files else files.filter {
      it.name.contains(query, ignoreCase = true)
    }
    return filtered.map { file ->
      val text = runCatching { file.readText().take(200) }.getOrDefault("")
      LocalDocumentItem(
        name = file.name,
        path = file.absolutePath,
        sizeBytes = file.length(),
        lastModifiedMillis = file.lastModified(),
        summaryPreview = summarizeTextOffline(text, maxSentences = 2)
      )
    }
  }

  fun createWorkspaceNote(rawName: String, content: String): AdapterResult {
    val safeName = rawName
      .replace(Regex("[^a-zA-Z0-9._-]"), "_")
      .trim('_')
      .ifBlank { "rishi_note_${System.currentTimeMillis()}" }
      .let { if (it.contains('.')) it else "$it.txt" }

    val file = File(workspaceDir(), safeName)
    return runCatching {
      file.writeText(content)
      AdapterResult(
        success = true,
        userAssisted = false,
        verificationMessage = "Saved local workspace document \"$safeName\" (${file.length()} bytes)."
      )
    }.getOrElse {
      AdapterResult(false, false, "", "Failed to write workspace file: ${it.message}")
    }
  }

  fun summarizeWorkspaceOrQuery(query: String): AdapterResult {
    val docs = listWorkspaceDocuments(query)
    if (docs.isEmpty()) {
      return AdapterResult(
        success = true,
        userAssisted = false,
        verificationMessage = "No matching local workspace notes found for \"${query.ifBlank { "all" }}\". Use Integrations → Drive & Files to import a document via Android File Picker."
      )
    }
    val top = docs.first()
    val fullText = runCatching { File(top.path).readText() }.getOrDefault("")
    val summary = summarizeTextOffline(fullText, maxSentences = 3)
    return AdapterResult(
      success = true,
      userAssisted = false,
      verificationMessage = "Offline summary of \"${top.name}\": $summary"
    )
  }

  fun summarizePickedUriOffline(uri: Uri): Pair<String, String> {
    val name = uri.lastPathSegment?.substringAfterLast('/') ?: "picked_document.txt"
    val rawText = runCatching {
      context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
    }.getOrDefault("")

    if (rawText.isBlank()) {
      return name to "Document \"$name\" has no readable plain text (binary/PDF preview requires an external viewer)."
    }

    // Save a local copy in workspace for offline access
    val safeFile = File(workspaceDir(), name.replace(Regex("[^a-zA-Z0-9._-]"), "_"))
    runCatching { safeFile.writeText(rawText.take(100_000)) }

    return name to summarizeTextOffline(rawText, maxSentences = 3)
  }

  fun shareDocumentWithApproval(query: String): AdapterResult {
    val docs = listWorkspaceDocuments(query)
    val target = docs.firstOrNull()
    if (target == null) {
      return AdapterResult(
        success = false,
        verificationMessage = "",
        errorMessage = "No workspace document found to share. Create or import a note first."
      )
    }

    val file = File(target.path)
    val contentUri = runCatching {
      FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull() ?: return AdapterResult(false, false, "", "FileProvider could not create secure URI.")

    val shareIntent = Intent(Intent.ACTION_SEND).apply {
      type = "text/plain"
      putExtra(Intent.EXTRA_STREAM, contentUri)
      putExtra(Intent.EXTRA_SUBJECT, file.name)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(shareIntent, "Share ${file.name}").apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    return runCatching {
      context.startActivity(chooser)
      AdapterResult(
        success = true,
        userAssisted = true,
        verificationMessage = "Opened Android Share sheet for \"${file.name}\" via FileProvider."
      )
    }.getOrElse {
      AdapterResult(false, false, "", "Share failed: ${it.message}")
    }
  }

  fun openGoogleDriveApp(): AdapterResult {
    val driveIntent = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.docs")?.apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    if (driveIntent != null) {
      return runCatching {
        context.startActivity(driveIntent)
        AdapterResult(
          success = true,
          userAssisted = true,
          verificationMessage = "Launched Google Drive app. In No-OAuth mode, use Storage Access Framework picker to import files into RISHI."
        )
      }.getOrElse {
        AdapterResult(false, false, "", "Could not launch Google Drive: ${it.message}")
      }
    }
    return AdapterResult(
      success = false,
      verificationMessage = "",
      errorMessage = "Google Drive app is not installed on this device."
    )
  }

  fun summarizeTextOffline(text: String, maxSentences: Int = 3): String {
    val clean = text.replace(Regex("\\s+"), " ").trim()
    if (clean.isBlank()) return "Empty document."
    val sentences = clean.split(Regex("(?<=[.!?])\\s+")).filter { it.length > 8 }
    if (sentences.size <= maxSentences) return clean.take(260)

    val wordFreq = clean.lowercase()
      .split(Regex("[^a-z0-9]+"))
      .filter { it.length > 3 }
      .groupingBy { it }
      .eachCount()

    val ranked = sentences.mapIndexed { idx, s ->
      val words = s.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 3 }
      val score = words.sumOf { wordFreq[it] ?: 0 } + if (idx == 0) 5 else 0
      Triple(idx, score, s)
    }.sortedByDescending { it.second }.take(maxSentences).sortedBy { it.first }

    return ranked.joinToString(" ") { it.third }.take(320)
  }
}
