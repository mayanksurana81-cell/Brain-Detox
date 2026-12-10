package com.example.braindetox

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.braindetox.service.AppMonitorService
import com.example.braindetox.ui.coach.AiUsageCoachScreen
import com.example.braindetox.ui.dashboard.DashboardScreen
import com.example.braindetox.ui.navigation.Routes
import com.example.braindetox.ui.onboarding.OnboardingScreen
import com.example.braindetox.ui.settings.SettingsScreen
import com.example.braindetox.ui.statistics.StatisticsScreen
import com.example.braindetox.ui.theme.BrainDetoxTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* no-op */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        requestNotificationPermissionIfNeeded()
        AppMonitorService.start(this)

        lifecycleScope.launch {
            (application as BrainDetoxApplication).repository.ensureDefaults()
        }

        setContent {
            BrainDetoxTheme {
                BrainDetoxApp()
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

@Composable
fun BrainDetoxApp() {
    var showOnboarding by remember { mutableStateOf<Boolean?>(null) }
    val navController = rememberNavController()
    val navBackStack by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStack?.destination?.route

    LaunchedEffect(Unit) {
        val prefs = BrainDetoxApplication.instance.repository.getPreferences()
        showOnboarding = !prefs.onboardingCompleted
    }

    when (showOnboarding) {
        null -> { /* loading */ }
        true -> OnboardingScreen(onComplete = { showOnboarding = false })
        false -> {
            val bottomItems = listOf(
                BottomNavItem(Routes.DASHBOARD, "Home", Icons.Default.Home),
                BottomNavItem(Routes.STATISTICS, "Stats", Icons.Default.BarChart),
                BottomNavItem(Routes.SETTINGS, "Settings", Icons.Default.Settings)
            )

            Scaffold(
                bottomBar = {
                    NavigationBar {
                        bottomItems.forEach { item ->
                            NavigationBarItem(
                                selected = currentRoute == item.route,
                                onClick = {
                                    navController.navigate(item.route) {
                                        popUpTo(Routes.DASHBOARD) { saveState = true }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(item.icon, contentDescription = item.label) },
                                label = { Text(item.label) }
                            )
                        }
                    }
                }
            ) { padding ->
                NavHost(
                    navController = navController,
                    startDestination = Routes.DASHBOARD,
                    modifier = Modifier.padding(padding)
                ) {
                    composable(Routes.DASHBOARD) {
                        DashboardScreen(
                            onOpenAiCoach = { navController.navigate(Routes.AI_COACH) },
                            onOpenSettings = {
                                navController.navigate(Routes.SETTINGS) {
                                    popUpTo(Routes.DASHBOARD) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        )
                    }
                    composable(Routes.STATISTICS) { StatisticsScreen() }
                    composable(Routes.SETTINGS) { SettingsScreen() }
                    composable(Routes.AI_COACH) {
                        AiUsageCoachScreen(
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}

private data class BottomNavItem(
    val route: String,
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector
)
