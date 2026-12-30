package com.saqib.nexus

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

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
