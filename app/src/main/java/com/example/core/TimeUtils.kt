package com.example.core

import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object TimeUtils {
    val IST_TIMEZONE: TimeZone = TimeZone.getTimeZone("Asia/Kolkata")

    fun formatIstDateTime(timestamp: Timestamp?): String {
        if (timestamp == null) return "--:-- IST"
        val sdf = SimpleDateFormat("dd MMM, HH:mm 'IST'", Locale.ENGLISH).apply {
            timeZone = IST_TIMEZONE
        }
        return sdf.format(timestamp.toDate())
    }

    fun formatIstTime(timestamp: Timestamp?): String {
        if (timestamp == null) return "--:-- IST"
        val sdf = SimpleDateFormat("HH:mm 'IST'", Locale.ENGLISH).apply {
            timeZone = IST_TIMEZONE
        }
        return sdf.format(timestamp.toDate())
    }

    fun formatShortRelativeTime(timestamp: Timestamp?, nowMillis: Long = System.currentTimeMillis()): String {
        if (timestamp == null) return "now"
        val diffMs = (nowMillis - timestamp.toDate().time).coerceAtLeast(0L)
        val mins = diffMs / 60_000L
        if (mins < 1L) return "now"
        if (mins < 60L) return "${mins}m"
        val hours = mins / 60L
        if (hours < 24L) return "${hours}h"
        val days = hours / 24L
        if (days < 7L) return "${days}d"
        val sdf = SimpleDateFormat("d MMM", Locale.ENGLISH).apply {
            timeZone = IST_TIMEZONE
        }
        return sdf.format(timestamp.toDate())
    }

    fun todayIstServiceDate(): String = istServiceDate(daysOffset = 0)

    fun istServiceDate(daysOffset: Int, nowMillis: Long = System.currentTimeMillis()): String {
        val cal = java.util.Calendar.getInstance(IST_TIMEZONE).apply {
            timeInMillis = nowMillis
            add(java.util.Calendar.DAY_OF_YEAR, daysOffset)
        }
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
            timeZone = IST_TIMEZONE
        }
        return sdf.format(cal.time)
    }

    fun parseServiceDateStartMillisIst(serviceDate: String): Long? {
        if (serviceDate.isBlank()) return null
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
            timeZone = IST_TIMEZONE
            isLenient = false
        }
        return runCatching { sdf.parse(serviceDate.trim())?.time }.getOrNull()
    }

    fun formatServiceDateDisplayIst(
        serviceDate: String,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val parsedMs = parseServiceDateStartMillisIst(serviceDate) ?: return serviceDate
        val pretty = SimpleDateFormat("d MMM", Locale.ENGLISH).apply {
            timeZone = IST_TIMEZONE
        }.format(Date(parsedMs))
        return when (serviceDate.trim()) {
            istServiceDate(0, nowMillis) -> "Today ($pretty)"
            istServiceDate(-1, nowMillis) -> "Yesterday ($pretty)"
            istServiceDate(-2, nowMillis) -> "2 Days Ago ($pretty)"
            istServiceDate(1, nowMillis) -> "Tomorrow ($pretty)"
            else -> pretty
        }
    }

    fun isSameIstDay(a: Timestamp?, b: Date = Date()): Boolean {
        if (a == null) return true
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH).apply {
            timeZone = IST_TIMEZONE
        }
        return sdf.format(a.toDate()) == sdf.format(b)
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val mins = totalSeconds / 60L
        val secs = totalSeconds % 60L
        return String.format(Locale.ENGLISH, "%02d:%02d", mins, secs)
    }

    fun expiryMillisForCategory(category: String): Long = when (category) {
        "Platform Update" -> 2 * 3600_000L
        "Crowding" -> 3 * 3600_000L
        "Train Delay" -> 6 * 3600_000L
        "Bathroom & Cleanliness" -> 8 * 3600_000L
        "Food & Catering" -> 12 * 3600_000L
        "Passenger Help" -> 12 * 3600_000L
        "Safety & Lost Items" -> 24 * 3600_000L
        else -> 12 * 3600_000L
    }
}
