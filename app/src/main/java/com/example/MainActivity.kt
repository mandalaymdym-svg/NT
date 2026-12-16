package com.example

import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.ui.screens.ProcessExportScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StudioHomeScreen
import com.example.ui.theme.NTRecapTheme
import com.example.viewmodel.StudioViewModel
import kotlinx.coroutines.launch

const val ROUTE_STUDIO = "studio_home"
const val ROUTE_SETTINGS = "api_settings"
const val ROUTE_PROCESS = "process_export"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
        )
        setContent {
            NTRecapTheme {
                val studioViewModel: StudioViewModel = viewModel()
                val uiState by studioViewModel.uiState.collectAsStateWithLifecycle()
                val apiSettings by studioViewModel.apiSettings.collectAsStateWithLifecycle()
                val diagnosticState by studioViewModel.diagnosticState.collectAsStateWithLifecycle()
                val navController = rememberNavController()
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()

                LaunchedEffect(uiState.userNotice) {
                    val notice = uiState.userNotice
                    if (!notice.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(notice)
                        studioViewModel.clearNotice()
                    }
                }

                Box(modifier = Modifier.fillMaxSize()) {
                    NavHost(
                        navController = navController,
                        startDestination = ROUTE_STUDIO
                    ) {
                        composable(ROUTE_STUDIO) {
                            StudioHomeScreen(
                                uiState = uiState,
                                apiSettings = apiSettings,
                                onVideoPicked = studioViewModel::onVideoSelected,
                                onLogoPicked = studioViewModel::onLogoImagePicked,
                                onSelectTab = studioViewModel::selectToolTab,
                                onUpdateSubtitle = studioViewModel::updateSubtitleConfig,
                                onUpdateBlur = studioViewModel::updateBlurConfig,
                                onUpdateLogo = studioViewModel::updateLogoConfig,
                                onUpdateWatermark = studioViewModel::updateWatermarkConfig,
                                onUpdateOriginalAudioMix = studioViewModel::updateOriginalAudioMix,
                                onOpenSettings = { navController.navigate(ROUTE_SETTINGS) },
                                onResumeActiveJob = { navController.navigate(ROUTE_PROCESS) },
                                onStartPipeline = {
                                    val error = studioViewModel.validateKeysBeforeStart()
                                    if (error != null) {
                                        scope.launch {
                                            snackbarHostState.showSnackbar(error)
                                        }
                                        navController.navigate(ROUTE_SETTINGS)
                                    } else {
                                        studioViewModel.startRecapPipeline()
                                        navController.navigate(ROUTE_PROCESS)
                                    }
                                }
                            )
                        }

                        composable(ROUTE_SETTINGS) {
                            SettingsScreen(
                                currentSettings = apiSettings,
                                diagnosticState = diagnosticState,
                                onSaveAndChange = { updated ->
                                    studioViewModel.saveApiSettings(updated, "Keys & female voice settings saved")
                                },
                                onTestConnections = studioViewModel::testProviderConnections,
                                onRefreshUsage = studioViewModel::refreshElevenLabsUsage,
                                onPreviewVoice = studioViewModel::previewVoice,
                                onStopPreview = studioViewModel::stopVoicePreview,
                                onBack = { navController.popBackStack() }
                            )
                        }

                        composable(ROUTE_PROCESS) {
                            ProcessExportScreen(
                                uiState = uiState,
                                onCancel = studioViewModel::cancelPipeline,
                                onRetry = studioViewModel::retryFailedPipeline,
                                onDownloadVideo = studioViewModel::downloadVideoToGallery,
                                onDownloadThumbnail = studioViewModel::downloadThumbnailToGallery,
                                onCustomizeThumbnail = studioViewModel::updateThumbnailCustomization,
                                onUpdateTikTokMeta = studioViewModel::updateTikTokCaptionAndHashtags,
                                onCopyNotice = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 68.dp, start = 16.dp, end = 16.dp)
                    )
                }
            }
        }
    }
}
