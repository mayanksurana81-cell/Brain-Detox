package com.example.braindetox.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.braindetox.domain.model.DailyUsageSummary
import com.example.braindetox.ui.viewmodel.StatisticsViewModel
import com.example.braindetox.ui.viewmodel.ViewModelFactory
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    viewModel: StatisticsViewModel = viewModel(factory = ViewModelFactory())
) {
    val state by viewModel.state.collectAsState()

    androidx.compose.runtime.LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Statistics") }) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                RowStats(
                    streak = state.streakDays,
                    challenges = state.challengesCompleted,
                    saved = state.timeSavedMinutes
                )
            }
            item {
                Text("Weekly Usage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            item {
                WeeklyChart(state.weeklyTrend)
            }
            item {
                Text("Per App (This Week)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            items(state.appSummaries) { summary ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(summary.app.displayName, fontWeight = FontWeight.SemiBold)
                        Text("${summary.weekMinutesUsed} min used this week")
                    }
                }
            }
            item {
                AchievementsCard(state.streakDays, state.challengesCompleted)
            }
        }
    }
}

@Composable
private fun RowStats(streak: Int, challenges: Int, saved: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("🔥 $streak-day streak", fontWeight = FontWeight.Bold)
                Text("$challenges challenges completed today")
                Text("~$saved min under weekly limits")
            }
        }
    }
}

@Composable
private fun WeeklyChart(trend: List<DailyUsageSummary>) {
    val maxMinutes = trend.maxOfOrNull { it.totalMinutesUsed }?.coerceAtLeast(1) ?: 1
    val formatter = DateTimeFormatter.ofPattern("EEE")

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            trend.forEach { day ->
                Column {
                    RowLabel(day.date.format(formatter), day.totalMinutesUsed)
                    LinearProgressIndicator(
                        progress = { day.totalMinutesUsed.toFloat() / maxMinutes },
                        modifier = Modifier.fillMaxWidth().height(6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun RowLabel(label: String, minutes: Int) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Text("$minutes min", style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun AchievementsCard(streak: Int, challenges: Int) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Achievements", fontWeight = FontWeight.Bold)
            if (streak >= 7) Text("✅ 7-day streak unlocked!")
            if (streak >= 3) Text("✅ 3-day streak unlocked!")
            if (challenges >= 1) Text("✅ First challenge completed!")
            if (streak < 3 && challenges < 1) {
                Text("Keep going — achievements unlock as you build habits.")
            }
        }
    }
}
