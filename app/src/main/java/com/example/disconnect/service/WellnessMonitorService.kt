package com.example.disconnect.service

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.example.disconnect.data.PreferencesManager
import com.example.disconnect.data.WellnessRepository
import com.example.disconnect.util.AppUsageTracker
import com.example.disconnect.util.OcrContentAnalyzer
import com.example.disconnect.util.OcrResult
import com.example.disconnect.util.ScreenCaptureManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject

/**
 * Foreground service that periodically:
 *  1. Detects the current foreground app via [AppUsageTracker].
 *  2. Captures a (synthetic) screenshot via [ScreenCaptureManager].
 *  3. Runs OCR with [OcrContentAnalyzer] to classify the content.
 *  4. Syncs the result to the backend via [WellnessRepository.sync].
 *  5. Starts/stops [DisConnectVpnService] based on the server's block flag.
 *
 * F1: maintains a WebSocket connection to the server for instant block/unblock.
 * F2: triggers soft-block countdown in [DisConnectAccessibilityService].
 * F5: sends current zone with every sync call.
 * F6: refreshes guardedPackages from server settings after each sync.
 * F7: subscribes to familyDns preference and updates VPN upstream DNS.
 */
class WellnessMonitorService : Service() {

    // ── Companion (static API) ────────────────────────────────────────────────

    companion object {
        private const val CHANNEL_ID       = "wellness_monitor"
        private const val NOTIFICATION_ID  = 1001
        private const val POLL_INTERVAL_MS = 30_000L

        const val ACTION_START = "com.example.disconnect.START_MONITORING"
        const val ACTION_STOP  = "com.example.disconnect.STOP_MONITORING"

        private val _isRunning = MutableStateFlow(false)
        /** Observe from Compose to reflect live service status. */
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        private val _latestPoints = MutableStateFlow(0)
        /** Emits the latest wellness points returned by /sync. */
        val latestPoints: StateFlow<Int> = _latestPoints.asStateFlow()

        /** F5 — current zone; set from ChildViewModel / ChildScreen */
        val currentZone = MutableStateFlow("home")

        fun startIntent(ctx: Context): Intent =
            Intent(ctx, WellnessMonitorService::class.java).setAction(ACTION_START)

        fun stopIntent(ctx: Context): Intent =
            Intent(ctx, WellnessMonitorService::class.java).setAction(ACTION_STOP)
    }

    // ── Internals ─────────────────────────────────────────────────────────────

    private val scope   = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    private lateinit var prefs:         PreferencesManager
    private lateinit var usageTracker:  AppUsageTracker
    private lateinit var ocrAnalyzer:   OcrContentAnalyzer
    private lateinit var screenCapture: ScreenCaptureManager

    // Track previous permission states to detect revocations
    private var lastUsageGranted:         Boolean? = null
    private var lastAccessibilityEnabled: Boolean? = null
    private var lastVpnRunningWhileBlock: Boolean? = null
    private var lastBlockActive:          Boolean  = false   // F2

    // F1 — WebSocket client
    private var wsClient: WebSocket? = null
    private val httpClient = OkHttpClient()

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        prefs         = PreferencesManager(applicationContext)
        usageTracker  = AppUsageTracker(applicationContext)
        ocrAnalyzer   = OcrContentAnalyzer(applicationContext)  // TFLite model
        screenCapture = ScreenCaptureManager()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> shutdown()
            else -> {   // ACTION_START or null (START_STICKY restart after process death)
                startForeground(NOTIFICATION_ID, buildNotification("Monitoring active…"))
                _isRunning.value = true
                scope.launch { prefs.setMonitoringActive(true) }
                startMonitorLoop()
                collectFamilyDns()  // F7
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    // ── Monitor loop ──────────────────────────────────────────────────────────

    private fun startMonitorLoop() {
        monitorJob?.cancel()
        monitorJob = scope.launch {
            val serverIp = prefs.serverIpFlow.first()
            val childId  = prefs.childIdFlow.first()
            val repo     = WellnessRepository(serverIp)

            // F1 — connect WebSocket for instant block push
            connectWebSocket(serverIp, childId)

            while (isActive) {
                try {
                    tick(repo, childId)
                } catch (_: Exception) { /* keep running on transient errors */ }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    // F1 — WebSocket client connecting to /ws/{child_id}
    private fun connectWebSocket(serverIp: String, childId: String) {
        wsClient?.cancel()
        val request = Request.Builder()
            .url("ws://$serverIp:8000/ws/$childId")
            .build()
        wsClient = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val json = JSONObject(text)
                    val newBlockActive = json.getBoolean("block_active")
                    val wasBlocked = DisConnectAccessibilityService.blockActive.value

                    // F2 — trigger soft-block countdown on false → true transition
                    if (!wasBlocked && newBlockActive) {
                        DisConnectAccessibilityService.softBlockEndMs.value =
                            System.currentTimeMillis() + 5 * 60_000L
                    } else if (wasBlocked && !newBlockActive) {
                        DisConnectAccessibilityService.softBlockEndMs.value = 0L
                    }

                    DisConnectAccessibilityService.blockActive.value = newBlockActive
                } catch (_: Exception) { /* malformed message — ignore */ }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                // Will fall back to REST polling; reconnect on next loop iteration
                wsClient = null
            }
        })
    }

    // F7 — Collect familyDns preference and update VPN upstream
    private fun collectFamilyDns() {
        scope.launch {
            prefs.familyDnsFlow.collect { family ->
                DisConnectVpnService.upstreamDns = if (family) "185.228.168.168" else "8.8.8.8"
            }
        }
    }

    private suspend fun tick(repo: WellnessRepository, childId: String) {
        // ─ 1. Detect permission revocations, alert parent ─────────────────────
        val usageGranted = usageTracker.hasPermission()
        if (lastUsageGranted == true && !usageGranted) {
            repo.postPermissionAlert(childId, "usage_stats")
        }
        lastUsageGranted = usageGranted

        val accessEnabled = DisConnectAccessibilityService.isEnabled.value
        if (lastAccessibilityEnabled == true && !accessEnabled) {
            repo.postPermissionAlert(childId, "accessibility")
        }
        lastAccessibilityEnabled = accessEnabled

        // ─ 2. Detect foreground app ───────────────────────────────────────────
        val pkg = if (usageGranted) {
            usageTracker.currentForegroundApp() ?: return
        } else {
            "unknown"
        }

        // ─ 3. Classify ────────────────────────────────────────────────────────
        val baseLabel = usageTracker.classifyPackage(pkg)
        var ocrResult: OcrResult? = null
        val finalLabel = if (baseLabel == "brainrot") {
            val text = DisConnectAccessibilityService.windowText.value
            if (text.isNotBlank()) {
                ocrAnalyzer.analyzeText(text).also { ocrResult = it }.contentLabel
            } else baseLabel
        } else baseLabel

        // ─ 4. Sync to server (F5: include zone) ───────────────────────────────
        val appName = pkg.substringAfterLast('.').ifBlank { pkg }

        // Toxic: send full context line (title containing the dangerous keyword).
        // Brainrot: no snippet — the label alone tells the story.
        val snippet: String? = when (finalLabel) {
            "toxic" -> ocrResult?.triggerKeyword
                ?: filterContentSnippet(DisConnectAccessibilityService.windowText.value)
            else -> null
        }

        val syncResp = repo.sync(
            deviceId       = childId,
            appName        = appName,
            durationSec    = (POLL_INTERVAL_MS / 1000).toInt(),
            contentLabel   = finalLabel,
            zone           = currentZone.value,  // F5
            contentSnippet = snippet             // NEW
        ).getOrNull() ?: return

        _latestPoints.value = syncResp.points   // propagate points to ChildViewModel

        // F2 — update soft-block countdown on REST-based block change
        val newBlockActive = syncResp.blockActive
        if (!lastBlockActive && newBlockActive) {
            DisConnectAccessibilityService.softBlockEndMs.value =
                System.currentTimeMillis() + 5 * 60_000L
        } else if (lastBlockActive && !newBlockActive) {
            DisConnectAccessibilityService.softBlockEndMs.value = 0L
        }
        lastBlockActive = newBlockActive

        // Feed block state into accessibility service
        DisConnectAccessibilityService.blockActive.value = newBlockActive

        updateNotification("$appName · $finalLabel")

        // ─ 5. Refresh guarded apps from settings (F6) ─────────────────────────
        val settings = repo.getSettings(childId).getOrNull()
        if (settings?.guardedPackages?.isNotEmpty() == true) {
            DisConnectAccessibilityService.guardedPackages.value =
                settings.guardedPackages.toSet()
        }

        // ─ 6. VPN guardian ────────────────────────────────────────────────────
        val vpnRunning = DisConnectVpnService.isRunning.value
        if (syncResp.blockActive) {
            if (!vpnRunning) {
                if (lastVpnRunningWhileBlock == true) {
                    repo.postPermissionAlert(childId, "vpn")
                }
                if (!isNighttime()) {
                    startService(DisConnectVpnService.startIntent(this@WellnessMonitorService))
                }
            }
            lastVpnRunningWhileBlock = vpnRunning
        } else {
            if (vpnRunning) {
                startService(DisConnectVpnService.stopIntent(this@WellnessMonitorService))
            }
            lastVpnRunningWhileBlock = null
        }
    }

    // ── Content-snippet filter ────────────────────────────────────────────────

    private val UI_CHROME_TOKENS = setOf(
        "subscribe", "subscribed", "like", "likes", "liked", "dislike", "disliked",
        "share", "comment", "comments", "follow", "following", "followers",
        "home", "search", "notifications", "notification", "profile",
        "trending", "upload", "live", "save", "report", "close",
        "menu", "settings", "cancel", "back", "next", "more", "send",
        "ok", "yes", "no", "done", "edit", "delete", "add",
        "views", "likes", "shares", "plays"
    )
    private val COUNT_REGEX = Regex("""^\d+([.,]\d+)?[KkMmBbTt]?$""")

    private fun filterContentSnippet(raw: String): String? {
        val filtered = raw.split(Regex("""\s+""")).filter { token ->
            val lower = token.lowercase().trimEnd('.', ',', '!', '?', ':', '#', '@')
            lower.length >= 3
                && !COUNT_REGEX.matches(lower)
                && lower !in UI_CHROME_TOKENS
        }
        return filtered.joinToString(" ").take(150).trim().ifEmpty { null }
    }

    /** Returns true between 01:00 and 05:59 local time (system-update window). */
    private fun isNighttime(): Boolean {
        val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        return hour in 1..5
    }

    // ── Shutdown ──────────────────────────────────────────────────────────────

    private fun shutdown() {
        monitorJob?.cancel()
        wsClient?.cancel()
        wsClient = null
        screenCapture.release()
        ocrAnalyzer.close()
        scope.launch {
            try {
                val serverIp = prefs.serverIpFlow.first()
                val childId  = prefs.childIdFlow.first()
                WellnessRepository(serverIp).postPermissionAlert(childId, "monitoring_stopped")
            } catch (_: Exception) { /* best-effort */ }
            prefs.setMonitoringActive(false)
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        _isRunning.value = false
    }

    // ── Notification helpers ──────────────────────────────────────────────────

    private fun createNotificationChannel() {
        val channel = NotificationChannelCompat
            .Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
            .setName("Wellness Monitor")
            .setDescription("DisConnect background monitoring")
            .build()
        NotificationManagerCompat.from(this).createNotificationChannel(channel)
    }

    private fun buildNotification(status: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle("DisConnect Protection")
            .setContentText(status)
            .setOngoing(true)
            .setSilent(true)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel, "Stop",
                android.app.PendingIntent.getService(
                    this, 0, stopIntent(this),
                    android.app.PendingIntent.FLAG_UPDATE_CURRENT or
                            android.app.PendingIntent.FLAG_IMMUTABLE
                )
            )
            .build()

    private fun updateNotification(status: String) {
        NotificationManagerCompat.from(this)
            .notify(NOTIFICATION_ID, buildNotification(status))
    }
}
