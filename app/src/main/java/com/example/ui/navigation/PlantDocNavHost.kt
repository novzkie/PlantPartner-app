package com.example.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.CenterFocusWeak
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.ui.PlantDocViewModel
import com.example.ui.ScanUiState
import com.example.ui.components.UploadPictureSheet
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.PlantChatScreen
import com.example.ui.screens.ResultScreen
import com.example.ui.screens.ScannerScreen

object PlantDocRoutes {
    const val ROUTE_HOME = "home"
    const val ROUTE_SCANNER = "scanner"
    const val ROUTE_RESULT = "result/{scanId}"
    const val ROUTE_CHAT = "chat/{scanId}"
    const val ROUTE_HISTORY = "history"

    fun resultRoute(scanId: Long): String = "result/$scanId"
    fun chatRoute(scanId: Long): String = "chat/$scanId"
}

@Composable
fun PlantDocApp(
    viewModel: PlantDocViewModel,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val recentScans by viewModel.recentScans.collectAsStateWithLifecycle()
    val allScans by viewModel.allScans.collectAsStateWithLifecycle()
    val scanUiState by viewModel.scanUiState.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val isTranslatingResult by viewModel.isTranslatingResult.collectAsStateWithLifecycle()
    val translationError by viewModel.translationError.collectAsStateWithLifecycle()
    val planUiState by viewModel.planUiState.collectAsStateWithLifecycle()
    val chatUiState by viewModel.chatUiState.collectAsStateWithLifecycle()

    var showHomeUploadSheet by remember { mutableStateOf(false) }

    val handleUploadedUri: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) {
            viewModel.analyzeGalleryUri(uri)
            navController.navigate(PlantDocRoutes.ROUTE_SCANNER) {
                launchSingleTop = true
            }
        }
    }

    // Photo picker launched directly from Home's "Upload Picture" sheet
    val homeGalleryPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = handleUploadedUri
    )

    // SAF Files / Downloads picker launched from Home's "Upload Picture" sheet
    val homeDocumentPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handleUploadedUri
    )

    // Automatically open Result screen when Gemini finishes analyzing a plant
    LaunchedEffect(scanUiState) {
        val currentState = scanUiState
        if (currentState is ScanUiState.Success) {
            val savedId = currentState.scan.id
            viewModel.resetScanState()
            navController.navigate(PlantDocRoutes.resultRoute(savedId)) {
                popUpTo(PlantDocRoutes.ROUTE_SCANNER) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    val showTopLevelNav = currentRoute == PlantDocRoutes.ROUTE_HOME ||
        currentRoute == PlantDocRoutes.ROUTE_HISTORY ||
        currentRoute == PlantDocRoutes.ROUTE_RESULT

    val isHomeSelected = currentRoute == PlantDocRoutes.ROUTE_HOME
    val isScanSelected = currentRoute == PlantDocRoutes.ROUTE_RESULT
    val isHistorySelected = currentRoute == PlantDocRoutes.ROUTE_HISTORY

    val navItemColors = NavigationBarItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onBackground,
        selectedTextColor = MaterialTheme.colorScheme.onBackground,
        indicatorColor = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.55f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val railItemColors = NavigationRailItemDefaults.colors(
        selectedIconColor = MaterialTheme.colorScheme.onBackground,
        selectedTextColor = MaterialTheme.colorScheme.onBackground,
        indicatorColor = MaterialTheme.colorScheme.inversePrimary.copy(alpha = 0.55f),
        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
    )

    val navigateHome: () -> Unit = {
        navController.navigate(PlantDocRoutes.ROUTE_HOME) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateHistory: () -> Unit = {
        navController.navigate(PlantDocRoutes.ROUTE_HISTORY) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateScanner: () -> Unit = {
        viewModel.resetScanState()
        navController.navigate(PlantDocRoutes.ROUTE_SCANNER) {
            launchSingleTop = true
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = if (showTopLevelNav) {
                WindowInsets.safeDrawing
            } else {
                WindowInsets(0, 0, 0, 0)
            },
            bottomBar = {
                if (showTopLevelNav && !useNavigationRail) {
                    Column {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        )
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
                            NavigationBarItem(
                                selected = isHomeSelected,
                                onClick = navigateHome,
                                colors = navItemColors,
                                icon = {
                                    Icon(
                                        imageVector = if (isHomeSelected) Icons.Rounded.Home else Icons.Outlined.Home,
                                        contentDescription = stringResource(R.string.nav_home)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_home),
                                        fontWeight = if (isHomeSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("nav_home_tab")
                            )
                            NavigationBarItem(
                                selected = isScanSelected,
                                onClick = navigateScanner,
                                colors = navItemColors,
                                icon = {
                                    Icon(
                                        imageVector = Icons.Rounded.CenterFocusWeak,
                                        contentDescription = stringResource(R.string.nav_scan)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_scan),
                                        fontWeight = if (isScanSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("nav_scan_tab")
                            )
                            NavigationBarItem(
                                selected = isHistorySelected,
                                onClick = navigateHistory,
                                colors = navItemColors,
                                icon = {
                                    Icon(
                                        imageVector = if (isHistorySelected) Icons.Rounded.History else Icons.Outlined.History,
                                        contentDescription = stringResource(R.string.nav_history)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(R.string.nav_history),
                                        fontWeight = if (isHistorySelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier.testTag("nav_history_tab")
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
                if (showTopLevelNav && useNavigationRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        NavigationRailItem(
                            selected = isHomeSelected,
                            onClick = navigateHome,
                            colors = railItemColors,
                            icon = {
                                Icon(
                                    imageVector = if (isHomeSelected) Icons.Rounded.Home else Icons.Outlined.Home,
                                    contentDescription = stringResource(R.string.nav_home)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_home)) }
                        )
                        NavigationRailItem(
                            selected = isScanSelected,
                            onClick = navigateScanner,
                            colors = railItemColors,
                            icon = {
                                Icon(
                                    imageVector = Icons.Rounded.CenterFocusWeak,
                                    contentDescription = stringResource(R.string.nav_scan)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_scan)) }
                        )
                        NavigationRailItem(
                            selected = isHistorySelected,
                            onClick = navigateHistory,
                            colors = railItemColors,
                            icon = {
                                Icon(
                                    imageVector = if (isHistorySelected) Icons.Rounded.History else Icons.Outlined.History,
                                    contentDescription = stringResource(R.string.nav_history)
                                )
                            },
                            label = { Text(stringResource(R.string.nav_history)) }
                        )
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = PlantDocRoutes.ROUTE_HOME,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(PlantDocRoutes.ROUTE_HOME) {
                        HomeScreen(
                            recentScans = recentScans,
                            selectedLanguage = selectedLanguage,
                            onLanguageSelected = { viewModel.setLanguage(it) },
                            onScanPlantClick = navigateScanner,
                            onUploadPhotoClick = {
                                showHomeUploadSheet = true
                            },
                            onOpenScanResult = { scanId ->
                                navController.navigate(PlantDocRoutes.resultRoute(scanId))
                            },
                            onViewAllHistory = navigateHistory
                        )
                    }

                    composable(PlantDocRoutes.ROUTE_SCANNER) {
                        ScannerScreen(
                            scanUiState = scanUiState,
                            onBack = {
                                viewModel.resetScanState()
                                navController.popBackStack()
                            },
                            onGalleryPicked = { uri ->
                                viewModel.analyzeGalleryUri(uri)
                            },
                            onPhotoCaptured = { file ->
                                viewModel.analyzeCapturedFile(file)
                            },
                            onRetry = { imagePath ->
                                viewModel.retryLastImage(imagePath)
                            },
                            onResetError = {
                                viewModel.resetScanState()
                            }
                        )
                    }

                    composable(
                        route = PlantDocRoutes.ROUTE_RESULT,
                        arguments = listOf(navArgument("scanId") { type = NavType.LongType })
                    ) { entry ->
                        val scanId = entry.arguments?.getLong("scanId") ?: -1L
                        val scan by viewModel.observeScan(scanId).collectAsStateWithLifecycle(initialValue = null)
                        ResultScreen(
                            scan = scan,
                            isTranslating = isTranslatingResult,
                            translationError = translationError,
                            planUiState = planUiState,
                            onSwitchLanguage = { currentScan, targetLang ->
                                viewModel.switchResultLanguage(currentScan, targetLang)
                            },
                            onDismissTranslationError = { viewModel.clearTranslationError() },
                            onOpenChat = { currentScan, activeLang ->
                                viewModel.setLanguage(activeLang)
                                viewModel.ensureChatSession(currentScan.id)
                                navController.navigate(PlantDocRoutes.chatRoute(currentScan.id)) {
                                    launchSingleTop = true
                                }
                            },
                            onGenerateCarePlan = { currentScan, activeLang ->
                                viewModel.generateSevenDayPlan(currentScan, activeLang)
                            },
                            onToggleCarePlanTask = { currentScan, dayIdx, taskIdx ->
                                viewModel.toggleCarePlanTask(currentScan, dayIdx, taskIdx)
                            },
                            onDismissPlanError = { viewModel.dismissPlanError() },
                            onResetPlanState = { viewModel.resetPlanUiState() },
                            onBack = { navController.popBackStack() },
                            onDeleteScan = { toDelete -> viewModel.deleteScan(toDelete) },
                            onScanAnother = {
                                viewModel.resetScanState()
                                navController.navigate(PlantDocRoutes.ROUTE_SCANNER) {
                                    popUpTo(PlantDocRoutes.ROUTE_HOME)
                                    launchSingleTop = true
                                }
                            }
                        )
                    }

                    composable(
                        route = PlantDocRoutes.ROUTE_CHAT,
                        arguments = listOf(navArgument("scanId") { type = NavType.LongType })
                    ) { entry ->
                        val scanId = entry.arguments?.getLong("scanId") ?: -1L
                        val scan by viewModel.observeScan(scanId).collectAsStateWithLifecycle(initialValue = null)
                        PlantChatScreen(
                            scan = scan,
                            language = selectedLanguage,
                            chatUiState = chatUiState,
                            onEnsureSession = { id -> viewModel.ensureChatSession(id) },
                            onSendMessage = { currentScan, text ->
                                viewModel.sendChatMessage(currentScan, selectedLanguage, text)
                            },
                            onRetry = { currentScan ->
                                viewModel.retryLastChatMessage(currentScan, selectedLanguage)
                            },
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable(PlantDocRoutes.ROUTE_HISTORY) {
                        HistoryScreen(
                            scans = allScans,
                            onOpenScanResult = { scanId ->
                                navController.navigate(PlantDocRoutes.resultRoute(scanId))
                            },
                            onDeleteScan = { toDelete -> viewModel.deleteScan(toDelete) },
                            onStartScan = navigateScanner
                        )
                    }
                }
            }
        }

        if (showHomeUploadSheet) {
            UploadPictureSheet(
                onDismiss = { showHomeUploadSheet = false },
                onPickPhotoGallery = {
                    homeGalleryPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onPickDeviceFiles = {
                    homeDocumentPicker.launch(arrayOf("image/*"))
                }
            )
        }
    }
}
