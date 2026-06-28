package com.example.braindetox.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.braindetox.core.PermissionHelper
import com.example.braindetox.domain.SocialMediaApps
import com.example.braindetox.domain.model.Difficulty
import com.example.braindetox.ui.viewmodel.OnboardingViewModel
import com.example.braindetox.ui.viewmodel.ViewModelFactory

private const val TOTAL_STEPS = 5

@Composable
fun OnboardingScreen(
    onComplete: () -> Unit,
    viewModel: OnboardingViewModel = viewModel(factory = ViewModelFactory())
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LinearProgressIndicator(
            progress = { (state.step + 1).toFloat() / TOTAL_STEPS },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(24.dp))

        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when (state.step) {
                0 -> WelcomeStep()
                1 -> PermissionsStep(context)
                2 -> AppSelectionStep(state, viewModel)
                3 -> TimerStep(state, viewModel)
                4 -> ChallengeStep(state, viewModel)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            if (state.step > 0) {
                OutlinedButton(onClick = { viewModel.prevStep() }) { Text("Back") }
            } else {
                Spacer(Modifier.weight(1f))
            }

            if (state.step < TOTAL_STEPS - 1) {
                Button(
                    onClick = { viewModel.nextStep() },
                    enabled = state.step != 2 || state.selectedApps.isNotEmpty()
                ) { Text("Next") }
            } else {
                Button(
                    onClick = { viewModel.completeOnboarding(onComplete) },
                    enabled = !state.isCompleting
                ) {
                    if (state.isCompleting) CircularProgressIndicator()
                    else Text("Get Started")
                }
            }
        }
    }
}

@Composable
private fun WelcomeStep() {
    Text("Welcome to Brain Detox", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(16.dp))
    Text(
        "Reduce mindless scrolling with daily limits and math challenges that help you make mindful choices.",
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge
    )
}

@Composable
private fun PermissionsStep(context: android.content.Context) {
    Text("Enable Permissions", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    Text("Brain Detox needs a few permissions to monitor and gently block apps when you hit your limits.")
    Spacer(Modifier.height(16.dp))
    PermissionButton("Usage Access", PermissionHelper.hasUsageStatsPermission(context)) {
        PermissionHelper.openUsageStatsSettings(context)
    }
    PermissionButton("Accessibility Service", PermissionHelper.isAccessibilityServiceEnabled(context)) {
        PermissionHelper.openAccessibilitySettings(context)
    }
    PermissionButton("Battery Optimization", PermissionHelper.isBatteryOptimizationIgnored(context)) {
        PermissionHelper.openBatteryOptimizationSettings(context)
    }
}

@Composable
private fun PermissionButton(label: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label ${if (granted) "✓" else ""}")
        if (!granted) Button(onClick = onClick) { Text("Enable") }
    }
}

@Composable
private fun AppSelectionStep(state: OnboardingViewModel.UiState, viewModel: OnboardingViewModel) {
    Text("Select Apps to Monitor", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    SocialMediaApps.PRESETS.forEach { preset ->
        val selected = state.selectedApps.containsKey(preset.packageName)
        FilterChip(
            selected = selected,
            onClick = { viewModel.toggleApp(preset.packageName, preset.displayName) },
            label = { Text(preset.displayName) },
            modifier = Modifier.padding(vertical = 4.dp)
        )
    }
}

@Composable
private fun TimerStep(state: OnboardingViewModel.UiState, viewModel: OnboardingViewModel) {
    Text("Set Daily Limits", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    state.selectedApps.forEach { (pkg, name) ->
        Text(name, fontWeight = FontWeight.Medium)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SocialMediaApps.TIMER_PRESETS.forEach { min ->
                FilterChip(
                    selected = (state.appLimits[pkg] ?: 30) == min,
                    onClick = { viewModel.setAppLimit(pkg, min) },
                    label = { Text("$min min") }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ChallengeStep(state: OnboardingViewModel.UiState, viewModel: OnboardingViewModel) {
    Text("Configure Math Challenges", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
    Spacer(Modifier.height(12.dp))
    Text("Difficulty")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Difficulty.entries.forEach { d ->
            FilterChip(
                selected = state.difficulty == d,
                onClick = { viewModel.setDifficulty(d) },
                label = { Text(d.name.lowercase().replaceFirstChar { it.uppercase() }) }
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("Questions per challenge")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SocialMediaApps.QUESTION_COUNTS.forEach { c ->
            FilterChip(
                selected = state.questionsCount == c,
                onClick = { viewModel.setQuestions(c) },
                label = { Text("$c") }
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Text("Time reward (minutes)")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        SocialMediaApps.REWARD_MINUTES.forEach { m ->
            FilterChip(
                selected = state.rewardMinutes == m,
                onClick = { viewModel.setReward(m) },
                label = { Text("$m") }
            )
        }
    }
}
