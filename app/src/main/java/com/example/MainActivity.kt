package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.QrCodeScanner
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.domain.UserRole
import com.example.ui.AfcViewModel
import com.example.ui.components.StatusPill
import com.example.ui.screens.AdminScreen
import com.example.ui.screens.PassengerScreen
import com.example.ui.screens.ValidatorScreen
import com.example.ui.theme.TransitAfcTheme
import kotlinx.serialization.Serializable

@Serializable
object PassengerRoute

@Serializable
object ValidatorRoute

@Serializable
object AdminRoute

private data class RoleNavItem(
    val role: UserRole,
    val route: Any,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val windowSizeClass = calculateWindowSizeClass(this)
            TransitAfcTheme {
                TransitAfcApp(windowWidthSizeClass = windowSizeClass.widthSizeClass)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransitAfcApp(
    windowWidthSizeClass: WindowWidthSizeClass,
    viewModel: AfcViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val navItems = listOf(
        RoleNavItem(
            role = UserRole.PASSENGER,
            route = PassengerRoute,
            label = "Passenger",
            selectedIcon = Icons.Filled.CreditCard,
            unselectedIcon = Icons.Outlined.CreditCard,
            testTag = "nav_passenger"
        ),
        RoleNavItem(
            role = UserRole.VALIDATOR,
            route = ValidatorRoute,
            label = "Validator",
            selectedIcon = Icons.Filled.QrCodeScanner,
            unselectedIcon = Icons.Outlined.QrCodeScanner,
            testTag = "nav_validator"
        ),
        RoleNavItem(
            role = UserRole.ADMIN,
            route = AdminRoute,
            label = "Admin",
            selectedIcon = Icons.Filled.AdminPanelSettings,
            unselectedIcon = Icons.Outlined.AdminPanelSettings,
            testTag = "nav_admin"
        )
    )

    val isPassengerOnly = BuildConfig.PASSENGER_ONLY
    val isValidatorOnly = BuildConfig.VALIDATOR_ONLY
    val isSingleRoleLocked = isPassengerOnly || isValidatorOnly
    val useNavRail = !isSingleRoleLocked && windowWidthSizeClass != WindowWidthSizeClass.Compact

    LaunchedEffect(isValidatorOnly) {
        if (isValidatorOnly) {
            viewModel.selectRole(UserRole.VALIDATOR)
        }
    }

    fun navigateToRole(item: RoleNavItem) {
        viewModel.selectRole(item.role)
        navController.navigate(item.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "TransitPass AFC",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    Box(modifier = Modifier.padding(end = 12.dp)) {
                        StatusPill(
                            label = when {
                                isPassengerOnly -> "Passenger Edition"
                                isValidatorOnly -> "Validator Edition"
                                else -> uiState.activeRole.label
                            },
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (!isSingleRoleLocked && !useNavRail) {
                NavigationBar {
                    navItems.forEach { item ->
                        val selected = when (item.role) {
                            UserRole.PASSENGER -> currentDestination?.hasRoute<PassengerRoute>() == true
                            UserRole.VALIDATOR -> currentDestination?.hasRoute<ValidatorRoute>() == true
                            UserRole.ADMIN -> currentDestination?.hasRoute<AdminRoute>() == true
                        }
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToRole(item) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label) },
                            modifier = Modifier.testTag(item.testTag)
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
                NavigationRail {
                    navItems.forEach { item ->
                        val selected = when (item.role) {
                            UserRole.PASSENGER -> currentDestination?.hasRoute<PassengerRoute>() == true
                            UserRole.VALIDATOR -> currentDestination?.hasRoute<ValidatorRoute>() == true
                            UserRole.ADMIN -> currentDestination?.hasRoute<AdminRoute>() == true
                        }
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateToRole(item) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.label
                                )
                            },
                            label = { Text(item.label) },
                            modifier = Modifier.testTag(item.testTag)
                        )
                    }
                }
            }

            when {
                isPassengerOnly -> {
                    PassengerScreen(
                        uiState = uiState,
                        onSelectPassenger = viewModel::selectPassenger,
                        onSelectOriginStation = viewModel::selectOriginStation,
                        onTopUp = viewModel::topUpActivePassenger,
                        onRefreshPass = viewModel::refreshPassengerPass,
                        onToggleExpired = viewModel::toggleSimulateExpired,
                        onToggleTampered = viewModel::toggleSimulateTampered,
                        onToggleHceEnabled = viewModel::toggleHceEnabled,
                        onSimulateVirtualNfcTap = viewModel::simulateVirtualNfcTapOnPassenger,
                        onDismissOutcome = viewModel::clearValidationBanner,
                        modifier = Modifier.weight(1f)
                    )
                }
                isValidatorOnly -> {
                    ValidatorScreen(
                        uiState = uiState,
                        onSelectValidatorStation = viewModel::selectValidatorStation,
                        onQrDetected = viewModel::onQrCodeDetected,
                        onNfcTagRead = viewModel::onNfcTagRead,
                        onNfcError = viewModel::onNfcReadError,
                        onSimulateScanActivePass = viewModel::simulateValidatorScanActivePass,
                        onClearOutcome = viewModel::clearValidationBanner,
                        modifier = Modifier.weight(1f)
                    )
                }
                else -> {
                NavHost(
                    navController = navController,
                    startDestination = PassengerRoute,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<PassengerRoute> {
                        PassengerScreen(
                            uiState = uiState,
                            onSelectPassenger = viewModel::selectPassenger,
                            onSelectOriginStation = viewModel::selectOriginStation,
                            onTopUp = viewModel::topUpActivePassenger,
                            onRefreshPass = viewModel::refreshPassengerPass,
                            onToggleExpired = viewModel::toggleSimulateExpired,
                            onToggleTampered = viewModel::toggleSimulateTampered,
                            onToggleHceEnabled = viewModel::toggleHceEnabled,
                            onSimulateVirtualNfcTap = viewModel::simulateVirtualNfcTapOnPassenger,
                            onDismissOutcome = viewModel::clearValidationBanner
                        )
                    }
                    composable<ValidatorRoute> {
                        ValidatorScreen(
                            uiState = uiState,
                            onSelectValidatorStation = viewModel::selectValidatorStation,
                            onQrDetected = viewModel::onQrCodeDetected,
                            onNfcTagRead = viewModel::onNfcTagRead,
                            onNfcError = viewModel::onNfcReadError,
                            onSimulateScanActivePass = viewModel::simulateValidatorScanActivePass,
                            onClearOutcome = viewModel::clearValidationBanner
                        )
                    }
                    composable<AdminRoute> {
                        AdminScreen(
                            uiState = uiState,
                            onUpdateFareMode = viewModel::updateFareMode,
                            onUpdateFareConfig = viewModel::updateFareConfig,
                            onResetDemoData = viewModel::resetDemoData
                        )
                    }
                }
                }
            }
        }
    }
}
