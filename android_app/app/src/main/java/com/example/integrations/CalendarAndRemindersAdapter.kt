package com.example.integrations

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class CalendarAndRemindersAdapter(private val context: Context) {

  fun createCalendarEvent(
    title: String,
    description: String,
    startTimeMillis: Long,
    durationMinutes: Int = 60
  ): AdapterResult {
    val endTimeMillis = startTimeMillis + durationMinutes * 60_000L
    val hasWrite = PermissionChecker.hasPermission(context, Manifest.permission.WRITE_CALENDAR)
    val hasRead = PermissionChecker.hasPermission(context, Manifest.permission.READ_CALENDAR)

    if (hasWrite && hasRead) {
      val calendarId = findPrimaryCalendarId()
      if (calendarId != null) {
        val values = ContentValues().apply {
          put(CalendarContract.Events.DTSTART, startTimeMillis)
          put(CalendarContract.Events.DTEND, endTimeMillis)
          put(CalendarContract.Events.TITLE, title)
          put(CalendarContract.Events.DESCRIPTION, description)
          put(CalendarContract.Events.CALENDAR_ID, calendarId)
          put(CalendarContract.Events.EVENT_TIMEZONE, TimeZone.getDefault().id)
        }
        val insertedUri = runCatching {
          context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
        }.getOrNull()

        if (insertedUri != null) {
          val eventId = insertedUri.lastPathSegment ?: "ok"
          val formatted = SimpleDateFormat("EEE, MMM d h:mm a", Locale.getDefault()).format(Date(startTimeMillis))
          return AdapterResult(
            success = true,
            userAssisted = false,
            verificationMessage = "Verified Calendar event #$eventId created for \"$title\" on $formatted."
          )
        }
      }
    }

    // Fallback to standard Calendar ACTION_INSERT Intent (zero-permission handoff)
    val insertIntent = Intent(Intent.ACTION_INSERT).apply {
      data = CalendarContract.Events.CONTENT_URI
      putExtra(CalendarContract.Events.TITLE, title)
      putExtra(CalendarContract.Events.DESCRIPTION, description)
      putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startTimeMillis)
      putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endTimeMillis)
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }

    return runCatching {
      context.startActivity(insertIntent)
      AdapterResult(
        success = true,
        userAssisted = true,
        verificationMessage = "Opened Calendar pre-filled with \"$title\". Tap Save in Calendar to finalize."
      )
    }.getOrElse {
      AdapterResult(false, false, "", "No Calendar app or permission available: ${it.message}")
    }
  }

  fun deleteCalendarEventByTitle(titleQuery: String): AdapterResult {
    if (!PermissionChecker.hasPermission(context, Manifest.permission.WRITE_CALENDAR) ||
      !PermissionChecker.hasPermission(context, Manifest.permission.READ_CALENDAR)
    ) {
      return AdapterResult(
        success = false,
        verificationMessage = "",
        errorMessage = "Calendar Read/Write permission is required to delete events directly."
      )
    }

    val clean = titleQuery.trim().ifBlank { "Meeting" }
    val uri = CalendarContract.Events.CONTENT_URI
    val proj = arrayOf(CalendarContract.Events._ID, CalendarContract.Events.TITLE)
    val sel = "${CalendarContract.Events.TITLE} LIKE ? AND ${CalendarContract.Events.DELETED} = 0"
    var targetId: Long? = null
    var targetTitle = ""

    runCatching {
      context.contentResolver.query(uri, proj, sel, arrayOf("%$clean%"), "${CalendarContract.Events.DTSTART} DESC")?.use { c ->
        if (c.moveToFirst()) {
          targetId = c.getLong(0)
          targetTitle = c.getString(1) ?: clean
        }
      }
    }

    val id = targetId ?: return AdapterResult(
      success = false,
      verificationMessage = "",
      errorMessage = "No matching calendar event found for \"$clean\"."
    )

    val deleteUri = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id)
    val deletedRows = runCatching { context.contentResolver.delete(deleteUri, null, null) }.getOrDefault(0)
    return if (deletedRows > 0) {
      AdapterResult(true, false, "Verified deletion of calendar event \"$targetTitle\" (#$id).")
    } else {
      AdapterResult(false, false, "", "Calendar provider rejected deleting event #$id.")
    }
  }

  fun getTodayScheduleSummary(): Pair<AdapterResult, List<String>> {
    if (!PermissionChecker.hasPermission(context, Manifest.permission.READ_CALENDAR)) {
      return AdapterResult(
        success = false,
        verificationMessage = "",
        errorMessage = "READ_CALENDAR permission is not granted."
      ) to emptyList()
    }

    val startCal = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 0)
      set(Calendar.MINUTE, 0)
      set(Calendar.SECOND, 0)
    }
    val endCal = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 23)
      set(Calendar.MINUTE, 59)
      set(Calendar.SECOND, 59)
    }

    val events = mutableListOf<String>()
    val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault())

    runCatching {
      val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
      ContentUris.appendId(builder, startCal.timeInMillis)
      ContentUris.appendId(builder, endCal.timeInMillis)

      val proj = arrayOf(
        CalendarContract.Instances.TITLE,
        CalendarContract.Instances.BEGIN
      )
      context.contentResolver.query(
        builder.build(),
        proj,
        null,
        null,
        "${CalendarContract.Instances.BEGIN} ASC"
      )?.use { cursor ->
        while (cursor.moveToNext() && events.size < 10) {
          val title = cursor.getString(0) ?: "Untitled Event"
          val begin = cursor.getLong(1)
          events.add("${timeFmt.format(Date(begin))} — $title")
        }
      }
    }

    val msg = if (events.isEmpty()) {
      "Checked device calendar: no events scheduled for today."
    } else {
      "Found ${events.size} event(s) today: ${events.joinToString("; ")}"
    }
    return AdapterResult(true, false, msg) to events
  }

  fun scheduleLocalReminder(title: String, body: String, triggerAtMillis: Long, requestCode: Int): AdapterResult {
    ReminderBroadcastReceiver.ensureChannel(context)
    val intent = Intent(context, ReminderBroadcastReceiver::class.java).apply {
      putExtra(ReminderBroadcastReceiver.EXTRA_TITLE, title)
      putExtra(ReminderBroadcastReceiver.EXTRA_BODY, body)
      putExtra(ReminderBroadcastReceiver.EXTRA_NOTIF_ID, requestCode)
    }
    val pending = PendingIntent.getBroadcast(
      context,
      requestCode,
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
      ?: return AdapterResult(false, false, "", "AlarmManager unavailable.")

    val safeTrigger = maxOf(triggerAtMillis, System.currentTimeMillis() + 5_000L)
    runCatching {
      alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pending)
    }.onFailure {
      return AdapterResult(false, false, "", "Failed to schedule local reminder: ${it.message}")
    }

    val formatted = SimpleDateFormat("EEE, MMM d h:mm a", Locale.getDefault()).format(Date(safeTrigger))
    return AdapterResult(
      success = true,
      userAssisted = false,
      verificationMessage = "Scheduled local reminder \"$title\" for $formatted."
    )
  }

  private fun findPrimaryCalendarId(): Long? {
    val proj = arrayOf(
      CalendarContract.Calendars._ID,
      CalendarContract.Calendars.IS_PRIMARY
    )
    var fallbackId: Long? = null
    runCatching {
      context.contentResolver.query(CalendarContract.Calendars.CONTENT_URI, proj, null, null, null)?.use { c ->
        while (c.moveToNext()) {
          val id = c.getLong(0)
          val isPrimary = c.getInt(1) == 1
          if (fallbackId == null) fallbackId = id
          if (isPrimary) return id
        }
      }
    }
    return fallbackId
  }
}
