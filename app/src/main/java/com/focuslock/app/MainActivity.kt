package com.focuslock.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.focuslock.app.data.FocusDatabaseHelper
import com.focuslock.app.data.FocusPrefs
import com.focuslock.app.data.FocusSchedule
import com.focuslock.app.data.InstalledAppInfo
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
                    icon = { Icon(Icons.Default.Schedule, contentDescription = "Schedule") },
                    label = { Text("Schedule") }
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
                2 -> SchedulesScreen(prefs, db)
                3 -> PermissionsSetupScreen(prefs)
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
    var strictMode by remember { mutableStateOf(prefs.strictModeEnabled) }
    var blockShorts by remember { mutableStateOf(prefs.blockShortsEnabled) }
    var blockReels by remember { mutableStateOf(prefs.blockReelsEnabled) }
    var todayStats by remember { mutableStateOf(db.getTodayStats()) }
    var streakDays by remember { mutableIntStateOf(db.getCurrentStreakDays()) }
    var showEmergencyDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            isActive = prefs.isFocusSessionActive()
            remainingSec = prefs.remainingSeconds()
            todayStats = db.getTodayStats()
            streakDays = db.getCurrentStreakDays()
            delay(1000L)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "FocusLock",
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = "Strict Distraction Blocker",
                fontSize = 14.sp,
                color = Color(0xFF94A3B8)
            )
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

        // Main Timer Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (isActive) {
                        val h = remainingSec / 3600
                        val m = (remainingSec % 3600) / 60
                        val s = remainingSec % 60
                        val timerText = if (h > 0) {
                            String.format("%02d:%02d:%02d", h, m, s)
                        } else {
                            String.format("%02d:%02d", m, s)
                        }
                        Text(
                            text = if (prefs.strictModeEnabled) "STRICT LOCK ACTIVE" else "FOCUS ACTIVE",
                            color = Color(0xFF38BDF8),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = timerText,
                            fontSize = 48.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(18.dp))
                        if (prefs.strictModeEnabled) {
                            OutlinedButton(
                                onClick = { showEmergencyDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Emergency Math Unlock")
                            }
                        } else {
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
                    } else {
                        Text(
                            text = "Deep Focus Timer चुनें",
                            color = Color(0xFFCBD5E1),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Strict Mode (Unbreakable)", fontWeight = FontWeight.Bold)
                                Text(
                                    "बीच में बंद नहीं होगा + Settings लॉक",
                                    fontSize = 12.sp,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                            Switch(
                                checked = strictMode,
                                onCheckedChange = {
                                    strictMode = it
                                    prefs.strictModeEnabled = it
                                }
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                if (!PermissionHelper.isAccessibilityEnabled(context)) {
                                    Toast.makeText(
                                        context,
                                        "पहले Setup टैब में Accessibility चालू करें",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    return@Button
                                }
                                prefs.startFocusSession(selectedMinutes, strictMode)
                                FocusMonitorService.start(context)
                                isActive = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Text(
                                text = "Start ${selectedMinutes}m Focus Lock",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }

        // Shorts & Reels Blocker Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "Short-Form Video Blocker",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                    Text(
                        text = "YouTube के लेक्चर चलते रहेंगे, सिर्फ़ Shorts/Reels ब्लॉक होंगे",
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8)
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Block YouTube Shorts")
                        Switch(
                            checked = blockShorts,
                            enabled = !(isActive && prefs.strictModeEnabled),
                            onCheckedChange = {
                                blockShorts = it
                                prefs.blockShortsEnabled = it
                            }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Block Instagram Reels")
                        Switch(
                            checked = blockReels,
                            enabled = !(isActive && prefs.strictModeEnabled),
                            onCheckedChange = {
                                blockReels = it
                                prefs.blockReelsEnabled = it
                            }
                        )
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
                    onValueChange = {
                        input = it
                        error = false
                    },
                    label = { Text("उत्तर लिखें") },
                    isError = error,
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(onClick = {
                if (input.trim().toIntOrNull() == expected) {
                    onUnlocked()
                } else {
                    error = true
                }
            }) {
                Text("Unlock")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AppsManagerScreen(prefs: FocusPrefs, db: FocusDatabaseHelper) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val strictLocked = prefs.isFocusSessionActive() && prefs.strictModeEnabled

    fun reloadApps() {
        val pm = context.packageManager
        val blockedSet = db.getBlockedPackageSet()
        val limits = db.getDailyLimitsMap()
        val usageMap = UsageStatsHelper.getTodayUsageMinutesMap(context)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(launcherIntent, 0)
        val list = resolved
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .mapNotNull { pkg ->
                runCatching {
                    val ai = pm.getApplicationInfo(pkg, 0)
                    val label = pm.getApplicationLabel(ai).toString()
                    InstalledAppInfo(
                        packageName = pkg,
                        appName = label,
                        isBlocked = pkg in blockedSet,
                        dailyLimitMinutes = limits[pkg] ?: 0,
                        todayUsageMinutes = usageMap[pkg] ?: 0
                    )
                }.getOrNull()
            }
            .sortedWith(compareByDescending<InstalledAppInfo> { it.isBlocked }.thenBy { it.appName.lowercase() })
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
        Text("Blocked Apps & Daily Limits", fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (strictLocked) {
            Text(
                "Strict Mode चालू है — अभी ब्लॉक्ड ऐप्स हटाए नहीं जा सकते।",
                color = Color(0xFFF59E0B),
                fontSize = 12.sp
            )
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
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(filtered, key = { it.packageName }) { app ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(app.appName, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                    Text(
                                        "आज का उपयोग: ${app.todayUsageMinutes}m • लिमिट: ${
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
                                        db.setAppRule(app.packageName, app.appName, checked, app.dailyLimitMinutes)
                                        reloadApps()
                                    }
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(0, 15, 30, 60).forEach { limit ->
                                    FilterChip(
                                        selected = app.dailyLimitMinutes == limit,
                                        enabled = !strictLocked,
                                        onClick = {
                                            db.setAppRule(app.packageName, app.appName, app.isBlocked, limit)
                                            reloadApps()
                                        },
                                        label = { Text(if (limit == 0) "No Limit" else "${limit}m/d", fontSize = 11.sp) }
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
fun SchedulesScreen(prefs: FocusPrefs, db: FocusDatabaseHelper) {
    var schedules by remember { mutableStateOf(db.getSchedules()) }
    var showAddDialog by remember { mutableStateOf(false) }
    val strictLocked = prefs.isFocusSessionActive() && prefs.strictModeEnabled

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Auto Study Schedules", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Button(onClick = { showAddDialog = true }) {
                Text("+ Add")
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(schedules, key = { it.id }) { s ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF131B31)),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text(
                                String.format(
                                    "%02d:%02d — %02d:%02d",
                                    s.startHour, s.startMinute, s.endHour, s.endMinute
                                ),
                                color = Color(0xFF38BDF8),
                                fontSize = 14.sp
                            )
                        }
                        Switch(
                            checked = s.enabled,
                            enabled = !(strictLocked && s.enabled),
                            onCheckedChange = { enabled ->
                                db.toggleSchedule(s.id, enabled)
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
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("JEE Study Slot") }
        var startH by remember { mutableStateOf("09") }
        var endH by remember { mutableStateOf("12") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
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
                    showAddDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
fun PermissionsSetupScreen(prefs: FocusPrefs) {
    val context = LocalContext.current
    var accessOk by remember { mutableStateOf(PermissionHelper.isAccessibilityEnabled(context)) }
    var usageOk by remember { mutableStateOf(PermissionHelper.isUsageStatsGranted(context)) }
    var overlayOk by remember { mutableStateOf(PermissionHelper.isOverlayGranted(context)) }
    var adminOk by remember { mutableStateOf(PermissionHelper.isDeviceAdminActive(context)) }
    var batteryOk by remember { mutableStateOf(PermissionHelper.isBatteryOptimizationIgnored(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            accessOk = PermissionHelper.isAccessibilityEnabled(context)
            usageOk = PermissionHelper.isUsageStatsGranted(context)
            overlayOk = PermissionHelper.isOverlayGranted(context)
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
            Text("Permissions & Vivo Setup", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(
                "Strict Mode सही से चलने के लिए नीचे की सभी सेटिंग चालू करें:",
                fontSize = 13.sp,
                color = Color(0xFF94A3B8)
            )
        }

        item {
            PermissionRow(
                title = "1. Accessibility Service (सबसे ज़रूरी)",
                subtitle = "ऐप्स, Shorts/Reels और Settings ब्लॉक करने के लिए",
                granted = accessOk,
                onClick = { PermissionHelper.openAccessibilitySettings(context) }
            )
        }
        item {
            PermissionRow(
                title = "2. Usage Access",
                subtitle = "Daily App Limits और स्क्रीन टाइम ट्रैक करने के लिए",
                granted = usageOk,
                onClick = { PermissionHelper.openUsageStatsSettings(context) }
            )
        }
        item {
            PermissionRow(
                title = "3. Display Over Other Apps",
                subtitle = "तुरंत फुल-स्क्रीन ब्लॉक स्क्रीन दिखाने के लिए",
                granted = overlayOk,
                onClick = { PermissionHelper.openOverlaySettings(context) }
            )
        }
        item {
            PermissionRow(
                title = "4. Device Admin (Anti-Uninstall)",
                subtitle = "Strict Mode में ऐप को Uninstall होने से रोकने के लिए",
                granted = adminOk,
                onClick = { PermissionHelper.openDeviceAdminActivation(context) }
            )
        }
        item {
            PermissionRow(
                title = "5. Battery Unrestricted (Vivo ज़रूरी)",
                subtitle = "बैकग्राउंड में FocusLock को बंद होने से बचाएँ",
                granted = batteryOk,
                onClick = { PermissionHelper.openBatteryOptimizationSettings(context) }
            )
        }
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B)),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Vivo / Funtouch OS टिप्स:", fontWeight = FontWeight.Bold, color = Color(0xFF38BDF8))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "• Settings > Apps > FocusLock > Battery > Unrestricted चुनें।\n" +
                            "• Settings > Apps > FocusLock > Autostart चालू करें।\n" +
                            "• Recent Apps में FocusLock को नीचे खींचकर Lock कर दें।",
                        fontSize = 13.sp,
                        color = Color(0xFFE2E8F0)
                    )
                }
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
            ) {
                Text(if (granted) "Active" else "Enable")
            }
        }
    }
}
