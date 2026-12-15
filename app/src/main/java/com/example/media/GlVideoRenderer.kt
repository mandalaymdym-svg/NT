package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.Surface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.BlurOverlayConfig
import com.example.model.LogoConfig
import com.example.model.SubtitleConfig
import com.example.model.TranscriptSegment
import com.example.model.VideoMeta
import com.example.model.WatermarkConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min

object GlVideoRenderer {

    private const val OUT_WIDTH = 720
    private const val OUT_HEIGHT = 1280
    private const val FPS = 30
    private const val VIDEO_BITRATE = 3_600_000
    private const val AUDIO_SAMPLE_RATE = 44100
    private const val AUDIO_BITRATE = 128_000

    suspend fun renderFullLengthRecapMp4(
        context: Context,
        videoMeta: VideoMeta,
        segments: List<TranscriptSegment>,
        timelinePcm: ShortArray,
        subtitleConfig: SubtitleConfig,
        blurConfig: BlurOverlayConfig,
        logoConfig: LogoConfig,
        watermarkConfig: WatermarkConfig,
        outMp4File: File,
        onProgress: (Float) -> Unit
    ) = withContext(Dispatchers.IO) {
        val cacheDir = outMp4File.parentFile ?: context.cacheDir
        val tempAudioM4a = File(cacheDir, "tmp_audio_${System.currentTimeMillis()}.m4a")
        val tempVideoMp4 = File(cacheDir, "tmp_video_${System.currentTimeMillis()}.mp4")

        try {
            // 1. Encode full-duration AAC audio track (0 -> durationMs)
            onProgress(0.05f)
            encodePcmToM4a(timelinePcm, tempAudioM4a)
            onProgress(0.14f)

            // 2. Render & encode full-duration 9:16 H.264 video with frosted blur, logo, watermark, subtitles
            encodeVideoWithOverlays(
                context = context,
                videoMeta = videoMeta,
                segments = segments,
                subtitleConfig = subtitleConfig,
                blurConfig = blurConfig,
                logoConfig = logoConfig,
                watermarkConfig = watermarkConfig,
                outVideoOnlyMp4 = tempVideoMp4
            ) { videoProgress ->
                onProgress(0.14f + videoProgress * 0.78f)
            }

            // 3. Mux full-duration video + full-duration AAC audio into final MP4
            onProgress(0.94f)
            muxVideoAndAudio(tempVideoMp4, tempAudioM4a, outMp4File)
            onProgress(1.0f)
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

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (sampleCursor >= pcm.size) {
                            val endPtsUs = (pcm.size.toLong() * 1_000_000L) / AUDIO_SAMPLE_RATE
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
                            val ptsUs = (sampleCursor.toLong() * 1_000_000L) / AUDIO_SAMPLE_RATE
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
        segments: List<TranscriptSegment>,
        subtitleConfig: SubtitleConfig,
        blurConfig: BlurOverlayConfig,
        logoConfig: LogoConfig,
        watermarkConfig: WatermarkConfig,
        outVideoOnlyMp4: File,
        onProgress: (Float) -> Unit
    ) {
        val totalDurationMs = max(1000L, videoMeta.durationMs)
        val totalFrames = max(30L, (totalDurationMs * FPS) / 1000L)

        // Setup Video Encoder
        val encFormat = MediaFormat.createVideoFormat(
            MediaFormat.MIMETYPE_VIDEO_AVC,
            OUT_WIDTH,
            OUT_HEIGHT
        ).apply {
            setInteger(
                MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface
            )
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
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

        // Setup EGL on encoder input surface
        val eglHelper = EglSurfaceContext(encoderInputSurface)
        eglHelper.makeCurrent()

        val oesTexId = createOesTexture()
        val overlayTexId = create2dTexture()

        val frameThread = HandlerThread("GlDecoderFrameThread").apply { start() }
        val frameHandler = Handler(frameThread.looper)
        val frameLock = Object()
        var frameAvailable = false

        val surfaceTexture = SurfaceTexture(oesTexId).apply {
            setOnFrameAvailableListener({
                synchronized(frameLock) {
                    frameAvailable = true
                    frameLock.notifyAll()
                }
            }, frameHandler)
        }
        val decoderSurface = Surface(surfaceTexture)

        // Setup Video Extractor & Decoder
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
        require(srcVideoTrack >= 0 && srcFormat != null) { "No video track found in selected file" }
        extractor.selectTrack(srcVideoTrack)

        val decoder = MediaCodec.createDecoderByType(srcFormat.getString(MediaFormat.KEY_MIME)!!)
        decoder.configure(srcFormat, decoderSurface, null, 0)
        decoder.start()

        // Compute effective display aspect ratio
        val effectiveW = if (videoMeta.rotation == 90 || videoMeta.rotation == 270) videoMeta.height else videoMeta.width
        val effectiveH = if (videoMeta.rotation == 90 || videoMeta.rotation == 270) videoMeta.width else videoMeta.height
        val srcAspect = effectiveW.toFloat() / max(1, effectiveH).toFloat()

        // Prepare GL Shader Program
        val glProgram = RecapGlProgram()
        val stMatrix = FloatArray(16)
        android.opengl.Matrix.setIdentityM(stMatrix, 0)

        // Prepare CPU Overlay Bitmap (Circular Logo + Watermark + Active Subtitle)
        val logoBitmap = loadLogoBitmap(context, logoConfig.imageUri)
        val myanmarTypeface = runCatching {
            ResourcesCompat.getFont(context, R.font.noto_sans_myanmar)
        }.getOrNull() ?: Typeface.DEFAULT
        val overlayBitmap = Bitmap.createBitmap(OUT_WIDTH, OUT_HEIGHT, Bitmap.Config.ARGB_8888)
        val overlayCanvas = Canvas(overlayBitmap)
        var lastRenderedSub: String? = "__INIT__"

        val decInfo = MediaCodec.BufferInfo()
        val encInfo = MediaCodec.BufferInfo()
        var decInputDone = false
        var decOutputDone = false
        var lastDecodedPtsUs = -1L

        try {
            for (frameIdx in 0 until totalFrames) {
                val targetPtsUs = (frameIdx * 1_000_000L) / FPS
                val targetPtsNs = targetPtsUs * 1000L
                val currentMs = targetPtsUs / 1000L

                // Advance decoder until it reaches or passes targetPtsUs (or finishes EOS)
                var decTryAgainCount = 0
                while (!decOutputDone && lastDecodedPtsUs < targetPtsUs) {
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
                    if (outIdx >= 0) {
                        decTryAgainCount = 0
                        val doRender = decInfo.size > 0
                        if (doRender) {
                            synchronized(frameLock) {
                                frameAvailable = false
                            }
                        }
                        decoder.releaseOutputBuffer(outIdx, doRender)
                        if (doRender) {
                            synchronized(frameLock) {
                                if (!frameAvailable) {
                                    frameLock.wait(120)
                                }
                            }
                            surfaceTexture.updateTexImage()
                            surfaceTexture.getTransformMatrix(stMatrix)
                            lastDecodedPtsUs = decInfo.presentationTimeUs
                        }
                        if ((decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decOutputDone = true
                        }
                    } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER && decInputDone) {
                        decTryAgainCount++
                        if (decTryAgainCount > 15) {
                            decOutputDone = true
                            break
                        }
                    }
                }

                // Update overlay texture whenever subtitle text changes
                val activeSub = segments.firstOrNull { currentMs in it.startMs..it.endMs }?.burmeseText.orEmpty()
                if (activeSub != lastRenderedSub) {
                    drawOverlayBitmap(
                        canvas = overlayCanvas,
                        logoBitmap = logoBitmap,
                        logoConfig = logoConfig,
                        watermarkConfig = watermarkConfig,
                        subtitleText = activeSub,
                        subtitleConfig = subtitleConfig,
                        myanmarTypeface = myanmarTypeface
                    )
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexId)
                    GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, overlayBitmap, 0)
                    lastRenderedSub = activeSub
                }

                // Draw GL Frame (Video + Frosted Blur + Overlay Texture)
                GLES20.glViewport(0, 0, OUT_WIDTH, OUT_HEIGHT)
                glProgram.drawFrame(
                    oesTexId = oesTexId,
                    overlayTexId = overlayTexId,
                    stMatrix = stMatrix,
                    srcAspect = srcAspect,
                    blurConfig = blurConfig
                )

                // CRITICAL: Set exact presentation timestamp so output video has full duration!
                eglHelper.setPresentationTime(targetPtsNs)
                eglHelper.swapBuffers()

                // Drain available encoded H.264 packets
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
            runCatching { logoBitmap?.recycle() }
            runCatching { overlayBitmap.recycle() }
            runCatching { glProgram.release() }
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { extractor.release() }
            runCatching { surfaceTexture.release() }
            runCatching { decoderSurface.release() }
            runCatching { frameThread.quitSafely() }
            runCatching { eglHelper.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { encoderInputSurface.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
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
                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break
                    }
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
                    vSrcIdx = i
                    vFormat = f
                    break
                }
            }
            vExt.selectTrack(vSrcIdx)

            aExt.setDataSource(audioM4a.absolutePath)
            var aSrcIdx = -1
            var aFormat: MediaFormat? = null
            for (i in 0 until aExt.trackCount) {
                val f = aExt.getTrackFormat(i)
                if (f.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")) {
                    aSrcIdx = i
                    aFormat = f
                    break
                }
            }
            aExt.selectTrack(aSrcIdx)

            val outVideoTrack = muxer.addTrack(vFormat!!)
            val outAudioTrack = muxer.addTrack(aFormat!!)
            muxer.start()

            val buf = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                val size = vExt.readSampleData(buf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = vExt.sampleTime
                info.flags = if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
                muxer.writeSampleData(outVideoTrack, buf, info)
                vExt.advance()
            }

            while (true) {
                val size = aExt.readSampleData(buf, 0)
                if (size < 0) break
                info.offset = 0
                info.size = size
                info.presentationTimeUs = aExt.sampleTime
                info.flags = if ((aExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) {
                    MediaCodec.BUFFER_FLAG_KEY_FRAME
                } else 0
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

    private fun loadLogoBitmap(context: Context, uriStr: String?): Bitmap? {
        if (uriStr.isNullOrBlank()) return null
        return runCatching {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        }.getOrNull()
    }

    private fun drawOverlayBitmap(
        canvas: Canvas,
        logoBitmap: Bitmap?,
        logoConfig: LogoConfig,
        watermarkConfig: WatermarkConfig,
        subtitleText: String,
        subtitleConfig: SubtitleConfig,
        myanmarTypeface: Typeface
    ) {
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)

        // 1. Circular Logo
        if (logoBitmap != null) {
            val diameter = (OUT_WIDTH * logoConfig.sizeFraction).coerceIn(48f, 240f)
            val cx = (OUT_WIDTH * logoConfig.xFraction).coerceIn(diameter / 2f, OUT_WIDTH - diameter / 2f)
            val cy = (OUT_HEIGHT * logoConfig.yFraction).coerceIn(diameter / 2f, OUT_HEIGHT - diameter / 2f)
            val rect = RectF(cx - diameter / 2f, cy - diameter / 2f, cx + diameter / 2f, cy + diameter / 2f)

            canvas.save()
            val clipPath = Path().apply { addOval(rect, Path.Direction.CW) }
            canvas.clipPath(clipPath)
            canvas.drawBitmap(logoBitmap, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            canvas.restore()

            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                color = Color.argb(210, 255, 255, 255)
            }
            canvas.drawOval(rect, ringPaint)
        }

        // 2. Watermark Name
        if (watermarkConfig.text.isNotBlank()) {
            val scaleFactor = OUT_WIDTH / 360f
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = watermarkConfig.textColorArgb
                alpha = (watermarkConfig.opacity * 255).toInt().coerceIn(30, 255)
                textSize = watermarkConfig.fontSizeSp * scaleFactor
                typeface = Typeface.create(myanmarTypeface, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
                setShadowLayer(6f, 0f, 2f, Color.argb(170, 0, 0, 0))
            }
            val wx = (OUT_WIDTH * watermarkConfig.xFraction).coerceIn(80f, OUT_WIDTH - 80f)
            val wy = (OUT_HEIGHT * watermarkConfig.yFraction).coerceIn(40f, OUT_HEIGHT - 30f)
            canvas.drawText(watermarkConfig.text, wx, wy, wmPaint)
        }

        // 3. Timed Burmese Subtitle with Text Color, Outline Color, Bold Font & Y Position
        if (subtitleText.isNotBlank()) {
            val scaleFactor = OUT_WIDTH / 360f
            val weightStyle = if (subtitleConfig.isBold) Typeface.BOLD else Typeface.NORMAL
            val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = subtitleConfig.textColorArgb
                textSize = subtitleConfig.fontSizeSp * scaleFactor
                typeface = Typeface.create(myanmarTypeface, weightStyle)
                setShadowLayer(8f, 0f, 3f, Color.argb(180, 0, 0, 0))
            }
            val strokePaint = TextPaint(fillPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = subtitleConfig.outlineThickness * 2.2f
                strokeJoin = Paint.Join.ROUND
                color = subtitleConfig.outlineColorArgb
            }

            val boxWidth = (OUT_WIDTH * 0.86f).toInt()
            val fillLayout = StaticLayout.Builder.obtain(
                subtitleText, 0, subtitleText.length, fillPaint, boxWidth
            ).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(4f, 1.12f)
                .build()

            val strokeLayout = StaticLayout.Builder.obtain(
                subtitleText, 0, subtitleText.length, strokePaint, boxWidth
            ).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(4f, 1.12f)
                .build()

            val drawY = (OUT_HEIGHT * subtitleConfig.verticalPosition - fillLayout.height / 2f)
                .coerceIn(40f, (OUT_HEIGHT - fillLayout.height - 40).toFloat())

            canvas.save()
            canvas.translate((OUT_WIDTH - boxWidth) / 2f, drawY)
            if (Color.alpha(subtitleConfig.outlineColorArgb) > 0) {
                strokeLayout.draw(canvas)
            }
            fillLayout.draw(canvas)
            canvas.restore()
        }
    }

    private fun createOesTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, ids[0])
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }

    private fun create2dTexture(): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        return ids[0]
    }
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
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            0x3142, 1, // EGL_RECORDABLE_ANDROID
            EGL14.EGL_NONE
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        EGL14.eglChooseConfig(eglDisplay, attribList, 0, configs, 0, 1, numConfigs, 0)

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

private class RecapGlProgram {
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
    private val uStMatrix: Int
    private val uVideoTex: Int
    private val uOverlayTex: Int
    private val uSrcAspect: Int
    private val uBlurEnabled: Int
    private val uBlurRect: Int
    private val uFrostIntensity: Int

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
            #extension GL_OES_EGL_image_external : require
            precision mediump float;
            varying vec2 vScreenUv;
            uniform mat4 uStMatrix;
            uniform samplerExternalOES uVideoTex;
            uniform sampler2D uOverlayTex;
            uniform float uSrcAspect;
            uniform int uBlurEnabled;
            uniform vec4 uBlurRect;
            uniform float uFrostIntensity;

            vec2 mapCoverUv(vec2 uv, float targetAspect, float srcAspect) {
                if (srcAspect > targetAspect) {
                    float scale = targetAspect / srcAspect;
                    return vec2((uv.x - 0.5) * scale + 0.5, uv.y);
                } else {
                    float scale = srcAspect / targetAspect;
                    return vec2(uv.x, (uv.y - 0.5) * scale + 0.5);
                }
            }

            vec3 sampleVideoColor(vec2 screenUv, float targetAspect, float srcAspect, out bool inFg) {
                if (srcAspect > targetAspect * 1.15) {
                    float fgH = targetAspect / srcAspect;
                    float yMin = 0.5 - fgH * 0.5;
                    float yMax = 0.5 + fgH * 0.5;
                    if (screenUv.y >= yMin && screenUv.y <= yMax) {
                        inFg = true;
                        vec2 fgUv = vec2(screenUv.x, (screenUv.y - yMin) / fgH);
                        vec2 tUv = (uStMatrix * vec4(fgUv, 0.0, 1.0)).xy;
                        return texture2D(uVideoTex, tUv).rgb;
                    } else {
                        inFg = false;
                        vec2 bgUv = mapCoverUv(screenUv, targetAspect, srcAspect);
                        vec3 sum = vec3(0.0);
                        for (int dx = -1; dx <= 1; dx++) {
                            for (int dy = -1; dy <= 1; dy++) {
                                vec2 off = bgUv + vec2(float(dx), float(dy)) * 0.018;
                                vec2 tUv = (uStMatrix * vec4(clamp(off, 0.0, 1.0), 0.0, 1.0)).xy;
                                sum += texture2D(uVideoTex, tUv).rgb;
                            }
                        }
                        return (sum / 9.0) * 0.42;
                    }
                } else {
                    inFg = true;
                    vec2 coverUv = mapCoverUv(screenUv, targetAspect, srcAspect);
                    vec2 tUv = (uStMatrix * vec4(coverUv, 0.0, 1.0)).xy;
                    return texture2D(uVideoTex, tUv).rgb;
                }
            }

            void main() {
                float targetAspect = 0.5625;
                bool dummy;
                vec3 baseColor = sampleVideoColor(vScreenUv, targetAspect, uSrcAspect, dummy);

                // Translucent Frosted Blur Box (UI top-left coordinates)
                vec2 uiUv = vec2(vScreenUv.x, 1.0 - vScreenUv.y);
                if (uBlurEnabled == 1) {
                    if (uiUv.x >= uBlurRect.x && uiUv.x <= uBlurRect.z &&
                        uiUv.y >= uBlurRect.y && uiUv.y <= uBlurRect.w) {
                        vec3 blurSum = vec3(0.0);
                        float stepSize = mix(0.005, 0.016, uFrostIntensity);
                        for (int ix = -2; ix <= 2; ix++) {
                            for (int iy = -2; iy <= 2; iy++) {
                                vec2 sampleScreen = clamp(vScreenUv + vec2(float(ix) * stepSize, float(iy) * stepSize * 0.5625), 0.0, 1.0);
                                bool d2;
                                blurSum += sampleVideoColor(sampleScreen, targetAspect, uSrcAspect, d2);
                            }
                        }
                        vec3 blurred = blurSum / 25.0;
                        // Frosted glass translucent tint (never solid black!)
                        baseColor = mix(blurred, vec3(0.92, 0.95, 1.0), 0.14 * uFrostIntensity);

                        // Subtle frosted glass border
                        float edgeDist = min(
                            min(uiUv.x - uBlurRect.x, uBlurRect.z - uiUv.x),
                            min(uiUv.y - uBlurRect.y, uBlurRect.w - uiUv.y)
                        );
                        if (edgeDist < 0.003) {
                            baseColor = mix(baseColor, vec3(1.0), 0.25);
                        }
                    }
                }

                // Alpha-blend CPU overlay (circular logo, watermark, timed Burmese subtitles)
                vec4 ov = texture2D(uOverlayTex, uiUv);
                vec3 finalRgb = mix(baseColor, ov.rgb, ov.a);
                gl_FragColor = vec4(finalRgb, 1.0);
            }
        """.trimIndent()

        val vsId = compileShader(GLES20.GL_VERTEX_SHADER, vs)
        val fsId = compileShader(GLES20.GL_FRAGMENT_SHADER, fs)
        programId = GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, vsId)
            GLES20.glAttachShader(it, fsId)
            GLES20.glLinkProgram(it)
        }
        aPos = GLES20.glGetAttribLocation(programId, "aPos")
        aUv = GLES20.glGetAttribLocation(programId, "aUv")
        uStMatrix = GLES20.glGetUniformLocation(programId, "uStMatrix")
        uVideoTex = GLES20.glGetUniformLocation(programId, "uVideoTex")
        uOverlayTex = GLES20.glGetUniformLocation(programId, "uOverlayTex")
        uSrcAspect = GLES20.glGetUniformLocation(programId, "uSrcAspect")
        uBlurEnabled = GLES20.glGetUniformLocation(programId, "uBlurEnabled")
        uBlurRect = GLES20.glGetUniformLocation(programId, "uBlurRect")
        uFrostIntensity = GLES20.glGetUniformLocation(programId, "uFrostIntensity")
    }

    fun drawFrame(
        oesTexId: Int,
        overlayTexId: Int,
        stMatrix: FloatArray,
        srcAspect: Float,
        blurConfig: BlurOverlayConfig
    ) {
        GLES20.glClearColor(0.04f, 0.05f, 0.07f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
        GLES20.glUseProgram(programId)

        vertexBuf.position(0)
        GLES20.glEnableVertexAttribArray(aPos)
        GLES20.glVertexAttribPointer(aPos, 2, GLES20.GL_FLOAT, false, 16, vertexBuf)

        vertexBuf.position(2)
        GLES20.glEnableVertexAttribArray(aUv)
        GLES20.glVertexAttribPointer(aUv, 2, GLES20.GL_FLOAT, false, 16, vertexBuf)

        GLES20.glUniformMatrix4fv(uStMatrix, 1, false, stMatrix, 0)
        GLES20.glUniform1f(uSrcAspect, srcAspect)
        GLES20.glUniform1i(uBlurEnabled, if (blurConfig.enabled) 1 else 0)

        val minX = (blurConfig.centerX - blurConfig.widthFraction / 2f).coerceIn(0f, 1f)
        val maxX = (blurConfig.centerX + blurConfig.widthFraction / 2f).coerceIn(0f, 1f)
        val minY = (blurConfig.centerY - blurConfig.heightFraction / 2f).coerceIn(0f, 1f)
        val maxY = (blurConfig.centerY + blurConfig.heightFraction / 2f).coerceIn(0f, 1f)
        GLES20.glUniform4f(uBlurRect, minX, minY, maxX, maxY)
        GLES20.glUniform1f(uFrostIntensity, blurConfig.frostIntensity)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId)
        GLES20.glUniform1i(uVideoTex, 0)

        GLES20.glActiveTexture(GLES20.GL_TEXTURE1)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, overlayTexId)
        GLES20.glUniform1i(uOverlayTex, 1)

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
        return id
    }
}
