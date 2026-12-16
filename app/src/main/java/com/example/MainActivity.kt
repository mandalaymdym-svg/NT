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
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MovieFilter
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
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
import com.example.auth.signOutFromFirebaseAndCredentialManager
import com.example.auth.toAuthenticatedUserUi
import com.example.data.FirestoreUserRepository
import com.example.model.AppTab
import com.example.model.AuthenticatedUserUi
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ProcessExportScreen
import com.example.ui.screens.ProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.DarkBlueSurface
import com.example.ui.theme.DeepNavy
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.NTRecapTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.SoftBlueText
import com.example.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT)
        )
        setContent {
            NTRecapTheme {
                AppRootNavigation()
            }
        }
    }
}

@Composable
private fun AppRootNavigation() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val auth = remember { Firebase.auth }
    val firestoreRepo = remember(context) {
        val dbId = context.applicationContext.getString(R.string.firestore_database_id)
        FirestoreUserRepository(FirebaseFirestore.getInstance(dbId), auth)
    }

    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    var isAutoSigningIn by remember { mutableStateOf(auth.currentUser == null) }

    LaunchedEffect(Unit) {
        if (auth.currentUser == null) {
            attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { isAutoSigningIn = false },
                onUnauthenticated = { isAutoSigningIn = false }
            )
        } else {
            isAutoSigningIn = false
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(isAutoSigningIn = isAutoSigningIn)
    } else {
        val userUi = remember(
            user.uid,
            user.displayName,
            user.email,
            user.photoUrl,
            user.isEmailVerified
        ) { user.toAuthenticatedUserUi() }

        LaunchedEffect(user.uid) {
            firestoreRepo.syncUserProfileOnSignIn(user)
        }

        // Key composition & ViewModel strictly by Firebase UID so switching accounts
        // tears down active listeners and isolates user state cleanly.
        key(user.uid) {
            AuthenticatedStudioShell(
                currentUserId = user.uid,
                currentUserUi = userUi,
                firestoreRepo = firestoreRepo,
                onSignOutRequested = { prepareCleanup ->
                    signOutFromFirebaseAndCredentialManager(
                        credentialManager = credentialManager,
                        scope = scope,
                        onBeforeSignOut = prepareCleanup
                    )
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedStudioShell(
    currentUserId: String,
    currentUserUi: AuthenticatedUserUi,
    firestoreRepo: FirestoreUserRepository,
    onSignOutRequested: (suspend () -> Unit) -> Unit
) {
    val studioViewModel: StudioViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val dbId = app.getString(R.string.firestore_database_id)
                val repo = FirestoreUserRepository(FirebaseFirestore.getInstance(dbId))
                StudioViewModel(
                    appContext = app.applicationContext,
                    currentUserId = currentUserId,
                    firestoreRepo = repo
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

    fun navigateToTab(tab: AppTab) {
        navController.navigate(tab.route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    LaunchedEffect(uiState.userNotice) {
        val notice = uiState.userNotice
        if (!notice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(notice)
            studioViewModel.clearNotice()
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
                        AppTab.SETTINGS -> Icons.Rounded.Settings
                    }
                    NavigationBarItem(
                        selected = currentRoute == tab.route,
                        onClick = { navigateToTab(tab) },
                        icon = {
                            Icon(
                                imageVector = icon,
                                contentDescription = tab.label
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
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
                    onOpenSettingsClick = { navigateToTab(AppTab.SETTINGS) },
                    onOpenProject = { job ->
                        studioViewModel.openProject(job)
                        navigateToTab(AppTab.PROCESSING)
                    }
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
                    onUpdateOriginalAudioMix = studioViewModel::updateOriginalAudioMix,
                    onOpenSettings = { navigateToTab(AppTab.SETTINGS) },
                    onResumeActiveJob = { navigateToTab(AppTab.PROCESSING) },
                    onStartPipeline = {
                        val error = studioViewModel.validateBeforeStart()
                        if (error != null) {
                            scope.launch {
                                snackbarHostState.showSnackbar(error)
                            }
                            if (uiState.videoMeta != null) {
                                navigateToTab(AppTab.SETTINGS)
                            }
                        } else {
                            studioViewModel.startRecapPipeline()
                            navigateToTab(AppTab.PROCESSING)
                        }
                    }
                )
            }

            composable(AppTab.PROCESSING.route) {
                ProcessExportScreen(
                    uiState = uiState,
                    onCancel = studioViewModel::cancelPipeline,
                    onRetry = studioViewModel::retryFailedPipeline,
                    onRenderFinalVideo = studioViewModel::renderFinalRecapVideo,
                    onDownloadVideo = studioViewModel::downloadVideoToGallery,
                    onGoToStudio = { navigateToTab(AppTab.STUDIO) }
                )
            }

            composable(AppTab.PROJECTS.route) {
                ProjectsScreen(
                    projects = allProjects,
                    onOpenProject = { job ->
                        studioViewModel.openProject(job)
                        navigateToTab(AppTab.PROCESSING)
                    },
                    onDeleteProject = studioViewModel::deleteProject,
                    onCreateNew = { navigateToTab(AppTab.STUDIO) }
                )
            }

            composable(AppTab.SETTINGS.route) {
                SettingsScreen(
                    currentSettings = apiSettings,
                    currentUser = currentUserUi,
                    diagnosticState = diagnosticState,
                    onSaveSettings = { updated ->
                        studioViewModel.saveApiSettings(updated, "ပြင်ဆင်ချက်များကို သိမ်းဆည်းပြီးပါပြီ")
                    },
                    onTestConnections = studioViewModel::testProviderConnections,
                    onSaveSingleKey = studioViewModel::saveSingleApiKey,
                    onDeleteApiKey = studioViewModel::deleteApiKey,
                    onTestSingleProvider = studioViewModel::testSingleProviderConnection,
                    onSignOutClick = {
                        onSignOutRequested { studioViewModel.prepareForSignOut() }
                    }
                )
            }
        }
    }
}
