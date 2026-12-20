package com.example.integrations

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.AlarmClock
import android.provider.Settings
import com.example.data.model.SystemHealthSnapshot
import java.util.Locale

class SystemAndWebAdapter(private val context: Context) {

  fun getSystemHealth(): SystemHealthSnapshot {
    val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
    val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
    val pct = if (level >= 0 && scale > 0) (level * 100) / scale else 85
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val healthInt = batteryIntent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
      ?: BatteryManager.BATTERY_HEALTH_GOOD
    val healthLabel = when (healthInt) {
      BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
      BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Warm"
      else -> "Normal"
    }

    val stat = StatFs(Environment.getDataDirectory().path)
    val totalBytes = stat.blockCountLong * stat.blockSizeLong
    val availBytes = stat.availableBlocksLong * stat.blockSizeLong
    val gb = 1024.0 * 1024.0 * 1024.0

    val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
    val memInfo = ActivityManager.MemoryInfo()
    am?.getMemoryInfo(memInfo)

    return SystemHealthSnapshot(
      batteryPercent = pct,
      isCharging = isCharging,
      batteryHealthLabel = healthLabel,
      freeStorageGb = availBytes / gb,
      totalStorageGb = totalBytes / gb,
      ramTotalGb = memInfo.totalMem / gb,
      ramAvailableGb = memInfo.availMem / gb,
      deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
      androidVersion = "Android ${Build.VERSION.RELEASE}"
    )
  }

  fun openInstalledApp(appQuery: String): AdapterResult {
    val target = appQuery.trim().lowercase(Locale.ROOT)
    val knownAliases = mapOf(
      "whatsapp" to "com.whatsapp",
      "gmail" to "com.google.android.gm",
      "drive" to "com.google.android.apps.docs",
      "google drive" to "com.google.android.apps.docs",
      "chrome" to "com.android.chrome",
      "calendar" to "com.google.android.calendar",
      "clock" to "com.google.android.deskclock",
      "youtube" to "com.google.android.youtube",
      "maps" to "com.google.android.apps.maps"
    )

    knownAliases[target]?.let { pkg ->
      val launch = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
      }
      if (launch != null) {
        return runCatching {
          context.startActivity(launch)
          AdapterResult(true, true, "Launched $appQuery ($pkg).")
        }.getOrElse {
          AdapterResult(false, false, "", "Could not start $appQuery: ${it.message}")
        }
      }
    }

    val mainIntent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
    val resolved = runCatching {
      context.packageManager.queryIntentActivities(mainIntent, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrDefault(emptyList())

    val matched = resolved.firstOrNull { info ->
      val label = info.loadLabel(context.packageManager).toString().lowercase(Locale.ROOT)
      label.contains(target) || info.activityInfo.packageName.lowercase(Locale.ROOT).contains(target)
    }

    if (matched != null) {
      val launch = context.packageManager.getLaunchIntentForPackage(matched.activityInfo.packageName)?.apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
      }
      if (launch != null) {
        return runCatching {
          context.startActivity(launch)
          val label = matched.loadLabel(context.packageManager).toString()
          AdapterResult(true, true, "Launched installed app \"$label\".")
        }.getOrElse {
          AdapterResult(false, false, "", "Failed launching app: ${it.message}")
        }
      }
    }

    if (target.contains("setting")) {
      return openSettingsShortcut("SETTINGS")
    }

    return AdapterResult(
      success = false,
      verificationMessage = "",
      errorMessage = "Installed app matching \"$appQuery\" was not found on this device."
    )
  }

  fun setAlarm(hour: Int, minute: Int, message: String): AdapterResult {
    val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
      putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
      putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
      putExtra(AlarmClock.EXTRA_MESSAGE, message)
      putExtra(AlarmClock.EXTRA_SKIP_UI, false)
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    return runCatching {
      context.startActivity(intent)
      AdapterResult(
        success = true,
        userAssisted = true,
        verificationMessage = "Clock app opened to confirm alarm for ${String.format(Locale.US, "%02d:%02d", hour, minute)}."
      )
    }.getOrElse {
      AdapterResult(false, false, "", "No Clock app found to set alarm: ${it.message}")
    }
  }

  fun setTimer(seconds: Int, label: String): AdapterResult {
    val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
      putExtra(AlarmClock.EXTRA_LENGTH, seconds.coerceAtLeast(1))
      putExtra(AlarmClock.EXTRA_MESSAGE, label)
      putExtra(AlarmClock.EXTRA_SKIP_UI, false)
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    return runCatching {
      context.startActivity(intent)
      AdapterResult(
        success = true,
        userAssisted = true,
        verificationMessage = "Started ${seconds}s timer request in Clock app."
      )
    }.getOrElse {
      AdapterResult(false, false, "", "No Clock app found to set timer: ${it.message}")
    }
  }

  fun openSettingsShortcut(target: String): AdapterResult {
    val action = when (target.uppercase(Locale.ROOT)) {
      "WIFI" -> Settings.ACTION_WIFI_SETTINGS
      "BLUETOOTH" -> Settings.ACTION_BLUETOOTH_SETTINGS
      "NOTIFICATION_LISTENER" -> Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS
      "APP_DETAILS" -> Settings.ACTION_APPLICATION_DETAILS_SETTINGS
      else -> Settings.ACTION_SETTINGS
    }
    val intent = Intent(action).apply {
      if (action == Settings.ACTION_APPLICATION_DETAILS_SETTINGS) {
        data = Uri.fromParts("package", context.packageName, null)
      }
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    return runCatching {
      context.startActivity(intent)
      AdapterResult(true, true, "Opened Android $target settings.")
    }.getOrElse {
      AdapterResult(false, false, "", "Unable to open settings: ${it.message}")
    }
  }

  fun launchWebLookup(query: String, webAgentEnabled: Boolean): AdapterResult {
    if (!webAgentEnabled) {
      return AdapterResult(
        success = false,
        verificationMessage = "",
        errorMessage = "Internet Web Agent is OFF (Offline-Only mode active). Enable \"Optional Web Research\" in Settings to launch browser lookups."
      )
    }

    val url = "https://duckduckgo.com/?q=${Uri.encode(query)}"
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
      flags = Intent.FLAG_ACTIVITY_NEW_TASK
    }
    return runCatching {
      context.startActivity(intent)
      AdapterResult(
        success = true,
        userAssisted = true,
        verificationMessage = "Opened browser research tab for \"$query\"."
      )
    }.getOrElse {
      AdapterResult(false, false, "", "No web browser available: ${it.message}")
    }
  }
}
