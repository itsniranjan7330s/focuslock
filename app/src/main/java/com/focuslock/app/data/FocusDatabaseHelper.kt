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
    SQLiteOpenHelper(context, "focuslock.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS blocked_apps (
                package_name TEXT PRIMARY KEY,
                app_name TEXT NOT NULL,
                is_blocked INTEGER NOT NULL DEFAULT 1,
                daily_limit_minutes INTEGER NOT NULL DEFAULT 0,
                mindful_delay INTEGER NOT NULL DEFAULT 0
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
                enabled INTEGER NOT NULL DEFAULT 1,
                is_permanent INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        insertDefaultSchedule(db, "Morning Study", 6, 0, 10, 0, false)
        insertDefaultSchedule(db, "Evening Deep Work", 18, 0, 22, 0, false)
        insertDefaultSchedule(db, "Night Sleep Lock", 23, 0, 6, 0, false)

        val defaultSites = listOf(
            "youtube.com/shorts",
            "instagram.com",
            "facebook.com",
            "reddit.com",
            "x.com",
            "twitter.com",
            "snapchat.com"
        )
        for (site in defaultSites) {
            val cv = ContentValues().apply {
                put("domain", site)
                put("enabled", 1)
            }
            db.insertWithOnConflict("blocked_websites", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    private fun insertDefaultSchedule(
        db: SQLiteDatabase,
        name: String,
        sh: Int,
        sm: Int,
        eh: Int,
        em: Int,
        enabled: Boolean
    ) {
        val cv = ContentValues().apply {
            put("name", name)
            put("start_hour", sh)
            put("start_minute", sm)
            put("end_hour", eh)
            put("end_minute", em)
            put("enabled", if (enabled) 1 else 0)
        }
        db.insert("schedules", null, cv)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching {
                db.execSQL("ALTER TABLE blocked_apps ADD COLUMN mindful_delay INTEGER NOT NULL DEFAULT 0")
            }
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS blocked_websites (
                    domain TEXT PRIMARY KEY,
                    enabled INTEGER NOT NULL DEFAULT 1
                )
                """.trimIndent()
            )
            val defaultSites = listOf(
                "youtube.com/shorts",
                "instagram.com",
                "facebook.com",
                "reddit.com",
                "x.com",
                "twitter.com"
            )
            for (site in defaultSites) {
                val cv = ContentValues().apply {
                    put("domain", site)
                    put("enabled", 1)
                }
                db.insertWithOnConflict("blocked_websites", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }
        if (oldVersion < 3) {
            runCatching {
                db.execSQL("ALTER TABLE blocked_websites ADD COLUMN is_permanent INTEGER NOT NULL DEFAULT 0")
            }
        }
    }

    // --- Blocked Apps, Mindful Delay & Daily Limits ---

    fun setAppRule(
        packageName: String,
        appName: String,
        isBlocked: Boolean,
        mindfulDelay: Boolean,
        dailyLimitMinutes: Int
    ) {
        val db = writableDatabase
        if (!isBlocked && !mindfulDelay && dailyLimitMinutes <= 0) {
            db.delete("blocked_apps", "package_name = ?", arrayOf(packageName))
        } else {
            val cv = ContentValues().apply {
                put("package_name", packageName)
                put("app_name", appName)
                put("is_blocked", if (isBlocked) 1 else 0)
                put("mindful_delay", if (mindfulDelay) 1 else 0)
                put("daily_limit_minutes", dailyLimitMinutes)
            }
            db.insertWithOnConflict("blocked_apps", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    fun getBlockedPackageSet(): Set<String> {
        val result = mutableSetOf<String>()
        readableDatabase.rawQuery(
            "SELECT package_name FROM blocked_apps WHERE is_blocked = 1",
            null
        ).use { c ->
            while (c.moveToNext()) result.add(c.getString(0))
        }
        return result
    }

    fun getMindfulPackageSet(): Set<String> {
        val result = mutableSetOf<String>()
        readableDatabase.rawQuery(
            "SELECT package_name FROM blocked_apps WHERE mindful_delay = 1",
            null
        ).use { c ->
            while (c.moveToNext()) result.add(c.getString(0))
        }
        return result
    }

    fun getDailyLimitsMap(): Map<String, Int> {
        val result = mutableMapOf<String, Int>()
        readableDatabase.rawQuery(
            "SELECT package_name, daily_limit_minutes FROM blocked_apps WHERE daily_limit_minutes > 0",
            null
        ).use { c ->
            while (c.moveToNext()) result[c.getString(0)] = c.getInt(1)
        }
        return result
    }

    // --- Blocked Websites ---

    fun getBlockedWebsites(): List<Pair<String, Boolean>> {
        val list = mutableListOf<Pair<String, Boolean>>()
        readableDatabase.rawQuery(
            "SELECT domain, enabled FROM blocked_websites ORDER BY is_permanent DESC, domain ASC",
            null
        ).use { c ->
            while (c.moveToNext()) list.add(c.getString(0) to (c.getInt(1) == 1))
        }
        return list
    }

    fun getBlockedWebsitesDetailed(): List<Triple<String, Boolean, Boolean>> {
        val list = mutableListOf<Triple<String, Boolean, Boolean>>()
        readableDatabase.rawQuery(
            "SELECT domain, enabled, is_permanent FROM blocked_websites ORDER BY is_permanent DESC, domain ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(Triple(c.getString(0), c.getInt(1) == 1, c.getInt(2) == 1))
            }
        }
        return list
    }

    fun getPermanentBlockedDomains(): Set<String> {
        val result = mutableSetOf<String>()
        readableDatabase.rawQuery(
            "SELECT domain FROM blocked_websites WHERE is_permanent = 1",
            null
        ).use { c ->
            while (c.moveToNext()) result.add(c.getString(0).lowercase())
        }
        return result
    }

    fun getActiveBlockedDomains(): List<String> {
        val list = mutableListOf<String>()
        readableDatabase.rawQuery(
            "SELECT domain FROM blocked_websites WHERE enabled = 1 OR is_permanent = 1",
            null
        ).use { c ->
            while (c.moveToNext()) list.add(c.getString(0).lowercase())
        }
        return list
    }

    private fun cleanDomain(domain: String): String {
        return domain.trim().lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/')
    }

    fun addBlockedWebsite(domain: String) {
        val clean = cleanDomain(domain)
        if (clean.isBlank()) return
        val cv = ContentValues().apply {
            put("domain", clean)
            put("enabled", 1)
            put("is_permanent", 0)
        }
        // Do not downgrade an already permanent website
        writableDatabase.insertWithOnConflict("blocked_websites", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
    }

    fun addPermanentWebsite(domain: String) {
        val clean = cleanDomain(domain)
        if (clean.isBlank()) return
        val cv = ContentValues().apply {
            put("domain", clean)
            put("enabled", 1)
            put("is_permanent", 1)
        }
        writableDatabase.insertWithOnConflict("blocked_websites", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun toggleBlockedWebsite(domain: String, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update(
            "blocked_websites",
            cv,
            "domain = ? AND is_permanent = 0",
            arrayOf(domain)
        )
    }

    fun deleteBlockedWebsite(domain: String) {
        writableDatabase.delete(
            "blocked_websites",
            "domain = ? AND is_permanent = 0",
            arrayOf(domain)
        )
    }

    // --- Schedules ---

    fun getSchedules(): List<FocusSchedule> {
        val list = mutableListOf<FocusSchedule>()
        readableDatabase.rawQuery(
            "SELECT id, name, start_hour, start_minute, end_hour, end_minute, enabled FROM schedules ORDER BY id ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    FocusSchedule(
                        id = c.getLong(0),
                        name = c.getString(1),
                        startHour = c.getInt(2),
                        startMinute = c.getInt(3),
                        endHour = c.getInt(4),
                        endMinute = c.getInt(5),
                        enabled = c.getInt(6) == 1
                    )
                )
            }
        }
        return list
    }

    fun addSchedule(schedule: FocusSchedule) {
        val cv = ContentValues().apply {
            put("name", schedule.name)
            put("start_hour", schedule.startHour)
            put("start_minute", schedule.startMinute)
            put("end_hour", schedule.endHour)
            put("end_minute", schedule.endMinute)
            put("enabled", if (schedule.enabled) 1 else 0)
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
            val active = if (start <= end) {
                nowMinutes in start until end
            } else {
                nowMinutes >= start || nowMinutes < end
            }
            if (active) return s
        }
        return null
    }

    // --- Stats & 7-Day Weekly Chart ---

    fun todayKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    fun incrementBlockedAttempt() {
        val key = todayKey()
        val db = writableDatabase
        db.execSQL(
            "INSERT OR IGNORE INTO daily_stats(date_key, focus_minutes, blocked_attempts) VALUES(?, 0, 0)",
            arrayOf(key)
        )
        db.execSQL(
            "UPDATE daily_stats SET blocked_attempts = blocked_attempts + 1 WHERE date_key = ?",
            arrayOf(key)
        )
    }

    fun addFocusMinutes(minutes: Int) {
        if (minutes <= 0) return
        val key = todayKey()
        val db = writableDatabase
        db.execSQL(
            "INSERT OR IGNORE INTO daily_stats(date_key, focus_minutes, blocked_attempts) VALUES(?, 0, 0)",
            arrayOf(key)
        )
        db.execSQL(
            "UPDATE daily_stats SET focus_minutes = focus_minutes + ? WHERE date_key = ?",
            arrayOf(minutes, key)
        )
    }

    fun getTodayStats(): DailyStats {
        val key = todayKey()
        val dayLabel = SimpleDateFormat("EEE", Locale.US).format(Date())
        readableDatabase.rawQuery(
            "SELECT focus_minutes, blocked_attempts FROM daily_stats WHERE date_key = ?",
            arrayOf(key)
        ).use { c ->
            if (c.moveToFirst()) {
                return DailyStats(key, dayLabel, c.getInt(0), c.getInt(1))
            }
        }
        return DailyStats(key, dayLabel, 0, 0)
    }

    fun getLast7DaysStats(): List<DailyStats> {
        val keyFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val list = mutableListOf<DailyStats>()
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        for (i in 0..6) {
            val key = keyFmt.format(cal.time)
            val label = dayFmt.format(cal.time)
            var mins = 0
            var blocks = 0
            readableDatabase.rawQuery(
                "SELECT focus_minutes, blocked_attempts FROM daily_stats WHERE date_key = ?",
                arrayOf(key)
            ).use { c ->
                if (c.moveToFirst()) {
                    mins = c.getInt(0)
                    blocks = c.getInt(1)
                }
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
            readableDatabase.rawQuery(
                "SELECT focus_minutes FROM daily_stats WHERE date_key = ? AND focus_minutes > 0",
                arrayOf(key)
            ).use { c ->
                hasFocus = c.moveToFirst()
            }
            if (hasFocus) {
                streak++
            } else if (i > 0) {
                break
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        return streak
    }
}
