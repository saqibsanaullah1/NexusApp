package com.saqib.nexus

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun pct(v: Double?): String = if (v == null) "--" else "${v.toInt()}%"
fun gb(v: Double?): String = if (v == null) "--" else String.format("%.1f GB", v)
fun yesNo(v: Boolean?): String = when (v) { true -> "On"; false -> "Off"; null -> "--" }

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
