package com.example.viewmodel

import android.content.Context
import android.net.Uri
import androidx.core.content.res.ResourcesCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.audio.DialogueSelector
import com.example.audio.LanguageAndVoiceRouter
import com.example.audio.VoiceAudioCleaner
import com.example.audio.VoiceoverRouter
import com.example.data.RecapJobEntity
import com.example.data.RecapJobRepository
import com.example.data.ResolvedBackendCredentials
import com.example.data.SettingsRepository
import com.example.data.StudioDatabase
import com.example.media.DialogueTimelineCompactor
import com.example.media.GlVideoRenderer
import com.example.media.VideoProcessor
import com.example.model.APP_BRAND_NAME
import com.example.model.AppLanguage
import com.example.model.ApiKeyField
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
import com.example.model.NARA_MINI_MODEL_ID
import com.example.model.NaraVoicePreset
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepType
import com.example.model.PipelineStepUi
import com.example.model.ProviderDiagnosticState
import com.example.model.RecapExportResult
import com.example.model.RenderStage
import com.example.model.StudioOverlayConfig
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.SubtitleFontFamily
import com.example.model.TranscriptSegment
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoMeta
import com.example.model.VideoQualityOption
import com.example.model.WatermarkConfig
import com.example.network.RecapApiClient
import com.example.subtitle.SubtitleCueGenerator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

data class StudioUiState(
    val videoMeta: VideoMeta? = null,
    val isUploadingVideo: Boolean = false,
    val uploadProgress: Float = 0f,
    val uploadError: String? = null,
    val activeToolTab: StudioToolTab? = null,
    val overlayConfig: StudioOverlayConfig = StudioOverlayConfig(),
    val isProcessing: Boolean = false,
    val hasRecoverableJob: Boolean = false,
    val activeJobId: String? = null,
    val overallProgress: Float = 0f,
    val statusHeadline: String = "လုပ်ငန်းစဉ် စတင်ရန် အသင့်ဖြစ်နေပါပြီ",
    val pipelineSteps: List<PipelineStepUi> = PipelineStepType.entries.map { PipelineStepUi(it) },
    val pipelineError: String? = null,
    val canRenderFinalMp4: Boolean = false,
    val isRenderingVideo: Boolean = false,
    val renderProgress: Float = 0f,
    val renderStage: RenderStage = RenderStage.IDLE,
    val renderHeadline: String = "",
    val renderError: String? = null,
    val exportResult: RecapExportResult? = null,
    val isSavingVideo: Boolean = false,
    val thumbnailCaption: String = "",
    val thumbnailPostCaption: String = "",
    val thumbnailHashtagsText: String = "",
    val thumbnailTimestampMs: Long = 0L,
    val thumbnailRawFramePath: String = "",
    val thumbnailCandidatePaths: List<String> = emptyList(),
    val isGeneratingThumbnail: Boolean = false,
    val isSavingThumbnail: Boolean = false,
    val savedThumbnailUri: String? = null,
    val thumbnailDesignConfig: com.example.model.ThumbnailDesignConfig = com.example.model.ThumbnailDesignConfig(),
    val promoClipState: com.example.model.PromoClipState = com.example.model.PromoClipState(),
    val stylePresets: List<com.example.model.StylePreset> = emptyList(),
    val userNotice: String? = null,
    val failedVoiceEngine: com.example.model.VoiceEngine? = null,
    val nextRetryVoiceEngine: com.example.model.VoiceEngine? = null,
    val voiceTestState: VoiceTestState = VoiceTestState(),
    val episodeSplitMode: com.example.model.EpisodeSplitMode = com.example.model.EpisodeSplitMode.OFF,
    val isSplittingEpisodes: Boolean = false,
    val episodeParts: List<com.example.model.EpisodePartResult> = emptyList(),
    val batchQueueItems: List<com.example.model.BatchQueueItem> = emptyList(),
    val isBatchRunning: Boolean = false,
    val proStudioConfig: com.example.model.ProStudioConfig = com.example.model.ProStudioConfig()
)

data class VoiceTestState(
    val isTesting: Boolean = false,
    val isPlaying: Boolean = false,
    val statusText: String = "",
    val isError: Boolean = false,
    val failedEngine: com.example.model.VoiceEngine? = null,
    val retryEngine: com.example.model.VoiceEngine? = null
)

class StudioViewModel(
    private val appContext: Context,
    private val currentUserId: String = "default_local"
) : ViewModel() {

    private val context: Context = appContext.applicationContext
    private val settingsRepo = SettingsRepository(context, currentUserId)
    private val jobRepo = RecapJobRepository(StudioDatabase.getInstance(context).recapJobDao(), currentUserId)
    private val apiClient = RecapApiClient()
    private val voiceoverRouter = VoiceoverRouter(apiClient)

    private val _apiSettings = MutableStateFlow(ApiSettings())
    val apiSettings: StateFlow<ApiSettings> = _apiSettings.asStateFlow()

    private val _allProjects = MutableStateFlow<List<RecapJobEntity>>(emptyList())
    val allProjects: StateFlow<List<RecapJobEntity>> = _allProjects.asStateFlow()

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _diagnosticState = MutableStateFlow(ProviderDiagnosticState())
    val diagnosticState: StateFlow<ProviderDiagnosticState> = _diagnosticState.asStateFlow()

    private var pipelineJob: Job? = null
    private var renderJob: Job? = null
    private var thumbnailJob: Job? = null
    private var draftSaveJob: Job? = null
    private var voiceTestJob: Job? = null
    private var batchQueueJob: Job? = null
    private var proStudioPersistJob: Job? = null
    private var voiceTestPlayer: android.media.MediaPlayer? = null
    private var lastPersistedJob: RecapJobEntity? = null

    init {
        viewModelScope.launch {
            settingsRepo.apiSettingsFlow.collect { latest ->
                _apiSettings.value = latest
                apiClient.setProxyBaseUrl(
                    latest.cloudflareWorkerUrl.ifBlank { com.example.model.DEFAULT_CLOUDFLARE_WORKER_URL }
                )
            }
        }
        viewModelScope.launch {
            jobRepo.allJobsFlow.collect { latest ->
                _allProjects.value = latest
            }
        }
        viewModelScope.launch {
            settingsRepo.stylePresetsFlow.collect { presets ->
                _uiState.update { it.copy(stylePresets = presets) }
            }
        }
        viewModelScope.launch {
            val savedSubtitle = runCatching { settingsRepo.savedSubtitleConfigFlow.first() }.getOrNull()
            val savedBlur = runCatching { settingsRepo.savedBlurConfigFlow.first() }.getOrDefault(BlurOverlayConfig())
            val savedCopyrightSafe = runCatching { settingsRepo.savedCopyrightSafeConfigFlow.first() }
                .getOrDefault(com.example.model.CopyrightSafeConfig())
            val rawSavedWatermark = settingsRepo.savedWatermarkConfigFlow.first()
            val validWmLogoPath = rawSavedWatermark.logoImagePath.takeIf { it.isNotBlank() && File(it).exists() }.orEmpty()
            val savedWatermark = rawSavedWatermark.copy(
                logoImagePath = validWmLogoPath,
                logoEnabled = rawSavedWatermark.logoEnabled && validWmLogoPath.isNotBlank()
            )
            val currentCfg = settingsRepo.apiSettingsFlow.first()
            val savedAudioMix = 0f
            val savedDraft = runCatching { settingsRepo.scriptDraftFlow.first() }.getOrNull()
            val savedThumbDesign = runCatching { settingsRepo.savedThumbnailDesignConfigFlow.first() }
                .getOrDefault(com.example.model.ThumbnailDesignConfig())
            val rawProStudio = runCatching { settingsRepo.savedProStudioConfigFlow.first() }
                .getOrDefault(com.example.model.ProStudioConfig())
            val validProBgm = rawProStudio.bgmCustomPath.takeIf { it.isNotBlank() && File(it).exists() }.orEmpty()
            val validIntro = rawProStudio.introClipPath.takeIf { it.isNotBlank() && File(it).exists() }.orEmpty()
            val validOutro = rawProStudio.outroClipPath.takeIf { it.isNotBlank() && File(it).exists() }.orEmpty()
            val savedProStudio = rawProStudio.copy(
                bgmCustomPath = validProBgm,
                bgmCustomName = if (validProBgm.isNotBlank()) rawProStudio.bgmCustomName else "",
                bgmMood = if (rawProStudio.bgmMood == com.example.model.BgmMood.CUSTOM_FILE && validProBgm.isBlank()) {
                    com.example.model.BgmMood.OFF
                } else rawProStudio.bgmMood,
                introClipPath = validIntro,
                introClipName = if (validIntro.isNotBlank()) rawProStudio.introClipName else "",
                introEnabled = rawProStudio.introEnabled && validIntro.isNotBlank(),
                outroClipPath = validOutro,
                outroClipName = if (validOutro.isNotBlank()) rawProStudio.outroClipName else "",
                outroEnabled = rawProStudio.outroEnabled && validOutro.isNotBlank()
            )

            _uiState.update { state ->
                val restoredPromo = (if (savedDraft != null) {
                    val validBgmPath = savedDraft.customBgmPath?.takeIf { File(it).exists() }
                    state.promoClipState.copy(
                        topicPrompt = savedDraft.topicPrompt,
                        scriptText = savedDraft.scriptText,
                        thumbnailCaption = savedDraft.thumbnailCaption,
                        postCaption = savedDraft.postCaption,
                        hashtagsText = savedDraft.hashtagsText,
                        contentTone = savedDraft.tone,
                        hookTitleEnabled = savedDraft.hookTitleEnabled,
                        hookTitleText = savedDraft.hookTitleText,
                        outroCtaEnabled = savedDraft.outroCtaEnabled,
                        outroCtaText = savedDraft.outroCtaText,
                        customBgmPath = validBgmPath,
                        customBgmName = if (validBgmPath != null) savedDraft.customBgmName else "",
                        customBgmVolume = savedDraft.customBgmVolume,
                        aspectRatioOption = savedDraft.aspectRatioOption,
                        transitionEffect = savedDraft.transitionEffect
                    )
                } else {
                    state.promoClipState.copy(contentTone = currentCfg.contentTone)
                }).copy(thumbnailDesignConfig = savedThumbDesign)
                val restoredSubtitle = savedSubtitle ?: state.overlayConfig.subtitleConfig.copy(
                    enabled = currentCfg.subtitleEnabled,
                    fontFamily = currentCfg.subtitleFont,
                    fontSizeSp = currentCfg.subtitleSizeSp,
                    verticalPosition = currentCfg.subtitleVerticalPosition
                )
                state.copy(
                    overlayConfig = state.overlayConfig.copy(
                        subtitleConfig = restoredSubtitle,
                        blurConfig = savedBlur,
                        watermarkConfig = savedWatermark,
                        copyrightSafeConfig = savedCopyrightSafe,
                        originalAudioMixLevel = savedAudioMix,
                        voiceVolumeLevel = currentCfg.voiceVolume,
                        aspectRatioOption = currentCfg.videoAspectRatio,
                        qualityOption = currentCfg.videoQuality
                    ),
                    thumbnailDesignConfig = savedThumbDesign,
                    promoClipState = restoredPromo,
                    proStudioConfig = savedProStudio
                )
            }

            runCatching { jobRepo.cleanupOldJobs(168L) }
            val latestJob = runCatching { jobRepo.getLatestJob() }.getOrNull()
            if (latestJob != null && !latestJob.jobId.startsWith("script_")) {
                lastPersistedJob = latestJob
                restoreJobIntoUi(latestJob)
            }
        }
    }

    override fun onCleared() {
        pipelineJob?.cancel()
        pipelineJob = null
        renderJob?.cancel()
        renderJob = null
        thumbnailJob?.cancel()
        thumbnailJob = null
        voiceTestJob?.cancel()
        voiceTestJob = null
        stopVoiceTestPlayback()
        super.onCleared()
    }

    private fun restoreJobIntoUi(job: RecapJobEntity) {
        val outVideoFile = job.outputVideoPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        val preparedWavFile = job.preparedAudioPath?.takeIf { it.isNotBlank() }?.let { File(it) }
        val segments = RecapJobRepository.decodeSegments(job.segmentsJson)
        val aspect = runCatching { VideoAspectRatioOption.valueOf(job.aspectRatioName) }
            .getOrDefault(VideoAspectRatioOption.ORIGINAL)
        val quality = runCatching { VideoQualityOption.valueOf(job.qualityName) }
            .getOrDefault(VideoQualityOption.FHD_1080P)

        val hasPreparedAudio = preparedWavFile != null && preparedWavFile.exists()
        val hasExportedVideo = outVideoFile != null && outVideoFile.exists() && job.isValidated
        val fontFamily = _uiState.value.overlayConfig.subtitleConfig.fontFamily
        val restoredCues = runCatching {
            SubtitleCueGenerator.generateCues(segments, fontFamily, aspect, requireVoiceAudio = false)
        }.getOrDefault(emptyList())

        val restoredExport = if (job.isCompleted && (hasExportedVideo || hasPreparedAudio)) {
            RecapExportResult(
                jobId = job.jobId,
                outputVideoPath = if (hasExportedVideo) outVideoFile.absolutePath else "",
                preparedAudioPath = if (hasPreparedAudio) preparedWavFile.absolutePath else "",
                timelineJsonPath = job.timelineJsonPath.orEmpty(),
                durationMs = job.outputDurationMs.coerceAtLeast(job.videoDurationMs),
                fileSizeBytes = job.outputFileSizeBytes.coerceAtLeast(
                    (outVideoFile?.takeIf { it.exists() } ?: preparedWavFile)?.length() ?: 0L
                ),
                videoWidth = job.outputWidth.takeIf { it > 0 } ?: job.videoWidth.coerceAtLeast(16),
                videoHeight = job.outputHeight.takeIf { it > 0 } ?: job.videoHeight.coerceAtLeast(16),
                codecSummary = if (hasExportedVideo) {
                    "H.264 / AAC MP4"
                } else {
                    "မြန်မာအသံ WAV Audio Pipeline (မူရင်းအသံ ဖယ်ရှားထားသည်)"
                },
                aspectRatioOption = aspect,
                qualityOption = quality,
                segments = segments,
                subtitleCues = restoredCues,
                subtitleFontUsed = fontFamily.label,
                timingConflictCount = job.timingConflictCount,
                isValidated = job.isValidated && hasExportedVideo,
                validationSummary = job.validationSummary,
                voiceoverProviderSummary = job.voiceoverSummary.ifBlank { "Nara Mini v1 ($NARA_MINI_MODEL_ID)" },
                savedVideoUri = job.savedVideoUri
            )
        } else null

        val recoveredError = if (job.isRunning) {
            val stepLabel = PipelineStepType.entries.getOrNull(job.currentStageOrdinal)?.label ?: "လုပ်ငန်းစဉ်"
            "$stepLabel အဆင့် မပြီးဆုံးမီ အက်ပ်ပိတ်သွားပါသည်။ ဆက်လက်လုပ်ဆောင်ရန် ထပ်မံကြိုးစားပါ။"
        } else job.errorMessage

        val prepareRenderDone = RecapJobRepository.isStageCompleted(job.completedStagesMask, PipelineStepType.PREPARE_RENDER)
        val canRender = prepareRenderDone && hasPreparedAudio && !job.isRunning

        _uiState.update { state ->
            state.copy(
                activeJobId = job.jobId,
                hasRecoverableJob = restoredExport != null || recoveredError != null,
                overallProgress = if (restoredExport != null) 1f else job.progressFraction,
                statusHeadline = job.statusHeadline,
                pipelineSteps = RecapJobRepository.buildStepUiList(
                    if (job.isRunning) job.copy(isRunning = false, errorMessage = recoveredError) else job
                ),
                pipelineError = recoveredError,
                canRenderFinalMp4 = canRender,
                isRenderingVideo = false,
                renderProgress = if (hasExportedVideo) 1f else 0f,
                renderStage = if (hasExportedVideo) RenderStage.COMPLETED else RenderStage.IDLE,
                renderHeadline = if (hasExportedVideo) job.validationSummary else "",
                renderError = null,
                exportResult = restoredExport
            )
        }
    }

    fun openProject(job: RecapJobEntity): Boolean {
        if (job.jobId.startsWith("script_")) {
            val metaJson = runCatching { org.json.JSONObject(job.validationSummary) }.getOrNull()
            val candPaths = buildList {
                val arr = metaJson?.optJSONArray("candidates")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val p = arr.optString(i, "")
                        if (p.isNotBlank() && File(p).exists()) add(p)
                    }
                }
            }
            val rawFrame = metaJson?.optString("rawFrame", "")
                ?.takeIf { it.isNotBlank() && File(it).exists() }
                ?: candPaths.firstOrNull().orEmpty()
            val aspect = runCatching { VideoAspectRatioOption.valueOf(job.aspectRatioName) }
                .getOrDefault(VideoAspectRatioOption.RATIO_9_16)
            _uiState.update { state ->
                state.copy(
                    promoClipState = state.promoClipState.copy(
                        outputClipMp4Path = job.outputVideoPath,
                        outputClipDurationMs = job.outputDurationMs,
                        thumbnailCaption = metaJson?.optString("caption", "") ?: "",
                        postCaption = metaJson?.optString("postCaption", "") ?: "",
                        hashtagsText = metaJson?.optString("hashtags", "") ?: "",
                        thumbnailCandidatePaths = candPaths,
                        thumbnailRawFramePath = rawFrame,
                        aspectRatioOption = aspect,
                        isRenderingClip = false,
                        scriptPipelineError = null,
                        clipRenderProgress = 1f,
                        clipRenderStatus = "သိမ်းဆည်းထားသော Script Video ပြန်ဖွင့်ပြီးပါပြီ"
                    )
                )
            }
            return true
        }
        lastPersistedJob = job
        val restoredMeta = runCatching {
            VideoMeta(
                uri = Uri.parse(job.videoUriString),
                displayName = job.videoDisplayName,
                durationMs = job.videoDurationMs,
                width = job.videoWidth.coerceAtLeast(16),
                height = job.videoHeight.coerceAtLeast(16),
                rotation = job.videoRotation
            )
        }.getOrNull()

        restoreJobIntoUi(job)
        if (restoredMeta != null) {
            _uiState.update { it.copy(videoMeta = restoredMeta, uploadError = null) }
        }
        if (job.isValidated && !job.outputVideoPath.isNullOrBlank() && File(job.outputVideoPath).exists()) {
            generateTikTokThumbnailAndHashtags(forceRegenerate = false)
        }
        return false
    }

    fun deleteProject(jobId: String) {
        viewModelScope.launch {
            runCatching {
                val job = jobRepo.getJobById(jobId)
                job?.outputVideoPath?.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
                job?.preparedAudioPath?.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
                job?.timelineJsonPath?.takeIf { it.isNotBlank() }?.let { runCatching { File(it).delete() } }
                jobRepo.deleteJob(jobId)
            }
            if (_uiState.value.activeJobId == jobId) {
                lastPersistedJob = null
                _uiState.update {
                    it.copy(
                        activeJobId = null,
                        hasRecoverableJob = false,
                        canRenderFinalMp4 = false,
                        isRenderingVideo = false,
                        renderProgress = 0f,
                        renderStage = RenderStage.IDLE,
                        renderHeadline = "",
                        renderError = null,
                        exportResult = null,
                        pipelineError = null,
                        overallProgress = 0f,
                        thumbnailCaption = "",
                        thumbnailHashtagsText = "",
                        thumbnailTimestampMs = 0L,
                        thumbnailRawFramePath = "",
                        thumbnailCandidatePaths = emptyList(),
                        isGeneratingThumbnail = false,
                        isSavingThumbnail = false,
                        savedThumbnailUri = null,
                        statusHeadline = "လုပ်ငန်းစဉ် စတင်ရန် အသင့်ဖြစ်နေပါပြီ",
                        pipelineSteps = PipelineStepType.entries.map { step -> PipelineStepUi(step) }
                    )
                }
            }
            _uiState.update { it.copy(userNotice = "Project ကို ဖျက်လိုက်ပါပြီ") }
        }
    }

    fun clearNotice() {
        _uiState.update { it.copy(userNotice = null) }
    }

    fun clearUploadError() {
        _uiState.update { it.copy(uploadError = null) }
    }

    /**
     * Resets the studio recap composer back to a blank state for a fresh New Recap.
     * Saved projects remain intact in the Projects database. No-op while a job is actively running.
     */
    fun startNewRecap() {
        val current = _uiState.value
        if (current.isProcessing || current.isRenderingVideo) return
        thumbnailJob?.cancel()
        thumbnailJob = null
        lastPersistedJob = null
        _uiState.update {
            it.copy(
                videoMeta = null,
                isUploadingVideo = false,
                uploadProgress = 0f,
                uploadError = null,
                activeToolTab = null,
                hasRecoverableJob = false,
                activeJobId = null,
                overallProgress = 0f,
                statusHeadline = "လုပ်ငန်းစဉ် စတင်ရန် အသင့်ဖြစ်နေပါပြီ",
                pipelineSteps = PipelineStepType.entries.map { step -> PipelineStepUi(step) },
                pipelineError = null,
                canRenderFinalMp4 = false,
                isRenderingVideo = false,
                renderProgress = 0f,
                renderStage = RenderStage.IDLE,
                renderHeadline = "",
                renderError = null,
                exportResult = null,
                isSavingVideo = false,
                thumbnailCaption = "",
                thumbnailPostCaption = "",
                thumbnailHashtagsText = "",
                thumbnailTimestampMs = 0L,
                thumbnailRawFramePath = "",
                thumbnailCandidatePaths = emptyList(),
                isGeneratingThumbnail = false,
                isSavingThumbnail = false,
                savedThumbnailUri = null
            )
        }
    }

    fun onVideoSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isUploadingVideo = true, uploadProgress = 0.25f, uploadError = null)
            }
            runCatching {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                _uiState.update { it.copy(uploadProgress = 0.65f) }
                VideoProcessor.inspectVideo(context, uri)
            }.onSuccess { meta ->
                lastPersistedJob = null
                _uiState.update {
                    it.copy(
                        videoMeta = meta,
                        isUploadingVideo = false,
                        uploadProgress = 1.0f,
                        uploadError = null,
                        activeJobId = null,
                        hasRecoverableJob = false,
                        canRenderFinalMp4 = false,
                        isRenderingVideo = false,
                        renderProgress = 0f,
                        renderStage = RenderStage.IDLE,
                        renderHeadline = "",
                        renderError = null,
                        overallProgress = 0f,
                        statusHeadline = "လုပ်ငန်းစဉ် စတင်ရန် အသင့်ဖြစ်နေပါပြီ",
                        pipelineSteps = PipelineStepType.entries.map { step -> PipelineStepUi(step) },
                        exportResult = null,
                        pipelineError = null,
                        thumbnailCaption = "",
                        thumbnailHashtagsText = "",
                        thumbnailTimestampMs = 0L,
                        thumbnailRawFramePath = "",
                        thumbnailCandidatePaths = emptyList(),
                        isGeneratingThumbnail = false,
                        isSavingThumbnail = false,
                        savedThumbnailUri = null,
                        userNotice = "ဗီဒီယို ရွေးချယ်ပြီးပါပြီ (${meta.aspectRatioLabel})"
                    )
                }
            }.onFailure { err ->
                val msg = err.message ?: "ဗီဒီယိုဖိုင် ဖတ်ရှု၍ မရပါ။"
                _uiState.update {
                    it.copy(
                        isUploadingVideo = false,
                        uploadProgress = 0f,
                        uploadError = msg,
                        userNotice = msg
                    )
                }
            }
        }
    }

    fun selectToolTab(tab: StudioToolTab) {
        _uiState.update { state ->
            val next = if (state.activeToolTab == tab) null else tab
            state.copy(activeToolTab = next)
        }
    }

    private var subtitlePersistJob: kotlinx.coroutines.Job? = null
    private var blurPersistJob: kotlinx.coroutines.Job? = null
    private var copyrightSafePersistJob: kotlinx.coroutines.Job? = null
    private var watermarkPersistJob: kotlinx.coroutines.Job? = null
    private var outputPersistJob: kotlinx.coroutines.Job? = null

    fun updateSubtitleConfig(transform: (SubtitleConfig) -> SubtitleConfig) {
        var latestSub: SubtitleConfig? = null
        _uiState.update { state ->
            val updated = transform(state.overlayConfig.subtitleConfig)
            latestSub = updated
            state.copy(
                overlayConfig = state.overlayConfig.copy(subtitleConfig = updated)
            )
        }
        val toPersist = latestSub ?: return
        _apiSettings.update {
            it.copy(
                subtitleEnabled = toPersist.enabled,
                subtitleFont = toPersist.fontFamily,
                subtitleSizeSp = toPersist.fontSizeSp,
                subtitleVerticalPosition = toPersist.verticalPosition
            )
        }
        subtitlePersistJob?.cancel()
        subtitlePersistJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(180L)
            settingsRepo.saveSubtitleConfig(toPersist)
        }
    }

    fun updateBlurConfig(transform: (BlurOverlayConfig) -> BlurOverlayConfig) {
        var latestBlur: BlurOverlayConfig? = null
        _uiState.update { state ->
            val updated = transform(state.overlayConfig.blurConfig)
            latestBlur = updated
            state.copy(
                overlayConfig = state.overlayConfig.copy(blurConfig = updated)
            )
        }
        val toPersist = latestBlur ?: return
        blurPersistJob?.cancel()
        blurPersistJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(180L)
            settingsRepo.saveBlurConfig(toPersist)
        }
    }

    fun updateProStudioConfig(transform: (com.example.model.ProStudioConfig) -> com.example.model.ProStudioConfig) {
        var latest: com.example.model.ProStudioConfig? = null
        _uiState.update { state ->
            val updated = transform(state.proStudioConfig)
            latest = updated
            state.copy(proStudioConfig = updated)
        }
        val toPersist = latest ?: return
        proStudioPersistJob?.cancel()
        proStudioPersistJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(180L)
            settingsRepo.saveProStudioConfig(toPersist)
        }
    }

    fun addPronunciationRule(match: String, replacement: String) {
        val m = match.trim()
        val r = replacement.trim()
        if (m.isEmpty() || r.isEmpty()) return
        updateProStudioConfig { cfg ->
            val filtered = cfg.pronunciationRules.filterNot { it.match.equals(m, ignoreCase = true) }
            cfg.copy(
                pronunciationEnabled = true,
                pronunciationRules = filtered + com.example.model.PronunciationRule(
                    id = "pr_${System.currentTimeMillis()}",
                    match = m,
                    replacement = r,
                    enabled = true
                )
            )
        }
    }

    fun togglePronunciationRule(id: String) {
        updateProStudioConfig { cfg ->
            cfg.copy(
                pronunciationRules = cfg.pronunciationRules.map { rule ->
                    if (rule.id == id) rule.copy(enabled = !rule.enabled) else rule
                }
            )
        }
    }

    fun removePronunciationRule(id: String) {
        updateProStudioConfig { cfg ->
            cfg.copy(pronunciationRules = cfg.pronunciationRules.filterNot { it.id == id })
        }
    }

    fun loadStarterPronunciationRules() {
        val starters = com.example.audio.PronunciationDictionaryEngine.starterRules()
        updateProStudioConfig { cfg ->
            val existingKeys = cfg.pronunciationRules.map { it.match.lowercase() }.toSet()
            val toAdd = starters.filterNot { it.match.lowercase() in existingKeys }
            cfg.copy(
                pronunciationEnabled = true,
                pronunciationRules = cfg.pronunciationRules + toAdd
            )
        }
    }

    fun setProBgmAudioUri(uri: android.net.Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val copied = copyUriToPrivateFile(uri, "pro_bgm", "custom_bgm.mp3")
            if (copied != null) {
                val displayName = resolveUriDisplayName(uri) ?: copied.name
                updateProStudioConfig {
                    it.copy(
                        bgmMood = com.example.model.BgmMood.CUSTOM_FILE,
                        bgmCustomPath = copied.absolutePath,
                        bgmCustomName = displayName
                    )
                }
                _uiState.update { it.copy(userNotice = "BGM ရွေးချယ်ပြီးပါပြီ: $displayName") }
            } else {
                _uiState.update { it.copy(userNotice = "BGM ဖိုင်ကို ဖတ်၍ မရပါ") }
            }
        }
    }

    fun clearProBgmAudio() {
        updateProStudioConfig {
            it.copy(
                bgmMood = if (it.bgmMood == com.example.model.BgmMood.CUSTOM_FILE) com.example.model.BgmMood.OFF else it.bgmMood,
                bgmCustomPath = "",
                bgmCustomName = ""
            )
        }
    }

    fun setIntroClipUri(uri: android.net.Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val copied = copyUriToPrivateFile(uri, "bumpers", "channel_intro.mp4")
            if (copied != null) {
                val displayName = resolveUriDisplayName(uri) ?: copied.name
                updateProStudioConfig {
                    it.copy(
                        introEnabled = true,
                        introClipPath = copied.absolutePath,
                        introClipName = displayName
                    )
                }
                _uiState.update { it.copy(userNotice = "Intro Clip ထည့်ပြီးပါပြီ: $displayName") }
            } else {
                _uiState.update { it.copy(userNotice = "Intro Video ကို ဖတ်၍ မရပါ") }
            }
        }
    }

    fun clearIntroClip() {
        updateProStudioConfig { it.copy(introEnabled = false, introClipPath = "", introClipName = "") }
    }

    fun setOutroClipUri(uri: android.net.Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val copied = copyUriToPrivateFile(uri, "bumpers", "channel_outro.mp4")
            if (copied != null) {
                val displayName = resolveUriDisplayName(uri) ?: copied.name
                updateProStudioConfig {
                    it.copy(
                        outroEnabled = true,
                        outroClipPath = copied.absolutePath,
                        outroClipName = displayName
                    )
                }
                _uiState.update { it.copy(userNotice = "Outro Clip ထည့်ပြီးပါပြီ: $displayName") }
            } else {
                _uiState.update { it.copy(userNotice = "Outro Video ကို ဖတ်၍ မရပါ") }
            }
        }
    }

    fun clearOutroClip() {
        updateProStudioConfig { it.copy(outroEnabled = false, outroClipPath = "", outroClipName = "") }
    }

    private fun copyUriToPrivateFile(uri: android.net.Uri, subDir: String, fileName: String): File? = runCatching {
        val dir = File(context.filesDir, subDir).apply { mkdirs() }
        val dest = File(dir, fileName)
        context.contentResolver.openInputStream(uri)?.use { input ->
            dest.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        dest.takeIf { it.exists() && it.length() > 0L }
    }.getOrNull()

    private fun resolveUriDisplayName(uri: android.net.Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull()

    private fun applyProAudioPostProcess(
        baseCompactedPcm: ShortArray,
        cues: List<com.example.model.SubtitleCue>,
        proConfig: com.example.model.ProStudioConfig
    ): ShortArray {
        var pcm = baseCompactedPcm
        if (proConfig.autoSfxEnabled && proConfig.clampedSfxVolume() > 0.005f) {
            pcm = com.example.audio.AutoSfxEngine.mixAutoSfx(
                voicePcm = pcm,
                cues = cues,
                sfxVolume = proConfig.clampedSfxVolume(),
                sampleRate = 44100
            )
        }
        if (proConfig.isBgmActive) {
            val bgmPcm = if (proConfig.bgmMood == com.example.model.BgmMood.CUSTOM_FILE) {
                com.example.media.PromoClipRenderer.decodeCustomBgmPcm(
                    context = context,
                    bgmPath = proConfig.bgmCustomPath,
                    targetSampleRate = 44100
                )
            } else {
                com.example.audio.ProceduralBgmGenerator.generateLoop(proConfig.bgmMood, sampleRate = 44100)
            }
            if (bgmPcm != null && bgmPcm.isNotEmpty()) {
                pcm = com.example.audio.AutoDuckingMixer.mixWithBgmAndDucking(
                    voicePcm = pcm,
                    rawBgmPcm = bgmPcm,
                    bgmVolume = proConfig.clampedBgmVolume(),
                    autoDuckingEnabled = proConfig.bgmAutoDucking,
                    sampleRate = 44100
                )
            }
        }
        return pcm
    }

    fun updateCopyrightSafeConfig(transform: (com.example.model.CopyrightSafeConfig) -> com.example.model.CopyrightSafeConfig) {
        var latestCs: com.example.model.CopyrightSafeConfig? = null
        _uiState.update { state ->
            val updated = transform(state.overlayConfig.copyrightSafeConfig)
            latestCs = updated
            state.copy(
                overlayConfig = state.overlayConfig.copy(copyrightSafeConfig = updated)
            )
        }
        val toPersist = latestCs ?: return
        copyrightSafePersistJob?.cancel()
        copyrightSafePersistJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(180L)
            settingsRepo.saveCopyrightSafeConfig(toPersist)
        }
    }

    private fun computeExpectedOutputDurationMs(
        contentDurationMs: Long,
        overlay: StudioOverlayConfig,
        cues: List<com.example.model.SubtitleCue> = emptyList()
    ): Long = contentDurationMs

    fun updateWatermarkConfig(transform: (WatermarkConfig) -> WatermarkConfig) {
        var latestWm: WatermarkConfig? = null
        _uiState.update { state ->
            val updatedWm = transform(state.overlayConfig.watermarkConfig)
            latestWm = updatedWm
            state.copy(overlayConfig = state.overlayConfig.copy(watermarkConfig = updatedWm))
        }
        val toPersist = latestWm ?: return
        watermarkPersistJob?.cancel()
        watermarkPersistJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(180L)
            settingsRepo.saveWatermarkConfig(toPersist)
        }
    }

    fun setWatermarkLogo(uri: Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val dest = File(context.filesDir, "watermark_logo.png")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val decoded = android.graphics.BitmapFactory.decodeStream(input)
                        ?: throw IllegalStateException("ပုံဖိုင် ဖတ်ရှု၍ မရပါ။")
                    val size = minOf(decoded.width, decoded.height)
                    val left = (decoded.width - size) / 2
                    val top = (decoded.height - size) / 2
                    val square = android.graphics.Bitmap.createBitmap(decoded, left, top, size, size)
                    val target = minOf(size, 512)
                    val scaled = if (size > target) {
                        android.graphics.Bitmap.createScaledBitmap(square, target, target, true)
                    } else square
                    dest.outputStream().use { out ->
                        scaled.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, out)
                    }
                    if (scaled !== square && scaled !== decoded) scaled.recycle()
                    if (square !== decoded) square.recycle()
                    decoded.recycle()
                } ?: throw IllegalStateException("ပုံဖိုင် ဖွင့်၍ မရပါ။")
                dest.absolutePath
            }.onSuccess { path ->
                updateWatermarkConfig { it.copy(logoImagePath = path, logoEnabled = true) }
            }.onFailure { err ->
                _uiState.update { it.copy(userNotice = "Logo ထည့်သွင်း၍ မရပါ - ${err.message}") }
            }
        }
    }

    fun clearWatermarkLogo() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { File(context.filesDir, "watermark_logo.png").delete() }
            updateWatermarkConfig { it.copy(logoImagePath = "", logoEnabled = false) }
        }
    }

    fun updateVideoOutputOptions(
        aspectRatio: VideoAspectRatioOption,
        quality: VideoQualityOption
    ) {
        _uiState.update { state ->
            state.copy(
                overlayConfig = state.overlayConfig.copy(
                    aspectRatioOption = aspectRatio,
                    qualityOption = quality
                )
            )
        }
        _apiSettings.update {
            it.copy(
                videoAspectRatio = aspectRatio,
                videoQuality = quality
            )
        }
        outputPersistJob?.cancel()
        outputPersistJob = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            settingsRepo.saveVideoOutputOptions(aspectRatio, quality)
        }
    }

    fun updateOriginalAudioMix(@Suppress("UNUSED_PARAMETER") level: Float) {
        _uiState.update { state ->
            state.copy(overlayConfig = state.overlayConfig.copy(originalAudioMixLevel = 0f))
        }
        viewModelScope.launch {
            settingsRepo.saveOriginalAudioMix(0f)
        }
    }

    fun updateAppLanguage(language: AppLanguage) {
        viewModelScope.launch {
            settingsRepo.saveAppLanguage(language)
            _apiSettings.update { it.copy(appLanguage = language) }
        }
    }

    fun saveApiSettings(
        newSettings: ApiSettings,
        message: String = "ပြင်ဆင်ချက်များကို သိမ်းဆည်းပြီးပါပြီ"
    ) {
        viewModelScope.launch {
            settingsRepo.saveApiSettings(newSettings)
            var mergedSubtitle: SubtitleConfig? = null
            _uiState.update { state ->
                val updatedSub = state.overlayConfig.subtitleConfig.copy(
                    enabled = newSettings.subtitleEnabled,
                    fontFamily = newSettings.subtitleFont,
                    fontSizeSp = newSettings.subtitleSizeSp,
                    verticalPosition = newSettings.subtitleVerticalPosition
                )
                mergedSubtitle = updatedSub
                state.copy(
                    userNotice = message,
                    overlayConfig = state.overlayConfig.copy(
                        subtitleConfig = updatedSub,
                        originalAudioMixLevel = state.overlayConfig.originalAudioMixLevel,
                        voiceVolumeLevel = newSettings.voiceVolume,
                        aspectRatioOption = newSettings.videoAspectRatio,
                        qualityOption = newSettings.videoQuality
                    )
                )
            }
            mergedSubtitle?.let { runCatching { settingsRepo.saveSubtitleConfig(it) } }
        }
    }

    fun saveSingleApiKey(field: ApiKeyField, rawKey: String) {
        val trimmed = rawKey.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(userNotice = "API Key စာသား ဗလာဖြစ်နေပါသည်။") }
            return
        }
        val wasConfigured = when (field) {
            ApiKeyField.ASSEMBLY_AI -> apiSettings.value.assemblyKey.isNotBlank()
            ApiKeyField.GROQ_PRIMARY -> apiSettings.value.groqKey1.isNotBlank()
            ApiKeyField.GROQ_BACKUP -> apiSettings.value.groqKey2.isNotBlank()
            ApiKeyField.GEMINI -> apiSettings.value.geminiKey.isNotBlank()
            ApiKeyField.HUGGING_FACE -> apiSettings.value.huggingFaceToken.isNotBlank()
        }
        viewModelScope.launch {
            runCatching {
                settingsRepo.saveSingleApiKey(field, trimmed)
            }.onSuccess {
                _diagnosticState.update { diag ->
                    when (field) {
                        ApiKeyField.ASSEMBLY_AI -> diag.copy(assemblyConnected = null, assemblyStatus = "Key သိမ်းဆည်းပြီး • စစ်ဆေးနိုင်သည်")
                        ApiKeyField.GROQ_PRIMARY, ApiKeyField.GROQ_BACKUP -> diag.copy(groqConnected = null, groqStatus = "Key သိမ်းဆည်းပြီး • စစ်ဆေးနိုင်သည်")
                        ApiKeyField.GEMINI -> diag.copy(geminiConnected = null, geminiStatus = "Key သိမ်းဆည်းပြီး • စစ်ဆေးနိုင်သည်")
                        ApiKeyField.HUGGING_FACE -> diag.copy(naraConnected = null, naraStatus = "Token သိမ်းဆည်းပြီး ($NARA_MINI_MODEL_ID)")
                    }
                }
                val actionLabel = if (wasConfigured) "ပြင်ဆင်သိမ်းဆည်းပြီးပါပြီ" else "လုံခြုံစွာ သိမ်းဆည်းပြီးပါပြီ"
                _uiState.update { it.copy(userNotice = "ကိုယ်ပိုင် API Key ကို $actionLabel") }
            }.onFailure { err ->
                val safeMsg = RecapApiClient.redactSecrets(err.message, trimmed)
                _uiState.update { it.copy(userNotice = "API Key သိမ်းဆည်း၍ မရပါ - $safeMsg") }
            }
        }
    }

    fun deleteApiKey(field: ApiKeyField) {
        viewModelScope.launch {
            settingsRepo.deleteApiKey(field)
            val current = settingsRepo.apiSettingsFlow.first()
            _diagnosticState.update { diag ->
                when (field) {
                    ApiKeyField.ASSEMBLY_AI -> diag.copy(
                        assemblyConnected = null,
                        assemblyStatus = "Key မထည့်ရသေးပါ"
                    )
                    ApiKeyField.GROQ_PRIMARY, ApiKeyField.GROQ_BACKUP -> {
                        if (current.activeGroqKey().isBlank()) {
                            diag.copy(groqConnected = null, groqStatus = "Key မထည့်ရသေးပါ")
                        } else {
                            diag.copy(groqConnected = null, groqStatus = "Key ပြောင်းလဲပြီး • ပြန်စစ်ဆေးပါ")
                        }
                    }
                    ApiKeyField.GEMINI -> diag.copy(
                        geminiConnected = null,
                        geminiStatus = "Key မထည့်ရသေးပါ"
                    )
                    ApiKeyField.HUGGING_FACE -> diag.copy(
                        naraConnected = null,
                        naraStatus = "API Key မလိုအပ်ပါ ($NARA_MINI_MODEL_ID)"
                    )
                }
            }
            _uiState.update { it.copy(userNotice = "API Key ကို ဖုန်းထဲမှ အပြီးဖျက်လိုက်ပါပြီ") }
        }
    }

    fun testSingleProviderConnection(field: ApiKeyField, rawKey: String) {
        val trimmed = rawKey.trim()
        viewModelScope.launch {
            when (field) {
                ApiKeyField.ASSEMBLY_AI -> {
                    if (trimmed.isEmpty()) {
                        _diagnosticState.update { it.copy(assemblyConnected = false, assemblyStatus = "AssemblyAI Key ထည့်သွင်းပါ") }
                        return@launch
                    }
                    _diagnosticState.update { it.copy(isTesting = true, assemblyStatus = "စစ်ဆေးနေသည်...") }
                    val res = runCatching { apiClient.testAssemblyAiConnection(trimmed) }
                    _diagnosticState.update {
                        it.copy(
                            isTesting = false,
                            assemblyConnected = res.isSuccess,
                            assemblyStatus = res.fold(
                                onSuccess = { s -> s },
                                onFailure = { e -> RecapApiClient.redactSecrets(e.message, trimmed).ifBlank { "မအောင်မြင်ပါ" } }
                            )
                        )
                    }
                }
                ApiKeyField.GROQ_PRIMARY, ApiKeyField.GROQ_BACKUP -> {
                    if (trimmed.isEmpty()) {
                        _diagnosticState.update { it.copy(groqConnected = false, groqStatus = "Groq Key ထည့်သွင်းပါ") }
                        return@launch
                    }
                    _diagnosticState.update { it.copy(isTesting = true, groqStatus = "စစ်ဆေးနေသည်...") }
                    val res = runCatching { apiClient.testGroqConnection(trimmed) }
                    _diagnosticState.update {
                        it.copy(
                            isTesting = false,
                            groqConnected = res.isSuccess,
                            groqStatus = res.fold(
                                onSuccess = { s -> s },
                                onFailure = { e -> RecapApiClient.redactSecrets(e.message, trimmed).ifBlank { "မအောင်မြင်ပါ" } }
                            )
                        )
                    }
                }
                ApiKeyField.GEMINI -> {
                    if (trimmed.isEmpty()) {
                        _diagnosticState.update { it.copy(geminiConnected = false, geminiStatus = "Gemini Key ထည့်သွင်းပါ") }
                        return@launch
                    }
                    _diagnosticState.update { it.copy(isTesting = true, geminiStatus = "စစ်ဆေးနေသည်...") }
                    val res = runCatching { apiClient.testGeminiConnection(trimmed) }
                    _diagnosticState.update {
                        it.copy(
                            isTesting = false,
                            geminiConnected = res.isSuccess,
                            geminiStatus = res.fold(
                                onSuccess = { s -> s },
                                onFailure = { e -> RecapApiClient.redactSecrets(e.message, trimmed).ifBlank { "မအောင်မြင်ပါ" } }
                            )
                        )
                    }
                }
                ApiKeyField.HUGGING_FACE -> {
                    _diagnosticState.update { it.copy(isTesting = true, naraStatus = "မြန်မာအသံ စနစ် စစ်ဆေးနေသည်...") }
                    val res = runCatching {
                        apiClient.testNaraMiniConnection(
                            huggingFaceToken = trimmed,
                            baseUrlOverride = RecapApiClient.NARA_PRIMARY_SPACE_URL
                        )
                    }
                    _diagnosticState.update {
                        it.copy(
                            isTesting = false,
                            naraConnected = res.isSuccess,
                            naraStatus = res.fold(
                                onSuccess = { s -> s },
                                onFailure = { e -> RecapApiClient.redactSecrets(e.message, trimmed).ifBlank { "မြန်မာအသံ စနစ် မရနိုင်ပါ" } }
                            )
                        )
                    }
                }
            }
        }
    }

    fun testProviderConnections(draftSettings: ApiSettings) {
        viewModelScope.launch {
            val savedProxy = _apiSettings.value.cloudflareWorkerUrl
                .ifBlank { com.example.model.DEFAULT_CLOUDFLARE_WORKER_URL }
            val activeProxy = draftSettings.cloudflareWorkerUrl
                .trim()
                .ifBlank { com.example.model.DEFAULT_CLOUDFLARE_WORKER_URL }
            try {
                apiClient.setProxyBaseUrl(activeProxy)
                val creds = settingsRepo.resolveBackendCredentials(draftSettings)
                _diagnosticState.update {
                    it.copy(
                        isTesting = true,
                        groqStatus = if (creds.groqPrimaryKey.isNotBlank()) "စစ်ဆေးနေသည်..." else "Key မထည့်ရသေးပါ",
                        geminiStatus = if (creds.geminiKey.isNotBlank()) "စစ်ဆေးနေသည်..." else "Key မထည့်ရသေးပါ",
                        assemblyStatus = if (creds.assemblyAiKey.isNotBlank()) "စစ်ဆေးနေသည်..." else "Key မထည့်ရသေးပါ",
                        naraStatus = "မြန်မာအသံ စနစ် စစ်ဆေးနေသည်..."
                    )
                }

                val groqRes = if (creds.groqPrimaryKey.isNotBlank()) {
                    runCatching { apiClient.testGroqConnection(creds.groqPrimaryKey) }
                } else null

                val geminiRes = if (creds.geminiKey.isNotBlank()) {
                    runCatching { apiClient.testGeminiConnection(creds.geminiKey) }
                } else null

                val asmRes = if (creds.assemblyAiKey.isNotBlank()) {
                    runCatching { apiClient.testAssemblyAiConnection(creds.assemblyAiKey) }
                } else null

                val naraRes = runCatching {
                    apiClient.testNaraMiniConnection(
                        huggingFaceToken = creds.huggingFaceToken,
                        baseUrlOverride = creds.naraBaseUrlOverride
                    )
                }

                _diagnosticState.update {
                    it.copy(
                        isTesting = false,
                        groqConnected = groqRes?.isSuccess,
                        groqStatus = groqRes?.fold(
                            onSuccess = { s -> s },
                            onFailure = { e -> RecapApiClient.redactSecrets(e.message, creds.groqPrimaryKey).ifBlank { "မအောင်မြင်ပါ" } }
                        ) ?: "Key မထည့်ရသေးပါ — Settings တွင် ထည့်သွင်းပါ",
                        geminiConnected = geminiRes?.isSuccess,
                        geminiStatus = geminiRes?.fold(
                            onSuccess = { s -> s },
                            onFailure = { e -> RecapApiClient.redactSecrets(e.message, creds.geminiKey).ifBlank { "မအောင်မြင်ပါ" } }
                        ) ?: "Key မထည့်ရသေးပါ",
                        assemblyConnected = asmRes?.isSuccess,
                        assemblyStatus = asmRes?.fold(
                            onSuccess = { s -> s },
                            onFailure = { e -> RecapApiClient.redactSecrets(e.message, creds.assemblyAiKey).ifBlank { "မအောင်မြင်ပါ" } }
                        ) ?: if (creds.groqPrimaryKey.isNotBlank() || creds.geminiKey.isNotBlank()) {
                            "Optional (Backup အဆင်သင့်)"
                        } else {
                            "Key မထည့်ရသေးပါ — Settings တွင် ထည့်သွင်းပါ"
                        },
                        naraConnected = naraRes.isSuccess,
                        naraStatus = naraRes.fold(
                            onSuccess = { s -> s },
                            onFailure = { e -> RecapApiClient.redactSecrets(e.message, creds.huggingFaceToken).ifBlank { "မြန်မာအသံ စနစ် မရနိုင်ပါ" } }
                        )
                    )
                }
            } finally {
                apiClient.setProxyBaseUrl(savedProxy)
            }
        }
    }

    fun validateBeforeStart(): String? {
        val creds = settingsRepo.resolveBackendCredentials(apiSettings.value)
        if (_uiState.value.videoMeta == null) {
            return "ကျေးဇူးပြု၍ ဦးစွာ ဗီဒီယိုဖိုင် တစ်ခု ရွေးချယ်ပါ။"
        }
        val missing = buildList {
            if (creds.groqPrimaryKey.isBlank() && creds.geminiKey.isBlank()) {
                add("Gemini သို့မဟုတ် Groq")
            }
        }
        if (missing.isNotEmpty()) {
            return "${missing.joinToString(" နှင့် ")} ကိုယ်ပိုင် API Key မထည့်ရသေးပါ — Settings တွင် ထည့်သွင်းပါ။"
        }
        return null
    }

    fun cancelPipeline() {
        pipelineJob?.cancel()
        pipelineJob = null
        _uiState.update {
            it.copy(
                isProcessing = false,
                statusHeadline = "လုပ်ငန်းစဉ်ကို ရပ်တန့်လိုက်ပါပြီ"
            )
        }
    }

    fun startRecapPipeline() {
        val meta = _uiState.value.videoMeta ?: return
        runRecapPipelineInternal(meta = meta, resumeEntity = null)
    }

    fun retryFailedPipeline() {
        val existing = lastPersistedJob
        val meta = _uiState.value.videoMeta ?: existing?.let {
            VideoMeta(
                uri = Uri.parse(it.videoUriString),
                displayName = it.videoDisplayName,
                durationMs = it.videoDurationMs,
                width = it.videoWidth,
                height = it.videoHeight,
                rotation = it.videoRotation
            )
        } ?: return

        val switchEngine = _uiState.value.nextRetryVoiceEngine
        if (switchEngine != null) {
            _apiSettings.update { it.copy(voiceEngine = switchEngine) }
            viewModelScope.launch {
                runCatching { settingsRepo.saveVoiceEngine(switchEngine) }
            }
        }

        val shouldResume = existing != null &&
            existing.videoUriString == meta.uri.toString() &&
            !existing.isCompleted
        runRecapPipelineInternal(
            meta = meta,
            resumeEntity = if (shouldResume) existing else null,
            overrideVoiceEngine = switchEngine
        )
    }

    private fun runRecapPipelineInternal(
        meta: VideoMeta,
        resumeEntity: RecapJobEntity?,
        overrideVoiceEngine: com.example.model.VoiceEngine? = null
    ) {
        val baseSettings = apiSettings.value
        val settings = if (overrideVoiceEngine != null) {
            baseSettings.copy(voiceEngine = overrideVoiceEngine)
        } else {
            baseSettings
        }
        val creds = settingsRepo.resolveBackendCredentials(settings)
        val overlaySnap = _uiState.value.overlayConfig

        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            val jobId = resumeEntity?.jobId ?: "job_${UUID.randomUUID().toString().take(8)}_${System.currentTimeMillis()}"
            var jobEntity = resumeEntity?.copy(userId = currentUserId, isRunning = true, errorMessage = null) ?: RecapJobEntity(
                jobId = jobId,
                userId = currentUserId,
                projectTitle = meta.displayName.substringBeforeLast('.'),
                videoUriString = meta.uri.toString(),
                videoDisplayName = meta.displayName,
                videoDurationMs = meta.durationMs,
                videoWidth = meta.width,
                videoHeight = meta.height,
                videoRotation = meta.rotation,
                aspectRatioName = overlaySnap.aspectRatioOption.name,
                qualityName = overlaySnap.qualityOption.name,
                isRunning = true
            )
            lastPersistedJob = jobEntity
            jobRepo.saveJob(jobEntity)

            _uiState.update {
                it.copy(
                    videoMeta = meta,
                    isProcessing = true,
                    hasRecoverableJob = true,
                    activeJobId = jobId,
                    overallProgress = jobEntity.progressFraction.coerceAtLeast(0.02f),
                    statusHeadline = if (overrideVoiceEngine != null) {
                        "${overrideVoiceEngine.label} သို့ပြောင်းပြီး ပြန်လည်စတင်နေသည်..."
                    } else {
                        "NT Recap Part 2 AI Pipeline စတင်နေသည်..."
                    },
                    pipelineError = null,
                    failedVoiceEngine = null,
                    nextRetryVoiceEngine = null,
                    exportResult = null,
                    pipelineSteps = RecapJobRepository.buildStepUiList(jobEntity)
                )
            }

            val workDir = File(context.filesDir, "job_work_$jobId").apply { mkdirs() }
            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            var currentStep = PipelineStepType.UPLOAD

            suspend fun persistProgress(
                step: PipelineStepType,
                progress: Float,
                headline: String,
                completed: Boolean = false
            ) {
                val updatedMask = if (completed) {
                    RecapJobRepository.markStageCompleted(jobEntity.completedStagesMask, step)
                } else {
                    jobEntity.completedStagesMask
                }
                jobEntity = jobEntity.copy(
                    currentStageOrdinal = step.ordinal,
                    completedStagesMask = updatedMask,
                    progressFraction = progress.coerceIn(0f, 1f),
                    statusHeadline = headline,
                    isRunning = true,
                    errorMessage = null
                )
                lastPersistedJob = jobEntity
                jobRepo.saveJob(jobEntity)
            }

            var warmUpJob: Job? = null
            try {
                // Pre-warm Nara Mini v1 Space in background only when selected.
                val usesNara = settings.voiceEngine == com.example.model.VoiceEngine.NARA_MINI_V1
                if (usesNara) {
                    warmUpJob = launch {
                        apiClient.warmUpNaraSpace(
                            huggingFaceToken = creds.huggingFaceToken,
                            baseUrlOverride = creds.naraBaseUrlOverride
                        )
                    }
                }

                // 1. ဗီဒီယို Upload (Source video verification)
                currentStep = PipelineStepType.UPLOAD
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep)) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "ဗီဒီယိုဖိုင် စစ်ဆေးနေသည် (${meta.displayName})")
                    updateProgress(0.07f, "မူရင်း ${meta.aspectRatioLabel} ဗီဒီယိုကို ပြင်ဆင်နေသည်...")
                    persistProgress(currentStep, 0.08f, "ဗီဒီယို Upload စစ်ဆေးပြီးပါပြီ", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "${meta.effectiveWidth}×${meta.effectiveHeight} • ${formatMs(meta.durationMs)}")
                }

                // 2. အသံမှ စာသားပြောင်းခြင်း (Audio Extraction -> AssemblyAI STT + Speaker ID + Timestamps)
                currentStep = PipelineStepType.TRANSCRIBE
                val wavFile = jobEntity.extractedWavPath?.let { File(it) } ?: File(workDir, "extracted_audio.wav")
                var rawSegments = RecapJobRepository.decodeSegments(jobEntity.segmentsJson)
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) || rawSegments.isEmpty()) {
                    if (!wavFile.exists() || wavFile.length() <= 44L) {
                        markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "ဗီဒီယိုမှ 16kHz WAV အသံဖိုင် ထုတ်ယူနေသည်...")
                        updateProgress(0.14f, "မူရင်းဗီဒီယိုမှ အသံဖိုင် ထုတ်ယူနေသည်...")
                        val hasAudio = VideoProcessor.extractAudioToWav(context, meta.uri, wavFile)
                        if (!hasAudio) {
                            throw IllegalStateException("ဤဗီဒီယိုတွင် စကားပြောအသံ Track မပါဝင်ပါ။")
                        }
                        jobEntity = jobEntity.copy(extractedWavPath = wavFile.absolutePath)
                    }

                    val sttProviders = buildList<Pair<String, suspend () -> List<TranscriptSegment>>> {
                        if (creds.assemblyAiKey.isNotBlank()) {
                            add("AssemblyAI" to {
                                apiClient.transcribeWithAssemblyAi(wavFile, creds.assemblyAiKey) { msg ->
                                    markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, msg)
                                    updateProgress(0.24f, msg)
                                }
                            })
                        }
                        if (creds.groqPrimaryKey.isNotBlank()) {
                            add("Groq Whisper" to {
                                apiClient.transcribeWithGroqWhisper(wavFile, creds.groqPrimaryKey) { msg ->
                                    markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, msg)
                                    updateProgress(0.25f, msg)
                                }
                            })
                        }
                        if (!creds.groqBackupKey.isNullOrBlank()) {
                            add("Groq Whisper #2" to {
                                apiClient.transcribeWithGroqWhisper(wavFile, creds.groqBackupKey) { msg ->
                                    markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, msg)
                                    updateProgress(0.26f, msg)
                                }
                            })
                        }
                        if (creds.geminiKey.isNotBlank()) {
                            add("Gemini Audio" to {
                                apiClient.transcribeWithGeminiAudio(wavFile, creds.geminiKey) { msg ->
                                    markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, msg)
                                    updateProgress(0.27f, msg)
                                }
                            })
                        }
                    }
                    if (sttProviders.isEmpty()) {
                        throw IllegalStateException("အသံမှ စာသားပြောင်းရန် AssemblyAI, Groq သို့မဟုတ် Gemini ကိုယ်ပိုင် Key ထည့်သွင်းပါ။")
                    }
                    var sttUsedLabel = sttProviders.first().first
                    var lastSttErr: Exception? = null
                    for ((label, call) in sttProviders) {
                        markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, "$label ဖြင့် စကားပြောဖတ်ရှုနေသည်...")
                        updateProgress(0.22f, "$label သို့ အသံဖိုင် ပေးပို့စစ်ဆေးနေသည်...")
                        try {
                            val res = call()
                            if (res.isNotEmpty()) {
                                rawSegments = res
                                sttUsedLabel = label
                                break
                            }
                            lastSttErr = IllegalStateException("$label မှ စကားပြော Dialogue များ မတွေ့ရှိပါ။")
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (e: Exception) {
                            lastSttErr = e
                        }
                    }
                    if (rawSegments.isEmpty()) {
                        throw lastSttErr ?: IllegalStateException("စကားပြော Dialogue များ မတွေ့ရှိပါ။")
                    }
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(rawSegments))
                    persistProgress(currentStep, 0.30f, "စာကြောင်း ${rawSegments.size} ခု ဖမ်းယူပြီးပါပြီ", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "စကားပြော ${rawSegments.size} ခု ရရှိပါပြီ")
                }

                // 3. Dialogue ရွေးချယ်ခြင်း (Character spoken dialogue only, filter music/SFX/silence)
                currentStep = PipelineStepType.SELECT_DIALOGUE
                var selectedDialogue = RecapJobRepository.decodeSegments(jobEntity.segmentsJson)
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep)) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "ဇာတ်ကောင် စကားပြော Dialogue များကို စစ်ထုတ်ရွေးချယ်နေသည်...")
                    updateProgress(0.36f, "Background Music နှင့် Noise များကို ဖယ်ရှားနေသည်...")
                    selectedDialogue = DialogueSelector.selectSpokenDialogue(rawSegments)
                    if (selectedDialogue.isEmpty()) {
                        throw IllegalStateException("ဗီဒီယိုထဲတွင် ဇာတ်ကောင်စကားပြော Dialogue အစစ်အမှန် မတွေ့ရှိပါ။")
                    }
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(selectedDialogue))
                    persistProgress(currentStep, 0.42f, "Dialogue ${selectedDialogue.size} ခု ရွေးချယ်ပြီး", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "စကားပြော Dialogue ${selectedDialogue.size} ခု ရွေးချယ်ပြီးပါပြီ")
                }

                // 4. မြန်မာဘာသာ ပြောင်းလဲခြင်း (Gemini / Groq Everyday Spoken Burmese Unicode)
                currentStep = PipelineStepType.TRANSLATE
                var translatedSegments = selectedDialogue
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) ||
                    translatedSegments.none { it.burmeseText.isNotBlank() }
                ) {
                    val usingGemini = (settings.llmEngine == com.example.model.LlmEngine.GEMINI_FREE && creds.geminiKey.isNotBlank()) ||
                        (creds.groqPrimaryKey.isBlank() && creds.geminiKey.isNotBlank())
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "သဘာဝကျသော မြန်မာစကားပြောသို့ ဘာသာပြန်နေသည်...")
                    updateProgress(0.50f, "နေ့စဉ်သုံး မြန်မာစကားပြောသို့ ပြောင်းလဲနေသည်...")
                    translatedSegments = runTranslationWithFallback(creds, settings.llmEngine) { isGemini, key ->
                        if (isGemini) {
                            apiClient.translateDialogueWithGemini(selectedDialogue, meta.durationMs, key, settings.contentTone)
                        } else {
                            apiClient.translateDialogueWithGroq(selectedDialogue, meta.durationMs, key, settings.contentTone)
                        }
                    }
                    val normalized = LanguageAndVoiceRouter.normalizeSegments(
                        translatedSegments.mapIndexed { idx, seg ->
                            val start = seg.startMs.coerceIn(0L, maxOf(0L, meta.durationMs - 500L))
                            val end = seg.endMs.coerceIn(start + 400L, meta.durationMs)
                            seg.copy(index = idx, startMs = start, endMs = end)
                        }
                    )
                    if (normalized.isEmpty()) {
                        throw IllegalStateException("မြန်မာဘာသာပြန် စာသား ရရှိခြင်း မရှိပါ။ ထပ်မံကြိုးစားပါ။")
                    }
                    translatedSegments = normalized
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(normalized))
                    persistProgress(currentStep, 0.58f, "မြန်မာဘာသာပြန်ပြီးပါပြီ", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "မြန်မာစကားပြော ${normalized.size} ခု အသင့်ဖြစ်ပါပြီ")
                }

                // 5. မြန်မာအသံ ထုတ်လုပ်ခြင်း (Nara Mini v1 ONLY — Bounded Parallel Synthesis for maximum speed)
                currentStep = PipelineStepType.VOICEOVER
                val voicedSegments = mutableListOf<TranscriptSegment>()
                if (RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) &&
                    translatedSegments.isNotEmpty() &&
                    translatedSegments.all { path -> !path.voiceAudioPath.isNullOrBlank() && File(path.voiceAudioPath).exists() }
                ) {
                    voicedSegments.addAll(translatedSegments)
                } else {
                    val activeVoiceLabel = settings.activeVoiceLabel()
                    val ttsConcurrency = when (settings.voiceEngine) {
                        com.example.model.VoiceEngine.EDGE_TTS -> 8
                        com.example.model.VoiceEngine.NARA_MINI_V1 -> 5
                    }
                    markStep(
                        currentStep,
                        PipelineStepStatus.IN_PROGRESS,
                        "မြန်မာအသံ ($activeVoiceLabel) အမြန်ထုတ်လုပ်နေသည်..."
                    )
                    // Wait only briefly for warm-up if still running, otherwise start synthesizing immediately
                    if (warmUpJob != null && warmUpJob.isActive) {
                        runCatching { withTimeout(800L) { warmUpJob.join() } }
                    }
                    val synthesized = synthesizeSegmentsConcurrently(
                        segments = translatedSegments,
                        totalDurationMs = meta.durationMs,
                        workDir = workDir,
                        voiceoverRouter = voiceoverRouter,
                        settings = settings,
                        huggingFaceToken = creds.huggingFaceToken,
                        baseUrlOverride = creds.naraBaseUrlOverride,
                        maxConcurrency = ttsConcurrency,
                        measureDurationMs = { path -> VideoProcessor.measureSpeechDurationMs(path) },
                        condenseSegment = { seg, targetWindowSec ->
                            try {
                                runTranslationWithFallback(creds, settings.llmEngine) { isGemini, key ->
                                    if (isGemini) {
                                        apiClient.condenseBurmeseSegmentForWindowWithGemini(seg, targetWindowSec, key)
                                    } else {
                                        apiClient.condenseBurmeseSegmentForWindow(seg, targetWindowSec, key)
                                    }
                                }
                            } catch (ce: CancellationException) {
                                throw ce
                            } catch (_: Exception) {
                                null
                            }
                        },
                        onSegmentDone = { completedCount, totalCount, measuredMs ->
                            val stepFrac = completedCount.toFloat() / totalCount.toFloat()
                            val msg = "မြန်မာအသံ ထုတ်လုပ်နေသည် $completedCount/$totalCount (${measuredMs}ms)"
                            markStep(currentStep, PipelineStepStatus.IN_PROGRESS, msg)
                            updateProgress(0.58f + stepFrac * 0.22f, "$msg...")
                        },
                        pronunciationRules = _uiState.value.proStudioConfig.pronunciationRules,
                        pronunciationEnabled = _uiState.value.proStudioConfig.pronunciationEnabled
                    )
                    voicedSegments.addAll(synthesized)
                    jobEntity = jobEntity.copy(
                        segmentsJson = RecapJobRepository.encodeSegments(voicedSegments),
                        voiceoverSummary = "မြန်မာအသံ ($activeVoiceLabel)"
                    )
                    persistProgress(currentStep, 0.80f, "မြန်မာအသံဖိုင်များ ပြီးစီးပါပြီ", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "မြန်မာအသံ ${voicedSegments.size} ခု ထုတ်လုပ်ပြီးပါပြီ")
                }

                // 6. စာတန်းထိုး ပြင်ဆင်ခြင်း (Subtitle & Dialogue Timeline Sync Validation)
                currentStep = PipelineStepType.SYNC_TIMELINE
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "တကယ့် Audio Duration ဖြင့် Timeline နှင့် စာတန်း ချိန်ညှိနေသည်...")
                updateProgress(0.86f, "Subtitle နှင့် Voiceover Timeline တိုက်စစ်နေသည်...")
                val timelineResult = VideoProcessor.buildSyncedTimelineAudio(
                    context = context,
                    sourceVideoUri = meta.uri,
                    durationMs = meta.durationMs,
                    segments = voicedSegments,
                    voiceVolumeLevel = settings.voiceVolume,
                    originalBgMixLevel = 0f
                )
                val conflictCount = timelineResult.syncedSegments.count { it.hasTimingConflict }
                val encodedTimelineJson = RecapJobRepository.encodeSegments(timelineResult.syncedSegments)
                jobEntity = jobEntity.copy(
                    segmentsJson = encodedTimelineJson,
                    timingConflictCount = conflictCount
                )
                persistProgress(currentStep, 0.90f, "စာတန်းနှင့် Timeline ချိန်ညှိပြီးပါပြီ", completed = true)
                val syncDetail = if (conflictCount > 0) {
                    "Timeline ${timelineResult.syncedSegments.size} ခု ချိန်ညှိပြီး (Timing Conflict: $conflictCount ခု)"
                } else {
                    "Timeline ${timelineResult.syncedSegments.size} ခု အချိန်ကိုက် ချိန်ညှိပြီးပါပြီ"
                }
                markStep(currentStep, PipelineStepStatus.COMPLETED, syncDetail)

                // 7. ဗီဒီယို Render နှင့် TikTok Thumbnail / AI Caption / Hashtags အပြီးသတ် ထုတ်လုပ်ခြင်း
                currentStep = PipelineStepType.PREPARE_RENDER
                val step7Msg = "Audio Track ပြင်ဆင်ပြီး MP4 ဗီဒီယို စတင်ပေါင်းစည်းနေသည်..."
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, step7Msg)
                updateProgress(0.86f, step7Msg)

                val masterVoiceoverWav = File(outDir, "NT_Recap_Voiceover_${jobId}.wav")
                VideoProcessor.writeMonoPcmToWav(file = masterVoiceoverWav, samples = timelineResult.pcm, sampleRate = 44100)
                val measuredMasterMs = VideoProcessor.measureAudioDurationMs(masterVoiceoverWav.absolutePath)

                val generatedCues = SubtitleCueGenerator.generateCues(
                    segments = timelineResult.syncedSegments,
                    fontFamily = overlaySnap.subtitleConfig.fontFamily,
                    aspectRatioOption = overlaySnap.aspectRatioOption,
                    requireVoiceAudio = true
                )
                val srtFile = File(outDir, "NT_Recap_Subtitles_${jobId}.srt")
                srtFile.writeText(SubtitleCueGenerator.toSrtContent(generatedCues), Charsets.UTF_8)

                val timelineJsonFile = File(outDir, "NT_Recap_Timeline_${jobId}.json")
                timelineJsonFile.writeText(encodedTimelineJson, Charsets.UTF_8)

                // Verify storage & font and render FINAL MP4 inside Step 7 (ZERO wait after 7 steps finish!)
                val safeSlug = meta.displayName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(28).ifBlank { "Video" }
                val outMp4File = File(outDir, "NT_Recap_${safeSlug}_${System.currentTimeMillis()}.mp4")
                val minRequiredBytes = maxOf(24L * 1024L * 1024L, meta.fileSizeBytes * 2L)
                val availableBytes = VideoProcessor.checkAvailableStorageBytes(outDir)
                if (availableBytes < minRequiredBytes) {
                    val freeMb = availableBytes / (1024L * 1024L)
                    throw IllegalStateException("Storage နေရာ မလုံလောက်ပါ (${freeMb} MB သာ ကျန်ရှိပါသည်)။")
                }
                val fontRes = when (overlaySnap.subtitleConfig.fontFamily) {
                    SubtitleFontFamily.ZAWGYI_ONE -> R.font.zawgyi_one
                    SubtitleFontFamily.NOTO_SANS_MYANMAR -> R.font.noto_sans_myanmar
                    SubtitleFontFamily.PADAUK -> R.font.padauk
                }
                ResourcesCompat.getFont(context, fontRes)
                    ?: throw IllegalStateException("${overlaySnap.subtitleConfig.fontFamily.label} Font ဖိုင် မတွေ့ရှိပါ။")

                val voicePcm = timelineResult.pcm
                if (!VideoProcessor.hasVoiceoverEnergy(voicePcm)) {
                    throw IllegalStateException("AI Voiceover Audio ထဲတွင် အသံဒေတာ မပါဝင်ပါ (Silent Audio)။")
                }
                val (expectedW, expectedH) = GlVideoRenderer.resolveOutputDimensions(
                    meta,
                    overlaySnap.aspectRatioOption,
                    overlaySnap.qualityOption
                )
                val proSnap = _uiState.value.proStudioConfig
                val timelinePlan = DialogueTimelineCompactor.buildPlanForMode(
                    meta.durationMs,
                    generatedCues,
                    proSnap.silenceTrimMode
                )
                val renderCues = if (timelinePlan.isCompacted) timelinePlan.remappedCues else generatedCues
                val compactedBasePcm = DialogueTimelineCompactor.compactPcm(voicePcm, 44100, timelinePlan)
                val processedAudioPcm = applyProAudioPostProcess(compactedBasePcm, renderCues, proSnap)

                com.example.service.RenderForegroundService.startOrUpdate(
                    context = context,
                    title = "NT Recap Render",
                    detail = "ဗီဒီယို MP4 ပေါင်းစည်းနေသည်...",
                    progressFraction = 0.87f,
                    force = true
                )
                withTimeout(15 * 60 * 1000L) {
                    GlVideoRenderer.renderFullLengthRecapMp4(
                        context = context,
                        videoMeta = meta,
                        subtitleCues = generatedCues,
                        timelinePcm = processedAudioPcm,
                        subtitleConfig = overlaySnap.subtitleConfig,
                        blurConfig = overlaySnap.blurConfig,
                        watermarkConfig = overlaySnap.watermarkConfig,
                        aspectRatioOption = overlaySnap.aspectRatioOption,
                        qualityOption = overlaySnap.qualityOption,
                        outMp4File = outMp4File,
                        compactedPlan = timelinePlan,
                        preCompactedAudio = true,
                        copyrightSafeConfig = overlaySnap.copyrightSafeConfig
                    ) { stage, prog, msg ->
                        val mappedProg = (0.87f + prog.coerceIn(0f, 1f) * 0.08f).coerceIn(0.87f, 0.95f)
                        com.example.service.RenderForegroundService.startOrUpdate(
                            context = context,
                            title = "NT Recap",
                            detail = msg,
                            progressFraction = mappedProg
                        )
                        markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "${stage.label}: $msg")
                        updateProgress(mappedProg, "${stage.label} (${(prog * 100).toInt()}%)")
                    }
                    if (proSnap.activeIntroPath != null || proSnap.activeOutroPath != null) {
                        com.example.media.VideoConcatenator.applyIntroAndOutroIfConfigured(
                            context = context,
                            introPath = proSnap.activeIntroPath,
                            outroPath = proSnap.activeOutroPath,
                            mainMp4File = outMp4File,
                            aspectRatioOption = overlaySnap.aspectRatioOption,
                            qualityOption = overlaySnap.qualityOption
                        ) { status ->
                            markStep(currentStep, PipelineStepStatus.IN_PROGRESS, status)
                            updateProgress(0.955f, status)
                        }
                    }
                }

                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "ဗီဒီယို အရည်အသွေး စစ်ဆေးနေသည်...")
                updateProgress(0.96f, "ဗီဒီယို စစ်ဆေးနေသည်...")
                val rawExpectedDurationMs = if (timelinePlan.isCompacted) {
                    maxOf(800L, timelinePlan.totalOutputDurationMs)
                } else {
                    maxOf(800L, meta.durationMs)
                }
                val contentExpectedMs = GlVideoRenderer.computeAdjustedDurationMs(
                    rawExpectedDurationMs,
                    overlaySnap.copyrightSafeConfig
                )
                val expectedDurationMs = computeExpectedOutputDurationMs(
                    contentDurationMs = contentExpectedMs,
                    overlay = overlaySnap,
                    cues = if (timelinePlan.isCompacted) timelinePlan.remappedCues else generatedCues
                )
                val verified = VideoProcessor.verifyExportedMp4(
                    file = outMp4File,
                    expectedWidth = expectedW,
                    expectedHeight = expectedH,
                    expectedMinDurationMs = expectedDurationMs,
                    expectNonSilentAudio = true
                )

                val skipNote = if (timelinePlan.isCompacted) {
                    val skippedPart = if (timelinePlan.skippedDurationMs > 0L) {
                        "အသံမပါသည့် ${String.format(Locale.US, "%.1f", timelinePlan.skippedDurationMs / 1000.0)}s ကျော်ချ"
                    } else ""
                    val speedPart = if (timelinePlan.playbackSpeedFactor > 1.01f) {
                        "${String.format(Locale.US, "%.2fx", timelinePlan.playbackSpeedFactor)} အမြန်"
                    } else ""
                    val joined = listOf(skippedPart, speedPart).filter { it.isNotBlank() }.joinToString(" • ")
                    if (joined.isNotBlank()) " • $joined" else ""
                } else ""
                val validationMsg = "${verified.width}×${verified.height} MP4 • ${overlaySnap.subtitleConfig.fontFamily.label} Subtitle$skipNote"

                // Generate 9:16 TikTok Thumbnail candidates + Story-Aware AI TikTok Caption + Hashtags inside Step 7!
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Thumbnail၊ TikTok Caption နှင့် Hashtags ပြင်ဆင်နေသည်...")
                updateProgress(0.97f, "Thumbnail၊ Caption နှင့် Hashtags ထုတ်ယူနေသည်...")

                val targetThumbDurMs = verified.durationMs.coerceAtLeast(meta.durationMs).coerceAtLeast(1000L)
                val aiPack = if (timelineResult.syncedSegments.isNotEmpty()) {
                    runCatching {
                        runTranslationWithFallback(creds, settings.llmEngine) { isGemini, key ->
                            if (isGemini) {
                                apiClient.generateTikTokPackWithGemini(timelineResult.syncedSegments, targetThumbDurMs, key)
                            } else {
                                apiClient.generateTikTokPackWithGroq(timelineResult.syncedSegments, targetThumbDurMs, key)
                            }
                        }
                    }.getOrNull()
                } else null

                val chosenPack = aiPack ?: com.example.media.ThumbnailGenerator.selectFallbackTikTokPack(
                    segments = timelineResult.syncedSegments,
                    durationMs = targetThumbDurMs,
                    fallbackTitle = meta.displayName.substringBeforeLast('.').takeIf { it.isNotBlank() }
                        ?: "ဒီဇာတ်လမ်းလေး ကြည့်ကြည့်ပါ"
                )
                val thumbStamp = System.currentTimeMillis()
                val candidateTimestamps = chosenPack.bestTimestampsMs
                    .ifEmpty { listOf(chosenPack.bestTimestampMs) }
                    .distinct()
                    .take(4)
                val candidatePaths = mutableListOf<String>()
                candidateTimestamps.forEachIndexed { idx, tsMs ->
                    val rawBgFile = File(outDir, "NT_Recap_ThumbBg_${jobId}_${thumbStamp}_$idx.jpg")
                    runCatching {
                        com.example.media.ThumbnailGenerator.extractBestRawFrame(
                            context = context,
                            preferredMp4Path = outMp4File.absolutePath,
                            fallbackVideoUri = meta.uri,
                            timestampMs = tsMs,
                            outFile = rawBgFile
                        )
                        if (rawBgFile.exists() && rawBgFile.length() > 0L) {
                            candidatePaths.add(rawBgFile.absolutePath)
                        }
                    }
                }
                val primaryThumbPath = candidatePaths.firstOrNull().orEmpty()
                val finalHeadline = "MP4၊ Thumbnail၊ AI Caption နှင့် Hashtags အားလုံး ပြီးစီးပါပြီ$skipNote"

                jobEntity = jobEntity.copy(
                    currentStageOrdinal = currentStep.ordinal,
                    completedStagesMask = RecapJobRepository.markStageCompleted(jobEntity.completedStagesMask, currentStep),
                    progressFraction = 1.0f,
                    statusHeadline = finalHeadline,
                    isRunning = false,
                    isCompleted = true,
                    errorMessage = null,
                    segmentsJson = encodedTimelineJson,
                    preparedAudioPath = masterVoiceoverWav.absolutePath,
                    timelineJsonPath = timelineJsonFile.absolutePath,
                    timingConflictCount = conflictCount,
                    outputVideoPath = outMp4File.absolutePath,
                    outputWidth = verified.width,
                    outputHeight = verified.height,
                    outputFileSizeBytes = verified.fileSizeBytes,
                    outputDurationMs = verified.durationMs,
                    aspectRatioName = overlaySnap.aspectRatioOption.name,
                    qualityName = overlaySnap.qualityOption.name,
                    isValidated = true,
                    validationSummary = validationMsg,
                    voiceoverSummary = "မြန်မာအသံ (${settings.activeVoiceLabel()})"
                )
                lastPersistedJob = jobEntity
                jobRepo.saveJob(jobEntity)

                runCatching {
                    if (workDir.exists()) workDir.deleteRecursively()
                }
                com.example.service.RenderForegroundService.stop(
                    context = context,
                    completionTitle = "NT Recap ပြီးပါပြီ!",
                    completionDetail = "MP4 • Thumbnail • AI Caption • Hashtags အဆင်သင့်"
                )

                markStep(
                    currentStep,
                    PipelineStepStatus.COMPLETED,
                    "ပြီးစီးပါပြီ • ${verified.width}×${verified.height} MP4 • Thumbnail ${candidatePaths.size} ပုံ • AI Caption & Hashtags"
                )
                updateProgress(1.0f, finalHeadline)

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        hasRecoverableJob = true,
                        canRenderFinalMp4 = true,
                        isRenderingVideo = false,
                        renderProgress = 1.0f,
                        renderStage = RenderStage.COMPLETED,
                        renderHeadline = RenderStage.COMPLETED.label,
                        renderError = null,
                        overallProgress = 1.0f,
                        statusHeadline = finalHeadline,
                        thumbnailCaption = chosenPack.caption,
                        thumbnailPostCaption = chosenPack.postCaption,
                        thumbnailHashtagsText = chosenPack.hashtags.joinToString(" "),
                        thumbnailTimestampMs = candidateTimestamps.firstOrNull() ?: chosenPack.bestTimestampMs,
                        thumbnailRawFramePath = primaryThumbPath,
                        thumbnailCandidatePaths = candidatePaths,
                        isGeneratingThumbnail = false,
                        savedThumbnailUri = null,
                        exportResult = RecapExportResult(
                            jobId = jobId,
                            outputVideoPath = outMp4File.absolutePath,
                            preparedAudioPath = masterVoiceoverWav.absolutePath,
                            timelineJsonPath = timelineJsonFile.absolutePath,
                            durationMs = verified.durationMs,
                            fileSizeBytes = verified.fileSizeBytes,
                            videoWidth = verified.width,
                            videoHeight = verified.height,
                            codecSummary = verified.codecSummary,
                            aspectRatioOption = overlaySnap.aspectRatioOption,
                            qualityOption = overlaySnap.qualityOption,
                            segments = timelineResult.syncedSegments,
                            subtitleCues = renderCues,
                            subtitleFontUsed = overlaySnap.subtitleConfig.fontFamily.label,
                            timingConflictCount = conflictCount,
                            isValidated = true,
                            validationSummary = validationMsg,
                            voiceoverProviderSummary = jobEntity.voiceoverSummary,
                            savedVideoUri = null
                        ),
                        userNotice = "MP4 ဗီဒီယို၊ Thumbnail၊ AI Caption နှင့် Hashtags အားလုံး အဆင်သင့်ဖြစ်ပါပြီ!"
                    )
                }
            } catch (ce: CancellationException) {
                jobEntity = jobEntity.copy(
                    isRunning = false,
                    statusHeadline = "${currentStep.label} အဆင့်တွင် ရပ်တန့်ခဲ့သည်"
                )
                lastPersistedJob = jobEntity
                runCatching { jobRepo.saveJob(jobEntity) }
                throw ce
            } catch (e: Exception) {
                val rawReason = RecapApiClient.redactSecrets(
                    e.message,
                    creds.assemblyAiKey,
                    creds.groqPrimaryKey,
                    creds.groqBackupKey.orEmpty(),
                    creds.geminiKey,
                    creds.huggingFaceToken
                ).ifBlank { "မသိရှိသော အမှားတစ်ခု ဖြစ်ပွားခဲ့ပါသည်။" }
                val isVoiceoverFailure = currentStep == PipelineStepType.VOICEOVER
                val failedEngine = if (isVoiceoverFailure) settings.voiceEngine else null
                val alternateEngine = failedEngine?.alternateEngine()
                val msg = if (failedEngine != null && alternateEngine != null) {
                    "${failedEngine.label} မအောင်မြင်ပါ - $rawReason\n\nRetry နှိပ်ပါက ${alternateEngine.label} သို့ ပြောင်းပြီး ဆက်လုပ်ပေးပါမည်။"
                } else {
                    rawReason
                }
                markStep(currentStep, PipelineStepStatus.FAILED, msg)
                jobEntity = jobEntity.copy(
                    currentStageOrdinal = currentStep.ordinal,
                    isRunning = false,
                    errorMessage = msg,
                    statusHeadline = "${currentStep.label} အဆင့်တွင် ရပ်တန့်သွားသည်"
                )
                lastPersistedJob = jobEntity
                runCatching { jobRepo.saveJob(jobEntity) }

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        canRenderFinalMp4 = false,
                        hasRecoverableJob = true,
                        pipelineError = msg,
                        failedVoiceEngine = failedEngine,
                        nextRetryVoiceEngine = alternateEngine,
                        statusHeadline = "${currentStep.label} အဆင့်တွင် အမှားဖြစ်ပွားသည်"
                    )
                }
            } finally {
                warmUpJob?.cancel()
            }
        }
    }

    fun renderFinalRecapVideo() {
        val state = _uiState.value
        if (state.isProcessing || state.isRenderingVideo) return
        val currentExport = state.exportResult
        val persistedJob = lastPersistedJob

        val meta = state.videoMeta ?: persistedJob?.let {
            VideoMeta(
                uri = Uri.parse(it.videoUriString),
                displayName = it.videoDisplayName,
                durationMs = it.videoDurationMs,
                width = it.videoWidth,
                height = it.videoHeight,
                rotation = it.videoRotation
            )
        }
        if (meta == null) {
            _uiState.update { it.copy(renderError = "မူရင်း ဗီဒီယိုဖိုင် မတွေ့ရှိပါ။ Studio မှ ဗီဒီယို ပြန်ရွေးချယ်ပါ။") }
            return
        }

        val jobId = currentExport?.jobId?.ifBlank { null } ?: persistedJob?.jobId ?: "render_${System.currentTimeMillis()}"
        val preparedWavPath = currentExport?.preparedAudioPath?.ifBlank { null } ?: persistedJob?.preparedAudioPath.orEmpty()
        val segments = currentExport?.segments?.takeIf { it.isNotEmpty() }
            ?: persistedJob?.segmentsJson?.let { RecapJobRepository.decodeSegments(it) }
            ?: emptyList()

        if (preparedWavPath.isBlank() || !File(preparedWavPath).exists()) {
            _uiState.update { it.copy(renderError = "AI Voiceover Audio ဖိုင် မတွေ့ရှိပါ။ အဆင့် ၇ ဆင့် လုပ်ငန်းစဉ်ကို ပြန်လည်စတင်ပါ။") }
            return
        }
        if (segments.isEmpty()) {
            _uiState.update { it.copy(renderError = "Dialogue နှင့် Voiceover Timeline ဒေတာ မတွေ့ရှိပါ။") }
            return
        }

        val overlaySnap = state.overlayConfig
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isRenderingVideo = true,
                    renderStage = RenderStage.STARTING,
                    renderProgress = 0.02f,
                    renderHeadline = RenderStage.STARTING.label,
                    renderError = null
                )
            }

            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val workDir = File(context.filesDir, "job_work_$jobId")
            val safeSlug = meta.displayName.substringBeforeLast('.').replace(Regex("[^A-Za-z0-9_-]"), "_").take(28).ifBlank { "Video" }
            val outMp4File = File(outDir, "NT_Recap_${safeSlug}_${System.currentTimeMillis()}.mp4")

            try {
                // Verify storage space before encoding
                val minRequiredBytes = maxOf(24L * 1024L * 1024L, meta.fileSizeBytes * 2L)
                val availableBytes = VideoProcessor.checkAvailableStorageBytes(outDir)
                if (availableBytes < minRequiredBytes) {
                    val freeMb = availableBytes / (1024L * 1024L)
                    throw IllegalStateException("Storage နေရာ မလုံလောက်ပါ (${freeMb} MB သာ ကျန်ရှိပါသည်)။")
                }

                // Verify bundled font exists (never hide missing Zawgyi-One font)
                val fontRes = when (overlaySnap.subtitleConfig.fontFamily) {
                    SubtitleFontFamily.ZAWGYI_ONE -> R.font.zawgyi_one
                    SubtitleFontFamily.NOTO_SANS_MYANMAR -> R.font.noto_sans_myanmar
                    SubtitleFontFamily.PADAUK -> R.font.padauk
                }
                ResourcesCompat.getFont(context, fontRes)
                    ?: throw IllegalStateException("${overlaySnap.subtitleConfig.fontFamily.label} Font ဖိုင် မတွေ့ရှိပါ။")

                // Generate and validate non-overlapping subtitle cues strictly from Part 2 Voiceover timeline
                val subtitleCues = SubtitleCueGenerator.generateCues(
                    segments = segments,
                    fontFamily = overlaySnap.subtitleConfig.fontFamily,
                    aspectRatioOption = overlaySnap.aspectRatioOption,
                    requireVoiceAudio = true
                )

                // Verify each segment audio file exists
                for (cue in subtitleCues) {
                    val segFile = File(cue.voiceAudioPath)
                    if (!segFile.exists() || segFile.length() <= 44L) {
                        throw IllegalStateException("Voiceover Segment ဖိုင် မတွေ့ရှိပါ (${cue.dialogueId})။")
                    }
                }

                // Rebuild audio with latest voice volume and dialogue-removed BGM/SFX mix level.
                val latestVoiceVolume = apiSettings.value.voiceVolume
                val latestBgMix = 0f
                val voicePcm = if (segments.all { seg -> !seg.voiceAudioPath.isNullOrBlank() && File(seg.voiceAudioPath).exists() }) {
                    VideoProcessor.buildSyncedTimelineAudio(
                        context = context,
                        sourceVideoUri = meta.uri,
                        durationMs = meta.durationMs,
                        segments = segments,
                        voiceVolumeLevel = latestVoiceVolume,
                        originalBgMixLevel = latestBgMix
                    ).pcm
                } else {
                    VideoProcessor.decodeWavFileToMonoPcm(File(preparedWavPath), targetSampleRate = 44100)
                        ?: throw IllegalStateException("AI Voiceover Audio ဖိုင်ကို ဖတ်ရှု၍ မရပါ။")
                }
                if (!VideoProcessor.hasVoiceoverEnergy(voicePcm)) {
                    throw IllegalStateException("AI Voiceover Audio ထဲတွင် အသံဒေတာ မပါဝင်ပါ (Silent Audio)။")
                }

                val (expectedW, expectedH) = GlVideoRenderer.resolveOutputDimensions(
                    meta,
                    overlaySnap.aspectRatioOption,
                    overlaySnap.qualityOption
                )

                val proSnap = _uiState.value.proStudioConfig
                val timelinePlan = DialogueTimelineCompactor.buildPlanForMode(
                    meta.durationMs,
                    subtitleCues,
                    proSnap.silenceTrimMode
                )
                val renderCues = if (timelinePlan.isCompacted) timelinePlan.remappedCues else subtitleCues
                val compactedBasePcm = DialogueTimelineCompactor.compactPcm(voicePcm, 44100, timelinePlan)
                val processedAudioPcm = applyProAudioPostProcess(compactedBasePcm, renderCues, proSnap)

                com.example.service.RenderForegroundService.startOrUpdate(
                    context = context,
                    title = "NT Recap",
                    detail = "ဗီဒီယို ထုတ်လုပ်နေပါသည်...",
                    progressFraction = 0.04f,
                    force = true
                )
                withTimeout(15 * 60 * 1000L) {
                    GlVideoRenderer.renderFullLengthRecapMp4(
                        context = context,
                        videoMeta = meta,
                        subtitleCues = subtitleCues,
                        timelinePcm = processedAudioPcm,
                        subtitleConfig = overlaySnap.subtitleConfig,
                        blurConfig = overlaySnap.blurConfig,
                        watermarkConfig = overlaySnap.watermarkConfig,
                        aspectRatioOption = overlaySnap.aspectRatioOption,
                        qualityOption = overlaySnap.qualityOption,
                        outMp4File = outMp4File,
                        compactedPlan = timelinePlan,
                        preCompactedAudio = true,
                        copyrightSafeConfig = overlaySnap.copyrightSafeConfig
                    ) { stage, prog, msg ->
                        com.example.service.RenderForegroundService.startOrUpdate(
                            context = context,
                            title = "NT Recap",
                            detail = msg,
                            progressFraction = prog
                        )
                        _uiState.update {
                            it.copy(
                                renderStage = stage,
                                renderProgress = prog.coerceIn(0f, 0.99f),
                                renderHeadline = msg
                            )
                        }
                    }
                    if (proSnap.activeIntroPath != null || proSnap.activeOutroPath != null) {
                        com.example.media.VideoConcatenator.applyIntroAndOutroIfConfigured(
                            context = context,
                            introPath = proSnap.activeIntroPath,
                            outroPath = proSnap.activeOutroPath,
                            mainMp4File = outMp4File,
                            aspectRatioOption = overlaySnap.aspectRatioOption,
                            qualityOption = overlaySnap.qualityOption
                        ) { status ->
                            _uiState.update {
                                it.copy(renderProgress = 0.95f, renderHeadline = status)
                            }
                        }
                    }
                }

                // Final MP4 Validation (Video stream, single AI Audio stream, non-silent audio, resolution, duration, readable frame)
                _uiState.update {
                    it.copy(
                        renderStage = RenderStage.VALIDATING,
                        renderProgress = 0.96f,
                        renderHeadline = "ဗီဒီယို အရည်အသွေး စစ်ဆေးနေသည်..."
                    )
                }

                val rawExpectedDurationMs = if (timelinePlan.isCompacted) {
                    maxOf(800L, timelinePlan.totalOutputDurationMs)
                } else {
                    maxOf(800L, meta.durationMs)
                }
                val contentExpectedMs = GlVideoRenderer.computeAdjustedDurationMs(
                    rawExpectedDurationMs,
                    overlaySnap.copyrightSafeConfig
                )
                val expectedDurationMs = computeExpectedOutputDurationMs(
                    contentDurationMs = contentExpectedMs,
                    overlay = overlaySnap,
                    cues = if (timelinePlan.isCompacted) timelinePlan.remappedCues else subtitleCues
                )
                val verified = VideoProcessor.verifyExportedMp4(
                    file = outMp4File,
                    expectedWidth = expectedW,
                    expectedHeight = expectedH,
                    expectedMinDurationMs = expectedDurationMs,
                    expectNonSilentAudio = true
                )

                val skipNote = if (timelinePlan.isCompacted) {
                    val skippedPart = if (timelinePlan.skippedDurationMs > 0L) {
                        "အသံမပါသည့် ${String.format(Locale.US, "%.1f", timelinePlan.skippedDurationMs / 1000.0)}s ကျော်ချ"
                    } else ""
                    val speedPart = if (timelinePlan.playbackSpeedFactor > 1.01f) {
                        "${String.format(Locale.US, "%.2fx", timelinePlan.playbackSpeedFactor)} အမြန်"
                    } else ""
                    val joined = listOf(skippedPart, speedPart).filter { it.isNotBlank() }.joinToString(" • ")
                    if (joined.isNotBlank()) " • $joined" else ""
                } else ""
                val audioSummary = if (latestBgMix > 0.01f) {
                    "BGM/SFX ${(latestBgMix * 100).toInt()}% (Dialogue ဖျောက်ပြီး)"
                } else {
                    "မူရင်းအသံ 0%"
                }
                val validationMsg = "${verified.width}×${verified.height} MP4 • ${overlaySnap.subtitleConfig.fontFamily.label} Subtitle$skipNote"
                val conflictCount = segments.count { it.hasTimingConflict }

                // Safe temp file cleanup only AFTER successful MP4 validation
                runCatching {
                    if (workDir.exists()) workDir.deleteRecursively()
                }

                val updatedJob = (lastPersistedJob ?: RecapJobEntity(
                    jobId = jobId,
                    projectTitle = meta.displayName.substringBeforeLast('.'),
                    videoUriString = meta.uri.toString(),
                    videoDisplayName = meta.displayName,
                    videoDurationMs = meta.durationMs,
                    videoWidth = meta.width,
                    videoHeight = meta.height,
                    videoRotation = meta.rotation
                )).copy(
                    outputVideoPath = outMp4File.absolutePath,
                    outputWidth = verified.width,
                    outputHeight = verified.height,
                    outputFileSizeBytes = verified.fileSizeBytes,
                    outputDurationMs = verified.durationMs,
                    aspectRatioName = overlaySnap.aspectRatioOption.name,
                    qualityName = overlaySnap.qualityOption.name,
                    isValidated = true,
                    validationSummary = validationMsg,
                    statusHeadline = "Final MP4 ထုတ်လုပ်ပြီးစီးပါပြီ (${verified.width}×${verified.height})$skipNote"
                )
                lastPersistedJob = updatedJob
                runCatching { jobRepo.saveJob(updatedJob) }

                _uiState.update {
                    it.copy(
                        isRenderingVideo = false,
                        renderStage = RenderStage.COMPLETED,
                        renderProgress = 1.0f,
                        renderHeadline = RenderStage.COMPLETED.label,
                        renderError = null,
                        statusHeadline = updatedJob.statusHeadline,
                        exportResult = RecapExportResult(
                            jobId = jobId,
                            outputVideoPath = outMp4File.absolutePath,
                            preparedAudioPath = preparedWavPath,
                            timelineJsonPath = updatedJob.timelineJsonPath.orEmpty(),
                            durationMs = verified.durationMs,
                            fileSizeBytes = verified.fileSizeBytes,
                            videoWidth = verified.width,
                            videoHeight = verified.height,
                            codecSummary = verified.codecSummary,
                            aspectRatioOption = overlaySnap.aspectRatioOption,
                            qualityOption = overlaySnap.qualityOption,
                            segments = segments,
                            subtitleCues = renderCues,
                            subtitleFontUsed = overlaySnap.subtitleConfig.fontFamily.label,
                            timingConflictCount = conflictCount,
                            isValidated = true,
                            validationSummary = validationMsg,
                            voiceoverProviderSummary = updatedJob.voiceoverSummary,
                            savedVideoUri = null
                        ),
                        userNotice = "Final MP4 ထုတ်လုပ်ပြီး Preview ကြည့်ရှုနိုင်ပါပြီ$skipNote"
                    )
                }
                com.example.service.RenderForegroundService.stop(
                    context = context,
                    completionTitle = "NT Recap ပြီးပါပြီ!",
                    completionDetail = "ဗီဒီယို အဆင်သင့်ဖြစ်ပါပြီ"
                )
                // Automatically generate AI TikTok 9:16 Thumbnail (best scene + gold poster Myanmar caption) & Hashtags!
                generateTikTokThumbnailAndHashtags(forceRegenerate = true)
            } catch (te: TimeoutCancellationException) {
                com.example.service.RenderForegroundService.stop(context)
                runCatching { if (outMp4File.exists()) outMp4File.delete() }
                val msg = "ဗီဒီယို Render အချိန် ကျော်လွန်သွားပါသည် (Render Timeout)။ ထပ်မံကြိုးစားပါ။"
                _uiState.update {
                    it.copy(
                        isRenderingVideo = false,
                        renderStage = RenderStage.FAILED,
                        renderError = msg,
                        renderHeadline = RenderStage.FAILED.label
                    )
                }
            } catch (ce: CancellationException) {
                com.example.service.RenderForegroundService.stop(context)
                runCatching { if (outMp4File.exists()) outMp4File.delete() }
                throw ce
            } catch (e: Exception) {
                com.example.service.RenderForegroundService.stop(context)
                runCatching { if (outMp4File.exists()) outMp4File.delete() }
                val msg = e.message ?: "ဗီဒီယို Render လုပ်ဆောင်ရာတွင် အမှားဖြစ်ပွားပါသည်။"
                _uiState.update {
                    it.copy(
                        isRenderingVideo = false,
                        renderStage = RenderStage.FAILED,
                        renderError = msg,
                        renderHeadline = RenderStage.FAILED.label
                    )
                }
            }
        }
    }

    private suspend fun <T> runTranslationWithFallback(
        creds: ResolvedBackendCredentials,
        preferredEngine: com.example.model.LlmEngine,
        block: suspend (isGemini: Boolean, key: String) -> T
    ): T {
        val candidates = buildList {
            if (preferredEngine == com.example.model.LlmEngine.GEMINI_FREE) {
                if (creds.geminiKey.isNotBlank()) add(true to creds.geminiKey)
                if (creds.groqPrimaryKey.isNotBlank()) add(false to creds.groqPrimaryKey)
                if (!creds.groqBackupKey.isNullOrBlank()) add(false to creds.groqBackupKey)
            } else {
                if (creds.groqPrimaryKey.isNotBlank()) add(false to creds.groqPrimaryKey)
                if (!creds.groqBackupKey.isNullOrBlank()) add(false to creds.groqBackupKey)
                if (creds.geminiKey.isNotBlank()) add(true to creds.geminiKey)
            }
        }
        if (candidates.isEmpty()) {
            throw IllegalStateException("Groq သို့မဟုတ် Gemini ကိုယ်ပိုင် API Key မထည့်ရသေးပါ။ Settings တွင် ထည့်သွင်းပါ။")
        }
        val errorsByProvider = mutableListOf<String>()
        var lastError: Exception? = null
        var lastKey = ""
        var lastLabel = "LLM"
        for ((isGemini, key) in candidates) {
            lastKey = key
            lastLabel = if (isGemini) "Gemini" else "Groq"
            try {
                return block(isGemini, key)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                lastError = e
                val cleanErr = RecapApiClient.redactSecrets(
                    e.message,
                    key,
                    creds.geminiKey,
                    creds.groqPrimaryKey,
                    creds.groqBackupKey.orEmpty()
                ).take(180)
                if (cleanErr.isNotBlank()) {
                    errorsByProvider.add("$lastLabel: $cleanErr")
                }
            }
        }
        if (errorsByProvider.size > 1) {
            val summary = errorsByProvider.distinct().joinToString(" | ")
            throw IllegalStateException("ဘာသာပြန် Engine ချိတ်ဆက်မှု မအောင်မြင်ပါ ($summary)")
        }
        val safeMsg = RecapApiClient.redactSecrets(
            lastError?.message,
            lastKey,
            creds.geminiKey,
            creds.groqPrimaryKey,
            creds.groqBackupKey.orEmpty()
        )
        throw IllegalStateException("$lastLabel ချိတ်ဆက်မှု မအောင်မြင်ပါ ($safeMsg)။")
    }

    fun downloadVideoToGallery() {
        val result = _uiState.value.exportResult ?: return
        if (result.outputVideoPath.isBlank() || !result.isValidated) {
            _uiState.update {
                it.copy(userNotice = "Final MP4 ကို ဦးစွာ “ဗီဒီယို ထုတ်လုပ်မည်” ဖြင့် Render နှင့် Validate လုပ်ပေးပါ။")
            }
            return
        }
        val mp4File = File(result.outputVideoPath)
        if (!mp4File.exists() || mp4File.length() < 2048L) {
            _uiState.update {
                it.copy(userNotice = "MP4 ဖိုင် မတွေ့ရှိပါ သို့မဟုတ် ပျက်စီးနေပါသည်။ ကျေးဇူးပြု၍ ပြန်လည် Render လုပ်ပါ။")
            }
            return
        }
        if (_uiState.value.isSavingVideo) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingVideo = true) }
            runCatching {
                val safeTitle = (_uiState.value.videoMeta?.displayName ?: "NT_Recap")
                    .substringBeforeLast('.')
                    .replace(Regex("[^A-Za-z0-9_-]"), "_")
                    .take(24)
                    .ifBlank { "NT_Recap" }
                val name = "NT_Recap_${safeTitle}_${System.currentTimeMillis()}.mp4"
                VideoProcessor.saveVideoToGallery(context, mp4File, name)
            }.onSuccess { savedUri ->
                lastPersistedJob?.let { job ->
                    val updated = job.copy(savedVideoUri = savedUri)
                    lastPersistedJob = updated
                    runCatching { jobRepo.saveJob(updated) }
                }
                _uiState.update {
                    it.copy(
                        isSavingVideo = false,
                        exportResult = it.exportResult?.copy(savedVideoUri = savedUri),
                        userNotice = "Gallery ထဲသို့ ဗီဒီယို သိမ်းဆည်းပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSavingVideo = false,
                        userNotice = "ဗီဒီယို သိမ်းဆည်းမှု မအောင်မြင်ပါ"
                    )
                }
            }
        }
    }

    fun updateThumbnailCaption(newCaption: String) {
        _uiState.update { it.copy(thumbnailCaption = newCaption, savedThumbnailUri = null) }
    }

    fun updateThumbnailPostCaption(newText: String) {
        _uiState.update { it.copy(thumbnailPostCaption = newText) }
    }

    fun updateThumbnailHashtagsText(newText: String) {
        _uiState.update { it.copy(thumbnailHashtagsText = newText) }
    }

    fun selectThumbnailCandidate(path: String) {
        if (path.isBlank()) return
        _uiState.update { state ->
            if (state.thumbnailRawFramePath == path) state
            else state.copy(thumbnailRawFramePath = path, savedThumbnailUri = null)
        }
    }

    fun updateThumbnailDesignConfig(config: com.example.model.ThumbnailDesignConfig) {
        _uiState.update {
            it.copy(
                thumbnailDesignConfig = config,
                savedThumbnailUri = null,
                promoClipState = it.promoClipState.copy(thumbnailDesignConfig = config)
            )
        }
        viewModelScope.launch { runCatching { settingsRepo.saveThumbnailDesignConfig(config) } }
    }

    fun generateTikTokThumbnailAndHashtags(forceRegenerate: Boolean = false) {
        val state = _uiState.value
        if (state.isGeneratingThumbnail) return
        if (!forceRegenerate && state.thumbnailRawFramePath.isNotBlank() && File(state.thumbnailRawFramePath).exists()) {
            return
        }
        val export = state.exportResult ?: return
        val segments = export.segments.ifEmpty {
            lastPersistedJob?.segmentsJson?.let { RecapJobRepository.decodeSegments(it) } ?: emptyList()
        }
        val targetDurationMs = export.durationMs.coerceAtLeast(state.videoMeta?.durationMs ?: 1000L)
        val mp4Path = export.outputVideoPath.takeIf { it.isNotBlank() && File(it).exists() }
        val fallbackUri = state.videoMeta?.uri

        thumbnailJob?.cancel()
        thumbnailJob = viewModelScope.launch {
            _uiState.update { it.copy(isGeneratingThumbnail = true, savedThumbnailUri = null) }
            try {
                val settings = apiSettings.value
                val creds = runCatching { settingsRepo.resolveBackendCredentials(settings) }.getOrNull()
                val aiPack = if (creds != null && segments.isNotEmpty()) {
                    runCatching {
                        runTranslationWithFallback(creds, settings.llmEngine) { isGemini, key ->
                            if (isGemini) {
                                apiClient.generateTikTokPackWithGemini(segments, targetDurationMs, key)
                            } else {
                                apiClient.generateTikTokPackWithGroq(segments, targetDurationMs, key)
                            }
                        }
                    }.getOrNull()
                } else null

                val chosen = aiPack ?: com.example.media.ThumbnailGenerator.selectFallbackTikTokPack(
                    segments = segments,
                    durationMs = targetDurationMs,
                    fallbackTitle = state.videoMeta?.displayName?.substringBeforeLast('.')
                        ?.takeIf { it.isNotBlank() } ?: "ဒီဇာတ်လမ်းလေး ကြည့်ကြည့်ပါ"
                )

                val outDir = File(context.filesDir, "exports").apply { mkdirs() }
                val previousPaths = (state.thumbnailCandidatePaths + state.thumbnailRawFramePath)
                    .filter { it.isNotBlank() }
                    .distinct()
                val stamp = System.currentTimeMillis()
                val jobTag = export.jobId.ifBlank { "last" }
                val candidateTimestamps = chosen.bestTimestampsMs
                    .ifEmpty { listOf(chosen.bestTimestampMs) }
                    .distinct()
                    .take(4)

                val candidatePaths = mutableListOf<String>()
                candidateTimestamps.forEachIndexed { idx, tsMs ->
                    val rawBgFile = File(outDir, "NT_Recap_ThumbBg_${jobTag}_${stamp}_$idx.jpg")
                    runCatching {
                        com.example.media.ThumbnailGenerator.extractBestRawFrame(
                            context = context,
                            preferredMp4Path = mp4Path,
                            fallbackVideoUri = fallbackUri,
                            timestampMs = tsMs,
                            outFile = rawBgFile
                        )
                        if (rawBgFile.exists() && rawBgFile.length() > 0L) {
                            candidatePaths.add(rawBgFile.absolutePath)
                        }
                    }
                }
                val primaryPath = candidatePaths.firstOrNull().orEmpty()

                _uiState.update {
                    it.copy(
                        thumbnailCaption = chosen.caption,
                        thumbnailPostCaption = chosen.postCaption,
                        thumbnailHashtagsText = chosen.hashtags.joinToString(" "),
                        thumbnailTimestampMs = candidateTimestamps.firstOrNull() ?: chosen.bestTimestampMs,
                        thumbnailRawFramePath = primaryPath,
                        thumbnailCandidatePaths = candidatePaths,
                        isGeneratingThumbnail = false
                    )
                }
                previousPaths.filter { it !in candidatePaths }.forEach { oldPath ->
                    runCatching { File(oldPath).delete() }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                val fallback = com.example.media.ThumbnailGenerator.selectFallbackTikTokPack(segments, targetDurationMs)
                _uiState.update {
                    it.copy(
                        thumbnailCaption = it.thumbnailCaption.ifBlank { fallback.caption },
                        thumbnailPostCaption = it.thumbnailPostCaption.ifBlank { fallback.postCaption },
                        thumbnailHashtagsText = it.thumbnailHashtagsText.ifBlank { fallback.hashtags.joinToString(" ") },
                        isGeneratingThumbnail = false,
                        userNotice = "Thumbnail ထုတ်ယူရာတွင် အမှားဖြစ်ပွားပါသည် - ${e.message}"
                    )
                }
            }
        }
    }

    fun downloadThumbnailToGallery() {
        val state = _uiState.value
        val rawPath = state.thumbnailRawFramePath
        if (rawPath.isBlank() || !File(rawPath).exists()) {
            _uiState.update { it.copy(userNotice = "Thumbnail ပုံ မရှိသေးပါ။ ခဏစောင့်ပါ သို့မဟုတ် AI ပြန်ထုတ် နှိပ်ပါ။") }
            return
        }
        if (state.isSavingThumbnail) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingThumbnail = true) }
            runCatching {
                val outDir = File(context.filesDir, "exports").apply { mkdirs() }
                val finalFile = File(outDir, "NT_Recap_Thumb_${System.currentTimeMillis()}.jpg")
                com.example.media.ThumbnailGenerator.renderFinalThumbnailWithCaption(
                    context = context,
                    rawBgFile = File(rawPath),
                    caption = state.thumbnailCaption,
                    fontFamily = state.overlayConfig.subtitleConfig.fontFamily,
                    outFile = finalFile,
                    designConfig = state.thumbnailDesignConfig
                )
                val safeTitle = (state.videoMeta?.displayName ?: "NT_Recap")
                    .substringBeforeLast('.')
                    .replace(Regex("[^A-Za-z0-9_-]"), "_")
                    .take(20)
                    .ifBlank { "NT_Recap" }
                val displayName = "NT_Thumb_${safeTitle}_${System.currentTimeMillis()}.jpg"
                com.example.media.ThumbnailGenerator.saveThumbnailToGallery(context, finalFile, displayName)
            }.onSuccess { savedUri ->
                _uiState.update {
                    it.copy(
                        isSavingThumbnail = false,
                        savedThumbnailUri = savedUri,
                        userNotice = "Gallery ထဲသို့ Thumbnail သိမ်းဆည်းပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSavingThumbnail = false,
                        userNotice = "Thumbnail သိမ်းဆည်းမှု မအောင်မြင်ပါ"
                    )
                }
            }
        }
    }

    // --- Promo Clip & Script-to-Burmese-Voiceover (Nara Mini v1) ---

    private fun scheduleScriptDraftSave() {
        draftSaveJob?.cancel()
        draftSaveJob = viewModelScope.launch {
            kotlinx.coroutines.delay(450L)
            val p = _uiState.value.promoClipState
            runCatching {
                settingsRepo.saveScriptDraft(
                    com.example.model.ScriptDraft(
                        topicPrompt = p.topicPrompt,
                        scriptText = p.scriptText,
                        thumbnailCaption = p.thumbnailCaption,
                        postCaption = p.postCaption,
                        hashtagsText = p.hashtagsText,
                        tone = p.contentTone,
                        hookTitleEnabled = p.hookTitleEnabled,
                        hookTitleText = p.hookTitleText,
                        outroCtaEnabled = p.outroCtaEnabled,
                        outroCtaText = p.outroCtaText,
                        customBgmPath = p.customBgmPath,
                        customBgmName = p.customBgmName,
                        customBgmVolume = p.customBgmVolume,
                        aspectRatioOption = p.aspectRatioOption,
                        transitionEffect = p.transitionEffect
                    )
                )
            }
        }
    }

    fun updateContentTone(tone: com.example.model.ContentTone) {
        _apiSettings.update { it.copy(contentTone = tone) }
        viewModelScope.launch {
            runCatching { settingsRepo.saveContentTone(tone) }
        }
    }

    fun updateVoiceEngine(engine: com.example.model.VoiceEngine) {
        _apiSettings.update { it.copy(voiceEngine = engine) }
        _uiState.update {
            it.copy(
                voiceTestState = VoiceTestState(),
                failedVoiceEngine = null,
                nextRetryVoiceEngine = null
            )
        }
        viewModelScope.launch {
            runCatching { settingsRepo.saveVoiceEngine(engine) }
        }
    }

    fun updateNaraVoicePreset(preset: com.example.model.NaraVoicePreset) {
        _apiSettings.update { it.copy(naraVoicePreset = preset, voiceGender = preset.gender) }
        viewModelScope.launch {
            runCatching { settingsRepo.saveNaraVoicePreset(preset) }
        }
    }

    fun updateEdgeVoicePreset(preset: com.example.model.EdgeVoicePreset) {
        _apiSettings.update { it.copy(edgeVoicePreset = preset) }
        viewModelScope.launch {
            runCatching { settingsRepo.saveEdgeVoicePreset(preset) }
        }
    }

    fun updateMultiSpeakerVoice(enabled: Boolean, secondaryVoiceId: String = _apiSettings.value.secondaryVoiceId) {
        _apiSettings.update {
            it.copy(
                multiSpeakerVoiceEnabled = enabled,
                secondaryVoiceId = secondaryVoiceId
            )
        }
        viewModelScope.launch {
            runCatching { settingsRepo.saveMultiSpeakerVoice(enabled, secondaryVoiceId) }
        }
    }

    // -------------------------------------------------------------------------
    // Feature 4: Auto Episode Splitter (Part 1 / Part 2 / Part 3)
    // -------------------------------------------------------------------------
    fun selectEpisodeSplitMode(mode: com.example.model.EpisodeSplitMode) {
        _uiState.update { st ->
            st.copy(
                episodeSplitMode = mode,
                episodeParts = if (mode == com.example.model.EpisodeSplitMode.OFF) emptyList() else st.episodeParts
            )
        }
    }

    fun splitCurrentVideoIntoEpisodes() {
        val state = _uiState.value
        val result = state.exportResult ?: return
        val mode = state.episodeSplitMode
        if (mode == com.example.model.EpisodeSplitMode.OFF || state.isSplittingEpisodes) return
        val mp4File = File(result.outputVideoPath)
        if (!mp4File.exists() || mp4File.length() < 2048L) {
            _uiState.update { it.copy(userNotice = "Render Video ဖိုင် မတွေ့ရှိပါ။") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSplittingEpisodes = true, userNotice = "အပိုင်းများ ခွဲထုတ်နေသည်...") }
            val outDir = File(context.cacheDir, "episode_parts_${System.currentTimeMillis()}")
            // Prepare captioned poster cover once so every Part badge stamps cleanly on top
            val captionedCover = if (state.thumbnailRawFramePath.isNotBlank() && File(state.thumbnailRawFramePath).exists()) {
                runCatching {
                    val tempCover = File(outDir, "base_cover.jpg")
                    outDir.mkdirs()
                    val src = File(state.thumbnailRawFramePath)
                    val rendered = com.example.media.ThumbnailGenerator.renderFinalThumbnailWithCaption(
                        context = context,
                        rawBgFile = src,
                        caption = state.thumbnailCaption,
                        fontFamily = state.overlayConfig.subtitleConfig.fontFamily,
                        outFile = tempCover,
                        designConfig = state.thumbnailDesignConfig
                    )
                    if (rendered.exists()) rendered else src
                }.getOrNull()
            } else null

            val baseCap = state.thumbnailPostCaption.ifBlank { state.thumbnailCaption }.trim()
            val fullCaption = buildString {
                if (baseCap.isNotBlank()) append(baseCap)
                if (state.thumbnailHashtagsText.isNotBlank()) {
                    if (isNotEmpty()) append("\n\n")
                    append(state.thumbnailHashtagsText.trim())
                }
            }

            val parts = runCatching {
                com.example.media.EpisodeSplitter.splitVideoIntoEpisodes(
                    sourceVideoFile = mp4File,
                    totalDurationMs = result.durationMs,
                    mode = mode,
                    outputDir = outDir,
                    baseThumbnailFile = captionedCover,
                    baseCaption = fullCaption
                )
            }.getOrDefault(emptyList())

            _uiState.update {
                it.copy(
                    isSplittingEpisodes = false,
                    episodeParts = parts,
                    userNotice = if (parts.isNotEmpty()) {
                        "အပိုင်း ${parts.size} ပိုင်း ခွဲထုတ်ပြီးပါပြီ"
                    } else {
                        "အပိုင်းခွဲထုတ်မှု မအောင်မြင်ပါ"
                    }
                )
            }
        }
    }

    fun saveEpisodePartToGallery(part: com.example.model.EpisodePartResult) {
        val videoFile = File(part.videoPath)
        if (!videoFile.exists()) return
        viewModelScope.launch {
            runCatching {
                val name = "NT_Recap_Part${part.partNumber}_of_${part.totalParts}_${System.currentTimeMillis()}.mp4"
                VideoProcessor.saveVideoToGallery(context, videoFile, name)
            }.onSuccess { uri ->
                _uiState.update { st ->
                    st.copy(
                        episodeParts = st.episodeParts.map {
                            if (it.partNumber == part.partNumber) it.copy(savedGalleryUri = uri) else it
                        },
                        userNotice = "Part ${part.partNumber} ကို Gallery ထဲ သိမ်းပြီးပါပြီ"
                    )
                }
            }.onFailure {
                _uiState.update { it.copy(userNotice = "Part ${part.partNumber} သိမ်းဆည်းမှု မအောင်မြင်ပါ") }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Feature 6: Save Video + Thumbnail Creator Kit together in one tap
    // -------------------------------------------------------------------------
    fun saveVideoAndThumbnailKitToGallery() {
        val state = _uiState.value
        val result = state.exportResult ?: return
        val mp4File = File(result.outputVideoPath)
        if (!mp4File.exists() || !result.isValidated) {
            _uiState.update { it.copy(userNotice = "Final MP4 ကို ဦးစွာ Render လုပ်ပေးပါ။") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingVideo = true, isSavingThumbnail = true) }
            val stamp = System.currentTimeMillis()
            val savedVideoUri = runCatching {
                VideoProcessor.saveVideoToGallery(context, mp4File, "NT_Recap_Kit_${stamp}.mp4")
            }.getOrNull()

            var savedThumbUri: String? = null
            if (state.thumbnailRawFramePath.isNotBlank() && File(state.thumbnailRawFramePath).exists()) {
                runCatching {
                    val outCover = File(context.cacheDir, "kit_thumb_${stamp}.jpg")
                    val rendered = com.example.media.ThumbnailGenerator.renderFinalThumbnailWithCaption(
                        context = context,
                        rawBgFile = File(state.thumbnailRawFramePath),
                        caption = state.thumbnailCaption,
                        fontFamily = state.overlayConfig.subtitleConfig.fontFamily,
                        outFile = outCover,
                        designConfig = state.thumbnailDesignConfig
                    )
                    if (rendered.exists()) {
                        savedThumbUri = com.example.media.ThumbnailGenerator.saveThumbnailToGallery(
                            context,
                            rendered,
                            "NT_Recap_Cover_${stamp}.jpg"
                        )
                    }
                }
            }

            _uiState.update {
                it.copy(
                    isSavingVideo = false,
                    isSavingThumbnail = false,
                    exportResult = savedVideoUri?.let { u -> it.exportResult?.copy(savedVideoUri = u) } ?: it.exportResult,
                    savedThumbnailUri = savedThumbUri ?: it.savedThumbnailUri,
                    userNotice = when {
                        savedVideoUri != null && savedThumbUri != null -> "MP4 နဲ့ Thumbnail နှစ်ခုလုံး Gallery ထဲ သိမ်းပြီးပါပြီ"
                        savedVideoUri != null -> "MP4 သိမ်းပြီးပါပြီ (Thumbnail မရှိသေးပါ)"
                        else -> "သိမ်းဆည်းမှု မအောင်မြင်ပါ"
                    }
                )
            }
        }
    }

    // -------------------------------------------------------------------------
    // Feature 7: Sequential Batch Queue (တန်းစီထုတ်လုပ်ခြင်း)
    // -------------------------------------------------------------------------
    fun addVideosToBatchQueue(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val newItems = uris.mapNotNull { uri ->
                val meta = runCatching { VideoProcessor.inspectVideo(context, uri) }.getOrNull()
                if (meta != null) {
                    com.example.model.BatchQueueItem(
                        id = UUID.randomUUID().toString().take(8),
                        videoUri = uri.toString(),
                        displayName = meta.displayName,
                        durationMs = meta.durationMs,
                        fileSizeBytes = meta.fileSizeBytes
                    )
                } else {
                    com.example.model.BatchQueueItem(
                        id = UUID.randomUUID().toString().take(8),
                        videoUri = uri.toString(),
                        displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Video",
                        status = com.example.model.BatchItemStatus.QUEUED
                    )
                }
            }
            _uiState.update { st ->
                val existingUris = st.batchQueueItems.map { it.videoUri }.toSet()
                val deduped = newItems.filter { it.videoUri !in existingUris }
                st.copy(
                    batchQueueItems = st.batchQueueItems + deduped,
                    userNotice = if (deduped.isNotEmpty()) "Batch Queue ထဲ ဗီဒီယို ${deduped.size} ခု ထည့်ပြီးပါပြီ" else null
                )
            }
        }
    }

    fun removeFromBatchQueue(itemId: String) {
        _uiState.update { st ->
            st.copy(batchQueueItems = st.batchQueueItems.filterNot { it.id == itemId })
        }
    }

    fun clearCompletedBatchQueue() {
        _uiState.update { st ->
            st.copy(
                batchQueueItems = st.batchQueueItems.filter {
                    it.status == com.example.model.BatchItemStatus.QUEUED ||
                        it.status == com.example.model.BatchItemStatus.PROCESSING
                }
            )
        }
    }

    fun cancelBatchQueue() {
        batchQueueJob?.cancel()
        batchQueueJob = null
        cancelPipeline()
        _uiState.update { st ->
            st.copy(
                isBatchRunning = false,
                batchQueueItems = st.batchQueueItems.map {
                    if (it.status == com.example.model.BatchItemStatus.PROCESSING) {
                        it.copy(status = com.example.model.BatchItemStatus.QUEUED, progress = 0f, statusText = "ရပ်တန့်ထားသည်")
                    } else it
                },
                userNotice = "Batch Queue ကို ရပ်တန့်လိုက်ပါပြီ"
            )
        }
    }

    fun startBatchQueue() {
        if (_uiState.value.isBatchRunning) return
        val hasQueued = _uiState.value.batchQueueItems.any { it.status == com.example.model.BatchItemStatus.QUEUED }
        if (!hasQueued) return

        batchQueueJob = viewModelScope.launch {
            _uiState.update { it.copy(isBatchRunning = true) }
            val totalAtStart = _uiState.value.batchQueueItems.count { it.status == com.example.model.BatchItemStatus.QUEUED }
            var completedCount = 0
            var failedCount = 0

            while (true) {
                val nextItem = _uiState.value.batchQueueItems.firstOrNull {
                    it.status == com.example.model.BatchItemStatus.QUEUED
                } ?: break

                val idxNum = completedCount + failedCount + 1
                _uiState.update { st ->
                    st.copy(
                        batchQueueItems = st.batchQueueItems.map {
                            if (it.id == nextItem.id) {
                                it.copy(
                                    status = com.example.model.BatchItemStatus.PROCESSING,
                                    progress = 0.02f,
                                    statusText = "Batch $idxNum/$totalAtStart စတင်နေသည်..."
                                )
                            } else it
                        }
                    )
                }

                val meta = runCatching {
                    VideoProcessor.inspectVideo(context, Uri.parse(nextItem.videoUri))
                }.getOrNull()

                if (meta == null) {
                    failedCount++
                    _uiState.update { st ->
                        st.copy(
                            batchQueueItems = st.batchQueueItems.map {
                                if (it.id == nextItem.id) {
                                    it.copy(
                                        status = com.example.model.BatchItemStatus.FAILED,
                                        statusText = "ဗီဒီယို ဖွင့်၍မရပါ",
                                        errorMessage = "Video metadata unreadable"
                                    )
                                } else it
                            }
                        )
                    }
                    continue
                }

                _uiState.update { it.copy(videoMeta = meta, exportResult = null, episodeParts = emptyList()) }
                runRecapPipelineInternal(meta = meta, resumeEntity = null)
                val jobRef = pipelineJob
                // Mirror live progress into the active batch item while this video renders.
                val progressMirror = launch {
                    while (jobRef != null && jobRef.isActive) {
                        val snap = _uiState.value
                        _uiState.update { st ->
                            st.copy(
                                batchQueueItems = st.batchQueueItems.map {
                                    if (it.id == nextItem.id) {
                                        it.copy(
                                            progress = snap.overallProgress.coerceIn(0f, 1f),
                                            statusText = snap.statusHeadline.take(36)
                                        )
                                    } else it
                                }
                            )
                        }
                        kotlinx.coroutines.delay(500L)
                    }
                }
                jobRef?.join()
                progressMirror.cancel()

                val finishedResult = _uiState.value.exportResult
                val succeeded = finishedResult != null && finishedResult.outputVideoPath.isNotBlank() && finishedResult.isValidated
                if (succeeded) {
                    completedCount++
                    _uiState.update { st ->
                        st.copy(
                            batchQueueItems = st.batchQueueItems.map {
                                if (it.id == nextItem.id) {
                                    it.copy(
                                        status = com.example.model.BatchItemStatus.COMPLETED,
                                        progress = 1f,
                                        statusText = "အပြီးသတ် ထုတ်လုပ်ပြီးပါပြီ",
                                        outputVideoPath = finishedResult?.outputVideoPath,
                                        jobId = lastPersistedJob?.jobId
                                    )
                                } else it
                            }
                        )
                    }
                } else {
                    failedCount++
                    val err = _uiState.value.pipelineError ?: _uiState.value.renderError ?: "မအောင်မြင်ပါ"
                    _uiState.update { st ->
                        st.copy(
                            batchQueueItems = st.batchQueueItems.map {
                                if (it.id == nextItem.id) {
                                    it.copy(
                                        status = com.example.model.BatchItemStatus.FAILED,
                                        statusText = err.take(40),
                                        errorMessage = err
                                    )
                                } else it
                            }
                        )
                    }
                }
            }

            _uiState.update {
                it.copy(
                    isBatchRunning = false,
                    userNotice = "Batch ပြီးစီးပါပြီ: အောင်မြင် $completedCount ခု / မအောင်မြင် $failedCount ခု"
                )
            }
            com.example.service.RenderForegroundService.stop(
                context = context,
                completionTitle = "Batch Queue ပြီးစီးပါပြီ",
                completionDetail = "အောင်မြင် $completedCount ခု • မအောင်မြင် $failedCount ခု"
            )
        }
    }

    fun openCompletedBatchItem(item: com.example.model.BatchQueueItem) {
        val jobId = item.jobId ?: return
        val matched = _allProjects.value.firstOrNull { it.jobId == jobId }
        if (matched != null) {
            openProject(matched)
        }
    }

    fun stopVoiceTestPlayback() {
        runCatching {
            voiceTestPlayer?.stop()
        }
        runCatching {
            voiceTestPlayer?.release()
        }
        voiceTestPlayer = null
        _uiState.update { st ->
            if (st.voiceTestState.isPlaying) {
                st.copy(voiceTestState = st.voiceTestState.copy(isPlaying = false))
            } else st
        }
    }

    fun retryVoiceTestWithAlternateEngine() {
        val nextEngine = _uiState.value.voiceTestState.retryEngine
            ?: _apiSettings.value.voiceEngine.alternateEngine()
        updateVoiceEngine(nextEngine)
        testVoiceEngineSample(overrideEngine = nextEngine)
    }

    fun testVoiceEngineSample(
        sampleText: String = "မင်္ဂလာပါ၊ NT Recap မြန်မာအသံ စမ်းသပ်နေပါတယ်။",
        overrideEngine: com.example.model.VoiceEngine? = null
    ) {
        stopVoiceTestPlayback()
        voiceTestJob?.cancel()
        val settings = if (overrideEngine != null) {
            _apiSettings.value.copy(voiceEngine = overrideEngine)
        } else {
            _apiSettings.value
        }
        val creds = settingsRepo.resolveBackendCredentials(settings)
        voiceTestJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    voiceTestState = VoiceTestState(
                        isTesting = true,
                        statusText = "${settings.voiceEngine.label} ဖြင့် အသံစမ်းသပ်နေသည်..."
                    )
                )
            }
            val outFile = File(context.cacheDir, "tts_preview_${System.currentTimeMillis()}.wav")
            val res = runCatching {
                voiceoverRouter.synthesizeSegment(
                    text = sampleText,
                    settings = settings,
                    huggingFaceToken = creds.huggingFaceToken,
                    baseUrlOverride = creds.naraBaseUrlOverride,
                    outputAudioFile = outFile
                )
            }
            res.fold(
                onSuccess = { outcome ->
                    val friendlyLabel = outcome.providerUsed.substringBefore(" (").trim()
                    val statusMsg = "အောင်မြင်ပါသည်: $friendlyLabel (${outcome.voiceIdUsed})"
                    _uiState.update {
                        it.copy(
                            voiceTestState = VoiceTestState(
                                isTesting = false,
                                isPlaying = true,
                                statusText = statusMsg,
                                isError = false
                            )
                        )
                    }
                    runCatching {
                        val player = android.media.MediaPlayer()
                        player.setDataSource(outFile.absolutePath)
                        player.setOnCompletionListener {
                            stopVoiceTestPlayback()
                            runCatching { outFile.delete() }
                        }
                        player.setOnErrorListener { _, _, _ ->
                            stopVoiceTestPlayback()
                            runCatching { outFile.delete() }
                            true
                        }
                        player.prepare()
                        voiceTestPlayer = player
                        player.start()
                    }.onFailure {
                        stopVoiceTestPlayback()
                        _uiState.update {
                            it.copy(
                                voiceTestState = VoiceTestState(
                                    statusText = "$statusMsg (ဖွင့်၍မရပါ)",
                                    isError = true
                                )
                            )
                        }
                    }
                },
                onFailure = { err ->
                    runCatching { if (outFile.exists()) outFile.delete() }
                    if (err is CancellationException) throw err
                    val failed = settings.voiceEngine
                    val alternate = failed.alternateEngine()
                    val reason = err.message ?: "အသံစမ်းသပ်၍ မရပါ။"
                    _uiState.update {
                        it.copy(
                            voiceTestState = VoiceTestState(
                                isTesting = false,
                                isPlaying = false,
                                statusText = "${failed.label} မအောင်မြင်ပါ - $reason\nRetry နှိပ်ပါက ${alternate.label} ဖြင့် ပြန်စမ်းပါမည်။",
                                isError = true,
                                failedEngine = failed,
                                retryEngine = alternate
                            )
                        )
                    }
                }
            )
        }
    }

    fun setPromoTone(tone: com.example.model.ContentTone) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(contentTone = tone)) }
        scheduleScriptDraftSave()
    }

    fun setPromoHookEnabled(enabled: Boolean) {
        _uiState.update {
            val cur = it.promoClipState
            val defaultHook = if (enabled && cur.hookTitleText.isBlank()) {
                cur.thumbnailCaption.ifBlank { "ဒီအချက်ကို သိထားပြီးပြီလား?" }
            } else cur.hookTitleText
            it.copy(promoClipState = cur.copy(hookTitleEnabled = enabled, hookTitleText = defaultHook))
        }
        scheduleScriptDraftSave()
    }

    fun setPromoHookText(text: String) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(hookTitleText = text)) }
        scheduleScriptDraftSave()
    }

    fun setPromoOutroEnabled(enabled: Boolean) {
        _uiState.update {
            val cur = it.promoClipState
            val defaultOutro = if (enabled && cur.outroCtaText.isBlank()) {
                "ကြိုက်နှစ်သက်ရင် Follow & Comment လုပ်ခဲ့ပါ!"
            } else cur.outroCtaText
            it.copy(promoClipState = cur.copy(outroCtaEnabled = enabled, outroCtaText = defaultOutro))
        }
        scheduleScriptDraftSave()
    }

    fun setPromoOutroText(text: String) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(outroCtaText = text)) }
        scheduleScriptDraftSave()
    }

    fun onCustomBgmPicked(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val bgmDir = File(context.cacheDir, "custom_bgm").apply { mkdirs() }
                var displayName = "Custom BGM"
                context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) displayName = cursor.getString(idx).orEmpty().ifBlank { displayName }
                    }
                }
                val ext = displayName.substringAfterLast('.', "mp3").take(6).ifBlank { "mp3" }
                val dest = File(bgmDir, "bgm_${System.currentTimeMillis()}.$ext")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                } ?: throw IllegalStateException("BGM အသံဖိုင် ဖတ်၍ မရပါ။")
                dest to displayName
            }.onSuccess { (file, name) ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(
                            customBgmPath = file.absolutePath,
                            customBgmName = name
                        ),
                        userNotice = "BGM သီချင်း ရွေးချယ်ပြီးပါပြီ: $name"
                    )
                }
                scheduleScriptDraftSave()
            }.onFailure { err ->
                _uiState.update { it.copy(userNotice = "BGM ဖိုင် မအောင်မြင်ပါ - ${err.message}") }
            }
        }
    }

    fun clearCustomBgm() {
        _uiState.value.promoClipState.customBgmPath?.let { path ->
            runCatching { File(path).delete() }
        }
        _uiState.update {
            it.copy(promoClipState = it.promoClipState.copy(customBgmPath = null, customBgmName = ""))
        }
        scheduleScriptDraftSave()
    }

    fun setCustomBgmVolume(volume: Float) {
        _uiState.update {
            it.copy(promoClipState = it.promoClipState.copy(customBgmVolume = volume.coerceIn(0f, 1f)))
        }
        scheduleScriptDraftSave()
    }

    fun saveStylePreset(name: String) {
        val cleanName = name.trim().ifBlank { return }
        val newPreset = com.example.model.StylePreset(
            id = "preset_${System.currentTimeMillis()}",
            name = cleanName.take(24),
            overlayConfig = _uiState.value.overlayConfig
        )
        val updated = (_uiState.value.stylePresets + newPreset).takeLast(12)
        _uiState.update { it.copy(stylePresets = updated, userNotice = "Style Preset '$cleanName' သိမ်းဆည်းပြီးပါပြီ") }
        viewModelScope.launch { runCatching { settingsRepo.saveStylePresets(updated) } }
    }

    fun applyStylePreset(preset: com.example.model.StylePreset) {
        val ov = preset.overlayConfig.copy(originalAudioMixLevel = 0f)
        _uiState.update {
            it.copy(
                overlayConfig = ov,
                userNotice = "Style Preset '${preset.name}' အသုံးပြုပြီးပါပြီ"
            )
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                settingsRepo.saveSubtitleConfig(ov.subtitleConfig)
                settingsRepo.saveBlurConfig(ov.blurConfig)
                settingsRepo.saveCopyrightSafeConfig(ov.copyrightSafeConfig)
                settingsRepo.saveVideoOutputOptions(ov.aspectRatioOption, ov.qualityOption)
                settingsRepo.saveWatermarkConfig(ov.watermarkConfig)
                settingsRepo.saveOriginalAudioMix(0f)
            }
        }
    }

    fun deleteStylePreset(id: String) {
        val updated = _uiState.value.stylePresets.filterNot { it.id == id }
        _uiState.update { it.copy(stylePresets = updated, userNotice = "Style Preset ဖျက်လိုက်ပါပြီ") }
        viewModelScope.launch { runCatching { settingsRepo.saveStylePresets(updated) } }
    }

    fun prepareCaptionedThumbnailFile(
        rawFramePath: String,
        caption: String,
        designConfig: com.example.model.ThumbnailDesignConfig = _uiState.value.thumbnailDesignConfig,
        onReady: (File?) -> Unit
    ) {
        if (rawFramePath.isBlank() || !File(rawFramePath).exists()) {
            onReady(null)
            return
        }
        viewModelScope.launch {
            val file = runCatching {
                val outDir = File(context.cacheDir, "shared_thumbs").apply { mkdirs() }
                val outFile = File(outDir, "NT_Share_Thumb_${System.currentTimeMillis()}.jpg")
                com.example.media.ThumbnailGenerator.renderFinalThumbnailWithCaption(
                    context = context,
                    rawBgFile = File(rawFramePath),
                    caption = caption,
                    fontFamily = _uiState.value.overlayConfig.subtitleConfig.fontFamily,
                    outFile = outFile,
                    designConfig = designConfig
                )
                outFile
            }.getOrNull()
            onReady(file)
        }
    }

    fun updatePromoTopic(text: String) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(topicPrompt = text)) }
        scheduleScriptDraftSave()
    }

    fun updatePromoScript(text: String) {
        _uiState.update {
            it.copy(
                promoClipState = it.promoClipState.copy(
                    scriptText = text,
                    voiceWavPath = null,
                    voiceDurationMs = 0L
                )
            )
        }
        scheduleScriptDraftSave()
    }

    fun generateAiPromoScript() {
        val topic = _uiState.value.promoClipState.topicPrompt.trim()
            .ifBlank { _uiState.value.promoClipState.scriptText.trim() }
        if (topic.isEmpty()) {
            _uiState.update { it.copy(userNotice = "AI Script ရေးပေးရန် အကြောင်းအရာအချို့ အရင် ရိုက်ထည့်ပေးပါ") }
            return
        }
        if (_uiState.value.promoClipState.isGeneratingScript) return

        val settings = apiSettings.value
        val creds = settingsRepo.resolveBackendCredentials(settings)
        if (creds.geminiKey.isBlank() && creds.groqPrimaryKey.isBlank()) {
            _uiState.update { it.copy(userNotice = "Settings ထဲတွင် ကိုယ်ပိုင် Gemini သို့မဟုတ် Groq API Key အရင်ထည့်ပေးပါ") }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    promoClipState = it.promoClipState.copy(
                        isGeneratingScript = true,
                        scriptStatusText = "AI မှ TikTok Trend Script ရေးသားနေသည်..."
                    )
                )
            }
            val result = runCatching {
                val activeTone = _uiState.value.promoClipState.contentTone
                runTranslationWithFallback(creds, settings.llmEngine) { isGemini, key ->
                    if (isGemini) {
                        apiClient.generateViralPromoScriptWithGemini(topic, key, activeTone)
                    } else {
                        apiClient.generateViralPromoScriptWithGroq(topic, key, activeTone)
                    }
                }
            }
            result.onSuccess { pack ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(
                            isGeneratingScript = false,
                            scriptText = pack.script,
                            thumbnailCaption = pack.thumbnailCaption,
                            postCaption = pack.postCaption,
                            hashtagsText = pack.hashtags.joinToString(" "),
                            voiceWavPath = null,
                            voiceDurationMs = 0L,
                            scriptStatusText = "TikTok Trend Script အဆင်သင့်ဖြစ်ပါပြီ (စိတ်ကြိုက်ပြင်နိုင်)"
                        ),
                        userNotice = "AI TikTok Script ရေးသားပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(
                            isGeneratingScript = false,
                            scriptStatusText = "AI Script မအောင်မြင်ပါ - ${err.message ?: "Error"}"
                        ),
                        userNotice = "AI Script မအောင်မြင်ပါ"
                    )
                }
            }
        }
    }

    fun fillDefaultTikTokPromoScript() {
        val sample = buildString {
            appendLine("Paid App တွေ မဝယ်နိုင်လို့ Movie Recap မလုပ်ဖြစ်သေးဘူးလား?")
            appendLine("NT Recap ကို Free ဖန်တီးပေးထားပါတယ်!")
            appendLine("မြန်မာလို သဘာဝကျကျ ဘာသာပြန်ပေးမယ်၊ မြန်မာအသံ ထည့်ပေးမယ်၊ မူရင်း Dialogue ဖျောက်ပြီး BGM နဲ့ SFX တွေပါ ပြန်ထည့်ပေးတယ်။")
            append("စမ်းသုံးချင်ရင် Comment မှာ Free လို့ ရေးခဲ့နော်!")
        }
        _uiState.update {
            it.copy(
                promoClipState = it.promoClipState.copy(
                    topicPrompt = "Paid App မဝယ်နိုင်သူများအတွက် NT Recap ကို Free သုံးနိုင်ကြောင်း ကြော်ညာ",
                    scriptText = sample,
                    thumbnailCaption = "Paid App မလိုဘဲ Free သုံးလို့ရပြီ!",
                    postCaption = "Paid App တွေ မဝယ်နိုင်လို့ Movie Recap မလုပ်ဖြစ်သေးရင် NT Recap ကို Free စမ်းသုံးကြည့်ပါ! အသံထွက်ရော စာတန်းရော အလိုအလျောက် ထုတ်ပေးတယ်။ ကြိုက်ရင် Comment မှာ Free လို့ ရေးခဲ့နော်!",
                    hashtagsText = "#Foryou #fyp #NTRecap #FreeAppMyanmar #MovieRecapMyanmar #MyanmarTikTok #ContentCreatorMyanmar",
                    voiceWavPath = null,
                    voiceDurationMs = 0L
                )
            )
        }
    }

    fun setPromoTransitionEffect(effect: com.example.model.ClipTransitionEffect) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(transitionEffect = effect)) }
    }

    fun setPromoAspectRatio(option: VideoAspectRatioOption) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(aspectRatioOption = option)) }
    }

    fun setPromoBurnCaptions(enabled: Boolean) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(burnScriptCaptions = enabled)) }
    }

    fun addPromoScreenshots(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val dir = File(context.cacheDir, "promo_screenshots").apply { mkdirs() }
            val copied = mutableListOf<String>()
            for (uri in uris) {
                runCatching {
                    val out = File(dir, "shot_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        out.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (out.exists() && out.length() > 100L) copied.add(out.absolutePath)
                }
            }
            if (copied.isNotEmpty()) {
                _uiState.update { state ->
                    val merged = (state.promoClipState.screenshotPaths + copied).take(12)
                    state.copy(
                        promoClipState = state.promoClipState.copy(
                            screenshotPaths = merged,
                            outputClipMp4Path = null,
                            savedClipGalleryUri = null,
                            clipRenderStatus = "Screenshot ${merged.size} ပုံ အသင့်ဖြစ်ပါပြီ"
                        )
                    )
                }
            }
        }
    }

    fun removePromoScreenshot(index: Int) {
        _uiState.update { state ->
            val current = state.promoClipState.screenshotPaths
            if (index !in current.indices) return@update state
            val removed = current[index]
            runCatching { File(removed).delete() }
            val updated = current.toMutableList().apply { removeAt(index) }
            state.copy(
                promoClipState = state.promoClipState.copy(
                    screenshotPaths = updated,
                    outputClipMp4Path = null,
                    savedClipGalleryUri = null
                )
            )
        }
    }

    fun movePromoScreenshot(fromIndex: Int, toIndex: Int) {
        _uiState.update { state ->
            val list = state.promoClipState.screenshotPaths.toMutableList()
            if (fromIndex !in list.indices || toIndex !in list.indices || fromIndex == toIndex) return@update state
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            state.copy(
                promoClipState = state.promoClipState.copy(
                    screenshotPaths = list,
                    outputClipMp4Path = null,
                    savedClipGalleryUri = null
                )
            )
        }
    }

    fun generatePromoVoiceover() {
        val script = _uiState.value.promoClipState.scriptText.trim()
        if (script.isEmpty()) {
            _uiState.update { it.copy(userNotice = "Script စာသား အရင် ရိုက်ထည့်ပေးပါ") }
            return
        }
        if (_uiState.value.promoClipState.isGeneratingVoice) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    promoClipState = it.promoClipState.copy(
                        isGeneratingVoice = true,
                        voiceStatusText = "မြန်မာအသံ စတင်ထုတ်နေသည်...",
                        savedWavPathLabel = null
                    )
                )
            }
            val settings = apiSettings.value
            val creds = settingsRepo.resolveBackendCredentials(settings)
            val result = runCatching {
                val workDir = File(context.cacheDir, "promo_tts_${System.currentTimeMillis()}").apply { mkdirs() }
                val chunks = com.example.media.PromoClipRenderer.splitScriptForTts(script, maxCharsPerChunk = 135)
                if (chunks.isEmpty()) throw IllegalStateException("Script စာသား ဗလာဖြစ်နေပါသည်။")

                val sampleRate = 44100
                val pauseSamples = (sampleRate * 0.22).toInt()
                val collectedPcm = mutableListOf<ShortArray>()
                try {
                    chunks.forEachIndexed { idx, line ->
                        _uiState.update {
                            it.copy(
                                promoClipState = it.promoClipState.copy(
                                    voiceStatusText = "အသံထုတ်နေသည် (${idx + 1}/${chunks.size})..."
                                )
                            )
                        }
                        val chunkFile = File(workDir, "chunk_$idx.wav")
                        voiceoverRouter.synthesizeSegment(
                            text = line,
                            settings = settings,
                            huggingFaceToken = creds.huggingFaceToken,
                            baseUrlOverride = creds.naraBaseUrlOverride,
                            outputAudioFile = chunkFile
                        )
                        val pcm = VideoProcessor.decodeWavFileToMonoPcm(chunkFile, targetSampleRate = sampleRate)
                            ?: VideoProcessor.decodeAudioTrackToMonoPcm(null, null, chunkFile.absolutePath, sampleRate)
                        if (pcm != null && pcm.isNotEmpty()) {
                            val cleaned = VoiceAudioCleaner.cleanSpeech(pcm, sampleRate)
                            collectedPcm.add(VideoProcessor.normalizeLoudness(cleaned))
                        }
                    }
                    if (collectedPcm.isEmpty()) throw IllegalStateException("အသံဖိုင် ထုတ်လုပ်၍ မရပါ။")

                    val totalLen = collectedPcm.sumOf { it.size } + (collectedPcm.size - 1).coerceAtLeast(0) * pauseSamples
                    val merged = ShortArray(totalLen)
                    var cursor = 0
                    collectedPcm.forEachIndexed { idx, part ->
                        System.arraycopy(part, 0, merged, cursor, part.size)
                        cursor += part.size
                        if (idx < collectedPcm.lastIndex) cursor += pauseSamples
                    }

                    val outDir = File(context.cacheDir, "promo_outputs").apply { mkdirs() }
                    val outWav = File(outDir, "NT_Promo_Voice_${System.currentTimeMillis()}.wav")
                    VideoProcessor.writeMonoPcmToWav(outWav, merged, sampleRate = sampleRate)
                    val durationMs = (merged.size.toLong() * 1000L) / sampleRate.toLong()
                    outWav.absolutePath to durationMs
                } finally {
                    runCatching { workDir.deleteRecursively() }
                }
            }

            result.onSuccess { (path, durationMs) ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(
                            isGeneratingVoice = false,
                            voiceWavPath = path,
                            voiceDurationMs = durationMs,
                            voiceStatusText = "မြန်မာအသံ အဆင်သင့်ဖြစ်ပါပြီ (${settings.activeVoiceLabel()})",
                            outputClipMp4Path = null,
                            savedClipGalleryUri = null
                        ),
                        userNotice = "Promo မြန်မာအသံ ထုတ်လုပ်ပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(
                            isGeneratingVoice = false,
                            voiceStatusText = "အသံထုတ်မှု မအောင်မြင်ပါ - ${err.message ?: "Error"}"
                        ),
                        userNotice = "အသံထုတ်မှု မအောင်မြင်ပါ"
                    )
                }
            }
        }
    }

    fun savePromoVoiceoverToDevice() {
        val wavPath = _uiState.value.promoClipState.voiceWavPath ?: return
        viewModelScope.launch {
            runCatching {
                com.example.media.PromoClipRenderer.saveAudioWavToDevice(
                    context = context,
                    wavFile = File(wavPath),
                    displayName = "NT_Promo_Voice_${System.currentTimeMillis()}.wav"
                )
            }.onSuccess { label ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(savedWavPathLabel = label),
                        userNotice = "အသံဖိုင်ကို ဖုန်းထဲသို့ သိမ်းဆည်းပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(userNotice = "အသံဖိုင် သိမ်းဆည်းမှု မအောင်မြင်ပါ") }
            }
        }
    }

    fun setPromoSourceMode(mode: com.example.model.PromoSourceMode) {
        _uiState.update {
            it.copy(
                promoClipState = it.promoClipState.copy(
                    sourceMode = mode,
                    outputClipMp4Path = null,
                    savedClipGalleryUri = null
                )
            )
        }
    }

    fun setPromoSyncMode(mode: com.example.model.RecordingSyncMode) {
        _uiState.update {
            it.copy(
                promoClipState = it.promoClipState.copy(
                    recordingSyncMode = mode,
                    outputClipMp4Path = null,
                    savedClipGalleryUri = null
                )
            )
        }
    }

    fun onPromoRecordingPicked(uri: Uri) {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                VideoProcessor.inspectVideo(context, uri)
            }.onSuccess { meta ->
                _uiState.update { state ->
                    state.copy(
                        promoClipState = state.promoClipState.copy(
                            sourceMode = com.example.model.PromoSourceMode.RECORDING_VIDEO,
                            recordingVideoMeta = meta,
                            outputClipMp4Path = null,
                            savedClipGalleryUri = null,
                            clipRenderStatus = "Recording Video အဆင်သင့်ဖြစ်ပါပြီ (${formatMs(meta.durationMs)} • ${meta.effectiveWidth}×${meta.effectiveHeight})"
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(userNotice = "Recording Video ဖတ်၍ မရပါ - ${err.message}")
                }
            }
        }
    }

    fun clearPromoRecording() {
        _uiState.update {
            it.copy(
                promoClipState = it.promoClipState.copy(
                    recordingVideoMeta = null,
                    outputClipMp4Path = null,
                    savedClipGalleryUri = null,
                    clipRenderStatus = ""
                )
            )
        }
    }

    private suspend fun synthesizePromoVoiceInternal(script: String): Pair<String, Long> {
        val settings = apiSettings.value
        val creds = settingsRepo.resolveBackendCredentials(settings)
        val workDir = File(context.cacheDir, "promo_tts_${System.currentTimeMillis()}").apply { mkdirs() }
        val chunks = com.example.media.PromoClipRenderer.splitScriptForTts(script, maxCharsPerChunk = 135)
        if (chunks.isEmpty()) throw IllegalStateException("Script စာသား ဗလာဖြစ်နေပါသည်။")
        val sampleRate = 44100
        val pauseSamples = (sampleRate * 0.22).toInt()
        val collectedPcm = mutableListOf<ShortArray>()
        try {
            chunks.forEachIndexed { idx, line ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(
                            voiceStatusText = "အသံထုတ်နေသည် (${idx + 1}/${chunks.size})..."
                        )
                    )
                }
                val chunkFile = File(workDir, "chunk_$idx.wav")
                voiceoverRouter.synthesizeSegment(
                    text = line,
                    settings = settings,
                    huggingFaceToken = creds.huggingFaceToken,
                    baseUrlOverride = creds.naraBaseUrlOverride,
                    outputAudioFile = chunkFile
                )
                val pcm = VideoProcessor.decodeWavFileToMonoPcm(chunkFile, targetSampleRate = sampleRate)
                    ?: VideoProcessor.decodeAudioTrackToMonoPcm(null, null, chunkFile.absolutePath, sampleRate)
                if (pcm != null && pcm.isNotEmpty()) {
                    val cleaned = VoiceAudioCleaner.cleanSpeech(pcm, sampleRate)
                    collectedPcm.add(VideoProcessor.normalizeLoudness(cleaned))
                }
            }
            if (collectedPcm.isEmpty()) throw IllegalStateException("အသံဖိုင် ထုတ်လုပ်၍ မရပါ။")
            val totalLen = collectedPcm.sumOf { it.size } + (collectedPcm.size - 1).coerceAtLeast(0) * pauseSamples
            val merged = ShortArray(totalLen)
            var cursor = 0
            collectedPcm.forEachIndexed { idx, part ->
                System.arraycopy(part, 0, merged, cursor, part.size)
                cursor += part.size
                if (idx < collectedPcm.lastIndex) cursor += pauseSamples
            }
            val outDir = File(context.cacheDir, "promo_outputs").apply { mkdirs() }
            val outWav = File(outDir, "NT_Promo_Voice_${System.currentTimeMillis()}.wav")
            VideoProcessor.writeMonoPcmToWav(outWav, merged, sampleRate = sampleRate)
            val durationMs = (merged.size.toLong() * 1000L) / sampleRate.toLong()
            return outWav.absolutePath to durationMs
        } finally {
            runCatching { workDir.deleteRecursively() }
        }
    }

    fun validatePromoBeforeRender(): String? {
        val promo = _uiState.value.promoClipState
        return if (promo.sourceMode == com.example.model.PromoSourceMode.RECORDING_VIDEO) {
            if (promo.recordingVideoMeta == null) "Screen Recording Video အရင် Upload တင်ပေးပါ" else null
        } else {
            if (promo.screenshotPaths.isEmpty()) "Screenshot ပုံ အနည်းဆုံး ၁ ပုံ ရွေးချယ်ပေးပါ" else null
        }
    }

    fun consumeScriptResultNavigation() {
        _uiState.update {
            it.copy(promoClipState = it.promoClipState.copy(shouldNavigateToScriptResult = false))
        }
    }

    private fun updateScriptStep(
        type: com.example.model.ScriptPipelineStepType,
        status: PipelineStepStatus,
        detail: String? = null,
        overallProgress: Float? = null,
        renderStatus: String? = null
    ) {
        _uiState.update { state ->
            val updatedSteps = state.promoClipState.scriptPipelineSteps.map { step ->
                if (step.type == type) {
                    step.copy(status = status, detail = detail ?: step.detail)
                } else step
            }
            state.copy(
                promoClipState = state.promoClipState.copy(
                    scriptPipelineSteps = updatedSteps,
                    clipRenderProgress = overallProgress ?: state.promoClipState.clipRenderProgress,
                    clipRenderStatus = renderStatus ?: state.promoClipState.clipRenderStatus
                )
            )
        }
    }

    private fun markActiveScriptStepFailed(errorMessage: String) {
        _uiState.update { state ->
            val steps = state.promoClipState.scriptPipelineSteps
            val failedIdx = steps.indexOfFirst { it.status == PipelineStepStatus.IN_PROGRESS }
                .takeIf { it >= 0 }
                ?: steps.indexOfFirst { it.status == PipelineStepStatus.PENDING }.takeIf { it >= 0 }
                ?: steps.lastIndex
            val updatedSteps = steps.mapIndexed { idx, step ->
                if (idx == failedIdx) step.copy(status = PipelineStepStatus.FAILED, detail = errorMessage)
                else step
            }
            state.copy(
                promoClipState = state.promoClipState.copy(
                    isRenderingClip = false,
                    isGeneratingThumbnail = false,
                    scriptPipelineSteps = updatedSteps,
                    scriptPipelineError = errorMessage,
                    clipRenderStatus = "လုပ်ဆောင်မှု မအောင်မြင်ပါ - $errorMessage",
                    shouldNavigateToScriptResult = false
                ),
                userNotice = "Clip Video ထုတ်လုပ်မှု မအောင်မြင်ပါ"
            )
        }
    }

    fun renderPromoClipVideo() {
        val promo = _uiState.value.promoClipState
        if (promo.isRenderingClip) return

        val validationError = validatePromoBeforeRender()
        if (validationError != null) {
            _uiState.update { it.copy(userNotice = validationError) }
            return
        }

        val initialSteps = com.example.model.defaultScriptPipelineSteps()
        _uiState.update {
            it.copy(
                promoClipState = it.promoClipState.copy(
                    isRenderingClip = true,
                    clipRenderProgress = 0.04f,
                    clipRenderStatus = "စတင်ပြင်ဆင်နေသည်...",
                    outputClipMp4Path = null,
                    savedClipGalleryUri = null,
                    thumbnailCandidatePaths = emptyList(),
                    thumbnailRawFramePath = "",
                    savedThumbnailUri = null,
                    scriptPipelineSteps = initialSteps,
                    scriptPipelineError = null,
                    shouldNavigateToScriptResult = false
                )
            )
        }

        viewModelScope.launch {
            com.example.service.RenderForegroundService.startOrUpdate(
                context = context,
                title = "Script Video Render",
                detail = "Clip Video ပြင်ဆင်နေသည်...",
                progressFraction = 0.04f,
                force = true
            )
            val result = runCatching {
                val activeHookText = if (promo.hookTitleEnabled) promo.hookTitleText.trim() else ""
                val activeOutroText = if (promo.outroCtaEnabled) promo.outroCtaText.trim() else ""
                // Step 1: Prepare & verify source
                updateScriptStep(
                    type = com.example.model.ScriptPipelineStepType.PREPARE_SOURCE,
                    status = PipelineStepStatus.IN_PROGRESS,
                    detail = if (promo.sourceMode == com.example.model.PromoSourceMode.RECORDING_VIDEO) {
                        "Recording Video (${promo.recordingVideoMeta?.displayName.orEmpty()}) စစ်ဆေးနေသည်..."
                    } else {
                        "Screenshot ${promo.screenshotPaths.size} ပုံနှင့် Script စစ်ဆေးနေသည်..."
                    },
                    overallProgress = 0.06f,
                    renderStatus = "Source စစ်ဆေးနေသည်..."
                )
                val sourceSummary = if (promo.sourceMode == com.example.model.PromoSourceMode.RECORDING_VIDEO) {
                    val m = requireNotNull(promo.recordingVideoMeta)
                    "ပြီးစီးပါပြီ • ${formatMs(m.durationMs)} • ${m.effectiveWidth}×${m.effectiveHeight}"
                } else {
                    "ပြီးစီးပါပြီ • Screenshot ${promo.screenshotPaths.size} ပုံ"
                }
                updateScriptStep(
                    type = com.example.model.ScriptPipelineStepType.PREPARE_SOURCE,
                    status = PipelineStepStatus.COMPLETED,
                    detail = sourceSummary,
                    overallProgress = 0.14f
                )

                // Step 2: Voiceover preparation (auto-synthesize via Nara Mini v1 if missing)
                updateScriptStep(
                    type = com.example.model.ScriptPipelineStepType.VOICEOVER,
                    status = PipelineStepStatus.IN_PROGRESS,
                    detail = "မြန်မာအသံ စစ်ဆေးနေသည်...",
                    overallProgress = 0.18f,
                    renderStatus = "မြန်မာအသံ ပြင်ဆင်နေသည်..."
                )
                com.example.service.RenderForegroundService.startOrUpdate(
                    context, "Script Video Render", "မြန်မာအသံ ပြင်ဆင်နေသည်...", 0.18f
                )
                var activeWavPath = promo.voiceWavPath?.takeIf { File(it).exists() }
                var activeVoiceDurMs = promo.voiceDurationMs
                if (activeWavPath == null && promo.scriptText.isNotBlank()) {
                    updateScriptStep(
                        type = com.example.model.ScriptPipelineStepType.VOICEOVER,
                        status = PipelineStepStatus.IN_PROGRESS,
                        detail = "မြန်မာအသံ အလိုအလျောက် ထုတ်နေသည်...",
                        overallProgress = 0.22f,
                        renderStatus = "မြန်မာအသံ ထုတ်နေသည်..."
                    )
                    val (genPath, genDur) = synthesizePromoVoiceInternal(promo.scriptText)
                    activeWavPath = genPath
                    activeVoiceDurMs = genDur
                    _uiState.update {
                        it.copy(
                            promoClipState = it.promoClipState.copy(
                                voiceWavPath = genPath,
                                voiceDurationMs = genDur,
                                voiceStatusText = "မြန်မာအသံ အဆင်သင့်ဖြစ်ပါပြီ"
                            )
                        )
                    }
                }
                updateScriptStep(
                    type = com.example.model.ScriptPipelineStepType.VOICEOVER,
                    status = PipelineStepStatus.COMPLETED,
                    detail = if (activeWavPath != null) {
                        "ပြီးစီးပါပြီ • မြန်မာအသံ (${formatMs(activeVoiceDurMs)})"
                    } else {
                        "ပြီးစီးပါပြီ • အသံမပါဘဲ ဗီဒီယိုထုတ်မည်"
                    },
                    overallProgress = 0.34f
                )

                val outDir = File(context.cacheDir, "promo_outputs").apply { mkdirs() }
                val finalMp4Path: String
                val finalDurationMs: Long
                val finalRenderSummary: String

                if (promo.sourceMode == com.example.model.PromoSourceMode.RECORDING_VIDEO) {
                    val recMeta = requireNotNull(promo.recordingVideoMeta)
                    // Step 3: Timing Sync
                    updateScriptStep(
                        type = com.example.model.ScriptPipelineStepType.TIMING_SYNC,
                        status = PipelineStepStatus.IN_PROGRESS,
                        detail = "မြန်မာအသံနှင့် Recording Video အချိန်ကိုက် တွက်ချက်နေသည်...",
                        overallProgress = 0.38f,
                        renderStatus = "အချိန်ကိုက် ညှိနှိုင်းနေသည်..."
                    )
                    val sampleRate = 44100
                    val voicePcm = activeWavPath
                        ?.let { VideoProcessor.decodeWavFileToMonoPcm(File(it), targetSampleRate = sampleRate) }
                    val voiceDurationMs = if (voicePcm != null && voicePcm.isNotEmpty()) {
                        (voicePcm.size.toLong() * 1000L) / sampleRate.toLong()
                    } else 0L
                    val chunks = com.example.media.PromoClipRenderer.splitScriptForTts(promo.scriptText, 72)
                    val syncPlan = com.example.media.PromoClipRenderer.buildRecordingSyncPlan(
                        videoDurationMs = recMeta.durationMs,
                        voiceDurationMs = voiceDurationMs,
                        scriptChunks = chunks,
                        syncMode = promo.recordingSyncMode
                    )
                    val targetSamples = ((syncPlan.totalOutputDurationMs * sampleRate) / 1000L).toInt().coerceAtLeast(sampleRate)
                    val customBgmPcm = com.example.media.PromoClipRenderer.decodeCustomBgmPcm(context, promo.customBgmPath, sampleRate)
                    val finalPcm = com.example.media.PromoClipRenderer.mixVoiceWithCustomBgm(
                        voicePcm = voicePcm,
                        rawBgmPcm = customBgmPcm,
                        targetSamples = targetSamples,
                        bgmVolume = promo.customBgmVolume,
                        sampleRate = sampleRate
                    )
                    val cues = if (promo.burnScriptCaptions) syncPlan.remappedCues else emptyList()
                    val syncSummary = com.example.media.PromoClipRenderer.describeRecordingSyncPlan(syncPlan, recMeta.durationMs)
                    updateScriptStep(
                        type = com.example.model.ScriptPipelineStepType.TIMING_SYNC,
                        status = PipelineStepStatus.COMPLETED,
                        detail = "ပြီးစီးပါပြီ • $syncSummary",
                        overallProgress = 0.44f
                    )

                    // Step 4: Render MP4
                    updateScriptStep(
                        type = com.example.model.ScriptPipelineStepType.RENDER_VIDEO,
                        status = PipelineStepStatus.IN_PROGRESS,
                        detail = "MP4 Encoding စတင်နေသည်...",
                        overallProgress = 0.46f,
                        renderStatus = "$syncSummary • MP4 ထုတ်နေသည်..."
                    )
                    val outMp4 = File(outDir, "NT_Promo_Synced_${System.currentTimeMillis()}.mp4")
                    val overlaySnap = _uiState.value.overlayConfig
                    GlVideoRenderer.renderFullLengthRecapMp4(
                        context = context,
                        videoMeta = recMeta,
                        subtitleCues = cues,
                        timelinePcm = finalPcm,
                        subtitleConfig = overlaySnap.subtitleConfig.copy(
                            enabled = promo.burnScriptCaptions && cues.isNotEmpty()
                        ),
                        blurConfig = overlaySnap.blurConfig.copy(enabled = false),
                        watermarkConfig = overlaySnap.watermarkConfig,
                        aspectRatioOption = promo.aspectRatioOption,
                        qualityOption = VideoQualityOption.HD_720P,
                        outMp4File = outMp4,
                        compactedPlan = syncPlan,
                        preCompactedAudio = true,
                        hookTitleText = activeHookText,
                        outroCtaText = activeOutroText
                    ) { _, prog, msg ->
                        val mappedProg = 0.46f + (prog.coerceIn(0f, 1f) * 0.38f)
                        com.example.service.RenderForegroundService.startOrUpdate(
                            context, "Script Video Render", msg, mappedProg
                        )
                        updateScriptStep(
                            type = com.example.model.ScriptPipelineStepType.RENDER_VIDEO,
                            status = PipelineStepStatus.IN_PROGRESS,
                            detail = msg,
                            overallProgress = mappedProg,
                            renderStatus = "$syncSummary • $msg"
                        )
                    }
                    finalMp4Path = outMp4.absolutePath
                    finalDurationMs = computeExpectedOutputDurationMs(
                        contentDurationMs = syncPlan.totalOutputDurationMs,
                        overlay = overlaySnap,
                        cues = cues
                    )
                    finalRenderSummary = "အချိန်ကိုက် Clip MP4 ပြီးပါပြီ ($syncSummary)"
                } else {
                    // Step 3: Timing Sync for Screenshots slideshow
                    updateScriptStep(
                        type = com.example.model.ScriptPipelineStepType.TIMING_SYNC,
                        status = PipelineStepStatus.IN_PROGRESS,
                        detail = "Screenshot ${promo.screenshotPaths.size} ပုံနှင့် စာတန်း Timing ချိန်ညှိနေသည်...",
                        overallProgress = 0.38f,
                        renderStatus = "Screenshot Timing ချိန်ညှိနေသည်..."
                    )
                    val targetDurLabel = if (activeVoiceDurMs > 0L) formatMs(activeVoiceDurMs) else formatMs(promo.screenshotPaths.size * 3000L)
                    updateScriptStep(
                        type = com.example.model.ScriptPipelineStepType.TIMING_SYNC,
                        status = PipelineStepStatus.COMPLETED,
                        detail = "ပြီးစီးပါပြီ • ${promo.screenshotPaths.size} ပုံ • ${promo.transitionEffect.shortLabel} ($targetDurLabel)",
                        overallProgress = 0.44f
                    )

                    // Step 4: Render Screenshots MP4
                    updateScriptStep(
                        type = com.example.model.ScriptPipelineStepType.RENDER_VIDEO,
                        status = PipelineStepStatus.IN_PROGRESS,
                        detail = "MP4 Encoding စတင်နေသည်...",
                        overallProgress = 0.46f,
                        renderStatus = "Clip Video MP4 ထုတ်နေသည်..."
                    )
                    val outMp4 = File(outDir, "NT_Promo_Clip_${System.currentTimeMillis()}.mp4")
                    val durationMs = com.example.media.PromoClipRenderer.renderPromoClipMp4(
                        context = context,
                        screenshotPaths = promo.screenshotPaths,
                        voiceWavPath = activeWavPath,
                        scriptText = promo.scriptText,
                        transitionEffect = promo.transitionEffect,
                        aspectRatioOption = promo.aspectRatioOption,
                        burnCaptions = promo.burnScriptCaptions,
                        outMp4File = outMp4,
                        customBgmPath = promo.customBgmPath,
                        customBgmVolume = promo.customBgmVolume,
                        hookTitleText = activeHookText,
                        outroCtaText = activeOutroText
                    ) { prog, msg ->
                        val mappedProg = 0.46f + (prog.coerceIn(0f, 1f) * 0.38f)
                        com.example.service.RenderForegroundService.startOrUpdate(
                            context, "Script Video Render", msg, mappedProg
                        )
                        updateScriptStep(
                            type = com.example.model.ScriptPipelineStepType.RENDER_VIDEO,
                            status = PipelineStepStatus.IN_PROGRESS,
                            detail = msg,
                            overallProgress = mappedProg,
                            renderStatus = msg
                        )
                    }
                    finalMp4Path = outMp4.absolutePath
                    finalDurationMs = durationMs
                    finalRenderSummary = "Clip Video MP4 ထုတ်လုပ်ပြီးပါပြီ (${formatMs(durationMs)})"
                }

                updateScriptStep(
                    type = com.example.model.ScriptPipelineStepType.RENDER_VIDEO,
                    status = PipelineStepStatus.COMPLETED,
                    detail = "ပြီးစီးပါပြီ • MP4 (${formatMs(finalDurationMs)})",
                    overallProgress = 0.86f
                )

                // Store output MP4 immediately before Step 5 so assets & result screen always have valid file
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(
                            outputClipMp4Path = finalMp4Path,
                            outputClipDurationMs = finalDurationMs
                        )
                    )
                }

                // Step 5: Generate 9:16 TikTok Thumbnail candidates + Caption + Hashtags
                updateScriptStep(
                    type = com.example.model.ScriptPipelineStepType.GENERATE_ASSETS,
                    status = PipelineStepStatus.IN_PROGRESS,
                    detail = "9:16 Cover ပုံ 4 ပုံ၊ ခေါင်းစဉ်နှင့် Hashtags ပြင်ဆင်နေသည်...",
                    overallProgress = 0.90f,
                    renderStatus = "Thumbnail & Hashtags ပြင်ဆင်နေသည်..."
                )
                val thumbCount = generatePromoThumbnailAndHashtagsInternal(finalMp4Path, finalDurationMs)
                updateScriptStep(
                    type = com.example.model.ScriptPipelineStepType.GENERATE_ASSETS,
                    status = PipelineStepStatus.COMPLETED,
                    detail = "ပြီးစီးပါပြီ • Thumbnail $thumbCount ပုံနှင့် Hashtags အဆင်သင့်",
                    overallProgress = 1.0f,
                    renderStatus = finalRenderSummary
                )

                // Save completed Script Video into Projects history (Room)
                val latestPromo = _uiState.value.promoClipState
                val mp4FileObj = File(finalMp4Path)
                val metaJson = org.json.JSONObject().apply {
                    put("caption", latestPromo.thumbnailCaption)
                    put("postCaption", latestPromo.postCaption)
                    put("hashtags", latestPromo.hashtagsText)
                    put("rawFrame", latestPromo.thumbnailRawFramePath)
                    put("candidates", org.json.JSONArray(latestPromo.thumbnailCandidatePaths))
                }.toString()
                val titleSlug = latestPromo.thumbnailCaption.ifBlank { latestPromo.topicPrompt }
                    .trim().take(28).ifBlank { "Script Clip" }
                val (outW, outH) = com.example.media.PromoClipRenderer.resolveClipDimensions(promo.aspectRatioOption)
                runCatching {
                    jobRepo.saveJob(
                        RecapJobEntity(
                            jobId = "script_${System.currentTimeMillis()}",
                            projectTitle = "[Script] $titleSlug",
                            videoUriString = Uri.fromFile(mp4FileObj).toString(),
                            videoDisplayName = mp4FileObj.name,
                            videoDurationMs = finalDurationMs,
                            videoWidth = outW,
                            videoHeight = outH,
                            videoRotation = 0,
                            currentStageOrdinal = PipelineStepType.entries.lastIndex,
                            completedStagesMask = (1 shl PipelineStepType.entries.size) - 1,
                            progressFraction = 1.0f,
                            statusHeadline = "Script Video ပြီးစီးပါပြီ",
                            isRunning = false,
                            isCompleted = true,
                            aspectRatioName = promo.aspectRatioOption.name,
                            qualityName = VideoQualityOption.HD_720P.name,
                            outputVideoPath = finalMp4Path,
                            outputWidth = outW,
                            outputHeight = outH,
                            outputFileSizeBytes = mp4FileObj.length(),
                            outputDurationMs = finalDurationMs,
                            isValidated = true,
                            validationSummary = metaJson
                        )
                    )
                }

                finalDurationMs to finalRenderSummary
            }

            result.onSuccess { (_, summary) ->
                com.example.service.RenderForegroundService.stop(
                    context = context,
                    completionTitle = "Script Video ပြီးပါပြီ!",
                    completionDetail = summary
                )
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(
                            isRenderingClip = false,
                            clipRenderProgress = 1f,
                            clipRenderStatus = summary,
                            scriptPipelineError = null,
                            shouldNavigateToScriptResult = true
                        ),
                        userNotice = "Clip Video, Thumbnail နှင့် Hashtags အားလုံး ပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                com.example.service.RenderForegroundService.stop(context)
                markActiveScriptStepFailed(err.message ?: "Error")
            }
        }
    }

    fun generatePromoThumbnailAndHashtags(
        mp4Path: String? = _uiState.value.promoClipState.outputClipMp4Path,
        durationMs: Long = _uiState.value.promoClipState.outputClipDurationMs
    ) {
        if (mp4Path.isNullOrBlank() || !File(mp4Path).exists()) return
        if (_uiState.value.promoClipState.isGeneratingThumbnail) return

        viewModelScope.launch {
            generatePromoThumbnailAndHashtagsInternal(mp4Path, durationMs)
        }
    }

    private suspend fun generatePromoThumbnailAndHashtagsInternal(
        mp4Path: String,
        durationMs: Long
    ): Int {
        _uiState.update {
            it.copy(promoClipState = it.promoClipState.copy(isGeneratingThumbnail = true, savedThumbnailUri = null))
        }
        val currentPromo = _uiState.value.promoClipState
        val safeDur = durationMs.coerceAtLeast(2_000L)
        val topicHint = currentPromo.topicPrompt.ifBlank { currentPromo.scriptText }.trim()

        // Fill caption, post caption & hashtags automatically via AI if missing
        var caption = currentPromo.thumbnailCaption.trim()
        var postCaption = currentPromo.postCaption.trim()
        var hashtagsText = currentPromo.hashtagsText.trim()
        if ((caption.isBlank() || postCaption.isBlank() || hashtagsText.isBlank()) && topicHint.isNotBlank()) {
            val settings = apiSettings.value
            val creds = settingsRepo.resolveBackendCredentials(settings)
            val aiPack = runCatching {
                when {
                    creds.geminiKey.isNotBlank() -> apiClient.generateViralPromoScriptWithGemini(topicHint, creds.geminiKey)
                    creds.groqPrimaryKey.isNotBlank() -> apiClient.generateViralPromoScriptWithGroq(topicHint, creds.groqPrimaryKey)
                    else -> null
                }
            }.getOrNull()
            if (caption.isBlank()) {
                caption = aiPack?.thumbnailCaption ?: topicHint.take(28).ifBlank { "ဒီ App ကို Free သုံးလို့ရပြီ!" }
            }
            if (postCaption.isBlank()) {
                postCaption = aiPack?.postCaption?.takeIf { it.isNotBlank() }
                    ?: "$caption\nအဆုံးထိ ကြည့်ပြီး ဘယ်လိုထင်လဲ Comment မှာ ပြောခဲ့ပါဦးနော်!"
            }
            if (hashtagsText.isBlank()) {
                val tags = aiPack?.hashtags ?: com.example.media.ThumbnailGenerator.normalizeHashtags(
                    listOf("#Foryou", "#fyp", "#NTRecap", "#MyanmarTikTok", "#FreeAppMyanmar", "#ContentCreatorMyanmar")
                )
                hashtagsText = tags.joinToString(" ")
            }
        }

        // Extract 4 crisp 9:16 TikTok cover candidates spread across the rendered MP4
        val stamps = listOf(0.10, 0.35, 0.62, 0.85).map { (safeDur * it).toLong().coerceIn(0L, safeDur) }
        val thumbDir = File(context.cacheDir, "promo_thumbs").apply { mkdirs() }
        val candidates = mutableListOf<String>()
        val batchId = System.currentTimeMillis()
        stamps.forEachIndexed { idx, ts ->
            val outFile = File(thumbDir, "promo_thumb_${batchId}_$idx.jpg")
            runCatching {
                com.example.media.ThumbnailGenerator.extractBestRawFrame(
                    context = context,
                    preferredMp4Path = mp4Path,
                    fallbackVideoUri = null,
                    timestampMs = ts,
                    outFile = outFile
                )
                if (outFile.exists() && outFile.length() > 500L) candidates.add(outFile.absolutePath)
            }
        }

        _uiState.update {
            it.copy(
                promoClipState = it.promoClipState.copy(
                    isGeneratingThumbnail = false,
                    thumbnailCaption = caption,
                    postCaption = postCaption,
                    hashtagsText = hashtagsText,
                    thumbnailCandidatePaths = candidates,
                    thumbnailRawFramePath = candidates.firstOrNull().orEmpty()
                )
            )
        }
        return candidates.size
    }

    fun selectPromoThumbnailCandidate(path: String) {
        _uiState.update {
            it.copy(
                promoClipState = it.promoClipState.copy(
                    thumbnailRawFramePath = path,
                    savedThumbnailUri = null
                )
            )
        }
    }

    fun updatePromoThumbnailDesignConfig(config: com.example.model.ThumbnailDesignConfig) {
        _uiState.update {
            it.copy(
                thumbnailDesignConfig = config,
                promoClipState = it.promoClipState.copy(
                    thumbnailDesignConfig = config,
                    savedThumbnailUri = null
                )
            )
        }
        viewModelScope.launch { runCatching { settingsRepo.saveThumbnailDesignConfig(config) } }
    }

    fun updatePromoThumbnailCaption(text: String) {
        _uiState.update {
            it.copy(promoClipState = it.promoClipState.copy(thumbnailCaption = text, savedThumbnailUri = null))
        }
        scheduleScriptDraftSave()
    }

    fun updatePromoPostCaption(text: String) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(postCaption = text)) }
        scheduleScriptDraftSave()
    }

    fun updatePromoHashtagsText(text: String) {
        _uiState.update { it.copy(promoClipState = it.promoClipState.copy(hashtagsText = text)) }
        scheduleScriptDraftSave()
    }

    fun savePromoThumbnailToGallery() {
        val rawPath = _uiState.value.promoClipState.thumbnailRawFramePath
        if (rawPath.isBlank() || !File(rawPath).exists()) {
            _uiState.update { it.copy(userNotice = "Thumbnail ပုံ မရှိသေးပါ") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(promoClipState = it.promoClipState.copy(isSavingThumbnail = true)) }
            val result = runCatching {
                val outDir = File(context.cacheDir, "promo_thumbs").apply { mkdirs() }
                val finalFile = File(outDir, "NT_Promo_Cover_${System.currentTimeMillis()}.jpg")
                com.example.media.ThumbnailGenerator.renderFinalThumbnailWithCaption(
                    context = context,
                    rawBgFile = File(rawPath),
                    caption = _uiState.value.promoClipState.thumbnailCaption,
                    fontFamily = _uiState.value.overlayConfig.subtitleConfig.fontFamily,
                    outFile = finalFile,
                    designConfig = _uiState.value.promoClipState.thumbnailDesignConfig
                )
                com.example.media.ThumbnailGenerator.saveThumbnailToGallery(
                    context = context,
                    jpegFile = finalFile,
                    displayName = "NT_Promo_Cover_${System.currentTimeMillis()}.jpg"
                )
            }
            result.onSuccess { uri ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(isSavingThumbnail = false, savedThumbnailUri = uri),
                        userNotice = "Gallery ထဲသို့ Thumbnail သိမ်းဆည်းပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(isSavingThumbnail = false),
                        userNotice = "Thumbnail သိမ်းဆည်းမှု မအောင်မြင်ပါ"
                    )
                }
            }
        }
    }

    fun savePromoClipToGallery() {
        val mp4Path = _uiState.value.promoClipState.outputClipMp4Path ?: return
        viewModelScope.launch {
            runCatching {
                VideoProcessor.saveVideoToGallery(
                    context = context,
                    mp4File = File(mp4Path),
                    displayName = "NT_Promo_Clip_${System.currentTimeMillis()}.mp4"
                )
            }.onSuccess { uri ->
                _uiState.update {
                    it.copy(
                        promoClipState = it.promoClipState.copy(savedClipGalleryUri = uri),
                        userNotice = "Gallery ထဲသို့ ဗီဒီယို သိမ်းဆည်းပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(userNotice = "ဗီဒီယို သိမ်းဆည်းမှု မအောင်မြင်ပါ") }
            }
        }
    }

    private fun markStep(type: PipelineStepType, status: PipelineStepStatus, detail: String) {
        _uiState.update { state ->
            val updated = state.pipelineSteps.map { item ->
                if (item.type == type) item.copy(status = status, detail = detail) else item
            }
            state.copy(pipelineSteps = updated)
        }
    }

    private fun updateProgress(progress: Float, headline: String) {
        _uiState.update {
            it.copy(
                overallProgress = progress.coerceIn(0f, 1f),
                statusHeadline = headline
            )
        }
    }
}

/**
 * Only trigger slow extra LLM-condense + TTS re-synthesis when the voiceover overflows
 * beyond what local pitch-preserving auto-sync speed (1.28x) can already fit smoothly.
 */
internal fun shouldRetryCondensedSynthesis(
    measuredMs: Long,
    maxAllowedWindowMs: Long,
    textLength: Int
): Boolean {
    if (textLength <= 8) return false
    val autoSyncCapMs = (maxAllowedWindowMs.coerceAtLeast(450L) * 1.28f).toLong() + 180L
    return measuredMs > autoSyncCapMs
}

private data class PhaseOneResult(
    val index: Int,
    val seg: TranscriptSegment,
    val audioOut: File,
    val maxAllowedWindowMs: Long,
    val textToSpeak: String,
    val providerUsed: String,
    val voiceIdUsed: String,
    val detectedLanguage: com.example.model.DetectedLanguage,
    val measuredMs: Long,
    val needsCondenseRetry: Boolean
)

private data class CachedSynthClip(
    val sourceFile: File,
    val measuredMs: Long,
    val providerUsed: String,
    val voiceIdUsed: String,
    val detectedLanguage: com.example.model.DetectedLanguage
)

private fun normalizeTtsCacheKey(
    text: String,
    settings: ApiSettings,
    voiceIdOverride: String = settings.activeVoiceId()
): String {
    val collapsed = text.trim().replace(Regex("""\s+"""), " ")
    val speedBucket = ((settings.speakingSpeed.coerceIn(0.80f, 1.25f) * 100f).toInt())
    return "${settings.voiceEngine.name}|$voiceIdOverride|$speedBucket|$collapsed"
}

internal suspend fun synthesizeSegmentsConcurrently(
    segments: List<TranscriptSegment>,
    totalDurationMs: Long,
    workDir: File,
    voiceoverRouter: VoiceoverRouter,
    settings: ApiSettings,
    huggingFaceToken: String,
    baseUrlOverride: String,
    maxConcurrency: Int = 5,
    measureDurationMs: suspend (String) -> Long,
    condenseSegment: suspend (TranscriptSegment, Double) -> String?,
    onSegmentDone: (completedCount: Int, totalCount: Int, measuredMs: Long) -> Unit = { _, _, _ -> },
    pronunciationRules: List<com.example.model.PronunciationRule> = emptyList(),
    pronunciationEnabled: Boolean = true
): List<TranscriptSegment> = coroutineScope {
    if (segments.isEmpty()) return@coroutineScope emptyList()
    val semaphore = Semaphore(maxConcurrency.coerceIn(1, 10))
    val doneCounter = AtomicInteger(0)
    val total = segments.size
    val speakerVoiceMap = com.example.audio.SpeakerVoiceMapper.buildSpeakerVoiceMap(segments, settings)

    // Single-flight cache: repeated identical lines with the SAME speaker voice share one network TTS call.
    val synthCache = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.CompletableDeferred<CachedSynthClip>>()

    suspend fun synthesizeWithDedupe(
        textToSpeak: String,
        audioOut: File,
        speakerVoiceId: String
    ): CachedSynthClip {
        val spokenText = com.example.audio.PronunciationDictionaryEngine.applyRules(
            text = textToSpeak,
            rules = pronunciationRules,
            enabled = pronunciationEnabled
        )
        val cacheKey = normalizeTtsCacheKey(spokenText, settings, speakerVoiceId)
        while (true) {
            val existingDeferred = synthCache[cacheKey]
            if (existingDeferred != null) {
                val cached = existingDeferred.await()
                if (cached.sourceFile.absolutePath != audioOut.absolutePath &&
                    cached.sourceFile.exists() &&
                    cached.sourceFile.length() > 512L
                ) {
                    cached.sourceFile.copyTo(audioOut, overwrite = true)
                    return cached.copy(sourceFile = audioOut)
                }
                // Cached file disappeared — evict and synthesize fresh.
                synthCache.remove(cacheKey, existingDeferred)
                continue
            }

            val mine = kotlinx.coroutines.CompletableDeferred<CachedSynthClip>()
            val raced = synthCache.putIfAbsent(cacheKey, mine)
            if (raced != null) continue

            return try {
                val clip = semaphore.withPermit {
                    val outcome = voiceoverRouter.synthesizeSegment(
                        text = spokenText,
                        settings = settings,
                        huggingFaceToken = huggingFaceToken,
                        baseUrlOverride = baseUrlOverride,
                        outputAudioFile = audioOut,
                        speakerVoiceIdOverride = speakerVoiceId.takeIf { settings.multiSpeakerVoiceEnabled }
                    )
                    val measured = measureDurationMs(audioOut.absolutePath)
                    if (measured <= 0L) {
                        throw IllegalStateException("အသံဖိုင် Duration တိုင်းတာ၍ မရပါ (${audioOut.name})။")
                    }
                    CachedSynthClip(
                        sourceFile = audioOut,
                        measuredMs = measured,
                        providerUsed = outcome.providerUsed,
                        voiceIdUsed = outcome.voiceIdUsed,
                        detectedLanguage = outcome.detectedLanguage
                    )
                }
                mine.complete(clip)
                clip
            } catch (t: Throwable) {
                synthCache.remove(cacheKey, mine)
                mine.completeExceptionally(t)
                throw t
            }
        }
    }

    // LPT (Longest Processing Time first) scheduling minimizes tail wait when line lengths vary.
    val scheduledIndices = segments.indices.sortedByDescending { idx ->
        segments[idx].burmeseText.ifBlank { segments[idx].originalText }.length
    }

    // Phase 1: Synthesize all segments in full parallel first — zero slow LLM calls block waiting TTS slots.
    val phaseOneByIndex = scheduledIndices.map { i ->
        async {
            val seg = segments[i]
            val audioOut = File(workDir, "nara_vo_$i.wav")
            val textToSpeak = seg.burmeseText.ifBlank { seg.originalText }

            val existingMs = if (
                seg.voiceAudioPath == audioOut.absolutePath &&
                audioOut.exists() &&
                audioOut.length() > 512L
            ) {
                measureDurationMs(audioOut.absolutePath)
            } else {
                0L
            }

            val targetVoiceId = com.example.audio.SpeakerVoiceMapper.voiceIdForSegment(seg, speakerVoiceMap, settings)
            var providerUsed = seg.providerUsed.ifBlank { settings.voiceEngine.label }
            var voiceIdUsed = seg.voiceIdUsed.ifBlank { targetVoiceId }
            var detectedLanguage = seg.detectedLanguage
            var measuredMs = existingMs

            if (measuredMs > 0L) {
                val seedKey = normalizeTtsCacheKey(textToSpeak, settings, targetVoiceId)
                val seedDeferred = kotlinx.coroutines.CompletableDeferred(
                    CachedSynthClip(
                        sourceFile = audioOut,
                        measuredMs = measuredMs,
                        providerUsed = providerUsed,
                        voiceIdUsed = voiceIdUsed,
                        detectedLanguage = detectedLanguage
                    )
                )
                synthCache.putIfAbsent(seedKey, seedDeferred)
            } else {
                val clip = synthesizeWithDedupe(textToSpeak, audioOut, targetVoiceId)
                providerUsed = clip.providerUsed
                voiceIdUsed = clip.voiceIdUsed
                detectedLanguage = clip.detectedLanguage
                measuredMs = clip.measuredMs
            }

            val originalWindowMs = (seg.endMs - seg.startMs).coerceAtLeast(450L)
            val nextStart = segments.getOrNull(i + 1)?.startMs ?: totalDurationMs
            val gapBoundMs = (nextStart - seg.startMs - 35L).coerceAtLeast(450L)
            val maxAllowedWindowMs = minOf(maxOf(originalWindowMs, minOf(originalWindowMs + 180L, gapBoundMs)), gapBoundMs)
            val needsRetry = shouldRetryCondensedSynthesis(measuredMs, maxAllowedWindowMs, textToSpeak.length)

            if (!needsRetry) {
                val completedCount = doneCounter.incrementAndGet()
                onSegmentDone(completedCount, total, measuredMs)
            }

            PhaseOneResult(
                index = i,
                seg = seg,
                audioOut = audioOut,
                maxAllowedWindowMs = maxAllowedWindowMs,
                textToSpeak = textToSpeak,
                providerUsed = providerUsed,
                voiceIdUsed = voiceIdUsed,
                detectedLanguage = detectedLanguage,
                measuredMs = measuredMs,
                needsCondenseRetry = needsRetry
            )
        }
    }.awaitAll().sortedBy { it.index }

    // Phase 2: Only severely overflowing lines (> 1.28x auto-sync + 180ms) condense & re-synthesize in parallel.
    val retrySemaphore = Semaphore(maxConcurrency.coerceIn(1, 6))
    phaseOneByIndex.map { item ->
        if (!item.needsCondenseRetry) {
            val hasTimingConflict = item.measuredMs > item.maxAllowedWindowMs
            val conflictMsg = if (hasTimingConflict) {
                "Timing Conflict: မူရင်း ${item.maxAllowedWindowMs}ms အတွင်း မြန်မာအသံ ${item.measuredMs}ms မဆံ့ပါ"
            } else null
            async {
                item.seg.copy(
                    burmeseText = item.textToSpeak,
                    voiceAudioPath = item.audioOut.absolutePath,
                    measuredAudioDurationMs = item.measuredMs,
                    hasTimingConflict = hasTimingConflict,
                    timingConflictReason = conflictMsg,
                    detectedLanguage = item.detectedLanguage,
                    providerUsed = item.providerUsed,
                    voiceIdUsed = item.voiceIdUsed
                )
            }
        } else {
            async {
                retrySemaphore.withPermit {
                    var textToSpeak = item.textToSpeak
                    var providerUsed = item.providerUsed
                    var voiceIdUsed = item.voiceIdUsed
                    var detectedLanguage = item.detectedLanguage
                    var measuredMs = item.measuredMs
                    val audioOut = item.audioOut

                    val condensed = try {
                        condenseSegment(item.seg.copy(burmeseText = textToSpeak), item.maxAllowedWindowMs / 1000.0)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Exception) {
                        null
                    }
                    if (!condensed.isNullOrBlank() && condensed != textToSpeak && condensed.length <= textToSpeak.length) {
                        val backupFile = File(workDir, "nara_vo_${item.index}_bak.wav")
                        val backedUp = runCatching {
                            if (audioOut.exists()) {
                                audioOut.copyTo(backupFile, overwrite = true)
                                true
                            } else false
                        }.getOrDefault(false)
                        try {
                            val retryVoiceId = com.example.audio.SpeakerVoiceMapper.voiceIdForSegment(
                                item.seg,
                                speakerVoiceMap,
                                settings
                            )
                            val spokenCondensed = com.example.audio.PronunciationDictionaryEngine.applyRules(
                                text = condensed,
                                rules = pronunciationRules,
                                enabled = pronunciationEnabled
                            )
                            val retryOutcome = voiceoverRouter.synthesizeSegment(
                                text = spokenCondensed,
                                settings = settings,
                                huggingFaceToken = huggingFaceToken,
                                baseUrlOverride = baseUrlOverride,
                                outputAudioFile = audioOut,
                                speakerVoiceIdOverride = retryVoiceId.takeIf { settings.multiSpeakerVoiceEnabled }
                            )
                            val retryMs = measureDurationMs(audioOut.absolutePath)
                            if (retryMs in 1..measuredMs) {
                                textToSpeak = condensed
                                providerUsed = retryOutcome.providerUsed
                                voiceIdUsed = retryOutcome.voiceIdUsed
                                detectedLanguage = retryOutcome.detectedLanguage
                                measuredMs = retryMs
                            } else if (backedUp && backupFile.exists()) {
                                backupFile.copyTo(audioOut, overwrite = true)
                            }
                        } catch (ce: CancellationException) {
                            if (backedUp && backupFile.exists()) runCatching { backupFile.copyTo(audioOut, overwrite = true) }
                            throw ce
                        } catch (_: Exception) {
                            if (backedUp && backupFile.exists()) runCatching { backupFile.copyTo(audioOut, overwrite = true) }
                        } finally {
                            runCatching { if (backupFile.exists()) backupFile.delete() }
                        }
                    }

                    val hasTimingConflict = measuredMs > item.maxAllowedWindowMs
                    val conflictMsg = if (hasTimingConflict) {
                        "Timing Conflict: မူရင်း ${item.maxAllowedWindowMs}ms အတွင်း မြန်မာအသံ ${measuredMs}ms မဆံ့ပါ"
                    } else null

                    val completedCount = doneCounter.incrementAndGet()
                    onSegmentDone(completedCount, total, measuredMs)

                    item.seg.copy(
                        burmeseText = textToSpeak,
                        voiceAudioPath = audioOut.absolutePath,
                        measuredAudioDurationMs = measuredMs,
                        hasTimingConflict = hasTimingConflict,
                        timingConflictReason = conflictMsg,
                        detectedLanguage = detectedLanguage,
                        providerUsed = providerUsed,
                        voiceIdUsed = voiceIdUsed
                    )
                }
            }
        }
    }.awaitAll()
}

fun formatMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 KB"
    val mb = bytes / (1024f * 1024f)
    return if (mb >= 1f) {
        String.format(Locale.US, "%.2f MB", mb)
    } else {
        String.format(Locale.US, "%.0f KB", bytes / 1024f)
    }
}
