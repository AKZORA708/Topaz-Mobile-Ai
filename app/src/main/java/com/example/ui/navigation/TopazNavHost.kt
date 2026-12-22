package com.example.ui.navigation

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Compare
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.TopazPrismLogo
import com.example.ui.screens.CompareScreen
import com.example.ui.screens.EnhanceScreen
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.ElectricVioletBright
import com.example.ui.viewmodel.MainViewModel

enum class TopazRoute(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    Home("home", "Studio", Icons.Rounded.Home, Icons.Outlined.Home),
    Enhance("enhance", "Enhance", Icons.Rounded.AutoFixHigh, Icons.Outlined.AutoFixHigh),
    Compare("compare", "Compare", Icons.Rounded.Compare, Icons.Outlined.Compare),
    History("history", "History", Icons.Rounded.History, Icons.Outlined.History),
    Settings("settings", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings)
}

@Composable
fun TopazAppRoot(viewModel: MainViewModel) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val selectedVideo by viewModel.selectedVideo.collectAsStateWithLifecycle()
    val activeProjectId by viewModel.activeProjectId.collectAsStateWithLifecycle()
    val enhancementConfig by viewModel.enhancementConfig.collectAsStateWithLifecycle()
    val processingProgress by viewModel.processingProgress.collectAsStateWithLifecycle()
    val installedModel by viewModel.installedModel.collectAsStateWithLifecycle()
    val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
    val cloudTestResult by viewModel.cloudTestResult.collectAsStateWithLifecycle()
    val isTestingCloud by viewModel.isTestingCloud.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val userMessage by viewModel.userMessage.collectAsStateWithLifecycle()

    val activeProject = remember(projects, activeProjectId) {
        projects.firstOrNull { it.id == activeProjectId }
    }

    LaunchedEffect(userMessage) {
        userMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeMessage()
        }
    }

    // Request notification permission nicely on Android 13+ when starting background video render
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.startProcessing()
    }

    // Native Android zero-permission SAF file picker supporting MP4, MOV, MKV, AVI
    val videoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importVideo(uri) {
                navController.navigate(TopazRoute.Enhance.route) {
                    launchSingleTop = true
                }
            }
        }
    }

    // SAF picker for importing custom .tflite / .onnx AI models
    val modelPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAiModel(uri)
        }
    }

    // Pending export path for SAF CreateDocument ("Save to Folder")
    var pendingSaveSourcePath by remember { mutableStateOf<String?>(null) }
    val saveVideoLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("video/mp4")
    ) { destUri ->
        val srcPath = pendingSaveSourcePath
        if (destUri != null && !srcPath.isNullOrBlank()) {
            viewModel.saveExportToUri(srcPath, destUri)
        }
        pendingSaveSourcePath = null
    }

    val openVideoPicker = {
        videoPickerLauncher.launch(
            arrayOf(
                "video/*",
                "video/mp4",
                "video/quicktime",
                "video/x-matroska",
                "video/x-msvideo"
            )
        )
    }

    val saveToFolder: (String) -> Unit = { sourcePath ->
        pendingSaveSourcePath = sourcePath
        val suggestedName = "TopazEnhanced_${System.currentTimeMillis()}.mp4"
        saveVideoLauncher.launch(suggestedName)
    }

    val triggerRenderWithPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startProcessing()
        }
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: TopazRoute.Home.route

    val navigateTo: (TopazRoute) -> Unit = { dest ->
        navController.navigate(dest.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        tonalElevation = 4.dp,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        TopazRoute.entries.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTo(item) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricVioletBright,
                                    selectedTextColor = ElectricVioletBright,
                                    indicatorColor = ElectricViolet.copy(alpha = 0.22f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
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
                if (useNavigationRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        header = {
                            TopazPrismLogo(
                                size = 38.dp,
                                modifier = Modifier.padding(vertical = 12.dp)
                            )
                        },
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        TopazRoute.entries.forEach { item ->
                            val selected = currentRoute == item.route
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTo(item) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.label
                                    )
                                },
                                label = { Text(item.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricBlue,
                                    selectedTextColor = ElectricBlue,
                                    indicatorColor = ElectricViolet.copy(alpha = 0.22f)
                                )
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = TopazRoute.Home.route,
                    modifier = Modifier.weight(1f)
                ) {
                    composable(TopazRoute.Home.route) {
                        HomeScreen(
                            projects = projects,
                            telemetry = telemetry,
                            isImporting = isImporting,
                            onImportClick = openVideoPicker,
                            onSelectUpscalePreset = { preset ->
                                viewModel.applyUpscalePreset(preset)
                                if (selectedVideo == null) openVideoPicker()
                                else navigateTo(TopazRoute.Enhance)
                            },
                            onOpenEnhanceModule = { navigateTo(TopazRoute.Enhance) },
                            onOpenProject = { project ->
                                viewModel.openProject(project) {
                                    if (!project.outputPath.isNullOrBlank()) navigateTo(TopazRoute.Compare)
                                    else navigateTo(TopazRoute.Enhance)
                                }
                            },
                            onOpenHistory = { navigateTo(TopazRoute.History) },
                            onOpenSettings = { navigateTo(TopazRoute.Settings) }
                        )
                    }

                    composable(TopazRoute.Enhance.route) {
                        EnhanceScreen(
                            video = selectedVideo,
                            config = enhancementConfig,
                            telemetry = telemetry,
                            progress = processingProgress,
                            installedModel = installedModel,
                            cloudConfigured = settings.cloudEndpointUrl.startsWith("https://"),
                            onImportClick = openVideoPicker,
                            onApplyPreset = viewModel::applyUpscalePreset,
                            onUpdateConfig = viewModel::updateConfig,
                            onStartProcessing = triggerRenderWithPermission,
                            onCancelProcessing = viewModel::cancelProcessing,
                            onOpenCompare = { navigateTo(TopazRoute.Compare) },
                            onSaveOutput = saveToFolder,
                            onShareOutput = { path -> viewModel.shareExport(context, path) }
                        )
                    }

                    composable(TopazRoute.Compare.route) {
                        CompareScreen(
                            video = selectedVideo,
                            activeProject = activeProject,
                            config = enhancementConfig,
                            progress = processingProgress,
                            onImportClick = openVideoPicker,
                            onGoToEnhance = { navigateTo(TopazRoute.Enhance) },
                            onSaveExport = saveToFolder,
                            onShareExport = { path -> viewModel.shareExport(context, path) }
                        )
                    }

                    composable(TopazRoute.History.route) {
                        HistoryScreen(
                            projects = projects,
                            onOpenProject = { project ->
                                viewModel.openProject(project) {
                                    if (!project.outputPath.isNullOrBlank()) navigateTo(TopazRoute.Compare)
                                    else navigateTo(TopazRoute.Enhance)
                                }
                            },
                            onSaveProject = saveToFolder,
                            onShareProject = { path -> viewModel.shareExport(context, path) },
                            onDeleteProject = viewModel::deleteProject
                        )
                    }

                    composable(TopazRoute.Settings.route) {
                        SettingsScreen(
                            settings = settings,
                            telemetry = telemetry,
                            installedModel = installedModel,
                            storageStats = storageStats,
                            cloudTestResult = cloudTestResult,
                            isTestingCloud = isTestingCloud,
                            onToggleDarkTheme = viewModel::setDarkTheme,
                            onSelectDefaultResolution = viewModel::setDefaultResolution,
                            onSelectDefaultQuality = viewModel::setDefaultQuality,
                            onToggleHardwareAccel = viewModel::setHardwareAcceleration,
                            onToggleThermalGuard = viewModel::setThermalGuard,
                            onImportModelClick = {
                                modelPickerLauncher.launch(arrayOf("*/*"))
                            },
                            onRemoveModelClick = viewModel::removeAiModel,
                            onSaveCloudEndpoint = viewModel::setCloudEndpoint,
                            onTestCloudEndpoint = viewModel::testCloudEndpoint,
                            onClearCache = viewModel::clearCache,
                            onClearExports = viewModel::clearExports
                        )
                    }
                }
            }
        }
    }
}
