package com.focuslock.app.data

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class FocusPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("focuslock_prefs", Context.MODE_PRIVATE)

    var focusEndTimeMillis: Long
        get() = prefs.getLong("focus_end_time", 0L)
        set(value) = prefs.edit().putLong("focus_end_time", value).apply()

    var focusDurationMinutes: Int
        get() = prefs.getInt("focus_duration_min", 0)
        set(value) = prefs.edit().putInt("focus_duration_min", value).apply()

    var activeProfileName: String
        get() = prefs.getString("active_profile", "Deep Focus") ?: "Deep Focus"
        set(value) = prefs.edit().putString("active_profile", value).apply()

    var activeSubject: String
        get() = prefs.getString("active_subject", "Physics") ?: "Physics"
        set(value) = prefs.edit().putString("active_subject", value).apply()

    var dailyGoalMinutes: Int
        get() = prefs.getInt("daily_goal_min", 240)
        set(value) = prefs.edit().putInt("daily_goal_min", value).apply()

    // Pomodoro Auto-Loop State
    var pomodoroEnabled: Boolean
        get() = prefs.getBoolean("pomo_enabled", false)
        set(value) = prefs.edit().putBoolean("pomo_enabled", value).apply()

    var isBreakPhase: Boolean
        get() = prefs.getBoolean("pomo_is_break", false)
        set(value) = prefs.edit().putBoolean("pomo_is_break", value).apply()

    var pomodoroStudyMinutes: Int
        get() = prefs.getInt("pomo_study_min", 50)
        set(value) = prefs.edit().putInt("pomo_study_min", value).apply()

    var pomodoroBreakMinutes: Int
        get() = prefs.getInt("pomo_break_min", 10)
        set(value) = prefs.edit().putInt("pomo_break_min", value).apply()

    var pomodoroCyclesLeft: Int
        get() = prefs.getInt("pomo_cycles_left", 0)
        set(value) = prefs.edit().putInt("pomo_cycles_left", value).apply()

    var lockModeCode: Int
        get() = prefs.getInt("lock_mode_code", LockMode.STRICT.code)
        set(value) = prefs.edit().putInt("lock_mode_code", value).apply()

    val lockMode: LockMode
        get() = LockMode.entries.firstOrNull { it.code == lockModeCode } ?: LockMode.STRICT

    var alwaysOnAntiUninstall: Boolean
        get() = prefs.getBoolean("always_on_guard", true)
        set(value) = prefs.edit().putBoolean("always_on_guard", value).apply()

    var blockShortsEnabled: Boolean
        get() = prefs.getBoolean("block_shorts", true)
        set(value) = prefs.edit().putBoolean("block_shorts", value).apply()

    var blockReelsEnabled: Boolean
        get() = prefs.getBoolean("block_reels", true)
        set(value) = prefs.edit().putBoolean("block_reels", value).apply()

    var blockWebsitesEnabled: Boolean
        get() = prefs.getBoolean("block_websites", true)
        set(value) = prefs.edit().putBoolean("block_websites", value).apply()

    var blockBadContentEnabled: Boolean
        get() = prefs.getBoolean("block_bad_content", true)
        set(value) = prefs.edit().putBoolean("block_bad_content", value).apply()

    var blockIncognitoEnabled: Boolean
        get() = prefs.getBoolean("block_incognito", true)
        set(value) = prefs.edit().putBoolean("block_incognito", value).apply()

    var blockNotificationsEnabled: Boolean
        get() = prefs.getBoolean("block_notifs", true)
        set(value) = prefs.edit().putBoolean("block_notifs", value).apply()

    var customGoalTitle: String
        get() = prefs.getString("custom_goal", "JEE 2027 — CSE Target") ?: "JEE 2027 — CSE Target"
        set(value) = prefs.edit().putString("custom_goal", value).apply()

    var targetDateIso: String
        get() = prefs.getString("target_date_iso", "2027-01-22") ?: "2027-01-22"
        set(value) = prefs.edit().putString("target_date_iso", value).apply()

    fun daysLeftUntilTarget(): Long? {
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val target = sdf.parse(targetDateIso) ?: return null
            val diff = target.time - Date().time
            val days = TimeUnit.MILLISECONDS.toDays(diff)
            if (days >= 0) days else 0L
        }.getOrNull()
    }

    fun isFocusSessionActive(): Boolean = focusEndTimeMillis > System.currentTimeMillis()

    // True when apps should actively be blocked (not during a Pomodoro break)
    fun isActivelyBlockingSession(): Boolean = isFocusSessionActive() && !isBreakPhase

    fun isStrictOrIronActive(): Boolean =
        isFocusSessionActive() && (lockMode == LockMode.STRICT || lockMode == LockMode.IRON)

    fun remainingSeconds(): Long {
        val rem = (focusEndTimeMillis - System.currentTimeMillis()) / 1000L
        return if (rem > 0) rem else 0L
    }

    fun startFocusSession(
        minutes: Int,
        mode: LockMode,
        profileName: String = "Deep Focus",
        subject: String = activeSubject,
        usePomodoro: Boolean = false,
        breakMinutes: Int = 10,
        cycles: Int = 1
    ) {
        val end = System.currentTimeMillis() + minutes * 60_000L
        prefs.edit()
            .putLong("focus_end_time", end)
            .putInt("focus_duration_min", minutes)
            .putInt("lock_mode_code", mode.code)
            .putString("active_profile", profileName)
            .putString("active_subject", subject)
            .putBoolean("pomo_enabled", usePomodoro)
            .putBoolean("pomo_is_break", false)
            .putInt("pomo_study_min", minutes)
            .putInt("pomo_break_min", breakMinutes)
            .putInt("pomo_cycles_left", if (usePomodoro) cycles else 1)
            .apply()
    }

    fun startBreakPhase() {
        val end = System.currentTimeMillis() + pomodoroBreakMinutes * 60_000L
        prefs.edit()
            .putLong("focus_end_time", end)
            .putBoolean("pomo_is_break", true)
            .apply()
    }

    fun startNextPomodoroStudyCycle() {
        val end = System.currentTimeMillis() + pomodoroStudyMinutes * 60_000L
        val nextCycles = (pomodoroCyclesLeft - 1).coerceAtLeast(1)
        prefs.edit()
            .putLong("focus_end_time", end)
            .putBoolean("pomo_is_break", false)
            .putInt("pomo_cycles_left", nextCycles)
            .apply()
    }

    fun stopFocusSession() {
        prefs.edit()
            .putLong("focus_end_time", 0L)
            .putInt("focus_duration_min", 0)
            .putBoolean("pomo_enabled", false)
            .putBoolean("pomo_is_break", false)
            .putInt("pomo_cycles_left", 0)
            .apply()
    }

    fun grantTempPass(packageName: String, minutes: Int) {
        val expiry = System.currentTimeMillis() + minutes * 60_000L
        prefs.edit().putLong("temp_pass_$packageName", expiry).apply()
    }

    fun hasActiveTempPass(packageName: String): Boolean {
        val expiry = prefs.getLong("temp_pass_$packageName", 0L)
        return expiry > System.currentTimeMillis()
    }
}
