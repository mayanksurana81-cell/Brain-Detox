package com.example.braindetox.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.braindetox.core.PermissionHelper
import com.example.braindetox.domain.SocialMediaApps
import com.example.braindetox.domain.model.BlockedApp
import com.example.braindetox.domain.model.Difficulty
import com.example.braindetox.domain.model.DisplayMode
import com.example.braindetox.ui.components.AppIconBadge
import com.example.braindetox.ui.components.DetoxCard
import com.example.braindetox.ui.components.DetoxPillChip
import com.example.braindetox.ui.components.PermissionStatusCard
import com.example.braindetox.ui.viewmodel.SettingsViewModel
import com.example.braindetox.ui.viewmodel.ViewModelFactory
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel(factory = ViewModelFactory())
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var showAddApps by remember { mutableStateOf(false) }

    var hasUsageStats by remember { mutableStateOf(PermissionHelper.hasUsageStatsPermission(context)) }
    var hasAccessibility by remember { mutableStateOf(PermissionHelper.isAccessibilityServiceEnabled(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionHelper.canDrawOverlays(context)) }
    var hasBatteryOpt by remember { mutableStateOf(PermissionHelper.isBatteryOptimizationIgnored(context)) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasUsageStats = PermissionHelper.hasUsageStatsPermission(context)
                hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(context)
                hasOverlay = PermissionHelper.canDrawOverlays(context)
                hasBatteryOpt = PermissionHelper.isBatteryOptimizationIgnored(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Confirmation dialog state
    var confirmDialogApp by remember { mutableStateOf<BlockedApp?>(null) }
    var confirmDialogNewLimit by remember { mutableIntStateOf(0) }

    // Show confirmation dialog when a limit change is pending
    if (confirmDialogApp != null) {
        val app = confirmDialogApp!!
        AlertDialog(
            onDismissRequest = { confirmDialogApp = null },
            title = { Text("Change Daily Limit?") },
            text = {
                Text(
                    "Change ${app.displayName} daily limit from ${app.dailyLimitMinutes} min " +
                        "to $confirmDialogNewLimit min?"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateAppLimit(app, confirmDialogNewLimit)
                        confirmDialogApp = null
                    }
                ) {
                    Text("Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDialogApp = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings", fontWeight = FontWeight.Bold) }) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Text("Permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            item {
                PermissionStatusCard(
                    title = "Usage Access",
                    description = "Tracks daily screen time for monitored apps.",
                    granted = hasUsageStats,
                    onEnable = { PermissionHelper.openUsageStatsSettings(context) }
                )
            }
            item {
                PermissionStatusCard(
                    title = "Accessibility Service",
                    description = "Detects app switches to enforce limits immediately.",
                    granted = hasAccessibility,
                    onEnable = { PermissionHelper.openAccessibilitySettings(context) }
                )
            }
            item {
                PermissionStatusCard(
                    title = "Display Over Other Apps",
                    description = "Shows the blocking screen when a daily limit is reached.",
                    granted = hasOverlay,
                    onEnable = { PermissionHelper.openOverlaySettings(context) }
                )
            }
            item {
                PermissionStatusCard(
                    title = "Battery Optimization",
                    description = "Keeps monitoring active reliably in the background.",
                    granted = hasBatteryOpt,
                    onEnable = { PermissionHelper.openBatteryOptimizationSettings(context) }
                )
            }

            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Blocked Apps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showAddApps = !showAddApps }) {
                        Text(if (showAddApps) "Done" else "+ Add App")
                    }
                }
            }

            if (showAddApps) {
                val existingPkgs = state.blockedApps.map { it.packageName }.toSet()
                val available = SocialMediaApps.PRESETS.filter { it.packageName !in existingPkgs }
                item {
                    DetoxCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (available.isEmpty()) "All preset apps are already added." else "Tap an app to add:",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (available.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    available.forEach { preset ->
                                        DetoxPillChip(
                                            selected = false,
                                            onClick = {
                                                viewModel.addApp(
                                                    BlockedApp(
                                                        packageName = preset.packageName,
                                                        displayName = preset.displayName,
                                                        dailyLimitMinutes = 30,
                                                        remainingMinutesToday = 30,
                                                        isBlocked = true,
                                                        lastResetDate = LocalDate.now()
                                                    )
                                                )
                                            },
                                            label = "+ ${preset.displayName}"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(state.blockedApps) { app ->
                BlockedAppSettingsCard(
                    app = app,
                    onToggle = { viewModel.toggleAppBlocked(app, it) },
                    onLimitChange = { newLimit ->
                        confirmDialogApp = app
                        confirmDialogNewLimit = newLimit
                    },
                    onDisplayModeChange = { mode -> viewModel.updateAppDisplayMode(app, mode) },
                    onReelLimitChange = { limit -> viewModel.updateAppReelLimit(app, limit) },
                    onRemove = { viewModel.removeApp(app) }
                )
            }

            item {
                Spacer(Modifier.height(4.dp))
                Text("Math Challenge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            item {
                DetoxCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        DifficultySelector(state.challengeSettings.difficulty) {
                            viewModel.updateChallengeSettings(state.challengeSettings.copy(difficulty = it))
                        }
                        ChipRow("Questions", SocialMediaApps.QUESTION_COUNTS, state.challengeSettings.questionsPerChallenge) {
                            viewModel.updateChallengeSettings(state.challengeSettings.copy(questionsPerChallenge = it))
                        }
                        ChipRow("Reward (min)", SocialMediaApps.REWARD_MINUTES, state.challengeSettings.minutesRewardPerChallenge) {
                            viewModel.updateChallengeSettings(state.challengeSettings.copy(minutesRewardPerChallenge = it))
                        }
                    }
                }
            }

            item {
                DebugGeminiConnectivitySection()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BlockedAppSettingsCard(
    app: BlockedApp,
    onToggle: (Boolean) -> Unit,
    onLimitChange: (Int) -> Unit,
    onDisplayModeChange: (DisplayMode) -> Unit,
    onReelLimitChange: (Int?) -> Unit,
    onRemove: () -> Unit
) {
    DetoxCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    AppIconBadge(packageName = app.packageName, sizeDp = 32)
                    Text(
                        text = app.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(checked = app.isBlocked, onCheckedChange = onToggle)
                    IconButton(onClick = onRemove) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove ${app.displayName}",
                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Text(
                text = "Daily limit",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SocialMediaApps.TIMER_PRESETS.forEach { min ->
                    DetoxPillChip(
                        selected = app.dailyLimitMinutes == min,
                        onClick = { onLimitChange(min) },
                        label = "$min min"
                    )
                }
            }

            if (app.packageName == "com.instagram.android") {
                Text(
                    text = "Enforcement Mode",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetoxPillChip(
                        selected = app.displayMode == DisplayMode.TIMER,
                        onClick = { onDisplayModeChange(DisplayMode.TIMER) },
                        label = "Timer Only"
                    )
                    DetoxPillChip(
                        selected = app.displayMode == DisplayMode.REEL_COUNTER,
                        onClick = { onDisplayModeChange(DisplayMode.REEL_COUNTER) },
                        label = "Timer + Reels"
                    )
                }

                if (app.displayMode == DisplayMode.REEL_COUNTER) {
                    Text(
                        text = "Daily Reel Limit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(10, 20, 50, 100).forEach { limit ->
                            DetoxPillChip(
                                selected = app.dailyReelLimit == limit,
                                onClick = { onReelLimitChange(limit) },
                                label = "$limit"
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DifficultySelector(selected: Difficulty, onSelect: (Difficulty) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "Difficulty",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Difficulty.entries.forEach { d ->
                DetoxPillChip(
                    selected = selected == d,
                    onClick = { onSelect(d) },
                    label = d.name.lowercase().replaceFirstChar { it.uppercase() }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(title: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { opt ->
                DetoxPillChip(
                    selected = selected == opt,
                    onClick = { onSelect(opt) },
                    label = "$opt"
                )
            }
        }
    }
}
