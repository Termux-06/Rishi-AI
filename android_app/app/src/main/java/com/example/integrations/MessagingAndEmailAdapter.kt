package com.example.integrations

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager

class MessagingAndEmailAdapter(private val context: Context) {

  fun composeWhatsAppMessage(phoneNumber: String?, recipientName: String, message: String): AdapterResult {
    val cleanDigits = phoneNumber.orEmpty().filter { it.isDigit() || it == '+' }.removePrefix("+")
    val hasWhatsApp = PermissionChecker.isPackageInstalled(context, "com.whatsapp") ||
      PermissionChecker.isPackageInstalled(context, "com.whatsapp.w4b")

    if (cleanDigits.length >= 8 && hasWhatsApp) {
      val waUri = Uri.parse("https://api.whatsapp.com/send?phone=$cleanDigits&text=${Uri.encode(message)}")
      val waIntent = Intent(Intent.ACTION_VIEW, waUri).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
        if (PermissionChecker.isPackageInstalled(context, "com.whatsapp")) {
          setPackage("com.whatsapp")
        }
      }
      val launched = runCatching { context.startActivity(waIntent) }.isSuccess
      if (launched) {
        return AdapterResult(
          success = true,
          userAssisted = true,
          verificationMessage = "Opened WhatsApp chat for $recipientName ($cleanDigits) with pre-filled message. Tap Send in WhatsApp to complete."
        )
      }
    }

    if (hasWhatsApp) {
      val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
        setPackage(if (PermissionChecker.isPackageInstalled(context, "com.whatsapp")) "com.whatsapp" else "com.whatsapp.w4b")
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
      }
      val launched = runCatching { context.startActivity(sendIntent) }.isSuccess
      if (launched) {
        return AdapterResult(
          success = true,
          userAssisted = true,
          verificationMessage = "Opened WhatsApp chooser for $recipientName with drafted text. Select chat and tap Send."
        )
      }
    }

    // Share sheet fallback if WhatsApp is not installed
    val shareIntent = Intent.createChooser(
      Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
      },
      "Send message to $recipientName"
    ).apply { flags = Intent.FLAG_ACTIVITY_NEW_TASK }

    return runCatching {
      context.startActivity(shareIntent)
      AdapterResult(
        success = true,
        userAssisted = true,
        verificationMessage = "WhatsApp not detected; opened Android Share sheet with drafted message for $recipientName."
      )
    }.getOrElse {
      AdapterResult(false, false, "", "Could not open WhatsApp or Share sheet: ${it.message}")
    }
  }

  fun summarizeMessagingNotifications(filterWhatsAppOnly: Boolean): AdapterResult {
    if (!PermissionChecker.isNotificationListenerEnabled(context)) {
      return AdapterResult(
        success = false,
        verificationMessage = "",
        errorMessage = "Notification Reader access is off. Enable it in Permission Setup to summarize incoming alerts locally."
      )
    }

    val all = NotificationVault.items.value
    val filtered = if (filterWhatsAppOnly) {
      all.filter { it.packageName.startsWith("com.whatsapp") }
    } else {
      all
    }

    if (filtered.isEmpty()) {
      return AdapterResult(
        success = true,
        userAssisted = false,
        verificationMessage = "Checked local notification vault: no new messages captured yet since listener was enabled."
      )
    }

    val digest = filtered.take(5).joinToString(" | ") { "${it.appLabel} (${it.title}): ${it.body}" }
    return AdapterResult(
      success = true,
      userAssisted = false,
      verificationMessage = "Summarized ${filtered.size} local notification(s): $digest"
    )
  }

  fun sendSms(phoneNumber: String?, recipientName: String, message: String): AdapterResult {
    val cleanNumber = phoneNumber?.trim().orEmpty()
    val hasSmsPerm = PermissionChecker.hasPermission(context, Manifest.permission.SEND_SMS)

    if (cleanNumber.isNotBlank() && hasSmsPerm) {
      return runCatching {
        val smsManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
          context.getSystemService(SmsManager::class.java)
        } else {
          @Suppress("DEPRECATION")
          SmsManager.getDefault()
        }
        val parts = smsManager.divideMessage(message)
        smsManager.sendMultipartTextMessage(cleanNumber, null, parts, null, null)
        AdapterResult(
          success = true,
          userAssisted = false,
          verificationMessage = "Dispatched SMS (${parts.size} part) to $recipientName ($cleanNumber)."
        )
      }.getOrElse {
        fallbackSmsIntent(cleanNumber, recipientName, message)
      }
    }

    return fallbackSmsIntent(cleanNumber, recipientName, message)
  }

  private fun fallbackSmsIntent(number: String, recipientName: String, message: String): AdapterResult {
    val uri = Uri.parse("smsto:${Uri.encode(number)}")
    val smsIntent = Intent(Intent.ACTION_SENDTO, uri).apply {
      putExtra("sms_body", message)
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    return runCatching {
      context.startActivity(smsIntent)
      AdapterResult(
        success = true,
        userAssisted = true,
        verificationMessage = "Opened Messages app pre-filled for $recipientName. Tap Send to deliver SMS."
      )
    }.getOrElse {
      AdapterResult(false, false, "", "No SMS app available: ${it.message}")
    }
  }

  fun composeGmail(recipientEmail: String?, recipientName: String, subject: String, body: String): AdapterResult {
    val toAddress = recipientEmail?.takeIf { it.contains("@") }.orEmpty()
    val mailtoUri = Uri.parse(
      "mailto:${Uri.encode(toAddress)}?subject=${Uri.encode(subject)}&body=${Uri.encode(body)}"
    )
    val intent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
      if (PermissionChecker.isPackageInstalled(context, "com.google.android.gm")) {
        setPackage("com.google.android.gm")
      }
    }

    return runCatching {
      context.startActivity(intent)
      val appUsed = if (intent.`package` == "com.google.android.gm") "Gmail" else "Email app"
      val targetLabel = toAddress.ifBlank { recipientName }
      AdapterResult(
        success = true,
        userAssisted = true,
        verificationMessage = "Opened $appUsed compose draft for $targetLabel (Subject: \"$subject\"). Review & tap Send."
      )
    }.getOrElse {
      // Try chooser without package pin
      val genericIntent = Intent(Intent.ACTION_SENDTO, mailtoUri).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
      }
      runCatching {
        context.startActivity(genericIntent)
        AdapterResult(
          success = true,
          userAssisted = true,
          verificationMessage = "Opened default email client draft for $recipientName."
        )
      }.getOrElse { err ->
        AdapterResult(false, false, "", "No email client installed: ${err.message}")
      }
    }
  }
}
