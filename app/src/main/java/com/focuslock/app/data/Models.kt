package com.focuslock.app.data

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isBlocked: Boolean,
    val dailyLimitMinutes: Int, // 0 = no daily limit
    val todayUsageMinutes: Int
)

data class FocusSchedule(
    val id: Long = 0,
    val name: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val enabled: Boolean = true
)

data class DailyStats(
    val dateKey: String,
    val focusMinutes: Int,
    val blockedAttempts: Int
)
