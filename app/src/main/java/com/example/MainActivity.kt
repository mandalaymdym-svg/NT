package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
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
import com.example.auth.attemptAutoSignIn
import com.example.auth.authStateFlow
import com.example.auth.getAppSigningSha1
import com.example.auth.isFirebaseConfigured
import com.example.auth.signOut
import com.example.data.AppUpdateRepository
import com.example.data.AppUpdateRequirement
import com.example.data.AppUpdateStatus
import com.example.data.UserProfileRepository
import com.example.model.AppStrings
import com.example.model.AppTab
import com.example.model.ROUTE_PROCESSING
import com.example.model.ROUTE_SCRIPT_PROCESSING
import com.example.model.ROUTE_SCRIPT_RESULT
import com.example.model.ROUTE_SETTINGS
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProcessExportScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.ScriptProcessingScreen
import com.example.ui.screens.ScriptResultScreen
import com.example.ui.screens.ScriptScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.components.CinemaGlowDivider
import com.example.ui.components.ForceUpdateDialog
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.DarkBlueCard
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.DeepNavyElevated
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.NTRecapTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OutlineCyanGlow
import com.example.ui.theme.OutlineCyanSubtle
import com.example.ui.theme.SoftBlueText
import com.example.ui.theme.TextWhite
import com.example.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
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
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot() {
    val context = LocalContext.current
    val firebaseReady = remember(context) { isFirebaseConfigured(context) }
    if (!firebaseReady) {
        val sha1 = remember(context) { getAppSigningSha1(context) ?: "Unavailable" }
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .fillMaxSize()
                .background(DeepNavy)
                .padding(24.dp),
            contentAlignment = androidx.compose.ui.Alignment.Center
        ) {
            androidx.compose.material3.Card(
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = DarkBlueCard),
                border = androidx.compose.foundation.BorderStroke(1.dp, OutlineCyanGlow)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "စနစ်ပြင်ဆင်မှု မပြည့်စုံသေးပါ",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "အက်ပ်ကို ပြန်လည်ဖွင့်ကြည့်ပါ သို့မဟုတ် အကူအညီရယူရန် Support ကို ဆက်သွယ်ပေးပါ။",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
        }
        return
    }

    val auth = remember { Firebase.auth }
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var autoSignInChecked by remember { mutableStateOf(auth.currentUser != null) }

    LaunchedEffect(Unit) {
        if (!autoSignInChecked) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = { autoSignInChecked = true },
                onUnauthenticated = { autoSignInChecked = true },
                scope = scope
            )
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { /* AuthStateListener updates currentUser reactively */ }
        )
    } else {
        LaunchedEffect(user.uid) {
            runCatching {
                UserProfileRepository(context.applicationContext).upsertUserProfile(user)
            }
        }
        key(user.uid) {
            val updateRepo = remember(context.applicationContext) {
                AppUpdateRepository(context.applicationContext)
            }
            val liveUpdateStatus by remember(updateRepo) {
                updateRepo.observeUpdateStatus()
            }.collectAsStateWithLifecycle(initialValue = AppUpdateStatus())
            var manualUpdateOverride by remember { mutableStateOf<AppUpdateStatus?>(null) }
            var isCheckingUpdate by remember { mutableStateOf(false) }
            var dismissedOptionalVersion by remember { mutableStateOf<Int?>(null) }
            LaunchedEffect(liveUpdateStatus) {
                manualUpdateOverride = null
            }

            val activeUpdateStatus = manualUpdateOverride ?: liveUpdateStatus
            val showUpdateDialog = when (activeUpdateStatus.requirement) {
                AppUpdateRequirement.REQUIRED -> true
                AppUpdateRequirement.OPTIONAL -> dismissedOptionalVersion != activeUpdateStatus.latestVersionCode
                AppUpdateRequirement.NONE -> false
            }

            StudioShell(
                currentUser = user,
                onSignOut = {
                    signOut(credentialManager = credentialManager, scope = scope)
                },
                isCheckingUpdates = isCheckingUpdate,
                onCheckForUpdates = { onResult ->
                    if (!isCheckingUpdate) {
                        scope.launch {
                            isCheckingUpdate = true
                            val res = updateRepo.checkOnce()
                            res.fold(
                                onSuccess = { fresh ->
                                    manualUpdateOverride = fresh
                                    if (fresh.requirement == AppUpdateRequirement.NONE) {
                                        dismissedOptionalVersion = null
                                        onResult("နောက်ဆုံးထွက် Version (v${fresh.currentVersionName}) ကို အသုံးပြုနေပါပြီ။")
                                    } else {
                                        dismissedOptionalVersion = null
                                    }
                                },
                                onFailure = {
                                    onResult("Update စစ်ဆေး၍ မရပါ။ အင်တာနက် စစ်ဆေးပြီး ပြန်စမ်းပေးပါ။")
                                }
                            )
                            isCheckingUpdate = false
                        }
                    }
                }
            )

            if (showUpdateDialog) {
                ForceUpdateDialog(
                    status = activeUpdateStatus,
                    isChecking = isCheckingUpdate,
                    onRecheck = {
                        if (!isCheckingUpdate) {
                            scope.launch {
                                isCheckingUpdate = true
                                val res = updateRepo.checkOnce()
                                res.onSuccess { fresh ->
                                    manualUpdateOverride = fresh
                                    if (fresh.requirement == AppUpdateRequirement.NONE) {
                                        dismissedOptionalVersion = null
                                    }
                                }
                                isCheckingUpdate = false
                            }
                        }
                    },
                    onDismissOptional = {
                        dismissedOptionalVersion = activeUpdateStatus.latestVersionCode
                    }
                )
            }
        }
    }
}

@Composable
private fun StudioShell(
    currentUser: FirebaseUser,
    onSignOut: () -> Unit,
    isCheckingUpdates: Boolean = false,
    onCheckForUpdates: ((String) -> Unit) -> Unit = {}
) {
    val studioViewModel: StudioViewModel = viewModel(
        key = currentUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                StudioViewModel(
                    appContext = app.applicationContext,
                    currentUserId = currentUser.uid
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
        val isActiveRecapJob = uiState.isProcessing || uiState.isRenderingVideo
        val targetRoute = if (tab == AppTab.STUDIO && isActiveRecapJob) {
            ROUTE_PROCESSING
        } else {
            tab.route
        }
        val leavingSettings = currentRoute == ROUTE_SETTINGS
        val leavingFinishedProcessing = currentRoute == ROUTE_PROCESSING && !isActiveRecapJob
        if (leavingSettings && tab == AppTab.HOME) {
            navController.popBackStack(AppTab.HOME.route, inclusive = false)
            if (navController.currentDestination?.route != AppTab.HOME.route) {
                navController.navigate(AppTab.HOME.route) {
                    popUpTo(navController.graph.findStartDestination().id) {
                        inclusive = false
                        saveState = false
                    }
                    launchSingleTop = true
                }
            }
            return
        }
        val shouldSave = !leavingSettings && !leavingFinishedProcessing
        val shouldRestore = !leavingSettings && !(tab == AppTab.STUDIO && !isActiveRecapJob)
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = shouldSave
            }
            launchSingleTop = true
            restoreState = shouldRestore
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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DeepNavyElevated)
                    .navigationBarsPadding()
            ) {
                CinemaGlowDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp)
                        .testTag("main_bottom_navigation"),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppTab.entries.forEach { tab ->
                        val icon = when (tab) {
                            AppTab.HOME -> Icons.Rounded.Home
                            AppTab.STUDIO -> Icons.Rounded.MovieFilter
                            AppTab.SCRIPT -> Icons.Rounded.Description
                            AppTab.PROJECTS -> Icons.Rounded.FolderCopy
                        }
                        val tabTitle = strings.tabLabel(tab)
                        val isSelected = currentRoute == tab.route ||
                            (tab == AppTab.STUDIO && currentRoute == ROUTE_PROCESSING) ||
                            (tab == AppTab.SCRIPT && (currentRoute == ROUTE_SCRIPT_PROCESSING || currentRoute == ROUTE_SCRIPT_RESULT))
                        val pillShape = RoundedCornerShape(12.dp)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .clip(pillShape)
                                .semantics { selected = isSelected }
                                .then(
                                    if (isSelected) {
                                        Modifier.background(ElectricBlueContainer.copy(alpha = 0.72f))
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable(role = Role.Tab, onClick = { navigateToTab(tab) })
                                .padding(horizontal = 1.dp, vertical = 5.dp)
                                .testTag("nav_tab_${tab.route}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = tabTitle,
                                tint = if (isSelected) ElectricBlue else SoftBlueText,
                                modifier = Modifier.size(21.dp)
                            )
                            Text(
                                text = tabTitle,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.5.sp,
                                    lineHeight = 11.sp,
                                    letterSpacing = (-0.25).sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (isSelected) ElectricBlue else SoftBlueText,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                softWrap = true,
                                overflow = TextOverflow.Clip
                            )
                        }
                    }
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
                    onCreateRecapClick = {
                        if (uiState.isProcessing || uiState.isRenderingVideo) {
                            navigateToTab(AppTab.STUDIO)
                        } else {
                            studioViewModel.startNewRecap()
                            navController.navigate(AppTab.STUDIO.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = false
                                }
                                launchSingleTop = true
                                restoreState = false
                            }
                        }
                    },
                    onOpenProjectsClick = { navigateToTab(AppTab.PROJECTS) },
                    onOpenSettingsClick = { openSettings() },
                    onOpenProject = { job ->
                        val isScript = studioViewModel.openProject(job)
                        if (isScript) {
                            navController.navigate(ROUTE_SCRIPT_RESULT) { launchSingleTop = true }
                        } else {
                            navController.navigate(ROUTE_PROCESSING) { launchSingleTop = true }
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
                    onOpenSettings = { openSettings() },
                    onResumeActiveJob = { navController.navigate(ROUTE_PROCESSING) { launchSingleTop = true } },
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
                            navController.navigate(ROUTE_PROCESSING) { launchSingleTop = true }
                        }
                    },
                    onSelectTone = studioViewModel::updateContentTone,
                    onUpdateCopyrightSafe = studioViewModel::updateCopyrightSafeConfig
                )
            }

            composable(ROUTE_PROCESSING) {
                ProcessExportScreen(
                    uiState = uiState,
                    appLanguage = apiSettings.appLanguage,
                    onCancel = studioViewModel::cancelPipeline,
                    onRetry = studioViewModel::retryFailedPipeline,
                    onRenderFinalVideo = studioViewModel::renderFinalRecapVideo,
                    onDownloadVideo = studioViewModel::downloadVideoToGallery,
                    onGoToStudio = {
                        navController.navigate(AppTab.STUDIO.route) {
                            launchSingleTop = true
                        }
                    },
                    onThumbnailCaptionChange = studioViewModel::updateThumbnailCaption,
                    onPostCaptionChange = studioViewModel::updateThumbnailPostCaption,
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
                            navController.navigate(ROUTE_PROCESSING) { launchSingleTop = true }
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
                    onPostCaptionChange = studioViewModel::updatePromoPostCaption,
                    onHashtagsChange = studioViewModel::updatePromoHashtagsText,
                    onRegenerateThumbnail = { studioViewModel.generatePromoThumbnailAndHashtags() },
                    onSaveThumbnail = studioViewModel::savePromoThumbnailToGallery,
                    onPrepareThumbnailForShare = studioViewModel::prepareCaptionedThumbnailFile
                )
            }

            composable(ROUTE_SETTINGS) {
                val settingsContext = LocalContext.current
                val profileRepo = remember(settingsContext) { UserProfileRepository(settingsContext.applicationContext) }
                var displayNameOverride by remember(currentUser.uid) { mutableStateOf(currentUser.displayName.orEmpty()) }
                var isSavingProfile by remember { mutableStateOf(false) }
                var profileStatusMessage by remember { mutableStateOf<String?>(null) }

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
                    onBack = { navController.popBackStack() },
                    userId = com.example.auth.formatShortUserId(currentUser.uid),
                    userDisplayName = displayNameOverride.ifBlank { currentUser.displayName },
                    userEmail = currentUser.email,
                    userPhotoUrl = currentUser.photoUrl?.toString(),
                    isSavingProfile = isSavingProfile,
                    profileStatusMessage = profileStatusMessage,
                    onSaveProfileName = { newName ->
                        scope.launch {
                            isSavingProfile = true
                            profileStatusMessage = null
                            val res = profileRepo.updateDisplayName(newName)
                            isSavingProfile = false
                            res.fold(
                                onSuccess = { savedName ->
                                    displayNameOverride = savedName
                                    profileStatusMessage = "Profile အမည်ကို သိမ်းဆည်းပြီးပါပြီ"
                                },
                                onFailure = { err ->
                                    snackbarHostState.showSnackbar(err.message ?: "Profile ပြင်ဆင်၍ မရပါ")
                                }
                            )
                        }
                    },
                    onSignOut = onSignOut,
                    isCheckingUpdates = isCheckingUpdates,
                    onCheckForUpdates = {
                        onCheckForUpdates { msg ->
                            scope.launch { snackbarHostState.showSnackbar(msg) }
                        }
                    }
                )
            }
        }
    }
}
