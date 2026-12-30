package com.focuslock.app.data

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isBlocked: Boolean,
    val mindfulDelay: Boolean,
    val dailyLimitMinutes: Int, // 0 = no daily time limit
    val maxDailyOpens: Int,     // 0 = no daily open count limit
    val todayUsageMinutes: Int,
    val todayOpens: Int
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
    val dayLabel: String,
    val focusMinutes: Int,
    val blockedAttempts: Int
)

data class SubjectStat(
    val subject: String,
    val totalMinutes: Int
)

data class StudySessionLog(
    val id: Long,
    val subject: String,
    val durationMinutes: Int,
    val modeTitle: String,
    val timeLabel: String
)

enum class LockMode(val code: Int, val title: String, val subtitle: String) {
    NORMAL(0, "Normal", "कभी भी रोक सकते हैं"),
    STRICT(1, "Strict", "Settings लॉक + Math Unlock"),
    IRON(2, "Iron Lock", "कोई Unlock नहीं — टाइमर पूरा होने तक बंद")
}
