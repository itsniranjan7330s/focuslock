package com.focuslock.app.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.focuslock.app.data.FocusDatabaseHelper
import com.focuslock.app.data.FocusPrefs
import com.focuslock.app.ui.BlockOverlayActivity
import com.focuslock.app.ui.MindfulDelayActivity
import com.focuslock.app.util.UsageStatsHelper

class FocusBlockerAccessibilityService : AccessibilityService() {

    private lateinit var prefs: FocusPrefs
    private lateinit var db: FocusDatabaseHelper
    private var lastBlockTimestamp = 0L
    private var lastShortBlockTimestamp = 0L
    private var lastMindfulTimestamp = 0L
    private var lastForegroundPkg: String? = null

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

    private val browserPackages = setOf(
        "com.android.chrome",
        "com.brave.browser",
        "org.mozilla.firefox",
        "com.microsoft.emmx",
        "com.vivo.browser",
        "com.opera.browser"
    )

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
        "dns",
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

        val isSessionActive = prefs.isActivelyBlockingSession()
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

        // 3b. App-Open Launch Count Limit (Counts real app switches)
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && pkg != lastForegroundPkg) {
            lastForegroundPkg = pkg
            val maxOpensMap = db.getMaxOpensMap()
            val maxOpens = maxOpensMap[pkg]
            if (maxOpens != null && maxOpens > 0) {
                val count = db.incrementAndGetAppOpensToday(pkg)
                if (count > maxOpens) {
                    triggerBlock(pkg, "Daily Open Limit Reached ($maxOpens/$maxOpens opens)")
                    return
                }
            }
        }

        // 4. Mindful Delay (10-second friction + 5m/10m temporary pass)
        val mindfulSet = db.getMindfulPackageSet()
        if (pkg in mindfulSet && !prefs.hasActiveTempPass(pkg)) {
            triggerMindfulDelay(pkg)
            return
        }

        // 5. Browser Safe Content, Incognito & Website Blocker
        if (pkg in browserPackages) {
            val root = rootInActiveWindow
            if (root != null) {
                // 5a. Block Incognito / Private Browsing
                if (prefs.blockIncognitoEnabled && isIncognitoOpen(root)) {
                    performGlobalAction(GLOBAL_ACTION_BACK)
                    triggerBlock(pkg, "Incognito Mode Blocked")
                    return
                }

                val url = extractBrowserUrl(root)
                if (!url.isNullOrBlank()) {
                    val lowerUrl = url.lowercase()

                    // 5b. Blocked Websites
                    if (prefs.blockWebsitesEnabled) {
                        val blockedDomains = db.getActiveBlockedDomains()
                        val matchedDomain = blockedDomains.firstOrNull { lowerUrl.contains(it) }
                        if (matchedDomain != null) {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            triggerBlock(pkg, "Website Blocked: $matchedDomain")
                            return
                        }
                    }

                    // 5c. Bad Content / Betting / Custom Keyword Blocker
                    if (prefs.blockBadContentEnabled) {
                        val keywords = db.getActiveBlockedKeywords()
                        val matchedKw = keywords.firstOrNull { lowerUrl.contains(it) }
                        if (matchedKw != null) {
                            performGlobalAction(GLOBAL_ACTION_BACK)
                            triggerBlock(pkg, "Unsafe Content Blocked")
                            return
                        }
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


    private fun isIncognitoOpen(root: AccessibilityNodeInfo): Boolean {
        val sb = StringBuilder()
        collectText(root, 0, sb)
        val lower = sb.toString().lowercase()
        return lower.contains("you've gone incognito") ||
            lower.contains("incognito tab") ||
            lower.contains("private browsing") ||
            lower.contains("close all incognito")
    }

    private fun extractBrowserUrl(root: AccessibilityNodeInfo): String? {
        val urlBarIds = listOf(
            "com.android.chrome:id/url_bar",
            "com.brave.browser:id/url_bar",
            "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
            "com.microsoft.emmx:id/url_bar",
            "com.vivo.browser:id/url_bar",
            "com.opera.browser:id/url_field"
        )
        for (id in urlBarIds) {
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
