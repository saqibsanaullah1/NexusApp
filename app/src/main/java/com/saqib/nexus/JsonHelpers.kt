package com.saqib.nexus

import org.json.JSONObject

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
        internet = internet,
        version = root.optString("version").takeIf { it.isNotBlank() }
    )
}
