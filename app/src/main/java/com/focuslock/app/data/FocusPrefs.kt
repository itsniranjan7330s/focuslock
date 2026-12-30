package com.focuslock.app.data

import android.content.Context

class FocusPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("focuslock_prefs", Context.MODE_PRIVATE)

    var focusEndTimeMillis: Long
        get() = prefs.getLong("focus_end_time", 0L)
        set(value) = prefs.edit().putLong("focus_end_time", value).apply()

    var focusDurationMinutes: Int
        get() = prefs.getInt("focus_duration_min", 0)
        set(value) = prefs.edit().putInt("focus_duration_min", value).apply()

    var strictModeEnabled: Boolean
        get() = prefs.getBoolean("strict_mode", true)
        set(value) = prefs.edit().putBoolean("strict_mode", value).apply()

    var blockShortsEnabled: Boolean
        get() = prefs.getBoolean("block_shorts", true)
        set(value) = prefs.edit().putBoolean("block_shorts", value).apply()

    var blockReelsEnabled: Boolean
        get() = prefs.getBoolean("block_reels", true)
        set(value) = prefs.edit().putBoolean("block_reels", value).apply()

    var antiTamperSettingsLock: Boolean
        get() = prefs.getBoolean("anti_tamper", true)
        set(value) = prefs.edit().putBoolean("anti_tamper", value).apply()

    var emergencyUnlockAllowed: Boolean
        get() = prefs.getBoolean("emergency_unlock", true)
        set(value) = prefs.edit().putBoolean("emergency_unlock", value).apply()

    fun isFocusSessionActive(): Boolean {
        val end = focusEndTimeMillis
        return end > System.currentTimeMillis()
    }

    fun remainingSeconds(): Long {
        val rem = (focusEndTimeMillis - System.currentTimeMillis()) / 1000L
        return if (rem > 0) rem else 0L
    }

    fun startFocusSession(minutes: Int, strict: Boolean) {
        val end = System.currentTimeMillis() + minutes * 60_000L
        prefs.edit()
            .putLong("focus_end_time", end)
            .putInt("focus_duration_min", minutes)
            .putBoolean("strict_mode", strict)
            .apply()
    }

    fun stopFocusSession() {
        prefs.edit()
            .putLong("focus_end_time", 0L)
            .putInt("focus_duration_min", 0)
            .apply()
    }
}
