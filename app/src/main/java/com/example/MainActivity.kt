package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.browser.BrowserViewModel
import com.example.ui.screens.BrowserScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TabSwitcherScreen
import com.example.ui.screens.VaultScreen
import com.example.ui.theme.BastionTheme

const val ROUTE_BROWSER = "browser"
const val ROUTE_TABS = "tabs"
const val ROUTE_VAULT = "vault/{tabIndex}"
const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        setContent {
            BastionTheme {
                BastionApp()
            }
        }
    }
}

@Composable
fun BastionApp(
    browserViewModel: BrowserViewModel = viewModel()
) {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = ROUTE_BROWSER
    ) {
        composable(ROUTE_BROWSER) {
            BrowserScreen(
                viewModel = browserViewModel,
                onOpenTabs = { navController.navigate(ROUTE_TABS) },
                onOpenVault = { tabIndex -> navController.navigate("vault/$tabIndex") },
                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) }
            )
        }
        composable(ROUTE_TABS) {
            TabSwitcherScreen(
                viewModel = browserViewModel,
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = ROUTE_VAULT,
            arguments = listOf(navArgument("tabIndex") { type = NavType.IntType })
        ) { backStackEntry ->
            val tabIndex = backStackEntry.arguments?.getInt("tabIndex") ?: 0
            VaultScreen(
                viewModel = browserViewModel,
                initialTabIndex = tabIndex,
                onOpenUrl = { url -> browserViewModel.navigateToUrl(url) },
                onBack = { navController.popBackStack() }
            )
        }
        composable(ROUTE_SETTINGS) {
            SettingsScreen(
                viewModel = browserViewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
