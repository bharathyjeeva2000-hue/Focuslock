package com.focuslock.app.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.focuslock.app.data.preferences.AppThemeMode
import com.focuslock.app.ui.theme.AmberPause
import com.focuslock.app.ui.theme.MintGuard
import com.focuslock.app.util.PermissionChecker

@Composable
fun SettingsScreen(viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val health = state.permissionHealth
    val progress = health.setupCompletedCount.toFloat() / health.setupTotalCount.toFloat()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Permission Setup Progress", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "${health.setupCompletedCount} / ${health.setupTotalCount}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }

        item {
            PermissionCard(
                title = "Accessibility Service",
                status = if (health.accessibilityEnabled) "Enabled" else "Required",
                isGranted = health.accessibilityEnabled,
                explanation = "Required to detect when a protected app opens and automatically return to the home screen when its session expires. FocusLock never reads screen content or keystrokes.",
                buttonLabel = if (health.accessibilityEnabled) "Manage Accessibility" else "Enable Accessibility",
                onAction = {
                    context.startActivity(PermissionChecker.accessibilitySettingsIntent())
                }
            )
        }

        item {
            PermissionCard(
                title = "Usage Access",
                status = if (health.usageStatsEnabled) "Enabled" else "Required",
                isGranted = health.usageStatsEnabled,
                explanation = "Used to verify foreground app state across service restarts and ensure accurate session accounting.",
                buttonLabel = if (health.usageStatsEnabled) "Manage Usage Access" else "Grant Usage Access",
                onAction = {
                    context.startActivity(PermissionChecker.usageAccessSettingsIntent())
                }
            )
        }

        item {
            PermissionCard(
                title = "Notifications",
                status = if (health.notificationsEnabled) "Enabled" else "Recommended",
                isGranted = health.notificationsEnabled,
                explanation = "Keeps the FocusLock protection status notification visible so Android does not terminate active session timers.",
                buttonLabel = if (health.notificationsEnabled) "Notification Settings" else "Allow Notifications",
                onAction = {
                    if (!health.notificationsEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.startActivity(PermissionChecker.notificationSettingsIntent(context))
                    }
                }
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Battery & Background Reliability", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = if (health.batteryOptimizationIgnored) "Unrestricted" else "Optimized",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (health.batteryOptimizationIgnored) MintGuard else AmberPause
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "On Motorola (MyUX) and Android devices, set FocusLock's battery usage to 'Unrestricted' so background session countdowns are never paused by Adaptive Battery.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(PermissionChecker.batteryOptimizationIntent(context))
                                }.onFailure {
                                    context.startActivity(PermissionChecker.appDetailsSettingsIntent(context))
                                }
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Disable Battery Optimization")
                        }
                        OutlinedButton(
                            onClick = {
                                context.startActivity(PermissionChecker.appDetailsSettingsIntent(context))
                            },
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("App Info")
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Daily Reset Schedule", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Resets independently at 00:00 local midnight (${state.timezoneId}). Last verified reset date: ${state.lastResetDate}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Appearance Theme", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.label) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("About FocusLock v1.0.0", style = MaterialTheme.typography.titleMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Privacy-first on-device session enforcement. All usage logs stay locally on your phone.\n\nPlatform Limitation Disclosure: Standard Android applications cannot prevent a user from revoking Accessibility permissions, force-stopping the app in System Settings, or uninstalling the blocker.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(
    title: String,
    status: String,
    isGranted: Boolean,
    explanation: String,
    buttonLabel: String,
    onAction: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = status,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isGranted) MintGuard else AmberPause
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = explanation,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(10.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(buttonLabel)
            }
        }
    }
}
