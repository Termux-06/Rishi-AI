package com.example.integrations

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.content.ContextCompat

data class PermissionStatusItem(
  val permission: String,
  val title: String,
  val rationale: String,
  val isGranted: Boolean,
  val fallbackNote: String,
  val isRuntimeRequestable: Boolean = true
)

object PermissionChecker {

  fun hasPermission(context: Context, permission: String): Boolean {
    if (permission.isBlank()) return true
    return ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
  }

  fun isPackageInstalled(context: Context, packageName: String): Boolean {
    return runCatching {
      context.packageManager.getPackageInfo(packageName, 0)
      true
    }.getOrDefault(false)
  }

  fun isNotificationListenerEnabled(context: Context): Boolean {
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
      ?: return false
    val cn = ComponentName(context, RishiNotificationListenerService::class.java)
    return flat.split(":").any { it.equals(cn.flattenToString(), ignoreCase = true) }
  }

  fun getAllPermissionStatuses(context: Context): List<PermissionStatusItem> {
    val list = mutableListOf(
      PermissionStatusItem(
        permission = Manifest.permission.RECORD_AUDIO,
        title = "Microphone (Voice Assistant)",
        rationale = "Capture voice commands in Tamil, English, and Thanglish.",
        isGranted = hasPermission(context, Manifest.permission.RECORD_AUDIO),
        fallbackNote = "You can still type any command in AI Chat."
      ),
      PermissionStatusItem(
        permission = Manifest.permission.READ_CONTACTS,
        title = "Contacts Lookup",
        rationale = "Resolve names like \"Karthik-ku\" to real phone numbers and emails.",
        isGranted = hasPermission(context, Manifest.permission.READ_CONTACTS),
        fallbackNote = "You can enter phone numbers or save local aliases in Memory."
      ),
      PermissionStatusItem(
        permission = Manifest.permission.READ_CALENDAR,
        title = "Read Calendar",
        rationale = "Generate daily schedule summaries locally on-device.",
        isGranted = hasPermission(context, Manifest.permission.READ_CALENDAR),
        fallbackNote = "Calendar app opens directly for viewing events."
      ),
      PermissionStatusItem(
        permission = Manifest.permission.WRITE_CALENDAR,
        title = "Write Calendar",
        rationale = "Create, update, and verify scheduled meetings directly.",
        isGranted = hasPermission(context, Manifest.permission.WRITE_CALENDAR),
        fallbackNote = "Falls back to pre-filled Calendar Intent screen."
      ),
      PermissionStatusItem(
        permission = Manifest.permission.CALL_PHONE,
        title = "Make Phone Calls",
        rationale = "Place approved AI and manual calls directly when you confirm.",
        isGranted = hasPermission(context, Manifest.permission.CALL_PHONE),
        fallbackNote = "Falls back safely to Android Dialer pre-fill (ACTION_DIAL)."
      ),
      PermissionStatusItem(
        permission = Manifest.permission.READ_PHONE_STATE,
        title = "Detect Incoming & Active Calls",
        rationale = "Detect incoming calls so RISHI can attend when you enable Auto-Attend.",
        isGranted = hasPermission(context, Manifest.permission.READ_PHONE_STATE),
        fallbackNote = "Required only for automatic call state detection."
      ),
      PermissionStatusItem(
        permission = Manifest.permission.READ_CALL_LOG,
        title = "Call Log Assistance",
        rationale = "Identify recent or unknown callers locally when requested.",
        isGranted = hasPermission(context, Manifest.permission.READ_CALL_LOG),
        fallbackNote = "Disabled unless explicitly granted."
      ),
      PermissionStatusItem(
        permission = Manifest.permission.SEND_SMS,
        title = "Send SMS",
        rationale = "Send approved SMS messages directly from RISHI.",
        isGranted = hasPermission(context, Manifest.permission.SEND_SMS),
        fallbackNote = "Falls back to opening default Messages app pre-filled."
      )
    )

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      list.add(
        PermissionStatusItem(
          permission = Manifest.permission.ANSWER_PHONE_CALLS,
          title = "Auto-Attend Incoming Calls",
          rationale = "Allow RISHI to answer incoming calls automatically when you turn on AI Auto-Attend.",
          isGranted = hasPermission(context, Manifest.permission.ANSWER_PHONE_CALLS),
          fallbackNote = "Without this, RISHI alerts you instead of answering."
        )
      )
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      list.add(
        PermissionStatusItem(
          permission = Manifest.permission.POST_NOTIFICATIONS,
          title = "Notifications & Reminders",
          rationale = "Deliver scheduled reminders, call alerts, and task updates.",
          isGranted = hasPermission(context, Manifest.permission.POST_NOTIFICATIONS),
          fallbackNote = "Reminders remain visible inside Task History."
        )
      )
    }

    list.add(
      PermissionStatusItem(
        permission = "SPECIAL_NOTIFICATION_LISTENER",
        title = "Notification Reader (Optional)",
        rationale = "Summarize incoming WhatsApp, Gmail, and system alerts locally.",
        isGranted = isNotificationListenerEnabled(context),
        fallbackNote = "Optional special access in Android Settings.",
        isRuntimeRequestable = false
      )
    )
    return list
  }
}
