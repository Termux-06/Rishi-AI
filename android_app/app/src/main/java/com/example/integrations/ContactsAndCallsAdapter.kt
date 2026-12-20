package com.example.integrations

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.CallLog
import android.provider.ContactsContract
import com.example.data.model.CallLogEntry
import com.example.data.model.ContactMatch

data class AdapterResult(
  val success: Boolean,
  val userAssisted: Boolean = false,
  val verificationMessage: String,
  val errorMessage: String = ""
)

class ContactsAndCallsAdapter(private val context: Context) {

  fun lookupContacts(query: String): List<ContactMatch> {
    if (!PermissionChecker.hasPermission(context, Manifest.permission.READ_CONTACTS)) {
      return emptyList()
    }
    val cleanQuery = query.trim()
    if (cleanQuery.isBlank()) return emptyList()

    val results = linkedMapOf<String, ContactMatch>()
    val cr = context.contentResolver

    runCatching {
      val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
      val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER
      )
      val selection = "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?"
      cr.query(uri, projection, selection, arrayOf("%$cleanQuery%"), null)?.use { cursor ->
        while (cursor.moveToNext()) {
          val id = cursor.getString(0) ?: continue
          val name = cursor.getString(1) ?: continue
          val phone = cursor.getString(2)
          results[id] = ContactMatch(id = id, displayName = name, phoneNumber = phone, email = null)
        }
      }

      val emailUri = ContactsContract.CommonDataKinds.Email.CONTENT_URI
      val emailProj = arrayOf(
        ContactsContract.CommonDataKinds.Email.CONTACT_ID,
        ContactsContract.CommonDataKinds.Email.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Email.ADDRESS
      )
      val emailSel = "${ContactsContract.CommonDataKinds.Email.DISPLAY_NAME} LIKE ?"
      cr.query(emailUri, emailProj, emailSel, arrayOf("%$cleanQuery%"), null)?.use { cursor ->
        while (cursor.moveToNext()) {
          val id = cursor.getString(0) ?: continue
          val name = cursor.getString(1) ?: continue
          val email = cursor.getString(2)
          val existing = results[id]
          results[id] = existing?.copy(email = email)
            ?: ContactMatch(id = id, displayName = name, phoneNumber = null, email = email)
        }
      }
    }

    return results.values.take(10)
  }

  fun loadAllContacts(limit: Int = 60): List<ContactMatch> {
    if (!PermissionChecker.hasPermission(context, Manifest.permission.READ_CONTACTS)) {
      return emptyList()
    }
    val results = linkedMapOf<String, ContactMatch>()
    runCatching {
      val uri = ContactsContract.CommonDataKinds.Phone.CONTENT_URI
      val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER
      )
      context.contentResolver.query(
        uri,
        projection,
        null,
        null,
        "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} ASC"
      )?.use { cursor ->
        while (cursor.moveToNext() && results.size < limit) {
          val id = cursor.getString(0) ?: continue
          val name = cursor.getString(1) ?: continue
          val phone = cursor.getString(2)
          if (!results.containsKey(id)) {
            results[id] = ContactMatch(id = id, displayName = name, phoneNumber = phone, email = null)
          }
        }
      }
    }
    return results.values.toList()
  }

  fun fetchDetailedCallLog(limit: Int = 30): List<CallLogEntry> {
    if (!PermissionChecker.hasPermission(context, Manifest.permission.READ_CALL_LOG)) {
      return emptyList()
    }
    val list = mutableListOf<CallLogEntry>()
    runCatching {
      val proj = arrayOf(
        CallLog.Calls._ID,
        CallLog.Calls.NUMBER,
        CallLog.Calls.CACHED_NAME,
        CallLog.Calls.TYPE,
        CallLog.Calls.DURATION,
        CallLog.Calls.DATE
      )
      context.contentResolver.query(
        CallLog.Calls.CONTENT_URI,
        proj,
        null,
        null,
        "${CallLog.Calls.DATE} DESC"
      )?.use { cursor ->
        while (cursor.moveToNext() && list.size < limit) {
          val id = cursor.getString(0) ?: list.size.toString()
          val number = cursor.getString(1)?.takeIf { it.isNotBlank() } ?: "Private Number"
          val cachedName = cursor.getString(2)?.takeIf { it.isNotBlank() }
          val isUnknown = cachedName == null
          val typeLabel = when (cursor.getInt(3)) {
            CallLog.Calls.INCOMING_TYPE -> "INCOMING"
            CallLog.Calls.OUTGOING_TYPE -> "OUTGOING"
            CallLog.Calls.MISSED_TYPE -> "MISSED"
            CallLog.Calls.REJECTED_TYPE -> "REJECTED"
            else -> "CALL"
          }
          val duration = cursor.getInt(4)
          val dateMs = cursor.getLong(5)
          list.add(
            CallLogEntry(
              id = id,
              number = number,
              displayName = cachedName ?: "Unknown Caller",
              callType = typeLabel,
              isUnknown = isUnknown,
              durationSeconds = duration,
              timestampMillis = dateMs
            )
          )
        }
      }
    }
    return list
  }

  fun fetchRecentUnknownOrMissedCalls(): List<String> {
    return fetchDetailedCallLog(limit = 6).map { entry ->
      "${entry.callType.lowercase().replaceFirstChar { it.uppercase() }}: ${entry.displayName} (${entry.number})"
    }
  }

  fun placeCall(
    phoneOrName: String,
    resolvedPhone: String?,
    aiScriptToSpeak: String? = null
  ): AdapterResult {
    val number = resolvedPhone?.takeIf { it.isNotBlank() }
      ?: phoneOrName.takeIf { it.any(Char::isDigit) }

    if (number.isNullOrBlank()) {
      val dialIntent = Intent(Intent.ACTION_DIAL).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
      }
      return runCatching {
        context.startActivity(dialIntent)
        AdapterResult(
          success = true,
          userAssisted = true,
          verificationMessage = "No saved phone number found for \"$phoneOrName\". Opened Dialer for manual selection."
        )
      }.getOrElse {
        AdapterResult(false, false, "", "Unable to open Dialer: ${it.message}")
      }
    }

    if (!aiScriptToSpeak.isNullOrBlank()) {
      RishiCallCoordinator.armOutgoingAiCall(phoneOrName, number, aiScriptToSpeak)
    }

    val hasCallPerm = PermissionChecker.hasPermission(context, Manifest.permission.CALL_PHONE)
    val action = if (hasCallPerm) Intent.ACTION_CALL else Intent.ACTION_DIAL
    val intent = Intent(action, Uri.parse("tel:${Uri.encode(number)}")).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

    return runCatching {
      context.startActivity(intent)
      if (hasCallPerm && !aiScriptToSpeak.isNullOrBlank()) {
        // Also start the foreground speaker + recorder service immediately so speaker & recorder attach cleanly on connect
        val svc = Intent(context, RishiCallAssistantService::class.java).apply {
          this.action = RishiCallAssistantService.ACTION_START_CALL_SESSION
          putExtra(RishiCallAssistantService.EXTRA_DIRECTION, "OUTGOING_AI")
          putExtra(RishiCallAssistantService.EXTRA_CALLER_NAME, phoneOrName)
          putExtra(RishiCallAssistantService.EXTRA_PHONE_NUMBER, number)
          putExtra(RishiCallAssistantService.EXTRA_SCRIPT, aiScriptToSpeak)
          putExtra(RishiCallAssistantService.EXTRA_ANSWERED, true)
        }
        runCatching {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(svc)
          } else {
            context.startService(svc)
          }
        }
        AdapterResult(
          success = true,
          userAssisted = false,
          verificationMessage = "AI Call placed to $phoneOrName ($number). RISHI will speak your script & record the call locally."
        )
      } else if (hasCallPerm) {
        AdapterResult(
          success = true,
          userAssisted = false,
          verificationMessage = "Initiated call to $phoneOrName ($number) via Android Telephony."
        )
      } else {
        AdapterResult(
          success = true,
          userAssisted = true,
          verificationMessage = "Opened Dialer pre-filled with $number (CALL_PHONE permission not granted)."
        )
      }
    }.getOrElse {
      RishiCallCoordinator.clearPendingOutgoing()
      RishiCallCoordinator.clearStatus()
      AdapterResult(false, false, "", "Call dispatch failed: ${it.message}")
    }
  }
}
