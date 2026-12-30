package com.focuslock.app.util

import android.app.usage.UsageStatsManager
import android.content.Context
import java.util.Calendar

object UsageStatsHelper {

    fun getTodayUsageMinutesMap(context: Context): Map<String, Int> {
        if (!PermissionHelper.isUsageStatsGranted(context)) return emptyMap()
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startTime = cal.timeInMillis
        val endTime = System.currentTimeMillis()
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startTime, endTime)
            ?: return emptyMap()

        val map = mutableMapOf<String, Long>()
        for (item in stats) {
            if (item.totalTimeInForeground > 0) {
                map[item.packageName] = (map[item.packageName] ?: 0L) + item.totalTimeInForeground
            }
        }
        return map.mapValues { (_, ms) -> (ms / 60_000L).toInt() }
    }

    fun getTodayUsageMinutesForPackage(context: Context, packageName: String): Int {
        return getTodayUsageMinutesMap(context)[packageName] ?: 0
    }
}
