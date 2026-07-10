package com.example.braindetox.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.braindetox.core.PermissionHelper
import com.example.braindetox.domain.SocialMediaApps
import com.example.braindetox.domain.model.BlockedApp
import com.example.braindetox.domain.model.Difficulty
import com.example.braindetox.ui.viewmodel.SettingsViewModel
import com.example.braindetox.ui.viewmodel.ViewModelFactory
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel = viewModel(factory = ViewModelFactory())
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    var showAddApps by remember { mutableStateOf(false) }

    // Confirmation dialog state
    var confirmDialogApp by remember { mutableStateOf<BlockedApp?>(null) }
    var confirmDialogNewLimit by remember { mutableIntStateOf(0) }

    // Show confirmation dialog when a limit change is pending
    if (confirmDialogApp != null) {
        val app = confirmDialogApp!!
        AlertDialog(
            onDismissRequest = { confirmDialogApp = null },
            title = { Text("Change Daily Limit") },
            text = {
                Text(
                    "Change ${app.displayName} daily limit from " +
                    "${app.dailyLimitMinutes} minutes to $confirmDialogNewLimit minutes?"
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
        topBar = { TopAppBar(title = { Text("Settings") }) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Text("Permissions", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                PermissionRow("Usage Access", PermissionHelper.hasUsageStatsPermission(context)) {
                    PermissionHelper.openUsageStatsSettings(context)
                }
                PermissionRow("Accessibility", PermissionHelper.isAccessibilityServiceEnabled(context)) {
                    PermissionHelper.openAccessibilitySettings(context)
                }
                PermissionRow("Overlay", PermissionHelper.canDrawOverlays(context)) {
                    PermissionHelper.openOverlaySettings(context)
                }
                PermissionRow("Battery", PermissionHelper.isBatteryOptimizationIgnored(context)) {
                    PermissionHelper.openBatteryOptimizationSettings(context)
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Blocked Apps", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    TextButton(onClick = { showAddApps = !showAddApps }) {
                        Text(if (showAddApps) "Done" else "Add Apps")
                    }
                }
            }

            if (showAddApps) {
                items(SocialMediaApps.PRESETS) { preset ->
                    val alreadyAdded = state.blockedApps.any { it.packageName == preset.packageName }
                    FilterChip(
                        selected = alreadyAdded,
                        onClick = {
                            if (!alreadyAdded) {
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
                            }
                        },
                        label = { Text(preset.displayName) },
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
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
                Text("Math Challenge", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
}

@Composable
private fun PermissionRow(label: String, granted: Boolean, onFix: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label: ${if (granted) "Granted" else "Not granted"}")
        if (!granted) TextButton(onClick = onFix) { Text("Enable") }
    }
}

@Composable
private fun BlockedAppSettingsCard(
    app: BlockedApp,
    onToggle: (Boolean) -> Unit,
    onLimitChange: (Int) -> Unit,
    onDisplayModeChange: (com.example.braindetox.domain.model.DisplayMode) -> Unit,
    onReelLimitChange: (Int?) -> Unit,
    onRemove: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(app.displayName, fontWeight = FontWeight.SemiBold)
                Switch(checked = app.isBlocked, onCheckedChange = onToggle)
            }
            Text("Daily limit (minutes)", style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SocialMediaApps.TIMER_PRESETS.forEach { min ->
                    FilterChip(
                        selected = app.dailyLimitMinutes == min,
                        onClick = { onLimitChange(min) },
                        label = { Text("$min") }
                    )
                }
            }

            if (app.packageName == "com.instagram.android") {
                androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                Text("Enforcement Mode", style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FilterChip(
                        selected = app.displayMode == com.example.braindetox.domain.model.DisplayMode.TIMER,
                        onClick = { onDisplayModeChange(com.example.braindetox.domain.model.DisplayMode.TIMER) },
                        label = { Text("Timer Only") }
                    )
                    FilterChip(
                        selected = app.displayMode == com.example.braindetox.domain.model.DisplayMode.REEL_COUNTER,
                        onClick = { onDisplayModeChange(com.example.braindetox.domain.model.DisplayMode.REEL_COUNTER) },
                        label = { Text("Timer + Reels") }
                    )
                }

                if (app.displayMode == com.example.braindetox.domain.model.DisplayMode.REEL_COUNTER) {
                    androidx.compose.foundation.layout.Spacer(Modifier.padding(top = 8.dp))
                    Text("Daily Reel Limit", style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(10, 20, 50, 100).forEach { limit ->
                            FilterChip(
                                selected = app.dailyReelLimit == limit,
                                onClick = { onReelLimitChange(limit) },
                                label = { Text("$limit") }
                            )
                        }
                    }
                }
            }

            TextButton(onClick = onRemove) { Text("Remove", color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun DifficultySelector(current: Difficulty, onSelect: (Difficulty) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Difficulty.entries.forEach { d ->
            FilterChip(
                selected = current == d,
                onClick = { onSelect(d) },
                label = { Text(d.name.lowercase().replaceFirstChar { it.uppercase() }) }
            )
        }
    }
}

@Composable
private fun ChipRow(label: String, options: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { opt ->
            FilterChip(
                selected = selected == opt,
                onClick = { onSelect(opt) },
                label = { Text("$opt") }
            )
        }
    }
}
