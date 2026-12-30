package com.focuslock.app.service

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.focuslock.app.data.FocusDatabaseHelper
import com.focuslock.app.data.FocusPrefs

class FocusNotificationListenerService : NotificationListenerService() {

    private lateinit var prefs: FocusPrefs
    private lateinit var db: FocusDatabaseHelper

    override fun onCreate() {
        super.onCreate()
        prefs = FocusPrefs(this)
        db = FocusDatabaseHelper(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        if (!::prefs.isInitialized) prefs = FocusPrefs(this)
        if (!::db.isInitialized) db = FocusDatabaseHelper(this)

        if (!prefs.blockNotificationsEnabled) return
        val shouldSilence = prefs.isFocusSessionActive() || db.isAnyScheduleActiveNow() != null
        if (!shouldSilence) return

        val blocked = db.getBlockedPackageSet()
        if (pkg in blocked) {
            runCatching { cancelNotification(sbn.key) }
        }
    }
}
