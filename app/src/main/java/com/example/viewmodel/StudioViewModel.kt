package com.example.viewmodel

import android.app.Application
import android.media.AudioAttributes
import android.media.MediaPlayer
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
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
import com.example.model.DetectedLanguage
import com.example.model.EdgeVoiceCatalog
import com.example.model.LogoConfig
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepType
import com.example.model.PipelineStepUi
import com.example.model.ProviderDiagnosticState
import com.example.model.RecapExportResult
import com.example.model.StudioOverlayConfig
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.ThumbnailFrameCandidate
import com.example.model.ThumbnailOverlayConfig
import com.example.model.TranscriptSegment
import com.example.model.TtsProviderMode
import com.example.model.VideoMeta
import com.example.model.WatermarkConfig
import com.example.network.RecapApiClient
import com.example.network.TranslationBundle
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
import java.util.UUID

data class StudioUiState(
    val videoMeta: VideoMeta? = null,
    val isUploadingVideo: Boolean = false,
    val uploadProgress: Float = 0f,
    val activeToolTab: StudioToolTab? = null,
    val overlayConfig: StudioOverlayConfig = StudioOverlayConfig(),
    val isProcessing: Boolean = false,
    val hasRecoverableJob: Boolean = false,
    val activeJobId: String? = null,
    val overallProgress: Float = 0f,
    val statusHeadline: String = "Ready to start",
    val pipelineSteps: List<PipelineStepUi> = PipelineStepType.entries.map { PipelineStepUi(it) },
    val pipelineError: String? = null,
    val exportResult: RecapExportResult? = null,
    val isSavingVideo: Boolean = false,
    val isSavingThumbnail: Boolean = false,
    val userNotice: String? = null
)

class StudioViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application)
    private val jobRepo = RecapJobRepository(StudioDatabase.getInstance(application).recapJobDao())
    private val apiClient = RecapApiClient()
    private val voiceoverRouter = VoiceoverRouter(apiClient)

    val apiSettings: StateFlow<ApiSettings> = settingsRepo.apiSettingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, ApiSettings())

    private val _uiState = MutableStateFlow(StudioUiState())
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private val _diagnosticState = MutableStateFlow(ProviderDiagnosticState())
    val diagnosticState: StateFlow<ProviderDiagnosticState> = _diagnosticState.asStateFlow()

    private var pipelineJob: Job? = null
    private var previewJob: Job? = null
    private var previewPlayer: MediaPlayer? = null
    private var lastPersistedJob: RecapJobEntity? = null

    init {
        viewModelScope.launch {
            val savedName = settingsRepo.savedWatermarkFlow.first()
            val savedLogo = settingsRepo.savedLogoUriFlow.first()
            val savedMix = settingsRepo.savedAudioMixFlow.first()

            _uiState.update { state ->
                state.copy(
                    overlayConfig = state.overlayConfig.copy(
                        watermarkConfig = if (!savedName.isNullOrBlank()) {
                            state.overlayConfig.watermarkConfig.copy(text = savedName)
                        } else state.overlayConfig.watermarkConfig,
                        logoConfig = if (!savedLogo.isNullOrBlank()) {
                            state.overlayConfig.logoConfig.copy(imageUri = savedLogo)
                        } else state.overlayConfig.logoConfig,
                        originalAudioMixLevel = savedMix ?: state.overlayConfig.originalAudioMixLevel
                    )
                )
            }

            // Recover last persisted recap job if present
            runCatching { jobRepo.cleanupOldJobs(72L) }
            val latestJob = runCatching { jobRepo.getLatestJob() }.getOrNull()
            if (latestJob != null) {
                lastPersistedJob = latestJob
                restoreJobIntoUi(latestJob)
            }

            val currentCfg = settingsRepo.apiSettingsFlow.first()
            val elKey = currentCfg.activeElevenLabsKey()
            if (elKey.isNotBlank()) {
                refreshElevenLabsUsage(elKey)
            }
        }
    }

    private fun restoreJobIntoUi(job: RecapJobEntity) {
        val outFile = job.outputVideoPath?.let { File(it) }
        val thumbFile = job.outputThumbnailPath?.let { File(it) }
        val segments = RecapJobRepository.decodeSegments(job.segmentsJson)
        val hashtags = RecapJobRepository.decodeHashtags(job.hashtagsJson)
        val candidates = RecapJobRepository.decodeCandidates(job.candidateFramesJson)
            .filter { File(it.frameImagePath).exists() }

        val restoredExport = if (job.isCompleted && outFile != null && outFile.exists() && thumbFile != null && thumbFile.exists()) {
            RecapExportResult(
                jobId = job.jobId,
                outputVideoPath = outFile.absolutePath,
                durationMs = job.outputDurationMs.coerceAtLeast(job.videoDurationMs),
                fileSizeBytes = job.outputFileSizeBytes.coerceAtLeast(outFile.length()),
                videoWidth = GlVideoRenderer.OUT_WIDTH,
                videoHeight = GlVideoRenderer.OUT_HEIGHT,
                codecSummary = "H.264 / AAC MP4",
                thumbnailPath = thumbFile.absolutePath,
                thumbnailHeadline = job.thumbnailHeadline,
                thumbnailConfig = ThumbnailOverlayConfig(headlineText = job.thumbnailHeadline),
                candidateFrames = candidates,
                selectedFrameIndex = job.selectedFrameIndex.coerceIn(0, (candidates.size - 1).coerceAtLeast(0)),
                tiktokCaption = job.tiktokCaption,
                hashtags = hashtags,
                segments = segments,
                voiceoverProviderSummary = job.voiceoverSummary.ifBlank { "Free Voiceover" }
            )
        } else null

        val recoveredError = if (job.isRunning) {
            "App closed before finishing ${PipelineStepType.entries.getOrNull(job.currentStageOrdinal)?.label ?: "job"}. Tap Retry to resume from this stage."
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

    override fun onCleared() {
        stopVoicePreview()
        super.onCleared()
    }

    fun clearNotice() {
        _uiState.update { it.copy(userNotice = null) }
    }

    fun onVideoSelected(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isUploadingVideo = true, uploadProgress = 0.25f) }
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
                        exportResult = null,
                        pipelineError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isUploadingVideo = false,
                        uploadProgress = 0f,
                        userNotice = "Could not load video: ${err.message}"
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
            state.copy(
                overlayConfig = state.overlayConfig.copy(
                    subtitleConfig = transform(state.overlayConfig.subtitleConfig)
                )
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

    fun updateLogoConfig(transform: (LogoConfig) -> LogoConfig) {
        _uiState.update { state ->
            val updatedLogo = transform(state.overlayConfig.logoConfig)
            viewModelScope.launch {
                settingsRepo.saveBrandingDefaults(
                    state.overlayConfig.watermarkConfig.text,
                    updatedLogo.imageUri,
                    state.overlayConfig.originalAudioMixLevel
                )
            }
            state.copy(overlayConfig = state.overlayConfig.copy(logoConfig = updatedLogo))
        }
    }

    fun onLogoImagePicked(uri: Uri) {
        val context = getApplication<Application>()
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        updateLogoConfig { it.copy(imageUri = uri.toString()) }
    }

    fun updateWatermarkConfig(transform: (WatermarkConfig) -> WatermarkConfig) {
        _uiState.update { state ->
            val updatedWm = transform(state.overlayConfig.watermarkConfig)
            viewModelScope.launch {
                settingsRepo.saveBrandingDefaults(
                    updatedWm.text,
                    state.overlayConfig.logoConfig.imageUri,
                    state.overlayConfig.originalAudioMixLevel
                )
            }
            state.copy(overlayConfig = state.overlayConfig.copy(watermarkConfig = updatedWm))
        }
    }

    fun updateOriginalAudioMix(level: Float) {
        val clamped = level.coerceIn(0f, 0.5f)
        _uiState.update { state ->
            viewModelScope.launch {
                settingsRepo.saveBrandingDefaults(
                    state.overlayConfig.watermarkConfig.text,
                    state.overlayConfig.logoConfig.imageUri,
                    clamped
                )
            }
            state.copy(overlayConfig = state.overlayConfig.copy(originalAudioMixLevel = clamped))
        }
    }

    fun saveApiSettings(newSettings: ApiSettings, message: String = "Keys & voice settings saved") {
        viewModelScope.launch {
            settingsRepo.saveApiSettings(newSettings)
            _uiState.update { it.copy(userNotice = message) }
            val key = newSettings.activeElevenLabsKey()
            if (key.isNotBlank()) {
                refreshElevenLabsUsage(key)
            } else {
                _diagnosticState.update {
                    it.copy(
                        elevenLabsStatus = "No API key configured",
                        elevenLabsConnected = null,
                        usageInfo = null
                    )
                }
            }
        }
    }

    fun refreshElevenLabsUsage(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            _diagnosticState.update {
                it.copy(
                    elevenLabsStatus = "No ElevenLabs key configured",
                    elevenLabsConnected = null,
                    usageInfo = null
                )
            }
            return
        }
        viewModelScope.launch {
            runCatching { apiClient.fetchElevenLabsUsage(trimmed) }
                .onSuccess { usage ->
                    _diagnosticState.update {
                        it.copy(
                            elevenLabsConnected = !usage.isExhausted,
                            elevenLabsStatus = usage.statusLabel,
                            usageInfo = usage
                        )
                    }
                }
                .onFailure { err ->
                    _diagnosticState.update {
                        it.copy(
                            elevenLabsConnected = false,
                            elevenLabsStatus = err.message ?: "Unable to verify ElevenLabs usage"
                        )
                    }
                }
        }
    }

    fun testProviderConnections(draftSettings: ApiSettings) {
        viewModelScope.launch {
            _diagnosticState.update {
                it.copy(
                    isTesting = true,
                    groq1Status = if (draftSettings.groqKey1.isNotBlank()) "Checking..." else "Not configured",
                    groq2Status = if (draftSettings.groqKey2.isNotBlank()) "Checking..." else "Not configured",
                    assemblyStatus = if (draftSettings.assemblyKey.isNotBlank()) "Checking..." else "Not configured",
                    elevenLabs1Status = if (draftSettings.elevenLabsKey1.isNotBlank()) "Checking..." else "Not configured",
                    elevenLabs2Status = if (draftSettings.elevenLabsKey2.isNotBlank()) "Checking..." else "Not configured",
                    edgeTtsStatus = "Checking Edge TTS...",
                    lastPreviewMessage = null
                )
            }

            // 1. Test Groq Key #1 & #2
            val g1Res = if (draftSettings.groqKey1.isNotBlank()) {
                runCatching { apiClient.testGroqConnection(draftSettings.groqKey1) }
            } else null
            val g2Res = if (draftSettings.groqKey2.isNotBlank()) {
                runCatching { apiClient.testGroqConnection(draftSettings.groqKey2) }
            } else null

            // 2. Test AssemblyAI
            val asmRes = if (draftSettings.assemblyKey.isNotBlank()) {
                runCatching { apiClient.testAssemblyAiConnection(draftSettings.assemblyKey) }
            } else null

            // 3. Test ElevenLabs Key #1 & #2 Free Plan Quota
            val el1Res = if (draftSettings.elevenLabsKey1.isNotBlank()) {
                runCatching { apiClient.fetchElevenLabsUsage(draftSettings.elevenLabsKey1) }
            } else null
            val el2Res = if (draftSettings.elevenLabsKey2.isNotBlank()) {
                runCatching { apiClient.fetchElevenLabsUsage(draftSettings.elevenLabsKey2) }
            } else null

            // 4. Test Edge TTS Burmese Female Voice (my-MM-NilarNeural)
            val context = getApplication<Application>()
            val mmVoice = EdgeVoiceCatalog.defaultMyanmarVoice()
            val tmpFile = File(context.cacheDir, "edge_conn_test_${System.currentTimeMillis()}.mp3")
            val edgeRes = runCatching {
                apiClient.synthesizeWithEdgeTtsFree(
                    text = "မင်္ဂလာပါ။ အသံစမ်းသပ်မှု အောင်မြင်ပါတယ်။",
                    voice = mmVoice,
                    speakingSpeed = draftSettings.speakingSpeed,
                    outputMp3File = tmpFile
                )
            }
            val edgeOk = edgeRes.isSuccess && tmpFile.exists() && tmpFile.length() > 0L
            runCatching { tmpFile.delete() }

            val activeElInfo = when {
                draftSettings.activeElevenLabsIndex == 2 -> el2Res?.getOrNull() ?: el1Res?.getOrNull()
                else -> el1Res?.getOrNull() ?: el2Res?.getOrNull()
            }

            _diagnosticState.update {
                it.copy(
                    isTesting = false,
                    groq1Connected = g1Res?.isSuccess,
                    groq1Status = g1Res?.fold(onSuccess = { s -> s }, onFailure = { e -> e.message ?: "Failed" }) ?: "Not configured",
                    groq2Connected = g2Res?.isSuccess,
                    groq2Status = g2Res?.fold(onSuccess = { s -> s }, onFailure = { e -> e.message ?: "Failed" }) ?: "Not configured",
                    assemblyConnected = asmRes?.isSuccess,
                    assemblyStatus = asmRes?.fold(onSuccess = { s -> s }, onFailure = { e -> e.message ?: "Failed" }) ?: "Not configured",
                    elevenLabs1Connected = el1Res?.map { u -> !u.isExhausted }?.getOrElse { false },
                    elevenLabs1Status = el1Res?.fold(onSuccess = { u -> u.statusLabel }, onFailure = { e -> e.message ?: "Failed" }) ?: "Not configured",
                    elevenLabs2Connected = el2Res?.map { u -> !u.isExhausted }?.getOrElse { false },
                    elevenLabs2Status = el2Res?.fold(onSuccess = { u -> u.statusLabel }, onFailure = { e -> e.message ?: "Failed" }) ?: "Not configured",
                    elevenLabsConnected = activeElInfo?.let { u -> !u.isExhausted },
                    elevenLabsStatus = activeElInfo?.statusLabel ?: "Optional (Edge TTS Free Ready)",
                    usageInfo = activeElInfo ?: it.usageInfo,
                    edgeTtsConnected = edgeOk,
                    edgeTtsStatus = if (edgeOk) "Connected (${mmVoice.id})" else "Unavailable: ${edgeRes.exceptionOrNull()?.message ?: "Failed"}",
                    lastPreviewMessage = "All provider checks finished"
                )
            }
        }
    }

    fun previewVoice(draftSettings: ApiSettings, previewLanguage: DetectedLanguage) {
        stopVoicePreview()
        previewJob = viewModelScope.launch {
            _diagnosticState.update {
                it.copy(
                    isPreviewing = true,
                    lastPreviewMessage = "Synthesizing female ${previewLanguage.label} preview..."
                )
            }
            val sampleText = when (previewLanguage) {
                DetectedLanguage.AMERICAN_ENGLISH ->
                    "One unexpected decision changed everything in that quiet town."
                DetectedLanguage.BRITISH_ENGLISH ->
                    "Nobody realised the true secret until midnight."
                DetectedLanguage.MYANMAR ->
                    "အဲ့ဒီညက သူတို့အားလုံး မထင်မှတ်ထားတဲ့ အမှန်တရားကို တွေ့လိုက်ရပါတယ်။"
            }

            val context = getApplication<Application>()
            val previewFile = File(context.cacheDir, "voice_preview.mp3")
            voiceoverRouter.resetSessionState()

            val result = runCatching {
                voiceoverRouter.synthesizeSegment(
                    text = sampleText,
                    settings = draftSettings,
                    outputMp3File = previewFile,
                    explicitLanguage = previewLanguage
                )
            }

            if (result.isFailure) {
                val err = result.exceptionOrNull()?.message ?: "Voice preview failed"
                _diagnosticState.update {
                    it.copy(
                        isPreviewing = false,
                        lastPreviewMessage = "Preview error: $err"
                    )
                }
                _uiState.update { it.copy(userNotice = err) }
                return@launch
            }

            val outcome = result.getOrThrow()
            _diagnosticState.update {
                it.copy(
                    isPreviewing = true,
                    lastPreviewMessage = "Playing: ${outcome.providerUsed} • ${outcome.voiceIdUsed}"
                )
            }

            if (outcome.providerUsed.contains("ElevenLabs", ignoreCase = true) &&
                draftSettings.activeElevenLabsKey().isNotBlank()
            ) {
                runCatching { apiClient.fetchElevenLabsUsage(draftSettings.activeElevenLabsKey()) }
                    .onSuccess { info ->
                        _diagnosticState.update { it.copy(usageInfo = info, elevenLabsStatus = info.statusLabel) }
                    }
            }

            runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .build()
                    )
                    setDataSource(previewFile.absolutePath)
                    setOnCompletionListener { stopVoicePreview() }
                    setOnErrorListener { _, _, _ ->
                        stopVoicePreview()
                        true
                    }
                    prepare()
                    start()
                }
                previewPlayer = mp
            }.onFailure { err ->
                _diagnosticState.update {
                    it.copy(
                        isPreviewing = false,
                        lastPreviewMessage = "Unable to play audio: ${err.message}"
                    )
                }
            }
        }
    }

    fun stopVoicePreview() {
        previewJob?.cancel()
        previewJob = null
        runCatching {
            previewPlayer?.stop()
            previewPlayer?.release()
        }
        previewPlayer = null
        _diagnosticState.update { it.copy(isPreviewing = false) }
    }

    fun validateKeysBeforeStart(): String? {
        val cfg = apiSettings.value
        if (cfg.assemblyKey.isBlank()) {
            return "Please enter your AssemblyAI Free API Key in Settings first."
        }
        if (cfg.activeGroqKey().isBlank()) {
            return "Please enter at least one Groq Free API Key in Settings first."
        }
        when (cfg.effectiveTtsMode()) {
            TtsProviderMode.ELEVENLABS_ONLY -> {
                if (cfg.activeElevenLabsKey().isBlank()) {
                    return "Manual ElevenLabs mode requires an ElevenLabs Free Plan API Key in Settings."
                }
            }
            TtsProviderMode.EDGE_TTS_ONLY -> {
                if (!cfg.edgeTtsUniversalEnabled) {
                    return "Edge TTS Free is disabled in Settings."
                }
            }
            TtsProviderMode.AUTO -> {
                if (cfg.activeElevenLabsKey().isBlank() && !cfg.edgeTtsUniversalEnabled) {
                    return "Please configure an ElevenLabs API Key or enable Edge TTS Free in Settings."
                }
            }
        }
        return null
    }

    fun cancelPipeline() {
        pipelineJob?.cancel()
        pipelineJob = null
        _uiState.update {
            it.copy(
                isProcessing = false,
                statusHeadline = "Cancelled"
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
        val context = getApplication<Application>()

        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            voiceoverRouter.resetSessionState()

            val jobId = resumeEntity?.jobId ?: "job_${UUID.randomUUID().toString().take(8)}_${System.currentTimeMillis()}"
            var jobEntity = resumeEntity?.copy(isRunning = true, errorMessage = null) ?: RecapJobEntity(
                jobId = jobId,
                videoUriString = meta.uri.toString(),
                videoDisplayName = meta.displayName,
                videoDurationMs = meta.durationMs,
                videoWidth = meta.width,
                videoHeight = meta.height,
                videoRotation = meta.rotation,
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
                    statusHeadline = "Starting NauntToe Studio pipeline...",
                    pipelineError = null,
                    exportResult = null,
                    pipelineSteps = RecapJobRepository.buildStepUiList(jobEntity)
                )
            }

            val workDir = File(context.filesDir, "job_work_$jobId").apply { mkdirs() }
            val outDir = File(context.filesDir, "exports").apply { mkdirs() }
            val framesDir = File(outDir, "frames_$jobId").apply { mkdirs() }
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
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Verifying ${meta.displayName} (${formatMs(meta.durationMs)})")
                    updateProgress(0.06f, "Preparing source ${meta.aspectRatioLabel} video...")
                    persistProgress(currentStep, 0.06f, "Preparing source video...", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "Ready • ${meta.effectiveWidth}×${meta.effectiveHeight} • ${formatMs(meta.durationMs)}")
                }

                // 2. EXTRACT AUDIO
                currentStep = PipelineStepType.EXTRACT_AUDIO
                val wavFile = jobEntity.extractedWavPath?.let { File(it) } ?: File(workDir, "extracted_audio.wav")
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) || !wavFile.exists()) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Extracting audio track to 16kHz WAV...")
                    updateProgress(0.14f, "Extracting original movie audio...")
                    val hasAudio = VideoProcessor.extractAudioToWav(context, meta.uri, wavFile)
                    if (!hasAudio) {
                        throw IllegalStateException("This video has no spoken audio track to transcribe.")
                    }
                    jobEntity = jobEntity.copy(extractedWavPath = wavFile.absolutePath)
                    persistProgress(currentStep, 0.16f, "Audio extracted", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "Audio extracted (${wavFile.length() / 1024} KB WAV)")
                }

                // 3. TRANSCRIBE (AssemblyAI with Speaker Labels + Utterance & Word Timestamps)
                currentStep = PipelineStepType.TRANSCRIBE
                var rawSegments = RecapJobRepository.decodeSegments(jobEntity.segmentsJson)
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) || rawSegments.isEmpty()) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Transcribing with AssemblyAI (utterances & words)...")
                    updateProgress(0.26f, "Uploading audio to AssemblyAI...")
                    rawSegments = apiClient.transcribeWithAssemblyAi(wavFile, settings.assemblyKey) { msg ->
                        markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, msg)
                        updateProgress(0.28f, msg)
                    }
                    if (rawSegments.isEmpty()) {
                        throw IllegalStateException("AssemblyAI detected no spoken dialogue in this video.")
                    }
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(rawSegments))
                    persistProgress(currentStep, 0.34f, "Transcribed ${rawSegments.size} segments", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "${rawSegments.size} timed utterances captured")
                }

                // 4. TRANSLATE (Groq Key 1 -> Key 2 Free Rotation, Everyday Spoken Myanmar Unicode)
                currentStep = PipelineStepType.TRANSLATE
                var bundle: TranslationBundle? = if (
                    RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) &&
                    rawSegments.any { it.burmeseText.isNotBlank() }
                ) {
                    TranslationBundle(
                        segments = rawSegments,
                        thumbnailHeadline = jobEntity.thumbnailHeadline,
                        tiktokCaption = jobEntity.tiktokCaption,
                        hashtags = RecapJobRepository.decodeHashtags(jobEntity.hashtagsJson)
                    )
                } else null

                if (bundle == null) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Localizing into everyday spoken Myanmar Unicode via Groq...")
                    updateProgress(0.42f, "Translating dialogue with Groq...")
                    bundle = runGroqWithRotation(settings) { key ->
                        apiClient.translateAndGenerateMetadataWithGroq(rawSegments, meta.durationMs, key)
                    }
                    jobEntity = jobEntity.copy(
                        segmentsJson = RecapJobRepository.encodeSegments(bundle.segments),
                        thumbnailHeadline = bundle.thumbnailHeadline,
                        tiktokCaption = bundle.tiktokCaption,
                        hashtagsJson = RecapJobRepository.encodeHashtags(bundle.hashtags)
                    )
                    persistProgress(currentStep, 0.48f, "Burmese script & tags ready", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "Myanmar Unicode script ready (${bundle.segments.size} lines)")
                }

                // 5. TIMELINE & CAPTION
                currentStep = PipelineStepType.TIMELINE_CAPTION
                var alignedSegments = RecapJobRepository.decodeSegments(jobEntity.segmentsJson)
                if (!RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep)) {
                    markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Aligning utterance timeline & TikTok metadata...")
                    updateProgress(0.52f, "Syncing dialogue windows...")
                    val clampedBase = bundle.segments.mapIndexed { idx, seg ->
                        val clampedStart = seg.startMs.coerceIn(0L, maxOf(0L, meta.durationMs - 500L))
                        val clampedEnd = seg.endMs.coerceIn(clampedStart + 400L, meta.durationMs)
                        seg.copy(index = idx, startMs = clampedStart, endMs = clampedEnd)
                    }
                    alignedSegments = LanguageAndVoiceRouter.normalizeAndSplitMixedSegments(
                        segments = clampedBase,
                        preferredAccent = settings.englishAccent
                    )
                    jobEntity = jobEntity.copy(segmentsJson = RecapJobRepository.encodeSegments(alignedSegments))
                    persistProgress(currentStep, 0.54f, "Timeline & caption aligned", completed = true)
                    markStep(
                        currentStep,
                        PipelineStepStatus.COMPLETED,
                        "Timeline aligned (${alignedSegments.size} lines) • ${bundle.hashtags.size} tags"
                    )
                }

                // 6. SUBTITLES & CONSISTENT FEMALE VOICEOVER + DURATION CHECK & GROQ CONDENSATION
                currentStep = PipelineStepType.SUBTITLES
                val voicedSegments = mutableListOf<TranscriptSegment>()
                val providersSeen = linkedSetOf<String>()
                var fallbackUsed = false

                if (RecapJobRepository.isStageCompleted(jobEntity.completedStagesMask, currentStep) &&
                    alignedSegments.isNotEmpty() &&
                    alignedSegments.all { !it.voiceAudioPath.isNullOrBlank() && File(it.voiceAudioPath!!).exists() }
                ) {
                    voicedSegments.addAll(alignedSegments)
                    voicedSegments.forEach { if (it.providerUsed.isNotBlank()) providersSeen.add(it.providerUsed) }
                } else {
                    markStep(
                        currentStep,
                        PipelineStepStatus.IN_PROGRESS,
                        "Synthesizing consistent female voiceover (${settings.effectiveTtsMode().shortLabel})..."
                    )
                    for (i in alignedSegments.indices) {
                        var seg = alignedSegments[i]
                        val mp3File = File(workDir, "vo_$i.mp3")
                        var textToSpeak = seg.burmeseText.ifBlank { seg.originalText }

                        var outcome = voiceoverRouter.synthesizeSegment(
                            text = textToSpeak,
                            settings = settings,
                            outputMp3File = mp3File,
                            explicitLanguage = seg.detectedLanguage
                        )
                        var measuredMs = VideoProcessor.measureAudioDurationMs(mp3File.absolutePath)

                        val nextStart = alignedSegments.getOrNull(i + 1)?.startMs ?: meta.durationMs
                        val availableWindowMs = (nextStart - seg.startMs - 80L).coerceAtLeast(900L)

                        // If spoken Burmese duration exceeds available dialogue window beyond natural speed,
                        // condense concisely via Groq and re-synthesize once so timing stays natural.
                        if (measuredMs > (availableWindowMs * 1.18).toLong() && textToSpeak.length > 14) {
                            markStep(
                                currentStep,
                                PipelineStepStatus.IN_PROGRESS,
                                "Fitting line ${i + 1}/${alignedSegments.size} (${measuredMs}ms > ${availableWindowMs}ms)..."
                            )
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
                                    outputMp3File = mp3File,
                                    explicitLanguage = seg.detectedLanguage
                                )
                                measuredMs = VideoProcessor.measureAudioDurationMs(mp3File.absolutePath)
                            }
                        }

                        providersSeen.add(outcome.providerUsed)
                        if (outcome.fallbackTriggered) fallbackUsed = true

                        voicedSegments.add(
                            seg.copy(
                                burmeseText = textToSpeak,
                                voiceAudioPath = mp3File.absolutePath,
                                measuredAudioDurationMs = measuredMs,
                                detectedLanguage = outcome.detectedLanguage,
                                providerUsed = outcome.providerUsed,
                                voiceIdUsed = outcome.voiceIdUsed
                            )
                        )

                        val stepFrac = (i + 1).toFloat() / alignedSegments.size.toFloat()
                        updateProgress(
                            0.54f + stepFrac * 0.20f,
                            "Voiceover ${i + 1}/${alignedSegments.size} (${outcome.providerUsed})..."
                        )
                    }

                    val summaryText = buildProviderSummary(providersSeen, fallbackUsed, settings)
                    jobEntity = jobEntity.copy(
                        segmentsJson = RecapJobRepository.encodeSegments(voicedSegments),
                        voiceoverSummary = summaryText
                    )
                    persistProgress(currentStep, 0.74f, "Voiceover clips ready", completed = true)
                    markStep(currentStep, PipelineStepStatus.COMPLETED, "${voicedSegments.size} female clips measured & ready • $summaryText")
                }

                val providerSummary = buildProviderSummary(providersSeen, fallbackUsed, settings)

                if (settings.activeElevenLabsKey().isNotBlank()) {
                    refreshElevenLabsUsage(settings.activeElevenLabsKey())
                }

                // 7. RENDER VIDEO (Verified 1080x1920 MP4 + Groq Vision AI Best Frame Thumbnail)
                currentStep = PipelineStepType.RENDER_VIDEO
                val stateSnap = _uiState.value
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Mixing voiceover + ${((stateSnap.overlayConfig.originalAudioMixLevel) * 100).toInt()}% source audio...")
                updateProgress(0.76f, "Building full-length audio timeline...")

                val timelineResult = VideoProcessor.buildSyncedTimelineAudio(
                    context = context,
                    sourceVideoUri = meta.uri,
                    durationMs = meta.durationMs,
                    segments = voicedSegments,
                    originalAudioMixLevel = stateSnap.overlayConfig.originalAudioMixLevel
                )

                val outMp4 = File(outDir, "NauntToe_Recap_${System.currentTimeMillis()}.mp4")
                GlVideoRenderer.renderFullLengthRecapMp4(
                    context = context,
                    videoMeta = meta,
                    segments = timelineResult.syncedSegments,
                    timelinePcm = timelineResult.pcm,
                    subtitleConfig = stateSnap.overlayConfig.subtitleConfig,
                    blurConfig = stateSnap.overlayConfig.blurConfig,
                    logoConfig = stateSnap.overlayConfig.logoConfig,
                    watermarkConfig = stateSnap.overlayConfig.watermarkConfig,
                    outMp4File = outMp4
                ) { renderFrac ->
                    updateProgress(
                        0.78f + renderFrac * 0.16f,
                        "Rendering 1080×1920 MP4 (${(renderFrac * 100).toInt()}%)..."
                    )
                    markStep(
                        currentStep,
                        PipelineStepStatus.IN_PROGRESS,
                        "Encoding 1080×1920 frames ${(renderFrac * 100).toInt()}%..."
                    )
                }

                // Strict final MP4 validation (file non-empty, H.264 + AAC streams, 1080x1920, duration)
                updateProgress(0.95f, "Verifying exported 1080×1920 MP4 streams...")
                val verified = VideoProcessor.verifyExportedMp4(
                    file = outMp4,
                    expectedWidth = GlVideoRenderer.OUT_WIDTH,
                    expectedHeight = GlVideoRenderer.OUT_HEIGHT,
                    expectedMinDurationMs = meta.durationMs
                )

                // Extract 8 frames -> Groq Vision selects best representative movie frame
                updateProgress(0.97f, "Selecting best movie frame via Groq Vision...")
                val candidateFrames = VideoProcessor.extractThumbnailCandidates(
                    context = context,
                    videoUri = meta.uri,
                    durationMs = meta.durationMs,
                    framesDir = framesDir,
                    count = 8
                )
                val storySummary = "${bundle.thumbnailHeadline}\n${bundle.tiktokCaption}"
                val bestFrameIdx = if (candidateFrames.isNotEmpty()) {
                    runCatching {
                        runGroqWithRotation(settings) { key ->
                            apiClient.selectBestThumbnailFrameWithGroqVision(
                                frameFiles = candidateFrames.map { File(it.frameImagePath) },
                                storyContext = storySummary,
                                apiKey = key
                            )
                        }
                    }.getOrDefault(0).coerceIn(0, candidateFrames.lastIndex)
                } else 0

                val thumbConfig = ThumbnailOverlayConfig(headlineText = bundle.thumbnailHeadline)
                val thumbFile = File(outDir, "NauntToe_Thumb_${System.currentTimeMillis()}.png")
                val selectedCandidate = candidateFrames.getOrNull(bestFrameIdx)
                if (selectedCandidate != null) {
                    VideoProcessor.renderThumbnailFromFrame(
                        context = context,
                        framePath = selectedCandidate.frameImagePath,
                        config = thumbConfig,
                        outPngFile = thumbFile
                    )
                }

                jobEntity = jobEntity.copy(
                    currentStageOrdinal = currentStep.ordinal,
                    completedStagesMask = RecapJobRepository.markStageCompleted(jobEntity.completedStagesMask, currentStep),
                    progressFraction = 1.0f,
                    statusHeadline = "Complete • 1080×1920 • ${formatMs(verified.durationMs)}",
                    isRunning = false,
                    isCompleted = true,
                    errorMessage = null,
                    segmentsJson = RecapJobRepository.encodeSegments(timelineResult.syncedSegments),
                    candidateFramesJson = RecapJobRepository.encodeCandidates(candidateFrames),
                    selectedFrameIndex = bestFrameIdx,
                    outputVideoPath = outMp4.absolutePath,
                    outputFileSizeBytes = verified.fileSizeBytes,
                    outputDurationMs = verified.durationMs,
                    outputThumbnailPath = thumbFile.absolutePath,
                    voiceoverSummary = providerSummary
                )
                lastPersistedJob = jobEntity
                jobRepo.saveJob(jobEntity)

                // Clean temporary WAV & voiceover clips cleanly now that MP4 is verified
                runCatching { workDir.deleteRecursively() }

                markStep(
                    currentStep,
                    PipelineStepStatus.COMPLETED,
                    "Verified ${verified.width}×${verified.height} ${verified.codecSummary} • ${formatMs(verified.durationMs)}"
                )
                updateProgress(1.0f, "Complete • $providerSummary • ${formatMs(verified.durationMs)}")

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
                            thumbnailPath = thumbFile.absolutePath,
                            thumbnailHeadline = bundle.thumbnailHeadline,
                            thumbnailConfig = thumbConfig,
                            candidateFrames = candidateFrames,
                            selectedFrameIndex = bestFrameIdx,
                            tiktokCaption = bundle.tiktokCaption,
                            hashtags = bundle.hashtags,
                            segments = timelineResult.syncedSegments,
                            voiceoverProviderSummary = providerSummary
                        )
                    )
                }
            } catch (ce: CancellationException) {
                jobEntity = jobEntity.copy(
                    isRunning = false,
                    statusHeadline = "Cancelled at ${currentStep.label}"
                )
                lastPersistedJob = jobEntity
                runCatching { jobRepo.saveJob(jobEntity) }
                throw ce
            } catch (e: Exception) {
                val msg = e.message ?: "Unknown processing error"
                markStep(currentStep, PipelineStepStatus.FAILED, msg)
                jobEntity = jobEntity.copy(
                    currentStageOrdinal = currentStep.ordinal,
                    isRunning = false,
                    errorMessage = msg,
                    statusHeadline = "Stopped at ${currentStep.label}"
                )
                lastPersistedJob = jobEntity
                runCatching { jobRepo.saveJob(jobEntity) }

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        hasRecoverableJob = true,
                        pipelineError = msg,
                        statusHeadline = "Error at ${currentStep.label}"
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
            throw IllegalStateException("Groq API Key is missing. Add at least one Groq key in Settings.")
        }
        return try {
            block(primary)
        } catch (primaryErr: Exception) {
            val backup = settings.backupGroqKey()
            if (backup.isNullOrBlank()) {
                throw IllegalStateException("Groq quota/request failed (${primaryErr.message}). Add a backup Groq Key #2 or retry later.")
            }
            try {
                block(backup)
            } catch (backupErr: Exception) {
                throw IllegalStateException("All configured free Groq keys reached quota or failed: ${backupErr.message}")
            }
        }
    }

    private fun buildProviderSummary(
        providersSeen: Set<String>,
        fallbackUsed: Boolean,
        settings: ApiSettings
    ): String {
        return when {
            providersSeen.isEmpty() -> settings.effectiveTtsMode().shortLabel
            fallbackUsed && providersSeen.any { it.contains("ElevenLabs") } ->
                "ElevenLabs Free → Edge TTS (Auto Fallback)"
            else -> providersSeen.joinToString(" + ")
        }
    }

    fun downloadVideoToGallery() {
        val result = _uiState.value.exportResult ?: return
        if (_uiState.value.isSavingVideo) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingVideo = true) }
            runCatching {
                val file = File(result.outputVideoPath)
                val name = "NauntToe_Recap_${System.currentTimeMillis()}.mp4"
                VideoProcessor.saveVideoToGallery(getApplication(), file, name)
            }.onSuccess { savedUri ->
                _uiState.update {
                    it.copy(
                        isSavingVideo = false,
                        exportResult = it.exportResult?.copy(savedVideoUri = savedUri),
                        userNotice = "Saved 1080×1920 MP4 (${formatMs(result.durationMs)}) to Gallery"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSavingVideo = false,
                        userNotice = "Failed to save video: ${err.message}"
                    )
                }
            }
        }
    }

    fun downloadThumbnailToGallery() {
        val result = _uiState.value.exportResult ?: return
        if (_uiState.value.isSavingThumbnail) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingThumbnail = true) }
            runCatching {
                val file = File(result.thumbnailPath)
                val name = "NauntToe_Thumb_9x16_${System.currentTimeMillis()}.png"
                VideoProcessor.saveThumbnailToGallery(getApplication(), file, name)
            }.onSuccess { savedUri ->
                _uiState.update {
                    it.copy(
                        isSavingThumbnail = false,
                        exportResult = it.exportResult?.copy(savedThumbnailUri = savedUri),
                        userNotice = "9:16 Thumbnail saved to Gallery"
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSavingThumbnail = false,
                        userNotice = "Failed to save thumbnail: ${err.message}"
                    )
                }
            }
        }
    }

    fun updateThumbnailCustomization(
        selectedFrameIndex: Int,
        config: ThumbnailOverlayConfig
    ) {
        val currentResult = _uiState.value.exportResult ?: return
        val candidate = currentResult.candidateFrames.getOrNull(selectedFrameIndex)
            ?: currentResult.candidateFrames.firstOrNull()
            ?: return

        viewModelScope.launch {
            val context = getApplication<Application>()
            val newThumbFile = File(context.filesDir, "exports/NauntToe_Thumb_${System.currentTimeMillis()}.png")
            val ok = VideoProcessor.renderThumbnailFromFrame(
                context = context,
                framePath = candidate.frameImagePath,
                config = config,
                outPngFile = newThumbFile
            )
            if (ok) {
                _uiState.update {
                    it.copy(
                        exportResult = it.exportResult?.copy(
                            thumbnailPath = newThumbFile.absolutePath,
                            thumbnailHeadline = config.headlineText,
                            thumbnailConfig = config,
                            selectedFrameIndex = selectedFrameIndex.coerceIn(0, currentResult.candidateFrames.lastIndex),
                            savedThumbnailUri = null
                        ),
                        userNotice = "9:16 Thumbnail updated"
                    )
                }
                lastPersistedJob?.let { job ->
                    val updated = job.copy(
                        thumbnailHeadline = config.headlineText,
                        selectedFrameIndex = selectedFrameIndex,
                        outputThumbnailPath = newThumbFile.absolutePath
                    )
                    lastPersistedJob = updated
                    runCatching { jobRepo.saveJob(updated) }
                }
            }
        }
    }

    fun updateTikTokCaptionAndHashtags(caption: String, hashtagsText: String) {
        val tags = hashtagsText
            .split(Regex("\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { if (it.startsWith("#")) it else "#$it" }
            .distinct()

        _uiState.update { state ->
            state.copy(
                exportResult = state.exportResult?.copy(
                    tiktokCaption = caption,
                    hashtags = tags
                )
            )
        }
        viewModelScope.launch {
            lastPersistedJob?.let { job ->
                val updated = job.copy(
                    tiktokCaption = caption,
                    hashtagsJson = RecapJobRepository.encodeHashtags(tags)
                )
                lastPersistedJob = updated
                runCatching { jobRepo.saveJob(updated) }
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
    return String.format(java.util.Locale.US, "%02d:%02d", min, sec)
}
