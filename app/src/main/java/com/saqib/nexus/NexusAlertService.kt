package com.saqib.nexus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject

class NexusAlertService : Service() {
    private lateinit var prefs: SharedPreferences
    @Volatile private var running = false
    @Volatile private var client: WsClient? = null
    private var worker: Thread? = null
    private var prevStatus: NexusStatus? = null
    private var lastNotificationUpdate = 0L
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    companion object {
        const val ACTION_START = "com.saqib.nexus.action.START_MONITORING"
        const val ACTION_STOP = "com.saqib.nexus.action.STOP_MONITORING"
        private const val MONITOR_CHANNEL = "nexus_monitoring"
        private const val ALERT_CHANNEL = "nexus_alerts"
        private const val CRITICAL_CHANNEL = "nexus_critical_v1"
        private val CRITICAL_LOCAL_KEYS = setOf("bat15", "bat10", "batoffline")
        private val CRITICAL_VIBRATION = longArrayOf(0L, 500L, 250L, 500L)
        private const val MONITOR_ID = 1001

        fun start(context: Context) {
            val intent = Intent(context, NexusAlertService::class.java)
                .setAction(ACTION_START)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, NexusAlertService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("nexus", MODE_PRIVATE)
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            prefs.edit().putBoolean("background_alerts", false).apply()
            running = false
            client?.close()
            releaseLocks()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        prefs.edit().putBoolean("background_alerts", true).apply()
        acquireLocks()
        val notification = monitoringNotification("Connecting to laptop...")
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(
                MONITOR_ID, notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(MONITOR_ID, notification)
        }
        if (worker?.isAlive == true) {
            // Settings change ho to purana socket band karke naye server se connect karo
            client?.close()
        } else {
            running = true
            worker = Thread { monitorLoop() }.apply {
                name = "nexus-alert-service"
                isDaemon = true
                start()
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        running = false
        client?.close()
        releaseLocks()
        worker?.interrupt()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireLocks() {
        // Screen off honay par bhi CPU aur Wi-Fi jagay rakho,
        // warna socket timeout ho kar jhoota offline alert banta hai.
        runCatching {
            if (wakeLock?.isHeld != true) {
                val pm = getSystemService(PowerManager::class.java)
                wakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK, "nexus:monitoring"
                )?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
        runCatching {
            if (wifiLock?.isHeld != true) {
                val wm = applicationContext.getSystemService(WifiManager::class.java)
                val mode = if (Build.VERSION.SDK_INT >= 29) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                wifiLock = wm?.createWifiLock(mode, "nexus:monitoring")?.apply {
                    setReferenceCounted(false)
                    acquire()
                }
            }
        }
    }

    private fun releaseLocks() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        runCatching { if (wifiLock?.isHeld == true) wifiLock?.release() }
        wakeLock = null
        wifiLock = null
    }

    private fun monitorLoop() {
        var backoffMs = 1000L
        var wasLive = false
        var disconnectedSince = 0L
        var offlineAlerted = false
        while (running) {
            val server = prefs.getString("server", "")?.trim().orEmpty()
            val token = prefs.getString("token", "")?.trim().orEmpty()
            if (server.isBlank() || token.isBlank()) {
                updateMonitoring("Setup needed. App mein server aur token save karo.")
                sleepQuietly(5000)
                continue
            }
            val host = server.substringAfter("://").substringBefore(":").substringBefore("/")
            try {
                val ws = WsClient(server, token)
                client = ws
                ws.connect()
                if (offlineAlerted) {
                    raiseAlert(
                        "backonline", "Back online",
                        "Connection wapas aa gaya, data sync ho gaya",
                        "Info", "Connection", 60_000L
                    )
                }
                disconnectedSince = 0L
                offlineAlerted = false
                wasLive = true
                backoffMs = 1000L
                updateMonitoring("Laptop online \u2022 $host")
                while (running) {
                    val message = ws.readMessage() ?: break
                    handleMessage(message, host)
                }
            } catch (e: Exception) {
                // neechay reconnect hoga
            } finally {
                runCatching { client?.close() }
                client = null
            }
            if (!running) break
            if (wasLive) {
                val now = System.currentTimeMillis()
                if (disconnectedSince == 0L) disconnectedSince = now
                // 30 second grace: screen sleep ya chhota network hiccup
                // jhoota offline alert na banaye.
                if (!offlineAlerted && now - disconnectedSince >= 30_000L) {
                    offlineAlerted = true
                    val last = prevStatus
                    val lastBat = last?.battery
                    if (lastBat != null && last.batteryCharging != true &&
                        last.batteryPlugged != true && lastBat <= 35
                    ) {
                        raiseAlert(
                            "batoffline", "Laptop offline",
                            "Laptop went offline at ${lastBat.toInt()}% battery (discharging), reconnect ho raha hai",
                            "Critical", "Connection", 60_000L
                        )
                    } else {
                        raiseAlert(
                            "offline", "Laptop offline",
                            "Connection toot gaya, reconnect ho raha hai",
                            "Warning", "Connection", 5 * 60_000L
                        )
                    }
                }
            }
            updateMonitoring("Reconnecting \u2022 $host")
            sleepQuietly(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(10_000L)
        }
    }

    private fun handleMessage(message: String, host: String) {
        val obj = runCatching { JSONObject(message) }.getOrNull() ?: return
        if (obj.optString("type") != "status") return
        val data = obj.optJSONObject("data") ?: return
        val status = parseStatus(data)
        val ts = obj.optLong("ts", System.currentTimeMillis())
        prefs.edit()
            .putString("cache_status", data.toString())
            .putLong("cache_ts", ts)
            .apply()
        syncServerAlerts(data)
        checkAlerts(status)
        val now = System.currentTimeMillis()
        if (now - lastNotificationUpdate >= 10_000L) {
            lastNotificationUpdate = now
            val cpu = status.cpu?.toInt()?.let { "CPU $it%" } ?: "CPU --"
            val battery = status.battery?.toInt()?.let {
                when {
                    status.batteryCharging == true -> "Battery $it% charging"
                    status.batteryPlugged == true -> "Battery $it% plugged"
                    else -> "Battery $it%"
                }
            } ?: "Battery --"
            updateMonitoring("$cpu \u2022 $battery \u2022 $host")
        }
    }

    private fun checkAlerts(status: NexusStatus) {
        val plugged = status.batteryCharging == true || status.batteryPlugged == true
        if (plugged) {
            if (prefs.contains("last_alert_bat25") ||
                prefs.contains("last_alert_bat15") ||
                prefs.contains("last_alert_bat10") ||
                prefs.contains("last_alert_batoffline")
            ) {
                prefs.edit()
                    .remove("last_alert_bat25")
                    .remove("last_alert_bat15")
                    .remove("last_alert_bat10")
                    .remove("last_alert_batoffline")
                    .apply()
            }
            prevStatus = status
            return
        }
        val bat = status.battery
        if (bat != null) {
            val clear25 = bat > 28 && prefs.contains("last_alert_bat25")
            val clear15 = bat > 18 && prefs.contains("last_alert_bat15")
            val clear10 = bat > 13 && prefs.contains("last_alert_bat10")
            val clearOffline = bat > 35 && prefs.contains("last_alert_batoffline")
            if (clear25 || clear15 || clear10 || clearOffline) {
                prefs.edit().apply {
                    if (clear25) remove("last_alert_bat25")
                    if (clear15) remove("last_alert_bat15")
                    if (clear10) remove("last_alert_bat10")
                    if (clearOffline) remove("last_alert_batoffline")
                }.apply()
            }
        }
        if (bat != null && bat <= 10) {
            raiseAlert("bat10", "Battery critical", "Battery ${bat.toInt()}% reh gayi hai", "Critical", "Battery", 60_000L)
        } else if (bat != null && bat <= 15) {
            raiseAlert("bat15", "Battery critical", "Battery ${bat.toInt()}% reh gayi hai", "Critical", "Battery", Long.MAX_VALUE)
        } else if (bat != null && bat <= 25) {
            raiseAlert("bat25", "Battery low", "Battery ${bat.toInt()}% reh gayi hai", "Warning", "Battery", Long.MAX_VALUE)
        }
        prevStatus = status
    }

    private fun syncServerAlerts(data: JSONObject) {
        val clearedAt = prefs.getLong("alerts_cleared_at", 0L)
        val arrays = listOf("pending_events", "pendingEvents", "alerts", "events")
            .mapNotNull { data.optJSONArray(it) }
        arrays.forEach { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title").ifBlank {
                    o.optString("event").ifBlank { o.optString("name").ifBlank { "Alert" } }
                }
                val detail = o.optString("detail").ifBlank {
                    o.optString("message").ifBlank { o.optString("description") }
                }
                val component = o.optString("component").ifBlank {
                    o.optString("source").ifBlank { "System" }
                }
                val levelRaw = o.optString("level").ifBlank { o.optString("severity", "Info") }
                val level = when {
                    levelRaw.equals("critical", true) || levelRaw.equals("error", true) -> "Critical"
                    levelRaw.equals("warning", true) || levelRaw.equals("warn", true) -> "Warning"
                    else -> "Info"
                }
                val rawTime = when {
                    o.has("timestamp") -> o.optLong("timestamp")
                    o.has("time") -> o.optLong("time")
                    o.has("ts") -> o.optLong("ts")
                    else -> System.currentTimeMillis()
                }
                val time = if (rawTime in 1..9_999_999_999L) rawTime * 1000 else rawTime
                if (time <= clearedAt) continue
                val id = o.optString("id").ifBlank { "$time|$title|$detail" }
                // Phone aur laptop ki ghari mein farq ho sakta hai.
                val fresh = System.currentTimeMillis() - time in -5 * 60_000L..10 * 60_000L
                saveAndNotify(
                    AlertItem(time, title, detail, level, component, id),
                    notify = fresh
                )
            }
        }
    }

    private fun raiseAlert(
        key: String, title: String, detail: String,
        level: String, component: String, cooldownMs: Long
    ) {
        val now = System.currentTimeMillis()
        val prefKey = "last_alert_$key"
        val last = prefs.getLong(prefKey, 0L)
        if (cooldownMs == Long.MAX_VALUE) {
            if (last > 0L) return
        } else if (now - last < cooldownMs) return
        prefs.edit().putLong(prefKey, now).apply()
        saveAndNotify(
            AlertItem(now, title, detail, level, component),
            criticalSound = key in CRITICAL_LOCAL_KEYS
        )
    }

    @Synchronized
    private fun saveAndNotify(
        item: AlertItem,
        notify: Boolean = true,
        criticalSound: Boolean = false
    ) {
        val alerts = loadAlerts(prefs).toMutableList()
        if (item.id.isNotBlank() && alerts.any { it.id == item.id }) return
        alerts.add(0, item)
        alerts.sortByDescending { it.time }
        while (alerts.size > 200) alerts.removeAt(alerts.lastIndex)
        val arr = JSONArray()
        alerts.forEach {
            arr.put(
                JSONObject()
                    .put("time", it.time).put("title", it.title)
                    .put("detail", it.detail).put("level", it.level)
                    .put("component", it.component).put("id", it.id)
            )
        }
        prefs.edit()
            .putString("alerts", arr.toString())
            .putInt(
                "unread",
                prefs.getInt("unread", 0) + if (notify) 1 else 0
            )
            .apply()
        if (!notify) return
        createChannels()
        val id = 2000 + ((item.title + item.component).hashCode() and 0x3fffffff) % 100000
        notificationManager().notify(id, alertNotification(item, criticalSound))
    }

    private fun alarmSoundUri(): Uri =
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < 26) return
        val manager = notificationManager()
        manager.createNotificationChannel(
            NotificationChannel(
                MONITOR_CHANNEL, "NEXUS Monitoring",
                NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Laptop connection status" }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                ALERT_CHANNEL, "NEXUS Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply { description = "Battery, CPU, network aur laptop alerts" }
        )
        val alarmAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        manager.createNotificationChannel(
            NotificationChannel(
                CRITICAL_CHANNEL, "NEXUS Critical Alerts",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Critical battery (15%, 10%) aur low-battery offline alerts"
                setSound(alarmSoundUri(), alarmAttrs)
                enableVibration(true)
                vibrationPattern = CRITICAL_VIBRATION
            }
        )
    }

    private fun openAppIntent(openAlerts: Boolean): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_alerts", openAlerts)
        }
        return PendingIntent.getActivity(
            this, if (openAlerts) 2 else 1, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun monitoringNotification(text: String): Notification {
        val stopIntent = PendingIntent.getService(
            this, 3,
            Intent(this, NexusAlertService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, MONITOR_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_nexus)
            .setContentTitle("NEXUS Monitoring")
            .setContentText(text)
            .setContentIntent(openAppIntent(false))
            .addAction(0, "Stop", stopIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun alertNotification(item: AlertItem, criticalSound: Boolean = false): Notification {
        val channel = if (criticalSound) CRITICAL_CHANNEL else ALERT_CHANNEL
        val builder = NotificationCompat.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_stat_nexus)
            .setContentTitle(item.title)
            .setContentText(item.detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(item.detail))
            .setSubText(item.component)
            .setContentIntent(openAppIntent(true))
            .setAutoCancel(true)
            .setPriority(
                if (item.level == "Critical") NotificationCompat.PRIORITY_MAX
                else NotificationCompat.PRIORITY_HIGH
            )
        if (criticalSound) {
            builder
                .setCategory(NotificationCompat.CATEGORY_ALARM)
                .setVibrate(CRITICAL_VIBRATION)
                .setSound(alarmSoundUri())
        }
        return builder.build()
    }

    private fun updateMonitoring(text: String) {
        createChannels()
        notificationManager().notify(MONITOR_ID, monitoringNotification(text))
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(NotificationManager::class.java)

    private fun sleepQuietly(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}
