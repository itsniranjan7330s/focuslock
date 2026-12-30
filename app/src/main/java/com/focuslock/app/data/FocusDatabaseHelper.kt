package com.focuslock.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class FocusDatabaseHelper(context: Context) :
    SQLiteOpenHelper(context, "focuslock.db", null, 4) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blocked_apps (
                package_name TEXT PRIMARY KEY,
                app_name TEXT NOT NULL,
                is_blocked INTEGER NOT NULL DEFAULT 1,
                daily_limit_minutes INTEGER NOT NULL DEFAULT 0,
                mindful_delay INTEGER NOT NULL DEFAULT 0,
                max_daily_opens INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS schedules (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                name TEXT NOT NULL,
                start_hour INTEGER NOT NULL,
                start_minute INTEGER NOT NULL,
                end_hour INTEGER NOT NULL,
                end_minute INTEGER NOT NULL,
                enabled INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS daily_stats (
                date_key TEXT PRIMARY KEY,
                focus_minutes INTEGER NOT NULL DEFAULT 0,
                blocked_attempts INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blocked_websites (
                domain TEXT PRIMARY KEY,
                enabled INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blocked_keywords (
                keyword TEXT PRIMARY KEY,
                enabled INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS app_opens (
                date_key TEXT NOT NULL,
                package_name TEXT NOT NULL,
                open_count INTEGER NOT NULL DEFAULT 0,
                PRIMARY KEY(date_key, package_name)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS session_logs (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                date_key TEXT NOT NULL,
                subject TEXT NOT NULL,
                duration_minutes INTEGER NOT NULL,
                mode_title TEXT NOT NULL,
                time_label TEXT NOT NULL
            )
            """.trimIndent()
        )

        insertDefaultSchedule(db, "Morning Study", 6, 0, 10, 0, false)
        insertDefaultSchedule(db, "Evening Deep Work", 18, 0, 22, 0, false)
        insertDefaultSchedule(db, "Night Sleep Lock", 23, 0, 6, 0, false)
        insertDefaultWebsites(db)
        insertDefaultKeywords(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE blocked_apps ADD COLUMN mindful_delay INTEGER NOT NULL DEFAULT 0") }
            db.execSQL("CREATE TABLE IF NOT EXISTS blocked_websites (domain TEXT PRIMARY KEY, enabled INTEGER NOT NULL DEFAULT 1)")
            insertDefaultWebsites(db)
        }
        if (oldVersion < 3) {
            db.execSQL("CREATE TABLE IF NOT EXISTS blocked_keywords (keyword TEXT PRIMARY KEY, enabled INTEGER NOT NULL DEFAULT 1)")
            insertDefaultKeywords(db)
        }
        if (oldVersion < 4) {
            runCatching { db.execSQL("ALTER TABLE blocked_apps ADD COLUMN max_daily_opens INTEGER NOT NULL DEFAULT 0") }
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS app_opens (date_key TEXT NOT NULL, package_name TEXT NOT NULL, open_count INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(date_key, package_name))"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS session_logs (id INTEGER PRIMARY KEY AUTOINCREMENT, date_key TEXT NOT NULL, subject TEXT NOT NULL, duration_minutes INTEGER NOT NULL, mode_title TEXT NOT NULL, time_label TEXT NOT NULL)"
            )
        }
    }

    private fun insertDefaultSchedule(db: SQLiteDatabase, name: String, sh: Int, sm: Int, eh: Int, em: Int, enabled: Boolean) {
        val cv = ContentValues().apply {
            put("name", name); put("start_hour", sh); put("start_minute", sm)
            put("end_hour", eh); put("end_minute", em); put("enabled", if (enabled) 1 else 0)
        }
        db.insert("schedules", null, cv)
    }

    private fun insertDefaultWebsites(db: SQLiteDatabase) {
        listOf("youtube.com/shorts", "instagram.com", "facebook.com", "reddit.com", "x.com", "twitter.com", "snapchat.com")
            .forEach { site ->
                val cv = ContentValues().apply { put("domain", site); put("enabled", 1) }
                db.insertWithOnConflict("blocked_websites", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
    }

    private fun insertDefaultKeywords(db: SQLiteDatabase) {
        listOf("nsfw", "adult video", "18+", "onlyfans", "bet365", "1xbet", "casino", "gambling", "rummycircle", "dream11", "teen patti", "satta")
            .forEach { kw ->
                val cv = ContentValues().apply { put("keyword", kw); put("enabled", 1) }
                db.insertWithOnConflict("blocked_keywords", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
    }

    // --- Apps, Mindful Delay, Daily Time Limit & Launch Count Limit ---

    fun setAppRule(
        packageName: String,
        appName: String,
        isBlocked: Boolean,
        mindfulDelay: Boolean,
        dailyLimitMinutes: Int,
        maxDailyOpens: Int
    ) {
        val db = writableDatabase
        if (!isBlocked && !mindfulDelay && dailyLimitMinutes <= 0 && maxDailyOpens <= 0) {
            db.delete("blocked_apps", "package_name = ?", arrayOf(packageName))
        } else {
            val cv = ContentValues().apply {
                put("package_name", packageName)
                put("app_name", appName)
                put("is_blocked", if (isBlocked) 1 else 0)
                put("mindful_delay", if (mindfulDelay) 1 else 0)
                put("daily_limit_minutes", dailyLimitMinutes)
                put("max_daily_opens", maxDailyOpens)
            }
            db.insertWithOnConflict("blocked_apps", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getBlockedPackageSet(): Set<String> {
        val result = mutableSetOf<String>()
        readableDatabase.rawQuery("SELECT package_name FROM blocked_apps WHERE is_blocked = 1", null).use { c ->
            while (c.moveToNext()) result.add(c.getString(0))
        }
        return result
    }

    fun getMindfulPackageSet(): Set<String> {
        val result = mutableSetOf<String>()
        readableDatabase.rawQuery("SELECT package_name FROM blocked_apps WHERE mindful_delay = 1", null).use { c ->
            while (c.moveToNext()) result.add(c.getString(0))
        }
        return result
    }

    fun getDailyLimitsMap(): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        readableDatabase.rawQuery("SELECT package_name, daily_limit_minutes FROM blocked_apps WHERE daily_limit_minutes > 0", null).use { c ->
            while (c.moveToNext()) result[c.getString(0)] = c.getInt(1)
        }
        return result
    }

    fun getMaxOpensMap(): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        readableDatabase.rawQuery("SELECT package_name, max_daily_opens FROM blocked_apps WHERE max_daily_opens > 0", null).use { c ->
            while (c.moveToNext()) result[c.getString(0)] = c.getInt(1)
        }
        return result
    }

    fun incrementAndGetAppOpensToday(packageName: String): Int {
        val key = todayKey()
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO app_opens(date_key, package_name, open_count) VALUES(?, ?, 0)", arrayOf(key, packageName))
        db.execSQL("UPDATE app_opens SET open_count = open_count + 1 WHERE date_key = ? AND package_name = ?", arrayOf(key, packageName))
        readableDatabase.rawQuery("SELECT open_count FROM app_opens WHERE date_key = ? AND package_name = ?", arrayOf(key, packageName)).use { c ->
            if (c.moveToFirst()) return c.getInt(0)
        }
        return 1
    }

    fun getTodayOpensMap(): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        readableDatabase.rawQuery("SELECT package_name, open_count FROM app_opens WHERE date_key = ?", arrayOf(todayKey())).use { c ->
            while (c.moveToNext()) result[c.getString(0)] = c.getInt(1)
        }
        return result
    }

    // --- Websites & Keywords ---

    fun getBlockedWebsites(): List<Pair<String, Boolean>> {
        val list = mutableListOf<Pair<String, Boolean>>()
        readableDatabase.rawQuery("SELECT domain, enabled FROM blocked_websites ORDER BY domain ASC", null).use { c ->
            while (c.moveToNext()) list.add(c.getString(0) to (c.getInt(1) == 1))
        }
        return list
    }

    fun getActiveBlockedDomains(): List<String> {
        val list = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT domain FROM blocked_websites WHERE enabled = 1", null).use { c ->
            while (c.moveToNext()) list.add(c.getString(0).lowercase())
        }
        return list
    }

    fun addBlockedWebsite(domain: String) {
        val clean = domain.trim().lowercase().removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
        if (clean.isBlank()) return
        val cv = ContentValues().apply { put("domain", clean); put("enabled", 1) }
        writableDatabase.insertWithOnConflict("blocked_websites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun toggleBlockedWebsite(domain: String, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update("blocked_websites", cv, "domain = ?", arrayOf(domain))
    }

    fun deleteBlockedWebsite(domain: String) {
        writableDatabase.delete("blocked_websites", "domain = ?", arrayOf(domain))
    }

    fun getBlockedKeywords(): List<Pair<String, Boolean>> {
        val list = mutableListOf<Pair<String, Boolean>>()
        readableDatabase.rawQuery("SELECT keyword, enabled FROM blocked_keywords ORDER BY keyword ASC", null).use { c ->
            while (c.moveToNext()) list.add(c.getString(0) to (c.getInt(1) == 1))
        }
        return list
    }

    fun getActiveBlockedKeywords(): List<String> {
        val list = mutableListOf<String>()
        readableDatabase.rawQuery("SELECT keyword FROM blocked_keywords WHERE enabled = 1", null).use { c ->
            while (c.moveToNext()) list.add(c.getString(0).lowercase())
        }
        return list
    }

    fun addBlockedKeyword(keyword: String) {
        val clean = keyword.trim().lowercase()
        if (clean.length < 2) return
        val cv = ContentValues().apply { put("keyword", clean); put("enabled", 1) }
        writableDatabase.insertWithOnConflict("blocked_keywords", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun toggleBlockedKeyword(keyword: String, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update("blocked_keywords", cv, "keyword = ?", arrayOf(keyword))
    }

    fun deleteBlockedKeyword(keyword: String) {
        writableDatabase.delete("blocked_keywords", "keyword = ?", arrayOf(keyword))
    }

    // --- Schedules ---

    fun getSchedules(): List<FocusSchedule> {
        val list = mutableListOf<FocusSchedule>()
        readableDatabase.rawQuery("SELECT id, name, start_hour, start_minute, end_hour, end_minute, enabled FROM schedules ORDER BY id ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(FocusSchedule(c.getLong(0), c.getString(1), c.getInt(2), c.getInt(3), c.getInt(4), c.getInt(5), c.getInt(6) == 1))
            }
        }
        return list
    }

    fun addSchedule(schedule: FocusSchedule) {
        val cv = ContentValues().apply {
            put("name", schedule.name); put("start_hour", schedule.startHour); put("start_minute", schedule.startMinute)
            put("end_hour", schedule.endHour); put("end_minute", schedule.endMinute); put("enabled", if (schedule.enabled) 1 else 0)
        }
        writableDatabase.insert("schedules", null, cv)
    }

    fun toggleSchedule(id: Long, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update("schedules", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteSchedule(id: Long) {
        writableDatabase.delete("schedules", "id = ?", arrayOf(id.toString()))
    }

    fun isAnyScheduleActiveNow(): FocusSchedule? {
        val cal = Calendar.getInstance()
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        for (s in getSchedules()) {
            if (!s.enabled) continue
            val start = s.startHour * 60 + s.startMinute
            val end = s.endHour * 60 + s.endMinute
            val active = if (start <= end) nowMinutes in start until end else (nowMinutes >= start || nowMinutes < end)
            if (active) return s
        }
        return null
    }

    // --- Stats, Subject Breakdown & Session History ---

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun incrementBlockedAttempt() {
        val key = todayKey()
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO daily_stats(date_key, focus_minutes, blocked_attempts) VALUES(?, 0, 0)", arrayOf(key))
        db.execSQL("UPDATE daily_stats SET blocked_attempts = blocked_attempts + 1 WHERE date_key = ?", arrayOf(key))
    }

    fun logCompletedSession(subject: String, minutes: Int, modeTitle: String) {
        if (minutes <= 0) return
        val key = todayKey()
        val timeLabel = SimpleDateFormat("hh:mm a", Locale.US).format(Date())
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO daily_stats(date_key, focus_minutes, blocked_attempts) VALUES(?, 0, 0)", arrayOf(key))
        db.execSQL("UPDATE daily_stats SET focus_minutes = focus_minutes + ? WHERE date_key = ?", arrayOf(minutes, key))
        val cv = ContentValues().apply {
            put("date_key", key)
            put("subject", subject)
            put("duration_minutes", minutes)
            put("mode_title", modeTitle)
            put("time_label", timeLabel)
        }
        db.insert("session_logs", null, cv)
    }

    fun getSubjectStatsLast7Days(): List<SubjectStat> {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
        val startKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        val list = mutableListOf<SubjectStat>()
        readableDatabase.rawQuery(
            "SELECT subject, SUM(duration_minutes) as total FROM session_logs WHERE date_key >= ? GROUP BY subject ORDER BY total DESC",
            arrayOf(startKey)
        ).use { c ->
            while (c.moveToNext()) list.add(SubjectStat(c.getString(0), c.getInt(1)))
        }
        return list
    }

    fun getRecentSessionLogs(limit: Int = 8): List<StudySessionLog> {
        val list = mutableListOf<StudySessionLog>()
        readableDatabase.rawQuery(
            "SELECT id, subject, duration_minutes, mode_title, time_label FROM session_logs ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(StudySessionLog(c.getLong(0), c.getString(1), c.getInt(2), c.getString(3), c.getString(4)))
            }
        }
        return list
    }

    fun getTodayStats(): DailyStats {
        val key = todayKey()
        val dayLabel = SimpleDateFormat("EEE", Locale.US).format(Date())
        readableDatabase.rawQuery("SELECT focus_minutes, blocked_attempts FROM daily_stats WHERE date_key = ?", arrayOf(key)).use { c ->
            if (c.moveToFirst()) return DailyStats(key, dayLabel, c.getInt(0), c.getInt(1))
        }
        return DailyStats(key, dayLabel, 0, 0)
    }

    fun getLast7DaysStats(): List<DailyStats> {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val list = mutableListOf<DailyStats>()
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -6) }
        for (i in 0..6) {
            val key = keyFmt.format(cal.time)
            val label = dayFmt.format(cal.time)
            var mins = 0; var blocks = 0
            readableDatabase.rawQuery("SELECT focus_minutes, blocked_attempts FROM daily_stats WHERE date_key = ?", arrayOf(key)).use { c ->
                if (c.moveToFirst()) { mins = c.getInt(0); blocks = c.getInt(1) }
            }
            list.add(DailyStats(key, label, mins, blocks))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return list
    }

    fun getCurrentStreakDays(): Int {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val cal = Calendar.getInstance()
        var streak = 0
        for (i in 0..365) {
            val key = sdf.format(cal.time)
            var hasFocus = false
            readableDatabase.rawQuery("SELECT focus_minutes FROM daily_stats WHERE date_key = ? AND focus_minutes > 0", arrayOf(key)).use { c ->
                hasFocus = c.moveToFirst()
            }
            if (hasFocus) streak++ else if (i > 0) break
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }
}
