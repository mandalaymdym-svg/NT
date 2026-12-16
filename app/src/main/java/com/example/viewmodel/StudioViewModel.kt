package com.example.viewmodel

import android.app.Application
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.audio.LanguageAndVoiceRouter
import com.example.audio.VoiceoverRouter
import com.example.data.SettingsRepository
import com.example.media.GlVideoRenderer
import com.example.media.VideoProcessor
import com.example.model.ApiSettings
import com.example.model.BlurOverlayConfig
import com.example.model.DetectedLanguage
import com.example.model.EdgeVoiceCatalog
import com.example.model.LlmEngine
import com.example.model.LogoConfig
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepType
import com.example.model.PipelineStepUi
import com.example.model.ProviderDiagnosticState
import com.example.model.RecapExportResult
import com.example.model.SttEngine
import com.example.model.StudioToolTab
import com.example.model.SubtitleConfig
import com.example.model.TranscriptSegment
import com.example.model.TtsProviderMode
import com.example.model.VideoMeta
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

data class StudioUiState(
    val videoMeta: VideoMeta? = null,
    val activeToolTab: StudioToolTab? = null,
    val subtitleConfig: SubtitleConfig = SubtitleConfig(),
    val blurConfig: BlurOverlayConfig = BlurOverlayConfig(),
    val logoConfig: LogoConfig = LogoConfig(),
    val watermarkConfig: WatermarkConfig = WatermarkConfig(),
    val isProcessing: Boolean = false,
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

    init {
        viewModelScope.launch {
            val savedName = settingsRepo.savedWatermarkFlow.first()
            val savedLogo = settingsRepo.savedLogoUriFlow.first()
            _uiState.update { state ->
                state.copy(
                    watermarkConfig = if (!savedName.isNullOrBlank()) {
                        state.watermarkConfig.copy(text = savedName)
                    } else state.watermarkConfig,
                    logoConfig = if (!savedLogo.isNullOrBlank()) {
                        state.logoConfig.copy(imageUri = savedLogo)
                    } else state.logoConfig
                )
            }
            val currentCfg = settingsRepo.apiSettingsFlow.first()
            val elKey = currentCfg.activeElevenLabsKey()
            if (elKey.isNotBlank()) {
                refreshElevenLabsUsage(elKey)
            }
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
            runCatching {
                val context = getApplication<Application>()
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                VideoProcessor.inspectVideo(context, uri)
            }.onSuccess { meta ->
                _uiState.update {
                    it.copy(
                        videoMeta = meta,
                        exportResult = null,
                        pipelineError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(userNotice = "Could not load video: ${err.message}")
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
        _uiState.update { it.copy(subtitleConfig = transform(it.subtitleConfig)) }
    }

    fun updateBlurConfig(transform: (BlurOverlayConfig) -> BlurOverlayConfig) {
        _uiState.update { it.copy(blurConfig = transform(it.blurConfig)) }
    }

    fun updateLogoConfig(transform: (LogoConfig) -> LogoConfig) {
        _uiState.update { state ->
            val updated = transform(state.logoConfig)
            viewModelScope.launch {
                settingsRepo.saveBrandingDefaults(state.watermarkConfig.text, updated.imageUri)
            }
            state.copy(logoConfig = updated)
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
            val updated = transform(state.watermarkConfig)
            viewModelScope.launch {
                settingsRepo.saveBrandingDefaults(updated.text, state.logoConfig.imageUri)
            }
            state.copy(watermarkConfig = updated)
        }
    }

    fun saveApiSettings(newSettings: ApiSettings, message: String = "Settings saved") {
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

    fun quickSwitchApiSettings(transform: (ApiSettings) -> ApiSettings) {
        viewModelScope.launch {
            val updated = transform(apiSettings.value)
            settingsRepo.saveApiSettings(updated)
        }
    }

    fun refreshElevenLabsUsage(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            _diagnosticState.update {
                it.copy(
                    elevenLabsStatus = "No ElevenLabs key configured",
                    elevenLabsConnected = false,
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
                    elevenLabsStatus = "Checking ElevenLabs Free...",
                    edgeTtsStatus = "Checking Edge TTS Free...",
                    lastPreviewMessage = null
                )
            }

            // 1. Test ElevenLabs Free Plan API & Quota
            val elevenKey = draftSettings.activeElevenLabsKey()
            var elevenConnected = false
            var elevenStatus = "No ElevenLabs Free key entered"
            var usageInfo = _diagnosticState.value.usageInfo
            if (elevenKey.isNotBlank()) {
                val res = runCatching { apiClient.fetchElevenLabsUsage(elevenKey) }
                if (res.isSuccess) {
                    val info = res.getOrThrow()
                    usageInfo = info
                    elevenConnected = !info.isExhausted
                    elevenStatus = if (info.isExhausted) {
                        "Exhausted (${info.characterCount}/${info.characterLimit})"
                    } else {
                        "Connected • ${info.remainingCharacters} chars left (${info.tier})"
                    }
                } else {
                    elevenConnected = false
                    elevenStatus = res.exceptionOrNull()?.message ?: "ElevenLabs connection failed"
                }
            }

            // 2. Test Edge TTS Free connection with active English voice
            val context = getApplication<Application>()
            val testVoice = EdgeVoiceCatalog.findById(draftSettings.selectedEnglishVoiceId)
                ?: EdgeVoiceCatalog.defaultEnglishVoice(draftSettings.englishAccent, draftSettings.voiceGender)
            val tmpFile = File(context.cacheDir, "edge_conn_test_${System.currentTimeMillis()}.mp3")
            val edgeRes = runCatching {
                apiClient.synthesizeWithEdgeTtsFree(
                    text = "Voice connection test successful.",
                    voice = testVoice,
                    speakingSpeed = draftSettings.speakingSpeed,
                    outputMp3File = tmpFile
                )
            }
            runCatching { tmpFile.delete() }
            val edgeConnected = edgeRes.isSuccess && tmpFile.length() >= 0L
            val edgeStatus = if (edgeRes.isSuccess) {
                "Connected (${testVoice.id})"
            } else {
                "Unavailable: ${edgeRes.exceptionOrNull()?.message ?: "Connection failed"}"
            }

            _diagnosticState.update {
                it.copy(
                    isTesting = false,
                    elevenLabsConnected = elevenConnected,
                    elevenLabsStatus = elevenStatus,
                    edgeTtsConnected = edgeConnected,
                    edgeTtsStatus = edgeStatus,
                    usageInfo = usageInfo,
                    lastPreviewMessage = "Connection test completed"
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
                    lastPreviewMessage = "Synthesizing ${previewLanguage.label} preview..."
                )
            }
            val sampleText = when (previewLanguage) {
                DetectedLanguage.AMERICAN_ENGLISH ->
                    "One unexpected decision changed everything in that quiet town."
                DetectedLanguage.BRITISH_ENGLISH ->
                    "Nobody realised the true colour of his secret until midnight."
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

            // Refresh usage if ElevenLabs ran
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
                    setOnCompletionListener {
                        stopVoicePreview()
                    }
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
        val hasSttKey = cfg.assemblyKey.isNotBlank() ||
            cfg.activeGroqKey().isNotBlank() ||
            cfg.geminiApiKey.isNotBlank()
        if (!hasSttKey) {
            return "Please set a Groq, AssemblyAI, or Gemini Free Plan API Key in Settings first."
        }
        val hasLlmKey = cfg.activeGroqKey().isNotBlank() || cfg.geminiApiKey.isNotBlank()
        if (!hasLlmKey) {
            return "Please set a Groq API Key or Gemini Free Plan Key in Settings first."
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
        val settings = apiSettings.value
        val context = getApplication<Application>()

        pipelineJob?.cancel()
        pipelineJob = viewModelScope.launch {
            voiceoverRouter.resetSessionState()
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    overallProgress = 0.02f,
                    statusHeadline = "Starting NT Recap Studio pipeline...",
                    pipelineError = null,
                    exportResult = null,
                    pipelineSteps = PipelineStepType.entries.map { step -> PipelineStepUi(step) }
                )
            }

            val workDir = File(context.cacheDir, "recap_work_${System.currentTimeMillis()}").apply {
                mkdirs()
            }
            var currentStep = PipelineStepType.UPLOAD

            try {
                // 1. UPLOAD / PREPARE VIDEO
                markStep(PipelineStepType.UPLOAD, PipelineStepStatus.IN_PROGRESS, "Inspecting ${meta.displayName} (${formatMs(meta.durationMs)})")
                updateProgress(0.06f, "Preparing full ${formatMs(meta.durationMs)} video...")
                val wavFile = File(workDir, "extracted_audio.wav")
                markStep(PipelineStepType.UPLOAD, PipelineStepStatus.COMPLETED, "Ready • ${meta.width}x${meta.height} • ${formatMs(meta.durationMs)}")

                // 2. EXTRACT AUDIO
                currentStep = PipelineStepType.EXTRACT_AUDIO
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Decoding original audio track...")
                updateProgress(0.14f, "Extracting audio for transcription...")
                val hasAudio = VideoProcessor.extractAudioToWav(context, meta.uri, wavFile)
                if (!hasAudio) {
                    throw IllegalStateException("This video has no spoken audio track to transcribe.")
                }
                markStep(currentStep, PipelineStepStatus.COMPLETED, "Audio extracted (${wavFile.length() / 1024} KB WAV)")

                // 3. TRANSCRIBE
                currentStep = PipelineStepType.TRANSCRIBE
                val useAssembly = (settings.sttEngine == SttEngine.ASSEMBLY_AI && settings.assemblyKey.isNotBlank()) ||
                    (settings.activeGroqKey().isBlank() && settings.assemblyKey.isNotBlank())
                markStep(
                    currentStep,
                    PipelineStepStatus.IN_PROGRESS,
                    if (useAssembly) "Uploading & transcribing with AssemblyAI..." else "Transcribing with Groq Whisper..."
                )
                updateProgress(0.28f, "Transcribing speech with timestamps...")

                val sttStatusUpdate: (String) -> Unit = { msg ->
                    markStep(PipelineStepType.TRANSCRIBE, PipelineStepStatus.IN_PROGRESS, msg)
                    updateProgress(0.30f, msg)
                }

                val rawSegments: List<TranscriptSegment> = if (useAssembly && settings.assemblyKey.isNotBlank()) {
                    try {
                        apiClient.transcribeWithAssemblyAi(wavFile, settings.assemblyKey, sttStatusUpdate)
                    } catch (assemblyErr: Exception) {
                        val groqKey = settings.activeGroqKey()
                        when {
                            groqKey.isNotBlank() -> apiClient.transcribeWithGroqWhisper(wavFile, groqKey, sttStatusUpdate)
                            settings.geminiApiKey.isNotBlank() -> apiClient.transcribeWithGemini(wavFile, settings.geminiApiKey)
                            else -> throw assemblyErr
                        }
                    }
                } else if (settings.activeGroqKey().isNotBlank()) {
                    val key = settings.activeGroqKey()
                    try {
                        apiClient.transcribeWithGroqWhisper(wavFile, key, sttStatusUpdate)
                    } catch (e: Exception) {
                        val backup = settings.backupGroqKey()
                        when {
                            backup != null -> apiClient.transcribeWithGroqWhisper(wavFile, backup, sttStatusUpdate)
                            settings.assemblyKey.isNotBlank() -> apiClient.transcribeWithAssemblyAi(wavFile, settings.assemblyKey, sttStatusUpdate)
                            settings.geminiApiKey.isNotBlank() -> apiClient.transcribeWithGemini(wavFile, settings.geminiApiKey)
                            else -> throw e
                        }
                    }
                } else if (settings.geminiApiKey.isNotBlank()) {
                    sttStatusUpdate("Transcribing audio via Gemini Free Plan...")
                    apiClient.transcribeWithGemini(wavFile, settings.geminiApiKey)
                } else {
                    throw IllegalStateException("Groq, AssemblyAI, or Gemini API Key is missing.")
                }

                if (rawSegments.isEmpty()) {
                    throw IllegalStateException("No speech detected in the video audio.")
                }
                markStep(currentStep, PipelineStepStatus.COMPLETED, "${rawSegments.size} timed speech segments captured")

                // 4. TRANSLATE (Everyday spoken Burmese matched to video seconds)
                currentStep = PipelineStepType.TRANSLATE
                val useGemini = (settings.llmEngine == LlmEngine.GEMINI_FREE && settings.geminiApiKey.isNotBlank()) ||
                    settings.activeGroqKey().isBlank()
                markStep(
                    currentStep,
                    PipelineStepStatus.IN_PROGRESS,
                    if (useGemini) "Translating to natural Burmese via Gemini..." else "Translating to natural Burmese via Groq Llama..."
                )
                updateProgress(0.42f, "Writing everyday spoken Burmese script...")

                val bundle = if (useGemini && settings.geminiApiKey.isNotBlank()) {
                    apiClient.translateAndGenerateMetadataWithGemini(rawSegments, meta.durationMs, settings.geminiApiKey)
                } else {
                    val key = settings.activeGroqKey()
                    if (key.isBlank()) throw IllegalStateException("Groq or Gemini API Key is required for translation.")
                    try {
                        apiClient.translateAndGenerateMetadataWithGroq(rawSegments, meta.durationMs, key)
                    } catch (e: Exception) {
                        val backup = settings.backupGroqKey()
                        val backupResult = if (backup != null) {
                            runCatching {
                                apiClient.translateAndGenerateMetadataWithGroq(rawSegments, meta.durationMs, backup)
                            }.getOrNull()
                        } else null

                        backupResult ?: if (settings.geminiApiKey.isNotBlank()) {
                            apiClient.translateAndGenerateMetadataWithGemini(rawSegments, meta.durationMs, settings.geminiApiKey)
                        } else {
                            throw e
                        }
                    }
                }
                markStep(currentStep, PipelineStepStatus.COMPLETED, "Dialogue script ready (${bundle.segments.size} lines)")

                // 5. TIMELINE & CAPTION (Including Mixed-Language Chronological Split)
                currentStep = PipelineStepType.TIMELINE_CAPTION
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Detecting segment languages & crafting TikTok hashtags...")
                updateProgress(0.50f, "Aligning segments to ${formatMs(meta.durationMs)} timeline...")
                val clampedBase = bundle.segments.mapIndexed { idx, seg ->
                    val clampedStart = seg.startMs.coerceIn(0L, maxOf(0L, meta.durationMs - 500L))
                    val clampedEnd = seg.endMs.coerceIn(clampedStart + 400L, meta.durationMs)
                    seg.copy(index = idx, startMs = clampedStart, endMs = clampedEnd)
                }
                val alignedSegments = LanguageAndVoiceRouter.normalizeAndSplitMixedSegments(
                    segments = clampedBase,
                    preferredAccent = settings.englishAccent
                )
                markStep(
                    currentStep,
                    PipelineStepStatus.COMPLETED,
                    "Timeline synced (${alignedSegments.size} language segments) • ${bundle.hashtags.size} hashtags ready"
                )

                // 6. SUBTITLES & VOICEOVER (ElevenLabs Free Priority -> Edge TTS Free Fallback)
                currentStep = PipelineStepType.SUBTITLES_VOICEOVER
                markStep(
                    currentStep,
                    PipelineStepStatus.IN_PROGRESS,
                    "Synthesizing voiceover (${settings.effectiveTtsMode().shortLabel})..."
                )
                val voicedSegments = mutableListOf<TranscriptSegment>()
                val providersSeen = linkedSetOf<String>()
                var fallbackUsed = false

                for (i in alignedSegments.indices) {
                    val seg = alignedSegments[i]
                    val mp3File = File(workDir, "vo_$i.mp3")
                    val textToSpeak = seg.burmeseText.ifBlank { seg.originalText }

                    val outcome = voiceoverRouter.synthesizeSegment(
                        text = textToSpeak,
                        settings = settings,
                        outputMp3File = mp3File,
                        explicitLanguage = seg.detectedLanguage
                    )
                    providersSeen.add(outcome.providerUsed)
                    if (outcome.fallbackTriggered) fallbackUsed = true

                    voicedSegments.add(
                        seg.copy(
                            voiceAudioPath = mp3File.absolutePath,
                            detectedLanguage = outcome.detectedLanguage,
                            providerUsed = outcome.providerUsed,
                            voiceIdUsed = outcome.voiceIdUsed
                        )
                    )

                    val stepFrac = (i + 1).toFloat() / alignedSegments.size.toFloat()
                    updateProgress(
                        0.50f + stepFrac * 0.22f,
                        "Voiceover ${i + 1}/${alignedSegments.size} (${outcome.providerUsed})..."
                    )
                    markStep(
                        currentStep,
                        PipelineStepStatus.IN_PROGRESS,
                        "Synthesized ${i + 1}/${alignedSegments.size} • ${outcome.providerUsed} (${outcome.detectedLanguage.label})"
                    )
                }

                val providerSummary = when {
                    providersSeen.isEmpty() -> settings.effectiveTtsMode().shortLabel
                    fallbackUsed && providersSeen.any { it.contains("ElevenLabs") } ->
                        "ElevenLabs Free → Edge TTS (Auto Fallback)"
                    else -> providersSeen.joinToString(" + ")
                }

                if (settings.activeElevenLabsKey().isNotBlank()) {
                    refreshElevenLabsUsage(settings.activeElevenLabsKey())
                }

                markStep(
                    currentStep,
                    PipelineStepStatus.COMPLETED,
                    "${voicedSegments.size} clips ready • Provider: $providerSummary"
                )

                // 7. RENDER VIDEO (Full-Length 9:16 MP4 with Audio-Synced Subtitles)
                currentStep = PipelineStepType.RENDER_VIDEO
                markStep(currentStep, PipelineStepStatus.IN_PROGRESS, "Normalizing audio & syncing subtitles...")
                updateProgress(0.74f, "Building full-length audio timeline...")

                val timelineResult = VideoProcessor.buildSyncedTimelineAudio(
                    context = context,
                    sourceVideoUri = meta.uri,
                    durationMs = meta.durationMs,
                    segments = voicedSegments
                )

                val outDir = File(context.filesDir, "exports").apply { mkdirs() }
                val outMp4 = File(outDir, "NT_Recap_${System.currentTimeMillis()}.mp4")
                val stateSnap = _uiState.value

                GlVideoRenderer.renderFullLengthRecapMp4(
                    context = context,
                    videoMeta = meta,
                    segments = timelineResult.syncedSegments,
                    timelinePcm = timelineResult.pcm,
                    subtitleConfig = stateSnap.subtitleConfig,
                    blurConfig = stateSnap.blurConfig,
                    logoConfig = stateSnap.logoConfig,
                    watermarkConfig = stateSnap.watermarkConfig,
                    outMp4File = outMp4
                ) { renderFrac ->
                    updateProgress(
                        0.76f + renderFrac * 0.21f,
                        "Rendering 9:16 MP4 (${(renderFrac * 100).toInt()}%)..."
                    )
                    markStep(
                        currentStep,
                        PipelineStepStatus.IN_PROGRESS,
                        "Encoding frames ${(renderFrac * 100).toInt()}% • Full ${formatMs(meta.durationMs)}"
                    )
                }

                val verifiedDuration = VideoProcessor.verifyOutputDurationMs(outMp4)
                val finalDuration = if (verifiedDuration > 0L) verifiedDuration else meta.durationMs

                updateProgress(0.98f, "Generating 9:16 best-scene thumbnail...")
                val thumbFile = File(outDir, "NT_Thumb_${System.currentTimeMillis()}.png")
                VideoProcessor.generateBestSceneThumbnail(
                    context = context,
                    videoUri = meta.uri,
                    durationMs = meta.durationMs,
                    headlineText = bundle.thumbnailHeadline,
                    outPngFile = thumbFile
                )

                markStep(
                    currentStep,
                    PipelineStepStatus.COMPLETED,
                    "Exported full ${formatMs(finalDuration)} MP4 ($providerSummary)"
                )
                updateProgress(1.0f, "Complete • $providerSummary • ${formatMs(finalDuration)}")

                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        overallProgress = 1.0f,
                        exportResult = RecapExportResult(
                            outputVideoPath = outMp4.absolutePath,
                            durationMs = finalDuration,
                            thumbnailPath = thumbFile.absolutePath,
                            thumbnailHeadline = bundle.thumbnailHeadline,
                            tiktokCaption = bundle.tiktokCaption,
                            hashtags = bundle.hashtags,
                            segments = timelineResult.syncedSegments,
                            voiceoverProviderSummary = providerSummary
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                markStep(currentStep, PipelineStepStatus.FAILED, e.message ?: "Unknown error")
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        pipelineError = e.message ?: "Pipeline failed",
                        statusHeadline = "Error at ${currentStep.label}"
                    )
                }
            } finally {
                runCatching { workDir.deleteRecursively() }
            }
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
                _uiState.update {
                    it.copy(
                        isSavingVideo = false,
                        exportResult = it.exportResult?.copy(savedVideoUri = savedUri),
                        userNotice = "Full ${formatMs(result.durationMs)} video saved to Gallery (Movies/NT Recap Studio)"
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
                val name = "NT_Thumb_9x16_${System.currentTimeMillis()}.png"
                VideoProcessor.saveThumbnailToGallery(getApplication(), file, name)
            }.onSuccess { savedUri ->
                _uiState.update {
                    it.copy(
                        isSavingThumbnail = false,
                        exportResult = it.exportResult?.copy(savedThumbnailUri = savedUri),
                        userNotice = "9:16 Thumbnail saved to Gallery (Pictures/NT Recap Studio)"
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

    fun updateThumbnailHeadlineAndRegenerate(newHeadline: String) {
        _uiState.value.exportResult ?: return
        val meta = _uiState.value.videoMeta ?: return
        viewModelScope.launch {
            val context = getApplication<Application>()
            val newThumbFile = File(context.filesDir, "exports/NT_Thumb_${System.currentTimeMillis()}.png")
            val ok = VideoProcessor.generateBestSceneThumbnail(
                context = context,
                videoUri = meta.uri,
                durationMs = meta.durationMs,
                headlineText = newHeadline,
                outPngFile = newThumbFile
            )
            if (ok) {
                _uiState.update {
                    it.copy(
                        exportResult = it.exportResult?.copy(
                            thumbnailPath = newThumbFile.absolutePath,
                            thumbnailHeadline = newHeadline,
                            savedThumbnailUri = null
                        ),
                        userNotice = "Thumbnail updated"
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
    return String.format(java.util.Locale.US, "%02d:%02d", min, sec)
}
