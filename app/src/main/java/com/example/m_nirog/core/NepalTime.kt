package com.example.m_nirog.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class AlertGroup(val title: String) {
    TODAY("Today"),
    THIS_WEEK("This week"),
    EARLIER("Earlier"),
}

object NepalTime {
    private val nepalZone: TimeZone = TimeZone.getTimeZone("Asia/Kathmandu")

    fun formatDateTime(utcMillis: Long): String {
        val fmt = SimpleDateFormat("EEE dd MMM, hh:mm a", Locale.US)
        fmt.timeZone = nepalZone
        return "${fmt.format(Date(utcMillis))} NPT"
    }

    fun formatTimeShort(utcMillis: Long): String {
        if (utcMillis <= 0L) return ""
        val fmt = SimpleDateFormat("hh:mm a", Locale.US)
        fmt.timeZone = nepalZone
        return fmt.format(Date(utcMillis))
    }

    fun greetingForHour(nowMs: Long = System.currentTimeMillis()): String {
        val cal = Calendar.getInstance(nepalZone).apply { timeInMillis = nowMs }
        return when (cal.get(Calendar.HOUR_OF_DAY)) {
            in 4..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    fun classifyAlertGroup(createdAtMs: Long, nowMs: Long = System.currentTimeMillis()): AlertGroup {
        if (createdAtMs <= 0L) return AlertGroup.EARLIER
        val cal = Calendar.getInstance(nepalZone).apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startOfToday = cal.timeInMillis
        cal.add(Calendar.DAY_OF_YEAR, -6)
        val startOfWeek = cal.timeInMillis
        return when {
            createdAtMs >= startOfToday -> AlertGroup.TODAY
            createdAtMs >= startOfWeek -> AlertGroup.THIS_WEEK
            else -> AlertGroup.EARLIER
        }
    }
}
