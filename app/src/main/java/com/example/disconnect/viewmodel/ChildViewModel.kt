package com.example.disconnect.viewmodel

import android.app.AppOpsManager
import android.content.Context
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.disconnect.data.PreferencesManager
import com.example.disconnect.data.WellnessRepository
import com.example.disconnect.service.DisConnectAccessibilityService
import com.example.disconnect.service.DisConnectVpnService
import com.example.disconnect.service.WellnessMonitorService
import com.example.disconnect.util.AppUsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class PendingAction { STOP_MONITORING, STOP_VPN, SWITCH_MODE }

data class ChildUiState(
    val serverIp: String          = "10.0.2.2",
    val childId: String           = "child_001",
    val isConnected: Boolean      = false,
    val isPinging: Boolean        = false,
    val connectionError: String?  = null,
    val blockActive: Boolean      = false,
    val isMonitoringRunning: Boolean = false,
    val isVpnRunning: Boolean     = false,
    val isAccessibilityEnabled: Boolean = false,
    val hasUsageStatsPermission: Boolean = false,
    val pendingAction: PendingAction? = null,
    val pinError: String?         = null,
    val points: Int               = 0,   // F4
    val zone: String              = "home", // F5: "home" | "school" | "out"
    val usageBreakdown: Map<String, Int> = emptyMap(), // label → seconds today
)

class ChildViewModel(
    private val repository: WellnessRepository,
    private val serverIp: String,
    private val childId: String,
    private val appContext: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        ChildUiState(
            serverIp = serverIp,
            childId  = childId,
            hasUsageStatsPermission = checkUsageStatsPermission(appContext)
        )
    )
    val uiState: StateFlow<ChildUiState> = _uiState.asStateFlow()

    init {
        checkConnection()
        refreshUsage()
        // Auto-start monitoring if permission is already granted and service not running
        if (checkUsageStatsPermission(appContext) && !WellnessMonitorService.isRunning.value) {
            appContext.startForegroundService(WellnessMonitorService.startIntent(appContext))
        }
        // Auto-retry connection every 10 s while offline
        viewModelScope.launch {
            while (true) {
                delay(10_000)
                if (!_uiState.value.isConnected) checkConnection()
            }
        }
        // Mirror service live-state flows into the UI state
        viewModelScope.launch {
            WellnessMonitorService.isRunning.collect { running ->
                _uiState.update { it.copy(isMonitoringRunning = running) }
            }
        }
        viewModelScope.launch {
            DisConnectVpnService.isRunning.collect { running ->
                _uiState.update { it.copy(isVpnRunning = running) }
            }
        }
        viewModelScope.launch {
            DisConnectAccessibilityService.isEnabled.collect { enabled ->
                _uiState.update { it.copy(isAccessibilityEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            WellnessMonitorService.latestPoints.collect { pts ->
                _uiState.update { it.copy(points = pts) }
            }
        }
    }

    // ── Server connectivity ───────────────────────────────────────────────────

    fun checkConnection() {
        viewModelScope.launch {
            _uiState.update { it.copy(isPinging = true, connectionError = null) }
            val error = repository.pingWithReason()
            _uiState.update { it.copy(isPinging = false, isConnected = error == null, connectionError = error) }
            if (error == null) fetchSettings()
        }
    }

    private suspend fun fetchSettings() {
        repository.getSettings(childId)
            .onSuccess { settings ->
                _uiState.update { it.copy(blockActive = settings.blockActive) }
            }
    }

    // Today's usage breakdown by category (brainrot / educational / neutral)
    fun refreshUsage() {
        viewModelScope.launch(Dispatchers.IO) {
            val tracker = AppUsageTracker(appContext)
            if (!tracker.hasPermission()) return@launch
            val totalsMs = tracker.usageTotals(minutes = 24 * 60)
            val breakdown = mutableMapOf<String, Int>()
            totalsMs.forEach { (pkg, ms) ->
                if (ms <= 0) return@forEach
                val label = tracker.classifyPackage(pkg)
                breakdown[label] = (breakdown[label] ?: 0) + (ms / 1000).toInt()
            }
            _uiState.update { it.copy(usageBreakdown = breakdown) }
        }
    }

    // F4 — load current points from server
    fun refreshPoints() {
        viewModelScope.launch {
            repository.getPoints(childId)
                .onSuccess { resp -> _uiState.update { it.copy(points = resp.points) } }
        }
    }

    // F5 — update zone; service picks it up on next sync
    fun setZone(zone: String) {
        _uiState.update { it.copy(zone = zone) }
        WellnessMonitorService.currentZone.value = zone
    }

    // ── Permission helpers ────────────────────────────────────────────────────

    fun refreshPermissions() {
        _uiState.update {
            it.copy(hasUsageStatsPermission = checkUsageStatsPermission(appContext))
        }
        refreshUsage()
    }

    // ── Parental PIN ──────────────────────────────────────────────────────────

    fun requestAction(action: PendingAction) {
        _uiState.update { it.copy(pendingAction = action, pinError = null) }
    }

    fun dismissPinDialog() {
        _uiState.update { it.copy(pendingAction = null, pinError = null) }
    }

    fun verifyPin(
        enteredPin: String,
        onStopMonitor: () -> Unit,
        onStopVpn: () -> Unit,
        onLogout: () -> Unit
    ) {
        viewModelScope.launch {
            val stored = PreferencesManager(appContext).parentPinFlow.first()
            if (stored.isBlank() || enteredPin == stored) {
                val action = _uiState.value.pendingAction
                _uiState.update { it.copy(pendingAction = null, pinError = null) }
                when (action) {
                    PendingAction.STOP_MONITORING -> onStopMonitor()
                    PendingAction.STOP_VPN        -> onStopVpn()
                    PendingAction.SWITCH_MODE     -> onLogout()
                    null                          -> {}
                }
            } else {
                _uiState.update { it.copy(pinError = "Incorrect PIN") }
            }
        }
    }

    // ── Factory ───────────────────────────────────────────────────────────────

    companion object {
        fun factory(
            repository: WellnessRepository,
            serverIp: String,
            childId: String,
            context: Context
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { ChildViewModel(repository, serverIp, childId, context) }
        }

        fun checkUsageStatsPermission(context: Context): Boolean {
            val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName
                )
            }
            return mode == AppOpsManager.MODE_ALLOWED
        }
    }
}
