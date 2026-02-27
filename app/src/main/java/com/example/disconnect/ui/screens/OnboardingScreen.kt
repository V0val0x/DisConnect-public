package com.example.disconnect.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Forest
import androidx.compose.material.icons.outlined.SupervisedUserCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.disconnect.data.PreferencesManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun OnboardingScreen(
    prefs: PreferencesManager,
    onParentMode: () -> Unit,
    onChildMode: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var serverIp         by remember { mutableStateOf(PreferencesManager.DEFAULT_SERVER_IP) }
    var childId          by remember { mutableStateOf(PreferencesManager.DEFAULT_CHILD_ID) }
    var parentPin        by remember { mutableStateOf("") }
    var parentPinConfirm by remember { mutableStateOf("") }
    var pinError         by remember { mutableStateOf<String?>(null) }
    var formVisible      by remember { mutableStateOf(false) }
    var showConsentDialog by remember { mutableStateOf(false) }

    // Stagger the form reveal so the headline appears first
    LaunchedEffect(Unit) {
        delay(300)
        formVisible = true
    }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(56.dp))

            // ── Hero ──────────────────────────────────────────────────────────
            Icon(
                imageVector = Icons.Outlined.Forest,
                contentDescription = null,
                tint     = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text  = "DisConnect",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text  = "Healthy Dopamine for the whole family",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(40.dp))

            // ── Connection form (animated slide-in) ───────────────────────────
            AnimatedVisibility(
                visible       = formVisible,
                enter         = fadeIn(tween(400)) +
                        slideInVertically(tween(400)) { it / 3 }
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text  = "Connect to server",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value         = serverIp,
                        onValueChange = { serverIp = it },
                        label         = { Text("Server IP") },
                        placeholder   = { Text("10.0.2.2") },
                        singleLine    = true,
                        modifier      = Modifier.fillMaxWidth(),
                        supportingText = { Text("Default: 10.0.2.2 (Android emulator)") }
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value         = childId,
                        onValueChange = { childId = it },
                        label         = { Text("Child device ID") },
                        placeholder   = { Text("child_001") },
                        singleLine    = true,
                        modifier      = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(24.dp))

                    // ── Parent PIN ────────────────────────────────────────────
                    Text(
                        text  = "Parent lock PIN",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text  = "Set a PIN on the parent device. The child must enter it to stop monitoring.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value         = parentPin,
                        onValueChange = { parentPin = it; pinError = null },
                        label         = { Text("4-digit PIN") },
                        singleLine    = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        modifier      = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value         = parentPinConfirm,
                        onValueChange = { parentPinConfirm = it; pinError = null },
                        label         = { Text("Confirm PIN") },
                        singleLine    = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        isError       = pinError != null,
                        supportingText = pinError?.let { err -> { Text(err, color = MaterialTheme.colorScheme.error) } },
                        modifier      = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(32.dp))

                    // ── Mode cards ────────────────────────────────────────────
                    Text(
                        text  = "Select your role",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier              = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ModeCard(
                            modifier    = Modifier.weight(1f),
                            title       = "Parent",
                            description = "Monitor & manage your child's screen time",
                            icon        = Icons.Outlined.SupervisedUserCircle,
                            onClick     = {
                                if (parentPin.length < 4) {
                                    pinError = "PIN must be at least 4 digits"
                                    return@ModeCard
                                }
                                if (parentPin != parentPinConfirm) {
                                    pinError = "PINs do not match"
                                    return@ModeCard
                                }
                                scope.launch {
                                    prefs.setParentPin(parentPin)
                                    prefs.saveOnboarding(serverIp, childId, "parent")
                                    onParentMode()
                                }
                            }
                        )
                        ModeCard(
                            modifier    = Modifier.weight(1f),
                            title       = "Child",
                            description = "Protected device with wellness monitoring",
                            icon        = Icons.Outlined.ChildCare,
                            onClick     = { showConsentDialog = true }
                        )
                    }
                }
            }

            Spacer(Modifier.height(32.dp))
        }
    }

    // ── Child monitoring consent dialog ───────────────────────────────────────
    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            title = { Text("Monitoring Notice") },
            text  = {
                Text(
                    "This app will monitor your screen usage, classify the content you view " +
                    "(using on-device AI), and share a summary with your parent. " +
                    "No screenshots or personal data leave this device."
                )
            },
            confirmButton = {
                Button(onClick = {
                    showConsentDialog = false
                    scope.launch {
                        prefs.saveOnboarding(serverIp, childId, "child")
                        onChildMode()
                    }
                }) { Text("I Understand — Continue") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showConsentDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ModeCard(
    title: String,
    description: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick  = onClick,
        modifier = modifier,
        colors   = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier            = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector        = icon,
                contentDescription = null,
                tint               = MaterialTheme.colorScheme.primary,
                modifier           = Modifier.size(36.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text       = title,
                style      = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color      = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text  = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
            )
        }
    }
}
