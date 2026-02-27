package com.example.disconnect.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDropDown
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.EmojiNature
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SentimentSatisfied
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.disconnect.data.WellnessRepository
import com.example.disconnect.data.api.AppStat
import com.example.disconnect.data.api.ContentEntry
import com.example.disconnect.data.api.PermissionAlertItem
import com.example.disconnect.data.api.PointsLogEntry
import com.example.disconnect.data.api.ReportResponse
import com.example.disconnect.ui.components.AppStatRow
import com.example.disconnect.ui.components.LabelledProgressBar
import com.example.disconnect.ui.components.SectionHeader
import com.example.disconnect.ui.components.SkeletonCard
import com.example.disconnect.viewmodel.ParentUiState
import com.example.disconnect.viewmodel.ParentViewModel
import com.example.disconnect.viewmodel.brainrotFraction
import com.example.disconnect.viewmodel.educationalFraction
import com.example.disconnect.viewmodel.toDisplayTime
import com.example.disconnect.viewmodel.totalSeconds
import kotlinx.coroutines.launch

// ── Wellness place suggestions (shown in active-brainrot banner) ───────────────

private data class WellnessPlace(
    val emoji: String,
    val name: String,
    val distance: String,
    val address: String
)

private val WELLNESS_PLACES = listOf(
    WellnessPlace("🎳", "bowling alley",  "800 m",  "Pulvermühlstr. 4"),
    WellnessPlace("🏊", "swimming pool",  "1.2 km", "Schillerstr. 11"),
    WellnessPlace("🌳", "park",           "600 m",  "Am Stadtpark 1"),
    WellnessPlace("⚽", "sports ground",  "950 m",  "Sportplatzring 7"),
    WellnessPlace("🎨", "art studio",     "700 m",  "Kreativgasse 3"),
    WellnessPlace("🍕", "family café",    "400 m",  "Marktplatz 2"),
    WellnessPlace("🎮", "games arcade",   "1.1 km", "Bahnhofstr. 19"),
    WellnessPlace("📚", "public library", "850 m",  "Lessingstr. 8"),
)

// ── App threat database ────────────────────────────────────────────────────────

private data class AppInfo(val description: String, val threats: List<String>)

private val APP_INFO: Map<String, AppInfo> = mapOf(
    "tiktok"    to AppInfo(
        "Short-form video platform by ByteDance.",
        listOf(
            "Highly addictive recommendation algorithm",
            "Exposure to inappropriate content",
            "Privacy data collection concerns",
            "Cyberbullying in comments"
        )
    ),
    "instagram" to AppInfo(
        "Photo & video sharing social network by Meta.",
        listOf(
            "Body image and self-esteem issues",
            "Cyberbullying via DMs and comments",
            "Addictive Stories/Reels feed",
            "Direct messaging with strangers"
        )
    ),
    "youtube"   to AppInfo(
        "Video streaming platform by Google.",
        listOf(
            "Algorithm-driven rabbit holes",
            "Inappropriate content in recommendations",
            "Excessive screen time accumulation"
        )
    ),
    "snapchat"  to AppInfo(
        "Disappearing photo & message app.",
        listOf(
            "Ephemeral messages encourage risky sharing",
            "Snap Map exposes real-time location",
            "Easy direct contact with unknown adults"
        )
    ),
    "twitter"   to AppInfo(
        "Microblogging and social platform (also known as X).",
        listOf(
            "Exposure to adult and violent content",
            "Cyberbullying and harassment",
            "Rapid spread of misinformation"
        )
    ),
    "facebook"  to AppInfo(
        "Social network by Meta.",
        listOf(
            "Advertising targeting minors",
            "Stranger contact via groups and marketplace",
            "Privacy data exposure"
        )
    ),
    "reddit"    to AppInfo(
        "Link aggregation and discussion forums.",
        listOf(
            "Unmoderated adult subreddits",
            "Anonymous toxicity and hate speech",
            "Easy access to harmful communities"
        )
    ),
    "discord"   to AppInfo(
        "Voice, video and text chat for communities.",
        listOf(
            "Public servers with adult content",
            "Risk of predatory adults grooming minors",
            "Gaming toxicity and violent content"
        )
    ),
    "telegram"  to AppInfo(
        "Cloud-based instant messaging app.",
        listOf(
            "Unmoderated public channels",
            "Adult content with minimal filtering",
            "Anonymous group dynamics"
        )
    ),
    "whatsapp"  to AppInfo(
        "End-to-end encrypted messaging by Meta.",
        listOf(
            "Group invites from unknown contacts",
            "Unfiltered media sharing",
            "Potential for cyberbullying in groups"
        )
    ),
    "roblox"    to AppInfo(
        "Online game platform popular with children.",
        listOf(
            "In-game chat with anonymous strangers",
            "Gambling-like mechanics (Robux)",
            "User-generated violent or sexual content"
        )
    ),
    "pinterest" to AppInfo(
        "Visual discovery and bookmarking platform.",
        listOf(
            "Harmful diet and body image content",
            "Some adult content in search results"
        )
    ),
)

/** Package-name aliases that don't contain the canonical key as a substring. */
private val APP_KEY_ALIASES = mapOf(
    "musically"       to "tiktok",   // com.zhiliaoapp.musically
    "ugc.trill"       to "tiktok",   // com.ss.android.ugc.trill
    "com.instagram"   to "instagram",
    "fban"            to "facebook", // com.facebook.katana / lite
    "katana"          to "facebook",
)

private fun findAppInfo(appName: String): AppInfo? {
    val lower = appName.lowercase()
    val key = APP_INFO.keys.firstOrNull { lower.contains(it) }
        ?: APP_KEY_ALIASES.entries.firstOrNull { (alias, _) -> lower.contains(alias) }?.value
    return key?.let { APP_INFO[it] }
}

// ── Screen ─────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentDashboardScreen(
    repository: WellnessRepository,
    childId: String,
    childList: List<String>,
    appContext: Context,
    onAddChild: (String) -> Unit,
    onLogout: () -> Unit
) {
    var selectedChildId by remember { mutableStateOf(childId) }
    var showChildPicker  by remember { mutableStateOf(false) }
    var showAddDialog    by remember { mutableStateOf(false) }

    // Re-key ViewModel when selected child changes
    val vm: ParentViewModel = viewModel(
        key     = selectedChildId,
        factory = ParentViewModel.factory(repository, selectedChildId, appContext)
    )
    val state   by vm.uiState.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope    = rememberCoroutineScope()

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(it)
            vm.clearError()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier          = Modifier.padding(end = 4.dp)
                    ) {
                        Column {
                            Text("DisConnect", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text  = "Parent Dashboard",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    // Child selector button
                    Box {
                        OutlinedButton(
                            onClick          = { showChildPicker = true },
                            contentPadding   = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier         = Modifier.height(32.dp)
                        ) {
                            Text(
                                selectedChildId,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1
                            )
                            Spacer(Modifier.width(2.dp))
                            Icon(
                                Icons.Outlined.ArrowDropDown, null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        DropdownMenu(
                            expanded         = showChildPicker,
                            onDismissRequest = { showChildPicker = false }
                        ) {
                            childList.forEach { id ->
                                DropdownMenuItem(
                                    text    = {
                                        // F5 — show zone badge for current child
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                id,
                                                fontWeight = if (id == selectedChildId)
                                                    FontWeight.Bold else FontWeight.Normal
                                            )
                                            if (id == selectedChildId) {
                                                Spacer(Modifier.width(6.dp))
                                                Text(
                                                    zoneEmoji(state.childZone),
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        }
                                    },
                                    onClick = {
                                        selectedChildId = id
                                        showChildPicker = false
                                    }
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text    = { Text("Add child…") },
                                onClick = {
                                    showChildPicker = false
                                    showAddDialog   = true
                                }
                            )
                        }
                    }
                    // Add child shortcut
                    IconButton(onClick = { showAddDialog = true }) {
                        Icon(Icons.Outlined.PersonAdd, contentDescription = "Add child")
                    }
                    IconButton(onClick = onLogout) {
                        Icon(Icons.Outlined.Logout, contentDescription = "Switch mode")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick        = { vm.loadReport() },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor   = MaterialTheme.colorScheme.onPrimaryContainer
            ) {
                if (state.isLoading) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Refresh")
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) }
    ) { innerPadding ->
        Crossfade(
            targetState   = state.isLoading && state.report == null,
            animationSpec = tween(300),
            label         = "dashboard_crossfade",
            modifier      = Modifier.padding(innerPadding)
        ) { showSkeleton ->
            if (showSkeleton) {
                SkeletonContent()
            } else {
                DashboardContent(
                    state             = state,
                    onToggle          = { vm.setBlock(it) },
                    onSetGuardedApps  = { vm.setGuardedApps(it) },   // F6
                    onSetFamilyDns    = { vm.setFamilyDns(it) },     // F7
                    onDeleteChildData = { vm.deleteChildData() },
                    contentLog        = state.contentLog
                )
            }
        }
    }

    // ── Add child dialog ──────────────────────────────────────────────────────
    if (showAddDialog) {
        AddChildDialog(
            onConfirm = { newId ->
                onAddChild(newId)
                selectedChildId = newId
                showAddDialog   = false
            },
            onDismiss = { showAddDialog = false }
        )
    }
}

// ── Full dashboard ─────────────────────────────────────────────────────────────

@Composable
private fun DashboardContent(
    state: ParentUiState,
    onToggle: (Boolean) -> Unit,
    onSetGuardedApps: (List<String>) -> Unit,
    onSetFamilyDns: (Boolean) -> Unit,
    onDeleteChildData: () -> Unit = {},
    contentLog: List<ContentEntry> = emptyList(),
) {
    val monitoringStopped = state.alerts.any { it.permission == "monitoring_stopped" }
    val otherAlerts = state.alerts.filter { it.permission != "monitoring_stopped" }

    var selectedApp by remember { mutableStateOf<AppStat?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    // Detect if child is actively watching harmful content (last 5 min)
    val nowSec = System.currentTimeMillis() / 1000L
    val recentBrainrot = remember(contentLog) {
        contentLog
            .filter { it.ts.toLong() >= nowSec - 5 * 60 }
            .filter { it.contentLabel in listOf("brainrot", "toxic") }
            .maxByOrNull { it.ts }
    }
    // Pick a stable place suggestion for this session (changes when app changes)
    val wellnessPlace = remember(recentBrainrot?.appName) { WELLNESS_PLACES.random() }

    LazyColumn(
        contentPadding    = PaddingValues(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // Dedicated monitoring-stopped banner — shown at the very top
        if (monitoringStopped) {
            item {
                AnimatedVisibility(
                    visible = true,
                    enter   = fadeIn(tween(300)) + slideInVertically(tween(300)) { -20 }
                ) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Monitoring Stopped",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Child's protection service was disabled",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(4.dp)) }
        }

        // Generic alerts banner
        if (otherAlerts.isNotEmpty()) {
            item {
                AnimatedVisibility(
                    visible = true,
                    enter   = fadeIn(tween(300)) + slideInVertically(tween(300)) { -20 }
                ) {
                    AlertsCard(otherAlerts)
                }
            }
            item { Spacer(Modifier.height(4.dp)) }
        }

        // Active brainrot banner — shown when child is currently watching harmful content
        if (recentBrainrot != null) {
            item {
                AnimatedVisibility(
                    visible = true,
                    enter   = fadeIn(tween(300)) + slideInVertically(tween(300)) { -20 }
                ) {
                    ActiveBrainrotBanner(
                        entry           = recentBrainrot,
                        brainrotMinutes = (state.report?.totalBrainrotSec ?: 0) / 60,
                        place           = wellnessPlace
                    )
                }
            }
            item { Spacer(Modifier.height(4.dp)) }
        }

        item {
            AnimatedVisibility(
                visible = state.report != null,
                enter   = fadeIn(tween(400)) + slideInVertically(tween(400)) { -30 }
            ) {
                state.report?.let { WellnessCard(it) }
            }
        }

        item { Spacer(Modifier.height(4.dp)) }

        item { SectionHeader("Screen Time") }
        item {
            AnimatedVisibility(
                visible = state.report != null,
                enter   = fadeIn(tween(400, 80)) + slideInVertically(tween(400, 80)) { -20 }
            ) {
                state.report?.let {
                    ScreenTimeCard(
                        report          = it,
                        contentLog      = contentLog,
                        onCategoryClick = { cat -> selectedCategory = cat }
                    )
                }
            }
        }

        if ((state.report?.apps?.size ?: 0) > 0) {
            item { Spacer(Modifier.height(4.dp)) }
            item { SectionHeader("Top Apps") }
            item {
                AnimatedVisibility(
                    visible = true,
                    enter   = fadeIn(tween(400, 160)) + slideInVertically(tween(400, 160)) { -20 }
                ) {
                    TopAppsCard(
                        apps       = state.report!!.apps,
                        onAppClick = { app -> selectedApp = app }
                    )
                }
            }
        }

        item { Spacer(Modifier.height(4.dp)) }
        item { SectionHeader("Controls") }
        item {
            AnimatedVisibility(
                visible = true,
                enter   = fadeIn(tween(400, 240)) + slideInVertically(tween(400, 240)) { -20 }
            ) {
                BlockToggleCard(
                    blockActive = state.blockActive,
                    isToggling  = state.isToggling,
                    onToggle    = onToggle,
                    familyDns   = state.familyDns,   // F7
                    onFamilyDns = onSetFamilyDns      // F7
                )
            }
        }

        // F6 — App rules card
        item { Spacer(Modifier.height(4.dp)) }
        item { SectionHeader("App Rules") }
        item {
            AnimatedVisibility(
                visible = true,
                enter   = fadeIn(tween(400, 280)) + slideInVertically(tween(400, 280)) { -20 }
            ) {
                AppRulesCard(
                    guardedPackages = state.guardedPackages,
                    onSetGuardedApps = onSetGuardedApps
                )
            }
        }

        // F4 — Points log card
        if (state.pointsLog.isNotEmpty()) {
            item { Spacer(Modifier.height(4.dp)) }
            item { SectionHeader("Wellness Points") }
            item {
                AnimatedVisibility(
                    visible = true,
                    enter   = fadeIn(tween(400, 320)) + slideInVertically(tween(400, 320)) { -20 }
                ) {
                    PointsLogCard(points = state.points, log = state.pointsLog)
                }
            }
        }

        // Content log card
        item { Spacer(Modifier.height(4.dp)) }
        item { SectionHeader("Content Log") }
        item {
            AnimatedVisibility(
                visible = true,
                enter   = fadeIn(tween(400, 360)) + slideInVertically(tween(400, 360)) { -20 }
            ) {
                ContentLogCard(entries = contentLog)
            }
        }

        // Privacy / GDPR section
        item { Spacer(Modifier.height(4.dp)) }
        item { SectionHeader("Privacy") }
        item {
            AnimatedVisibility(
                visible = true,
                enter   = fadeIn(tween(400, 400)) + slideInVertically(tween(400, 400)) { -20 }
            ) {
                DeleteDataCard(onDelete = { showDeleteDialog = true })
            }
        }

        if (state.report == null && !state.isLoading) {
            item { EmptyStateCard() }
        }
    }

    // ── Delete confirmation dialog ─────────────────────────────────────────────
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete All Child Data?") },
            text  = {
                Text(
                    "This will permanently erase all usage history, content logs, and points " +
                    "for this child from the server. This action cannot be undone."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteChildData()
                    }
                ) { Text("Delete") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }

    // ── App info bottom sheet ─────────────────────────────────────────────────
    if (selectedApp != null) {
        AppInfoBottomSheet(
            app       = selectedApp!!,
            info      = findAppInfo(selectedApp!!.appName),
            onDismiss = { selectedApp = null }
        )
    }

    // ── Category detail bottom sheet ─────────────────────────────────────────
    if (selectedCategory != null) {
        CategoryDetailBottomSheet(
            category   = selectedCategory!!,
            contentLog = contentLog,
            onDismiss  = { selectedCategory = null }
        )
    }
}

// ── App info bottom sheet ──────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppInfoBottomSheet(
    app: AppStat,
    info: AppInfo?,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState       = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            // Header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text       = app.appName,
                        style      = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text  = app.contentLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = when (app.contentLabel) {
                            "brainrot"    -> Color(0xFFB07800)
                            "educational" -> Color(0xFF2E7D32)
                            else          -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                Text(
                    text  = app.totalSec.toDisplayTime(),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(Modifier.height(16.dp))

            if (info != null) {
                Text(
                    text  = info.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text       = "Potential risks for children",
                    style      = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(8.dp))
                info.threats.forEach { threat ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        modifier          = Modifier.padding(vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector        = Icons.Outlined.Warning,
                            contentDescription = null,
                            tint               = MaterialTheme.colorScheme.error,
                            modifier           = Modifier.size(16.dp).padding(top = 2.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(threat, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Outlined.Shield, null,
                        tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "No additional information available for this app.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

// ── Active brainrot banner ─────────────────────────────────────────────────────

@Composable
private fun ActiveBrainrotBanner(
    entry: ContentEntry,
    brainrotMinutes: Int,
    place: WellnessPlace
) {
    val appDisplay = entry.appName
        .replaceFirstChar { it.uppercase() }
        .replace("musically", "TikTok", ignoreCase = true)
        .replace("ugc.trill", "TikTok", ignoreCase = true)
    val isToxic = entry.contentLabel == "toxic"

    val bgColor = if (isToxic) MaterialTheme.colorScheme.errorContainer
                  else Color(0xFFFFF8E1)          // soft amber
    val fgColor = if (isToxic) MaterialTheme.colorScheme.onErrorContainer
                  else Color(0xFF4E3200)           // dark amber-brown

    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors    = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            // Title row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector        = Icons.Outlined.Warning,
                    contentDescription = null,
                    tint               = fgColor,
                    modifier           = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text       = if (isToxic) "Extremely harmful content — $appDisplay"
                                 else "Your child is stuck on harmful content",
                    style      = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color      = fgColor
                )
            }

            // Duration subtitle
            Spacer(Modifier.height(4.dp))
            Text(
                text  = buildString {
                    append("In $appDisplay")
                    if (brainrotMinutes > 0) append(" — $brainrotMinutes min of harmful content today")
                },
                style = MaterialTheme.typography.bodySmall,
                color = fgColor.copy(alpha = 0.8f)
            )

            // Divider + suggestion
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(color = fgColor.copy(alpha = 0.15f))
            Spacer(Modifier.height(12.dp))
            Text(
                text  = "Talk to them or do something together — " +
                        "for example, ${place.emoji} ${place.name} at ${place.address} " +
                        "(${place.distance} away)",
                style = MaterialTheme.typography.bodyMedium,
                color = fgColor
            )
        }
    }
}

// ── Category detail bottom sheet ──────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDetailBottomSheet(
    category: String,
    contentLog: List<ContentEntry>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    val filtered = contentLog.filter {
        when (category) {
            "brainrot"    -> it.contentLabel in listOf("brainrot", "toxic")
            "educational" -> it.contentLabel == "educational"
            "neutral"     -> it.contentLabel == "neutral"
            else          -> true
        }
    }
    val title = when (category) {
        "brainrot"    -> "Mindless Scrolling"
        "educational" -> "Educational"
        "neutral"     -> "Neutral"
        else          -> category
    }
    val isHarmfulCategory = category in listOf("brainrot", "toxic")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState       = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Text(
                text  = if (isHarmfulCategory) "${filtered.size} entries logged"
                        else "Content not individually logged",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            if (filtered.isEmpty()) {
                if (isHarmfulCategory) {
                    Text(
                        "No harmful content detected yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Text(
                        "Content details are only tracked for harmful categories. " +
                        "Educational and neutral screen time is counted but not logged individually.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                filtered.take(20).forEachIndexed { idx, entry ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color    = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                    ContentLogEntryRow(entry)
                }
            }
        }
    }
}

// ── Add child dialog ───────────────────────────────────────────────────────────

@Composable
private fun AddChildDialog(
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var childId by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title            = { Text("Add Child") },
        text             = {
            Column {
                Text("Enter the child's device ID to monitor.")
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value         = childId,
                    onValueChange = { childId = it },
                    label         = { Text("Child ID") },
                    singleLine    = true,
                    placeholder   = { Text("e.g. child_002") }
                )
            }
        },
        confirmButton = {
            Button(
                onClick  = { if (childId.isNotBlank()) onConfirm(childId.trim()) },
                enabled  = childId.isNotBlank()
            ) { Text("Add") }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ── Permission alerts card ─────────────────────────────────────────────────────

@Composable
private fun AlertsCard(alerts: List<PermissionAlertItem>) {
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors    = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector        = Icons.Outlined.Warning,
                    contentDescription = null,
                    tint               = MaterialTheme.colorScheme.onErrorContainer,
                    modifier           = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text       = "Child disabled a protection",
                    style      = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color      = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Spacer(Modifier.height(8.dp))
            alerts.distinctBy { it.permission }.forEach { alert ->
                Text(
                    text  = "• ${alert.permission.toAlertLabel()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
        }
    }
}

private fun String.toAlertLabel() = when (this) {
    "usage_stats"        -> "Usage Access was revoked"
    "accessibility"      -> "Accessibility Guard was disabled"
    "vpn"                -> "VPN Protection was turned off"
    "monitoring_stopped" -> "Monitoring service was stopped"
    else                 -> this
}

// ── Wellness status card ───────────────────────────────────────────────────────

@Composable
private fun WellnessCard(report: ReportResponse) {
    val isAlert = report.brainrotFraction() >= 0.5f
    val bgColor = if (isAlert) MaterialTheme.colorScheme.errorContainer
                  else MaterialTheme.colorScheme.primaryContainer
    val fgColor = if (isAlert) MaterialTheme.colorScheme.onErrorContainer
                  else MaterialTheme.colorScheme.onPrimaryContainer
    val icon    = if (isAlert) Icons.Outlined.Warning else Icons.Outlined.EmojiNature

    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors    = CardDefaults.cardColors(containerColor = bgColor),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(
            modifier          = Modifier.padding(20.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector        = icon,
                contentDescription = null,
                tint               = fgColor,
                modifier           = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text  = "Wellness Status",
                    style = MaterialTheme.typography.labelLarge,
                    color = fgColor.copy(alpha = 0.75f)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text       = report.wellnessTip,
                    style      = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color      = fgColor
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text  = "Total screen time today: ${report.totalSeconds().toDisplayTime()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = fgColor.copy(alpha = 0.75f)
                )
            }
        }
    }
}

// ── Screen time breakdown card ─────────────────────────────────────────────────

@Composable
private fun ScreenTimeCard(
    report: ReportResponse,
    contentLog: List<ContentEntry> = emptyList(),
    onCategoryClick: (String) -> Unit = {}
) {
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier          = Modifier.fillMaxWidth().clickable { onCategoryClick("brainrot") },
                verticalAlignment = Alignment.CenterVertically
            ) {
                LabelledProgressBar(
                    label    = "Mindless scrolling",
                    value    = report.totalBrainrotSec.toDisplayTime(),
                    progress = report.brainrotFraction(),
                    color    = Color(0xFFB07800),
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Outlined.KeyboardArrowRight,
                    contentDescription = "View details",
                    tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier          = Modifier.fillMaxWidth().clickable { onCategoryClick("educational") },
                verticalAlignment = Alignment.CenterVertically
            ) {
                LabelledProgressBar(
                    label    = "Educational",
                    value    = report.totalEducationalSec.toDisplayTime(),
                    progress = report.educationalFraction(),
                    color    = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Outlined.KeyboardArrowRight,
                    contentDescription = "View details",
                    tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier          = Modifier.fillMaxWidth().clickable { onCategoryClick("neutral") },
                verticalAlignment = Alignment.CenterVertically
            ) {
                LabelledProgressBar(
                    label    = "Neutral",
                    value    = report.totalNeutralSec.toDisplayTime(),
                    progress = if (report.totalSeconds() == 0) 0f
                               else report.totalNeutralSec.toFloat() / report.totalSeconds(),
                    color    = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    Icons.Outlined.KeyboardArrowRight,
                    contentDescription = "View details",
                    tint     = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

// ── Top apps card ──────────────────────────────────────────────────────────────

@Composable
private fun TopAppsCard(
    apps: List<AppStat>,
    onAppClick: (AppStat) -> Unit
) {
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            apps.take(5).forEachIndexed { idx, app ->
                AppStatRow(
                    appName      = app.appName,
                    timeDisplay  = app.totalSec.toDisplayTime(),
                    contentLabel = app.contentLabel,
                    onClick      = { onAppClick(app) }
                )
                if (idx < minOf(apps.size, 5) - 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

// ── Block toggle card ──────────────────────────────────────────────────────────

@Composable
private fun BlockToggleCard(
    blockActive: Boolean,
    isToggling: Boolean,
    onToggle: (Boolean) -> Unit,
    familyDns: Boolean,          // F7
    onFamilyDns: (Boolean) -> Unit  // F7
) {
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column {
            // Block social media row
            Row(
                modifier              = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector        = Icons.Outlined.Block,
                        contentDescription = null,
                        tint               = if (blockActive) MaterialTheme.colorScheme.error
                                             else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier           = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Block Social Media", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text  = if (blockActive) "Active — VPN blocking enabled"
                                    else "Inactive — all apps accessible",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isToggling) {
                    CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                } else {
                    Switch(checked = blockActive, onCheckedChange = onToggle)
                }
            }

            // F7 — Family-safe DNS row
            HorizontalDivider(
                Modifier.padding(horizontal = 20.dp),
                color = MaterialTheme.colorScheme.outlineVariant
            )
            Row(
                modifier              = Modifier
                    .fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
                verticalAlignment     = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector        = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint               = if (familyDns) MaterialTheme.colorScheme.primary
                                             else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier           = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("Family-safe DNS", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text  = if (familyDns) "CleanBrowsing — adult content blocked"
                                    else "Standard DNS (Google 8.8.8.8)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(checked = familyDns, onCheckedChange = onFamilyDns)
            }
        }
    }
}

// ── F5 — Zone emoji helper ─────────────────────────────────────────────────────

private fun zoneEmoji(zone: String) = when (zone) {
    "school" -> "🏫"
    "out"    -> "🌳"
    else     -> "🏠"
}

// ── F4 — Wellness Points log card ──────────────────────────────────────────────

@Composable
private fun PointsLogCard(points: Int, log: List<PointsLogEntry>) {
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors    = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("⭐", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(10.dp))
                Text(
                    "$points pts",
                    style      = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color      = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Spacer(Modifier.height(10.dp))
            val aggregated = log
                .groupBy { it.app }
                .map { (app, entries) -> app to entries.sumOf { it.delta } }
                .sortedByDescending { (_, total) -> kotlin.math.abs(total) }
                .take(8)
            aggregated.forEach { (app, totalDelta) ->
                val deltaText  = if (totalDelta > 0) "+$totalDelta" else "$totalDelta"
                val deltaColor = if (totalDelta > 0) Color(0xFF2E7D32) else Color(0xFFB00020)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        app,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        deltaText,
                        style      = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color      = deltaColor
                    )
                }
            }
        }
    }
}

// ── F6 — App rules card ────────────────────────────────────────────────────────

private data class AppRule(val label: String, val pkg: String)

private val POPULAR_APPS = listOf(
    AppRule("TikTok",     "com.zhiliaoapp.musically"),
    AppRule("Instagram",  "com.instagram.android"),
    AppRule("YouTube",    "com.google.android.youtube"),
    AppRule("Snapchat",   "com.snapchat.android"),
    AppRule("Twitter/X",  "com.twitter.android"),
    AppRule("Facebook",   "com.facebook.katana"),
)

@Composable
private fun AppRulesCard(
    guardedPackages: List<String>,
    onSetGuardedApps: (List<String>) -> Unit
) {
    val guardedSet = guardedPackages.toSet()
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                "Guarded Apps",
                style      = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Toggle apps to block via overlay and DNS.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            POPULAR_APPS.forEachIndexed { idx, app ->
                val isGuarded = app.pkg in guardedSet
                Row(
                    modifier          = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(app.label, style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = isGuarded,
                        onCheckedChange = { checked ->
                            val updated = if (checked) guardedSet + app.pkg
                                          else         guardedSet - app.pkg
                            onSetGuardedApps(updated.toList())
                        }
                    )
                }
                if (idx < POPULAR_APPS.size - 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

// ── Content log card ───────────────────────────────────────────────────────────

@Composable
private fun ContentLogCard(entries: List<ContentEntry>) {
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                "Content Log",
                style      = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Last 10 harmful content detections",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            if (entries.isEmpty()) {
                Text(
                    "No harmful content detected today",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                entries.take(10).forEachIndexed { idx, entry ->
                    if (idx > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 8.dp),
                            color    = MaterialTheme.colorScheme.outlineVariant
                        )
                    }
                    ContentLogEntryRow(entry)
                }
            }
        }
    }
}

@Composable
private fun ContentLogEntryRow(entry: ContentEntry) {
    var expanded by remember { mutableStateOf(false) }

    val labelColor = when (entry.contentLabel) {
        "toxic"    -> Color(0xFFB00020)
        "brainrot" -> Color(0xFFB07800)
        else       -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val timeStr = remember(entry.ts) {
        val sdf = java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
        sdf.format(java.util.Date((entry.ts * 1000).toLong()))
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier          = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = labelColor.copy(alpha = 0.12f)),
                    shape  = MaterialTheme.shapes.small,
                ) {
                    Text(
                        entry.contentLabel,
                        style    = MaterialTheme.typography.labelSmall,
                        color    = labelColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    entry.appName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                timeStr,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (entry.snippet.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text     = entry.snippet,
                style    = MaterialTheme.typography.bodySmall,
                color    = MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = if (expanded) TextOverflow.Clip else TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded }
            )
        }
    }
}

// ── Empty / skeleton states ────────────────────────────────────────────────────

@Composable
private fun EmptyStateCard() {
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        colors    = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Column(
            modifier            = Modifier
                .fillMaxWidth()
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector        = Icons.Outlined.SentimentSatisfied,
                contentDescription = null,
                tint               = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier           = Modifier.size(40.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text  = "No data yet",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text  = "Start the child app and sync to see stats here.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }
    }
}

// ── Privacy / GDPR card ────────────────────────────────────────────────────────

@Composable
private fun DeleteDataCard(onDelete: () -> Unit) {
    Card(
        modifier  = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        elevation = CardDefaults.cardElevation(0.dp)
    ) {
        Row(
            modifier          = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Delete All Child Data",
                    style      = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "Erase all usage history, content logs, and points from the server (GDPR).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            OutlinedButton(
                onClick = onDelete,
                colors  = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                )
            ) { Text("Delete") }
        }
    }
}

@Composable
private fun SkeletonContent() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        SkeletonCard(height = 120.dp)
        SkeletonCard(height = 160.dp)
        SkeletonCard(height = 80.dp)
    }
}
