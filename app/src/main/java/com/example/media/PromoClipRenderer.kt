package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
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
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.model.ClipTransitionEffect
import com.example.model.VideoAspectRatioOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Combines user-selected screenshots with smooth clip transitions (Fade / Slide / Zoom / Flash),
 * optional Burmese Nara Mini v1 voiceover audio (.wav), and synced Burmese captions into a
 * ready-to-post TikTok/YouTube H.264/AAC MP4 promo clip.
 */
object PromoClipRenderer {

    private const val FPS = 24
    private const val AUDIO_SAMPLE_RATE = 44100
    private const val AUDIO_BITRATE = 128_000
    private const val VIDEO_BITRATE = 3_600_000
    private const val DEFAULT_MS_PER_SLIDE = 3_000L
    private const val DEFAULT_TRANSITION_MS = 480L
    const val HOOK_DURATION_MS = 2_200L
    const val OUTRO_DURATION_MS = 2_500L

    fun shouldDrawHookOverlay(frameMs: Long, totalDurationMs: Long, hookTitle: String): Boolean {
        if (hookTitle.isBlank() || totalDurationMs <= 0L) return false
        val effectiveEnd = min(HOOK_DURATION_MS, totalDurationMs / 2L).coerceAtLeast(600L)
        return frameMs in 0L..effectiveEnd
    }

    fun shouldDrawOutroOverlay(frameMs: Long, totalDurationMs: Long, outroCta: String): Boolean {
        if (outroCta.isBlank() || totalDurationMs < 2_000L) return false
        val outroLen = min(OUTRO_DURATION_MS, totalDurationMs / 2L).coerceAtLeast(800L)
        return frameMs >= (totalDurationMs - outroLen) && frameMs <= totalDurationMs
    }

    fun loopPcmToLength(src: ShortArray, targetLength: Int): ShortArray {
        if (targetLength <= 0) return ShortArray(0)
        if (src.isEmpty()) return ShortArray(targetLength)
        val out = ShortArray(targetLength)
        var pos = 0
        while (pos < targetLength) {
            val copyLen = min(src.size, targetLength - pos)
            System.arraycopy(src, 0, out, pos, copyLen)
            pos += copyLen
        }
        return out
    }

    fun mixVoiceWithCustomBgm(
        voicePcm: ShortArray?,
        rawBgmPcm: ShortArray?,
        targetSamples: Int,
        bgmVolume: Float,
        sampleRate: Int = AUDIO_SAMPLE_RATE
    ): ShortArray {
        val voiceTimeline = IntArray(targetSamples.coerceAtLeast(1))
        if (voicePcm != null && voicePcm.isNotEmpty()) {
            val copyLen = min(voicePcm.size, voiceTimeline.size)
            for (i in 0 until copyLen) {
                voiceTimeline[i] = voicePcm[i].toInt()
            }
        }
        if (rawBgmPcm == null || rawBgmPcm.isEmpty() || bgmVolume <= 0.005f) {
            return ShortArray(voiceTimeline.size) { i ->
                voiceTimeline[i].coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        val loopedBgm = loopPcmToLength(rawBgmPcm, voiceTimeline.size)
        return com.example.audio.DialogueRemover.mixWithVoiceover(
            voiceTimeline = voiceTimeline,
            bgBed = loopedBgm,
            bgMixLevel = bgmVolume.coerceIn(0f, 1f),
            sampleRate = sampleRate
        )
    }

    fun decodeCustomBgmPcm(context: Context, bgmPath: String?, targetSampleRate: Int = AUDIO_SAMPLE_RATE): ShortArray? {
        if (bgmPath.isNullOrBlank()) return null
        val file = File(bgmPath)
        if (!file.exists() || file.length() <= 0L) return null
        return runCatching {
            VideoProcessor.decodeAudioTrackToStereoOrMonoPcm(
                context = context,
                uri = null,
                filePath = file.absolutePath,
                targetSampleRate = targetSampleRate
            )?.toMono()
        }.getOrNull()
    }

    fun drawHookOverlay(
        canvas: Canvas,
        title: String,
        outW: Int,
        outH: Int,
        frameMs: Long,
        totalDurationMs: Long,
        typeface: Typeface = Typeface.DEFAULT,
        maxEndMs: Long = HOOK_DURATION_MS
    ) {
        val text = title.trim()
        if (text.isEmpty()) return
        val effectiveEnd = min(maxEndMs, totalDurationMs / 2L).coerceAtLeast(600L).toFloat()
        val progress = (frameMs.toFloat() / effectiveEnd).coerceIn(0f, 1f)
        val alpha = when {
            progress < 0.14f -> progress / 0.14f
            progress > 0.80f -> (1f - progress) / 0.20f
            else -> 1f
        }.coerceIn(0f, 1f)
        if (alpha <= 0.02f) return

        val alphaInt = (alpha * 255f).roundToInt()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alpha * 228f).roundToInt(), 26, 86, 255)
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb((alpha * 195f).roundToInt(), 255, 255, 255)
        }
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alpha * 120f).roundToInt(), 2, 6, 23)
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH * 0.34f, scrimPaint)

        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alphaInt, 255, 255, 255)
            textSize = (outW * 0.060f).coerceIn(28f, 56f)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
            setShadowLayer(10f, 0f, 4f, Color.argb(alphaInt, 0, 0, 0))
        }
        val maxTextW = (outW * 0.80f).toInt().coerceAtLeast(140)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.18f)
            .setMaxLines(2)
            .build()
        val padH = 34f
        val padV = 20f
        val boxW = min(outW * 0.88f, maxTextW + padH * 2f)
        val boxH = layout.height + padV * 2f
        val left = (outW - boxW) / 2f
        val top = outH * 0.12f
        val scale = if (progress < 0.16f) 0.88f + 0.12f * (progress / 0.16f) else 1f
        val rect = RectF(left, top, left + boxW, top + boxH)
        canvas.save()
        canvas.scale(scale, scale, outW / 2f, top + boxH / 2f)
        canvas.drawRoundRect(rect, 26f, 26f, bgPaint)
        canvas.drawRoundRect(rect, 26f, 26f, borderPaint)
        canvas.translate((outW - maxTextW) / 2f, top + padV)
        layout.draw(canvas)
        canvas.restore()
    }

    fun drawBrandedOutroCard(
        canvas: Canvas,
        outW: Int,
        outH: Int,
        frameMs: Long,
        outroStartMs: Long,
        outroDurationMs: Long,
        channelName: String,
        ctaText: String,
        subHintText: String,
        logoBitmap: Bitmap?,
        typeface: Typeface = Typeface.DEFAULT
    ) {
        val safeLen = outroDurationMs.coerceAtLeast(800L).toFloat()
        val local = ((frameMs - outroStartMs).toFloat() / safeLen).coerceIn(0f, 1f)
        val fadeIn = if (local < 0.18f) local / 0.18f else 1f
        val alphaInt = (fadeIn * 255f).roundToInt().coerceIn(0, 255)
        val shortSide = min(outW, outH).toFloat()

        // Full-screen royal-navy cinematic gradient backdrop
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, outW.toFloat(), outH.toFloat(),
                intArrayOf(
                    Color.argb(alphaInt, 8, 18, 44),
                    Color.argb(alphaInt, 18, 42, 108),
                    Color.argb(alphaInt, 9, 20, 52)
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), bgPaint)

        // Subtle radial glow behind center emblem
        val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((fadeIn * 52f).roundToInt(), 56, 189, 248)
        }
        canvas.drawCircle(outW / 2f, outH * 0.44f, shortSide * 0.36f, glowPaint)

        val centerY = outH * 0.48f
        var cursorY = centerY - shortSide * 0.24f

        // 1. Circular Channel Logo with crisp accent ring
        val logoSize = (shortSide * 0.24f).coerceIn(96f, 240f)
        val logoCenterX = outW / 2f
        val logoCenterY = cursorY + logoSize / 2f
        if (logoBitmap != null && !logoBitmap.isRecycled) {
            val dest = RectF(
                logoCenterX - logoSize / 2f,
                logoCenterY - logoSize / 2f,
                logoCenterX + logoSize / 2f,
                logoCenterY + logoSize / 2f
            )
            val imgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = alphaInt
            }
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (shortSide * 0.012f).coerceIn(4f, 12f)
                color = Color.argb(alphaInt, 26, 86, 255)
            }
            canvas.drawCircle(logoCenterX, logoCenterY, logoSize / 2f + ringPaint.strokeWidth, ringPaint)
            canvas.drawBitmap(logoBitmap, null, dest, imgPaint)
        } else {
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alphaInt, 26, 86, 255)
            }
            val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (shortSide * 0.01f).coerceIn(4f, 10f)
                color = Color.argb((fadeIn * 215f).roundToInt(), 255, 255, 255)
            }
            canvas.drawCircle(logoCenterX, logoCenterY, logoSize / 2f, badgePaint)
            canvas.drawCircle(logoCenterX, logoCenterY, logoSize / 2f, ringPaint)
            val initial = channelName.trim().take(2).ifBlank { "NT" }.uppercase()
            val initPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alphaInt, 255, 255, 255)
                textSize = logoSize * 0.36f
                textAlign = Paint.Align.CENTER
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
            }
            val fm = initPaint.fontMetrics
            canvas.drawText(initial, logoCenterX, logoCenterY - (fm.ascent + fm.descent) / 2f, initPaint)
        }
        cursorY += logoSize + shortSide * 0.055f

        val maxTextW = (outW * 0.84f).toInt().coerceAtLeast(160)

        // 2. Channel Name
        val displayChannel = channelName.trim()
        if (displayChannel.isNotEmpty()) {
            val chPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(alphaInt, 255, 255, 255)
                textSize = (shortSide * 0.068f).coerceIn(30f, 64f)
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                setShadowLayer(10f, 0f, 4f, Color.argb((fadeIn * 170f).roundToInt(), 0, 0, 0))
            }
            val chLayout = StaticLayout.Builder.obtain(displayChannel, 0, displayChannel.length, chPaint, maxTextW)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .build()
            canvas.save()
            canvas.translate((outW - maxTextW) / 2f, cursorY)
            chLayout.draw(canvas)
            canvas.restore()
            cursorY += chLayout.height + shortSide * 0.03f
        }

        // 3. Call-To-Action Headline
        val displayCta = ctaText.trim().ifBlank { "နောက်အပိုင်း စောင့်ကြည့်ပါ" }
        val ctaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alphaInt, 191, 219, 254)
            textSize = (shortSide * 0.052f).coerceIn(24f, 48f)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        val ctaLayout = StaticLayout.Builder.obtain(displayCta, 0, displayCta.length, ctaPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.22f)
            .setMaxLines(3)
            .build()
        canvas.save()
        canvas.translate((outW - maxTextW) / 2f, cursorY)
        ctaLayout.draw(canvas)
        canvas.restore()
        cursorY += ctaLayout.height + shortSide * 0.06f

        // 4. Crisp Royal Blue Engagement Pill
        val displayHint = subHintText.trim().ifBlank { "Like • Follow • Comment" }
        val pillTextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alphaInt, 255, 255, 255)
            textSize = (shortSide * 0.036f).coerceIn(18f, 34f)
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        val hintW = pillTextPaint.measureText(displayHint)
        val pillPadH = shortSide * 0.055f
        val pillPadV = shortSide * 0.024f
        val pillRect = RectF(
            outW / 2f - hintW / 2f - pillPadH,
            cursorY,
            outW / 2f + hintW / 2f + pillPadH,
            cursorY + pillTextPaint.textSize + pillPadV * 2f
        )
        val pillBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alphaInt, 26, 86, 255)
        }
        val pillBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb((fadeIn * 185f).roundToInt(), 255, 255, 255)
        }
        canvas.drawRoundRect(pillRect, pillRect.height() / 2f, pillRect.height() / 2f, pillBg)
        canvas.drawRoundRect(pillRect, pillRect.height() / 2f, pillRect.height() / 2f, pillBorder)
        val fm = pillTextPaint.fontMetrics
        val textCenterY = pillRect.centerY() - (fm.ascent + fm.descent) / 2f
        canvas.drawText(displayHint, outW / 2f - hintW / 2f, textCenterY, pillTextPaint)
    }

    fun drawOutroOverlay(
        canvas: Canvas,
        ctaText: String,
        outW: Int,
        outH: Int,
        frameMs: Long,
        totalDurationMs: Long
    ) {
        val text = ctaText.trim()
        if (text.isEmpty()) return
        val outroLen = min(OUTRO_DURATION_MS, totalDurationMs / 2L).coerceAtLeast(800L).toFloat()
        val local = ((frameMs - (totalDurationMs - outroLen)).toFloat() / outroLen).coerceIn(0f, 1f)
        val alpha = if (local < 0.20f) local / 0.20f else 1f
        val alphaInt = (alpha * 255f).roundToInt()

        val dimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alpha * 195f).roundToInt(), 5, 10, 26)
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), outH.toFloat(), dimPaint)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((alpha * 235f).roundToInt(), 6, 182, 212)
        }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 4f
            color = Color.argb((alpha * 210f).roundToInt(), 255, 255, 255)
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alphaInt, 255, 255, 255)
            textSize = (outW * 0.058f).coerceIn(28f, 54f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(8f, 0f, 3f, Color.argb(alphaInt, 0, 0, 0))
        }
        val subPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(alphaInt, 224, 242, 254)
            textSize = (outW * 0.036f).coerceIn(18f, 34f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val maxTextW = (outW * 0.80f).toInt().coerceAtLeast(140)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(8f, 1.18f)
            .setMaxLines(4)
            .build()
        val hintText = "Like • Follow • Comment"
        val hintW = subPaint.measureText(hintText)
        val padH = 38f
        val padV = 34f
        val boxW = min(outW * 0.88f, maxTextW + padH * 2f)
        val boxH = layout.height + padV * 2f + 56f
        val left = (outW - boxW) / 2f
        val top = (outH - boxH) / 2f
        val cardRect = RectF(left, top, left + boxW, top + boxH)
        canvas.drawRoundRect(cardRect, 30f, 30f, badgePaint)
        canvas.drawRoundRect(cardRect, 30f, 30f, strokePaint)
        canvas.save()
        canvas.translate((outW - maxTextW) / 2f, top + padV)
        layout.draw(canvas)
        canvas.restore()
        canvas.drawText(hintText, (outW - hintW) / 2f, top + boxH - 28f, subPaint)
    }

    data class SlideWindow(
        val index: Int,
        val startMs: Long,
        val endMs: Long
    ) {
        val durationMs: Long get() = max(1L, endMs - startMs)
    }

    /**
     * Splits a Burmese/English promo script cleanly at sentence boundaries so Nara Mini v1
     * synthesizes every line crisply without truncating long paragraphs.
     */
    fun splitScriptForTts(rawScript: String, maxCharsPerChunk: Int = 140): List<String> {
        val cleaned = rawScript
            .replace("\r\n", "\n")
            .replace(Regex("[\\u200B\\uFEFF]"), "")
            .trim()
        if (cleaned.isEmpty()) return emptyList()

        val rawParts = cleaned
            .split(Regex("(?<=[။!?\\n])"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        val out = mutableListOf<String>()
        for (part in rawParts) {
            if (part.length <= maxCharsPerChunk) {
                out.add(part)
            } else {
                // Sub-split long sentences at commas/spaces safely
                val tokens = part.split(Regex("(?<=[၊,])|\\s+")).filter { it.isNotBlank() }
                val acc = StringBuilder()
                for (tok in tokens) {
                    if (acc.isNotEmpty() && acc.length + 1 + tok.length > maxCharsPerChunk) {
                        out.add(acc.toString().trim())
                        acc.setLength(0)
                    }
                    if (acc.isNotEmpty()) acc.append(' ')
                    acc.append(tok)
                }
                if (acc.isNotEmpty()) out.add(acc.toString().trim())
            }
        }
        return out
    }

    /**
     * Computes contiguous slide display windows matching either the generated voiceover
     * duration or 3 seconds per screenshot when silent.
     */
    fun computeSlideSchedule(
        slideCount: Int,
        totalDurationMs: Long
    ): List<SlideWindow> {
        if (slideCount <= 0) return emptyList()
        val safeTotal = if (totalDurationMs >= 1_000L) totalDurationMs else slideCount * DEFAULT_MS_PER_SLIDE
        val step = safeTotal.toDouble() / slideCount.toDouble()
        return List(slideCount) { idx ->
            val start = (idx * step).roundToInt().toLong()
            val end = if (idx == slideCount - 1) safeTotal else ((idx + 1) * step).roundToInt().toLong()
            SlideWindow(index = idx, startMs = start, endMs = max(start + 250L, end))
        }
    }

    /**
     * Distributes caption display timings proportionally to text length across the total duration.
     */
    fun buildCaptionCues(
        scriptChunks: List<String>,
        totalDurationMs: Long
    ): List<Pair<Pair<Long, Long>, String>> {
        val valid = scriptChunks.map { it.trim() }.filter { it.isNotEmpty() }
        if (valid.isEmpty() || totalDurationMs <= 0L) return emptyList()
        val weights = valid.map { it.length.coerceAtLeast(4).toDouble() }
        val totalWeight = weights.sum().coerceAtLeast(1.0)
        var cursor = 0L
        return valid.mapIndexed { idx, line ->
            val span = if (idx == valid.lastIndex) {
                (totalDurationMs - cursor).coerceAtLeast(300L)
            } else {
                ((weights[idx] / totalWeight) * totalDurationMs).roundToInt().toLong().coerceAtLeast(350L)
            }
            val start = cursor
            val end = min(totalDurationMs, cursor + span)
            cursor = end
            (start to max(start + 200L, end)) to line
        }
    }

    fun resolveClipDimensions(option: VideoAspectRatioOption): Pair<Int, Int> {
        return when (option) {
            VideoAspectRatioOption.RATIO_16_9 -> 1280 to 720
            else -> 720 to 1280 // Default crisp vertical TikTok 9:16
        }
    }

    /**
     * Builds a video-only [CompactedTimelinePlan] that trims/re-times an uploaded screen
     * recording so its visual timeline aligns cleanly with the Burmese voiceover duration.
     *
     * Always pass `preCompactedAudio = true` to [GlVideoRenderer.renderFullLengthRecapMp4]
     * so the Burmese voiceover stays at natural 1.0x speed while only video frames are cut/paced.
     */
    fun buildRecordingSyncPlan(
        videoDurationMs: Long,
        voiceDurationMs: Long,
        scriptChunks: List<String>,
        syncMode: com.example.model.RecordingSyncMode
    ): CompactedTimelinePlan {
        val safeVideo = videoDurationMs.coerceAtLeast(1_000L)
        val safeTarget = if (voiceDurationMs > 300L) voiceDurationMs else safeVideo
        val captions = buildCaptionCues(scriptChunks, safeTarget)
        val cueModels = captions.mapIndexed { idx, (range, text) ->
            com.example.model.SubtitleCue(
                dialogueId = "promo_$idx",
                subtitleText = text,
                displaySubtitleText = text,
                startTimeMs = range.first,
                endTimeMs = range.second,
                voiceAudioPath = ""
            )
        }

        // No voiceover yet: keep original recording intact at 1.0x
        if (voiceDurationMs <= 300L) {
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, safeVideo, 0L)),
                remappedCues = cueModels,
                totalOutputDurationMs = safeVideo,
                skippedDurationMs = 0L,
                isCompacted = false,
                playbackSpeedFactor = 1.0f
            )
        }

        // Case 1: TRIM_END — preserve natural 1.0x speed, cut cleanly at voiceover end
        if (syncMode == com.example.model.RecordingSyncMode.TRIM_END) {
            val keptEnd = min(safeVideo, safeTarget)
            val skipped = max(0L, safeVideo - keptEnd)
            val speed = if (safeVideo < safeTarget) {
                (safeVideo.toFloat() / safeTarget.toFloat()).coerceIn(0.85f, 1.0f)
            } else 1.0f
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, keptEnd, 0L)),
                remappedCues = cueModels,
                totalOutputDurationMs = safeTarget,
                skippedDurationMs = skipped,
                isCompacted = skipped > 150L || speed < 0.99f,
                playbackSpeedFactor = speed
            )
        }

        // Case 2: AUTO_FIT — keep the whole demo aligned with the Burmese voiceover
        if (safeVideo <= safeTarget) {
            // Video shorter than voiceover: gently slow down (down to 0.85x) & hold last frame
            val slowFactor = (safeVideo.toFloat() / safeTarget.toFloat()).coerceIn(0.85f, 1.0f)
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, safeVideo, 0L)),
                remappedCues = cueModels,
                totalOutputDurationMs = safeTarget,
                skippedDurationMs = 0L,
                isCompacted = slowFactor < 0.99f,
                playbackSpeedFactor = slowFactor
            )
        }

        val rawRatio = safeVideo.toFloat() / safeTarget.toFloat()
        if (rawRatio <= 1.38f) {
            // Slight difference: smooth subtle speed-up so zero footage is dropped
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, safeVideo, 0L)),
                remappedCues = cueModels,
                totalOutputDurationMs = safeTarget,
                skippedDurationMs = 0L,
                isCompacted = true,
                playbackSpeedFactor = rawRatio
            )
        }

        // Much longer recording: cut evenly-spaced highlight slices spanning start -> middle -> end
        // weighted slightly faster (1.18x) so maximum demo action fits comfortably inside voiceover.
        val mildSpeed = 1.18f
        val desiredKeptSourceMs = (safeTarget * mildSpeed).roundToInt().toLong().coerceIn(500L, safeVideo)
        val sliceCount = max(2, scriptChunks.size.coerceIn(3, 6))
        val sliceDurationMs = max(250L, desiredKeptSourceMs / sliceCount)
        val maxStartOffset = max(0L, safeVideo - sliceDurationMs)

        val ranges = mutableListOf<KeepTimeRange>()
        var outCursor = 0L
        for (i in 0 until sliceCount) {
            val frac = if (sliceCount == 1) 0.0 else i.toDouble() / (sliceCount - 1).toDouble()
            val idealStart = (maxStartOffset * frac).roundToInt().toLong()
            val srcStart = idealStart.coerceIn(0L, safeVideo)
            val srcEnd = min(safeVideo, srcStart + sliceDurationMs)
            // Ensure slices never overlap backwards
            val prevEnd = ranges.lastOrNull()?.sourceEndMs ?: 0L
            val safeStart = max(srcStart, prevEnd)
            val safeEnd = min(safeVideo, max(safeStart + 100L, srcEnd))
            if (safeEnd > safeStart) {
                val r = KeepTimeRange(sourceStartMs = safeStart, sourceEndMs = safeEnd, outputStartMs = outCursor)
                ranges.add(r)
                outCursor += r.durationMs
            }
        }

        if (ranges.isEmpty()) {
            return CompactedTimelinePlan(
                ranges = listOf(KeepTimeRange(0L, min(safeVideo, safeTarget), 0L)),
                remappedCues = cueModels,
                totalOutputDurationMs = safeTarget,
                skippedDurationMs = max(0L, safeVideo - safeTarget),
                isCompacted = true,
                playbackSpeedFactor = 1.0f
            )
        }

        val finalSpeed = (outCursor.toFloat() / safeTarget.toFloat()).coerceIn(0.85f, 1.38f)
        val skipped = max(0L, safeVideo - outCursor)
        return CompactedTimelinePlan(
            ranges = ranges,
            remappedCues = cueModels,
            totalOutputDurationMs = safeTarget,
            skippedDurationMs = skipped,
            isCompacted = true,
            playbackSpeedFactor = finalSpeed
        )
    }

    fun describeRecordingSyncPlan(plan: CompactedTimelinePlan, sourceDurationMs: Long): String {
        val srcSec = String.format(java.util.Locale.US, "%.1fs", sourceDurationMs / 1000.0)
        val outSec = String.format(java.util.Locale.US, "%.1fs", plan.totalOutputDurationMs / 1000.0)
        return buildString {
            append("$srcSec → $outSec")
            if (plan.ranges.size > 1) append(" • ${plan.ranges.size} Highlight Cuts")
            else if (plan.skippedDurationMs > 300L) append(" • ${String.format(java.util.Locale.US, "%.1fs", plan.skippedDurationMs / 1000.0)} ဖြတ်")
            if (plan.playbackSpeedFactor > 1.03f || plan.playbackSpeedFactor < 0.97f) {
                append(" • ${String.format(java.util.Locale.US, "%.2fx", plan.playbackSpeedFactor)}")
            }
        }
    }

    suspend fun renderPromoClipMp4(
        context: Context,
        screenshotPaths: List<String>,
        voiceWavPath: String?,
        scriptText: String,
        transitionEffect: ClipTransitionEffect,
        aspectRatioOption: VideoAspectRatioOption,
        burnCaptions: Boolean,
        outMp4File: File,
        customBgmPath: String? = null,
        customBgmVolume: Float = 0.25f,
        hookTitleText: String = "",
        outroCtaText: String = "",
        onProgress: (Float, String) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        if (screenshotPaths.isEmpty()) {
            throw IllegalArgumentException("Screenshot ပုံ အနည်းဆုံး ၁ ပုံ ရွေးချယ်ပေးပါ။")
        }

        val (outW, outH) = resolveClipDimensions(aspectRatioOption)
        onProgress(0.06f, "Screenshot ပုံများ ပြင်ဆင်နေသည်...")

        val preparedSlides = screenshotPaths.mapNotNull { path ->
            prepareSlideBackdropAndCard(path, outW, outH)
        }
        if (preparedSlides.isEmpty()) {
            throw IllegalStateException("ရွေးချယ်ထားသော ပုံများကို ဖတ်ရှု၍ မရပါ။")
        }

        val voicePcm = voiceWavPath
            ?.takeIf { File(it).exists() }
            ?.let { VideoProcessor.decodeWavFileToMonoPcm(File(it), targetSampleRate = AUDIO_SAMPLE_RATE) }

        val minDurationMs = preparedSlides.size * 2_200L
        val voiceDurationMs = if (voicePcm != null && voicePcm.isNotEmpty()) {
            (voicePcm.size.toLong() * 1000L) / AUDIO_SAMPLE_RATE.toLong()
        } else 0L
        val totalDurationMs = if (voiceDurationMs > 0L) {
            max(voiceDurationMs + 350L, 1_500L)
        } else {
            max(minDurationMs, preparedSlides.size * DEFAULT_MS_PER_SLIDE)
        }

        val targetSamples = ((totalDurationMs * AUDIO_SAMPLE_RATE) / 1000L).toInt().coerceAtLeast(AUDIO_SAMPLE_RATE)
        val rawBgmPcm = decodeCustomBgmPcm(context, customBgmPath, AUDIO_SAMPLE_RATE)
        val finalPcm = mixVoiceWithCustomBgm(
            voicePcm = voicePcm,
            rawBgmPcm = rawBgmPcm,
            targetSamples = targetSamples,
            bgmVolume = customBgmVolume,
            sampleRate = AUDIO_SAMPLE_RATE
        )

        val schedule = computeSlideSchedule(preparedSlides.size, totalDurationMs)
        val chunks = if (burnCaptions && scriptText.isNotBlank()) splitScriptForTts(scriptText, 72) else emptyList()
        val captionCues = buildCaptionCues(chunks, if (voiceDurationMs > 0L) voiceDurationMs else totalDurationMs)

        val cacheDir = outMp4File.parentFile ?: context.cacheDir
        val tempAudioM4a = File(cacheDir, "tmp_promo_audio_${System.currentTimeMillis()}.m4a")
        val tempVideoMp4 = File(cacheDir, "tmp_promo_video_${System.currentTimeMillis()}.mp4")

        try {
            onProgress(0.14f, "Audio Track ထုတ်လုပ်နေသည်...")
            encodePcmToM4a(finalPcm, tempAudioM4a)

            onProgress(0.20f, "Clip Effect များဖြင့် Video Encode လုပ်နေသည်...")
            encodeSlidesToMp4(
                preparedSlides = preparedSlides,
                schedule = schedule,
                captionCues = captionCues,
                transitionEffect = transitionEffect,
                outW = outW,
                outH = outH,
                totalDurationMs = totalDurationMs,
                outVideoMp4 = tempVideoMp4,
                hookTitleText = hookTitleText,
                outroCtaText = outroCtaText
            ) { p ->
                onProgress(0.20f + p * 0.72f, "Clip Video ပြုလုပ်နေသည် (${(p * 100).toInt()}%)...")
            }

            onProgress(0.94f, "MP4 ဖိုင် ပေါင်းစည်းနေသည်...")
            muxVideoAndAudio(tempVideoMp4, tempAudioM4a, outMp4File)
            onProgress(1.0f, "Promo Video ထုတ်လုပ်ပြီးပါပြီ!")
            totalDurationMs
        } finally {
            preparedSlides.forEach { it.recycle() }
            runCatching { tempAudioM4a.delete() }
            runCatching { tempVideoMp4.delete() }
        }
    }

    private class PreparedSlide(
        val backdrop: Bitmap,
        val card: Bitmap,
        val cardLeft: Float,
        val cardTop: Float
    ) {
        fun recycle() {
            runCatching { backdrop.recycle() }
            runCatching { card.recycle() }
        }
    }

    private fun prepareSlideBackdropAndCard(path: String, outW: Int, outH: Int): PreparedSlide? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sampleSize = 1
            val maxSide = max(bounds.outWidth, bounds.outHeight)
            while (maxSide / sampleSize > 1600) sampleSize *= 2
            val src = BitmapFactory.decodeFile(
                path,
                BitmapFactory.Options().apply { inSampleSize = sampleSize }
            ) ?: return@runCatching null

            // 1. Soft blurred dark-tinted atmospheric backdrop (fills 9:16 or 16:9 edge-to-edge)
            val smallW = max(24, outW / 18)
            val smallH = max(24, outH / 18)
            val tiny = Bitmap.createScaledBitmap(centerCropToAspect(src, outW.toFloat() / outH.toFloat()), smallW, smallH, true)
            val backdrop = Bitmap.createScaledBitmap(tiny, outW, outH, true)
            tiny.recycle()
            val bdCanvas = Canvas(backdrop)
            bdCanvas.drawColor(Color.argb(148, 8, 15, 32))

            // 2. Crisp rounded foreground screenshot card scaled cleanly inside margins
            val maxCardW = outW * 0.90f
            val maxCardH = outH * 0.78f
            val scale = min(maxCardW / src.width.toFloat(), maxCardH / src.height.toFloat())
            val cw = (src.width * scale).roundToInt().coerceAtLeast(64)
            val ch = (src.height * scale).roundToInt().coerceAtLeast(64)
            val scaledSrc = Bitmap.createScaledBitmap(src, cw, ch, true)
            if (scaledSrc != src) src.recycle()

            val card = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
            val cCanvas = Canvas(card)
            val cornerRadius = min(cw, ch) * 0.045f
            val pathClip = Path().apply {
                addRoundRect(RectF(0f, 0f, cw.toFloat(), ch.toFloat()), cornerRadius, cornerRadius, Path.Direction.CW)
            }
            cCanvas.save()
            cCanvas.clipPath(pathClip)
            cCanvas.drawBitmap(scaledSrc, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            cCanvas.restore()
            scaledSrc.recycle()

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = Color.argb(110, 255, 255, 255)
            }
            cCanvas.drawRoundRect(
                RectF(1.5f, 1.5f, cw - 1.5f, ch - 1.5f),
                cornerRadius,
                cornerRadius,
                borderPaint
            )

            PreparedSlide(
                backdrop = backdrop,
                card = card,
                cardLeft = (outW - cw) / 2f,
                cardTop = (outH - ch) / 2f - outH * 0.03f
            )
        }.getOrNull()
    }

    private fun centerCropToAspect(src: Bitmap, targetAspect: Float): Bitmap {
        val srcAspect = src.width.toFloat() / src.height.toFloat()
        val cropW: Int
        val cropH: Int
        val x: Int
        val y: Int
        if (srcAspect > targetAspect) {
            cropH = src.height
            cropW = (cropH * targetAspect).roundToInt().coerceIn(1, src.width)
            x = (src.width - cropW) / 2
            y = 0
        } else {
            cropW = src.width
            cropH = (cropW / targetAspect).roundToInt().coerceIn(1, src.height)
            x = 0
            y = (src.height - cropH) / 2
        }
        return Bitmap.createBitmap(src, x, y, cropW, cropH)
    }

    private fun encodeSlidesToMp4(
        preparedSlides: List<PreparedSlide>,
        schedule: List<SlideWindow>,
        captionCues: List<Pair<Pair<Long, Long>, String>>,
        transitionEffect: ClipTransitionEffect,
        outW: Int,
        outH: Int,
        totalDurationMs: Long,
        outVideoMp4: File,
        hookTitleText: String = "",
        outroCtaText: String = "",
        onProgress: (Float) -> Unit
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, outW, outH).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, VIDEO_BITRATE)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        val inputSurface = encoder.createInputSurface()
        encoder.start()

        val egl = SimpleEglWindow(inputSurface, outW, outH)
        val muxer = MediaMuxer(outVideoMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var trackIndex = -1
        var muxerStarted = false
        val bufferInfo = MediaCodec.BufferInfo()

        val frameBitmap = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(frameBitmap)
        val slidePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 0, 0, 0)
        }
        val gradientPaint = Paint().apply {
            shader = LinearGradient(
                0f, outH * 0.68f, 0f, outH.toFloat(),
                Color.TRANSPARENT, Color.argb(185, 4, 10, 24),
                Shader.TileMode.CLAMP
            )
        }
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = (outW * 0.048f).coerceIn(26f, 44f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(8f, 0f, 3f, Color.argb(210, 0, 0, 0))
        }
        val captionBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(150, 8, 18, 42)
        }

        val totalFrames = max(1, ((totalDurationMs * FPS) / 1000L).toInt())

        fun drainEncoder(endOfStream: Boolean) {
            if (endOfStream) encoder.signalEndOfInputStream()
            while (true) {
                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, if (endOfStream) 10_000 else 0)
                when {
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (!endOfStream) break
                    }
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
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                    }
                }
            }
        }

        try {
            egl.makeCurrent()
            for (frameIdx in 0 until totalFrames) {
                val frameMs = (frameIdx.toLong() * 1000L) / FPS.toLong()
                val curWindow = schedule.firstOrNull { frameMs < it.endMs } ?: schedule.last()
                val curSlide = preparedSlides[curWindow.index]
                val localProgress = ((frameMs - curWindow.startMs).toFloat() / curWindow.durationMs.toFloat()).coerceIn(0f, 1f)
                val transitionMs = min(DEFAULT_TRANSITION_MS, curWindow.durationMs / 3L).coerceAtLeast(120L)
                val timeIntoSlide = (frameMs - curWindow.startMs).coerceAtLeast(0L)
                val prevSlide = if (curWindow.index > 0) preparedSlides[curWindow.index - 1] else null

                canvas.drawColor(Color.rgb(8, 15, 32))

                if (prevSlide != null && timeIntoSlide < transitionMs) {
                    val t = (timeIntoSlide.toFloat() / transitionMs.toFloat()).coerceIn(0f, 1f)
                    val eased = t * t * (3f - 2f * t) // smoothstep
                    drawTransitionFrame(
                        canvas = canvas,
                        prev = prevSlide,
                        curr = curSlide,
                        easedT = eased,
                        localProgress = localProgress,
                        effect = transitionEffect,
                        outW = outW,
                        outH = outH,
                        slidePaint = slidePaint,
                        shadowPaint = shadowPaint
                    )
                } else {
                    drawSingleSlide(
                        canvas = canvas,
                        slide = curSlide,
                        outW = outW,
                        outH = outH,
                        scale = 1.0f + localProgress * 0.05f,
                        offsetX = 0f,
                        alpha = 255,
                        slidePaint = slidePaint,
                        shadowPaint = shadowPaint
                    )
                }

                // Bottom caption scrim + synced Burmese script text
                val activeCaption = captionCues.firstOrNull { (range, _) ->
                    frameMs >= range.first && frameMs < range.second
                }?.second
                if (!activeCaption.isNullOrBlank()) {
                    canvas.drawRect(0f, outH * 0.68f, outW.toFloat(), outH.toFloat(), gradientPaint)
                    drawCaptionPill(canvas, activeCaption, outW, outH, textPaint, captionBgPaint)
                }

                if (shouldDrawHookOverlay(frameMs, totalDurationMs, hookTitleText)) {
                    drawHookOverlay(canvas, hookTitleText, outW, outH, frameMs, totalDurationMs)
                }
                if (shouldDrawOutroOverlay(frameMs, totalDurationMs, outroCtaText)) {
                    drawOutroOverlay(canvas, outroCtaText, outW, outH, frameMs, totalDurationMs)
                }

                egl.drawBitmap(frameBitmap)
                val ptsNs = (frameIdx.toLong() * 1_000_000_000L) / FPS.toLong()
                egl.setPresentationTime(ptsNs)
                egl.swapBuffers()
                drainEncoder(endOfStream = false)

                if (frameIdx % 4 == 0 || frameIdx == totalFrames - 1) {
                    onProgress((frameIdx + 1).toFloat() / totalFrames.toFloat())
                }
            }
            drainEncoder(endOfStream = true)
        } finally {
            runCatching { frameBitmap.recycle() }
            runCatching { egl.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            runCatching { inputSurface.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun drawTransitionFrame(
        canvas: Canvas,
        prev: PreparedSlide,
        curr: PreparedSlide,
        easedT: Float,
        localProgress: Float,
        effect: ClipTransitionEffect,
        outW: Int,
        outH: Int,
        slidePaint: Paint,
        shadowPaint: Paint
    ) {
        when (effect) {
            ClipTransitionEffect.CROSSFADE -> {
                drawSingleSlide(canvas, prev, outW, outH, 1.05f, 0f, 255, slidePaint, shadowPaint)
                drawSingleSlide(canvas, curr, outW, outH, 1.0f + localProgress * 0.05f, 0f, (easedT * 255f).roundToInt(), slidePaint, shadowPaint)
            }
            ClipTransitionEffect.SLIDE_LEFT -> {
                drawSingleSlide(canvas, prev, outW, outH, 1.04f, -outW * easedT, 255, slidePaint, shadowPaint)
                drawSingleSlide(canvas, curr, outW, outH, 1.0f + localProgress * 0.04f, outW * (1f - easedT), 255, slidePaint, shadowPaint)
            }
            ClipTransitionEffect.ZOOM_PULSE -> {
                drawSingleSlide(canvas, prev, outW, outH, 1.05f + 0.14f * easedT, 0f, ((1f - easedT) * 255f).roundToInt(), slidePaint, shadowPaint)
                drawSingleSlide(canvas, curr, outW, outH, 0.90f + 0.10f * easedT, 0f, (easedT * 255f).roundToInt(), slidePaint, shadowPaint)
            }
            ClipTransitionEffect.FLASH_CUT -> {
                val base = if (easedT < 0.5f) prev else curr
                drawSingleSlide(canvas, base, outW, outH, 1.0f + localProgress * 0.05f, 0f, 255, slidePaint, shadowPaint)
                val flashStrength = (1f - kotlin.math.abs(easedT * 2f - 1f)).coerceIn(0f, 1f)
                canvas.drawColor(Color.argb((flashStrength * 225f).roundToInt(), 255, 255, 255))
            }
        }
    }

    private fun drawSingleSlide(
        canvas: Canvas,
        slide: PreparedSlide,
        outW: Int,
        outH: Int,
        scale: Float,
        offsetX: Float,
        alpha: Int,
        slidePaint: Paint,
        shadowPaint: Paint
    ) {
        val clampedAlpha = alpha.coerceIn(0, 255)
        if (clampedAlpha <= 0) return
        slidePaint.alpha = clampedAlpha
        shadowPaint.alpha = ((clampedAlpha / 255f) * 95f).roundToInt()

        canvas.save()
        canvas.translate(offsetX, 0f)
        canvas.drawBitmap(slide.backdrop, 0f, 0f, slidePaint)

        val cx = outW / 2f
        val cy = slide.cardTop + slide.card.height / 2f
        canvas.scale(scale, scale, cx, cy)
        val shadowRect = RectF(
            slide.cardLeft + 8f,
            slide.cardTop + 14f,
            slide.cardLeft + slide.card.width + 8f,
            slide.cardTop + slide.card.height + 14f
        )
        canvas.drawRoundRect(shadowRect, 22f, 22f, shadowPaint)
        canvas.drawBitmap(slide.card, slide.cardLeft, slide.cardTop, slidePaint)
        canvas.restore()
    }

    private fun drawCaptionPill(
        canvas: Canvas,
        text: String,
        outW: Int,
        outH: Int,
        textPaint: TextPaint,
        bgPaint: Paint
    ) {
        val maxTextW = (outW * 0.84f).toInt().coerceAtLeast(120)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, maxTextW)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(6f, 1.15f)
            .setMaxLines(3)
            .build()
        val padH = 26f
        val padV = 16f
        val pillW = maxTextW + padH * 2f
        val pillH = layout.height + padV * 2f
        val left = (outW - pillW) / 2f
        val top = (outH * 0.86f - pillH / 2f).coerceIn(outH * 0.10f, outH - pillH - 28f)

        canvas.drawRoundRect(RectF(left, top, left + pillW, top + pillH), 20f, 20f, bgPaint)
        canvas.save()
        canvas.translate(left + padH, top + padV)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun encodePcmToM4a(pcm: ShortArray, outM4a: File) {
        val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, AUDIO_SAMPLE_RATE, 1).apply {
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
        var cursor = 0
        var inputDone = false
        var outputDone = false

        try {
            while (!outputDone) {
                if (!inputDone) {
                    val inIdx = encoder.dequeueInputBuffer(10_000)
                    if (inIdx >= 0) {
                        val inBuf = encoder.getInputBuffer(inIdx)!!
                        inBuf.clear()
                        if (cursor >= pcm.size) {
                            encoder.queueInputBuffer(
                                inIdx, 0, 0, (pcm.size.toLong() * 1_000_000L) / AUDIO_SAMPLE_RATE,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM
                            )
                            inputDone = true
                        } else {
                            val count = min(chunkShorts, pcm.size - cursor)
                            val bytes = ByteArray(count * 2)
                            ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(pcm, cursor, count)
                            inBuf.put(bytes)
                            encoder.queueInputBuffer(
                                inIdx, 0, bytes.size, (cursor.toLong() * 1_000_000L) / AUDIO_SAMPLE_RATE, 0
                            )
                            cursor += count
                        }
                    }
                }
                val outIdx = encoder.dequeueOutputBuffer(bufferInfo, 10_000)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> if (!muxerStarted) {
                        trackIndex = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    outIdx >= 0 -> {
                        val outBuf = encoder.getOutputBuffer(outIdx)
                        if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            muxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                        }
                        encoder.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outputDone = true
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

    private fun muxVideoAndAudio(videoMp4: File, audioM4a: File, finalMp4: File) {
        val vExt = MediaExtractor()
        val aExt = MediaExtractor()
        val muxer = MediaMuxer(finalMp4.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            vExt.setDataSource(videoMp4.absolutePath)
            val vIdx = (0 until vExt.trackCount).first { vExt.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/") }
            vExt.selectTrack(vIdx)
            val outV = muxer.addTrack(vExt.getTrackFormat(vIdx))

            aExt.setDataSource(audioM4a.absolutePath)
            val aIdx = (0 until aExt.trackCount).first { aExt.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
            aExt.selectTrack(aIdx)
            val outA = muxer.addTrack(aExt.getTrackFormat(aIdx))

            muxer.start()
            val buf = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()

            while (true) {
                val sz = vExt.readSampleData(buf, 0)
                if (sz < 0) break
                info.set(0, sz, vExt.sampleTime, if ((vExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(outV, buf, info)
                vExt.advance()
            }
            while (true) {
                val sz = aExt.readSampleData(buf, 0)
                if (sz < 0) break
                info.set(0, sz, aExt.sampleTime, if ((aExt.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(outA, buf, info)
                aExt.advance()
            }
        } finally {
            runCatching { vExt.release() }
            runCatching { aExt.release() }
            runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    /** Saves a generated Burmese voiceover WAV cleanly into Music/NT Recap (zero storage perms on API 29+). */
    suspend fun saveAudioWavToDevice(
        context: Context,
        wavFile: File,
        displayName: String
    ): String = withContext(Dispatchers.IO) {
        if (!wavFile.exists()) throw IllegalStateException("အသံဖိုင် မတွေ့ရှိပါ။")
        val safeName = if (displayName.endsWith(".wav", ignoreCase = true)) displayName else "$displayName.wav"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, safeName)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/wav")
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/NT Recap")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("အသံဖိုင် သိမ်းဆည်း၍ မရပါ။")
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(wavFile).use { input -> input.copyTo(out) }
            } ?: throw IllegalStateException("အသံဖိုင် ရေးသား၍ မရပါ။")
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Music/NT Recap/$safeName"
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "NT Recap").apply { mkdirs() }
            val dest = File(dir, safeName)
            FileInputStream(wavFile).use { input -> FileOutputStream(dest).use { out -> input.copyTo(out) } }
            dest.name
        }
    }

    /** Minimal EGL14 + GLES20 textured quad window for reliable MediaCodec surface rendering. */
    private class SimpleEglWindow(surface: android.view.Surface, private val width: Int, private val height: Int) {
        private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var eglSurface: EGLSurface = EGL14.EGL_NO_SURFACE
        private var program = 0
        private var textureId = 0
        private var posLoc = 0
        private var texLoc = 0

        private val quadVertices: FloatBuffer = ByteBuffer.allocateDirect(16 * 4)
            .order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(floatArrayOf(
                    -1f, -1f, 0f, 1f,
                    1f, -1f, 1f, 1f,
                    -1f, 1f, 0f, 0f,
                    1f, 1f, 1f, 0f
                ))
                position(0)
            }

        init {
            display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            val vers = IntArray(2)
            EGL14.eglInitialize(display, vers, 0, vers, 1)
            val attribs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
                0x3142, 1, // EGL_RECORDABLE_ANDROID
                EGL14.EGL_NONE
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            EGL14.eglChooseConfig(display, attribs, 0, configs, 0, 1, numConfigs, 0)
            val ctxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, ctxAttribs, 0)
            eglSurface = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
        }

        fun makeCurrent() {
            EGL14.eglMakeCurrent(display, eglSurface, eglSurface, context)
            if (program == 0) {
                val vs = compileShader(
                    GLES20.GL_VERTEX_SHADER,
                    "attribute vec2 aPos; attribute vec2 aTex; varying vec2 vTex; void main(){ gl_Position=vec4(aPos,0.0,1.0); vTex=aTex; }"
                )
                val fs = compileShader(
                    GLES20.GL_FRAGMENT_SHADER,
                    "precision mediump float; uniform sampler2D uTex; varying vec2 vTex; void main(){ gl_FragColor=texture2D(uTex,vTex); }"
                )
                program = GLES20.glCreateProgram().also {
                    GLES20.glAttachShader(it, vs)
                    GLES20.glAttachShader(it, fs)
                    GLES20.glLinkProgram(it)
                }
                posLoc = GLES20.glGetAttribLocation(program, "aPos")
                texLoc = GLES20.glGetAttribLocation(program, "aTex")
                val tex = IntArray(1)
                GLES20.glGenTextures(1, tex, 0)
                textureId = tex[0]
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            }
            GLES20.glViewport(0, 0, width, height)
        }

        private fun compileShader(type: Int, src: String): Int = GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, src)
            GLES20.glCompileShader(it)
        }

        fun drawBitmap(bmp: Bitmap) {
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
            GLES20.glUseProgram(program)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textureId)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bmp, 0)

            quadVertices.position(0)
            GLES20.glEnableVertexAttribArray(posLoc)
            GLES20.glVertexAttribPointer(posLoc, 2, GLES20.GL_FLOAT, false, 16, quadVertices)
            quadVertices.position(2)
            GLES20.glEnableVertexAttribArray(texLoc)
            GLES20.glVertexAttribPointer(texLoc, 2, GLES20.GL_FLOAT, false, 16, quadVertices)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }

        fun setPresentationTime(ns: Long) {
            EGLExt.eglPresentationTimeANDROID(display, eglSurface, ns)
        }

        fun swapBuffers() {
            EGL14.eglSwapBuffers(display, eglSurface)
        }

        fun release() {
            if (display !== EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (eglSurface !== EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, eglSurface)
                if (context !== EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(display)
            }
            display = EGL14.EGL_NO_DISPLAY
            context = EGL14.EGL_NO_CONTEXT
            eglSurface = EGL14.EGL_NO_SURFACE
        }
    }
}
