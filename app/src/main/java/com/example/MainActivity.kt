package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoGraph
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.AppStrings
import com.example.model.AppTab
import com.example.model.ROUTE_SCRIPT_PROCESSING
import com.example.model.ROUTE_SCRIPT_RESULT
import com.example.model.ROUTE_SETTINGS
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProcessExportScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ScriptProcessingScreen
import com.example.ui.screens.ScriptResultScreen
import com.example.ui.screens.ScriptScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.NTRecapTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SoftBlueText
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            NTRecapTheme {
                StudioShell()
            }
        }
    }
}

@Composable
private fun StudioShell() {
    val studioViewModel: StudioViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                StudioViewModel(
                    appContext = app.applicationContext,
                    currentUserId = "default_local"
                )
            }
        }
    )

    val uiState by studioViewModel.uiState.collectAsStateWithLifecycle()
    val apiSettings by studioViewModel.apiSettings.collectAsStateWithLifecycle()
    val allProjects by studioViewModel.allProjects.collectAsStateWithLifecycle()
    val diagnosticState by studioViewModel.diagnosticState.collectAsStateWithLifecycle()
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route ?: AppTab.HOME.route
    val strings = AppStrings.of(apiSettings.appLanguage)

    fun navigateToTab(tab: AppTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun openSettings() {
        navController.navigate(ROUTE_SETTINGS) {
            launchSingleTop = true
        }
    }

    LaunchedEffect(uiState.userNotice) {
        val notice = uiState.userNotice
        if (!notice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(notice)
            studioViewModel.clearNotice()
        }
    }

    LaunchedEffect(uiState.promoClipState.shouldNavigateToScriptResult) {
        if (uiState.promoClipState.shouldNavigateToScriptResult) {
            studioViewModel.consumeScriptResultNavigation()
            navController.navigate(ROUTE_SCRIPT_RESULT) {
                popUpTo(ROUTE_SCRIPT_PROCESSING) { inclusive = true }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = DeepNavy,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            NavigationBar(
                containerColor = DarkBlueSurface,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("main_bottom_navigation")
            ) {
                AppTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        AppTab.HOME -> Icons.Rounded.Home
                        AppTab.STUDIO -> Icons.Rounded.MovieFilter
                        AppTab.PROCESSING -> Icons.Rounded.AutoGraph
                        AppTab.PROJECTS -> Icons.Rounded.FolderCopy
                        AppTab.SCRIPT -> Icons.Rounded.Description
                    }
                    val tabTitle = strings.tabLabel(tab)
                    val isSelected = currentRoute == tab.route ||
                        (tab == AppTab.SCRIPT && (currentRoute == ROUTE_SCRIPT_PROCESSING || currentRoute == ROUTE_SCRIPT_RESULT))
                    NavigationBarItem(
                        selected = isSelected,
                        onClick = { navigateToTab(tab) },
                        icon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = tabTitle
                            )
                        },
                        label = {
                            Text(
                                text = tabTitle,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NeonCyan,
                            selectedTextColor = NeonCyan,
                            indicatorColor = ElectricBlueContainer,
                            unselectedIconColor = SoftBlueText,
                            unselectedTextColor = SoftBlueText
                        ),
                        modifier = Modifier.testTag("nav_tab_${tab.route}")
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = AppTab.HOME.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable(AppTab.HOME.route) {
                HomeScreen(
                    apiSettings = apiSettings,
                    recentProjects = allProjects,
                    onCreateRecapClick = { navigateToTab(AppTab.STUDIO) },
                    onOpenProjectsClick = { navigateToTab(AppTab.PROJECTS) },
                    onOpenSettingsClick = { openSettings() },
                    onOpenProject = { job ->
                        val isScript = studioViewModel.openProject(job)
                        if (isScript) {
                            navController.navigate(ROUTE_SCRIPT_RESULT) { launchSingleTop = true }
                        } else {
                            navigateToTab(AppTab.PROCESSING)
                        }
                    },
                    onLanguageChange = studioViewModel::updateAppLanguage
                )
            }

            composable(AppTab.STUDIO.route) {
                StudioHomeScreen(
                    uiState = uiState,
                    apiSettings = apiSettings,
                    onVideoPicked = studioViewModel::onVideoSelected,
                    onSelectTab = studioViewModel::selectToolTab,
                    onUpdateSubtitle = studioViewModel::updateSubtitleConfig,
                    onUpdateBlur = studioViewModel::updateBlurConfig,
                    onUpdateVideoOutput = studioViewModel::updateVideoOutputOptions,
                    onUpdateWatermark = studioViewModel::updateWatermarkConfig,
                    onLogoPicked = studioViewModel::setWatermarkLogo,
                    onClearLogo = studioViewModel::clearWatermarkLogo,
                    onUpdateOriginalAudioMix = studioViewModel::updateOriginalAudioMix,
                    onOpenSettings = { openSettings() },
                    onResumeActiveJob = { navigateToTab(AppTab.PROCESSING) },
                    onStartPipeline = {
                        val error = studioViewModel.validateBeforeStart()
                        if (error != null) {
                            scope.launch {
                                snackbarHostState.showSnackbar(error)
                            }
                            if (uiState.videoMeta != null) {
                                openSettings()
                            }
                        } else {
                            studioViewModel.startRecapPipeline()
                            navigateToTab(AppTab.PROCESSING)
                        }
                    },
                    onSelectTone = studioViewModel::updateContentTone,
                    onSaveStylePreset = studioViewModel::saveStylePreset,
                    onApplyStylePreset = studioViewModel::applyStylePreset,
                    onDeleteStylePreset = studioViewModel::deleteStylePreset
                )
            }

            composable(AppTab.PROCESSING.route) {
                ProcessExportScreen(
                    uiState = uiState,
                    appLanguage = apiSettings.appLanguage,
                    onCancel = studioViewModel::cancelPipeline,
                    onRetry = studioViewModel::retryFailedPipeline,
                    onRenderFinalVideo = studioViewModel::renderFinalRecapVideo,
                    onDownloadVideo = studioViewModel::downloadVideoToGallery,
                    onGoToStudio = { navigateToTab(AppTab.STUDIO) },
                    onThumbnailCaptionChange = studioViewModel::updateThumbnailCaption,
                    onHashtagsChange = studioViewModel::updateThumbnailHashtagsText,
                    onSelectThumbnailCandidate = studioViewModel::selectThumbnailCandidate,
                    onRegenerateThumbnail = { studioViewModel.generateTikTokThumbnailAndHashtags(forceRegenerate = true) },
                    onDownloadThumbnail = studioViewModel::downloadThumbnailToGallery,
                    onPrepareThumbnailForShare = studioViewModel::prepareCaptionedThumbnailFile
                )
            }

            composable(AppTab.PROJECTS.route) {
                ProjectsScreen(
                    projects = allProjects,
                    onOpenProject = { job ->
                        val isScript = studioViewModel.openProject(job)
                        if (isScript) {
                            navController.navigate(ROUTE_SCRIPT_RESULT) { launchSingleTop = true }
                        } else {
                            navigateToTab(AppTab.PROCESSING)
                        }
                    },
                    onDeleteProject = studioViewModel::deleteProject,
                    onCreateNew = { navigateToTab(AppTab.STUDIO) }
                )
            }

            composable(AppTab.SCRIPT.route) {
                ScriptScreen(
                    state = uiState.promoClipState,
                    apiSettings = apiSettings,
                    onOpenSettings = { openSettings() },
                    onScriptChange = studioViewModel::updatePromoScript,
                    onFillFreeScript = studioViewModel::fillDefaultTikTokPromoScript,
                    onGenerateVoice = studioViewModel::generatePromoVoiceover,
                    onSaveVoiceWav = studioViewModel::savePromoVoiceoverToDevice,
                    onSelectSourceMode = studioViewModel::setPromoSourceMode,
                    onRecordingPicked = studioViewModel::onPromoRecordingPicked,
                    onClearRecording = studioViewModel::clearPromoRecording,
                    onSelectSyncMode = studioViewModel::setPromoSyncMode,
                    onScreenshotsPicked = studioViewModel::addPromoScreenshots,
                    onRemoveScreenshot = studioViewModel::removePromoScreenshot,
                    onMoveScreenshot = studioViewModel::movePromoScreenshot,
                    onSelectTransition = studioViewModel::setPromoTransitionEffect,
                    onSelectAspectRatio = studioViewModel::setPromoAspectRatio,
                    onToggleCaptions = studioViewModel::setPromoBurnCaptions,
                    onRenderClipVideo = {
                        val err = studioViewModel.validatePromoBeforeRender()
                        if (err != null) {
                            scope.launch { snackbarHostState.showSnackbar(err) }
                        } else {
                            studioViewModel.renderPromoClipVideo()
                            navController.navigate(ROUTE_SCRIPT_PROCESSING) { launchSingleTop = true }
                        }
                    },
                    onSaveClipToGallery = studioViewModel::savePromoClipToGallery,
                    onTopicChange = studioViewModel::updatePromoTopic,
                    onGenerateScript = studioViewModel::generateAiPromoScript,
                    onSelectThumbnailCandidate = studioViewModel::selectPromoThumbnailCandidate,
                    onThumbnailCaptionChange = studioViewModel::updatePromoThumbnailCaption,
                    onHashtagsChange = studioViewModel::updatePromoHashtagsText,
                    onRegenerateThumbnail = { studioViewModel.generatePromoThumbnailAndHashtags() },
                    onSaveThumbnail = studioViewModel::savePromoThumbnailToGallery,
                    onViewLastResult = {
                        if (uiState.promoClipState.isRenderingClip) {
                            navController.navigate(ROUTE_SCRIPT_PROCESSING) { launchSingleTop = true }
                        } else {
                            navController.navigate(ROUTE_SCRIPT_RESULT) { launchSingleTop = true }
                        }
                    },
                    onSelectTone = studioViewModel::setPromoTone,
                    onCustomBgmPicked = studioViewModel::onCustomBgmPicked,
                    onClearCustomBgm = studioViewModel::clearCustomBgm,
                    onCustomBgmVolumeChange = studioViewModel::setCustomBgmVolume,
                    onHookEnabledChange = studioViewModel::setPromoHookEnabled,
                    onHookTextChange = studioViewModel::setPromoHookText,
                    onOutroEnabledChange = studioViewModel::setPromoOutroEnabled,
                    onOutroTextChange = studioViewModel::setPromoOutroText
                )
            }

            composable(ROUTE_SCRIPT_PROCESSING) {
                ScriptProcessingScreen(
                    state = uiState.promoClipState,
                    onBack = { navController.popBackStack() },
                    onRetry = {
                        val err = studioViewModel.validatePromoBeforeRender()
                        if (err != null) {
                            scope.launch { snackbarHostState.showSnackbar(err) }
                        } else {
                            studioViewModel.renderPromoClipVideo()
                        }
                    },
                    onOpenResult = {
                        navController.navigate(ROUTE_SCRIPT_RESULT) {
                            popUpTo(ROUTE_SCRIPT_PROCESSING) { inclusive = true }
                            launchSingleTop = true
                        }
                    }
                )
            }

            composable(ROUTE_SCRIPT_RESULT) {
                ScriptResultScreen(
                    state = uiState.promoClipState,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { openSettings() },
                    onSaveClipToGallery = studioViewModel::savePromoClipToGallery,
                    onSelectThumbnailCandidate = studioViewModel::selectPromoThumbnailCandidate,
                    onThumbnailCaptionChange = studioViewModel::updatePromoThumbnailCaption,
                    onHashtagsChange = studioViewModel::updatePromoHashtagsText,
                    onRegenerateThumbnail = { studioViewModel.generatePromoThumbnailAndHashtags() },
                    onSaveThumbnail = studioViewModel::savePromoThumbnailToGallery,
                    onPrepareThumbnailForShare = studioViewModel::prepareCaptionedThumbnailFile
                )
            }

            composable(ROUTE_SETTINGS) {
                SettingsScreen(
                    currentSettings = apiSettings,
                    diagnosticState = diagnosticState,
                    onSaveSettings = { updated ->
                        studioViewModel.saveApiSettings(updated, "ပြင်ဆင်ချက်များကို သိမ်းဆည်းပြီးပါပြီ")
                    },
                    onTestConnections = studioViewModel::testProviderConnections,
                    onSaveSingleKey = studioViewModel::saveSingleApiKey,
                    onDeleteApiKey = studioViewModel::deleteApiKey,
                    onTestSingleProvider = studioViewModel::testSingleProviderConnection,
                    onLanguageChange = studioViewModel::updateAppLanguage,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
