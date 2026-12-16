package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.DialogueSelector
import com.example.audio.LanguageAndVoiceRouter
import com.example.audio.VoiceoverRouter
import com.example.data.RecapJobEntity
import com.example.data.RecapJobRepository
import com.example.data.ResolvedBackendCredentials
import com.example.data.SettingsRepository
import com.example.data.StudioDatabase
import com.example.media.VideoProcessor
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
import com.example.model.NARA_MINI_MODEL_ID
import com.example.model.NaraVoicePreset
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepType
import com.example.model.PipelineStepUi
import com.example.model.ProviderDiagnosticState
import com.example.model.RecapExportResult
import com.example.model.StudioOverlayConfig
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.TranscriptSegment
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoMeta
import com.example.model.VideoQualityOption
import com.example.model.WatermarkConfig
import com.example.network.RecapApiClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.UUID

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
    val exportResult: RecapExportResult? = null,
    val isSavingVideo: Boolean = false,
    val userNotice: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val jobRepo = RecapJobRepository(StudioDatabase.getInstance(application).recapJobDao())
    private val apiClient = RecapApiClient()
    private val voiceoverRouter = VoiceoverRouter(apiClient)

    val apiSettings: StateFlow<ApiSettings> = settingsRepo.apiSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ApiSettings())

    val allProjects: StateFlow<List<RecapJobEntity>> = jobRepo.allJobsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _diagnosticState = MutableStateFlow(ProviderDiagnosticState())
    val diagnosticState: StateFlow<ProviderDiagnosticState> = _diagnosticState.asStateFlow()

    private var pipelineJob: Job? = null
    private var lastPersistedJob: RecapJobEntity? = null

    init {
        viewModelScope.launch {
            val savedName = settingsRepo.savedWatermarkFlow.first()
            val currentCfg = settingsRepo.apiSettingsFlow.first()

            _uiState.update { state ->
                state.copy(
                    overlayConfig = state.overlayConfig.copy(
                        subtitleConfig = state.overlayConfig.subtitleConfig.copy(
                            enabled = currentCfg.subtitleEnabled,
                            fontFamily = currentCfg.subtitleFont,
                            fontSizeSp = currentCfg.subtitleSizeSp,
                            verticalPosition = currentCfg.subtitleVerticalPosition
                        ),
                        watermarkConfig = if (!savedName.isNullOrBlank()) {
                            state.overlayConfig.watermarkConfig.copy(text = savedName)
                        } else {
                            state.overlayConfig.watermarkConfig.copy(text = APP_BRAND_NAME)
                        },
                        originalAudioMixLevel = 0.0f,
                        voiceVolumeLevel = currentCfg.voiceVolume,
                        aspectRatioOption = currentCfg.videoAspectRatio,
                        qualityOption = currentCfg.videoQuality
                    )
                )
            }

            runCatching { jobRepo.cleanupOldJobs(168L) }
            val latestJob = runCatching { jobRepo.getLatestJob() }.getOrNull()
            if (latestJob != null) {
                lastPersistedJob = latestJob
                restoreJobIntoUi(latestJob)
            }
        }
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
        val hasExportedVideo = outVideoFile != null && outVideoFile.exists()

        val restoredExport = if (job.isCompleted && (hasExportedVideo || hasPreparedAudio)) {
            RecapExportResult(
                jobId = job.jobId,
                outputVideoPath = if (hasExportedVideo) outVideoFile!!.absolutePath else "",
                preparedAudioPath = if (hasPreparedAudio) preparedWavFile!!.absolutePath else "",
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
                    "Nara Mini v1 WAV Audio Pipeline (Original Audio Removed)"
                },
                aspectRatioOption = aspect,
                qualityOption = quality,
                segments = segments,
                timingConflictCount = job.timingConflictCount,
                voiceoverProviderSummary = job.voiceoverSummary.ifBlank { "Nara Mini v1 ($NARA_MINI_MODEL_ID)" },
                savedVideoUri = job.savedVideoUri
            )
        } else null

        val recoveredError = if (job.isRunning) {
            val stepLabel = PipelineStepType.entries.getOrNull(job.currentStageOrdinal)?.label ?: "လုပ်ငန်းစဉ်"
            "$stepLabel အဆင့် မပြီးဆုံးမီ အက်ပ်ပိတ်သွားပါသည်။ ဆက်လက်လုပ်ဆောင်ရန် ထပ်မံကြိုးစားပါ။"
        } else job.errorMessage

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
                exportResult = restoredExport
            )
        }
    }

    fun openProject(job: RecapJobEntity) {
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
                        exportResult = null,
                        pipelineError = null,
                        overallProgress = 0f,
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

    fun onVideoSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(isUploadingVideo = true, uploadProgress = 0.25f, uploadError = null)
            }
            runCatching {
                val context = getApplication<Application>()
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                _uiState.update { it.copy(uploadProgress = 0.65f) }
                VideoProcessor.inspectVideo(context, uri)
            }.onSuccess { meta ->
                _uiState.update {
                    it.copy(
                        videoMeta = meta,
                        isUploadingVideo = false,
                        uploadProgress = 1.0f,
                        uploadError = null,
                        exportResult = null,
                        pipelineError = null,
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

    fun updateSubtitleConfig(transform: (SubtitleConfig) -> SubtitleConfig) {
        _uiState.update { state ->
            val updated = transform(state.overlayConfig.subtitleConfig)
            viewModelScope.launch {
                val cur = apiSettings.value
                settingsRepo.saveApiSettings(
                    cur.copy(
                        subtitleEnabled = updated.enabled,
                        subtitleFont = updated.fontFamily,
                        subtitleSizeSp = updated.fontSizeSp,
                        subtitleVerticalPosition = updated.verticalPosition
                    )
                )
            }
            state.copy(
                overlayConfig = state.overlayConfig.copy(subtitleConfig = updated)
            )
        }
    }

    fun updateBlurConfig(transform: (BlurOverlayConfig) -> BlurOverlayConfig) {
        _uiState.update { state ->
            state.copy(
                overlayConfig = state.overlayConfig.copy(
                    blurConfig = transform(state.overlayConfig.blurConfig)
                )
            )
        }
    }

    fun updateWatermarkConfig(transform: (WatermarkConfig) -> WatermarkConfig) {
        _uiState.update { state ->
            val updatedWm = transform(state.overlayConfig.watermarkConfig)
            viewModelScope.launch {
                settingsRepo.saveBrandingDefaults(
                    updatedWm.text,
                    0.0f
                )
            }
            state.copy(overlayConfig = state.overlayConfig.copy(watermarkConfig = updatedWm))
        }
    }

    fun updateVideoOutputOptions(
        aspectRatio: VideoAspectRatioOption,
        quality: VideoQualityOption
    ) {
        _uiState.update { state ->
            viewModelScope.launch {
                settingsRepo.saveApiSettings(
                    apiSettings.value.copy(
                        videoAspectRatio = aspectRatio,
                        videoQuality = quality
                    )
                )
            }
            state.copy(
                overlayConfig = state.overlayConfig.copy(
                    aspectRatioOption = aspectRatio,
                    qualityOption = quality
                )
            )
        }
    }

    fun updateOriginalAudioMix(@Suppress("UNUSED_PARAMETER") level: Float) {
        // Part 2 Section 10: Original video audio (BGM & ambient) is strictly 0% in the final audio pipeline.
        _uiState.update { state ->
            state.copy(overlayConfig = state.overlayConfig.copy(originalAudioMixLevel = 0.0f))
        }
    }

    fun saveApiSettings(
        newSettings: ApiSettings,
        message: String = "ပြင်ဆင်ချက်များကို သိမ်းဆည်းပြီးပါပြီ"
    ) {
        viewModelScope.launch {
            settingsRepo.saveApiSettings(newSettings)
            _uiState.update { state ->
                state.copy(
                    userNotice = message,
                    overlayConfig = state.overlayConfig.copy(
                        subtitleConfig = state.overlayConfig.subtitleConfig.copy(
                            enabled = newSettings.subtitleEnabled,
                            fontFamily = newSettings.subtitleFont,
                            fontSizeSp = newSettings.subtitleSizeSp,
                            verticalPosition = newSettings.subtitleVerticalPosition
                        ),
                        originalAudioMixLevel = 0.0f,
                        voiceVolumeLevel = newSettings.voiceVolume,
                        aspectRatioOption = newSettings.videoAspectRatio,
                        qualityOption = newSettings.videoQuality
                    )
                )
            }
        }
    }

    fun testProviderConnections(draftSettings: ApiSettings) {
        viewModelScope.launch {
            val creds = settingsRepo.resolveBackendCredentials(draftSettings)
            _diagnosticState.update {
                it.copy(
                    isTesting = true,
                    groqStatus = if (creds.groqPrimaryKey.isNotBlank()) "စစ်ဆေးနေသည်..." else "Key မထည့်ရသေးပါ",
                    assemblyStatus = if (creds.assemblyAiKey.isNotBlank()) "စစ်ဆေးနေသည်..." else "Key မထည့်ရသေးပါ",
                    naraStatus = "Nara Mini v1 ချိတ်ဆက်မှု စစ်ဆေးနေသည်..."
                )
            }

            val groqRes = if (creds.groqPrimaryKey.isNotBlank()) {
                runCatching { apiClient.testGroqConnection(creds.groqPrimaryKey) }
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
                    groqStatus = groqRes?.fold(onSuccess = { s -> s }, onFailure = { e -> e.message ?: "မအောင်မြင်ပါ" })
                        ?: "Backend Secrets (.env) တွင် ထည့်သွင်းပါ",
                    assemblyConnected = asmRes?.isSuccess,
                    assemblyStatus = asmRes?.fold(onSuccess = { s -> s }, onFailure = { e -> e.message ?: "မအောင်မြင်ပါ" })
                        ?: "Backend Secrets (.env) တွင် ထည့်သွင်းပါ",
                    naraConnected = naraRes.isSuccess,
                    naraStatus = naraRes.fold(
                        onSuccess = { s -> s },
                        onFailure = { e -> e.message ?: "Nara Mini v1 မရနိုင်ပါ" }
                    )
                )
            }
        }
    }

    fun validateBeforeStart(): String? {
        val creds = settingsRepo.resolveBackendCredentials(apiSettings.value)
        if (_uiState.value.videoMeta == null) {
            return "ကျေးဇူးပြု၍ ဦးစွာ ဗီဒီယိုဖိုင် တစ်ခု ရွေးချယ်ပါ။"
        }
        if (creds.assemblyAiKey.isBlank()) {
            return "AssemblyAI Key မရှိသေးပါ — Backend Secrets (.env) သို့မဟုတ် Secure Vault တွင် ချိတ်ဆက်ပါ။"
        }
        if (creds.groqPrimaryKey.isBlank()) {
            return "Groq Key မရှိသေးပါ — Backend Secrets (.env) သို့မဟုတ် Secure Vault တွင် ချိတ်ဆက်ပါ။"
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

        val shouldResume = existing != null &&
            existing.videoUriString == meta.uri.toString() &&
            !existing.isCompleted
        runRecapPipelineInternal(meta = meta, resumeEntity = if (shouldResume) existing else null)
    }

    private fun runRecapPipelineInternal(meta: VideoMeta, resumeEntity: RecapJobEntity?) {
        val settings = apiSettings.value
        val creds = settingsRepo.resolveBackendCredentials(settings)
        val overlaySnap = _uiState.value.overlayConfig
        val context = getApplication<Application>()

        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            val jobId = resumeEntity?.jobId ?: "job_${UUID.randomUUID().toString().take(8)}_${System.currentTimeMillis()}"
            var jobEntity = resumeEntity?.copy(isRunning = true, errorMessage = null) ?: RecapJobEntity(
                jobId = jobId,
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
                    statusHeadline = "NT Recap Part 2 AI Pipeline စတင်နေသည်...",
                    pipelineError = null,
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

            try {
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

                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "AssemblyAI ဖြင့် Speaker နှင့် Timestamp ဖတ်ရှုနေသည်...")
                    updateProgress(0.22f, "AssemblyAI သို့ အသံဖိုင် ပေးပို့စစ်ဆေးနေသည်...")
                    rawSegments = apiClient.transcribeWithAssemblyAi(wavFile, creds.assemblyAiKey) { msg ->
                        markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, msg)
                        updateProgress(0.26f, msg)
                    }
                    if (rawSegments.isEmpty()) {
                        throw IllegalStateException("AssemblyAI မှ စကားပြော Dialogue များ မတွေ့ရှိပါ။")
                    }
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(rawSegments))
                    persistProgress(currentStep, 0.30f, "စာကြောင်း ${rawSegments.size} ခု ဖမ်းယူပြီး", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "Speaker နှင့် Dialogue ${rawSegments.size} ခု ရရှိပါပြီ")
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

                // 4. မြန်မာဘာသာ ပြောင်းလဲခြင်း (Groq Everyday Spoken Burmese Unicode Localization)
                currentStep = PipelineStepType.TRANSLATE
                var translatedSegments = selectedDialogue
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) ||
                    translatedSegments.none { it.burmeseText.isNotBlank() }
                ) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Groq ဖြင့် သဘာဝကျသော မြန်မာ Unicode ဘာသာပြန်နေသည်...")
                    updateProgress(0.50f, "နေ့စဉ်သုံး မြန်မာစကားပြောသို့ ပြောင်းလဲနေသည်...")
                    translatedSegments = runGroqWithRotation(creds) { key ->
                        apiClient.translateDialogueWithGroq(selectedDialogue, meta.durationMs, key)
                    }
                    val normalized = LanguageAndVoiceRouter.normalizeSegments(
                        translatedSegments.mapIndexed { idx, seg ->
                            val start = seg.startMs.coerceIn(0L, maxOf(0L, meta.durationMs - 500L))
                            val end = seg.endMs.coerceIn(start + 400L, meta.durationMs)
                            seg.copy(index = idx, startMs = start, endMs = end)
                        }
                    )
                    if (normalized.isEmpty()) {
                        throw IllegalStateException("Groq မှ မြန်မာဘာသာပြန် စာသား ရရှိခြင်း မရှိပါ။")
                    }
                    translatedSegments = normalized
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(normalized))
                    persistProgress(currentStep, 0.58f, "မြန်မာ Unicode ဘာသာပြန်ပြီး", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "မြန်မာ Dialogue ${normalized.size} ခု အသင့်ဖြစ်ပါပြီ")
                }

                // 5. မြန်မာအသံ ထုတ်လုပ်ခြင်း (Nara Mini v1 ONLY + Actual Duration Measurement & Timing Validation)
                currentStep = PipelineStepType.VOICEOVER
                val voicedSegments = mutableListOf<TranscriptSegment>()
                if (RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) &&
                    translatedSegments.isNotEmpty() &&
                    translatedSegments.all { !it.voiceAudioPath.isNullOrBlank() && File(it.voiceAudioPath!!).exists() }
                ) {
                    voicedSegments.addAll(translatedSegments)
                } else {
                    val voicePreset = NaraVoicePreset.forGender(settings.voiceGender)
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Nara Mini v1 (${voicePreset.displayName}) ဖြင့် မြန်မာအသံ ထုတ်လုပ်နေသည်...")
                    for (i in translatedSegments.indices) {
                        val seg = translatedSegments[i]
                        val audioOut = File(workDir, "nara_vo_$i.wav")
                        var textToSpeak = seg.burmeseText.ifBlank { seg.originalText }

                        var outcome = voiceoverRouter.synthesizeSegment(
                            text = textToSpeak,
                            settings = settings,
                            huggingFaceToken = creds.huggingFaceToken,
                            baseUrlOverride = creds.naraBaseUrlOverride,
                            outputAudioFile = audioOut
                        )
                        var measuredMs = VideoProcessor.measureAudioDurationMs(audioOut.absolutePath)
                        if (measuredMs <= 0L) {
                            throw IllegalStateException("Nara Mini v1 အသံဖိုင် Duration တိုင်းတာ၍ မရပါ (${audioOut.name})။")
                        }

                        val originalWindowMs = (seg.endMs - seg.startMs).coerceAtLeast(500L)
                        val nextStart = translatedSegments.getOrNull(i + 1)?.startMs ?: meta.durationMs
                        val maxAllowedWindowMs = minOf(originalWindowMs, (nextStart - seg.startMs - 50L).coerceAtLeast(450L))

                        // Section 8 Timing Loop: Condense with Groq -> Re-synthesize with Nara Mini v1 -> Re-measure WAV
                        var attempts = 0
                        while (measuredMs > maxAllowedWindowMs && attempts < 2 && textToSpeak.length > 10) {
                            attempts++
                            val condensed = runCatching {
                                runGroqWithRotation(creds) { key ->
                                    apiClient.condenseBurmeseSegmentForWindow(seg, maxAllowedWindowMs / 1000.0, key)
                                }
                            }.getOrNull()
                            if (condensed.isNullOrBlank() || condensed == textToSpeak) break

                            textToSpeak = condensed
                            outcome = voiceoverRouter.synthesizeSegment(
                                text = textToSpeak,
                                settings = settings,
                                huggingFaceToken = creds.huggingFaceToken,
                                baseUrlOverride = creds.naraBaseUrlOverride,
                                outputAudioFile = audioOut
                            )
                            measuredMs = VideoProcessor.measureAudioDurationMs(audioOut.absolutePath)
                        }

                        val hasTimingConflict = measuredMs > maxAllowedWindowMs
                        val conflictMsg = if (hasTimingConflict) {
                            "Timing Conflict: မူရင်း ${maxAllowedWindowMs}ms အတွင်း Nara Audio ${measuredMs}ms မဆံ့ပါ"
                        } else null

                        voicedSegments.add(
                            seg.copy(
                                burmeseText = textToSpeak,
                                voiceAudioPath = audioOut.absolutePath,
                                measuredAudioDurationMs = measuredMs,
                                hasTimingConflict = hasTimingConflict,
                                timingConflictReason = conflictMsg,
                                detectedLanguage = outcome.detectedLanguage,
                                providerUsed = outcome.providerUsed,
                                voiceIdUsed = outcome.voiceIdUsed
                            )
                        )
                        val stepFrac = (i + 1).toFloat() / translatedSegments.size.toFloat()
                        updateProgress(
                            0.58f + stepFrac * 0.22f,
                            "Nara Mini v1 Voiceover ${i + 1}/${translatedSegments.size} (${measuredMs}ms)..."
                        )
                    }
                    jobEntity = jobEntity.copy(
                        segmentsJson = RecapJobRepository.encodeSegments(voicedSegments),
                        voiceoverSummary = "Nara Mini v1 (${voicePreset.displayName})"
                    )
                    persistProgress(currentStep, 0.80f, "Nara Mini v1 အသံဖိုင်များ ပြီးစီးပါပြီ", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "Nara Mini v1 မြန်မာအသံ ${voicedSegments.size} ခု ထုတ်လုပ်ပြီးပါပြီ")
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
                    voiceVolumeLevel = settings.voiceVolume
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

                // 7. ဗီဒီယို Render အတွက် ပြင်ဆင်ခြင်း (Part 2 Audio Pipeline Output: Pure AI Voiceover WAV, 0% Original Audio)
                currentStep = PipelineStepType.PREPARE_RENDER
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "မူရင်းအသံဖယ်ရှားပြီး AI Voiceover Audio Track ပြင်ဆင်နေသည်...")
                updateProgress(0.95f, "Part 3 Video Render အတွက် Audio နှင့် Timeline သိမ်းဆည်းနေသည်...")

                val masterVoiceoverWav = File(outDir, "NT_Recap_Voiceover_${jobId}.wav")
                VideoProcessor.writeMonoPcmToWav(file = masterVoiceoverWav, samples = timelineResult.pcm, sampleRate = 44100)
                val measuredMasterMs = VideoProcessor.measureAudioDurationMs(masterVoiceoverWav.absolutePath)

                val timelineJsonFile = File(outDir, "NT_Recap_Timeline_${jobId}.json")
                timelineJsonFile.writeText(encodedTimelineJson, Charsets.UTF_8)

                val finalHeadline = if (conflictCount > 0) {
                    "Audio Pipeline ပြီးစီးပါပြီ (Timing Conflict $conflictCount ခု စစ်ဆေးပါ)"
                } else {
                    "Audio Pipeline ပြီးစီးပါပြီ • Part 3 Render အတွက် အသင့်ဖြစ်သည်"
                }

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
                    outputVideoPath = null,
                    outputWidth = meta.effectiveWidth,
                    outputHeight = meta.effectiveHeight,
                    outputFileSizeBytes = masterVoiceoverWav.length(),
                    outputDurationMs = measuredMasterMs.coerceAtLeast(meta.durationMs),
                    voiceoverSummary = "Nara Mini v1 (${NaraVoicePreset.forGender(settings.voiceGender).displayName})"
                )
                lastPersistedJob = jobEntity
                jobRepo.saveJob(jobEntity)

                markStep(
                    currentStep,
                    PipelineStepStatus.COMPLETED,
                    "AI Voiceover WAV (${formatFileSize(masterVoiceoverWav.length())}) • မူရင်းအသံ 0% ဖယ်ရှားပြီး"
                )
                updateProgress(1.0f, finalHeadline)

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        hasRecoverableJob = true,
                        overallProgress = 1.0f,
                        exportResult = RecapExportResult(
                            jobId = jobId,
                            outputVideoPath = "",
                            preparedAudioPath = masterVoiceoverWav.absolutePath,
                            timelineJsonPath = timelineJsonFile.absolutePath,
                            durationMs = measuredMasterMs.coerceAtLeast(meta.durationMs),
                            fileSizeBytes = masterVoiceoverWav.length(),
                            videoWidth = meta.effectiveWidth,
                            videoHeight = meta.effectiveHeight,
                            codecSummary = "44.1kHz AI Voiceover WAV (Original Audio 100% Removed)",
                            aspectRatioOption = overlaySnap.aspectRatioOption,
                            qualityOption = overlaySnap.qualityOption,
                            segments = timelineResult.syncedSegments,
                            timingConflictCount = conflictCount,
                            voiceoverProviderSummary = "Nara Mini v1 ($NARA_MINI_MODEL_ID)"
                        )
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
                val msg = e.message ?: "မသိရှိသော အမှားတစ်ခု ဖြစ်ပွားခဲ့ပါသည်။"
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
                        hasRecoverableJob = true,
                        pipelineError = msg,
                        statusHeadline = "${currentStep.label} အဆင့်တွင် အမှားဖြစ်ပွားသည်"
                    )
                }
            }
        }
    }

    private suspend fun <T> runGroqWithRotation(
        creds: ResolvedBackendCredentials,
        block: suspend (String) -> T
    ): T {
        val primary = creds.groqPrimaryKey
        if (primary.isBlank()) {
            throw IllegalStateException("Groq API Key မရှိသေးပါ။ Backend Secrets (.env) သို့မဟုတ် Secure Vault တွင် ထည့်သွင်းပါ။")
        }
        return try {
            block(primary)
        } catch (primaryErr: Exception) {
            val backup = creds.groqBackupKey
            if (backup.isNullOrBlank()) {
                throw IllegalStateException("Groq ချိတ်ဆက်မှု မအောင်မြင်ပါ (${primaryErr.message})။")
            }
            block(backup)
        }
    }

    fun downloadVideoToGallery() {
        val result = _uiState.value.exportResult ?: return
        if (result.outputVideoPath.isBlank()) {
            _uiState.update {
                it.copy(userNotice = "Final MP4 Video ထုတ်လုပ်မှုကို Part 3 တွင် ဆက်လက်လုပ်ဆောင်ပါမည်။ AI Voiceover Audio အသင့်ဖြစ်နေပါပြီ။")
            }
            return
        }
        if (_uiState.value.isSavingVideo) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingVideo = true) }
            runCatching {
                val file = File(result.outputVideoPath)
                val name = "NT_Recap_${System.currentTimeMillis()}.mp4"
                VideoProcessor.saveVideoToGallery(getApplication(), file, name)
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
                        userNotice = "Gallery ထဲသို့ ${result.videoWidth}×${result.videoHeight} MP4 သိမ်းဆည်းပြီးပါပြီ"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSavingVideo = false,
                        userNotice = "MP4 သိမ်းဆည်း၍ မရပါ - ${err.message}"
                    )
                }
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
