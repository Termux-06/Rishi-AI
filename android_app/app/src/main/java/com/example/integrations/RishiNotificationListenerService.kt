package com.example.integrations

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.data.model.CapturedNotificationItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RishiNotificationListenerService : NotificationListenerService() {

  override fun onNotificationPosted(sbn: StatusBarNotification?) {
    if (sbn == null) return
    if (sbn.packageName == packageName) return

    val extras = sbn.notification?.extras ?: return
    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
    val body = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
    if (title.isBlank() && body.isBlank()) return

    val appLabel = runCatching {
      val info = packageManager.getApplicationInfo(sbn.packageName, 0)
      packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(sbn.packageName)

    val isMessaging = sbn.packageName in setOf(
      "com.whatsapp",
      "com.whatsapp.w4b",
      "com.google.android.gm",
      "com.google.android.apps.messaging"
    )

    val item = CapturedNotificationItem(
      id = "${sbn.key}_${sbn.postTime}",
      packageName = sbn.packageName,
      appLabel = appLabel,
      title = title.ifBlank { appLabel },
      body = body,
      timestampMillis = sbn.postTime,
      isMessagingApp = isMessaging
    )

    NotificationVault.add(item)
  }

  override fun onNotificationRemoved(sbn: StatusBarNotification?) {
    // Keep brief local summary cache unless user clears it from Privacy Dashboard.
  }
}

object NotificationVault {
  private const val MAX_ITEMS = 40
  private val _items = MutableStateFlow<List<CapturedNotificationItem>>(emptyList())
  val items: StateFlow<List<CapturedNotificationItem>> = _items.asStateFlow()

  fun add(item: CapturedNotificationItem) {
    val updated = (listOf(item) + _items.value.filterNot { it.id == item.id }).take(MAX_ITEMS)
    _items.value = updated
  }

  fun clear() {
    _items.value = emptyList()
  }
}
