package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.LanguageAndVoiceRouter
import com.example.audio.VoiceoverRouter
import com.example.data.RecapJobEntity
import com.example.data.RecapJobRepository
import com.example.data.SettingsRepository
import com.example.data.StudioDatabase
import com.example.media.GlVideoRenderer
import com.example.media.VideoProcessor
import com.example.model.APP_BRAND_NAME
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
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
            val savedMix = settingsRepo.savedAudioMixFlow.first()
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
                        originalAudioMixLevel = savedMix ?: state.overlayConfig.originalAudioMixLevel,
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
        val outFile = job.outputVideoPath?.let { File(it) }
        val segments = RecapJobRepository.decodeSegments(job.segmentsJson)
        val aspect = runCatching { VideoAspectRatioOption.valueOf(job.aspectRatioName) }
            .getOrDefault(VideoAspectRatioOption.ORIGINAL)
        val quality = runCatching { VideoQualityOption.valueOf(job.qualityName) }
            .getOrDefault(VideoQualityOption.FHD_1080P)

        val restoredExport = if (job.isCompleted && outFile != null && outFile.exists()) {
            RecapExportResult(
                jobId = job.jobId,
                outputVideoPath = outFile.absolutePath,
                durationMs = job.outputDurationMs.coerceAtLeast(job.videoDurationMs),
                fileSizeBytes = job.outputFileSizeBytes.coerceAtLeast(outFile.length()),
                videoWidth = job.outputWidth.takeIf { it > 0 } ?: 1080,
                videoHeight = job.outputHeight.takeIf { it > 0 } ?: 1920,
                codecSummary = "H.264 / AAC MP4",
                aspectRatioOption = aspect,
                qualityOption = quality,
                segments = segments,
                voiceoverProviderSummary = job.voiceoverSummary.ifBlank { "Gemini TTS" },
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
                job?.outputVideoPath?.let { runCatching { File(it).delete() } }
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
                    state.overlayConfig.originalAudioMixLevel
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

    fun updateOriginalAudioMix(level: Float) {
        val clamped = level.coerceIn(0f, 0.5f)
        _uiState.update { state ->
            viewModelScope.launch {
                settingsRepo.saveBrandingDefaults(
                    state.overlayConfig.watermarkConfig.text,
                    clamped
                )
            }
            state.copy(overlayConfig = state.overlayConfig.copy(originalAudioMixLevel = clamped))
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
            _diagnosticState.update {
                it.copy(
                    isTesting = true,
                    groqStatus = if (draftSettings.activeGroqKey().isNotBlank()) "စစ်ဆေးနေသည်..." else "Key မထည့်ရသေးပါ",
                    assemblyStatus = if (draftSettings.assemblyKey.isNotBlank()) "စစ်ဆေးနေသည်..." else "Key မထည့်ရသေးပါ",
                    geminiTtsStatus = if (draftSettings.geminiTtsKey.isNotBlank()) "Gemini TTS Key အသင့်ဖြစ်သည်" else "Part 2 တွင် ချိတ်ဆက်ရန်"
                )
            }

            val groqRes = if (draftSettings.activeGroqKey().isNotBlank()) {
                runCatching { apiClient.testGroqConnection(draftSettings.activeGroqKey()) }
            } else null

            val asmRes = if (draftSettings.assemblyKey.isNotBlank()) {
                runCatching { apiClient.testAssemblyAiConnection(draftSettings.assemblyKey) }
            } else null

            _diagnosticState.update {
                it.copy(
                    isTesting = false,
                    groqConnected = groqRes?.isSuccess,
                    groqStatus = groqRes?.fold(onSuccess = { s -> s }, onFailure = { e -> e.message ?: "မအောင်မြင်ပါ" })
                        ?: "Backend Secrets တွင် ထည့်သွင်းပါ",
                    assemblyConnected = asmRes?.isSuccess,
                    assemblyStatus = asmRes?.fold(onSuccess = { s -> s }, onFailure = { e -> e.message ?: "မအောင်မြင်ပါ" })
                        ?: "Backend Secrets တွင် ထည့်သွင်းပါ",
                    geminiTtsConnected = draftSettings.geminiTtsKey.isNotBlank(),
                    geminiTtsStatus = if (draftSettings.geminiTtsKey.isNotBlank()) {
                        "Gemini TTS အသင့်ဖြစ်သည်"
                    } else {
                        "Part 2 တွင် ချိတ်ဆက်ရန် အသင့်ဖြစ်သည်"
                    }
                )
            }
        }
    }

    fun validateBeforeStart(): String? {
        val cfg = apiSettings.value
        if (_uiState.value.videoMeta == null) {
            return "ကျေးဇူးပြု၍ ဦးစွာ ဗီဒီယိုဖိုင် တစ်ခု ရွေးချယ်ပါ။"
        }
        if (cfg.assemblyKey.isBlank()) {
            return "AssemblyAI Key မရှိသေးပါ — Settings ရှိ Secure Vault တွင် ချိတ်ဆက်ပါ။"
        }
        if (cfg.activeGroqKey().isBlank()) {
            return "Groq Key မရှိသေးပါ — Settings ရှိ Secure Vault တွင် ချိတ်ဆက်ပါ။"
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
                    statusHeadline = "NT Recap လုပ်ငန်းစဉ် စတင်နေသည်...",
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
                // 1. UPLOAD / VERIFY SOURCE VIDEO
                currentStep = PipelineStepType.UPLOAD
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep)) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "ဗီဒီယိုဖိုင် စစ်ဆေးနေသည် (${meta.displayName})")
                    updateProgress(0.08f, "မူရင်း ${meta.aspectRatioLabel} ဗီဒီယိုကို ပြင်ဆင်နေသည်...")
                    persistProgress(currentStep, 0.08f, "ဗီဒီယို စစ်ဆေးပြီးပါပြီ", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "${meta.effectiveWidth}×${meta.effectiveHeight} • ${formatMs(meta.durationMs)}")
                }

                // 2. EXTRACT AUDIO
                currentStep = PipelineStepType.EXTRACT_AUDIO
                val wavFile = jobEntity.extractedWavPath?.let { File(it) } ?: File(workDir, "extracted_audio.wav")
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) || !wavFile.exists()) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "16kHz WAV အသံဖိုင် ထုတ်ယူနေသည်...")
                    updateProgress(0.16f, "မူရင်းဗီဒီယိုမှ အသံဖိုင် ထုတ်ယူနေသည်...")
                    val hasAudio = VideoProcessor.extractAudioToWav(context, meta.uri, wavFile)
                    if (!hasAudio) {
                        throw IllegalStateException("ဤဗီဒီယိုတွင် စကားပြောအသံ Track မပါဝင်ပါ။")
                    }
                    jobEntity = jobEntity.copy(extractedWavPath = wavFile.absolutePath)
                    persistProgress(currentStep, 0.18f, "အသံဖိုင် ထုတ်ယူပြီးပါပြီ", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "${wavFile.length() / 1024} KB WAV ရရှိပါပြီ")
                }

                // 3. TRANSCRIBE
                currentStep = PipelineStepType.TRANSCRIBE
                var rawSegments = RecapJobRepository.decodeSegments(jobEntity.segmentsJson)
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) || rawSegments.isEmpty()) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "AssemblyAI ဖြင့် Dialogue ဖတ်ရှုနေသည်...")
                    updateProgress(0.28f, "AssemblyAI သို့ အသံပေးပို့နေသည်...")
                    rawSegments = apiClient.transcribeWithAssemblyAi(wavFile, settings.assemblyKey) { msg ->
                        markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, msg)
                        updateProgress(0.32f, msg)
                    }
                    if (rawSegments.isEmpty()) {
                        throw IllegalStateException("AssemblyAI မှ စကားပြော Dialogue များ မတွေ့ရှိပါ။")
                    }
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(rawSegments))
                    persistProgress(currentStep, 0.36f, "စာကြောင်း ${rawSegments.size} ခု ဖမ်းယူပြီး", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "Dialogue ${rawSegments.size} ခု ဖတ်ရှုပြီးပါပြီ")
                }

                // 4. TRANSLATE (Groq ONLY, strictly Myanmar Unicode)
                currentStep = PipelineStepType.TRANSLATE
                var translatedSegments = RecapJobRepository.decodeSegments(jobEntity.segmentsJson)
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) ||
                    translatedSegments.none { it.burmeseText.isNotBlank() }
                ) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Groq ဖြင့် မြန်မာ Unicode ဘာသာပြန်နေသည်...")
                    updateProgress(0.46f, "သဘာဝကျသော မြန်မာစကားပြောသို့ ပြောင်းလဲနေသည်...")
                    translatedSegments = runGroqWithRotation(settings) { key ->
                        apiClient.translateDialogueWithGroq(rawSegments, meta.durationMs, key)
                    }
                    val normalized = LanguageAndVoiceRouter.normalizeSegments(
                        translatedSegments.mapIndexed { idx, seg ->
                            val start = seg.startMs.coerceIn(0L, maxOf(0L, meta.durationMs - 500L))
                            val end = seg.endMs.coerceIn(start + 400L, meta.durationMs)
                            seg.copy(index = idx, startMs = start, endMs = end)
                        }
                    )
                    translatedSegments = normalized
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(normalized))
                    persistProgress(currentStep, 0.54f, "မြန်မာ Unicode ဘာသာပြန်ပြီး", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "မြန်မာစာကြောင်း ${normalized.size} ခု အသင့်ဖြစ်ပါပြီ")
                }

                // 5. VOICEOVER (Gemini TTS — Part 2 Voice Engine)
                currentStep = PipelineStepType.VOICEOVER
                val voicedSegments = mutableListOf<TranscriptSegment>()
                if (RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) &&
                    translatedSegments.isNotEmpty() &&
                    translatedSegments.all { !it.voiceAudioPath.isNullOrBlank() && File(it.voiceAudioPath!!).exists() }
                ) {
                    voicedSegments.addAll(translatedSegments)
                } else {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Gemini TTS ဖြင့် မြန်မာအသံ ဖန်တီးနေသည်...")
                    for (i in translatedSegments.indices) {
                        val seg = translatedSegments[i]
                        val audioOut = File(workDir, "vo_$i.wav")
                        var textToSpeak = seg.burmeseText.ifBlank { seg.originalText }

                        var outcome = voiceoverRouter.synthesizeSegment(
                            text = textToSpeak,
                            settings = settings,
                            outputAudioFile = audioOut
                        )
                        var measuredMs = VideoProcessor.measureAudioDurationMs(audioOut.absolutePath)
                        val nextStart = translatedSegments.getOrNull(i + 1)?.startMs ?: meta.durationMs
                        val availableWindowMs = (nextStart - seg.startMs - 80L).coerceAtLeast(900L)

                        if (measuredMs > (availableWindowMs * 1.18).toLong() && textToSpeak.length > 14) {
                            val condensed = runCatching {
                                runGroqWithRotation(settings) { key ->
                                    apiClient.condenseBurmeseSegmentForWindow(seg, availableWindowMs / 1000.0, key)
                                }
                            }.getOrNull()
                            if (!condensed.isNullOrBlank() && condensed != textToSpeak) {
                                textToSpeak = condensed
                                outcome = voiceoverRouter.synthesizeSegment(
                                    text = textToSpeak,
                                    settings = settings,
                                    outputAudioFile = audioOut
                                )
                                measuredMs = VideoProcessor.measureAudioDurationMs(audioOut.absolutePath)
                            }
                        }

                        voicedSegments.add(
                            seg.copy(
                                burmeseText = textToSpeak,
                                voiceAudioPath = audioOut.absolutePath,
                                measuredAudioDurationMs = measuredMs,
                                detectedLanguage = outcome.detectedLanguage,
                                providerUsed = outcome.providerUsed,
                                voiceIdUsed = outcome.voiceIdUsed
                            )
                        )
                        val stepFrac = (i + 1).toFloat() / translatedSegments.size.toFloat()
                        updateProgress(
                            0.54f + stepFrac * 0.20f,
                            "Gemini TTS Voiceover ${i + 1}/${translatedSegments.size}..."
                        )
                    }
                    jobEntity = jobEntity.copy(
                        segmentsJson = RecapJobRepository.encodeSegments(voicedSegments),
                        voiceoverSummary = "Gemini TTS (${settings.voiceGender.label})"
                    )
                    persistProgress(currentStep, 0.74f, "Voiceover အသံဖိုင်များ ပြီးစီးပါပြီ", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "Gemini TTS အသံ ${voicedSegments.size} ခု ပြီးစီးပါပြီ")
                }

                // 6. SYNC TIMELINE
                currentStep = PipelineStepType.SYNC_TIMELINE
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "စာတန်းနှင့် Voiceover အချိန်ကိုက် ညှိနှိုင်းနေသည်...")
                updateProgress(0.77f, "စာတန်းနှင့် အသံ Timeline ချိန်ညှိနေသည်...")
                val timelineResult = VideoProcessor.buildSyncedTimelineAudio(
                    context = context,
                    sourceVideoUri = meta.uri,
                    durationMs = meta.durationMs,
                    segments = voicedSegments,
                    originalAudioMixLevel = overlaySnap.originalAudioMixLevel,
                    voiceVolumeLevel = overlaySnap.voiceVolumeLevel
                )
                persistProgress(currentStep, 0.80f, "အချိန်ကိုက် ချိန်ညှိပြီးပါပြီ", completed = true)
                markStep(currentStep, PipelineStepStatus.COMPLETED, "စာတန်း ${timelineResult.syncedSegments.size} ခု ချိန်ညှိပြီးပါပြီ")

                // 7. RENDER MP4
                currentStep = PipelineStepType.RENDER_VIDEO
                val (expectedW, expectedH) = GlVideoRenderer.resolveOutputDimensions(
                    videoMeta = meta,
                    aspectRatioOption = overlaySnap.aspectRatioOption,
                    qualityOption = overlaySnap.qualityOption
                )
                val outMp4 = File(outDir, "NT_Recap_${System.currentTimeMillis()}.mp4")
                GlVideoRenderer.renderFullLengthRecapMp4(
                    context = context,
                    videoMeta = meta,
                    segments = timelineResult.syncedSegments,
                    timelinePcm = timelineResult.pcm,
                    subtitleConfig = overlaySnap.subtitleConfig,
                    blurConfig = overlaySnap.blurConfig,
                    watermarkConfig = overlaySnap.watermarkConfig,
                    aspectRatioOption = overlaySnap.aspectRatioOption,
                    qualityOption = overlaySnap.qualityOption,
                    outMp4File = outMp4
                ) { renderFrac ->
                    updateProgress(
                        0.80f + renderFrac * 0.16f,
                        "${expectedW}×${expectedH} MP4 ထုတ်လုပ်နေသည် (${(renderFrac * 100).toInt()}%)..."
                    )
                    markStep(
                        currentStep,
                        PipelineStepStatus.IN_PROGRESS,
                        "Video Frame များ Encode လုပ်နေသည် ${(renderFrac * 100).toInt()}%..."
                    )
                }

                updateProgress(0.97f, "MP4 ဖိုင် အရည်အသွေး စစ်ဆေးနေသည်...")
                val verified = VideoProcessor.verifyExportedMp4(
                    file = outMp4,
                    expectedWidth = expectedW,
                    expectedHeight = expectedH,
                    expectedMinDurationMs = meta.durationMs
                )

                jobEntity = jobEntity.copy(
                    currentStageOrdinal = currentStep.ordinal,
                    completedStagesMask = RecapJobRepository.markStageCompleted(jobEntity.completedStagesMask, currentStep),
                    progressFraction = 1.0f,
                    statusHeadline = "ပြီးစီးပါပြီ • ${verified.width}×${verified.height} • ${formatMs(verified.durationMs)}",
                    isRunning = false,
                    isCompleted = true,
                    errorMessage = null,
                    segmentsJson = RecapJobRepository.encodeSegments(timelineResult.syncedSegments),
                    outputVideoPath = outMp4.absolutePath,
                    outputWidth = verified.width,
                    outputHeight = verified.height,
                    outputFileSizeBytes = verified.fileSizeBytes,
                    outputDurationMs = verified.durationMs,
                    voiceoverSummary = "Gemini TTS (${settings.voiceGender.label})"
                )
                lastPersistedJob = jobEntity
                jobRepo.saveJob(jobEntity)

                runCatching { workDir.deleteRecursively() }

                markStep(
                    currentStep,
                    PipelineStepStatus.COMPLETED,
                    "${verified.width}×${verified.height} ${verified.codecSummary} • ${formatMs(verified.durationMs)}"
                )
                updateProgress(1.0f, "ပြီးစီးပါပြီ • ${verified.width}×${verified.height} MP4")

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        hasRecoverableJob = true,
                        overallProgress = 1.0f,
                        exportResult = RecapExportResult(
                            jobId = jobId,
                            outputVideoPath = outMp4.absolutePath,
                            durationMs = verified.durationMs,
                            fileSizeBytes = verified.fileSizeBytes,
                            videoWidth = verified.width,
                            videoHeight = verified.height,
                            codecSummary = verified.codecSummary,
                            aspectRatioOption = overlaySnap.aspectRatioOption,
                            qualityOption = overlaySnap.qualityOption,
                            segments = timelineResult.syncedSegments,
                            voiceoverProviderSummary = "Gemini TTS"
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
        settings: ApiSettings,
        block: suspend (String) -> T
    ): T {
        val primary = settings.activeGroqKey()
        if (primary.isBlank()) {
            throw IllegalStateException("Groq API Key မရှိသေးပါ။ Secure Vault တွင် ထည့်သွင်းပါ။")
        }
        return try {
            block(primary)
        } catch (primaryErr: Exception) {
            val backup = settings.backupGroqKey()
            if (backup.isNullOrBlank()) {
                throw IllegalStateException("Groq ချိတ်ဆက်မှု မအောင်မြင်ပါ (${primaryErr.message})။")
            }
            block(backup)
        }
    }

    fun downloadVideoToGallery() {
        val result = _uiState.value.exportResult ?: return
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
