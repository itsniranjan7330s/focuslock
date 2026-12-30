package com.focuslock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.focuslock.app.data.FocusDatabaseHelper
import com.focuslock.app.data.FocusPrefs
import com.focuslock.app.ui.BlockOverlayActivity
import com.focuslock.app.ui.MindfulDelayActivity
import com.focuslock.app.util.AdultWebsiteBlocker
import com.focuslock.app.util.UsageStatsHelper

class FocusBlockerAccessibilityService : AccessibilityService() {

    private lateinit var prefs: FocusPrefs
    private lateinit var db: FocusDatabaseHelper
    private var lastBlockTimestamp = 0L
    private var lastShortBlockTimestamp = 0L
    private var lastMindfulTimestamp = 0L

    // Includes Vivo / Funtouch OS system packages for unbreakable anti-uninstall
    private val protectedSystemPackages = setOf(
        "com.android.settings",
        "com.vivo.permissionmanager",
        "com.iqoo.secure",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.bbk.launcher2",
        "com.vivo.abe"
    )

    private val browserPackages = AdultWebsiteBlocker.supportedBrowsers

    private val antiTamperKeywords = listOf(
        "focuslock",
        "accessibility",
        "force stop",
        "uninstall",
        "app info",
        "device admin",
        "date & time",
        "set time",
        "developer options",
        "private dns",
        "प्राइवेट dns",
        "निजी dns",
        "बंद करें",
        "हटाएं",
        "अनइंस्टॉल"
    )

    override fun onServiceConnected() {
        super.onServiceConnected()
        prefs = FocusPrefs(this)
        db = FocusDatabaseHelper(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        if (pkg == packageName || pkg == "com.android.systemui") return

        if (!::prefs.isInitialized) prefs = FocusPrefs(this)
        if (!::db.isInitialized) db = FocusDatabaseHelper(this)

        val isSessionActive = prefs.isFocusSessionActive()
        val activeSchedule = db.isAnyScheduleActiveNow()
        val guardActive = prefs.isStrictOrIronActive() ||
            (activeSchedule != null && prefs.alwaysOnAntiUninstall) ||
            prefs.alwaysOnAntiUninstall

        // 1. Super Anti-Uninstall & Vivo Anti-Tamper Protection (works even without Device Admin!)
        if (guardActive && pkg in protectedSystemPackages) {
            val root = rootInActiveWindow
            if (root != null) {
                val isLauncher = pkg == "com.bbk.launcher2"
                val tampered = if (isLauncher) {
                    containsBoth(root, "focuslock", listOf("uninstall", "remove", "app info", "हटाएं", "अनइंस्टॉल"))
                } else {
                    containsAntiTamperText(root, 0)
                }
                if (tampered) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    triggerBlock(pkg, "Super Anti-Uninstall Guard Active")
                    return
                }
            }
        }

        // 1.5 Permanent 24x7 Adult Website Shield (ALWAYS ON — ignores timer & toggles!)
        if (pkg in browserPackages) {
            val root = rootInActiveWindow
            if (root != null) {
                val url = extractBrowserUrl(root)
                if (!url.isNullOrBlank()) {
                    val adultReason = AdultWebsiteBlocker.findBlockedReason(url)
                    if (adultReason != null) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        triggerBlock(pkg, "Permanent Adult Shield ($adultReason)")
                        return
                    }
                    val lowerUrl = url.lowercase()
                    val permanentMatched = db.getPermanentBlockedDomains().firstOrNull { lowerUrl.contains(it) }
                    if (permanentMatched != null) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        triggerBlock(pkg, "Permanently Blocked: $permanentMatched")
                        return
                    }
                }
            }
        }

        // 2. Full App Blocking (Focus Session OR Active Schedule)
        val blockedSet = db.getBlockedPackageSet()
        if (pkg in blockedSet) {
            if (isSessionActive) {
                triggerBlock(pkg, "${prefs.activeProfileName} (${prefs.lockMode.title})")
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

        // 4. Mindful Delay (10-second friction + 5m/10m temporary pass)
        val mindfulSet = db.getMindfulPackageSet()
        if (pkg in mindfulSet && !prefs.hasActiveTempPass(pkg)) {
            triggerMindfulDelay(pkg)
            return
        }

        // 5. Chrome / Browser Website Blocker
        if (prefs.blockWebsitesEnabled && pkg in browserPackages) {
            val root = rootInActiveWindow
            if (root != null) {
                val url = extractBrowserUrl(root)
                if (!url.isNullOrBlank()) {
                    val lowerUrl = url.lowercase()
                    val blockedDomains = db.getActiveBlockedDomains()
                    val matched = blockedDomains.firstOrNull { lowerUrl.contains(it) }
                    if (matched != null) {
                        performGlobalAction(GLOBAL_ACTION_BACK)
                        triggerBlock(pkg, "Website Blocked: $matched")
                        return
                    }
                }
            }
        }

        // 6. YouTube Shorts & Instagram Reels Blocker (Regular lectures keep playing!)
        if (prefs.blockShortsEnabled && pkg == "com.google.android.youtube") {
            val root = rootInActiveWindow
            if (root != null && isYouTubeShortsOpen(root)) {
                blockShortFormContent()
                return
            }
        }

        if (prefs.blockReelsEnabled && pkg == "com.instagram.android") {
            val root = rootInActiveWindow
            if (root != null && isInstagramReelsOpen(root)) {
                blockShortFormContent()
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

    private fun triggerMindfulDelay(targetPkg: String) {
        val now = System.currentTimeMillis()
        if (now - lastMindfulTimestamp < 2500L) return
        lastMindfulTimestamp = now

        val intent = Intent(this, MindfulDelayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(MindfulDelayActivity.EXTRA_PACKAGE_NAME, targetPkg)
        }
        startActivity(intent)
    }

    private fun blockShortFormContent() {
        val now = System.currentTimeMillis()
        if (now - lastShortBlockTimestamp < 1200L) return
        lastShortBlockTimestamp = now

        db.incrementBlockedAttempt()
        performGlobalAction(GLOBAL_ACTION_BACK)
    }

    private fun extractBrowserUrl(root: AccessibilityNodeInfo): String? {
        for (id in AdultWebsiteBlocker.urlBarViewIds) {
            val nodes = root.findAccessibilityNodeInfosByViewId(id)
            if (!nodes.isNullOrEmpty()) {
                val txt = nodes[0].text?.toString()
                if (!txt.isNullOrBlank()) return txt
            }
        }
        return null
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
        val allText = StringBuilder()
        collectText(node, 0, allText)
        val lower = allText.toString().lowercase()

        // 1. Sirf Private DNS settings ko block karein (adult filter bypass rokne ke liye)
        if (lower.contains("private dns") ||
            lower.contains("प्राइवेट dns") ||
            lower.contains("निजी dns")
        ) {
            return true
        }

        // 2. Sirf tab block karein jab screen par "focuslock" ke saath dangerous action dikhe
        if (lower.contains("focuslock")) {
            val dangerWords = listOf(
                "force stop",
                "uninstall",
                "device admin",
                "use service",
                "accessibility",
                "बंद करें",
                "हटाएं",
                "अनइंस्टॉल"
            )
            return dangerWords.any { lower.contains(it) }
        }

        return false
    }

    private fun containsBoth(root: AccessibilityNodeInfo, first: String, anyOfSecond: List<String>): Boolean {
        val allText = StringBuilder()
        collectText(root, 0, allText)
        val lower = allText.toString().lowercase()
        return lower.contains(first) && anyOfSecond.any { lower.contains(it) }
    }

    private fun collectText(node: AccessibilityNodeInfo, depth: Int, sb: StringBuilder) {
        if (depth > 6) return
        node.text?.let { sb.append(it).append(' ') }
        node.contentDescription?.let { sb.append(it).append(' ') }
        for (i in 0 until node.childCount) {
            val child = node.getChild(i) ?: continue
            collectText(child, depth + 1, sb)
        }
    }

    override fun onInterrupt() {}
}
