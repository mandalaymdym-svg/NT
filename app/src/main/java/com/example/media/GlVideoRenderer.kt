package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Build
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import android.view.Surface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.BlurOverlayConfig
import com.example.model.CopyrightSafeConfig
import com.example.model.OverlayGridPosition
import com.example.model.RenderStage
import com.example.model.SubtitleAnimationStyle
import com.example.model.SubtitleConfig
import com.example.model.SubtitleCue
import com.example.model.SubtitleFontFamily
import com.example.model.SubtitleTextAlign
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoMeta
import com.example.model.VideoQualityOption
import com.example.model.WatermarkConfig
import com.example.model.WatermarkFontWeight
import com.example.subtitle.SubtitleAnimationHelper
import com.example.subtitle.SubtitleCueGenerator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

object GlVideoRenderer {

    private const val FPS = 30
    private const val AUDIO_SAMPLE_RATE = 44100
    private const val AUDIO_BITRATE = 128_000

    fun resolveOutputDimensions(
        videoMeta: VideoMeta,
        aspectRatioOption: VideoAspectRatioOption,
        qualityOption: VideoQualityOption
    ): Pair<Int, Int> {
        val shortEdge = qualityOption.shortEdgePx
        val longEdge = if (shortEdge == 720) 1280 else 1920
        val rawW: Int
        val rawH: Int

        when (aspectRatioOption) {
            VideoAspectRatioOption.RATIO_9_16 -> {
                rawW = shortEdge
                rawH = longEdge
            }
            VideoAspectRatioOption.RATIO_16_9 -> {
                rawW = longEdge
                rawH = shortEdge
            }
            VideoAspectRatioOption.ORIGINAL -> {
                val srcW = videoMeta.effectiveWidth.coerceAtLeast(16)
                val srcH = videoMeta.effectiveHeight.coerceAtLeast(16)
                val aspect = srcW.toFloat() / srcH.toFloat()
                if (aspect >= 1f) {
                    val h = shortEdge
                    val w = min(longEdge, (h * aspect).roundToInt())
                    rawW = w
                    rawH = h
                } else {
                    val w = shortEdge
                    val h = min(longEdge, (w / aspect).roundToInt())
                    rawW = w
                    rawH = h
                }
            }
        }
        // MediaCodec H.264 requires even dimensions
        val evenW = (rawW / 2) * 2
        val evenH = (rawH / 2) * 2
        return evenW.coerceAtLeast(320) to evenH.coerceAtLeast(320)
    }

    internal fun normalizeAndClampPtsUs(
        rawPtsUs: Long,
        firstPtsUs: Long,
        prevWrittenPtsUs: Long
    ): Long {
        val shifted = (rawPtsUs - firstPtsUs).coerceAtLeast(0L)
        return if (prevWrittenPtsUs >= 0L && shifted <= prevWrittenPtsUs) {
            prevWrittenPtsUs + 1L
        } else {
            shifted
        }
    }

    fun computeAdjustedDurationMs(baseDurationMs: Long, copyrightSafeConfig: CopyrightSafeConfig): Long {
        val safeBase = max(800L, baseDurationMs)
        val speed = copyrightSafeConfig.activeSpeedFactor
        return if (speed > 1.005f) {
            max(800L, (safeBase.toDouble() / speed.toDouble()).roundToInt().toLong())
        } else {
            safeBase
        }
    }

    private fun resamplePcmForSpeed(input: ShortArray, speed: Float): ShortArray {
        if (input.isEmpty() || speed <= 1.005f) return input
        val outLen = (input.size.toDouble() / speed.toDouble()).roundToInt().coerceAtLeast(1)
        val out = ShortArray(outLen)
        val maxIdx = (input.size - 1).coerceAtLeast(0)
        for (i in 0 until outLen) {
            val srcPos = i.toDouble() * speed.toDouble()
            val idx1 = srcPos.toInt().coerceIn(0, maxIdx)
            val t = srcPos - idx1
            val p0 = input[(idx1 - 1).coerceIn(0, maxIdx)].toDouble()
            val p1 = input[idx1].toDouble()
            val p2 = input[(idx1 + 1).coerceIn(0, maxIdx)].toDouble()
            val p3 = input[(idx1 + 2).coerceIn(0, maxIdx)].toDouble()
            val a0 = -0.5 * p0 + 1.5 * p1 - 1.5 * p2 + 0.5 * p3
            val a1 = p0 - 2.5 * p1 + 2.0 * p2 - 0.5 * p3
            val a2 = -0.5 * p0 + 0.5 * p2
            val a3 = p1
            val v = ((a0 * t + a1) * t + a2) * t + a3
            out[i] = v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    suspend fun renderFullLengthRecapMp4(
        context: Context,
        videoMeta: VideoMeta,
        subtitleCues: List<SubtitleCue>,
        timelinePcm: ShortArray,
        subtitleConfig: SubtitleConfig,
        blurConfig: BlurOverlayConfig,
        watermarkConfig: WatermarkConfig,
        aspectRatioOption: VideoAspectRatioOption,
        qualityOption: VideoQualityOption,
        outMp4File: File,
        compactedPlan: CompactedTimelinePlan? = null,
        preCompactedAudio: Boolean = false,
        hookTitleText: String = "",
        outroCtaText: String = "",
        copyrightSafeConfig: CopyrightSafeConfig = CopyrightSafeConfig(),
        onStageProgress: (RenderStage, Float, String) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cacheDir = outMp4File.parentFile ?: context.cacheDir
        val tempAudioM4a = File(cacheDir, "tmp_audio_${System.currentTimeMillis()}.m4a")
        val tempVideoMp4 = File(cacheDir, "tmp_video_${System.currentTimeMillis()}.mp4")
        val (outW, outH) = resolveOutputDimensions(videoMeta, aspectRatioOption, qualityOption)

        val speedFactor = copyrightSafeConfig.activeSpeedFactor
        val plan = compactedPlan ?: DialogueTimelineCompactor.buildSnappyPlan(videoMeta.durationMs, subtitleCues)
        val baseCues = if (preCompactedAudio || !plan.isCompacted) subtitleCues else plan.remappedCues
        val activeCues = if (speedFactor > 1.005f) {
            baseCues.map { cue ->
                val newStart = (cue.startTimeMs / speedFactor).roundToInt().toLong().coerceAtLeast(0L)
                val newEnd = (cue.endTimeMs / speedFactor).roundToInt().toLong().coerceAtLeast(newStart + 120L)
                cue.copy(startTimeMs = newStart, endTimeMs = newEnd)
            }
        } else {
            baseCues
        }
        val compactedPcm = if (preCompactedAudio) {
            timelinePcm
        } else {
            DialogueTimelineCompactor.compactPcm(timelinePcm, AUDIO_SAMPLE_RATE, plan)
        }
        val speedAdjustedPcm = if (speedFactor > 1.005f) {
            resamplePcmForSpeed(compactedPcm, speedFactor)
        } else {
            compactedPcm
        }
        val audioDurationMs = (speedAdjustedPcm.size.toLong() * 1000L) / AUDIO_SAMPLE_RATE.toLong()
        val maxCueEndMs = activeCues.maxOfOrNull { it.endTimeMs } ?: 0L
        val baseDurationMs = computeAdjustedDurationMs(
            if (plan.isCompacted) plan.totalOutputDurationMs else videoMeta.durationMs,
            copyrightSafeConfig
        )
        val targetDurationMs = max(max(1000L, baseDurationMs), max(audioDurationMs, maxCueEndMs))

        val targetSamples = ((targetDurationMs * AUDIO_SAMPLE_RATE.toLong()) / 1000L).toInt().coerceAtLeast(AUDIO_SAMPLE_RATE)
        val alignedPcm = ShortArray(targetSamples)
        val copyCount = min(speedAdjustedPcm.size, targetSamples)
        if (copyCount > 0) {
            System.arraycopy(speedAdjustedPcm, 0, alignedPcm, 0, copyCount)
        }

        try {
            val extrasNote = if (copyrightSafeConfig.enabled) " • Copyright-Safe" else ""
            val startMsg = if (plan.isCompacted) {
                val skippedSec = String.format(java.util.Locale.US, "%.1f", plan.skippedDurationMs / 1000.0)
                val speedNote = if (plan.playbackSpeedFactor > 1.01f) {
                    " • ${String.format(java.util.Locale.US, "%.2fx", plan.playbackSpeedFactor)}"
                } else ""
                "အသံမပါသည့် ${skippedSec}s ကျော်ချ$speedNote$extrasNote ပြီး Render စတင်နေသည် (${outW}×${outH})..."
            } else {
                "Render ပြင်ဆင်မှု စတင်နေသည် (${outW}×${outH}$extrasNote)..."
            }
            onStageProgress(RenderStage.STARTING, 0.04f, startMsg)

            onStageProgress(RenderStage.MERGING_VOICEOVER, 0.10f, "မြန်မာအသံ Audio track ပေါင်းစည်းနေသည်...")
            encodePcmToM4a(alignedPcm, tempAudioM4a)
            onStageProgress(RenderStage.VIDEO_PROCESSING, 0.18f, "မူရင်း Video Stream စစ်ဆေးဖတ်ယူနေသည်...")

            encodeVideoWithOverlays(
                context = context,
                videoMeta = videoMeta,
                targetDurationMs = targetDurationMs,
                timelinePlan = plan,
                subtitleCues = activeCues,
                subtitleConfig = subtitleConfig,
                blurConfig = blurConfig,
                watermarkConfig = watermarkConfig,
                copyrightSafeConfig = copyrightSafeConfig,
                outWidth = outW,
                outHeight = outH,
                videoBitrate = qualityOption.bitrateBps,
                outVideoOnlyMp4 = tempVideoMp4,
                hookTitleText = hookTitleText,
                outroCtaText = outroCtaText
            ) { videoProgress ->
                val stage = if (subtitleConfig.enabled && activeCues.isNotEmpty()) {
                    RenderStage.BURNING_SUBTITLES
                } else {
                    RenderStage.VIDEO_PROCESSING
                }
                val label = if (stage == RenderStage.BURNING_SUBTITLES) {
                    "${subtitleConfig.fontFamily.label} Subtitle ထည့်သွင်းနေသည် (${(videoProgress * 100).toInt()}%)..."
                } else {
                    "Video Frame များ ပြုပြင်နေသည် (${(videoProgress * 100).toInt()}%)..."
                }
                onStageProgress(stage, 0.18f + videoProgress * 0.68f, label)
            }

            onStageProgress(RenderStage.MP4_ENCODING, 0.89f, "AI Voiceover နှင့် Subtitle Video ကို MP4 အဖြစ် Encode လုပ်နေသည်...")
            muxVideoAndAudio(tempVideoMp4, tempAudioM4a, outMp4File)
            onStageProgress(RenderStage.VALIDATING, 0.95f, "ထုတ်လုပ်ပြီး MP4 ဖိုင်ကို Validation စစ်ဆေးနေသည်...")
        } finally {
            runCatching { tempAudioM4a.delete() }
            runCatching { tempVideoMp4.delete() }
        }
    }

    private fun encodePcmToM4a(pcm: ShortArray, outM4a: File) {
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            AUDIO_SAMPLE_RATE,
            1
        ).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        encoder.start()

        val muxer = MediaMuxer(outM4a.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false

        val bufferInfo = MediaCodec.BufferInfo()
        val chunkShorts = 1024
        var sampleCursor = 0
        var inputDone = false
        var outputDone = false
        var firstAudioOutPtsUs = -1L
        var lastAudioOutPtsUs = -1L

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (sampleCursor >= pcm.size) {
                            val endPtsUs = ((pcm.size.toDouble() * 1_000_000.0) / AUDIO_SAMPLE_RATE.toDouble()).roundToLong()
                            encoder.queueInputBuffer(
                                inIdx, 0, 0, endPtsUs, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val count = min(chunkShorts, pcm.size - sampleCursor)
                            val byteBuf = ByteArray(count * 2)
                            ByteBuffer.wrap(byteBuf)
                                .order(ByteOrder.LITTLE_ENDIAN)
                                .asShortBuffer()
                                .put(pcm, sampleCursor, count)
                            inBuf.put(byteBuf)
                            val ptsUs = ((sampleCursor.toDouble() * 1_000_000.0) / AUDIO_SAMPLE_RATE.toDouble()).roundToLong()
                            encoder.queueInputBuffer(inIdx, 0, byteBuf.size, ptsUs, 0)
                            sampleCursor += count
                        }
                    }
                }

                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!muxerStarted) {
                            trackIndex = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                            if (firstAudioOutPtsUs < 0L) firstAudioOutPtsUs = bufferInfo.presentationTimeUs
                            val syncedPtsUs = normalizeAndClampPtsUs(
                                rawPtsUs = bufferInfo.presentationTimeUs,
                                firstPtsUs = firstAudioOutPtsUs,
                                prevWrittenPtsUs = lastAudioOutPtsUs
                            )
                            bufferInfo.presentationTimeUs = syncedPtsUs
                            lastAudioOutPtsUs = syncedPtsUs
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }
        } finally {
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun encodeVideoWithOverlays(
        context: Context,
        videoMeta: VideoMeta,
        targetDurationMs: Long,
        timelinePlan: CompactedTimelinePlan,
        subtitleCues: List<SubtitleCue>,
        subtitleConfig: SubtitleConfig,
        blurConfig: BlurOverlayConfig,
        watermarkConfig: WatermarkConfig,
        copyrightSafeConfig: CopyrightSafeConfig = CopyrightSafeConfig(),
        outWidth: Int,
        outHeight: Int,
        videoBitrate: Int,
        outVideoOnlyMp4: File,
        hookTitleText: String = "",
        outroCtaText: String = "",
        onProgress: (Float) -> Unit
    ) {
        val totalDurationMs = max(1000L, targetDurationMs)
        val totalFrames = max(30L, ((totalDurationMs * FPS) + 500L) / 1000L)
        val targetAspect = outWidth.toFloat() / outHeight.toFloat()

        val encFormat = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            outWidth,
            outHeight
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, videoBitrate)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }

        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val encoderInputSurface = encoder.createInputSurface()
        encoder.start()

        val muxer = MediaMuxer(outVideoOnlyMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var videoTrackIdx = -1
        var muxerStarted = false

        val eglHelper = EglSurfaceContext(encoderInputSurface)
        eglHelper.makeCurrent()
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)

        val yTexId = create2dLuminanceTexture()
        val uTexId = create2dLuminanceTexture()
        val vTexId = create2dLuminanceTexture()
        val rgbaFallbackTexId = create2dRgbaTexture()
        val overlayTexId = create2dRgbaTexture()

        val extractor = MediaExtractor()
        extractor.setDataSource(context, videoMeta.uri, null)
        var srcVideoTrack = -1
        var srcFormat: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                srcVideoTrack = i
                srcFormat = fmt
                break
            }
        }
        require(srcVideoTrack >= 0 && srcFormat != null) { "ရွေးချယ်ထားသော ဖိုင်တွင် Video Track မတွေ့ပါ။" }
        extractor.selectTrack(srcVideoTrack)

        val containerRotation = if (srcFormat.containsKey(MediaFormat.KEY_ROTATION)) {
            srcFormat.getInteger(MediaFormat.KEY_ROTATION)
        } else videoMeta.rotation

        srcFormat.setInteger(
            MediaFormat.KEY_COLOR_FORMAT,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
        )
        val decoder = MediaCodec.createDecoderByType(srcFormat.getString(MediaFormat.KEY_MIME)!!)
        decoder.configure(srcFormat, null, null, 0)
        decoder.start()

        val effectiveW = if (containerRotation == 90 || containerRotation == 270) videoMeta.height else videoMeta.width
        val effectiveH = if (containerRotation == 90 || containerRotation == 270) videoMeta.width else videoMeta.height
        val srcAspect = effectiveW.toFloat() / max(1, effectiveH).toFloat()

        val glProgram = YuvRecapGlProgram()

        val subtitleFontRes = when (subtitleConfig.fontFamily) {
            SubtitleFontFamily.ZAWGYI_ONE -> R.font.zawgyi_one
            SubtitleFontFamily.NOTO_SANS_MYANMAR -> R.font.noto_sans_myanmar
            SubtitleFontFamily.PADAUK -> R.font.padauk
        }
        val subtitleTypeface = runCatching {
            ResourcesCompat.getFont(context, subtitleFontRes)
        }.getOrNull() ?: throw IllegalStateException(
            "${subtitleConfig.fontFamily.label} Font ဖိုင် မတွေ့ရှိပါ — Subtitle Rendering လုပ်၍မရပါ။"
        )
        val watermarkTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.noto_sans_myanmar)
        }.getOrNull() ?: Typeface.DEFAULT

        val shortSidePx = min(outWidth, outHeight)
        val logoDiameterPx = (shortSidePx * watermarkConfig.logoSizeFraction.coerceIn(0.06f, 0.24f)).roundToInt().coerceAtLeast(32)
        val circularLogoBitmap = if (watermarkConfig.logoEnabled && watermarkConfig.logoImagePath.isNotBlank()) {
            loadCircularLogoBitmap(watermarkConfig.logoImagePath, logoDiameterPx)
        } else null

        val overlayBitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
        val overlayCanvas = Canvas(overlayBitmap)
        var lastRenderedSub: String? = "__INIT__"
        var lastRenderedAnimBucket = -1
        var lastHadSpecialOverlay = false

        val decInfo = MediaCodec.BufferInfo()
        val encInfo = MediaCodec.BufferInfo()
        var decInputDone = false
        var decOutputDone = false
        var lastDecodedPtsUs = -1L
        var uploadedFirstFrame = false
        var useRgbaFallback = false
        var nullImageCount = 0
        var fallbackRetriever: android.media.MediaMetadataRetriever? = null
        var lastFallbackSampleMs = -1000L

        var yuvBufferHolder = YuvPlaneBuffers(0, 0)

        try {
            var previousSourcePtsUs = -1L
            val speedFactor = copyrightSafeConfig.activeSpeedFactor
            for (frameIdx in 0 until totalFrames) {
                val targetPtsUs = ((frameIdx.toDouble() * 1_000_000.0) / FPS.toDouble()).roundToLong()
                val targetPtsNs = targetPtsUs * 1000L
                val currentMs = (targetPtsUs + 500L) / 1000L

                val timelineQueryMs = if (speedFactor > 1.005f) {
                    (currentMs * speedFactor).roundToInt().toLong()
                } else {
                    currentMs
                }
                val sourceMs = if (timelinePlan.isCompacted) {
                    timelinePlan.mapOutputMsToSourceMs(timelineQueryMs)
                } else {
                    timelineQueryMs
                }
                val sourcePtsUs = sourceMs * 1000L

                val jumpedAcrossCut = previousSourcePtsUs >= 0L && (
                    sourcePtsUs < previousSourcePtsUs ||
                        abs(sourcePtsUs - previousSourcePtsUs) > 800_000L
                    )
                if (jumpedAcrossCut && !useRgbaFallback) {
                    runCatching {
                        extractor.seekTo(sourcePtsUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                        decoder.flush()
                        decInputDone = false
                        decOutputDone = false
                        lastDecodedPtsUs = -1L
                    }
                } else if (frameIdx == 0L && sourcePtsUs > 1_000_000L && !useRgbaFallback) {
                    runCatching {
                        extractor.seekTo(sourcePtsUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                    }
                }
                previousSourcePtsUs = sourcePtsUs

                if (!useRgbaFallback) {
                    var decTryAgainCount = 0
                    while (!decOutputDone && (!uploadedFirstFrame || lastDecodedPtsUs < sourcePtsUs)) {
                        if (!decInputDone) {
                            val inIdx = decoder.dequeueInputBuffer(5_000)
                            if (inIdx >= 0) {
                                val inBuf = decoder.getInputBuffer(inIdx)!!
                                val sampleSize = extractor.readSampleData(inBuf, 0)
                                if (sampleSize < 0) {
                                    decoder.queueInputBuffer(
                                        inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                    )
                                    decInputDone = true
                                } else {
                                    decoder.queueInputBuffer(
                                        inIdx, 0, sampleSize, extractor.sampleTime, 0
                                    )
                                    extractor.advance()
                                }
                            }
                        }

                        val outIdx = decoder.dequeueOutputBuffer(decInfo, 10_000)
                        when {
                            outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                decTryAgainCount = 0
                            }
                            outIdx >= 0 -> {
                                decTryAgainCount = 0
                                if (decInfo.size > 0) {
                                    val img = runCatching { decoder.getOutputImage(outIdx) }.getOrNull()
                                    if (img != null && img.planes.size >= 3) {
                                        yuvBufferHolder = extractYuvPlanes(img, yuvBufferHolder)
                                        img.close()
                                        uploadYuvTextures(yuvBufferHolder, yTexId, uTexId, vTexId)
                                        uploadedFirstFrame = true
                                        lastDecodedPtsUs = decInfo.presentationTimeUs
                                        nullImageCount = 0
                                    } else {
                                        img?.close()
                                        nullImageCount++
                                        if (!uploadedFirstFrame && nullImageCount >= 4) {
                                            useRgbaFallback = true
                                            decoder.releaseOutputBuffer(outIdx, false)
                                            break
                                        }
                                    }
                                }
                                decoder.releaseOutputBuffer(outIdx, false)
                                if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    decOutputDone = true
                                    if (!uploadedFirstFrame) useRgbaFallback = true
                                }
                            }
                            outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && decInputDone -> {
                                decTryAgainCount++
                                if (decTryAgainCount > 25) {
                                    decOutputDone = true
                                    if (!uploadedFirstFrame) useRgbaFallback = true
                                    break
                                }
                            }
                        }
                    }
                }

                if (useRgbaFallback) {
                    if (fallbackRetriever == null) {
                        fallbackRetriever = android.media.MediaMetadataRetriever().apply {
                            setDataSource(context, videoMeta.uri)
                        }
                    }
                    if (!uploadedFirstFrame || currentMs - lastFallbackSampleMs >= 100L) {
                        val rawFrame = fallbackRetriever.getFrameAtTime(
                            sourcePtsUs,
                            android.media.MediaMetadataRetriever.OPTION_CLOSEST
                        ) ?: fallbackRetriever.getFrameAtTime(
                            sourcePtsUs,
                            android.media.MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )
                        if (rawFrame != null) {
                            GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
                            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, rgbaFallbackTexId)
                            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, rawFrame, 0)
                            rawFrame.recycle()
                            uploadedFirstFrame = true
                            lastFallbackSampleMs = currentMs
                        }
                    }
                }

                if (frameIdx == 0L && !uploadedFirstFrame) {
                    throw IllegalStateException("ဗီဒီယို Frame များ ဖတ်ရှု၍မရပါ — Source Video ဖိုင် ပျက်စီးနေနိုင်ပါသည်။")
                }

                val activeCue = if (subtitleConfig.enabled) {
                    subtitleCues.firstOrNull { currentMs in it.startTimeMs..it.endTimeMs }
                } else null
                val activeSub = activeCue?.displaySubtitleText.orEmpty()
                val animBucket = if (activeCue != null && activeSub.isNotEmpty()) {
                    SubtitleAnimationHelper.computeRenderCacheBucket(
                        style = subtitleConfig.animationStyle,
                        text = activeSub,
                        cueStartMs = activeCue.startTimeMs,
                        cueEndMs = activeCue.endTimeMs,
                        currentMs = currentMs
                    )
                } else 0
                val showHook = PromoClipRenderer.shouldDrawHookOverlay(currentMs, totalDurationMs, hookTitleText)
                val showOutro = PromoClipRenderer.shouldDrawOutroOverlay(currentMs, totalDurationMs, outroCtaText)

                val hasSpecial = showHook || showOutro
                if (activeSub != lastRenderedSub || animBucket != lastRenderedAnimBucket || hasSpecial || lastHadSpecialOverlay || (frameIdx == 0L)) {
                    drawOverlayBitmap(
                        canvas = overlayCanvas,
                        outWidth = outWidth,
                        outHeight = outHeight,
                        watermarkConfig = watermarkConfig,
                        watermarkTypeface = watermarkTypeface,
                        circularLogoBitmap = circularLogoBitmap,
                        subtitleText = activeSub,
                        subtitleConfig = subtitleConfig,
                        subtitleTypeface = subtitleTypeface,
                        activeCueStartMs = activeCue?.startTimeMs ?: 0L,
                        activeCueEndMs = activeCue?.endTimeMs ?: 0L,
                        currentMs = currentMs
                    )
                    if (showHook) {
                        PromoClipRenderer.drawHookOverlay(
                            canvas = overlayCanvas,
                            title = hookTitleText,
                            outW = outWidth,
                            outH = outHeight,
                            frameMs = currentMs,
                            totalDurationMs = totalDurationMs,
                            typeface = watermarkTypeface
                        )
                    }
                    if (showOutro) {
                        PromoClipRenderer.drawOutroOverlay(overlayCanvas, outroCtaText, outWidth, outHeight, currentMs, totalDurationMs)
                    }
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexId)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, overlayBitmap, 0)
                    lastRenderedSub = activeSub
                    lastRenderedAnimBucket = animBucket
                    lastHadSpecialOverlay = hasSpecial
                }

                GLES20.glViewport(0, 0, outWidth, outHeight)
                glProgram.drawFrame(
                    yTexId = yTexId,
                    uTexId = uTexId,
                    vTexId = vTexId,
                    overlayTexId = overlayTexId,
                    rgbaFallbackTexId = rgbaFallbackTexId,
                    useRgbaFallback = useRgbaFallback,
                    targetAspect = targetAspect,
                    srcAspect = srcAspect,
                    rotationDeg = if (useRgbaFallback) 0 else containerRotation,
                    blurConfig = blurConfig,
                    copyrightSafeConfig = copyrightSafeConfig
                )

                eglHelper.setPresentationTime(targetPtsNs)
                eglHelper.swapBuffers()

                drainEncoder(
                    encoder = encoder,
                    bufferInfo = encInfo,
                    endOfStream = false,
                    onFormatChanged = { fmt ->
                        if (!muxerStarted) {
                            videoTrackIdx = muxer.addTrack(fmt)
                            muxer.start()
                            muxerStarted = true
                        }
                    },
                    onSample = { buf, info ->
                        if (muxerStarted) {
                            muxer.writeSampleData(videoTrackIdx, buf, info)
                        }
                    }
                )

                if (frameIdx % 10L == 0L || frameIdx == totalFrames - 1) {
                    onProgress((frameIdx + 1).toFloat() / totalFrames.toFloat())
                }
            }

            encoder.signalEndOfInputStream()
            drainEncoder(
                encoder = encoder,
                bufferInfo = encInfo,
                endOfStream = true,
                onFormatChanged = { fmt ->
                    if (!muxerStarted) {
                        videoTrackIdx = muxer.addTrack(fmt)
                        muxer.start()
                        muxerStarted = true
                    }
                },
                onSample = { buf, info ->
                    if (muxerStarted) {
                        muxer.writeSampleData(videoTrackIdx, buf, info)
                    }
                }
            )
        } finally {
            runCatching { fallbackRetriever?.release() }
            runCatching { circularLogoBitmap?.recycle() }
            runCatching { overlayBitmap.recycle() }
            runCatching { glProgram.release() }
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { extractor.release() }
            runCatching { eglHelper.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { encoderInputSurface.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun extractYuvPlanes(image: Image, prev: YuvPlaneBuffers): YuvPlaneBuffers {
        val crop = image.cropRect
        val w = crop.width()
        val h = crop.height()
        val cw = (w + 1) / 2
        val ch = (h + 1) / 2
        val holder = if (prev.width == w && prev.height == h) prev else YuvPlaneBuffers(w, h)

        copyPlane(image.planes[0], crop.left, crop.top, w, h, holder.yBytes)
        copyPlane(image.planes[1], crop.left / 2, crop.top / 2, cw, ch, holder.uBytes)
        copyPlane(image.planes[2], crop.left / 2, crop.top / 2, cw, ch, holder.vBytes)

        holder.yBuf.clear(); holder.yBuf.put(holder.yBytes); holder.yBuf.position(0)
        holder.uBuf.clear(); holder.uBuf.put(holder.uBytes); holder.uBuf.position(0)
        holder.vBuf.clear(); holder.vBuf.put(holder.vBytes); holder.vBuf.position(0)
        return holder
    }

    private fun copyPlane(
        plane: Image.Plane,
        cropLeft: Int,
        cropTop: Int,
        width: Int,
        height: Int,
        dest: ByteArray
    ) {
        val buffer = plane.buffer.duplicate()
        val rowStride = plane.rowStride
        val pixelStride = plane.pixelStride

        if (pixelStride == 1 && cropLeft == 0 && cropTop == 0 && rowStride == width && buffer.remaining() >= width * height) {
            buffer.position(0)
            buffer.get(dest, 0, width * height)
            return
        }

        val rowData = ByteArray(max(rowStride, width * pixelStride))
        var dstPos = 0
        for (row in 0 until height) {
            val rowOffset = (cropTop + row) * rowStride + cropLeft * pixelStride
            if (rowOffset >= buffer.limit()) break
            buffer.position(rowOffset)
            if (pixelStride == 1) {
                val toRead = min(width, buffer.remaining())
                if (toRead > 0) buffer.get(dest, dstPos, toRead)
                dstPos += width
            } else {
                val maxNeed = (width - 1) * pixelStride + 1
                val readLen = min(buffer.remaining(), min(rowStride - cropLeft * pixelStride, maxNeed)).coerceAtLeast(0)
                if (readLen > 0) buffer.get(rowData, 0, readLen)
                var colIdx = 0
                for (col in 0 until width) {
                    dest[dstPos++] = if (colIdx < readLen) rowData[colIdx] else 128.toByte()
                    colIdx += pixelStride
                }
            }
        }
    }

    private fun uploadYuvTextures(yuv: YuvPlaneBuffers, yTexId: Int, uTexId: Int, vTexId: Int) {
        val cw = (yuv.width + 1) / 2
        val ch = (yuv.height + 1) / 2

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, yTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, yuv.width, yuv.height, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, yuv.yBuf)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, uTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, cw, ch, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, yuv.uBuf)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, vTexId)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, cw, ch, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, yuv.vBuf)
    }

    private fun drainEncoder(
        encoder: MediaCodec,
        bufferInfo: MediaCodec.BufferInfo,
        endOfStream: Boolean,
        onFormatChanged: (MediaFormat) -> Unit,
        onSample: (ByteBuffer, MediaCodec.BufferInfo) -> Unit
    ) {
        var eosRetries = 0
        while (true) {
            val outIdx = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000 else 0)
            when {
                outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                    if (!endOfStream) break
                    eosRetries++
                    if (eosRetries > 250) break
                }
                outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                    eosRetries = 0
                    onFormatChanged(encoder.outputFormat)
                }
                outIdx >= 0 -> {
                    eosRetries = 0
                    val outBuf = encoder.getOutputBuffer(outIdx)
                    if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0) {
                        outBuf.position(bufferInfo.offset)
                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                        onSample(outBuf, bufferInfo)
                    }
                    encoder.releaseOutputBuffer(outIdx, false)
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
            }
        }
    }

    private fun muxVideoAndAudio(videoMp4: File, audioM4a: File, finalMp4: File) {
        val vExt = MediaExtractor()
        val aExt = MediaExtractor()
        val muxer = MediaMuxer(finalMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

        try {
            vExt.setDataSource(videoMp4.absolutePath)
            var vSrcIdx = -1
            var vFormat: MediaFormat? = null
            for (i in 0 until vExt.trackCount) {
                val f = vExt.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                    vSrcIdx = i; vFormat = f; break
                }
            }
            vExt.selectTrack(vSrcIdx)

            aExt.setDataSource(audioM4a.absolutePath)
            var aSrcIdx = -1
            var aFormat: MediaFormat? = null
            for (i in 0 until aExt.trackCount) {
                val f = aExt.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    aSrcIdx = i; aFormat = f; break
                }
            }
            aExt.selectTrack(aSrcIdx)

            val outVideoTrack = muxer.addTrack(vFormat!!)
            val outAudioTrack = muxer.addTrack(aFormat!!)
            muxer.start()

            val buf = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            var firstVideoPtsUs = -1L
            var lastVideoPtsUs = -1L
            while (true) {
                val size = vExt.readSampleData(buf, 0)
                if (size < 0) break
                val rawPts = vExt.sampleTime
                if (firstVideoPtsUs < 0L) firstVideoPtsUs = rawPts
                val normPts = normalizeAndClampPtsUs(rawPts, firstVideoPtsUs, lastVideoPtsUs)
                lastVideoPtsUs = normPts
                info.offset = 0; info.size = size; info.presentationTimeUs = normPts
                info.flags = if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(outVideoTrack, buf, info)
                vExt.advance()
            }

            // Keep both tracks zero-aligned and prevent trailing AAC frames from extending past video end
            val maxAudioPtsUs = if (lastVideoPtsUs >= 0L) lastVideoPtsUs + 40_000L else Long.MAX_VALUE
            var firstAudioPtsUs = -1L
            var lastAudioPtsUs = -1L
            while (true) {
                val size = aExt.readSampleData(buf, 0)
                if (size < 0) break
                val rawPts = aExt.sampleTime
                if (firstAudioPtsUs < 0L) firstAudioPtsUs = rawPts
                val normPts = normalizeAndClampPtsUs(rawPts, firstAudioPtsUs, lastAudioPtsUs)
                if (normPts > maxAudioPtsUs) break
                lastAudioPtsUs = normPts
                info.offset = 0; info.size = size; info.presentationTimeUs = normPts
                info.flags = if ((aExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
                muxer.writeSampleData(outAudioTrack, buf, info)
                aExt.advance()
            }
        } finally {
            runCatching { vExt.release() }
            runCatching { aExt.release() }
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun loadCircularLogoBitmap(imagePath: String, diameterPx: Int): Bitmap? {
        return runCatching {
            val file = File(imagePath)
            if (!file.exists() || file.length() <= 0L) return null
            val raw = android.graphics.BitmapFactory.decodeFile(file.absolutePath) ?: return null
            val size = min(raw.width, raw.height)
            val left = (raw.width - size) / 2
            val top = (raw.height - size) / 2
            val square = Bitmap.createBitmap(raw, left, top, size, size)
            val scaled = Bitmap.createScaledBitmap(square, diameterPx, diameterPx, true)
            if (square !== raw && square !== scaled) square.recycle()
            if (raw !== scaled) raw.recycle()

            val output = Bitmap.createBitmap(diameterPx, diameterPx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val rect = android.graphics.Rect(0, 0, diameterPx, diameterPx)
            val r = diameterPx / 2f
            canvas.drawCircle(r, r, r, paint)
            paint.xfermode = android.graphics.PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            canvas.drawBitmap(scaled, rect, rect, paint)
            scaled.recycle()

            // Crisp subtle ring around circular logo
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (diameterPx * 0.03f).coerceIn(2f, 5f)
                color = Color.argb(180, 255, 255, 255)
            }
            canvas.drawCircle(r, r, r - ringPaint.strokeWidth / 2f, ringPaint)
            output
        }.getOrNull()
    }

    private fun drawOverlayBitmap(
        canvas: Canvas,
        outWidth: Int,
        outHeight: Int,
        watermarkConfig: WatermarkConfig,
        watermarkTypeface: Typeface,
        circularLogoBitmap: Bitmap?,
        subtitleText: String,
        subtitleConfig: SubtitleConfig,
        subtitleTypeface: Typeface,
        activeCueStartMs: Long = 0L,
        activeCueEndMs: Long = 0L,
        currentMs: Long = 0L
    ) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        val shortSide = min(outWidth, outHeight).toFloat()
        val marginX = (shortSide * 0.045f).coerceAtLeast(24f)
        val marginY = (shortSide * 0.045f).coerceAtLeast(24f)

        // 1a. Circular Logo Watermark (9-grid positioned strictly inside video ratio bounds)
        if (watermarkConfig.logoEnabled && circularLogoBitmap != null && !circularLogoBitmap.isRecycled) {
            val lw = circularLogoBitmap.width.toFloat()
            val lh = circularLogoBitmap.height.toFloat()
            val lg = watermarkConfig.logoGridPosition
            val lx = when (lg) {
                OverlayGridPosition.TOP_LEFT, OverlayGridPosition.MIDDLE_LEFT, OverlayGridPosition.BOTTOM_LEFT -> marginX
                OverlayGridPosition.TOP_CENTER, OverlayGridPosition.CENTER, OverlayGridPosition.BOTTOM_CENTER -> (outWidth - lw) / 2f
                OverlayGridPosition.TOP_RIGHT, OverlayGridPosition.MIDDLE_RIGHT, OverlayGridPosition.BOTTOM_RIGHT -> outWidth - marginX - lw
            }.coerceIn(marginX, max(marginX, outWidth - marginX - lw))
            val ly = when (lg) {
                OverlayGridPosition.TOP_LEFT, OverlayGridPosition.TOP_CENTER, OverlayGridPosition.TOP_RIGHT -> marginY
                OverlayGridPosition.MIDDLE_LEFT, OverlayGridPosition.CENTER, OverlayGridPosition.MIDDLE_RIGHT -> (outHeight - lh) / 2f
                OverlayGridPosition.BOTTOM_LEFT, OverlayGridPosition.BOTTOM_CENTER, OverlayGridPosition.BOTTOM_RIGHT -> outHeight - marginY - lh
            }.coerceIn(marginY, max(marginY, outHeight - marginY - lh))
            val logoPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = (watermarkConfig.logoOpacity * 255f).roundToInt().coerceIn(30, 255)
            }
            canvas.drawBitmap(circularLogoBitmap, lx, ly, logoPaint)
        }

        // 1b. Text Watermark (9-grid positioned strictly inside video ratio bounds)
        if (watermarkConfig.text.isNotBlank()) {
            val scaleFactor = shortSide / 260f
            val wmAlpha = (watermarkConfig.opacity * 255f).roundToInt().coerceIn(25, 255)
            val wmTypeface = when (watermarkConfig.fontWeight) {
                WatermarkFontWeight.BOLD -> Typeface.create(watermarkTypeface, Typeface.BOLD)
                WatermarkFontWeight.MEDIUM -> if (Build.VERSION.SDK_INT >= 28) {
                    Typeface.create(watermarkTypeface, 500, false)
                } else {
                    Typeface.create(watermarkTypeface, Typeface.NORMAL)
                }
                WatermarkFontWeight.NORMAL -> Typeface.create(watermarkTypeface, Typeface.NORMAL)
            }
            val tg = watermarkConfig.textGridPosition
            val paintAlign = when (tg) {
                OverlayGridPosition.TOP_LEFT, OverlayGridPosition.MIDDLE_LEFT, OverlayGridPosition.BOTTOM_LEFT -> Paint.Align.LEFT
                OverlayGridPosition.TOP_CENTER, OverlayGridPosition.CENTER, OverlayGridPosition.BOTTOM_CENTER -> Paint.Align.CENTER
                OverlayGridPosition.TOP_RIGHT, OverlayGridPosition.MIDDLE_RIGHT, OverlayGridPosition.BOTTOM_RIGHT -> Paint.Align.RIGHT
            }

            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = watermarkConfig.textColorArgb
                alpha = wmAlpha
                textSize = watermarkConfig.fontSizeSp * scaleFactor
                typeface = wmTypeface
                textAlign = paintAlign
                if (watermarkConfig.shadowEnabled) {
                    setShadowLayer(8f, 0f, 3f, Color.argb((wmAlpha * 0.72f).roundToInt(), 0, 0, 0))
                }
            }

            val textW = wmPaint.measureText(watermarkConfig.text)
            val fm = wmPaint.fontMetrics
            val wx = when (paintAlign) {
                Paint.Align.LEFT -> marginX.coerceAtMost(max(marginX, outWidth - marginX - textW))
                Paint.Align.CENTER -> (outWidth / 2f)
                Paint.Align.RIGHT -> (outWidth - marginX).coerceAtLeast(min(outWidth - marginX, marginX + textW))
            }
            val wy = when (tg) {
                OverlayGridPosition.TOP_LEFT, OverlayGridPosition.TOP_CENTER, OverlayGridPosition.TOP_RIGHT -> marginY - fm.ascent
                OverlayGridPosition.MIDDLE_LEFT, OverlayGridPosition.CENTER, OverlayGridPosition.MIDDLE_RIGHT -> (outHeight / 2f) - ((fm.ascent + fm.descent) / 2f)
                OverlayGridPosition.BOTTOM_LEFT, OverlayGridPosition.BOTTOM_CENTER, OverlayGridPosition.BOTTOM_RIGHT -> outHeight - marginY - fm.descent
            }.coerceIn(marginY - fm.ascent, max(marginY - fm.ascent, outHeight - marginY - fm.descent))

            if (watermarkConfig.outlineEnabled) {
                val wmStroke = Paint(wmPaint).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 6f
                    strokeJoin = Paint.Join.ROUND
                    color = Color.BLACK
                    alpha = (wmAlpha * 0.80f).roundToInt()
                    clearShadowLayer()
                }
                canvas.drawText(watermarkConfig.text, wx, wy, wmStroke)
            }
            canvas.drawText(watermarkConfig.text, wx, wy, wmPaint)
        }

        // 2. Timed Myanmar Subtitle Overlay (supports Static, Karaoke, Pop-up, and Fade animations)
        if (subtitleConfig.enabled && subtitleText.isNotBlank()) {
            val metrics = SubtitleCueGenerator.computeResponsiveMetrics(outWidth, outHeight, subtitleConfig)
            val weightStyle = if (subtitleConfig.isBold) Typeface.BOLD else Typeface.NORMAL
            val layoutAlign = when (subtitleConfig.textAlignment) {
                SubtitleTextAlign.LEFT -> Layout.Alignment.ALIGN_NORMAL
                SubtitleTextAlign.CENTER -> Layout.Alignment.ALIGN_CENTER
                SubtitleTextAlign.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
            }
            val elapsedMs = (currentMs - activeCueStartMs).coerceAtLeast(0L)
            val cueDurationMs = (activeCueEndMs - activeCueStartMs).coerceAtLeast(1L)
            val cueProgress = (elapsedMs.toFloat() / cueDurationMs.toFloat()).coerceIn(0f, 1f)
            val fadeAlpha = if (subtitleConfig.animationStyle == SubtitleAnimationStyle.FADE_IN) {
                SubtitleAnimationHelper.computeFadeInAlpha(elapsedMs)
            } else 1.0f
            val popScale = if (subtitleConfig.animationStyle == SubtitleAnimationStyle.POP_IN) {
                SubtitleAnimationHelper.computePopInScale(elapsedMs)
            } else 1.0f

            val baseTextAlpha = (Color.alpha(subtitleConfig.textColorArgb) * fadeAlpha).roundToInt().coerceIn(0, 255)
            val baseOutlineAlpha = (Color.alpha(subtitleConfig.outlineColorArgb) * fadeAlpha).roundToInt().coerceIn(0, 255)

            val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subtitleConfig.textColorArgb
                alpha = baseTextAlpha
                textSize = metrics.fontSizePx
                typeface = Typeface.create(subtitleTypeface, weightStyle)
                if (subtitleConfig.shadowEnabled) {
                    setShadowLayer(8f, 0f, 3f, Color.argb((200 * fadeAlpha).roundToInt().coerceIn(0, 255), 0, 0, 0))
                }
            }
            val strokePaint = TextPaint(fillPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = metrics.strokeWidthPx * 1.9f
                strokeJoin = Paint.Join.ROUND
                color = subtitleConfig.outlineColorArgb
                alpha = baseOutlineAlpha
                clearShadowLayer()
            }

            val styledFillText: CharSequence = if (subtitleConfig.animationStyle == SubtitleAnimationStyle.KARAOKE_HIGHLIGHT) {
                val endIdx = SubtitleAnimationHelper.computeKaraokeHighlightEndIndex(subtitleText, cueProgress)
                if (endIdx > 0) {
                    SpannableString(subtitleText).apply {
                        setSpan(
                            ForegroundColorSpan(subtitleConfig.highlightColorArgb),
                            0,
                            endIdx.coerceAtMost(length),
                            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                        )
                    }
                } else subtitleText
            } else {
                subtitleText
            }

            val boxWidth = metrics.boxWidthPx
            val fillLayout = StaticLayout.Builder.obtain(
                styledFillText, 0, styledFillText.length, fillPaint, boxWidth
            ).setAlignment(layoutAlign)
                .setLineSpacing(0f, subtitleConfig.lineSpacingMultiplier.coerceIn(1.0f, 1.6f))
                .build()

            val strokeLayout = StaticLayout.Builder.obtain(
                subtitleText, 0, subtitleText.length, strokePaint, boxWidth
            ).setAlignment(layoutAlign)
                .setLineSpacing(0f, subtitleConfig.lineSpacingMultiplier.coerceIn(1.0f, 1.6f))
                .build()

            val maxDrawX = max(metrics.safeMarginXPx, outWidth - boxWidth - metrics.safeMarginXPx)
            val maxDrawY = max(metrics.safeMarginYPx, outHeight - fillLayout.height - metrics.safeMarginYPx)
            val drawX = ((outWidth * metrics.normalizedHorizontalPos) - boxWidth / 2f)
                .coerceIn(metrics.safeMarginXPx, maxDrawX)
            val drawY = (outHeight * metrics.normalizedVerticalPos - fillLayout.height / 2f)
                .coerceIn(metrics.safeMarginYPx, maxDrawY)

            canvas.save()
            if (popScale != 1.0f) {
                canvas.scale(
                    popScale,
                    popScale,
                    drawX + boxWidth / 2f,
                    drawY + fillLayout.height / 2f
                )
            }

            // Background stays transparent by default (no solid black rectangle unless explicitly raised)
            if (subtitleConfig.backgroundOpacity > 0.02f) {
                var minLineLeft = boxWidth.toFloat()
                var maxLineRight = 0f
                for (line in 0 until fillLayout.lineCount) {
                    minLineLeft = min(minLineLeft, fillLayout.getLineLeft(line))
                    maxLineRight = max(maxLineRight, fillLayout.getLineRight(line))
                }
                if (maxLineRight > minLineLeft) {
                    val padH = 18f
                    val padV = 10f
                    val bgRect = RectF(
                        (drawX + minLineLeft - padH).coerceAtLeast(8f),
                        (drawY - padV).coerceAtLeast(8f),
                        (drawX + maxLineRight + padH).coerceAtMost(outWidth - 8f),
                        (drawY + fillLayout.height + padV).coerceAtMost(outHeight - 8f)
                    )
                    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.argb(
                            (subtitleConfig.backgroundOpacity.coerceIn(0f, 0.85f) * fadeAlpha * 255f).roundToInt(),
                            0,
                            0,
                            0
                        )
                    }
                    canvas.drawRoundRect(bgRect, 14f, 14f, bgPaint)
                }
            }

            canvas.translate(drawX, drawY)
            if (baseOutlineAlpha > 0) {
                strokeLayout.draw(canvas)
            }
            fillLayout.draw(canvas)
            canvas.restore()
        }
    }

    private fun create2dLuminanceTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun create2dRgbaTexture(): Int = create2dLuminanceTexture()
}

private class YuvPlaneBuffers(val width: Int, val height: Int) {
    private val cw = (width + 1) / 2
    private val ch = (height + 1) / 2
    val yBytes = ByteArray(width * height)
    val uBytes = ByteArray(cw * ch)
    val vBytes = ByteArray(cw * ch)
    val yBuf: ByteBuffer = ByteBuffer.allocateDirect(max(1, yBytes.size))
    val uBuf: ByteBuffer = ByteBuffer.allocateDirect(max(1, uBytes.size))
    val vBuf: ByteBuffer = ByteBuffer.allocateDirect(max(1, vBytes.size))
}

private class EglSurfaceContext(surface: Surface) {
    private var eglDisplay: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var eglContext: EGLContext = EGL14.EGL_NO_CONTEXT
    private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE

    init {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        val version = IntArray(2)
        EGL14.eglInitialize(eglDisplay, version, 0, version, 1)

        val attribList = intArrayOf(
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            0x3142, 1,
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)
        require(numConfigs[0] > 0 && configs[0] != null) { "No matching EGLConfig found" }

        val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        eglContext = EGL14.eglCreateContext(eglDisplay, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
        val surfaceAttribs = intArrayOf(EGL14.EGL_NONE)
        eglSurface = EGL14.eglCreateWindowSurface(eglDisplay, configs[0], surface, surfaceAttribs, 0)
    }

    fun makeCurrent() {
        EGL14.eglMakeCurrent(eglDisplay, eglSurface, eglSurface, eglContext)
    }

    fun setPresentationTime(nsecs: Long) {
        EGLExt.eglPresentationTimeANDROID(eglDisplay, eglSurface, nsecs)
    }

    fun swapBuffers() {
        EGL14.eglSwapBuffers(eglDisplay, eglSurface)
    }

    fun release() {
        if (eglDisplay != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(eglDisplay, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(eglDisplay, eglSurface)
            EGL14.eglDestroyContext(eglDisplay, eglContext)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(eglDisplay)
        }
        eglDisplay = EGL14.EGL_NO_DISPLAY
        eglContext = EGL14.EGL_NO_CONTEXT
        eglSurface = EGL14.EGL_NO_SURFACE
    }
}

private class YuvRecapGlProgram {
    private val quadCoords = floatArrayOf(
        -1f, -1f, 0f, 0f,
         1f, -1f, 1f, 0f,
        -1f,  1f, 0f, 1f,
         1f,  1f, 1f, 1f
    )
    private val vertexBuf: FloatBuffer = ByteBuffer.allocateDirect(quadCoords.size * 4)
        .order(ByteOrder.nativeOrder())
        .asFloatBuffer()
        .put(quadCoords)
        .apply { position(0) }

    private val programId: Int
    private val aPos: Int
    private val aUv: Int
    private val uYTex: Int
    private val uUTex: Int
    private val uVTex: Int
    private val uOverlayTex: Int
    private val uRgbaFallbackTex: Int
    private val uUseRgbaFallback: Int
    private val uTargetAspect: Int
    private val uSrcAspect: Int
    private val uRotation: Int
    private val uBlurEnabled: Int
    private val uBlurRect: Int
    private val uFrostIntensity: Int
    private val uBlurOpacity: Int
    private val uBlurCornerRadius: Int
    private val uMirrorFlip: Int
    private val uZoomFactor: Int
    private val uColorShift: Int
    private val uTopMaskHeight: Int
    private val uBottomMaskHeight: Int
    private val uEdgeMaskSolid: Int
    private val uBlur2Enabled: Int
    private val uBlur2Rect: Int

    init {
        val vs = """
            attribute vec2 aPos;
            attribute vec2 aUv;
            varying vec2 vScreenUv;
            void main() {
                gl_Position = vec4(aPos, 0.0, 1.0);
                vScreenUv = aUv;
            }
        """.trimIndent()

        val fs = """
            precision mediump float;
            varying vec2 vScreenUv;
            uniform sampler2D uYTex;
            uniform sampler2D uUTex;
            uniform sampler2D uVTex;
            uniform sampler2D uOverlayTex;
            uniform sampler2D uRgbaFallbackTex;
            uniform float uUseRgbaFallback;
            uniform float uTargetAspect;
            uniform float uSrcAspect;
            uniform float uRotation;
            uniform float uBlurEnabled;
            uniform vec4 uBlurRect;
            uniform float uFrostIntensity;
            uniform float uBlurOpacity;
            uniform float uBlurCornerRadius;
            uniform float uMirrorFlip;
            uniform float uZoomFactor;
            uniform float uColorShift;
            uniform float uTopMaskHeight;
            uniform float uBottomMaskHeight;
            uniform float uEdgeMaskSolid;
            uniform float uBlur2Enabled;
            uniform vec4 uBlur2Rect;

            vec2 mapDisplayToRawUv(vec2 uiUv, float tAspect, float sAspect, float rot) {
                vec2 dispUv = uiUv;
                if (abs(sAspect - tAspect) < 0.02) {
                    dispUv = uiUv;
                } else if (sAspect > tAspect) {
                    float fgH = tAspect / sAspect;
                    float yMin = 0.5 - fgH * 0.5;
                    float yMax = 0.5 + fgH * 0.5;
                    if (uiUv.y >= yMin && uiUv.y <= yMax) {
                        dispUv = vec2(uiUv.x, (uiUv.y - yMin) / fgH);
                    } else {
                        float scale = tAspect / sAspect;
                        dispUv = vec2((uiUv.x - 0.5) * scale + 0.5, uiUv.y);
                    }
                } else {
                    float fgW = sAspect / tAspect;
                    float xMin = 0.5 - fgW * 0.5;
                    float xMax = 0.5 + fgW * 0.5;
                    if (uiUv.x >= xMin && uiUv.x <= xMax) {
                        dispUv = vec2((uiUv.x - xMin) / fgW, uiUv.y);
                    } else {
                        float scale = sAspect / tAspect;
                        dispUv = vec2(uiUv.x, (uiUv.y - 0.5) * scale + 0.5);
                    }
                }

                if (uZoomFactor > 1.001) {
                    float invZ = 1.0 / uZoomFactor;
                    dispUv = (dispUv - 0.5) * invZ + 0.5;
                }
                if (uMirrorFlip > 0.5) {
                    dispUv.x = 1.0 - dispUv.x;
                }

                vec2 d = clamp(dispUv, 0.0, 1.0);
                if (rot > 260.0) {
                    return vec2(1.0 - d.y, d.x);
                } else if (rot > 170.0) {
                    return vec2(1.0 - d.x, 1.0 - d.y);
                } else if (rot > 80.0) {
                    return vec2(d.y, 1.0 - d.x);
                } else {
                    return d;
                }
            }

            vec3 sampleVideoRgb(vec2 rawUv) {
                if (uUseRgbaFallback > 0.5) {
                    return texture2D(uRgbaFallbackTex, rawUv).rgb;
                }
                float y = max(0.0, (texture2D(uYTex, rawUv).r - 0.0627) * 1.1643);
                float u = texture2D(uUTex, rawUv).r - 0.5;
                float v = texture2D(uVTex, rawUv).r - 0.5;
                float r = y + 1.5960 * v;
                float g = y - 0.3918 * u - 0.8130 * v;
                float b = y + 2.0172 * u;
                return clamp(vec3(r, g, b), 0.0, 1.0);
            }

            void main() {
                vec2 uiUv = vec2(vScreenUv.x, 1.0 - vScreenUv.y);
                vec2 rawUv = mapDisplayToRawUv(uiUv, uTargetAspect, uSrcAspect, uRotation);
                vec3 baseColor = sampleVideoRgb(rawUv);

                if (uColorShift > 0.5) {
                    vec3 warm = vec3(baseColor.r * 1.035, baseColor.g * 1.005, baseColor.b * 0.960);
                    warm = (warm - 0.5) * 1.06 + 0.5;
                    float luma = dot(warm, vec3(0.299, 0.587, 0.114));
                    baseColor = clamp(mix(vec3(luma), warm, 1.08), 0.0, 1.0);
                }

                if (uSrcAspect > uTargetAspect * 1.04) {
                    float fgH = uTargetAspect / uSrcAspect;
                    float yMin = 0.5 - fgH * 0.5;
                    float yMax = 0.5 + fgH * 0.5;
                    if (uiUv.y < yMin || uiUv.y > yMax) {
                        baseColor = baseColor * 0.34;
                    }
                } else if (uTargetAspect > uSrcAspect * 1.04) {
                    float fgW = uSrcAspect / uTargetAspect;
                    float xMin = 0.5 - fgW * 0.5;
                    float xMax = 0.5 + fgW * 0.5;
                    if (uiUv.x < xMin || uiUv.x > xMax) {
                        baseColor = baseColor * 0.34;
                    }
                }

                if (uBlurEnabled > 0.5) {
                    vec2 center = (uBlurRect.xy + uBlurRect.zw) * 0.5;
                    vec2 halfSize = (uBlurRect.zw - uBlurRect.xy) * 0.5;
                    vec2 aspectScale = vec2(uTargetAspect, 1.0);
                    vec2 p = (uiUv - center) * aspectScale;
                    vec2 b = halfSize * aspectScale;
                    float radius = min(b.x, b.y) * clamp(uBlurCornerRadius * 1.8, 0.0, 0.95);
                    vec2 q = abs(p) - b + vec2(radius);
                    float sdf = min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - radius;
                    float feather = mix(0.004, 0.018, uBlurCornerRadius);
                    float mask = 1.0 - smoothstep(-feather, feather, sdf);

                    if (mask > 0.005) {
                        float stepX = mix(0.008, 0.026, uFrostIntensity);
                        float stepY = stepX * uTargetAspect;
                        vec3 blurSum = vec3(0.0);
                        for (int ix = -1; ix <= 1; ix++) {
                            for (int iy = -1; iy <= 1; iy++) {
                                vec2 offUi = clamp(uiUv + vec2(float(ix) * stepX, float(iy) * stepY), 0.0, 1.0);
                                vec2 bRaw = mapDisplayToRawUv(offUi, uTargetAspect, uSrcAspect, uRotation);
                                blurSum += sampleVideoRgb(bRaw);
                            }
                        }
                        vec3 blurred = blurSum / 9.0;
                        vec3 frosted = mix(blurred, vec3(0.06, 0.14, 0.30), 0.14 + 0.24 * uBlurOpacity);
                        float blendAmt = mask * clamp(0.32 + uBlurOpacity * 0.65, 0.15, 0.96);
                        baseColor = mix(baseColor, frosted, blendAmt);
                    }
                }

                // Secondary independent corner/logo blur box
                if (uBlur2Enabled > 0.5) {
                    vec2 center2 = (uBlur2Rect.xy + uBlur2Rect.zw) * 0.5;
                    vec2 halfSize2 = (uBlur2Rect.zw - uBlur2Rect.xy) * 0.5;
                    vec2 aspectScale2 = vec2(uTargetAspect, 1.0);
                    vec2 p2 = (uiUv - center2) * aspectScale2;
                    vec2 b2 = halfSize2 * aspectScale2;
                    float radius2 = min(b2.x, b2.y) * clamp(uBlurCornerRadius * 1.8, 0.0, 0.95);
                    vec2 q2 = abs(p2) - b2 + vec2(radius2);
                    float sdf2 = min(max(q2.x, q2.y), 0.0) + length(max(q2, 0.0)) - radius2;
                    float feather2 = mix(0.004, 0.018, uBlurCornerRadius);
                    float mask2 = 1.0 - smoothstep(-feather2, feather2, sdf2);

                    if (mask2 > 0.005) {
                        float stepX2 = mix(0.010, 0.028, uFrostIntensity);
                        float stepY2 = stepX2 * uTargetAspect;
                        vec3 blurSum2 = vec3(0.0);
                        for (int ix = -1; ix <= 1; ix++) {
                            for (int iy = -1; iy <= 1; iy++) {
                                vec2 offUi2 = clamp(uiUv + vec2(float(ix) * stepX2, float(iy) * stepY2), 0.0, 1.0);
                                vec2 bRaw2 = mapDisplayToRawUv(offUi2, uTargetAspect, uSrcAspect, uRotation);
                                blurSum2 += sampleVideoRgb(bRaw2);
                            }
                        }
                        vec3 blurred2 = blurSum2 / 9.0;
                        vec3 frosted2 = mix(blurred2, vec3(0.06, 0.14, 0.30), 0.16 + 0.28 * uBlurOpacity);
                        float blendAmt2 = mask2 * clamp(0.36 + uBlurOpacity * 0.62, 0.20, 0.96);
                        baseColor = mix(baseColor, frosted2, blendAmt2);
                    }
                }

                // Top & bottom edge mask to hide third-party channel logos & watermarks (drawn beneath NT Recap overlay)
                if (uTopMaskHeight > 0.001 || uBottomMaskHeight > 0.001) {
                    float topAmt = 0.0;
                    float botAmt = 0.0;
                    if (uTopMaskHeight > 0.001) {
                        topAmt = 1.0 - smoothstep(uTopMaskHeight - 0.006, uTopMaskHeight + 0.002, uiUv.y);
                    }
                    if (uBottomMaskHeight > 0.001) {
                        float botEdge = 1.0 - uBottomMaskHeight;
                        botAmt = smoothstep(botEdge - 0.002, botEdge + 0.006, uiUv.y);
                    }
                    float edgeMask = max(topAmt, botAmt);
                    if (edgeMask > 0.004) {
                        if (uEdgeMaskSolid > 0.5) {
                            baseColor = mix(baseColor, vec3(0.0, 0.0, 0.0), edgeMask);
                        } else {
                            float eStepX = mix(0.010, 0.028, uFrostIntensity);
                            float eStepY = eStepX * uTargetAspect;
                            vec3 eBlurSum = vec3(0.0);
                            for (int ix = -1; ix <= 1; ix++) {
                                for (int iy = -1; iy <= 1; iy++) {
                                    vec2 eOffUi = clamp(uiUv + vec2(float(ix) * eStepX, float(iy) * eStepY), 0.0, 1.0);
                                    vec2 eRaw = mapDisplayToRawUv(eOffUi, uTargetAspect, uSrcAspect, uRotation);
                                    eBlurSum += sampleVideoRgb(eRaw);
                                }
                            }
                            vec3 eBlurred = eBlurSum / 9.0;
                            vec3 eFrosted = mix(eBlurred, vec3(0.02, 0.04, 0.09), 0.44 + 0.36 * uBlurOpacity);
                            baseColor = mix(baseColor, eFrosted, edgeMask * 0.96);
                        }
                    }
                }

                vec4 ov = texture2D(uOverlayTex, uiUv);
                vec3 composited = baseColor * (1.0 - ov.a) + ov.rgb;
                gl_FragColor = vec4(clamp(composited, 0.0, 1.0), 1.0);
            }
        """.trimIndent()

        val vsId = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val fsId = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        programId = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vsId)
            GLES20.glAttachShader(it, fsId)
            GLES20.glLinkProgram(it)
            val linkStatus = IntArray(1)
            GLES20.glGetProgramiv(it, GLES20.GL_LINK_STATUS, linkStatus, 0)
            if (linkStatus[0] == 0) {
                val log = GLES20.glGetProgramInfoLog(it)
                GLES20.glDeleteProgram(it)
                throw IllegalStateException("GL program link failed: $log")
            }
        }
        aPos = GLES20.glGetAttribLocation(programId, "aPos")
        aUv = GLES20.glGetAttribLocation(programId, "aUv")
        uYTex = GLES20.glGetUniformLocation(programId, "uYTex")
        uUTex = GLES20.glGetUniformLocation(programId, "uUTex")
        uVTex = GLES20.glGetUniformLocation(programId, "uVTex")
        uOverlayTex = GLES20.glGetUniformLocation(programId, "uOverlayTex")
        uRgbaFallbackTex = GLES20.glGetUniformLocation(programId, "uRgbaFallbackTex")
        uUseRgbaFallback = GLES20.glGetUniformLocation(programId, "uUseRgbaFallback")
        uTargetAspect = GLES20.glGetUniformLocation(programId, "uTargetAspect")
        uSrcAspect = GLES20.glGetUniformLocation(programId, "uSrcAspect")
        uRotation = GLES20.glGetUniformLocation(programId, "uRotation")
        uBlurEnabled = GLES20.glGetUniformLocation(programId, "uBlurEnabled")
        uBlurRect = GLES20.glGetUniformLocation(programId, "uBlurRect")
        uFrostIntensity = GLES20.glGetUniformLocation(programId, "uFrostIntensity")
        uBlurOpacity = GLES20.glGetUniformLocation(programId, "uBlurOpacity")
        uBlurCornerRadius = GLES20.glGetUniformLocation(programId, "uBlurCornerRadius")
        uMirrorFlip = GLES20.glGetUniformLocation(programId, "uMirrorFlip")
        uZoomFactor = GLES20.glGetUniformLocation(programId, "uZoomFactor")
        uColorShift = GLES20.glGetUniformLocation(programId, "uColorShift")
        uTopMaskHeight = GLES20.glGetUniformLocation(programId, "uTopMaskHeight")
        uBottomMaskHeight = GLES20.glGetUniformLocation(programId, "uBottomMaskHeight")
        uEdgeMaskSolid = GLES20.glGetUniformLocation(programId, "uEdgeMaskSolid")
        uBlur2Enabled = GLES20.glGetUniformLocation(programId, "uBlur2Enabled")
        uBlur2Rect = GLES20.glGetUniformLocation(programId, "uBlur2Rect")
    }

    fun drawFrame(
        yTexId: Int,
        uTexId: Int,
        vTexId: Int,
        overlayTexId: Int,
        rgbaFallbackTexId: Int,
        useRgbaFallback: Boolean,
        targetAspect: Float,
        srcAspect: Float,
        rotationDeg: Int,
        blurConfig: BlurOverlayConfig,
        copyrightSafeConfig: CopyrightSafeConfig = CopyrightSafeConfig()
    ) {
        GLES20.glClearColor(0.024f, 0.082f, 0.184f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(programId)

        vertexBuf.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, vertexBuf)

        vertexBuf.position(2)
        GLES20.glEnableVertexAttribArray(aUv)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, vertexBuf)

        GLES20.glUniform1f(uUseRgbaFallback, if (useRgbaFallback) 1f else 0f)
        GLES20.glUniform1f(uTargetAspect, targetAspect)
        GLES20.glUniform1f(uSrcAspect, srcAspect)
        GLES20.glUniform1f(uRotation, rotationDeg.toFloat())
        GLES20.glUniform1f(uBlurEnabled, if (blurConfig.enabled) 1f else 0f)

        val minX = (blurConfig.centerX - blurConfig.widthFraction / 2f).coerceIn(0f, 1f)
        val maxX = (blurConfig.centerX + blurConfig.widthFraction / 2f).coerceIn(0f, 1f)
        val minY = (blurConfig.centerY - blurConfig.heightFraction / 2f).coerceIn(0f, 1f)
        val maxY = (blurConfig.centerY + blurConfig.heightFraction / 2f).coerceIn(0f, 1f)
        GLES20.glUniform4f(uBlurRect, minX, minY, maxX, maxY)
        GLES20.glUniform1f(uFrostIntensity, blurConfig.frostIntensity)
        GLES20.glUniform1f(uBlurOpacity, blurConfig.opacity)
        GLES20.glUniform1f(uBlurCornerRadius, blurConfig.cornerRadiusFraction)
        GLES20.glUniform1f(uMirrorFlip, if (copyrightSafeConfig.activeMirrorFlip) 1f else 0f)
        GLES20.glUniform1f(uZoomFactor, copyrightSafeConfig.activeZoomFactor)
        GLES20.glUniform1f(uColorShift, if (copyrightSafeConfig.activeColorShift) 1f else 0f)
        GLES20.glUniform1f(uTopMaskHeight, blurConfig.effectiveShaderTopMaskHeight())
        GLES20.glUniform1f(uBottomMaskHeight, blurConfig.effectiveShaderBottomMaskHeight())
        GLES20.glUniform1f(uEdgeMaskSolid, if (blurConfig.edgeMaskSolidBlack) 1f else 0f)
        GLES20.glUniform1f(uBlur2Enabled, if (blurConfig.secondaryEnabled) 1f else 0f)
        val minX2 = (blurConfig.secondaryCenterX - blurConfig.secondaryWidthFraction / 2f).coerceIn(0f, 1f)
        val maxX2 = (blurConfig.secondaryCenterX + blurConfig.secondaryWidthFraction / 2f).coerceIn(0f, 1f)
        val minY2 = (blurConfig.secondaryCenterY - blurConfig.secondaryHeightFraction / 2f).coerceIn(0f, 1f)
        val maxY2 = (blurConfig.secondaryCenterY + blurConfig.secondaryHeightFraction / 2f).coerceIn(0f, 1f)
        GLES20.glUniform4f(uBlur2Rect, minX2, minY2, maxX2, maxY2)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, yTexId)
        GLES20.glUniform1i(uYTex, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, uTexId)
        GLES20.glUniform1i(uUTex, 1)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, vTexId)
        GLES20.glUniform1i(uVTex, 2)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE3)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexId)
        GLES20.glUniform1i(uOverlayTex, 3)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE4)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, rgbaFallbackTexId)
        GLES20.glUniform1i(uRgbaFallbackTex, 4)

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)

        GLES20.glDisableVertexAttribArray(aPos)
        GLES20.glDisableVertexAttribArray(aUv)
    }

    fun release() {
        GLES20.glDeleteProgram(programId)
    }

    private fun compileShader(type: Int, src: String): Int {
        val id = GLES20.glCreateShader(type)
        GLES20.glShaderSource(id, src)
        GLES20.glCompileShader(id)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(id)
            GLES20.glDeleteShader(id)
            throw IllegalStateException("GL shader compile failed: $log")
        }
        return id
    }
}
