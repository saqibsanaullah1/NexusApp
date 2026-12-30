package com.saqib.nexus

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val Bg = Color(0xFF0B1220)
private val Panel = Color(0xFF101A2A)
private val CardBg = Color(0xFF151F2E)
private val Line = Color(0xFF223146)
private val TextMain = Color(0xFFF2F6FB)
private val TextDim = Color(0xFF93A6BC)
private val Blue = Color(0xFF2E8CFF)
private val Cyan = Color(0xFF22D3EE)
private val Orange = Color(0xFFF5A524)
private val Purple = Color(0xFFA78BFA)
private val Green = Color(0xFF34D399)
private val Red = Color(0xFFF87171)

data class NexusStatus(
    val cpu: Double? = null,
    val ram: Double? = null,
    val ramFree: Double? = null,
    val disk: Double? = null,
    val diskFree: Double? = null,
    val battery: Double? = null,
    val batteryCharging: Boolean? = null,
    val batteryPlugged: Boolean? = null,
    val batteryStatus: String? = null,
    val wifi: Boolean? = null,
    val internet: Boolean? = null
)

data class Msg(val text: String, val mine: Boolean)

enum class ConnState { CONNECTING, LIVE, RECONNECTING, OFFLINE }

enum class Page { HOME, CHAT, ALERTS }

data class AlertItem(
    val time: Long,
    val title: String,
    val detail: String,
    val level: String,
    val component: String = "System",
    val id: String = ""
)

data class Sample(val time: Long, val cpu: Float, val ram: Float)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Blue, background = Bg, surface = Panel,
                    onBackground = TextMain, onSurface = TextMain
                )
            ) { NexusApp(startOnAlerts = intent?.getBooleanExtra("open_alerts", false) == true) }
        }
    }
}

@Composable
fun NexusApp(startOnAlerts: Boolean = false) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("nexus", Context.MODE_PRIVATE) }
    var serverField by remember { mutableStateOf(prefs.getString("server", "http://192.168.128.165:8765") ?: "") }
    var tokenField by remember { mutableStateOf(prefs.getString("token", "") ?: "") }
    var server by remember { mutableStateOf(serverField.trim().trimEnd('/')) }
    val serverHost = server.substringAfter("://").substringBefore(":").substringBefore("/")
    var token by remember { mutableStateOf(tokenField.trim()) }
    var showSettings by remember { mutableStateOf(token.isEmpty()) }
    var backgroundAlerts by remember {
        mutableStateOf(prefs.getBoolean("background_alerts", false))
    }
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (backgroundAlerts && server.isNotBlank() && token.isNotBlank()) {
            runCatching { NexusAlertService.start(context) }
        }
    }
    var connState by remember { mutableStateOf(ConnState.CONNECTING) }
    val online: Boolean? = when (connState) {
        ConnState.LIVE -> true
        ConnState.OFFLINE -> null
        else -> false
    }
    var status by remember {
        mutableStateOf(
            prefs.getString("cache_status", null)?.let {
                runCatching { parseStatus(JSONObject(it)) }.getOrNull()
            } ?: NexusStatus()
        )
    }
    var lastUpdatedMs by remember {
        mutableStateOf(prefs.getLong("cache_ts", 0L).takeIf { it > 0L })
    }
    var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
    var wifiLevel by remember { mutableStateOf<Int?>(null) }
    var page by remember { mutableStateOf(if (startOnAlerts) Page.ALERTS else Page.HOME) }
    val alerts = remember {
        mutableStateListOf<AlertItem>().apply { addAll(loadAlerts(prefs)) }
    }
    var unread by remember { mutableStateOf(prefs.getInt("unread", 0)) }
    // Service bhi inhi keys mein likhti hai, is liye UI ko sync rakho.
    DisposableEffect(prefs) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { p, key ->
            when (key) {
                "alerts" -> {
                    alerts.clear()
                    alerts.addAll(loadAlerts(p))
                }
                "unread" -> {
                    unread = p.getInt("unread", 0)
                }
                "background_alerts" -> {
                    backgroundAlerts = p.getBoolean("background_alerts", false)
                }
                else -> {}
            }
        }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val samples = remember {
        mutableStateListOf<Sample>().apply { addAll(loadSamples(prefs)) }
    }
    var ws by remember { mutableStateOf<WsClient?>(null) }
    var pendingText by remember { mutableStateOf<String?>(null) }
    var pendingWait by remember { mutableStateOf(-1) }
    var prevStatus by remember { mutableStateOf<NexusStatus?>(null) }
    val lastAlertAt = remember { mutableStateMapOf<String, Long>() }
    var input by remember { mutableStateOf("") }
    val chatCommands = listOf(
        "status", "cpu", "ram", "battery", "disk",
        "wifi", "internet", "logs", "top", "time", "help"
    )
    var sending by remember { mutableStateOf(false) }
    val messages = remember {
        mutableStateListOf(Msg("Hello. Type a command or tap one below.", false))
    }
    val cpuHist = remember { mutableStateListOf<Float>() }
    val ramHist = remember { mutableStateListOf<Float>() }
    val batHist = remember { mutableStateListOf<Float>() }
    val diskHist = remember { mutableStateListOf<Float>() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(messages.lastIndex)
    }

    fun saveAlerts() {
        val arr = JSONArray()
        alerts.forEach {
            arr.put(
                JSONObject()
                    .put("time", it.time).put("title", it.title)
                    .put("detail", it.detail).put("level", it.level)
                    .put("component", it.component).put("id", it.id)
            )
        }
        prefs.edit().putString("alerts", arr.toString()).putInt("unread", unread).apply()
    }

    fun addAlert(
        key: String, title: String, detail: String, level: String,
        cooldownMs: Long, component: String = "System"
    ) {
        val now = System.currentTimeMillis()
        val last = lastAlertAt[key] ?: 0L
        if (now - last < cooldownMs) return
        lastAlertAt[key] = now
        alerts.add(0, AlertItem(now, title, detail, level, component))
        while (alerts.size > 200) alerts.removeAt(alerts.lastIndex)
        unread += 1
        saveAlerts()
    }

    fun checkAlerts(newStatus: NexusStatus) {
        // Background alerts on hon to sirf service alert banati hai.
        if (prefs.getBoolean("background_alerts", false)) return
        val prev = prevStatus
        val bat = newStatus.battery
        if (bat != null && newStatus.batteryCharging != true && newStatus.batteryPlugged != true && bat <= 10) {
            addAlert("bat10", "Battery critical", "Battery ${bat.toInt()}% reh gayi hai", "Critical", 30 * 60_000L, "Battery")
        } else if (bat != null && newStatus.batteryCharging != true && newStatus.batteryPlugged != true && bat <= 20) {
            addAlert("bat20", "Battery low", "Battery ${bat.toInt()}% reh gayi hai", "Warning", 30 * 60_000L, "Battery")
        }
        prevStatus = newStatus
    }

    fun syncServerAlerts(data: JSONObject) {
        // Warna Activity event pehle save kar leti hai aur notification nahi aati.
        if (prefs.getBoolean("background_alerts", false)) return
        val clearedAt = prefs.getLong("alerts_cleared_at", 0L)
        val arrays = listOf("pending_events", "pendingEvents", "alerts", "events")
            .mapNotNull { data.optJSONArray(it) }
        var changed = false
        arrays.forEach { arr ->
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val title = o.optString("title").ifBlank {
                    o.optString("event").ifBlank { o.optString("name", "Alert") }
                }
                val detail = o.optString("detail").ifBlank {
                    o.optString("message").ifBlank { o.optString("description") }
                }
                val component = o.optString("component").ifBlank {
                    o.optString("source", "System")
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
                if (alerts.none { it.id == id }) {
                    alerts.add(0, AlertItem(time, title, detail, level, component, id))
                    val fresh = System.currentTimeMillis() - time in -5 * 60_000L..10 * 60_000L
                    if (fresh && page != Page.ALERTS) unread += 1
                    changed = true
                }
            }
        }
        if (changed) {
            alerts.sortByDescending { it.time }
            while (alerts.size > 200) alerts.removeAt(alerts.lastIndex)
            saveAlerts()
        }
    }

    fun handleWsMessage(message: String) {
        val obj = runCatching { JSONObject(message) }.getOrNull() ?: return
        when (obj.optString("type")) {
            "status" -> {
                val data = obj.optJSONObject("data") ?: return
                val newStatus = parseStatus(data)
                syncServerAlerts(data)
                status = newStatus
                val ts = obj.optLong("ts", System.currentTimeMillis())
                lastUpdatedMs = ts
                prefs.edit()
                    .putString("cache_status", data.toString())
                    .putLong("cache_ts", ts)
                    .apply()
                val lastSample = samples.lastOrNull()
                if (lastSample == null || ts - lastSample.time >= 10_000L) {
                    samples.add(
                        Sample(
                            ts,
                            (newStatus.cpu ?: 0.0).toFloat(),
                            (newStatus.ram ?: 0.0).toFloat()
                        )
                    )
                    val cutoff = ts - 60 * 60_000L
                    while (samples.isNotEmpty() && samples.first().time < cutoff) {
                        samples.removeAt(0)
                    }
                    saveSamples(prefs, samples)
                }
                checkAlerts(newStatus)
            }
            "reply" -> {
                val reply = obj.optString("reply").ifBlank { "No reply" }
                val idx = messages.indexOfLast { it.text == "..." || it.text.startsWith("Reconnecting... command") }
                if (idx >= 0) messages[idx] = Msg(reply, false)
                sending = false
            }
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            wifiLevel = runCatching {
                val wm = context.applicationContext
                    .getSystemService(WifiManager::class.java)
                val rssi = wm?.connectionInfo?.rssi ?: -127
                if (rssi <= -127) null else WifiManager.calculateSignalLevel(rssi, 5)
            }.getOrNull()
            delay(1000)
        }
    }

    LaunchedEffect(server, token) {
        var backoffMs = 1000L
        var wasLive = false
        var disconnectedSince = 0L
        var offlineAlerted = false
        while (true) {
            if (server.isBlank() || token.isBlank()) {
                connState = ConnState.OFFLINE
                delay(1000)
                continue
            }
            connState = if (lastUpdatedMs == null) ConnState.CONNECTING else ConnState.RECONNECTING
            var client: WsClient? = null
            try {
                client = withContext(Dispatchers.IO) {
                    WsClient(server, token).apply { connect() }
                }
                val activeClient = client
                ws = activeClient
                connState = ConnState.LIVE
                if (offlineAlerted) {
                    addAlert("backonline", "Back online", "Connection wapas aa gaya, data sync ho gaya", "Info", 60_000L, "Connection")
                }
                disconnectedSince = 0L
                offlineAlerted = false
                wasLive = true
                backoffMs = 1000L

                pendingText?.let { queued ->
                    if (pendingWait in messages.indices) {
                        messages[pendingWait] = Msg("...", false)
                    }
                    val toSend = queued
                    pendingText = null
                    scope.launch(Dispatchers.IO) {
                        runCatching { activeClient.sendCommand(toSend) }
                    }
                }

                while (true) {
                    val message = withContext(Dispatchers.IO) { activeClient.readMessage() }
                        ?: break
                    handleWsMessage(message)
                }
            } catch (e: Exception) {
                // neechay reconnect hoga
            } finally {
                if (ws == client) ws = null
                runCatching { client?.close() }
            }
            if (server.isNotBlank() && token.isNotBlank()) {
                connState = ConnState.RECONNECTING
                if (wasLive && !backgroundAlerts) {
                    val now = System.currentTimeMillis()
                    if (disconnectedSince == 0L) disconnectedSince = now
                    val screenOn = runCatching {
                        context.getSystemService(PowerManager::class.java)?.isInteractive
                    }.getOrNull() ?: true
                    // Screen off ya 30 sec se kam disconnect par
                    // jhoota offline alert nahi. Background alerts on
                    // hon to service hi offline alert degi.
                    if (screenOn && !offlineAlerted &&
                        now - disconnectedSince >= 30_000L
                    ) {
                        offlineAlerted = true
                        addAlert("offline", "Laptop offline", "Connection toot gaya, reconnect ho raha hai", "Warning", 5 * 60_000L, "Connection")
                    }
                }
            }
            delay(backoffMs)
            backoffMs = (backoffMs * 2).coerceAtMost(10_000L)
        }
    }

    LaunchedEffect(status, online) {
        if (online == true) {
            fun push(list: MutableList<Float>, v: Double?) {
                list.add((v ?: 0.0).toFloat())
                while (list.size > 14) list.removeAt(0)
            }
            push(cpuHist, status.cpu); push(ramHist, status.ram)
            push(batHist, status.battery); push(diskHist, status.disk)
        }
    }

    fun send(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || sending) return
        if (server.isBlank() || token.isBlank()) {
            showSettings = true
            messages.add(Msg("Pehle server aur token save karo.", false))
            return
        }
        input = ""
        sending = true
        messages.add(Msg(text, true))
        messages.add(Msg("...", false))
        val waitIndex = messages.lastIndex
        val client = ws
        if (client != null && connState == ConnState.LIVE) {
            scope.launch(Dispatchers.IO) {
                val ok = runCatching { client.sendCommand(text) }.isSuccess
                if (!ok) {
                    withContext(Dispatchers.Main) {
                        pendingText = text
                        pendingWait = waitIndex
                        if (waitIndex in messages.indices) {
                            messages[waitIndex] =
                                Msg("Reconnecting... command queue mein hai.", false)
                        }
                    }
                }
            }
        } else {
            pendingText = text
            pendingWait = waitIndex
            messages[waitIndex] = Msg("Reconnecting... command queue mein hai.", false)
        }
        scope.launch {
            delay(30_000)
            if (sending && waitIndex in messages.indices &&
                (messages[waitIndex].text == "..." ||
                    messages[waitIndex].text.startsWith("Reconnecting... command"))
            ) {
                messages[waitIndex] = Msg("Reply nahi aya. Dobara try karo.", false)
                sending = false
                if (pendingWait == waitIndex) {
                    pendingText = null
                    pendingWait = -1
                }
            }
        }
    }

    Column(
        Modifier.fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0D1728), Bg)))
            .statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        if (page == Page.ALERTS) {
            Box(Modifier.weight(1f)) {
                AlertHistoryScreen(
                    alerts = alerts,
                    nowMs = nowMs,
                    onBack = { page = Page.HOME },
                    onClear = {
                        alerts.clear()
                        unread = 0
                        prefs.edit()
                            .putLong("alerts_cleared_at", System.currentTimeMillis())
                            .apply()
                        saveAlerts()
                    }
                )
            }
        } else {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (page == Page.CHAT) {
                IconButton(onClick = { page = Page.HOME }) {
                    Text("\u2190", color = TextMain, fontSize = 22.sp)
                }
            }
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Blue, Cyan))),
                contentAlignment = Alignment.Center
            ) { Text("N", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(if (page == Page.CHAT) "NEXUS Chat" else "NEXUS", color = TextMain, fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = if (page == Page.CHAT) 0.sp else 3.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(8.dp).clip(CircleShape)
                            .background(when (online) { true -> Green; false -> Red; null -> TextDim })
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when (connState) {
                            ConnState.LIVE -> "Wi-Fi \u2022 $serverHost"
                            ConnState.RECONNECTING -> "Reconnecting..."
                            ConnState.CONNECTING -> "Connecting..."
                            ConnState.OFFLINE -> "Setup needed"
                        },
                        color = TextDim, fontSize = 12.sp, maxLines = 1
                    )
                }
            }
            Box {
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(CardBg)
                        .border(1.dp, Line, CircleShape)
                        .clickable {
                            page = Page.ALERTS
                            unread = 0
                            saveAlerts()
                        },
                    contentAlignment = Alignment.Center
                ) { NexusIconView(NexusIcon.BELL, Orange, Modifier.size(20.dp)) }
                if (unread > 0) {
                    Box(
                        Modifier.align(Alignment.TopEnd)
                            .clip(CircleShape).background(Red)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            if (unread > 9) "9+" else unread.toString(),
                            color = Color.White, fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(42.dp).clip(CircleShape).background(CardBg)
                    .border(1.dp, Line, CircleShape)
                    .clickable { showSettings = !showSettings },
                contentAlignment = Alignment.Center
            ) {
                if (showSettings) {
                    Text("\u2715", color = TextMain, fontSize = 17.sp)
                } else {
                    NexusIconView(NexusIcon.GEAR, TextMain, Modifier.size(20.dp))
                }
            }
        }

        if (page == Page.CHAT) Row(
            Modifier.fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SignalBars(wifiLevel, connState)
            Spacer(Modifier.width(8.dp))
            Text(
                when (connState) {
                    ConnState.LIVE -> "Live \u2022 WebSocket"
                    ConnState.RECONNECTING -> "Reconnecting..."
                    ConnState.CONNECTING -> "Connecting..."
                    ConnState.OFFLINE -> "Offline"
                },
                color = when (connState) {
                    ConnState.LIVE -> Green
                    ConnState.RECONNECTING -> Orange
                    else -> TextDim
                },
                fontSize = 12.sp, fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.weight(1f))
            Text(
                lastUpdatedText(nowMs, lastUpdatedMs),
                color = TextDim, fontSize = 12.sp
            )
        }

        if (connState == ConnState.RECONNECTING && page == Page.CHAT) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Orange.copy(alpha = 0.16f))
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Reconnecting...  Cached data",
                    color = Orange, fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        if (showSettings) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(20.dp)).background(CardBg).border(1.dp, Line, RoundedCornerShape(20.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = serverField, onValueChange = { serverField = it },
                    label = { Text("Server", color = TextDim) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextMain, unfocusedTextColor = TextMain,
                        focusedContainerColor = CardBg, unfocusedContainerColor = CardBg,
                        focusedLabelColor = TextDim, unfocusedLabelColor = TextDim,
                        focusedBorderColor = Blue, unfocusedBorderColor = Line,
                        cursorColor = Blue
                    )
                )
                OutlinedTextField(
                    value = tokenField, onValueChange = { tokenField = it },
                    label = { Text("Token", color = TextDim) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = TextMain, unfocusedTextColor = TextMain,
                        focusedContainerColor = CardBg, unfocusedContainerColor = CardBg,
                        focusedLabelColor = TextDim, unfocusedLabelColor = TextDim,
                        focusedBorderColor = Blue, unfocusedBorderColor = Line,
                        cursorColor = Blue
                    )
                )
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Background Alerts", color = TextMain,
                            fontSize = 15.sp, fontWeight = FontWeight.Bold
                        )
                        Text(
                            "Screen off par bhi laptop monitor aur notifications",
                            color = TextDim, fontSize = 12.sp
                        )
                    }
                    Switch(
                        checked = backgroundAlerts,
                        onCheckedChange = { enabled ->
                            backgroundAlerts = enabled
                            prefs.edit()
                                .putBoolean("background_alerts", enabled)
                                .apply()
                            if (enabled) {
                                if (Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(
                                        context, Manifest.permission.POST_NOTIFICATIONS
                                    ) != PackageManager.PERMISSION_GRANTED
                                ) {
                                    notificationPermission.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                }
                                runCatching { NexusAlertService.start(context) }
                            } else {
                                runCatching { NexusAlertService.stop(context) }
                            }
                        }
                    )
                }
                Text(
                    "UI v8.5.2 \u2022 Laptop monitor v5.3.1 events",
                    color = TextDim, fontSize = 12.sp
                )
                OutlinedButton(
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                    Uri.parse("package:" + context.packageName)
                                )
                            )
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                        Uri.parse("package:" + context.packageName)
                                    )
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Battery optimization off karo", color = TextMain) }
                Button(
                    onClick = {
                        val newServer = serverField.trim().trimEnd('/')
                        val newToken = tokenField.trim()
                        val changed = newServer != server || newToken != token
                        server = newServer
                        token = newToken
                        prefs.edit().putString("server", server).putString("token", token).apply()
                        showSettings = false
                        if (changed) connState = ConnState.CONNECTING
                        if (backgroundAlerts) {
                            runCatching { NexusAlertService.start(context) }
                        }
                        messages.add(Msg("Settings saved. Connecting...", false))
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Blue)
                ) { Text("Save", color = Color.White) }
            }
        }

        if (!showSettings && page == Page.HOME) {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp)
                    .alpha(if (connState == ConnState.RECONNECTING) 0.82f else 1f),
                verticalArrangement = Arrangement.spacedBy(13.dp)
            ) {
                HeroCard(samples, nowMs, connState, wifiLevel, lastUpdatedMs)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard(NexusIcon.CPU, "CPU", status.cpu, "Processor load", Blue, cpuHist, Modifier.weight(1f))
                    MetricCard(NexusIcon.RAM, "RAM", status.ram, "${gb(status.ramFree)} free", Green, ramHist, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MetricCard(
                        NexusIcon.BATTERY, "BATTERY", status.battery,
                        when {
                            status.batteryCharging == true -> "Charging"
                            status.batteryStatus.equals("Full", true) -> "Full \u2022 Plugged"
                            status.batteryPlugged == true -> "Not charging"
                            status.batteryCharging == false &&
                                (status.battery ?: 50.0) <= 20.0 -> "Low \u2022 Discharging"
                            status.batteryCharging == false -> "Discharging"
                            (status.battery ?: 50.0) <= 20.0 -> "Low battery"
                            (status.battery ?: 50.0) >= 80.0 -> "Good level"
                            else -> "Battery level"
                        },
                        when {
                            status.batteryCharging == true -> Green
                            status.batteryPlugged == true -> Green
                            (status.battery ?: 50.0) <= 20.0 -> Red
                            status.batteryCharging == false -> Orange
                            (status.battery ?: 50.0) >= 80.0 -> Green
                            else -> Orange
                        },
                        batHist, Modifier.weight(1f)
                    )
                    MetricCard(NexusIcon.DISK, "DISK", status.disk, "${gb(status.diskFree)} free", Purple, diskHist, Modifier.weight(1f))
                }
                NetworkRow(status.wifi, status.internet, connState != ConnState.LIVE)
            }
        }

        if (showSettings) {
            Spacer(Modifier.weight(1f))
        }

        if (page == Page.CHAT && !showSettings) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(messages) { msg ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.mine) Arrangement.End else Arrangement.Start
                ) {
                    if (!msg.mine) {
                        Box(
                            Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(Blue),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("N", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    Surface(
                        color = if (msg.mine) Blue else CardBg,
                        shape = RoundedCornerShape(
                            topStart = 16.dp, topEnd = 16.dp,
                            bottomStart = if (msg.mine) 16.dp else 4.dp,
                            bottomEnd = if (msg.mine) 4.dp else 16.dp
                        ),
                        modifier = Modifier.widthIn(max = 280.dp)
                    ) {
                        Text(msg.text, Modifier.padding(horizontal = 14.dp, vertical = 10.dp), color = Color.White, fontSize = 15.sp)
                    }
                }
            }
        }

        val suggestions = if (input.isBlank()) emptyList() else chatCommands.filter {
            it.startsWith(input.trim().lowercase()) && it != input.trim().lowercase()
        }
        if (suggestions.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(suggestions) { cmd ->
                    AssistChip(
                        onClick = { input = cmd },
                        label = { Text(cmd, color = Cyan) },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = Blue.copy(alpha = 0.16f), labelColor = Cyan
                        )
                    )
                }
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(chatCommands) { cmd ->
                AssistChip(onClick = { send(cmd) }, label = { Text(cmd, color = TextMain) }, colors = AssistChipDefaults.assistChipColors(containerColor = CardBg, labelColor = TextMain))
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                placeholder = { Text("Type a command...", color = TextDim) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send(input) }),
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = TextMain, unfocusedTextColor = TextMain,
                    focusedContainerColor = CardBg, unfocusedContainerColor = CardBg,
                    focusedBorderColor = Blue, unfocusedBorderColor = Line,
                    cursorColor = Blue
                )
            )
            Button(
                onClick = { send(input) }, enabled = !sending,
                shape = CircleShape,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Blue)
            ) { Text("➤", color = Color.White, fontSize = 18.sp) }
        }
        }
        }
        BottomNav(page, unread) { selected ->
            page = selected
            if (selected == Page.ALERTS) {
                unread = 0
                saveAlerts()
            }
        }
    }
}

@Composable
fun BottomNav(page: Page, unread: Int, onSelect: (Page) -> Unit) {
    Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 10.dp)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp))
                .background(Panel).border(1.dp, Line, RoundedCornerShape(28.dp))
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(
                Triple(Page.HOME, NexusIcon.HOME, "Home"),
                Triple(Page.CHAT, NexusIcon.CHAT, "Chat"),
                Triple(Page.ALERTS, NexusIcon.BELL, "Alerts")
            ).forEach { (target, icon, label) ->
                val selected = page == target
                Column(
                    Modifier.weight(1f).height(52.dp).clip(RoundedCornerShape(22.dp))
                        .background(
                            if (selected) Brush.linearGradient(listOf(Blue, Cyan))
                            else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
                        )
                        .clickable { onSelect(target) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box {
                        NexusIconView(
                            icon,
                            if (selected) Color.White else TextDim,
                            Modifier.size(20.dp)
                        )
                        if (target == Page.ALERTS && unread > 0) {
                            Box(
                                Modifier.align(Alignment.TopEnd).size(8.dp)
                                    .clip(CircleShape).background(Red)
                            )
                        }
                    }
                    Text(
                        label,
                        color = if (selected) Color.White else TextDim,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

enum class NexusIcon { CPU, RAM, BATTERY, DISK, WIFI, GLOBE, BELL, GEAR, HOME, CHAT }

@Composable
fun NexusIconView(icon: NexusIcon, color: Color, modifier: Modifier = Modifier.size(20.dp)) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = 1.8.dp.toPx()
        val stroke = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(w * x, h * y)
        when (icon) {
            NexusIcon.CPU -> {
                drawRoundRect(
                    color, topLeft = p(0.30f, 0.30f),
                    size = Size(w * 0.40f, h * 0.40f),
                    cornerRadius = CornerRadius(w * 0.06f, h * 0.06f), style = stroke
                )
                drawRoundRect(
                    color.copy(alpha = 0.40f), topLeft = p(0.42f, 0.42f),
                    size = Size(w * 0.16f, h * 0.16f),
                    cornerRadius = CornerRadius(w * 0.03f, h * 0.03f)
                )
                listOf(0.38f, 0.50f, 0.62f).forEach { t ->
                    drawLine(color, p(t, 0.16f), p(t, 0.30f), sw, StrokeCap.Round)
                    drawLine(color, p(t, 0.70f), p(t, 0.84f), sw, StrokeCap.Round)
                    drawLine(color, p(0.16f, t), p(0.30f, t), sw, StrokeCap.Round)
                    drawLine(color, p(0.70f, t), p(0.84f, t), sw, StrokeCap.Round)
                }
            }
            NexusIcon.RAM -> {
                drawRoundRect(
                    color, topLeft = p(0.10f, 0.30f),
                    size = Size(w * 0.80f, h * 0.34f),
                    cornerRadius = CornerRadius(w * 0.05f, h * 0.05f), style = stroke
                )
                listOf(0.30f, 0.50f, 0.70f).forEach { t ->
                    drawLine(color, p(t, 0.30f), p(t, 0.64f), sw, StrokeCap.Round)
                }
                listOf(0.20f, 0.35f, 0.50f, 0.65f, 0.80f).forEach { t ->
                    drawLine(color, p(t, 0.64f), p(t, 0.78f), sw, StrokeCap.Round)
                }
            }
            NexusIcon.BATTERY -> {
                drawRoundRect(
                    color, topLeft = p(0.10f, 0.32f),
                    size = Size(w * 0.68f, h * 0.36f),
                    cornerRadius = CornerRadius(w * 0.07f, h * 0.07f), style = stroke
                )
                drawLine(color, p(0.85f, 0.42f), p(0.85f, 0.58f), sw * 1.5f, StrokeCap.Round)
                drawRoundRect(
                    color.copy(alpha = 0.75f), topLeft = p(0.16f, 0.38f),
                    size = Size(w * 0.34f, h * 0.24f),
                    cornerRadius = CornerRadius(w * 0.03f, h * 0.03f)
                )
            }
            NexusIcon.DISK -> {
                drawCircle(color, radius = w * 0.34f, center = p(0.50f, 0.50f), style = stroke)
                drawCircle(color, radius = w * 0.09f, center = p(0.50f, 0.50f), style = stroke)
                drawArc(
                    color, startAngle = -60f, sweepAngle = 70f, useCenter = false,
                    topLeft = p(0.16f, 0.16f), size = Size(w * 0.68f, h * 0.68f),
                    style = Stroke(sw * 1.3f, cap = StrokeCap.Round)
                )
            }
            NexusIcon.WIFI -> {
                listOf(0.20f, 0.33f, 0.46f).forEach { r ->
                    drawArc(
                        color, startAngle = 215f, sweepAngle = 110f, useCenter = false,
                        topLeft = Offset(w * 0.50f - w * r, h * 0.82f - h * r),
                        size = Size(w * r * 2f, h * r * 2f), style = stroke
                    )
                }
                drawCircle(color, radius = w * 0.055f, center = p(0.50f, 0.82f))
            }
            NexusIcon.GLOBE -> {
                drawCircle(color, radius = w * 0.36f, center = p(0.50f, 0.50f), style = stroke)
                drawOval(
                    color, topLeft = p(0.32f, 0.14f),
                    size = Size(w * 0.36f, h * 0.72f), style = stroke
                )
                drawLine(color, p(0.14f, 0.50f), p(0.86f, 0.50f), sw, StrokeCap.Round)
            }
            NexusIcon.BELL -> {
                val dome = Path().apply {
                    moveTo(w * 0.30f, h * 0.70f)
                    lineTo(w * 0.30f, h * 0.48f)
                    cubicTo(w * 0.30f, h * 0.30f, w * 0.40f, h * 0.20f, w * 0.50f, h * 0.20f)
                    cubicTo(w * 0.60f, h * 0.20f, w * 0.70f, h * 0.30f, w * 0.70f, h * 0.48f)
                    lineTo(w * 0.70f, h * 0.70f)
                }
                drawPath(dome, color, style = stroke)
                drawLine(color, p(0.50f, 0.12f), p(0.50f, 0.20f), sw, StrokeCap.Round)
                drawLine(color, p(0.24f, 0.70f), p(0.76f, 0.70f), sw, StrokeCap.Round)
                drawCircle(color, radius = w * 0.055f, center = p(0.50f, 0.82f))
            }
            NexusIcon.GEAR -> {
                drawCircle(color, radius = w * 0.27f, center = p(0.50f, 0.50f), style = stroke)
                drawCircle(color, radius = w * 0.07f, center = p(0.50f, 0.50f))
                for (i in 0..7) {
                    val angle = i * Math.PI / 4.0
                    val cx = cos(angle).toFloat()
                    val cy = sin(angle).toFloat()
                    drawLine(
                        color,
                        Offset(w * (0.50f + 0.34f * cx), h * (0.50f + 0.34f * cy)),
                        Offset(w * (0.50f + 0.44f * cx), h * (0.50f + 0.44f * cy)),
                        sw * 1.2f, StrokeCap.Round
                    )
                }
            }
            NexusIcon.HOME -> {
                val roof = Path().apply {
                    moveTo(w * 0.18f, h * 0.48f)
                    lineTo(w * 0.50f, h * 0.20f)
                    lineTo(w * 0.82f, h * 0.48f)
                }
                drawPath(roof, color, style = stroke)
                val walls = Path().apply {
                    moveTo(w * 0.28f, h * 0.42f)
                    lineTo(w * 0.28f, h * 0.82f)
                    lineTo(w * 0.72f, h * 0.82f)
                    lineTo(w * 0.72f, h * 0.42f)
                }
                drawPath(walls, color, style = stroke)
                val door = Path().apply {
                    moveTo(w * 0.44f, h * 0.82f)
                    lineTo(w * 0.44f, h * 0.62f)
                    lineTo(w * 0.56f, h * 0.62f)
                    lineTo(w * 0.56f, h * 0.82f)
                }
                drawPath(door, color, style = stroke)
            }
            NexusIcon.CHAT -> {
                drawRoundRect(
                    color, topLeft = p(0.16f, 0.20f),
                    size = Size(w * 0.68f, h * 0.48f),
                    cornerRadius = CornerRadius(w * 0.14f, h * 0.14f), style = stroke
                )
                val tail = Path().apply {
                    moveTo(w * 0.34f, h * 0.68f)
                    lineTo(w * 0.34f, h * 0.84f)
                    lineTo(w * 0.52f, h * 0.68f)
                }
                drawPath(tail, color, style = stroke)
                listOf(0.36f, 0.50f, 0.64f).forEach { t ->
                    drawCircle(color, radius = w * 0.045f, center = p(t, 0.44f))
                }
            }
        }
    }
}

@Composable
fun IconChip(icon: NexusIcon, color: Color) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp))
            .background(color.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) { NexusIconView(icon, color, Modifier.size(21.dp)) }
}

@Composable
fun HeroCard(
    samples: List<Sample>,
    nowMs: Long,
    connState: ConnState,
    wifiLevel: Int?,
    lastUpdatedMs: Long?
) {
    val liveColor = when (connState) {
        ConnState.LIVE -> Green
        ConnState.RECONNECTING -> Orange
        else -> TextDim
    }
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(listOf(Color(0xFF172A44), Color(0xFF111D2F)))
            )
            .border(1.dp, Line, RoundedCornerShape(24.dp))
            .padding(17.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Laptop Live", color = TextMain, fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        when (connState) {
                            ConnState.LIVE -> "Performance history"
                            ConnState.RECONNECTING -> "Cached data"
                            ConnState.CONNECTING -> "Connecting..."
                            ConnState.OFFLINE -> "Setup needed"
                        },
                        color = liveColor, fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = liveColor.copy(alpha = 0.15f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Row(
                            Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(7.dp).clip(CircleShape)
                                    .background(liveColor)
                            )
                            Spacer(Modifier.width(6.dp))
                            SignalBars(wifiLevel, connState)
                            Spacer(Modifier.width(6.dp))
                            Text(
                                when (connState) {
                                    ConnState.LIVE -> "Live"
                                    ConnState.RECONNECTING -> "Cached"
                                    ConnState.CONNECTING -> "Connecting"
                                    ConnState.OFFLINE -> "Offline"
                                },
                                color = liveColor, fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Text(
                        lastUpdatedText(nowMs, lastUpdatedMs),
                        color = TextDim, fontSize = 11.sp
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier.width(36.dp).height(70.dp),
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("100%", color = TextDim, fontSize = 10.sp)
                    Text("50%", color = TextDim, fontSize = 10.sp)
                    Text("0%", color = TextDim, fontSize = 10.sp)
                }
                Spacer(Modifier.width(8.dp))
                if (samples.size < 2) {
                    Box(
                        Modifier.weight(1f).height(70.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Collecting data...", color = TextDim, fontSize = 13.sp)
                    }
                } else {
                    HeroGraph(samples, nowMs, Modifier.weight(1f))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Blue))
                Spacer(Modifier.width(5.dp))
                Text("CPU", color = TextDim, fontSize = 11.sp)
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(8.dp).clip(CircleShape).background(Green))
                Spacer(Modifier.width(5.dp))
                Text("RAM", color = TextDim, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                val maxCpu = samples.maxOfOrNull { it.cpu }
                Text(
                    when {
                        maxCpu == null -> "Last 1 hour"
                        maxCpu >= 70f -> "Spike ${maxCpu.toInt()}% \u2022 Last 1 hour"
                        else -> "Max CPU ${maxCpu.toInt()}% \u2022 Last 1 hour"
                    },
                    color = if (maxCpu != null && maxCpu >= 70f) Orange else TextDim,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun HeroGraph(samples: List<Sample>, nowMs: Long, modifier: Modifier = Modifier) {
    Canvas(modifier.height(70.dp)) {
        val span = (nowMs - samples.first().time).coerceAtLeast(1L)
        val window = (span * 1.05f).toLong().coerceIn(10 * 60_000L, 60 * 60_000L)
        val start = nowMs - window
        fun xOf(time: Long): Float =
            ((time - start).toFloat() / window.toFloat() * size.width)
                .coerceIn(0f, size.width)
        fun yOf(value: Float): Float =
            size.height - (value.coerceIn(0f, 100f) / 100f * size.height)
        fun linePath(selector: (Sample) -> Float): Path {
            val path = Path()
            samples.forEachIndexed { i, sample ->
                if (i == 0) path.moveTo(xOf(sample.time), yOf(selector(sample)))
                else path.lineTo(xOf(sample.time), yOf(selector(sample)))
            }
            return path
        }
        fun areaPath(selector: (Sample) -> Float): Path {
            val path = linePath(selector)
            path.lineTo(xOf(samples.last().time), size.height)
            path.lineTo(xOf(samples.first().time), size.height)
            path.close()
            return path
        }
        listOf(0f, 50f, 100f).forEach { v ->
            drawLine(
                color = Line.copy(alpha = 0.55f),
                start = Offset(0f, yOf(v)),
                end = Offset(size.width, yOf(v)), strokeWidth = 1f
            )
        }
        drawPath(areaPath { it.ram }, color = Green.copy(alpha = 0.16f))
        drawPath(areaPath { it.cpu }, color = Blue.copy(alpha = 0.20f))
        drawPath(
            linePath { it.ram }, color = Green,
            style = Stroke(
                width = 2.5.dp.toPx(), cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        drawPath(
            linePath { it.cpu }, color = Blue,
            style = Stroke(
                width = 2.5.dp.toPx(), cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
        samples.maxByOrNull { it.cpu }?.let { spike ->
            if (spike.cpu >= 70f) {
                drawCircle(
                    color = Orange, radius = 4.dp.toPx(),
                    center = Offset(xOf(spike.time), yOf(spike.cpu))
                )
            }
        }
    }
}

@Composable
fun MetricCard(
    icon: NexusIcon,
    label: String,
    percent: Double?,
    subtext: String,
    color: Color,
    history: List<Float>,
    modifier: Modifier = Modifier
) {
    Card(
        modifier.height(132.dp).border(1.dp, Line, RoundedCornerShape(24.dp)),
        colors = CardDefaults.cardColors(containerColor = CardBg, contentColor = TextMain),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(
            Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconChip(icon, color)
                Spacer(Modifier.width(8.dp))
                Text(
                    label, color = TextDim, fontSize = 13.sp,
                    fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
                )
            }
            Column {
                Text(
                    pct(percent), color = TextMain, fontSize = 32.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(subtext, color = TextDim, fontSize = 13.sp)
            }
            Sparkline(history, percent, color)
        }
    }
}

@Composable
fun Sparkline(history: List<Float>, percent: Double?, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(24.dp)) {
        val fallback = (percent ?: 0.0).toFloat()
        val data = if (history.size >= 2) history.takeLast(24)
            else listOf(fallback, fallback)
        val min = data.min()
        val max = data.max()
        val range = (max - min).coerceAtLeast(2f)
        val mid = (min + max) / 2f
        fun xOf(i: Int): Float =
            if (data.size == 1) 0f else i.toFloat() / (data.size - 1) * size.width
        fun yOf(v: Float): Float =
            size.height * (0.50f - ((v - mid) / range).coerceIn(-0.5f, 0.5f) * 0.72f)
        val line = Path()
        data.forEachIndexed { i, v ->
            if (i == 0) line.moveTo(xOf(i), yOf(v)) else line.lineTo(xOf(i), yOf(v))
        }
        val area = Path()
        area.addPath(line)
        area.lineTo(size.width, size.height)
        area.lineTo(0f, size.height)
        area.close()
        drawPath(area, color = color.copy(alpha = 0.18f))
        drawPath(
            line, color = color,
            style = Stroke(
                width = 2.dp.toPx(), cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
fun NetworkRow(wifi: Boolean?, internet: Boolean?, cached: Boolean = false) {
    Card(
        Modifier.fillMaxWidth().height(76.dp)
            .border(1.dp, Line, RoundedCornerShape(24.dp)),
        colors = CardDefaults.cardColors(containerColor = CardBg, contentColor = TextMain),
        shape = RoundedCornerShape(24.dp)
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NetHalf(NexusIcon.WIFI, "WI-FI", wifi, cached, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(42.dp).background(Line))
            Spacer(Modifier.width(12.dp))
            NetHalf(NexusIcon.GLOBE, "INTERNET", internet, cached, Modifier.weight(1f))
        }
    }
}

@Composable
fun NetHalf(icon: NexusIcon, label: String, on: Boolean?, cached: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconChip(icon, if (cached) Orange else if (on == true) Green else Red)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                label, color = TextDim, fontSize = 12.sp,
                fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp
            )
            Text(
                when {
                    cached && on == true -> "Was on"
                    cached && on == false -> "Was off"
                    on == true -> "Connected"
                    on == false -> "Offline"
                    else -> "--"
                },
                color = if (cached) TextDim else TextMain, fontSize = 14.sp,
                fontWeight = FontWeight.Bold, maxLines = 1
            )
        }
    }
}

fun pct(v: Double?): String = if (v == null) "--" else "${v.toInt()}%"
fun gb(v: Double?): String = if (v == null) "--" else String.format("%.1f GB", v)
fun yesNo(v: Boolean?): String = when (v) { true -> "On"; false -> "Off"; null -> "--" }

fun JSONObject.doubleOrNull(key: String): Double? =
    if (!has(key) || isNull(key)) null else optDouble(key).takeIf { !it.isNaN() }

fun JSONObject.boolOrNull(key: String): Boolean? =
    if (!has(key) || isNull(key)) null else optBoolean(key)

fun chargingFrom(vararg objects: JSONObject?): Boolean? {
    val boolKeys = listOf("is_charging", "battery_charging", "charging")
    val textKeys = listOf("charging_status", "battery_status", "power_status")
    for (obj in objects) {
        if (obj == null) continue
        for (key in boolKeys) obj.boolOrNull(key)?.let { return it }
        for (key in textKeys) {
            val value = obj.optString(key)
            if (value.isNotBlank()) {
                return value.equals("charging", true)
            }
        }
    }
    return null
}

fun pluggedFrom(vararg objects: JSONObject?): Boolean? {
    val keys = listOf(
        "ac_connected", "plugged", "power_plugged", "on_ac", "is_plugged"
    )
    for (obj in objects) {
        if (obj == null) continue
        for (key in keys) obj.boolOrNull(key)?.let { return it }
    }
    return null
}

fun parseStatus(root: JSONObject): NexusStatus {
    val sys = root.optJSONObject("system") ?: JSONObject()
    val net = root.optJSONObject("network") ?: JSONObject()
    val internetObj = root.optJSONObject("internet")
    val internet = when {
        internetObj != null -> internetObj.boolOrNull("internet_available")
            ?: internetObj.boolOrNull("https_working")
        root.has("internet") && !root.isNull("internet") -> root.optBoolean("internet")
        else -> null
    }
    return NexusStatus(
        cpu = sys.doubleOrNull("cpu_percent"),
        ram = sys.doubleOrNull("ram_percent"),
        ramFree = sys.doubleOrNull("ram_available_gb"),
        disk = sys.doubleOrNull("disk_percent"),
        diskFree = sys.doubleOrNull("disk_free_gb"),
        battery = sys.doubleOrNull("battery_percent")
            ?: sys.optJSONObject("battery")?.doubleOrNull("percent"),
        batteryCharging = chargingFrom(
            sys, sys.optJSONObject("battery"), root, root.optJSONObject("battery")
        ),
        batteryPlugged = pluggedFrom(
            sys, sys.optJSONObject("battery"), root, root.optJSONObject("battery")
        ) ?: sys.optString("charging_status").ifBlank {
            sys.optString("battery_status")
        }.let { statusText ->
            if (statusText.equals("Charging", true) ||
                statusText.equals("Not charging", true) ||
                statusText.equals("Full", true)
            ) true else null
        },
        batteryStatus = sys.optString("charging_status").ifBlank {
            sys.optString("battery_status")
        }.takeIf { it.isNotBlank() },
        wifi = net.boolOrNull("wifi_connected") ?: net.boolOrNull("wifi_enabled"),
        internet = internet
    )
}

fun lastUpdatedText(nowMs: Long, lastMs: Long?): String {
    if (lastMs == null) return "Last updated --"
    val sec = ((nowMs - lastMs) / 1000).coerceAtLeast(0)
    return when {
        sec < 60 -> "Last updated $sec sec ago"
        sec < 3600 -> "Last updated ${sec / 60} min ago"
        else -> "Last updated ${sec / 3600} hour ago"
    }
}

fun clockText(time: Long): String =
    SimpleDateFormat("h:mm a", Locale.US).format(Date(time))

fun dateTimeText(time: Long): String =
    SimpleDateFormat("d MMM, h:mm a", Locale.US).format(Date(time))

fun relativeText(nowMs: Long, time: Long): String {
    val sec = ((nowMs - time) / 1000).coerceAtLeast(0)
    return when {
        sec < 60 -> "just now"
        sec < 3600 -> "${sec / 60} min ago"
        sec < 86400 -> "${sec / 3600} hour ago"
        else -> "${sec / 86400} day ago"
    }
}

fun loadAlerts(prefs: SharedPreferences): List<AlertItem> {
    val raw = prefs.getString("alerts", null) ?: return emptyList()
    return runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            AlertItem(
                o.optLong("time"), o.optString("title"),
                o.optString("detail"), o.optString("level", "Info"),
                o.optString("component", "System"), o.optString("id")
            )
        }
    }.getOrDefault(emptyList())
}

fun loadSamples(prefs: SharedPreferences): List<Sample> {
    val raw = prefs.getString("samples", null) ?: return emptyList()
    val cutoff = System.currentTimeMillis() - 60 * 60_000L
    return runCatching {
        val arr = JSONArray(raw)
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            Sample(o.optLong("t"), o.optDouble("c").toFloat(), o.optDouble("r").toFloat())
        }.filter { it.time >= cutoff }
    }.getOrDefault(emptyList())
}

fun saveSamples(prefs: SharedPreferences, samples: List<Sample>) {
    val arr = JSONArray()
    samples.forEach {
        arr.put(
            JSONObject().put("t", it.time)
                .put("c", it.cpu.toDouble()).put("r", it.ram.toDouble())
        )
    }
    prefs.edit().putString("samples", arr.toString()).apply()
}

@Composable
fun SignalBars(level: Int?, state: ConnState) {
    val active = when {
        level != null -> level.coerceIn(0, 4)
        state == ConnState.LIVE -> 4
        else -> 0
    }
    val activeColor = if (state == ConnState.RECONNECTING) Orange else Green
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.Bottom
    ) {
        listOf(6, 9, 12, 15).forEachIndexed { i, h ->
            Box(
                Modifier.width(4.dp).height(h.dp)
                    .clip(RoundedCornerShape(topStart = 2.dp, topEnd = 2.dp))
                    .background(if (i < active) activeColor else Line)
            )
        }
    }
}

@Composable
fun AlertHistoryScreen(
    alerts: List<AlertItem>,
    nowMs: Long,
    onBack: () -> Unit,
    onClear: () -> Unit
) {
    var filter by remember { mutableStateOf("All") }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }
    val recent = alerts.filter { it.time >= nowMs - 24 * 60 * 60_000L }
    val filtered = if (filter == "All") recent else recent.filter { it.level == filter }
    fun groupKey(a: AlertItem) = "${a.title}|${a.level}"
    val groupCount = recent.groupBy { groupKey(it) }.size
    val groups: List<Pair<String, List<AlertItem>>> = filtered
        .groupBy { groupKey(it) }
        .map { (key, items) -> key to items.sortedByDescending { it.time } }
        .sortedByDescending { it.second.first().time }
    Column(
        Modifier.fillMaxSize().background(Bg)
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Text("\u2190", color = TextMain, fontSize = 22.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    "Alert History", color = TextMain, fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "$groupCount groups \u2022 ${recent.size} alerts \u2022 Last 24 hours",
                    color = TextDim, fontSize = 12.sp
                )
            }
            TextButton(onClick = onClear) {
                Text("Clear", color = Red)
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(listOf("All", "Critical", "Warning", "Info")) { name ->
                AssistChip(
                    onClick = { filter = name },
                    label = {
                        Text(
                            name,
                            color = if (filter == name) Color.White else TextMain
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (filter == name) Blue else CardBg,
                        labelColor = TextMain
                    )
                )
            }
        }
        if (groups.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Last 24 hours mein koi alert nahi", color = TextDim, fontSize = 15.sp)
            }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(groups, key = { it.first }) { (key, group) ->
                    val alert = group.first()
                    val count = group.size
                    val isExpanded = key in expanded
                    val color = when (alert.level) {
                        "Critical" -> Red
                        "Warning" -> Orange
                        else -> Blue
                    }
                    Card(
                        Modifier.fillMaxWidth()
                            .border(1.dp, Line, RoundedCornerShape(20.dp))
                            .clickable(enabled = count > 1) {
                                expanded = if (isExpanded) expanded - key else expanded + key
                            },
                        colors = CardDefaults.cardColors(
                            containerColor = CardBg, contentColor = TextMain
                        ),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(40.dp).clip(CircleShape)
                                        .background(color.copy(alpha = 0.18f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        if (alert.level == "Info") "i" else "!",
                                        color = color, fontSize = 18.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            alert.title, color = TextMain, fontSize = 15.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (count > 1) {
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                Modifier.clip(RoundedCornerShape(50))
                                                    .background(color.copy(alpha = 0.18f))
                                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text(
                                                    "\u00d7$count", color = color,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1, softWrap = false
                                                )
                                            }
                                        }
                                    }
                                    Text(alert.detail, color = TextDim, fontSize = 13.sp)
                                    Text(
                                        "${alert.component} \u2022 ${alert.level}",
                                        color = color, fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        dateTimeText(alert.time),
                                        color = TextDim, fontSize = 11.sp,
                                        maxLines = 1, softWrap = false
                                    )
                                    Text(
                                        relativeText(nowMs, alert.time),
                                        color = TextDim, fontSize = 11.sp,
                                        maxLines = 1, softWrap = false
                                    )
                                    if (count > 1) {
                                        Text(
                                            if (isExpanded) "\u25b4" else "\u25be",
                                            color = TextDim, fontSize = 14.sp
                                        )
                                    }
                                }
                            }
                            if (isExpanded && count > 1) {
                                Spacer(Modifier.height(10.dp))
                                Box(
                                    Modifier.fillMaxWidth().height(1.dp)
                                        .background(Line)
                                )
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Pichle events", color = TextDim, fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                group.drop(1).take(20).forEach { old ->
                                    Row(
                                        Modifier.fillMaxWidth()
                                            .padding(vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(
                                            Modifier.size(6.dp).clip(CircleShape)
                                                .background(color)
                                        )
                                        Spacer(Modifier.width(10.dp))
                                        Text(
                                            old.detail, color = TextDim,
                                            fontSize = 12.sp,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                dateTimeText(old.time),
                                                color = TextDim, fontSize = 11.sp
                                            )
                                            Text(
                                                relativeText(nowMs, old.time),
                                                color = TextDim, fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                                if (count > 21) {
                                    Text(
                                        "+${count - 21} aur purane events",
                                        color = TextDim, fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

class WsClient(private val server: String, private val token: String) {
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: OutputStream? = null
    private val sendLock = Any()

    fun connect() {
        val uri = URI(server)
        val host = uri.host ?: throw IllegalArgumentException("Server IP galat hai")
        val httpPort = if (uri.port == -1) 8765 else uri.port
        val wsPort = httpPort + 1
        val sock = Socket()
        sock.connect(InetSocketAddress(host, wsPort), 5000)
        sock.soTimeout = 10_000
        socket = sock
        input = BufferedInputStream(sock.getInputStream())
        output = sock.getOutputStream()

        val keyBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val key = Base64.encodeToString(keyBytes, Base64.NO_WRAP)
        val request = "GET /ws HTTP/1.1\r\n" +
            "Host: $host:$wsPort\r\n" +
            "Upgrade: websocket\r\n" +
            "Connection: Upgrade\r\n" +
            "Sec-WebSocket-Key: $key\r\n" +
            "Sec-WebSocket-Version: 13\r\n" +
            "Authorization: Bearer $token\r\n" +
            "\r\n"
        output?.write(request.toByteArray())
        output?.flush()

        val header = StringBuilder()
        while (!header.endsWith("\r\n\r\n")) {
            val b = input?.read() ?: -1
            if (b == -1) throw IllegalStateException("WebSocket band ho gaya")
            header.append(b.toChar())
            if (header.length > 8192) throw IllegalStateException("WebSocket header galat hai")
        }
        if (!header.contains("101")) {
            // Check for specific error codes
            when {
                header.contains("401") -> throw IllegalStateException("Token ghalat hai — Settings mein token check karein")
                header.contains("400") -> throw IllegalStateException("WS handshake fail — server version check karein")
                header.contains("426") -> throw IllegalStateException("WS upgrade fail — app version check karein")
                else -> throw IllegalStateException("WebSocket connect nahi hua")
            }
        }
    }

    fun sendCommand(text: String) {
        val payload = JSONObject()
            .put("type", "command").put("text", text)
            .toString().toByteArray()
        sendFrame(1, payload)
    }

    fun readMessage(): String? {
        val fragments = ByteArrayOutputStream()
        while (true) {
            val first = input?.read() ?: -1
            if (first == -1) return null
            val second = input?.read() ?: -1
            if (second == -1) return null
            val fin = first and 0x80 != 0
            val opcode = first and 0x0F
            val masked = second and 0x80 != 0
            var length = (second and 0x7F).toLong()
            if (length == 126L) {
                val ext = readExact(2)
                length = ((ext[0].toInt() and 0xFF) shl 8 or
                    (ext[1].toInt() and 0xFF)).toLong()
            } else if (length == 127L) {
                val ext = readExact(8)
                length = 0
                for (b in ext) length = (length shl 8) or (b.toInt() and 0xFF).toLong()
            }
            if (length < 0 || length > 1_000_000) throw IllegalStateException("WebSocket frame bohat bara")
            val mask = if (masked) readExact(4) else ByteArray(0)
            val payload = readExact(length.toInt())
            if (masked) {
                for (i in payload.indices) {
                    payload[i] = (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
                }
            }
            when (opcode) {
                8 -> return null
                9 -> sendFrame(10, payload)
                10 -> continue
                1, 2, 0 -> {
                    fragments.write(payload)
                    if (fin) return fragments.toString("UTF-8")
                }
            }
        }
    }

    private fun readExact(count: Int): ByteArray {
        val buffer = ByteArray(count)
        var offset = 0
        while (offset < count) {
            val read = input?.read(buffer, offset, count - offset) ?: -1
            if (read == -1) throw IllegalStateException("WebSocket band ho gaya")
            offset += read
        }
        return buffer
    }

    private fun sendFrame(opcode: Int, payload: ByteArray) {
        synchronized(sendLock) {
            val out = output ?: throw IllegalStateException("WebSocket connected nahi")
            val mask = ByteArray(4).also { SecureRandom().nextBytes(it) }
            val header = ByteArrayOutputStream()
            header.write(0x80 or opcode)
            when {
                payload.size < 126 -> header.write(0x80 or payload.size)
                payload.size < 65536 -> {
                    header.write(0x80 or 126)
                    header.write(payload.size shr 8)
                    header.write(payload.size)
                }
                else -> {
                    header.write(0x80 or 127)
                    for (shift in 56 downTo 0 step 8) {
                        header.write((payload.size.toLong() shr shift).toInt())
                    }
                }
            }
            header.write(mask)
            val masked = ByteArray(payload.size) { i ->
                (payload[i].toInt() xor mask[i % 4].toInt()).toByte()
            }
            out.write(header.toByteArray())
            out.write(masked)
            out.flush()
        }
    }

    fun close() {
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }
}
