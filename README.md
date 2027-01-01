# NexusApp — Native Android UI for NEXUS-AI

**Version:** 8.5.5 (Kotlin + Jetpack Compose)
**Backend:** [NEXUS-AI](https://github.com/saqibsanaullah1/NEXUS-AI) v5.3.6

---

## Overview

NexusApp is a native Android dashboard that connects to NEXUS-AI backend over local Wi-Fi.

---

## Features

### Home
- Live gauges: CPU %, RAM %, Battery %, Disk %
- 1-hour performance graph
- Wi-Fi + Internet connection status

### Alerts
- Last 24-hour history with grouping
- Filter chips: All / Critical / Warning / Info
- Clear button (local UI only)
- **Battery alerts** (phone-side, when laptop battery is discharging):
  - **25%** → Warning (once per discharge)
  - **15%** → Critical (once per discharge, loud notification)
  - **10%** → Critical (repeats every 60 seconds until charger plugged in)
  - **Offline at ≤ 35%** → Critical ("Laptop went offline at X% battery (discharging)")
  - Cooldowns reset when charger is plugged in

### Chat
- Remote commands: status, cpu, ram, disk, battery, wifi, internet, top, logs, help
- Quick command chips

### Security
- Bearer token auth (header)
- allowBackup="false"

---

## Backend Connection

| Channel | URL |
|---------|-----|
| HTTP API | http://laptop-ip:8765/api/status |
| WebSocket | ws://laptop-ip:8766/ws |
| Auth | Authorization: Bearer TOKEN |

---

## Setup

### Build

    cd NexusApp
    ./gradlew assembleDebug
    adb install -r app/build/outputs/apk/debug/app-debug.apk

### First Launch

1. Start backend (nexus-monitor, nexus-dashboard, nexus-ws)
2. Same Wi-Fi network
3. Open NexusApp -> Settings
4. Set server URL: http://laptop-ip:8765
5. Set token from ~/.config/nexus.env

---

## Architecture

- MainActivity.kt: Activity, screen routing, alert state
- NexusAlertService.kt: Foreground service, WebSocket, notifications, battery alerts
- WsClient.kt: WebSocket client + reconnect
- AlertScreen.kt: Alerts screen
- HomeCards.kt: Home screen cards
- BottomNav.kt: Bottom navigation
- Icons.kt: Icon set
- Theme.kt: Compose theme + colors
- Models.kt: Data models
- JsonHelpers.kt: JSON parsing helpers
- PrefsHelpers.kt: SharedPreferences helpers
- TimeHelpers.kt: Time formatting helpers

---

## Audit Fixes (v8.5.2)

| # | Fix |
|---|-----|
| P0 #1 | Activity vs Service alert overwrite |
| P0 #2 | Background notification missing |
| P0 #4 | allowBackup="false" |
| P1 | Clock skew tolerance (±5 min) |
| P1 | Notification tap -> Alerts screen |
| P1 | Frame size limit (1 MB) |

## Battery Alerts & Critical Channel (v8.5.3 / v8.5.4)

| # | Feature |
|---|---------|
| Battery 25% | Warning (once per discharge, hysteresis >28 resets) |
| Battery 15% | Critical (once per discharge, CRITICAL_CHANNEL alarm sound) |
| Battery 10% | Critical (60s repeat, CRITICAL_CHANNEL alarm sound) |
| Offline at ≤35% | Critical (batoffline, 60s cooldown, hysteresis >35) |
| Charger plug-in | Resets all battery cooldown keys |
| Background off | Warning line: "Off hai: phone par koi alert nahi ayega, battery wala bhi nahi." |
| CRITICAL_CHANNEL | `nexus_critical_v1` — IMPORTANCE_HIGH, alarm sound, vibration |

---

## Version History

| Version | Date | Changes |
|---------|------|---------|
| v8.5.5 | 2027-01-01 | Backend version displayed dynamically from /api/status (no hardcoded v5.3.1) |
| v8.5.4 | 2027-01-01 | Battery alerts (25/15/10), CRITICAL_CHANNEL, hysteresis, background-off warning, MIT license |
| v8.5.3 | 2026-12-31 | Battery alerts, refactor phases (11), version bump |
| v8.5.2 | 2026-12-30 | Audit fixes, clock skew, notification tap |
| v8.5.1 | 2026-12-28 | Group badge squeeze fix |
| v8.5.0 | 2026-12-27 | Alert History grouping |

---

## Related Repo

- **Backend (Python)**: https://github.com/saqibsanaullah1/NEXUS-AI

---

## License
(TBD)

## Author
**Saqib Sana Ullah**
- GitHub: @saqibsanaullah1
