package com.example.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import com.example.model.EpisodePartResult
import com.example.model.EpisodeSplitMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import kotlin.math.ceil

/**
 * Splits a rendered recap MP4 into TikTok-ready episodes (60s / 90s) using zero-re-encode
 * MediaExtractor/MediaMuxer remuxing, and stamps crisp "PART 1", "PART 2" badges onto
 * episode cover thumbnails.
 */
object EpisodeSplitter {

    data class EpisodeWindow(
        val partNumber: Int,
        val totalParts: Int,
        val startMs: Long,
        val endMs: Long
    )

    internal fun planEpisodeWindows(totalDurationMs: Long, mode: EpisodeSplitMode): List<EpisodeWindow> {
        if (mode == EpisodeSplitMode.OFF || totalDurationMs <= 0L) return emptyList()
        val segMs = mode.segmentDurationMs.coerceAtLeast(15_000L)
        if (totalDurationMs <= segMs + 5_000L) {
            return listOf(EpisodeWindow(partNumber = 1, totalParts = 1, startMs = 0L, endMs = totalDurationMs))
        }
        val rawCount = ceil(totalDurationMs.toDouble() / segMs.toDouble()).toInt().coerceAtLeast(1)
        val windows = mutableListOf<EpisodeWindow>()
        for (idx in 0 until rawCount) {
            val start = idx * segMs
            val end = if (idx == rawCount - 1) totalDurationMs else minOf(totalDurationMs, (idx + 1) * segMs)
            // Merge a tiny trailing tail (< 8s) into the previous episode for cleaner pacing.
            if (idx == rawCount - 1 && (end - start) < 8_000L && windows.isNotEmpty()) {
                val prev = windows.removeAt(windows.lastIndex)
                windows.add(prev.copy(endMs = end))
            } else {
                windows.add(EpisodeWindow(partNumber = idx + 1, totalParts = rawCount, startMs = start, endMs = end))
            }
        }
        val finalTotal = windows.size
        return windows.mapIndexed { i, w -> w.copy(partNumber = i + 1, totalParts = finalTotal) }
    }

    internal fun buildPartCaption(baseCaption: String, partNumber: Int, totalParts: Int): String {
        val cleanBase = baseCaption.trim()
        val suffix = if (partNumber < totalParts) {
            "(Part $partNumber/$totalParts) • အပိုင်း ${partNumber + 1} ကြည့်ရန် Follow လုပ်ခဲ့ပါ!"
        } else {
            "(Part $partNumber/$totalParts • နောက်ဆုံးပိုင်း)"
        }
        return if (cleanBase.isEmpty()) suffix else "$cleanBase\n$suffix"
    }

    suspend fun splitVideoIntoEpisodes(
        sourceVideoFile: File,
        totalDurationMs: Long,
        mode: EpisodeSplitMode,
        outputDir: File,
        baseThumbnailFile: File? = null,
        baseCaption: String = "",
        onProgress: (doneParts: Int, totalParts: Int) -> Unit = { _, _ -> }
    ): List<EpisodePartResult> = withContext(Dispatchers.IO) {
        if (!sourceVideoFile.exists() || mode == EpisodeSplitMode.OFF) return@withContext emptyList()
        val windows = planEpisodeWindows(totalDurationMs, mode)
        if (windows.isEmpty()) return@withContext emptyList()
        outputDir.mkdirs()

        val baseSlug = sourceVideoFile.nameWithoutExtension.take(24).ifBlank { "NT_Recap" }
        val results = mutableListOf<EpisodePartResult>()

        for (window in windows) {
            val outMp4 = File(outputDir, "${baseSlug}_Part${window.partNumber}.mp4")
            val splitOk = if (windows.size == 1) {
                runCatching {
                    sourceVideoFile.copyTo(outMp4, overwrite = true)
                    true
                }.getOrDefault(false)
            } else {
                remuxSegmentMp4(
                    inputFile = sourceVideoFile,
                    outputFile = outMp4,
                    startUs = window.startMs * 1_000L,
                    endUs = window.endMs * 1_000L
                )
            }

            if (!splitOk || !outMp4.exists() || outMp4.length() <= 0L) {
                continue
            }

            val partThumbPath = baseThumbnailFile?.takeIf { it.exists() }?.let { thumb ->
                val outThumb = File(outputDir, "${baseSlug}_Part${window.partNumber}_cover.jpg")
                val ok = renderPartThumbnailWithBadge(thumb, outThumb, window.partNumber, window.totalParts)
                if (ok && outThumb.exists()) outThumb.absolutePath else thumb.absolutePath
            }

            results.add(
                EpisodePartResult(
                    partNumber = window.partNumber,
                    totalParts = window.totalParts,
                    startMs = window.startMs,
                    endMs = window.endMs,
                    videoPath = outMp4.absolutePath,
                    thumbnailPath = partThumbPath,
                    caption = buildPartCaption(baseCaption, window.partNumber, window.totalParts)
                )
            )
            onProgress(results.size, windows.size)
        }
        results
    }

    private fun remuxSegmentMp4(
        inputFile: File,
        outputFile: File,
        startUs: Long,
        endUs: Long
    ): Boolean {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        return try {
            extractor.setDataSource(inputFile.absolutePath)
            val trackCount = extractor.trackCount
            if (trackCount <= 0) return false

            val trackIndexMap = HashMap<Int, Int>(trackCount)
            var maxBufferSize = 1024 * 1024
            var rotationDegrees = 0

            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            for (i in 0 until trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") || mime.startsWith("audio/")) {
                    extractor.selectTrack(i)
                    val dstTrack = muxer.addTrack(format)
                    trackIndexMap[i] = dstTrack
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        maxBufferSize = maxOf(maxBufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                    if (mime.startsWith("video/") && format.containsKey(MediaFormat.KEY_ROTATION)) {
                        rotationDegrees = format.getInteger(MediaFormat.KEY_ROTATION)
                    }
                }
            }
            if (trackIndexMap.isEmpty()) return false
            if (rotationDegrees != 0) {
                runCatching { muxer.setOrientationHint(rotationDegrees) }
            }

            muxer.start()
            extractor.seekTo(startUs.coerceAtLeast(0L), MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val actualStartUs = extractor.sampleTime.coerceAtLeast(0L)
            val buffer = ByteBuffer.allocateDirect(maxBufferSize)
            val info = MediaCodec.BufferInfo()
            var wroteAnySample = false

            while (true) {
                val trackIdx = extractor.sampleTrackIndex
                if (trackIdx < 0) break
                val sampleTime = extractor.sampleTime
                if (sampleTime > endUs) break

                val dstTrack = trackIndexMap[trackIdx]
                if (dstTrack != null) {
                    buffer.clear()
                    val sampleSize = extractor.readSampleData(buffer, 0)
                    if (sampleSize < 0) break
                    info.offset = 0
                    info.size = sampleSize
                    info.presentationTimeUs = (sampleTime - actualStartUs).coerceAtLeast(0L)
                    info.flags = extractor.sampleFlags
                    muxer.writeSampleData(dstTrack, buffer, info)
                    wroteAnySample = true
                }
                extractor.advance()
            }
            wroteAnySample
        } catch (_: Exception) {
            runCatching { if (outputFile.exists()) outputFile.delete() }
            false
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    /**
     * Draws a crisp cinema gold "PART X" badge in the top-left corner of an episode cover JPEG.
     */
    internal fun renderPartThumbnailWithBadge(
        sourceJpeg: File,
        outputJpeg: File,
        partNumber: Int,
        totalParts: Int
    ): Boolean {
        return runCatching {
            val decoded = BitmapFactory.decodeFile(sourceJpeg.absolutePath) ?: return@runCatching false
            val mutable = decoded.copy(Bitmap.Config.ARGB_8888, true)
            if (decoded !== mutable) decoded.recycle()

            val canvas = Canvas(mutable)
            val w = mutable.width.toFloat()
            val badgeText = "PART $partNumber/$totalParts"
            val textSize = (w * 0.056f).coerceIn(28f, 68f)

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(18, 22, 34)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                this.textSize = textSize
            }
            val textWidth = textPaint.measureText(badgeText)
            val padX = textSize * 0.65f
            val padY = textSize * 0.36f
            val margin = w * 0.045f
            val rect = RectF(
                margin,
                margin,
                margin + textWidth + padX * 2f,
                margin + textSize + padY * 2f
            )

            val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(150, 0, 0, 0)
            }
            val shadowRect = RectF(rect).apply { offset(4f, 6f) }
            canvas.drawRoundRect(shadowRect, textSize * 0.45f, textSize * 0.45f, shadowPaint)

            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    rect.left, rect.top, rect.right, rect.bottom,
                    Color.rgb(255, 224, 102),
                    Color.rgb(245, 166, 35),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, textSize * 0.45f, textSize * 0.45f, bgPaint)

            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = (textSize * 0.08f).coerceAtLeast(2.5f)
                color = Color.argb(230, 255, 250, 220)
            }
            canvas.drawRoundRect(rect, textSize * 0.45f, textSize * 0.45f, borderPaint)

            val fm = textPaint.fontMetrics
            val baseline = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
            canvas.drawText(badgeText, rect.left + padX, baseline, textPaint)

            outputJpeg.parentFile?.mkdirs()
            FileOutputStream(outputJpeg).use { out ->
                mutable.compress(Bitmap.CompressFormat.JPEG, 92, out)
            }
            mutable.recycle()
            true
        }.getOrDefault(false)
    }
}
