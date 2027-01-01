package com.saqib.nexus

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
    val internet: Boolean? = null,
    val version: String? = null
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

enum class NexusIcon { CPU, RAM, BATTERY, DISK, WIFI, GLOBE, BELL, GEAR, HOME, CHAT }
