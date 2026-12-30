package com.focuslock.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.focuslock.app.data.*
import com.focuslock.app.service.FocusMonitorService
import com.focuslock.app.util.PermissionHelper
import com.focuslock.app.util.UsageStatsHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.random.Random

class MainActivity : ComponentActivity() {

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        val prefs = FocusPrefs(this)
        val db = FocusDatabaseHelper(this)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    background = Color(0xFF0B1020),
                    surface = Color(0xFF131B31),
                    onPrimary = Color(0xFF090E1A),
                    onBackground = Color(0xFFF8FAFC),
                    onSurface = Color(0xFFF8FAFC)
                )
            ) {
                FocusLockApp(prefs = prefs, db = db)
            }
        }
    }
}

@Composable
fun FocusLockApp(prefs: FocusPrefs, db: FocusDatabaseHelper) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = Color(0xFF0B1020),
        bottomBar = {
            NavigationBar(containerColor = Color(0xFF11182C)) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Timer, contentDescription = "Focus") },
                    label = { Text("Focus") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Apps, contentDescription = "Apps") },
                    label = { Text("Apps") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.Schedule, contentDescription = "Rules") },
                    label = { Text("Rules") }
                )
                NavigationBarItem(
                    selected = selectedTab == 3,
                    onClick = { selectedTab = 3 },
                    icon = { Icon(Icons.Default.Shield, contentDescription = "Setup") },
                    label = { Text("Setup") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                0 -> FocusHomeScreen(prefs, db)
                1 -> AppsManagerScreen(prefs, db)
                2 -> RulesAndWebScreen(prefs, db)
                3 -> PermissionsAndGoalScreen(prefs)
            }
        }
    }
}

@Composable
fun FocusHomeScreen(prefs: FocusPrefs, db: FocusDatabaseHelper) {
    val context = LocalContext.current
    var isActive by remember { mutableStateOf(prefs.isFocusSessionActive()) }
    var remainingSec by remember { mutableLongStateOf(prefs.remainingSeconds()) }
    var selectedMinutes by remember { mutableIntStateOf(50) }
    var selectedMode by remember { mutableStateOf(prefs.lockMode) }
    var selectedSubject by remember { mutableStateOf(prefs.activeSubject) }
    var usePomodoro by remember { mutableStateOf(false) }
    var isBreakPhase by remember { mutableStateOf(prefs.isBreakPhase) }
    var subjectStats by remember { mutableStateOf(db.getSubjectStatsLast7Days()) }
    var recentLogs by remember { mutableStateOf(db.getRecentSessionLogs(5)) }
    var blockShorts by remember { mutableStateOf(prefs.blockShortsEnabled) }
    var blockReels by remember { mutableStateOf(prefs.blockReelsEnabled) }
    var blockWeb by remember { mutableStateOf(prefs.blockWebsitesEnabled) }
    var blockNotifs by remember { mutableStateOf(prefs.blockNotificationsEnabled) }
    var blockBadContent by remember { mutableStateOf(prefs.blockBadContentEnabled) }
    var blockIncognito by remember { mutableStateOf(prefs.blockIncognitoEnabled) }
    var todayStats by remember { mutableStateOf(db.getTodayStats()) }
    var weeklyStats by remember { mutableStateOf(db.getLast7DaysStats()) }
    var streakDays by remember { mutableIntStateOf(db.getCurrentStreakDays()) }
    var showEmergencyDialog by remember { mutableStateOf(false) }

    val isLocked = isActive && (prefs.lockMode == LockMode.STRICT || prefs.lockMode == LockMode.IRON)

    LaunchedEffect(Unit) {
        while (true) {
            isActive = prefs.isFocusSessionActive()
            remainingSec = prefs.remainingSeconds()
            todayStats = db.getTodayStats()
            weeklyStats = db.getLast7DaysStats()
            streakDays = db.getCurrentStreakDays()
            isBreakPhase = prefs.isBreakPhase
            subjectStats = db.getSubjectStatsLast7Days()
            recentLogs = db.getRecentSessionLogs(5)
            delay(1000L)
        }
    }

    fun startSession(mins: Int, mode: LockMode, profileName: String, pomo: Boolean = false) {
        if (!PermissionHelper.isAccessibilityEnabled(context)) {
            Toast.makeText(context, "पहले Setup टैब में Accessibility चालू करें", Toast.LENGTH_LONG).show()
            return
        }
        prefs.startFocusSession(
            minutes = mins,
            mode = mode,
            profileName = profileName,
            subject = selectedSubject,
            usePomodoro = pomo,
            breakMinutes = 10,
            cycles = if (pomo) 3 else 1
        )
        FocusMonitorService.start(context)
        isActive = true
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("FocusLock", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    val daysLeft = prefs.daysLeftUntilTarget()
                    Text(
                        text = if (daysLeft != null) "${prefs.customGoalTitle} • $daysLeft दिन बाकी" else prefs.customGoalTitle,
                        fontSize = 12.sp,
                        color = Color(0xFFF59E0B),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Stats Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatCard("Focus Today", "${todayStats.focusMinutes}m", Modifier.weight(1f))
                StatCard("Blocked", "${todayStats.blockedAttempts}", Modifier.weight(1f))
                StatCard("Streak", "${streakDays}d", Modifier.weight(1f))
            }
        }

        // Daily Study Goal Progress
        item {
            val goalMin = prefs.dailyGoalMinutes.coerceAtLeast(30)
            val progress = (todayStats.focusMinutes.toFloat() / goalMin.toFloat()).coerceIn(0f, 1f)
            val pct = (progress * 100).toInt()
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Daily Study Goal", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text("${todayStats.focusMinutes} / ${goalMin}m ($pct%)", color = Color(0xFF38BDF8), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = Color(0xFF10B981),
                        trackColor = Color(0xFF1E293B)
                    )
                }
            }
        }

        // 1-Tap Study Profiles (Only when idle)
        if (!isActive) {
            item {
                Text("1-Tap Study Profiles", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color(0xFFCBD5E1))
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ProfileQuickCard("Deep Study", "90m • Strict", Color(0xFF0EA5E9), Modifier.weight(1f)) {
                        startSession(90, LockMode.STRICT, "Deep Study")
                    }
                    ProfileQuickCard("Mock Test", "180m • Iron", Color(0xFFEF4444), Modifier.weight(1f)) {
                        startSession(180, LockMode.IRON, "Mock Test")
                    }
                    ProfileQuickCard("Night Lock", "60m • Iron", Color(0xFF8B5CF6), Modifier.weight(1f)) {
                        startSession(60, LockMode.IRON, "Night Sleep Lock")
                    }
                }
            }
        }

        // Main Timer Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isActive) {
                        val h = remainingSec / 3600
                        val m = (remainingSec % 3600) / 60
                        val s = remainingSec % 60
                        val timerText = if (h > 0) String.format("%02d:%02d:%02d", h, m, s)
                        else String.format("%02d:%02d", m, s)

                        Text(
                            text = if (isBreakPhase) "POMODORO BREAK (AUTO-RELOCK)" else "${prefs.activeSubject.uppercase()} • ${prefs.lockMode.title.uppercase()}",
                            color = if (prefs.lockMode == LockMode.IRON) Color(0xFFEF4444) else Color(0xFF38BDF8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(timerText, fontSize = 48.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Spacer(Modifier.height(16.dp))

                        when (prefs.lockMode) {
                            LockMode.IRON -> {
                                Text(
                                    "Iron Lock सक्रिय है — टाइमर पूरा होने से पहले बंद नहीं होगा।",
                                    color = Color(0xFFF59E0B),
                                    fontSize = 12.sp
                                )
                            }
                            LockMode.STRICT -> {
                                OutlinedButton(
                                    onClick = { showEmergencyDialog = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Emergency Math Unlock")
                                }
                            }
                            LockMode.NORMAL -> {
                                Button(
                                    onClick = {
                                        prefs.stopFocusSession()
                                        FocusMonitorService.stop(context)
                                        isActive = false
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Stop Session", color = Color.White)
                                }
                            }
                        }
                    } else {
                        Text("Custom Focus Timer", color = Color(0xFFCBD5E1), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(25, 50, 90, 120).forEach { mins ->
                                FilterChip(
                                    selected = selectedMinutes == mins,
                                    onClick = { selectedMinutes = mins },
                                    label = { Text("${mins}m") },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LockMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = selectedMode == mode,
                                    onClick = { selectedMode = mode },
                                    label = { Text(mode.title, fontSize = 12.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Text(selectedMode.subtitle, fontSize = 12.sp, color = Color(0xFF94A3B8))
                        Text("Subject चुनें", color = Color(0xFF94A3B8), fontSize = 12.sp)
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf("Physics", "Chem", "Maths", "Coding").forEach { subj ->
                                FilterChip(
                                    selected = selectedSubject == subj,
                                    onClick = { selectedSubject = subj; prefs.activeSubject = subj },
                                    label = { Text(subj, fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Pomodoro Auto-Loop", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text("3 Cycles: ${selectedMinutes}m Study + 10m Break", fontSize = 11.sp, color = Color(0xFF94A3B8))
                            }
                            Switch(checked = usePomodoro, onCheckedChange = { usePomodoro = it })
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { startSession(selectedMinutes, selectedMode, if (usePomodoro) "Pomodoro Loop" else "Custom Focus", usePomodoro) },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text("Start ${selectedMinutes}m (${selectedMode.title})", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        }
                    }
                }
            }
        }

        // 7-Day Weekly Focus Chart
        item {
            WeeklyFocusChartCard(weeklyStats)
        }

        // Subject-Wise Breakdown (Last 7 Days)
        if (subjectStats.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Subject-Wise Study (7 दिन)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        val maxSub = subjectStats.maxOf { it.totalMinutes }.coerceAtLeast(1)
                        subjectStats.forEach { st ->
                            Column {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(st.subject, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${st.totalMinutes} min", fontSize = 13.sp, color = Color(0xFF38BDF8))
                                }
                                Spacer(Modifier.height(4.dp))
                                LinearProgressIndicator(
                                    progress = { (st.totalMinutes.toFloat() / maxSub.toFloat()).coerceIn(0.05f, 1f) },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                                    color = Color(0xFF38BDF8),
                                    trackColor = Color(0xFF1E293B)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Recent Completed Sessions Log
        if (recentLogs.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Recent Study Sessions", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        recentLogs.forEach { log ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${log.subject} • ${log.durationMinutes}m (${log.modeTitle})", fontSize = 13.sp)
                                Text(log.timeLabel, fontSize = 12.sp, color = Color(0xFF94A3B8))
                            }
                        }
                    }
                }
            }
        }

        // Smart Controls Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Smart Distraction Shields", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    ToggleRow("Block YouTube Shorts", blockShorts, !isLocked) {
                        blockShorts = it; prefs.blockShortsEnabled = it
                    }
                    ToggleRow("Block Instagram Reels", blockReels, !isLocked) {
                        blockReels = it; prefs.blockReelsEnabled = it
                    }
                    ToggleRow("Chrome Website Blocker", blockWeb, !isLocked) {
                        blockWeb = it; prefs.blockWebsitesEnabled = it
                    }
                    ToggleRow("Hide Distracting Notifications", blockNotifs, !isLocked) {
                        blockNotifs = it; prefs.blockNotificationsEnabled = it
                    }
                    ToggleRow("Block Bad Content & Betting", blockBadContent, !isLocked) {
                        blockBadContent = it; prefs.blockBadContentEnabled = it
                    }
                    ToggleRow("Block Browser Incognito Mode", blockIncognito, !isLocked) {
                        blockIncognito = it; prefs.blockIncognitoEnabled = it
                    }
                }
            }
        }
    }

    if (showEmergencyDialog) {
        EmergencyMathUnlockDialog(
            onDismiss = { showEmergencyDialog = false },
            onUnlocked = {
                prefs.stopFocusSession()
                FocusMonitorService.stop(context)
                isActive = false
                showEmergencyDialog = false
                Toast.makeText(context, "Focus Session Unlocked", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@Composable
fun ProfileQuickCard(
    title: String,
    subtitle: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(accent)
            )
            Spacer(Modifier.height(6.dp))
            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
            Text(subtitle, fontSize = 11.sp, color = Color(0xFF94A3B8))
        }
    }
}

@Composable
fun WeeklyFocusChartCard(stats: List<DailyStats>) {
    val maxMin = (stats.maxOfOrNull { it.focusMinutes } ?: 60).coerceAtLeast(30)
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("7-Day Focus Graph (मिनट)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.Bottom
            ) {
                stats.forEach { day ->
                    val frac = (day.focusMinutes.toFloat() / maxMin.toFloat()).coerceIn(0.06f, 1f)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Text("${day.focusMinutes}", fontSize = 10.sp, color = Color(0xFF94A3B8))
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .width(22.dp)
                                .fillMaxHeight(frac * 0.72f)
                                .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                .background(if (day.focusMinutes > 0) Color(0xFF38BDF8) else Color(0xFF1E293B))
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(day.dayLabel, fontSize = 11.sp, color = Color(0xFFCBD5E1))
                    }
                }
            }
        }
    }
}

@Composable
fun ToggleRow(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 14.sp)
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}

@Composable
fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF38BDF8))
            Text(label, fontSize = 12.sp, color = Color(0xFF94A3B8))
        }
    }
}

@Composable
fun EmergencyMathUnlockDialog(onDismiss: () -> Unit, onUnlocked: () -> Unit) {
    val a = remember { Random.nextInt(14, 39) }
    val b = remember { Random.nextInt(12, 29) }
    val c = remember { Random.nextInt(15, 65) }
    val expected = a * b + c
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Emergency Unlock Challenge") },
        text = {
            Column {
                Text("Strict Mode तोड़ने के लिए सही उत्तर हल करें:")
                Spacer(Modifier.height(10.dp))
                Text("$a × $b + $c = ?", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; error = false },
                    label = { Text("उत्तर लिखें") },
                    isError = error,
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (input.trim().toIntOrNull() == expected) onUnlocked() else error = true
            }) { Text("Unlock") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AppsManagerScreen(prefs: FocusPrefs, db: FocusDatabaseHelper) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var iconCache by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    var loading by remember { mutableStateOf(true) }
    val strictLocked = prefs.isStrictOrIronActive()

    fun reloadApps() {
        val pm = context.packageManager
        val blockedSet = db.getBlockedPackageSet()
        val mindfulSet = db.getMindfulPackageSet()
        val limits = db.getDailyLimitsMap()
        val maxOpensMap = db.getMaxOpensMap()
        val todayOpensMap = db.getTodayOpensMap()
        val usageMap = UsageStatsHelper.getTodayUsageMinutesMap(context)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(launcherIntent, 0)
        val icons = mutableMapOf<String, ImageBitmap>()
        val list = resolved
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pkg ->
                runCatching {
                    val ai = pm.getApplicationInfo(pkg, 0)
                    val label = pm.getApplicationLabel(ai).toString()
                    runCatching {
                        icons[pkg] = pm.getApplicationIcon(pkg).toBitmap(64, 64).asImageBitmap()
                    }
                    InstalledAppInfo(
                        packageName = pkg,
                        appName = label,
                        isBlocked = pkg in blockedSet,
                        mindfulDelay = pkg in mindfulSet,
                        dailyLimitMinutes = limits[pkg] ?: 0,
                        maxDailyOpens = maxOpensMap[pkg] ?: 0,
                        todayUsageMinutes = usageMap[pkg] ?: 0,
                        todayOpens = todayOpensMap[pkg] ?: 0
                    )
                }.getOrNull()
            }
            .sortedWith(
                compareByDescending<InstalledAppInfo> { it.isBlocked }
                    .thenByDescending { it.mindfulDelay }
                    .thenBy { it.appName.lowercase() }
            )
        iconCache = icons
        apps = list
        loading = false
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { reloadApps() }
    }

    val filtered = apps.filter {
        searchQuery.isBlank() || it.appName.contains(searchQuery, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Text("Apps, Mindful Delay & Limits", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        if (strictLocked) {
            Text("Strict/Iron Mode चालू है — ब्लॉक्ड ऐप्स अभी हटाए नहीं जा सकते।", color = Color(0xFFF59E0B), fontSize = 12.sp)
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = { Text("ऐप खोजें (Instagram, YouTube...)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        if (loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.packageName }) { app ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val bmp = iconCache[app.packageName]
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp,
                                        contentDescription = app.appName,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.appName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(
                                        "आज: ${app.todayUsageMinutes}m (${app.todayOpens}x open) • लिमिट: ${
                                            if (app.dailyLimitMinutes > 0) "${app.dailyLimitMinutes}m" else "None"
                                        }",
                                        fontSize = 12.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                                Switch(
                                    checked = app.isBlocked,
                                    enabled = !(strictLocked && app.isBlocked),
                                    onCheckedChange = { checked ->
                                        db.setAppRule(app.packageName, app.appName, checked, app.mindfulDelay, app.dailyLimitMinutes, app.maxDailyOpens)
                                        reloadApps()
                                    }
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = app.mindfulDelay,
                                    enabled = !strictLocked,
                                    onClick = {
                                        db.setAppRule(app.packageName, app.appName, app.isBlocked, !app.mindfulDelay, app.dailyLimitMinutes, app.maxDailyOpens)
                                        reloadApps()
                                    },
                                    label = { Text("10s Delay", fontSize = 11.sp) }
                                )
                                listOf(0, 15, 30, 60).forEach { limit ->
                                    FilterChip(
                                        selected = app.dailyLimitMinutes == limit,
                                        enabled = !strictLocked,
                                        onClick = {
                                            db.setAppRule(app.packageName, app.appName, app.isBlocked, app.mindfulDelay, limit, app.maxDailyOpens)
                                            reloadApps()
                                        },
                                        label = { Text(if (limit == 0) "∞" else "${limit}m", fontSize = 11.sp) }
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("Opens:", fontSize = 11.sp, color = Color(0xFF94A3B8))
                                listOf(0, 3, 5, 10).forEach { cap ->
                                    FilterChip(
                                        selected = app.maxDailyOpens == cap,
                                        enabled = !strictLocked,
                                        onClick = {
                                            db.setAppRule(app.packageName, app.appName, app.isBlocked, app.mindfulDelay, app.dailyLimitMinutes, cap)
                                            reloadApps()
                                        },
                                        label = { Text(if (cap == 0) "∞" else "${cap}x", fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RulesAndWebScreen(prefs: FocusPrefs, db: FocusDatabaseHelper) {
    var schedules by remember { mutableStateOf(db.getSchedules()) }
    var websites by remember { mutableStateOf(db.getBlockedWebsites()) }
    var showAddSchedule by remember { mutableStateOf(false) }
    var newDomain by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf(db.getBlockedKeywords()) }
    var newKeyword by remember { mutableStateOf("") }
    val strictLocked = prefs.isStrictOrIronActive()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto Study Schedules", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Button(onClick = { showAddSchedule = true }) { Text("+ Add") }
            }
        }

        items(schedules, key = { it.id }) { s ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text(
                            String.format("%02d:%02d — %02d:%02d", s.startHour, s.startMinute, s.endHour, s.endMinute),
                            color = Color(0xFF38BDF8),
                            fontSize = 13.sp
                        )
                    }
                    Switch(
                        checked = s.enabled,
                        enabled = !(strictLocked && s.enabled),
                        onCheckedChange = {
                            db.toggleSchedule(s.id, it)
                            schedules = db.getSchedules()
                        }
                    )
                    if (!strictLocked) {
                        IconButton(onClick = {
                            db.deleteSchedule(s.id)
                            schedules = db.getSchedules()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444))
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(6.dp))
            Text("Chrome Website Blocker", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newDomain,
                    onValueChange = { newDomain = it },
                    placeholder = { Text("जैसे: instagram.com") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    if (newDomain.isNotBlank()) {
                        db.addBlockedWebsite(newDomain)
                        newDomain = ""
                        websites = db.getBlockedWebsites()
                    }
                }) { Text("Add") }
            }
        }

        items(websites, key = { it.first }) { (domain, enabled) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(domain, modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Switch(
                        checked = enabled,
                        enabled = !(strictLocked && enabled),
                        onCheckedChange = {
                            db.toggleBlockedWebsite(domain, it)
                            websites = db.getBlockedWebsites()
                        }
                    )
                    if (!strictLocked) {
                        IconButton(onClick = {
                            db.deleteBlockedWebsite(domain)
                            websites = db.getBlockedWebsites()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color(0xFFEF4444))
                        }
                    }
                }
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            Text("Bad Content & Keyword Filter", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Text(
                "ब्राउज़र में इन शब्दों से जुड़े पेज या सर्च तुरंत ब्लॉक होंगे:",
                fontSize = 12.sp,
                color = Color(0xFF94A3B8)
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newKeyword,
                    onValueChange = { newKeyword = it },
                    placeholder = { Text("कोई भी शब्द जोड़ें...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Button(onClick = {
                    if (newKeyword.isNotBlank()) {
                        db.addBlockedKeyword(newKeyword)
                        newKeyword = ""
                        keywords = db.getBlockedKeywords()
                    }
                }) { Text("Add") }
            }
        }

        items(keywords, key = { "kw_${it.first}" }) { (kw, enabled) ->
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(kw, modifier = Modifier.weight(1f), fontSize = 14.sp)
                    Switch(
                        checked = enabled,
                        enabled = !(strictLocked && enabled),
                        onCheckedChange = {
                            db.toggleBlockedKeyword(kw, it)
                            keywords = db.getBlockedKeywords()
                        }
                    )
                    if (!strictLocked) {
                        IconButton(onClick = {
                            db.deleteBlockedKeyword(kw)
                            keywords = db.getBlockedKeywords()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color(0xFFEF4444))
                        }
                    }
                }
            }
        }
    }

    if (showAddSchedule) {
        var name by remember { mutableStateOf("JEE Study Slot") }
        var startH by remember { mutableStateOf("09") }
        var endH by remember { mutableStateOf("12") }
        AlertDialog(
            onDismissRequest = { showAddSchedule = false },
            title = { Text("नया शेड्यूल जोड़ें") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("नाम") })
                    OutlinedTextField(value = startH, onValueChange = { startH = it }, label = { Text("Start Hour (0-23)") })
                    OutlinedTextField(value = endH, onValueChange = { endH = it }, label = { Text("End Hour (0-23)") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    val sh = startH.toIntOrNull()?.coerceIn(0, 23) ?: 9
                    val eh = endH.toIntOrNull()?.coerceIn(0, 23) ?: 12
                    db.addSchedule(FocusSchedule(name = name.ifBlank { "Study" }, startHour = sh, startMinute = 0, endHour = eh, endMinute = 0, enabled = true))
                    schedules = db.getSchedules()
                    showAddSchedule = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddSchedule = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun PermissionsAndGoalScreen(prefs: FocusPrefs) {
    val context = LocalContext.current
    var accessOk by remember { mutableStateOf(PermissionHelper.isAccessibilityEnabled(context)) }
    var usageOk by remember { mutableStateOf(PermissionHelper.isUsageStatsGranted(context)) }
    var overlayOk by remember { mutableStateOf(PermissionHelper.isOverlayGranted(context)) }
    var notifOk by remember { mutableStateOf(PermissionHelper.isNotificationListenerGranted(context)) }
    var adminOk by remember { mutableStateOf(PermissionHelper.isDeviceAdminActive(context)) }
    var batteryOk by remember { mutableStateOf(PermissionHelper.isBatteryOptimizationIgnored(context)) }
    var alwaysGuard by remember { mutableStateOf(prefs.alwaysOnAntiUninstall) }
    var goalText by remember { mutableStateOf(prefs.customGoalTitle) }
    var targetDate by remember { mutableStateOf(prefs.targetDateIso) }

    LaunchedEffect(Unit) {
        while (true) {
            accessOk = PermissionHelper.isAccessibilityEnabled(context)
            usageOk = PermissionHelper.isUsageStatsGranted(context)
            overlayOk = PermissionHelper.isOverlayGranted(context)
            notifOk = PermissionHelper.isNotificationListenerGranted(context)
            adminOk = PermissionHelper.isDeviceAdminActive(context)
            batteryOk = PermissionHelper.isBatteryOptimizationIgnored(context)
            delay(1500L)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Custom Goal & Lock Screen", fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = goalText,
                        onValueChange = { goalText = it },
                        label = { Text("आपका लक्ष्य (Lock Screen पर दिखेगा)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetDate,
                        onValueChange = { targetDate = it },
                        label = { Text("Target Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            prefs.customGoalTitle = goalText.ifBlank { "Stay Focused" }
                            prefs.targetDateIso = targetDate.trim()
                            Toast.makeText(context, "Goal Saved!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Save Goal") }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("24×7 Super Anti-Uninstall Guard", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        Text(
                            "Device Admin के बिना भी Vivo पर Uninstall/Settings ब्लॉक रखेगा",
                            fontSize = 12.sp,
                            color = Color(0xFF94A3B8)
                        )
                    }
                    Switch(
                        checked = alwaysGuard,
                        enabled = !prefs.isStrictOrIronActive(),
                        onCheckedChange = {
                            alwaysGuard = it
                            prefs.alwaysOnAntiUninstall = it
                        }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF16223C)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "System-Level Bad Content Shield (Private DNS)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color(0xFF38BDF8)
                    )
                    Text(
                        "सभी Adult, Malware और Unsafe साइटों को हर ब्राउज़र व ऐप में 100% ब्लॉक करने के लिए Private DNS में नीचे का एड्रेस सेव करें:",
                        fontSize = 12.sp,
                        color = Color(0xFFCBD5E1)
                    )
                    Text(
                        "family.cloudflare-dns.com",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp,
                        color = Color(0xFF10B981)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("DNS", "family.cloudflare-dns.com"))
                                Toast.makeText(context, "Copied! अब DNS Settings में पेस्ट करें", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text("Copy DNS") }
                        Button(
                            onClick = { PermissionHelper.openPrivateDnsSettings(context) },
                            modifier = Modifier.weight(1f)
                        ) { Text("Open DNS") }
                    }
                }
            }
        }

        item {
            Text("Permissions (Vivo Setup)", fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }

        item {
            PermissionRow("1. Accessibility Service (सबसे ज़रूरी)", "Apps, Shorts, Chrome, Anti-Uninstall", accessOk) {
                PermissionHelper.openAccessibilitySettings(context)
            }
        }
        item {
            PermissionRow("2. Usage Access", "Daily Limits और Screen Time", usageOk) {
                PermissionHelper.openUsageStatsSettings(context)
            }
        }
        item {
            PermissionRow("3. Display Over Other Apps", "Full-Screen Lock & 10s Mindful Delay", overlayOk) {
                PermissionHelper.openOverlaySettings(context)
            }
        }
        item {
            PermissionRow("4. Notification Access", "Focus के दौरान Distracting Notifications छिपाएँ", notifOk) {
                PermissionHelper.openNotificationListenerSettings(context)
            }
        }
        item {
            PermissionRow("5. Battery Unrestricted (Vivo)", "बैकग्राउंड में बंद होने से रोकें", batteryOk) {
                PermissionHelper.openBatteryOptimizationSettings(context)
            }
        }
        item {
            PermissionRow("6. Device Admin (Optional)", "Extra Anti-Uninstall सुरक्षा", adminOk) {
                PermissionHelper.openDeviceAdminActivation(context)
            }
        }
    }
}

@Composable
fun PermissionRow(title: String, subtitle: String, granted: Boolean, onClick: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
        shape = RoundedCornerShape(14.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Text(subtitle, fontSize = 12.sp, color = Color(0xFF94A3B8))
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (granted) Color(0xFF10B981) else Color(0xFF38BDF8)
                )
            ) { Text(if (granted) "Active" else "Enable") }
        }
    }
}
