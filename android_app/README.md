# RISHI AI — Personal AI Agent (Android)

**RISHI AI** is a privacy-first, 100% offline-capable personal AI agent built natively in Kotlin and Jetpack Compose for Android 14 (targeted for Redmi Note 14 5G and compatible Android devices). It understands **English**, **Tamil (தமிழ்)**, and **Thanglish**, converts compound instructions into verifiable multi-step plans, pauses for explicit user approval before sensitive actions, and runs entirely on-device with zero cloud AI or OAuth dependencies.

---

## Core Architecture

- **Offline Multilingual NLU Engine (`LocalNluEngine`)**:
  - Auto-detects English, Tamil script, and romanized Thanglish.
  - Splits compound multi-app instructions (e.g., *"Tomorrow 10 AM meeting schedule pannu. Karthik-ku WhatsApp message send pannu. Meeting details Gmail-la send pannu."*).
  - Resolves relative dates/times (*naalaikku*, *innaikku*, *kalai 9 mani*, *tomorrow 10 AM*) and personal aliases from local Room memory.
- **Central Task Manager (`AgentOrchestrator`)**:
  - Separates **Planning → Approval → Sequential Execution → Verification**.
  - Enforces explicit approval before sending WhatsApp/SMS, composing Gmail, making direct phone calls, sharing files, or deleting calendar events.
  - Never reports a task as verified unless the underlying Android ContentProvider or Intent handoff confirms execution.
- **Local Privacy Persistence (`Room` + `DataStore`)**:
  - Stores conversations, task steps, local memories, scheduled reminders, and privacy audit logs on-device (`allowBackup="false"`).
  - Includes JSON local export and one-tap selective/full wipe in **Privacy Dashboard**.
- **Brand Logo & Dynamic Light Theme Extractor (`LogoPaletteExtractor`)**:
  - Uses the zero-permission Android Photo Picker (`PickVisualMedia`) to extract contrast-safe light theme primary and accent colors directly from your uploaded app logo.

---

## Integrations & Honest Android 14 Boundaries

| Module | Implementation | Offline / No-OAuth Behavior |
|---|---|---|
| **Calls & Contacts** | `ContactsContract`, `CallLog.Calls`, `ACTION_CALL` / `ACTION_DIAL` | Direct call when `CALL_PHONE` granted + approved; Dialer pre-fill fallback otherwise. |
| **WhatsApp & SMS** | `wa.me` / `ACTION_SEND`, `SmsManager` / `ACTION_SENDTO`, opt-in `NotificationListenerService` | Opens pre-filled WhatsApp compose for user Send tap (Android security boundary). |
| **Gmail & Email** | `ACTION_SENDTO` (`mailto:`) targeting `com.google.android.gm` | Pre-fills recipient, subject, and meeting summary. Inbox REST search disabled in No-OAuth mode. |
| **Drive & Documents** | Storage Access Framework (`OpenDocument`), `FileProvider`, offline extractive summarizer | Imports and summarizes `.txt`/`.md`/`.csv` documents offline; shares via `FileProvider` with approval. |
| **Calendar & Reminders** | `CalendarContract.Events` + `ACTION_INSERT` fallback + `AlarmManager` notifications | Reads today's schedule, inserts verified events, and schedules local reminders. |
| **Android System** | `BatteryManager`, `StatFs`, `ActivityManager`, `AlarmClock`, `PackageManager`, `Settings` | Real telemetry, alarms/timers, installed app launcher, and Settings shortcuts. |
| **Web Agent** | Browser `ACTION_VIEW` (DuckDuckGo lookup) | **OFF by default.** Must be explicitly toggled ON in Settings for browser lookups. |

---

## Setup & APK Build Instructions

1. **No API Keys Required**: RISHI AI runs 100% locally with no cloud LLM keys or OAuth client setup needed.
2. **Build Debug APK**:
   ```bash
   ./gradlew assembleDebug
   ```
   Output APK: `app/build/outputs/apk/debug/app-debug.apk`
3. **Run Unit & Robolectric Tests**:
   ```bash
   ./gradlew :app:testDebugUnitTest
   ```
4. **Exporting to Local Folder (`E:\Rishi_AI`)**:
   Use AI Studio's Export ZIP or GitHub push option to place the complete project inside `E:\Rishi_AI`, open in Android Studio (AGP 9.1+, JDK 17/21), and deploy to your Redmi Note 14 5G over USB debugging.
