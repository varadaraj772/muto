package io.github.varadaraj772.muto.core.navigation

import io.github.varadaraj772.muto.core.ui.icons.MutoIcons

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.WideNavigationRailValue
import androidx.compose.material3.rememberWideNavigationRailState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.varadaraj772.muto.R
import io.github.varadaraj772.muto.core.AppContainer
import io.github.varadaraj772.muto.core.ui.components.MutoMark
import io.github.varadaraj772.muto.core.ui.components.LocalRootBottomBar
import io.github.varadaraj772.muto.home.HomeScreen
import io.github.varadaraj772.muto.modules.firewall.ui.AppFirewallDetailScreen
import io.github.varadaraj772.muto.modules.firewall.ui.FirewallScreen
import io.github.varadaraj772.muto.modules.firewall.setup.SetupWizardScreen
import io.github.varadaraj772.muto.modules.sound.ui.SoundScreen
import io.github.varadaraj772.muto.settings.SettingsScreen
import io.github.varadaraj772.muto.tools.ToolsScreen
import kotlinx.coroutines.launch

object MutoRoutes {
    const val HOME = "home"
    const val TOOLS = "tools"
    const val SETTINGS = "settings"
    const val SOUND = "sound"
    const val FIREWALL = "firewall"
    const val FIREWALL_SETUP = "firewall/setup"
    const val APP_DETAIL = "firewall/app/{packageName}"
    const val ARG_PACKAGE = "packageName"

    fun appDetail(packageName: String): String = "firewall/app/${Uri.encode(packageName)}"
}

private data class TopLevelDestination(
    val route: String,
    val label: String,
    val icon: Int,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(MutoRoutes.HOME, "Home", MutoIcons.Home),
    TopLevelDestination(MutoRoutes.TOOLS, "Tools", MutoIcons.Tools),
    TopLevelDestination(MutoRoutes.SETTINGS, "Settings", MutoIcons.Settings),
)

private val topLevelRoutes = topLevelDestinations.mapTo(mutableSetOf()) { it.route }

@Composable
fun MutoRoot(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isTopLevel = currentRoute == null || currentRoute in topLevelRoutes

    val navigateTopLevel: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
    ) {
        val wide = maxWidth >= 600.dp
        val railExpanded = maxWidth >= 840.dp
        val showBottomBar = !wide && isTopLevel

        CompositionLocalProvider(LocalRootBottomBar provides showBottomBar) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.surface,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (showBottomBar) {
                        MutoBottomBar(
                            currentRoute = currentRoute,
                            onNavigate = navigateTopLevel,
                        )
                    }
                },
            ) { padding ->
                Row(modifier = Modifier.fillMaxSize().padding(padding)) {
                    if (wide) {
                        MutoRail(
                            currentRoute = currentRoute,
                            expandedInitially = railExpanded,
                            onNavigate = navigateTopLevel,
                        )
                    }
                    NavHost(
                        navController = navController,
                        startDestination = MutoRoutes.HOME,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        enterTransition = { fadeIn(tween(220)) },
                        exitTransition = { fadeOut(tween(160)) },
                        popEnterTransition = { fadeIn(tween(220)) },
                        popExitTransition = { fadeOut(tween(160)) },
                    ) {
                        composable(MutoRoutes.HOME) {
                            HomeScreen(
                                container = container,
                                onOpenFirewall = { navController.navigate(MutoRoutes.FIREWALL) },
                                onOpenSound = { navController.navigate(MutoRoutes.SOUND) },
                                onOpenTools = { navigateTopLevel(MutoRoutes.TOOLS) },
                                onOpenSettings = { navigateTopLevel(MutoRoutes.SETTINGS) },
                            )
                        }
                        composable(MutoRoutes.TOOLS) {
                            ToolsScreen(
                                container = container,
                                onOpenFirewall = { navController.navigate(MutoRoutes.FIREWALL) },
                                onOpenSound = { navController.navigate(MutoRoutes.SOUND) },
                            )
                        }
                        composable(MutoRoutes.SETTINGS) {
                            SettingsScreen(
                                container = container,
                                onOpenFirewall = { navController.navigate(MutoRoutes.FIREWALL) },
                            )
                        }
                        composable(MutoRoutes.SOUND) {
                            SoundScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                            )
                        }
                        composable(MutoRoutes.FIREWALL) {
                            FirewallScreen(
                                container = container,
                                onBack = { navController.popBackStack() },
                                onOpenSetup = {
                                    navController.navigate(MutoRoutes.FIREWALL_SETUP) {
                                        launchSingleTop = true
                                    }
                                },
                                onOpenApp = { packageName ->
                                    navController.navigate(MutoRoutes.appDetail(packageName))
                                },
                            )
                        }
                        composable(MutoRoutes.FIREWALL_SETUP) {
                            SetupWizardScreen(
                                container = container,
                                onClose = { navController.popBackStack() },
                                onOpenFirewall = {
                                    navController.popBackStack()
                                    navController.navigate(MutoRoutes.FIREWALL) {
                                        launchSingleTop = true
                                    }
                                },
                            )
                        }
                        composable(
                            route = MutoRoutes.APP_DETAIL,
                            arguments = listOf(
                                navArgument(MutoRoutes.ARG_PACKAGE) { type = NavType.StringType },
                            ),
                        ) { entry ->
                            AppFirewallDetailScreen(
                                container = container,
                                packageName = entry.arguments?.getString(MutoRoutes.ARG_PACKAGE).orEmpty(),
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MutoBottomBar(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
) {
    ShortNavigationBar {
        topLevelDestinations.forEach { destination ->
            ShortNavigationBarItem(
                selected = currentRoute == destination.route,
                onClick = { onNavigate(destination.route) },
                icon = {
                    Icon(
                        painter = painterResource(destination.icon),
                        contentDescription = null,
                    )
                },
                label = { Text(destination.label) },
            )
        }
    }
}

@Composable
private fun MutoRail(
    currentRoute: String?,
    expandedInitially: Boolean,
    onNavigate: (String) -> Unit,
) {
    val state = rememberWideNavigationRailState(
        initialValue = if (expandedInitially) {
            WideNavigationRailValue.Expanded
        } else {
            WideNavigationRailValue.Collapsed
        },
    )
    val expanded = state.targetValue == WideNavigationRailValue.Expanded
    val scope = rememberCoroutineScope()

    WideNavigationRail(
        state = state,
        header = {
            if (expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .padding(start = 16.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MutoMark(
                        size = 32.dp,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = "Muto",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                    )
                    Spacer(Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            scope.launch { state.collapse() }
                        },
                    ) {
                        Icon(
                            painter = painterResource(MutoIcons.ExpandNavigation),
                            contentDescription = "Collapse navigation",
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    IconButton(
                        onClick = {
                            scope.launch { state.expand() }
                        },
                    ) {
                        Icon(
                            painter = painterResource(MutoIcons.CollapseNavigation),
                            contentDescription = "Expand navigation",
                        )
                    }
                }
            }
        },
    ) {
        topLevelDestinations.forEach { destination ->
            WideNavigationRailItem(
                selected = currentRoute == destination.route,
                onClick = { onNavigate(destination.route) },
                icon = {
                    Icon(
                        painter = painterResource(destination.icon),
                        contentDescription = null,
                    )
                },
                label = if (expanded) {
                    { Text(destination.label) }
                } else {
                    null
                },
                railExpanded = expanded,
            )
        }
    }
}
