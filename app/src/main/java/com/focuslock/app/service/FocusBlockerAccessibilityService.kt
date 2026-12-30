package com.focuslock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.focuslock.app.data.FocusDatabaseHelper
import com.focuslock.app.data.FocusPrefs
import com.focuslock.app.ui.BlockOverlayActivity
import com.focuslock.app.util.UsageStatsHelper

class FocusBlockerAccessibilityService : AccessibilityService() {

    private lateinit var prefs: FocusPrefs
    private lateinit var db: FocusDatabaseHelper
    private var lastBlockTimestamp = 0L
    private var lastShortBlockTimestamp = 0L

    private val settingsPackages = setOf(
        "com.android.settings",
        "com.vivo.permissionmanager",
        "com.iqoo.secure",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller"
    )

    private val antiTamperKeywords = listOf(
        "focuslock",
        "accessibility",
        "force stop",
        "uninstall",
        "device admin",
        "date & time",
        "set time",
        "बंद करें",
        "हटाएं"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = FocusPrefs(this)
        db = FocusDatabaseHelper(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        // Never block FocusLock itself or system launcher/phone
        if (pkg == packageName || pkg == "com.android.systemui") return

        if (!::prefs.isInitialized) prefs = FocusPrefs(this)
        if (!::db.isInitialized) db = FocusDatabaseHelper(this)

        val isSessionActive = prefs.isFocusSessionActive()
        val activeSchedule = db.isAnyScheduleActiveNow()
        val isStrictLocked = isSessionActive && prefs.strictModeEnabled

        // 1. Anti-Tamper Protection during Strict Mode
        if (isStrictLocked && prefs.antiTamperSettingsLock && pkg in settingsPackages) {
            val root = rootInActiveWindow
            if (root != null && containsAntiTamperText(root, 0)) {
                triggerBlock(pkg, "Strict Mode Anti-Tamper Lock")
                return
            }
        }

        // 2. Full App Blocking (Focus Session OR Active Schedule)
        val blockedSet = db.getBlockedPackageSet()
        if (pkg in blockedSet) {
            if (isSessionActive) {
                triggerBlock(pkg, "Deep Focus Session Active")
                return
            }
            if (activeSchedule != null) {
                triggerBlock(pkg, "Schedule Active: ${activeSchedule.name}")
                return
            }
        }

        // 3. Daily Usage Limit Check
        val dailyLimits = db.getDailyLimitsMap()
        val limitMin = dailyLimits[pkg]
        if (limitMin != null && limitMin > 0) {
            val usedMin = UsageStatsHelper.getTodayUsageMinutesForPackage(this, pkg)
            if (usedMin >= limitMin) {
                triggerBlock(pkg, "Daily Limit Reached ($usedMin/$limitMin min)")
                return
            }
        }

        // 4. YouTube Shorts & Instagram Reels Blocker (Regular videos still work!)
        if (prefs.blockShortsEnabled && pkg == "com.google.android.youtube") {
            val root = rootInActiveWindow
            if (root != null && isYouTubeShortsOpen(root)) {
                blockShortFormContent("YouTube Shorts Blocked")
                return
            }
        }

        if (prefs.blockReelsEnabled && pkg == "com.instagram.android") {
            val root = rootInActiveWindow
            if (root != null && isInstagramReelsOpen(root)) {
                blockShortFormContent("Instagram Reels Blocked")
                return
            }
        }
    }

    private fun triggerBlock(blockedPkg: String, reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastBlockTimestamp < 900L) return
        lastBlockTimestamp = now

        db.incrementBlockedAttempt()
        performGlobalAction(GLOBAL_ACTION_HOME)

        val intent = Intent(this, BlockOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(BlockOverlayActivity.EXTRA_PACKAGE_NAME, blockedPkg)
            putExtra(BlockOverlayActivity.EXTRA_REASON, reason)
        }
        startActivity(intent)
    }

    private fun blockShortFormContent(reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastShortBlockTimestamp < 1200L) return
        lastShortBlockTimestamp = now

        db.incrementBlockedAttempt()
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun isYouTubeShortsOpen(root: AccessibilityNodeInfo): Boolean {
        val shortIds = listOf(
            "com.google.android.youtube:id/reel_recycler",
            "com.google.android.youtube:id/reel_player_page_container",
            "com.google.android.youtube:id/reel_watch_fragment_root"
        )
        for (id in shortIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) return true
        }
        return false
    }

    private fun isInstagramReelsOpen(root: AccessibilityNodeInfo): Boolean {
        val reelIds = listOf(
            "com.instagram.android:id/clips_viewer_view_pager",
            "com.instagram.android:id/clips_video_container"
        )
        for (id in reelIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) return true
        }
        return false
    }

    private fun containsAntiTamperText(node: AccessibilityNodeInfo, depth: Int): Boolean {
        if (depth > 8) return false
        val text = (node.text?.toString() ?: "") + " " + (node.contentDescription?.toString() ?: "")
        val lower = text.lowercase()
        for (kw in antiTamperKeywords) {
            if (lower.contains(kw)) return true
        }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            if (containsAntiTamperText(child, depth + 1)) return true
        }
        return false
    }

    override fun onInterrupt() {
        // Required override
    }
}
