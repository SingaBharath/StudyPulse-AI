package com.bharath.studypulseai.presentation.ui.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.bharath.studypulseai.presentation.ui.screen.BreathingScreen
import com.bharath.studypulseai.presentation.ui.screen.CalmWeekScreen
import com.bharath.studypulseai.presentation.ui.screen.HomeScreen
import com.bharath.studypulseai.presentation.ui.screen.InsightsScreen
import com.bharath.studypulseai.presentation.viewmodel.BreathingViewModel
import com.bharath.studypulseai.presentation.viewmodel.CalmViewModel
import com.bharath.studypulseai.presentation.viewmodel.StudyViewModel

enum class CalmWeekTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    STUDY(
        route = "study",
        label = "Study",
        selectedIcon = Icons.AutoMirrored.Filled.MenuBook,
        unselectedIcon = Icons.AutoMirrored.Outlined.MenuBook,
    ),
    CALM_WEEK(
        route = "calm_week",
        label = "CalmWeek",
        selectedIcon = Icons.Filled.Spa,
        unselectedIcon = Icons.Outlined.Spa,
    ),
    BREATHE(
        route = "breathe",
        label = "Breathe",
        selectedIcon = Icons.Filled.Air,
        unselectedIcon = Icons.Outlined.Air,
    ),
    INSIGHTS(
        route = "insights",
        label = "Insights",
        selectedIcon = Icons.Filled.Insights,
        unselectedIcon = Icons.Outlined.Insights,
    ),
}

@Composable
fun CalmWeekApp(
    studyViewModel: StudyViewModel,
    calmViewModel: CalmViewModel,
    breathingViewModel: BreathingViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    fun navigateToTab(route: String) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                CalmWeekTab.entries.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateToTab(tab.route) },
                        icon = {
                            Icon(
                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                contentDescription = tab.label,
                            )
                        },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.primary,
                            selectedTextColor = MaterialTheme.colorScheme.primary,
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = CalmWeekTab.STUDY.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            composable(CalmWeekTab.STUDY.route) {
                HomeScreen(viewModel = studyViewModel)
            }
            composable(CalmWeekTab.CALM_WEEK.route) {
                CalmWeekScreen(
                    viewModel = calmViewModel,
                    onOpenBreathing = { recommended ->
                        recommended?.let(breathingViewModel::preselectTechnique)
                        navigateToTab(CalmWeekTab.BREATHE.route)
                    },
                )
            }
            composable(CalmWeekTab.BREATHE.route) {
                BreathingScreen(
                    viewModel = breathingViewModel,
                    onClose = { navigateToTab(CalmWeekTab.CALM_WEEK.route) },
                )
            }
            composable(CalmWeekTab.INSIGHTS.route) {
                InsightsScreen(viewModel = calmViewModel)
            }
        }
    }
}
