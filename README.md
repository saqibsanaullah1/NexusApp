# NexusApp — Native Android UI for NEXUS-AI

**Version:** 8.5.2 (Kotlin + Jetpack Compose)
**Backend:** [NEXUS-AI](https://github.com/saqibsanaullah1/NEXUS-AI) v5.3.1

---

## 📖 Overview

NexusApp ek **native Android dashboard** hai jo NEXUS-AI backend se local Wi-Fi par connect hota hai. Backend laptop/PC ke health (CPU, RAM, Disk, Battery, Wi-Fi, Internet) ko monitor karta hai, aur yeh app usay real-time WebSocket par dikhata hai.

**No cloud, no internet required** — sirf local Wi-Fi.

---

## ✨ Features

### 🏠 Home
- Live gauges: CPU %, RAM %, Battery %, Disk %
- 1-hour performance graph (CPU + RAM lines, 0/50/100% Y-axis)
- Max CPU text (`Max CPU 53% • Last 1 hour` or `Spike 85% • Last 1 hour`)
- Wi-Fi + Internet connection status
- Live WebSocket indicator (`Last updated 0 sec ago`)

### 🔔 Alerts
- Last 24-hour history with grouping (`×N` badge for repeated alerts)
- Filter chips: `All` / `Critical` / `Warning` / `Info`
- Clear button (local UI only — backend DB untouched)
- Auto-sync with backend `system_events` table

### 💬 Chat
- Remote commands: `status`, `cpu`, `ram`, `disk`, `battery`, `wifi`, `internet`, `top`, `logs`, `help`, `time`, `date`
- Quick command chips
- Clean formatted responses (no raw dicts)

### 🔐 Security
- Bearer token auth (header, not query string)
- `allowBackup="false"` (token not leaked via backup)
- Cleartext traffic allowed for local Wi-Fi only (documented)

---

## 🔗 Backend Connection

| Channel | URL | Purpose |
|---------|-----|---------|
| **HTTP API** | `http://<laptop-ip>:8765/api/status` | Status fetch (fallback) |
| **HTTP Commands** | `http://<laptop-ip>:8765/api/command` | Chat commands |
| **WebSocket** | `ws://<laptop-ip>:8766/ws` | Real-time status + alerts |
| **Auth** | `Authorization: Bearer <NEXUS_MOBILE_TOKEN>` | All endpoints |

Default server: `http://192.168.128.165:8765` (configurable in Settings)

---

## 🚀 Setup

### Build + Install
```bash
cd NexusApp

# Build debug APK
./gradlew assembleDebug

# Install on connected phone (USB debugging enabled)
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Optional: reverse port forward (for adb reverse testing)
adb reverse tcp:8765 tcp:8765
adb reverse tcp:8766 tcp:8766
First Launch
Ensure laptop is running NEXUS-AI backend (nexus-monitor, nexus-dashboard, nexus-ws services)

Ensure phone + laptop on same Wi-Fi network

Open NexusApp → Settings

Set server URL: http://<laptop-ip>:8765 (e.g., http://192.168.128.165:8765)

Set token (from laptop ~/.config/nexus.env → NEXUS_MOBILE_TOKEN)

Enable "Background Alerts" for notifications when app is closed

🏗️ Architecture
text
MainActivity.kt
├── Compose UI (Home, Alerts, Chat screens)
├── WebSocket client (WsClient, auto-reconnect + backoff)
├── Alert logic (Activity-side, when Background Alerts off)
└── Alert sync from backend (`pending_events`, `alerts`, `events`)

NexusAlertService.kt (Foreground Service)
├── WebSocket connection (persistent)
├── Alert monitoring (background)
├── Local notifications (Android 13+ POST_NOTIFICATIONS)
└── Sync with SharedPreferences (single source of truth)
Data Flow
Foreground: Activity WebSocket → UI updates + local samples → graph

Background: Service WebSocket → alerts → notifications

On alert: Backend system_events → app syncs → UI + notification (once)

Clear: Local alerts_cleared_at timestamp → skips older server events

🧪 Audit Fixes Applied
From Claude AI security audit (v8.5.2):

#	Fix	Impact
P0 #1	Activity vs Service alert overwrite	Prevents lost alerts
P0 #2	Background notification missing	Notifications now fire
P0 #3	Cleartext token risk	Documented (TLS is future work)
P0 #4	allowBackup="false"	Token not leaked via backup
P1	Clock skew tolerance (±5 min)	Notifications work with clock drift
P1	Notification tap → Alerts screen	Better UX
P1	Frame size limit (1 MB)	Memory protection
P1	Alert trim order (sort by time)	Newest alerts preserved
📦 Version History
Version	Date	Changes
v8.5.2	2026-12-30	Audit fixes (P0 #1/#2/#4), clock skew, notification tap, frame cap, version text
v8.5.1	2026-12-28	Group badge squeeze fix
v8.5.0	2026-12-27	Alert History grouping (×N badge)
v7.x	2026-12-26	Initial baseline (Home + Chat + Alerts)
🛠️ Development
Requirements
Android Studio (or just Gradle CLI)

Android SDK (compileSdk 34+, minSdk 26)

Kotlin 2.x, Jetpack Compose BOM 2024.09.00

Build Commands
bash
./gradlew assembleDebug        # Debug APK
./gradlew assembleRelease      # Release APK (requires signing config)
./gradlew installDebug         # Install on connected device
./gradlew clean                # Clean build
Project Structure
text
NexusApp/
├── app/
│   ├── build.gradle.kts
│   ├── proguard-rules.pro
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/saqib/nexus/
│       │   ├── MainActivity.kt           # UI + WebSocket client + alerts
│       │   └── NexusAlertService.kt      # Foreground service + notifications
│       └── res/
│           ├── drawable/                 # Icons
│           ├── mipmap-*/                 # Launcher icons
│           └── values/                   # Colors, strings, themes
├── build.gradle.kts
├── gradle/
│   └── libs.versions.toml
├── gradlew
└── README.md
🔗 Related Repo
Backend (Python): NEXUS-AI — Proactive monitoring engine v5.3.1

📜 License
(TBD)

👤 Author
Saqib Sana Ullah

GitHub: @saqibsanaullah1
