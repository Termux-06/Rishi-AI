package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AiModelProfile
import com.example.data.model.LanguagePreference
import com.example.data.model.ThemePaletteOverride
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.rishiDataStore: DataStore<Preferences> by preferencesDataStore(name = "rishi_prefs")

data class RishiUserSettings(
  val isLoaded: Boolean = false,
  val onboardingCompleted: Boolean = false,
  val hasSetUserName: Boolean = false,
  val languagePreference: LanguagePreference = LanguagePreference.AUTO,
  val voiceSpeakBackEnabled: Boolean = true,
  val ttsSpeechRate: Float = 1.0f,
  val voiceLocale: String = "en-IN",
  val webAgentEnabled: Boolean = false,
  val trustedLowRiskAutomations: Boolean = true,
  val userDisplayName: String = "",
  val darkThemeEnabled: Boolean = false,
  val aiModelProfile: AiModelProfile = AiModelProfile.BALANCED,
  val autoAttendIncomingCalls: Boolean = false,
  val aiCallGreetingScript: String = "Vanakkam! I am RISHI, the AI assistant for {name}. Please tell me why you called after the tone, I am recording your message.",
  val themePaletteOverride: ThemePaletteOverride = ThemePaletteOverride()
)

class UserPreferencesRepository(private val context: Context) {

  private object Keys {
    val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
    val HAS_SET_USER_NAME = booleanPreferencesKey("has_set_user_name")
    val LANGUAGE_PREF = stringPreferencesKey("language_pref")
    val VOICE_SPEAK_BACK = booleanPreferencesKey("voice_speak_back")
    val TTS_RATE = floatPreferencesKey("tts_rate")
    val VOICE_LOCALE = stringPreferencesKey("voice_locale")
    val WEB_AGENT_ENABLED = booleanPreferencesKey("web_agent_enabled")
    val TRUSTED_LOW_RISK = booleanPreferencesKey("trusted_low_risk")
    val USER_NAME = stringPreferencesKey("user_name")
    val DARK_THEME = booleanPreferencesKey("dark_theme")
    val AI_MODEL_PROFILE = stringPreferencesKey("ai_model_profile")
    val AUTO_ATTEND_CALLS = booleanPreferencesKey("auto_attend_calls")
    val AI_CALL_SCRIPT = stringPreferencesKey("ai_call_script")
  }

  val settingsFlow: Flow<RishiUserSettings> = context.rishiDataStore.data.map { prefs ->
    val lang = prefs[Keys.LANGUAGE_PREF]?.let {
      runCatching { LanguagePreference.valueOf(it) }.getOrNull()
    } ?: LanguagePreference.AUTO

    val modelProfile = prefs[Keys.AI_MODEL_PROFILE]?.let {
      runCatching { AiModelProfile.valueOf(it) }.getOrNull()
    } ?: AiModelProfile.BALANCED

    val storedName = prefs[Keys.USER_NAME].orEmpty()
    val hasName = prefs[Keys.HAS_SET_USER_NAME] ?: storedName.isNotBlank()
    val onboardingDone = prefs[Keys.ONBOARDING_COMPLETED] ?: hasName

    RishiUserSettings(
      isLoaded = true,
      onboardingCompleted = onboardingDone,
      hasSetUserName = hasName,
      languagePreference = lang,
      voiceSpeakBackEnabled = prefs[Keys.VOICE_SPEAK_BACK] ?: true,
      ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.0f,
      voiceLocale = prefs[Keys.VOICE_LOCALE] ?: "en-IN",
      webAgentEnabled = prefs[Keys.WEB_AGENT_ENABLED] ?: false,
      trustedLowRiskAutomations = prefs[Keys.TRUSTED_LOW_RISK] ?: true,
      userDisplayName = storedName,
      darkThemeEnabled = prefs[Keys.DARK_THEME] ?: false,
      aiModelProfile = modelProfile,
      autoAttendIncomingCalls = prefs[Keys.AUTO_ATTEND_CALLS] ?: false,
      aiCallGreetingScript = prefs[Keys.AI_CALL_SCRIPT]
        ?: "Vanakkam! I am RISHI, the AI assistant for {name}. Please tell me why you called after the tone, I am recording your message.",
      themePaletteOverride = ThemePaletteOverride()
    )
  }

  suspend fun completeOnboardingWithProfile(userName: String) {
    val clean = userName.trim()
    context.rishiDataStore.edit {
      if (clean.isNotEmpty()) {
        it[Keys.USER_NAME] = clean
        it[Keys.HAS_SET_USER_NAME] = true
      } else if (it[Keys.USER_NAME].isNullOrBlank()) {
        it[Keys.USER_NAME] = "Friend"
        it[Keys.HAS_SET_USER_NAME] = true
      }
      it[Keys.ONBOARDING_COMPLETED] = true
    }
  }

  suspend fun setOnboardingCompleted(completed: Boolean) {
    context.rishiDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
  }

  suspend fun setLanguagePreference(pref: LanguagePreference) {
    context.rishiDataStore.edit { it[Keys.LANGUAGE_PREF] = pref.name }
  }

  suspend fun setVoiceSpeakBack(enabled: Boolean) {
    context.rishiDataStore.edit { it[Keys.VOICE_SPEAK_BACK] = enabled }
  }

  suspend fun setTtsSpeechRate(rate: Float) {
    context.rishiDataStore.edit { it[Keys.TTS_RATE] = rate.coerceIn(0.6f, 1.5f) }
  }

  suspend fun setVoiceLocale(locale: String) {
    context.rishiDataStore.edit { it[Keys.VOICE_LOCALE] = locale }
  }

  suspend fun setWebAgentEnabled(enabled: Boolean) {
    context.rishiDataStore.edit { it[Keys.WEB_AGENT_ENABLED] = enabled }
  }

  suspend fun setTrustedLowRiskAutomations(enabled: Boolean) {
    context.rishiDataStore.edit { it[Keys.TRUSTED_LOW_RISK] = enabled }
  }

  suspend fun setUserDisplayName(name: String) {
    val clean = name.trim()
    context.rishiDataStore.edit {
      it[Keys.USER_NAME] = clean.ifEmpty { "Friend" }
      it[Keys.HAS_SET_USER_NAME] = true
    }
  }

  suspend fun setDarkThemeEnabled(enabled: Boolean) {
    context.rishiDataStore.edit { it[Keys.DARK_THEME] = enabled }
  }

  suspend fun setAiModelProfile(profile: AiModelProfile) {
    context.rishiDataStore.edit { it[Keys.AI_MODEL_PROFILE] = profile.name }
  }

  suspend fun setAutoAttendIncomingCalls(enabled: Boolean) {
    context.rishiDataStore.edit { it[Keys.AUTO_ATTEND_CALLS] = enabled }
  }

  suspend fun setAiCallGreetingScript(script: String) {
    context.rishiDataStore.edit {
      it[Keys.AI_CALL_SCRIPT] = script.trim().ifBlank {
        "Vanakkam! I am RISHI, the AI assistant for {name}. Please tell me your message."
      }
    }
  }
}
