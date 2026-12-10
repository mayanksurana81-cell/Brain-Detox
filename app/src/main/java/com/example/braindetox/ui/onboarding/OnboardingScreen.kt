package com.example.braindetox.ui.onboarding

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.braindetox.core.PermissionHelper
import com.example.braindetox.domain.SocialMediaApps
import com.example.braindetox.domain.model.Difficulty
import com.example.braindetox.ui.components.AppIconBadge
import com.example.braindetox.ui.components.DetoxCard
import com.example.braindetox.ui.components.DetoxPillChip
import com.example.braindetox.ui.components.PermissionStatusCard
import com.example.braindetox.ui.viewmodel.OnboardingViewModel
import com.example.braindetox.ui.viewmodel.ViewModelFactory

private const val TOTAL_STEPS = 5

private val STEP_TITLES = listOf(
    "Welcome",
    "Permissions",
    "Select Apps",
    "Daily Limits",
    "Math Challenges"
)

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    viewModel: OnboardingViewModel = viewModel(factory = ViewModelFactory())
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    var hasUsageStats by remember { mutableStateOf(PermissionHelper.hasUsageStatsPermission(context)) }
    var hasAccessibility by remember { mutableStateOf(PermissionHelper.isAccessibilityServiceEnabled(context)) }
    var hasBatteryOpt by remember { mutableStateOf(PermissionHelper.isBatteryOptimizationIgnored(context)) }
    var hasOverlay by remember { mutableStateOf(PermissionHelper.canDrawOverlays(context)) }
    var showMissingPermissionsDialog by remember { mutableStateOf(false) }

    fun refreshPermissions() {
        hasUsageStats = PermissionHelper.hasUsageStatsPermission(context)
        hasAccessibility = PermissionHelper.isAccessibilityServiceEnabled(context)
        hasBatteryOpt = PermissionHelper.isBatteryOptimizationIgnored(context)
        hasOverlay = PermissionHelper.canDrawOverlays(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    if (showMissingPermissionsDialog) {
        val missingReasons = buildList {
            if (!hasUsageStats) {
                add("Usage Access" to "Brain Detox needs this permission to track how much time you spend in each app.")
            }
            if (!hasAccessibility) {
                add("Accessibility Service" to "Brain Detox needs this permission to detect which app you're using and block it when your limit is reached.")
            }
            if (!hasBatteryOpt) {
                add("Battery Optimization" to "This permission helps Brain Detox keep monitoring your app usage even when you're not actively using Brain Detox.")
            }
            if (!hasOverlay) {
                add("Display over other apps" to "Brain Detox needs this permission to show the blocking screen over an app when your time limit is reached.")
            }
        }
        AlertDialog(
            onDismissRequest = { showMissingPermissionsDialog = false },
            title = { Text("Permissions Required", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    missingReasons.forEach { (title, reason) ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showMissingPermissionsDialog = false }) {
                    Text("Enable Permissions")
                }
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OnboardingProgressHeader(
                step = state.step,
                totalSteps = TOTAL_STEPS,
                stepTitle = STEP_TITLES.getOrElse(state.step) { "" }
            )
            Spacer(Modifier.height(24.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (state.step) {
                    0 -> WelcomeStep()
                    1 -> PermissionsStep(
                        context = context,
                        hasUsageStats = hasUsageStats,
                        hasAccessibility = hasAccessibility,
                        hasBatteryOpt = hasBatteryOpt,
                        hasOverlay = hasOverlay
                    )
                    2 -> AppSelectionStep(state, viewModel)
                    3 -> TimerStep(state, viewModel)
                    4 -> ChallengeStep(state, viewModel)
                }
            }

            Spacer(Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (state.step > 0) {
                    OutlinedButton(
                        onClick = { viewModel.prevStep() },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text("Back", fontWeight = FontWeight.SemiBold)
                    }
                }

                if (state.step < TOTAL_STEPS - 1) {
                    Button(
                        onClick = {
                            if (state.step == 1) {
                                refreshPermissions()
                                if (PermissionHelper.allCriticalPermissionsGranted(context)) {
                                    viewModel.nextStep()
                                } else {
                                    showMissingPermissionsDialog = true
                                }
                            } else {
                                viewModel.nextStep()
                            }
                        },
                        enabled = state.step != 2 || state.selectedApps.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Next", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = { viewModel.completeOnboarding(onComplete) },
                        enabled = !state.isCompleting,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        if (state.isCompleting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Text("Get Started", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnboardingProgressHeader(
    step: Int,
    totalSteps: Int,
    stepTitle: String
) {
    val progress = (step + 1).toFloat() / totalSteps
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Step ${step + 1} of $totalSteps",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = stepTitle,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun WelcomeStep() {
    Spacer(Modifier.height(32.dp))
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Psychology,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        )
    }
    Spacer(Modifier.height(28.dp))
    Text(
        text = "Welcome to Brain Detox",
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        color = MaterialTheme.colorScheme.onBackground
    )
    Spacer(Modifier.height(14.dp))
    Text(
        text = "Reduce mindless scrolling with daily limits and math challenges that help you make mindful choices.",
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun PermissionsStep(
    context: Context,
    hasUsageStats: Boolean,
    hasAccessibility: Boolean,
    hasBatteryOpt: Boolean,
    hasOverlay: Boolean
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Enable Permissions",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "All four permissions below are required so Brain Detox can monitor and block apps reliably.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))

        PermissionStatusCard(
            title = "Usage Access",
            description = "If a list opens, find and enable Brain Detox.",
            granted = hasUsageStats,
            onEnable = { PermissionHelper.openUsageStatsSettings(context) }
        )
        PermissionStatusCard(
            title = "Accessibility Service",
            description = "Open Accessibility → Downloaded apps → Brain Detox → Turn on.",
            granted = hasAccessibility,
            onEnable = { PermissionHelper.openAccessibilitySettings(context) }
        )
        PermissionStatusCard(
            title = "Battery Optimization",
            description = "Allow Brain Detox to stay active in the background.",
            granted = hasBatteryOpt,
            onEnable = { PermissionHelper.openBatteryOptimizationSettings(context) }
        )
        PermissionStatusCard(
            title = "Display over other apps",
            description = "Enable the toggle so the blocking screen can appear.",
            granted = hasOverlay,
            onEnable = { PermissionHelper.openOverlaySettings(context) }
        )
    }
}

@Composable
private fun AppSelectionStep(
    state: OnboardingViewModel.UiState,
    viewModel: OnboardingViewModel
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Select Apps to Monitor",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Choose at least one app you want to set daily limits for.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))

        val rows = SocialMediaApps.PRESETS.chunked(2)
        rows.forEach { pair ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                pair.forEach { preset ->
                    val selected = state.selectedApps.containsKey(preset.packageName)
                    AppSelectionGridCard(
                        packageName = preset.packageName,
                        displayName = preset.displayName,
                        selected = selected,
                        onClick = { viewModel.toggleApp(preset.packageName, preset.displayName) },
                        modifier = Modifier.weight(1f)
                    )
                }
                if (pair.size == 1) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppSelectionGridCard(
    packageName: String,
    displayName: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppIconBadge(packageName = packageName, sizeDp = 36)
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Text(
                text = displayName,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerStep(
    state: OnboardingViewModel.UiState,
    viewModel: OnboardingViewModel
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Set Daily Limits",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Choose how many minutes per day you allow yourself for each app.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))

        state.selectedApps.forEach { (pkg, name) ->
            val current = state.appLimits[pkg] ?: 30
            DetoxCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AppIconBadge(packageName = pkg, sizeDp = 32)
                        Text(
                            text = name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SocialMediaApps.TIMER_PRESETS.forEach { min ->
                            DetoxPillChip(
                                selected = current == min,
                                onClick = { viewModel.setAppLimit(pkg, min) },
                                label = "$min min"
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
private fun ChallengeStep(
    state: OnboardingViewModel.UiState,
    viewModel: OnboardingViewModel
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Configure Math Challenges",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "When you hit a daily limit, solve a quick math challenge to earn extra minutes.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(4.dp))

        DetoxCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Difficulty",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Controls the complexity of math problems.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Difficulty.entries.forEach { d ->
                        DetoxPillChip(
                            selected = state.difficulty == d,
                            onClick = { viewModel.setDifficulty(d) },
                            label = d.name.lowercase().replaceFirstChar { it.uppercase() }
                        )
                    }
                }
            }
        }

        DetoxCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Questions per challenge",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Number of correct answers required to unlock extra time.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocialMediaApps.QUESTION_COUNTS.forEach { q ->
                        DetoxPillChip(
                            selected = state.questionsCount == q,
                            onClick = { viewModel.setQuestions(q) },
                            label = "$q"
                        )
                    }
                }
            }
        }

        DetoxCard {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Time reward (minutes)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Extra minutes granted after completing a challenge.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SocialMediaApps.REWARD_MINUTES.forEach { r ->
                        DetoxPillChip(
                            selected = state.rewardMinutes == r,
                            onClick = { viewModel.setReward(r) },
                            label = "$r min"
                        )
                    }
                }
            }
        }
    }
}
