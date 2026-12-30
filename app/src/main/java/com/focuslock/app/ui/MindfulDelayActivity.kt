package com.focuslock.app.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focuslock.app.data.FocusPrefs
import kotlinx.coroutines.delay

class MindfulDelayActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val targetPkg = intent.getStringExtra(EXTRA_PACKAGE_NAME) ?: ""
        val appLabel = runCatching {
            val ai = packageManager.getApplicationInfo(targetPkg, 0)
            packageManager.getApplicationLabel(ai).toString()
        }.getOrDefault(targetPkg)

        val prefs = FocusPrefs(this)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })

        setContent {
            var countdown by remember { mutableIntStateOf(10) }
            LaunchedEffect(Unit) {
                while (countdown > 0) {
                    delay(1000L)
                    countdown--
                }
            }

            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color(0xFF0A1124)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "एक गहरी साँस लें...",
                        color = Color(0xFF38BDF8),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "क्या सच में अभी $appLabel खोलना ज़रूरी है?",
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(24.dp))

                    if (countdown > 0) {
                        Text(
                            text = "${countdown}s",
                            color = Color(0xFFF59E0B),
                            fontSize = 54.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "खोलने के विकल्प $countdown सेकंड में दिखेंगे",
                            color = Color(0xFF94A3B8),
                            fontSize = 13.sp
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    prefs.grantTempPass(targetPkg, 5)
                                    openTargetApp(targetPkg)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("5 मिनट")
                            }
                            OutlinedButton(
                                onClick = {
                                    prefs.grantTempPass(targetPkg, 10)
                                    openTargetApp(targetPkg)
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("10 मिनट")
                            }
                        }
                    }

                    Spacer(Modifier.height(28.dp))
                    Button(
                        onClick = { goHome() },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = Color(0xFF090E1A)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                    ) {
                        Text("नहीं, वापस पढ़ाई पर जाएँ", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }
                }
            }
        }
    }

    private fun openTargetApp(pkg: String) {
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
        }
        finish()
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(home)
        finish()
    }

    companion object {
        const val EXTRA_PACKAGE_NAME = "extra_mindful_pkg"
    }
}
