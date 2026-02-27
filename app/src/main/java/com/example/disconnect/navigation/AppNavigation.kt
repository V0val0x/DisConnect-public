package com.example.disconnect.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.example.disconnect.data.PreferencesManager
import com.example.disconnect.data.WellnessRepository
import com.example.disconnect.ui.screens.ChildScreen
import com.example.disconnect.ui.screens.OnboardingScreen
import com.example.disconnect.ui.screens.ParentDashboardScreen
import kotlinx.coroutines.launch

sealed class Screen(val route: String) {
    object Onboarding       : Screen("onboarding")
    object ParentDashboard  : Screen("parent_dashboard")
    object ChildHome        : Screen("child_home")
}

@Composable
fun AppNavigation(
    navController: NavHostController,
    startDestination: String,
    prefs: PreferencesManager,
    serverIp: String,
    childId: String
) {
    val context     = LocalContext.current
    val repository  = WellnessRepository(serverIp)
    val scope       = rememberCoroutineScope()
    val childList by prefs.childListFlow.collectAsStateWithLifecycle(initialValue = listOf(childId))

    NavHost(
        navController    = navController,
        startDestination = startDestination
    ) {
        composable(Screen.Onboarding.route) {
            OnboardingScreen(
                prefs         = prefs,
                onParentMode  = {
                    navController.navigate(Screen.ParentDashboard.route) {
                        popUpTo(Screen.Onboarding.route) { inclusive = true }
                    }
                },
                onChildMode   = {
                    navController.navigate(Screen.ChildHome.route) {
                        popUpTo(Screen.Onboarding.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.ParentDashboard.route) {
            ParentDashboardScreen(
                repository  = repository,
                childId     = childId,
                childList   = childList,
                appContext  = context,
                onAddChild  = { id -> scope.launch { prefs.addChild(id) } },
                onLogout    = {
                    navController.navigate(Screen.Onboarding.route) {
                        popUpTo(Screen.ParentDashboard.route) { inclusive = true }
                    }
                }
            )
        }

        composable(Screen.ChildHome.route) {
            ChildScreen(
                repository = repository,
                serverIp   = serverIp,
                childId    = childId,
                onLogout   = {
                    navController.navigate(Screen.Onboarding.route) {
                        popUpTo(Screen.ChildHome.route) { inclusive = true }
                    }
                }
            )
        }
    }
}
