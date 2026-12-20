package com.example.ui.navigation

object RishiRoutes {
  const val SPLASH = "splash"
  const val ONBOARDING = "onboarding"
  const val PERMISSIONS = "permissions"
  const val DASHBOARD = "dashboard"
  const val CALLS = "calls"
  const val CHAT = "chat"
  const val VOICE = "voice"
  const val TASK_EXECUTION = "execution/{taskId}"
  const val INTEGRATIONS = "integrations"
  const val CONNECTED_ACCOUNTS = "accounts"
  const val MEMORY = "memory"
  const val HISTORY = "history"
  const val SETTINGS = "settings"
  const val PRIVACY = "privacy"

  fun taskExecution(taskId: Long): String = "execution/$taskId"
}
