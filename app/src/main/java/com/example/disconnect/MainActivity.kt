package com.example.disconnect

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.navigation.compose.rememberNavController
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.disconnect.data.PreferencesManager
import com.example.disconnect.navigation.AppNavigation
import com.example.disconnect.navigation.Screen
import com.example.disconnect.service.ReportCheckWorker
import com.example.disconnect.ui.theme.DisConnectTheme
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {

    private lateinit var prefs: PreferencesManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        prefs = PreferencesManager(applicationContext)

        setContent {
            DisConnectTheme {
                val navController = rememberNavController()

                // Collect the mode once — used only to determine start destination.
                // After that, navigation state is owned by the NavController.
                val mode     by prefs.appModeFlow.collectAsState(initial = "")
                val serverIp by prefs.serverIpFlow.collectAsState(initial = PreferencesManager.DEFAULT_SERVER_IP)
                val childId  by prefs.childIdFlow.collectAsState(initial  = PreferencesManager.DEFAULT_CHILD_ID)

                val startDestination = when (mode) {
                    "parent" -> Screen.ParentDashboard.route
                    "child"  -> Screen.ChildHome.route
                    else     -> Screen.Onboarding.route
                }

                // Request POST_NOTIFICATIONS permission when entering parent mode (Android 13+)
                val notifPermLauncher = rememberLauncherForActivityResult(
                    ActivityResultContracts.RequestPermission()
                ) { /* result ignored — system saves the grant/deny */ }

                LaunchedEffect(mode) {
                    if (mode == "parent" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        if (ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                android.Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }
                }

                if (mode == "parent") {
                    val request = OneTimeWorkRequestBuilder<ReportCheckWorker>()
                        .setInitialDelay(2, TimeUnit.MINUTES)
                        .setConstraints(
                            Constraints.Builder()
                                .setRequiredNetworkType(NetworkType.CONNECTED)
                                .build()
                        )
                        .build()
                    WorkManager.getInstance(this@MainActivity).enqueueUniqueWork(
                        "parent_report_check",
                        ExistingWorkPolicy.KEEP,   // don't restart if already queued
                        request
                    )
                }

                AppNavigation(
                    navController    = navController,
                    startDestination = startDestination,
                    prefs            = prefs,
                    serverIp         = serverIp,
                    childId          = childId
                )
            }
        }
    }
}
