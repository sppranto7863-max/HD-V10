package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CandlestickChart
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.data.ai.configureAppCheck
import com.example.data.voice.BengaliVoiceAssistant
import com.example.service.MediaProjectionController
import com.example.service.TradingOverlayService
import com.example.ui.screens.AccuracyScreen
import com.example.ui.screens.ApiSettingsScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DemoModeScreen
import com.example.ui.screens.FullAnalysisScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.LiveScanScreen
import com.example.ui.screens.PermissionsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SplashScreen
import com.example.ui.theme.HdNeonGreen
import com.example.ui.theme.HdObsidianBlack
import com.example.ui.theme.HdSurfaceCard
import com.example.ui.theme.HdTextPrimary
import com.example.ui.theme.HdTextSecondary
import com.example.ui.theme.HdTradingTheme
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.viewmodel.MainViewModel

object HdRoutes {
    const val SPLASH = "splash"
    const val DASHBOARD = "dashboard"
    const val DEMO_MODE = "demo_mode"
    const val LIVE_SCAN = "live_scan"
    const val FULL_ANALYSIS = "full_analysis"
    const val HISTORY = "history"
    const val ACCURACY = "accuracy"
    const val PERMISSIONS = "permissions"
    const val API_SETTINGS = "api_settings"
    const val SETTINGS = "settings"
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Mandatory Firebase App Check initialization before Compose UI or ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            HdTradingTheme {
                HdTradingAppRoot()
            }
        }
    }
}

@Composable
private fun HdTradingAppRoot(
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: HdRoutes.SPLASH

    val sessionState by viewModel.sessionState.collectAsStateWithLifecycle()
    val marketFeed by viewModel.marketFeed.collectAsStateWithLifecycle()
    val userSettings by viewModel.userSettings.collectAsStateWithLifecycle()
    val capturedBitmap by viewModel.latestCapturedBitmap.collectAsStateWithLifecycle()
    val voiceStatus by viewModel.voiceStatus.collectAsStateWithLifecycle()
    val historyList by viewModel.historyList.collectAsStateWithLifecycle()
    val accuracyStats by viewModel.accuracyStats.collectAsStateWithLifecycle()
    val aiStatusMessage by viewModel.aiStatusMessage.collectAsStateWithLifecycle()
    val hasMediaProjection by MediaProjectionController.hasPermission.collectAsStateWithLifecycle()

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            } else true
        )
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = Settings.canDrawOverlays(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    hasNotificationPermission = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
    }

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val metrics = context.resources.displayMetrics
        MediaProjectionController.storePermissionGrant(
            resultCode = result.resultCode,
            data = result.data,
            width = metrics.widthPixels,
            height = metrics.heightPixels,
            densityDpi = metrics.densityDpi
        )
        if (MediaProjectionController.hasPermission.value && Settings.canDrawOverlays(context)) {
            TradingOverlayService.notifyProjectionReady(context)
        }
    }

    val requestOverlayPermission = {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        overlayPermissionLauncher.launch(intent)
    }

    val requestMediaProjection = {
        // One shared flow (transparent activity) for the app and for the floating HD logo
        com.example.service.ScreenCaptureRequestActivity.launch(context, autoScan = false)
    }

    val requestNotifications = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val launchFloatingOverlay = {
        if (!Settings.canDrawOverlays(context)) {
            navController.navigate(HdRoutes.PERMISSIONS)
        } else {
            TradingOverlayService.startOverlay(context)
            if (!MediaProjectionController.hasPermission.value) {
                requestMediaProjection()
            }
        }
    }

    val openQuotexLive = {
        if (!Settings.canDrawOverlays(context)) {
            navController.navigate(HdRoutes.PERMISSIONS)
        } else {
            TradingOverlayService.startOverlay(context)
            if (!MediaProjectionController.hasPermission.value) {
                // Ask screen-capture permission first, then Quotex opens automatically.
                com.example.service.ScreenCaptureRequestActivity.launch(context, autoScan = false, openQuotex = true)
            } else {
                com.example.service.QuotexLauncher.open(context)
            }
        }
    }

    val topDestinations = listOf(
        Triple(HdRoutes.DASHBOARD, "Home", Icons.Default.Dashboard),
        Triple(HdRoutes.DEMO_MODE, "Chart", Icons.Default.CandlestickChart),
        Triple(HdRoutes.LIVE_SCAN, "Scan", Icons.Default.DocumentScanner),
        Triple(HdRoutes.FULL_ANALYSIS, "Analysis", Icons.Default.Analytics),
        Triple(HdRoutes.HISTORY, "History", Icons.Default.History)
    )

    val showNavChrome = currentRoute in setOf(
        HdRoutes.DASHBOARD,
        HdRoutes.LIVE_SCAN,
        HdRoutes.FULL_ANALYSIS,
        HdRoutes.HISTORY
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = HdObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (showNavChrome && !useNavRail) {
                    NavigationBar(
                        containerColor = HdSurfaceCard,
                        tonalElevation = 0.dp
                    ) {
                        topDestinations.forEach { (route, label, icon) ->
                            val selected = currentRoute == route
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    if (currentRoute != route) {
                                        navController.navigate(route) {
                                            popUpTo(HdRoutes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = {
                                    Text(
                                        text = label,
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontSize = 10.sp
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = HdObsidianBlack,
                                    selectedTextColor = HdNeonGreen,
                                    indicatorColor = HdNeonGreen,
                                    unselectedIconColor = HdTextSecondary,
                                    unselectedTextColor = HdTextSecondary
                                )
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
                if (showNavChrome && useNavRail) {
                    NavigationRail(containerColor = HdSurfaceCard) {
                        topDestinations.forEach { (route, label, icon) ->
                            val selected = currentRoute == route
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    if (currentRoute != route) {
                                        navController.navigate(route) {
                                            popUpTo(HdRoutes.DASHBOARD) { saveState = true }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label, fontFamily = SpaceGroteskFontFamily, fontSize = 10.sp) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = HdObsidianBlack,
                                    selectedTextColor = HdNeonGreen,
                                    indicatorColor = HdNeonGreen,
                                    unselectedIconColor = HdTextSecondary,
                                    unselectedTextColor = HdTextSecondary
                                )
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = HdRoutes.SPLASH
                    ) {
                        composable(HdRoutes.SPLASH) {
                            SplashScreen(
                                onFinished = {
                                    navController.navigate(HdRoutes.DASHBOARD) {
                                        popUpTo(HdRoutes.SPLASH) { inclusive = true }
                                    }
                                }
                            )
                        }

                        composable(HdRoutes.DASHBOARD) {
                            DashboardScreen(
                                sessionState = sessionState,
                                marketFeed = marketFeed,
                                accuracyStats = accuracyStats,
                                voiceStatus = voiceStatus,
                                hasOverlayPermission = hasOverlayPermission,
                                hasMediaProjection = hasMediaProjection,
                                onLaunchFloatingAssistant = launchFloatingOverlay,
                                onOpenQuotex = openQuotexLive,
                                onOpenDemoMode = { navController.navigate(HdRoutes.DEMO_MODE) },
                                onOpenLiveScan = { navController.navigate(HdRoutes.LIVE_SCAN) },
                                onOpenFullAnalysis = { navController.navigate(HdRoutes.FULL_ANALYSIS) },
                                onOpenHistory = { navController.navigate(HdRoutes.HISTORY) },
                                onOpenAccuracy = { navController.navigate(HdRoutes.ACCURACY) },
                                onOpenPermissions = { navController.navigate(HdRoutes.PERMISSIONS) },
                                onOpenApiSettings = { navController.navigate(HdRoutes.API_SETTINGS) },
                                onOpenSettings = { navController.navigate(HdRoutes.SETTINGS) },
                                onTestBengaliVoice = {
                                    viewModel.speakPhrase(BengaliVoiceAssistant.PHRASE_SCAN_STARTED)
                                }
                            )
                        }

                        composable(HdRoutes.DEMO_MODE) {
                            DemoModeScreen(
                                sessionState = sessionState,
                                marketFeed = marketFeed,
                                onBack = { navController.popBackStack() },
                                onTapHdLogo = {
                                    if (!sessionState.isPanelExpanded) {
                                        viewModel.startAnalysis(requireExternalScreenCapture = false)
                                    } else {
                                        viewModel.minimizeCard()
                                    }
                                },
                                onAnalyze = { viewModel.startAnalysis(requireExternalScreenCapture = false) },
                                onToggleNextCandle = { viewModel.toggleNextCandle() },
                                onExplainBengali = { viewModel.explainInBengali() },
                                onScanAgain = { viewModel.startAnalysis(requireExternalScreenCapture = false) },
                                onMinimize = { viewModel.minimizeCard() },
                                onCloseCard = { viewModel.closeCard() },
                                onOpenFullAnalysis = { navController.navigate(HdRoutes.FULL_ANALYSIS) },
                                onReconnectFeed = {
                                    viewModel.reconnectMarket(
                                        userSettings.activeSymbol,
                                        userSettings.activeTimeframe,
                                        userSettings.customWebSocketUrl
                                    )
                                }
                            )
                        }

                        composable(HdRoutes.LIVE_SCAN) {
                            LiveScanScreen(
                                sessionState = sessionState,
                                capturedBitmap = capturedBitmap,
                                hasMediaProjection = hasMediaProjection,
                                onBack = { navController.popBackStack() },
                                onRequestScreenShare = requestMediaProjection,
                                onStartScreenScan = { viewModel.startAnalysis(requireExternalScreenCapture = true) },
                                onStartLiveFeedScan = { viewModel.startAnalysis(requireExternalScreenCapture = false) },
                                onOpenFullAnalysis = { navController.navigate(HdRoutes.FULL_ANALYSIS) }
                            )
                        }

                        composable(HdRoutes.FULL_ANALYSIS) {
                            FullAnalysisScreen(
                                sessionState = sessionState,
                                aiStatusMessage = aiStatusMessage,
                                onBack = { navController.popBackStack() },
                                onStartAnalysis = { viewModel.startAnalysis(requireExternalScreenCapture = false) },
                                onExplainBengali = { viewModel.explainInBengali() }
                            )
                        }

                        composable(HdRoutes.HISTORY) {
                            HistoryScreen(
                                historyList = historyList,
                                onBack = { navController.popBackStack() },
                                onMarkOutcome = { id, outcome -> viewModel.markOutcome(id, outcome) },
                                onDeleteItem = { id -> viewModel.deleteHistoryItem(id) },
                                onClearAll = { viewModel.clearHistory() }
                            )
                        }

                        composable(HdRoutes.ACCURACY) {
                            AccuracyScreen(
                                stats = accuracyStats,
                                onBack = { navController.popBackStack() },
                                onOpenHistory = { navController.navigate(HdRoutes.HISTORY) }
                            )
                        }

                        composable(HdRoutes.PERMISSIONS) {
                            PermissionsScreen(
                                hasOverlayPermission = hasOverlayPermission,
                                hasMediaProjection = hasMediaProjection,
                                hasNotificationPermission = hasNotificationPermission,
                                isOverlayRunning = sessionState.overlayServiceRunning,
                                onBack = { navController.popBackStack() },
                                onRequestOverlayPermission = requestOverlayPermission,
                                onRequestMediaProjection = requestMediaProjection,
                                onRequestNotifications = requestNotifications,
                                onStartOverlayService = { TradingOverlayService.startOverlay(context) },
                                onStopOverlayService = { TradingOverlayService.stopOverlay(context) }
                            )
                        }

                        composable(HdRoutes.API_SETTINGS) {
                            ApiSettingsScreen(
                                marketFeed = marketFeed,
                                userSettings = userSettings,
                                onBack = { navController.popBackStack() },
                                onConnectMarket = { sym, tf, ws -> viewModel.reconnectMarket(sym, tf, ws) }
                            )
                        }

                        composable(HdRoutes.SETTINGS) {
                            SettingsScreen(
                                settings = userSettings,
                                onBack = { navController.popBackStack() },
                                onUpdateObservationTarget = { viewModel.updateObservationTarget(it) },
                                onUpdateContinuousMode = { viewModel.updateContinuousObservation(it) },
                                onUpdateAutoVoice = { viewModel.updateAutoVoice(it) },
                                onUpdateSaveScreenshots = { viewModel.updateSaveScreenshots(it) },
                                onUpdateBadgeSize = { viewModel.updateOverlayBadgeSize(it) },
                                voiceStatus = voiceStatus,
                                onCycleVoice = { viewModel.cycleVoice() },
                                onCyclePitch = { viewModel.cyclePitch() }
                            )
                        }
                    }
                }
            }
        }
    }
}
