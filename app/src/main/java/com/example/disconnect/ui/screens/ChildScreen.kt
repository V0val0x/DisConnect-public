package com.example.disconnect.ui.screens

import android.content.Intent
import android.net.VpnService
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Accessibility
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShieldMoon
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VpnLock
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.disconnect.data.WellnessRepository
import com.example.disconnect.service.DisConnectVpnService
import com.example.disconnect.service.WellnessMonitorService
import com.example.disconnect.ui.components.StatusChip
import com.example.disconnect.viewmodel.ChildUiState
import com.example.disconnect.viewmodel.ChildViewModel
import com.example.disconnect.viewmodel.PendingAction
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildScreen(
    repository: WellnessRepository,
    serverIp: String,
    childId: String,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    val vm: ChildViewModel = viewModel(
        factory = ChildViewModel.factory(repository, serverIp, childId, context)
    )
    val state by vm.uiState.collectAsStateWithLifecycle()
    var contentVisible by remember { mutableStateOf(false) }

    // Launcher for the system VPN consent dialog
    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { _ ->
        if (VpnService.prepare(context) == null) {
            context.startService(DisConnectVpnService.startIntent(context))
        }
    }

    LaunchedEffect(Unit) {
        delay(200)
        contentVisible = true
        vm.refreshPoints()  // F4 — load initial points
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) vm.refreshPermissions()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("DisConnect", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { vm.checkConnection() }) {
                        if (state.isPinging) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Re-check connection")
                        }
                    }
                    IconButton(onClick = { vm.requestAction(PendingAction.SWITCH_MODE) }) {
                        Icon(Icons.Outlined.Logout, contentDescription = "Switch mode")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        AnimatedVisibility(
            visible = contentVisible,
            enter   = fadeIn(tween(500)) + slideInVertically(tween(500)) { 60 },
            modifier = Modifier.padding(innerPadding)
        ) {
            LazyColumn(
                modifier            = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding      = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Spacer(Modifier.height(8.dp))
                    ProtectionIndicator(active = state.isConnected && state.isMonitoringRunning)
                    Spacer(Modifier.height(16.dp))
                    Text(
                        text       = when {
                            state.isMonitoringRunning -> "Protection Active"
                            state.isConnected         -> "Connected — Idle"
                            else                      -> "Not Connected"
                        },
                        style      = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        textAlign  = TextAlign.Center,
                        modifier   = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text      = if (state.isConnected) "Stay curious, stay healthy!"
                                    else state.connectionError?.let { "Error: $it" }
                                        ?: "Could not reach server at $serverIp",
                        style     = MaterialTheme.typography.bodyMedium,
                        color     = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier  = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))

                    // Status chips row
                    Row(
                        modifier              = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment     = Alignment.CenterVertically
                    ) {
                        StatusChip(
                            label  = if (state.isConnected) "Server OK" else "Offline",
                            active = state.isConnected
                        )
                        Spacer(Modifier.width(8.dp))
                        StatusChip(
                            label  = if (state.isMonitoringRunning) "Monitoring" else "Idle",
                            active = state.isMonitoringRunning
                        )
                    }
                }

                // ── Device info ───────────────────────────────────────────────
                item {
                    InfoCard(serverIp = serverIp, childId = childId)
                }

                // ── Block banner ──────────────────────────────────────────────
                if (state.blockActive) {
                    item {
                        BlockBanner()
                    }
                }

                // ── F5 — Zone selector ────────────────────────────────────────
                item {
                    ZoneSelectorCard(
                        currentZone = state.zone,
                        onZoneChange = { vm.setZone(it) }
                    )
                }

                // ── F4 — Wellness Points ──────────────────────────────────────
                item {
                    WellnessPointsCard(points = state.points)
                }

                // ── Today's screen time breakdown ─────────────────────────────
                item {
                    TodayUsageCard(breakdown = state.usageBreakdown)
                }

                // ── Service controls ──────────────────────────────────────────
                item {
                    ServiceControlsCard(
                        state             = state,
                        onStartMonitor    = {
                            context.startForegroundService(WellnessMonitorService.startIntent(context))
                        },
                        onStopMonitor     = {
                            vm.requestAction(PendingAction.STOP_MONITORING)
                        },
                        onGrantUsageStats = {
                            context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                        },
                        onGrantAccessibility = {
                            context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                        },
                        onStartVpn = {
                            val prepareIntent = VpnService.prepare(context)
                            if (prepareIntent == null) {
                                context.startService(DisConnectVpnService.startIntent(context))
                            } else {
                                vpnPermissionLauncher.launch(prepareIntent)
                            }
                        },
                        onStopVpn = {
                            vm.requestAction(PendingAction.STOP_VPN)
                        }
                    )
                }
            }
        }

        // ── PIN dialog (overlay) ──────────────────────────────────────────────
        if (state.pendingAction != null) {
            PinDialog(
                error     = state.pinError,
                onConfirm = { pin ->
                    vm.verifyPin(
                        enteredPin    = pin,
                        onStopMonitor = {
                            context.startService(WellnessMonitorService.stopIntent(context))
                        },
                        onStopVpn     = {
                            context.startService(DisConnectVpnService.stopIntent(context))
                        },
                        onLogout      = onLogout
                    )
                },
                onDismiss = { vm.dismissPinDialog() }
            )
        }
    }
}

// ── Pulsing shield indicator ───────────────────────────────────────────────────

@Composable
private fun ProtectionIndicator(active: Boolean) {
    val infiniteTransition = rememberInfiniteTransition(label = "shield_pulse")
    val outerScale by infiniteTransition.animateFloat(
        initialValue  = 1f,
        targetValue   = 1.14f,
        animationSpec = infiniteRepeatable(
            animation  = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "outer_scale"
    )
    val activeColor = MaterialTheme.colorScheme.primaryContainer
    val idleColor   = MaterialTheme.colorScheme.surfaceVariant

    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(128.dp)
                .scale(if (active) outerScale else 1f)
                .clip(CircleShape)
                .background(if (active) activeColor.copy(alpha = 0.4f) else idleColor.copy(0.3f))
        )
        Box(
            modifier         = Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else idleColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector        = Icons.Outlined.Shield,
                contentDescription = null,
                tint               = if (active) MaterialTheme.colorScheme.primary
                                     else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier           = Modifier.size(44.dp)
            )
        }
    }
}

// ── Info card ──────────────────────────────────────────────────────────────────

@Composable
private fun InfoCard(serverIp: String, childId: String) {
    Card(
        modifier  = Modifier.fillMaxWidth(),
        colors    = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            InfoRow("Device ID", childId)
            Spacer(Modifier.height(4.dp))
            InfoRow("Server",    "$serverIp:8000")
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall,
             color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

// ── Block banner ───────────────────────────────────────────────────────────────

@Composable
private fun BlockBanner() {
    Card(
        modifier  = Modifier.fillMaxWidth(),
        colors    = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ShieldMoon, null,
                tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text("Social media is currently blocked by your parent.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer)
        }
    }
}

// ── F5 — Zone selector ─────────────────────────────────────────────────────────

private val ZONES = listOf("home" to "🏠 Home", "school" to "🏫 School", "out" to "🌳 Outside")

@Composable
private fun ZoneSelectorCard(currentZone: String, onZoneChange: (String) -> Unit) {
    Card(
        modifier  = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text("Current Zone",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ZONES.forEach { (key, label) ->
                    val selected = currentZone == key
                    OutlinedButton(
                        onClick = { onZoneChange(key) },
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 6.dp),
                        colors = if (selected) androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor   = MaterialTheme.colorScheme.onPrimaryContainer
                        ) else androidx.compose.material3.ButtonDefaults.outlinedButtonColors()
                    ) {
                        Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
    }
}

// ── F4 — Wellness Points card ──────────────────────────────────────────────────

@Composable
private fun WellnessPointsCard(points: Int) {
    Card(
        modifier  = Modifier.fillMaxWidth(),
        colors    = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(
            modifier          = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("⭐", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    "$points pts",
                    style      = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color      = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    "Educational: +5 pts  ·  Brainrot: −2 pts",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f)
                )
            }
        }
    }
}

// ── Today's usage breakdown card ───────────────────────────────────────────────

@Composable
private fun TodayUsageCard(breakdown: Map<String, Int>) {
    Card(
        modifier  = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                "Today's Screen Time",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(10.dp))
            if (breakdown.isEmpty()) {
                Text(
                    "No usage data available. Grant Usage Access to see your stats.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val labelOrder = listOf("brainrot", "educational", "neutral")
                val labels = mapOf(
                    "brainrot"    to "Mindless scrolling",
                    "educational" to "Educational",
                    "neutral"     to "Neutral"
                )
                labelOrder.forEach { key ->
                    val secs = breakdown[key] ?: 0
                    if (secs > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                labels[key] ?: key,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val h = secs / 3600
                            val m = (secs % 3600) / 60
                            val timeStr = when {
                                h > 0 -> "${h}h ${m}m"
                                m > 0 -> "${m}m"
                                else  -> "${secs}s"
                            }
                            Text(
                                timeStr,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── Service controls card ──────────────────────────────────────────────────────

@Composable
private fun ServiceControlsCard(
    state: ChildUiState,
    onStartMonitor:       () -> Unit,
    onStopMonitor:        () -> Unit,
    onGrantUsageStats:    () -> Unit,
    onGrantAccessibility: () -> Unit,
    onStartVpn:           () -> Unit,
    onStopVpn:            () -> Unit,
) {
    Card(
        modifier  = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text("Protection Controls",
                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(16.dp))

            ControlRow(
                icon        = Icons.Outlined.Visibility,
                title       = "Usage Access",
                subtitle    = if (state.hasUsageStatsPermission) "Granted" else "Required for app tracking",
                isActive    = state.hasUsageStatsPermission,
                actionLabel = if (state.hasUsageStatsPermission) null else "Grant",
                onAction    = onGrantUsageStats
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant)

            ControlRow(
                icon        = Icons.Outlined.Shield,
                title       = "Monitoring Service",
                subtitle    = if (state.isMonitoringRunning) "Running — syncing every 30s"
                              else "Tracks foreground apps + OCR",
                isActive    = state.isMonitoringRunning,
                actionLabel = if (state.isMonitoringRunning) "Stop" else "Start",
                onAction    = if (state.isMonitoringRunning) onStopMonitor else onStartMonitor
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant)

            ControlRow(
                icon        = Icons.Outlined.VpnLock,
                title       = "DNS Blocker (VPN)",
                subtitle    = if (state.isVpnRunning) "Running — blocking social media DNS"
                              else "Stopped",
                isActive    = state.isVpnRunning,
                actionLabel = if (state.isVpnRunning) "Stop" else "Start",
                onAction    = if (state.isVpnRunning) onStopVpn else onStartVpn
            )

            HorizontalDivider(Modifier.padding(vertical = 12.dp),
                color = MaterialTheme.colorScheme.outlineVariant)

            ControlRow(
                icon        = Icons.Outlined.Accessibility,
                title       = "Accessibility Guard",
                subtitle    = if (state.isAccessibilityEnabled) "Enabled — overlay protection active"
                              else "Shows overlay when child opens blocked apps",
                isActive    = state.isAccessibilityEnabled,
                actionLabel = if (state.isAccessibilityEnabled) "Disable" else "Enable",
                onAction    = onGrantAccessibility
            )
        }
    }
}

@Composable
private fun ControlRow(
    icon:        androidx.compose.ui.graphics.vector.ImageVector,
    title:       String,
    subtitle:    String,
    isActive:    Boolean,
    actionLabel: String?,
    onAction:    () -> Unit,
) {
    Row(
        modifier          = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon, null,
            tint     = if (isActive) MaterialTheme.colorScheme.primary
                       else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall,
                 color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (actionLabel != null) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick      = onAction,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier     = Modifier.height(32.dp)
            ) {
                Text(actionLabel, style = MaterialTheme.typography.labelSmall)
            }
        } else if (isActive) {
            Icon(
                Icons.Outlined.CheckCircle, null,
                tint     = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

// ── Parental PIN dialog ────────────────────────────────────────────────────────

@Composable
private fun PinDialog(
    error: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var pin by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Parent PIN required") },
        text = {
            Column {
                Text("Enter the parent PIN to continue.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value       = pin,
                    onValueChange = { if (it.length <= 8) pin = it },
                    label       = { Text("PIN") },
                    singleLine  = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    visualTransformation = PasswordVisualTransformation(),
                    isError     = error != null,
                    supportingText = error?.let { err -> { Text(err, color = MaterialTheme.colorScheme.error) } }
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(pin) }) { Text("Confirm") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
