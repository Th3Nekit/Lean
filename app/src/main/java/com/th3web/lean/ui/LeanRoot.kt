package com.th3web.lean.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.th3web.lean.ui.theme.FestiveOverlay
import com.th3web.lean.ui.theme.GlassBackdrop
import com.th3web.lean.ui.screen.AboutHub
import com.th3web.lean.ui.screen.AboutScreen
import com.th3web.lean.ui.screen.AppearanceHub
import com.th3web.lean.ui.screen.BackupScreen
import com.th3web.lean.ui.screen.ConnectionHub
import com.th3web.lean.ui.screen.DiagnosticsScreen
import com.th3web.lean.ui.screen.DnsScreen
import com.th3web.lean.ui.screen.HomeScreen
import com.th3web.lean.ui.screen.IpTypeScreen
import com.th3web.lean.ui.screen.TunStackScreen
import com.th3web.lean.ui.screen.LanguageScreen
import com.th3web.lean.ui.screen.LicensesScreen
import com.th3web.lean.ui.screen.LogsScreen
import com.th3web.lean.ui.screen.OlcrtcBuilderScreen
import com.th3web.lean.ui.screen.PerAppScreen
import com.th3web.lean.ui.screen.PingScreen
import com.th3web.lean.ui.screen.ProviderHub
import com.th3web.lean.ui.screen.RuleSetsScreen
import com.th3web.lean.ui.screen.ServersScreen
import com.th3web.lean.ui.screen.SettingsSearchScreen
import com.th3web.lean.ui.screen.VpnVisibilityScreen
import com.th3web.lean.ui.screen.ServiceCheckScreen
import com.th3web.lean.ui.screen.SettingsScreen
import com.th3web.lean.ui.screen.SpeedTestScreen
import com.th3web.lean.ui.screen.appearance.AppearanceColorScreen
import com.th3web.lean.ui.screen.appearance.AppearanceFontsScreen
import com.th3web.lean.ui.screen.appearance.AppearanceHomeStyleScreen
import com.th3web.lean.ui.screen.appearance.AppearanceLabScreen
import com.th3web.lean.ui.screen.appearance.AppearanceMotionScreen
import com.th3web.lean.ui.screen.appearance.AppearanceNewYearScreen
import com.th3web.lean.ui.screen.appearance.AppearanceRolesScreen
import com.th3web.lean.ui.screen.appearance.AppearanceServersStyleScreen
import com.th3web.lean.ui.screen.appearance.AppearanceShapeScreen
import com.th3web.lean.ui.screen.appearance.AppearanceSystemScreen

@Composable
fun LeanRoot(
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
) {
    val navController = rememberNavController()

    Box(Modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            enterTransition = { slideInHorizontally(animationSpec = tween(280)) { it } },
            exitTransition = { slideOutHorizontally(animationSpec = tween(280)) { -it / 10 } },
            popEnterTransition = { slideInHorizontally(animationSpec = tween(280)) { -it / 10 } },
            popExitTransition = { slideOutHorizontally(animationSpec = tween(280)) { it } },
        ) {
        composable(Routes.HOME) {
            GlassBackdrop {
                HomeScreen(
                    onConnect = onConnect,
                    onDisconnect = onDisconnect,
                    onOpenServers = { navController.navigate(Routes.SERVERS) },
                    onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    onOpenSpeedTest = { navController.navigate(Routes.SPEEDTEST) },
                    onOpenServices = { navController.navigate(Routes.SERVICES) },
                    onOpenPerApp = { navController.navigate(Routes.PER_APP) },
                )
            }
        }
        composable(Routes.VPN_HIDE) {
            GlassBackdrop {
                VpnVisibilityScreen(
                    onBack = { navController.popBackStack() },
                    onNavigate = { route -> navController.navigate(route) },
                )
            }
        }
        composable(Routes.SETTINGS_SEARCH) {
            GlassBackdrop {
                SettingsSearchScreen(
                    onBack = { navController.popBackStack() },
                    onNavigate = { route -> navController.navigate(route) },
                )
            }
        }
        composable(Routes.SERVERS) {
            GlassBackdrop {
                ServersScreen(
                    onBack = { navController.popBackStack() },
                    onNavigate = { route -> navController.navigate(route) },
                    onConnect = onConnect,
                )
            }
        }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                onNavigate = { route -> navController.navigate(route) },
                onBack = { navController.popBackStack() },
            )
        }
        composable(Routes.HUB_APPEARANCE) {
            AppearanceHub(onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
        }
        composable(Routes.HUB_CONNECTION) {
            ConnectionHub(onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
        }
        composable(Routes.HUB_PROVIDER) {
            ProviderHub(onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
        }
        composable(Routes.HUB_ABOUT) {
            AboutHub(onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
        }
        composable(Routes.APPEARANCE_COLOR) {
            AppearanceColorScreen(onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
        }
        composable(Routes.APPEARANCE_FONTS) { AppearanceFontsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.APPEARANCE_SHAPE) { AppearanceShapeScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.APPEARANCE_HOME) { AppearanceHomeStyleScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.APPEARANCE_SERVERS) { AppearanceServersStyleScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.APPEARANCE_MOTION) { AppearanceMotionScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.APPEARANCE_NEW_YEAR) { AppearanceNewYearScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.APPEARANCE_SYSTEM) {
            AppearanceSystemScreen(onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
        }
        composable(Routes.APPEARANCE_LAB) {
            AppearanceLabScreen(onBack = { navController.popBackStack() }, onNavigate = { navController.navigate(it) })
        }
        composable(Routes.APPEARANCE_ROLES) { AppearanceRolesScreen(onBack = { navController.popBackStack() }) }

        composable(Routes.PING) { PingScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.DNS) { DnsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.RULE_SETS) { RuleSetsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.IP_TYPE) { IpTypeScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.TUN_STACK) { TunStackScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.PER_APP) { PerAppScreen(onBack = { navController.popBackStack() }) }

        composable(Routes.LOGS) { LogsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SPEEDTEST) { SpeedTestScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.SERVICES) {
            ServiceCheckScreen(
                onBack = { navController.popBackStack() },
                onOpenDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
            )
        }
        composable(Routes.DIAGNOSTICS) { DiagnosticsScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.OLCRTC_NEW) {
            OlcrtcBuilderScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.ABOUT) {
            AboutScreen(
                onBack = { navController.popBackStack() },
                onOpenLicenses = { navController.navigate(Routes.LICENSES) },
            )
        }
        composable(Routes.LICENSES) { LicensesScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.LANGUAGE) { LanguageScreen(onBack = { navController.popBackStack() }) }
        composable(Routes.BACKUP) { BackupScreen(onBack = { navController.popBackStack() }) }
        }
        FestiveOverlay()
    }
}
