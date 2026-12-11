package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.local.ThemeMode
import com.example.model.AppRoute
import com.example.model.TunnelState
import com.example.ui.MainViewModel
import com.example.ui.screens.ProfilesVaultScreen
import com.example.ui.screens.RegionsScannerScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.ShieldDashboardScreen
import com.example.ui.theme.AegisWarpTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AegisWarpApp()
        }
    }
}

private data class NavTabItem(
    val route: AppRoute,
    val labelFa: String,
    val labelEn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@Composable
fun AegisWarpApp(
    viewModel: MainViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val navController = rememberNavController()

    val isDark = when (uiState.settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val vpnPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            viewModel.startVpnTunnel()
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ ->
        val prepareIntent = VpnService.prepare(context)
        if (prepareIntent != null) {
            vpnPermissionLauncher.launch(prepareIntent)
        } else {
            viewModel.startVpnTunnel()
        }
    }

    val requestVpnStart: () -> Unit = {
        val needsNotifPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED

        if (needsNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            val prepareIntent = VpnService.prepare(context)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
            } else {
                viewModel.startVpnTunnel()
            }
        }
    }

    val toggleVpn: () -> Unit = {
        if (uiState.telemetry.state == TunnelState.CONNECTED ||
            uiState.telemetry.state == TunnelState.CONNECTING
        ) {
            viewModel.stopVpnTunnel()
        } else {
            requestVpnStart()
        }
    }

    val openSystemVpnSettings: () -> Unit = {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
        }
    }

    val tabs = listOf(
        NavTabItem(
            route = AppRoute.Shield,
            labelFa = "اتصال",
            labelEn = "Shield",
            selectedIcon = Icons.Filled.Shield,
            unselectedIcon = Icons.Outlined.Shield,
            testTag = "nav_shield"
        ),
        NavTabItem(
            route = AppRoute.Regions,
            labelFa = "مناطق",
            labelEn = "Regions",
            selectedIcon = Icons.Filled.Public,
            unselectedIcon = Icons.Outlined.Public,
            testTag = "nav_regions"
        ),
        NavTabItem(
            route = AppRoute.Profiles,
            labelFa = "کلیدها",
            labelEn = "Keys",
            selectedIcon = Icons.Filled.Key,
            unselectedIcon = Icons.Outlined.Key,
            testTag = "nav_profiles"
        ),
        NavTabItem(
            route = AppRoute.Settings,
            labelFa = "امنیت",
            labelEn = "Security",
            selectedIcon = Icons.Filled.Settings,
            unselectedIcon = Icons.Outlined.Settings,
            testTag = "nav_settings"
        )
    )

    val layoutDirection = if (uiState.isPersian) LayoutDirection.Rtl else LayoutDirection.Ltr

    AegisWarpTheme(darkTheme = isDark) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination

            val navigateToTab: (AppRoute) -> Unit = { target ->
                viewModel.clearBannerMessage()
                navController.navigate(target) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    contentWindowInsets = WindowInsets.safeDrawing,
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        if (!useNavRail) {
                            NavigationBar(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        modifier = Modifier.testTag(tab.testTag),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = if (uiState.isPersian) tab.labelFa else tab.labelEn
                                            )
                                        },
                                        label = {
                                            Text(text = if (uiState.isPersian) tab.labelFa else tab.labelEn)
                                        }
                                    )
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (useNavRail) {
                            NavigationRail(
                                containerColor = MaterialTheme.colorScheme.surface
                            ) {
                                tabs.forEach { tab ->
                                    val selected = currentDestination?.hasRoute(tab.route::class) == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateToTab(tab.route) },
                                        modifier = Modifier.testTag(tab.testTag),
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = if (uiState.isPersian) tab.labelFa else tab.labelEn
                                            )
                                        },
                                        label = {
                                            Text(text = if (uiState.isPersian) tab.labelFa else tab.labelEn)
                                        }
                                    )
                                }
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = AppRoute.Shield,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable<AppRoute.Shield> {
                                ShieldDashboardScreen(
                                    uiState = uiState,
                                    onToggleVpn = toggleVpn,
                                    onNavigateToRegions = { navigateToTab(AppRoute.Regions) },
                                    onNavigateToSettings = { navigateToTab(AppRoute.Settings) },
                                    onRefreshTrace = viewModel::refreshNetworkTrace,
                                    onOpenSystemVpnSettings = openSystemVpnSettings
                                )
                            }
                            composable<AppRoute.Regions> {
                                RegionsScannerScreen(
                                    uiState = uiState,
                                    onSelectRegion = viewModel::selectRegion,
                                    onRunScan = viewModel::runEndpointScan,
                                    onSelectScannedEndpoint = viewModel::applyScannedEndpoint
                                )
                            }
                            composable<AppRoute.Profiles> {
                                ProfilesVaultScreen(
                                    uiState = uiState,
                                    onRegisterWarp = viewModel::registerNewWarpProfile,
                                    onImportConf = viewModel::importConfigText,
                                    onActivateProfile = viewModel::activateProfile,
                                    onDeleteProfile = viewModel::deleteProfile,
                                    onExportConf = viewModel::exportProfileConf,
                                    onClearLogs = viewModel::clearSessionLogs
                                )
                            }
                            composable<AppRoute.Settings> {
                                SecuritySettingsScreen(
                                    uiState = uiState,
                                    onSelectProtocol = viewModel::selectProtocol,
                                    onSelectDohProvider = viewModel::selectDohProvider,
                                    onUpdateCustomDohUrl = viewModel::updateCustomDohUrl,
                                    onToggleIpv6Guard = viewModel::setIpv6Guard,
                                    onToggleAutoMtu = viewModel::setAutoAntiDpiMtu,
                                    onChangeCustomMtu = viewModel::setCustomMtu,
                                    onToggleAppBypass = viewModel::toggleAppBypass,
                                    onOpenSystemVpnSettings = openSystemVpnSettings,
                                    onSetLanguage = viewModel::setLanguage,
                                    onSetThemeMode = viewModel::setThemeMode
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
