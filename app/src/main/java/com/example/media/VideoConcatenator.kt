package com.example.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import com.example.model.BlurOverlayConfig
import com.example.model.CopyrightSafeConfig
import com.example.model.SubtitleConfig
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoMeta
import com.example.model.VideoQualityOption
import com.example.model.WatermarkConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.max

/**
 * Concatenates optional normalized Intro and Outro MP4 clips around a rendered recap MP4.
 * Intro/Outro clips are normalized to match the main clip's dimensions/frame-rate/audio format
 * using GlVideoRenderer, then losslessly remuxed together with monotonic PTS offsets.
 */
object VideoConcatenator {

    private const val AUDIO_SAMPLE_RATE = 44100

    /**
     * Pure helper to compute normalized clip duration capped safely for intro/outro bumpers.
     */
    fun clampBumperDurationMs(rawDurationMs: Long, maxBumperMs: Long = 15_000L): Long =
        rawDurationMs.coerceIn(500L, maxBumperMs)

    /**
     * Appends/prepends optional intro and outro clips to [mainMp4File].
     * Returns true if concat succeeded and [mainMp4File] now contains the combined video.
     * Falls back safely (leaving [mainMp4File] untouched) if a bumper clip is missing or unreadable.
     */
    suspend fun applyIntroAndOutroIfConfigured(
        context: Context,
        introPath: String?,
        outroPath: String?,
        mainMp4File: File,
        aspectRatioOption: VideoAspectRatioOption,
        qualityOption: VideoQualityOption,
        onStatus: (String) -> Unit = {}
    ): Boolean = withContext(Dispatchers.IO) {
        val introSrc = introPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 1024L }
        val outroSrc = outroPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() && it.length() > 1024L }
        if (introSrc == null && outroSrc == null) return@withContext false

        val workDir = mainMp4File.parentFile ?: context.cacheDir
        val tempFiles = mutableListOf<File>()
        try {
            val segments = mutableListOf<File>()

            if (introSrc != null) {
                onStatus("Intro Clip ပေါင်းထည့်နေသည်...")
                val normIntro = File(workDir, "tmp_intro_norm_${System.currentTimeMillis()}.mp4")
                tempFiles.add(normIntro)
                if (normalizeBumperClip(context, introSrc, normIntro, aspectRatioOption, qualityOption)) {
                    segments.add(normIntro)
                }
            }

            segments.add(mainMp4File)

            if (outroSrc != null) {
                onStatus("Outro Clip ပေါင်းထည့်နေသည်...")
                val normOutro = File(workDir, "tmp_outro_norm_${System.currentTimeMillis()}.mp4")
                tempFiles.add(normOutro)
                if (normalizeBumperClip(context, outroSrc, normOutro, aspectRatioOption, qualityOption)) {
                    segments.add(normOutro)
                }
            }

            if (segments.size < 2) return@withContext false

            val mergedOut = File(workDir, "tmp_concat_${System.currentTimeMillis()}.mp4")
            tempFiles.add(mergedOut)
            onStatus("Intro / Video / Outro ပေါင်းစည်းနေသည်...")
            concatMatchingMp4s(segments, mergedOut)

            if (mergedOut.exists() && mergedOut.length() > mainMp4File.length() / 2L) {
                val backup = File(workDir, "tmp_main_bak_${System.currentTimeMillis()}.mp4")
                tempFiles.add(backup)
                if (mainMp4File.renameTo(backup)) {
                    if (mergedOut.renameTo(mainMp4File)) {
                        return@withContext true
                    } else {
                        backup.renameTo(mainMp4File)
                    }
                } else {
                    mergedOut.copyTo(mainMp4File, overwrite = true)
                    return@withContext true
                }
            }
            false
        } catch (_: Exception) {
            false
        } finally {
            tempFiles.forEach { runCatching { if (it.exists()) it.delete() } }
        }
    }

    private suspend fun normalizeBumperClip(
        context: Context,
        srcFile: File,
        outFile: File,
        aspectRatioOption: VideoAspectRatioOption,
        qualityOption: VideoQualityOption
    ): Boolean {
        val meta = readClipMeta(srcFile) ?: return false
        val safeDurationMs = clampBumperDurationMs(meta.durationMs)
        val clippedMeta = meta.copy(durationMs = safeDurationMs)
        val decodedPcm = runCatching {
            VideoProcessor.decodeAudioTrackToStereoOrMonoPcm(
                context = context,
                uri = null,
                filePath = srcFile.absolutePath,
                targetSampleRate = AUDIO_SAMPLE_RATE
            )?.toMono()
        }.getOrNull()

        val targetSamples = ((safeDurationMs * AUDIO_SAMPLE_RATE.toLong()) / 1000L).toInt().coerceAtLeast(AUDIO_SAMPLE_RATE / 2)
        val pcm = ShortArray(targetSamples)
        if (decodedPcm != null && decodedPcm.isNotEmpty()) {
            System.arraycopy(decodedPcm, 0, pcm, 0, minOf(decodedPcm.size, targetSamples))
        }

        val fullPlan = CompactedTimelinePlan(
            ranges = listOf(KeepTimeRange(0L, safeDurationMs, 0L)),
            remappedCues = emptyList(),
            totalOutputDurationMs = safeDurationMs,
            skippedDurationMs = 0L,
            isCompacted = false,
            playbackSpeedFactor = 1.0f
        )

        GlVideoRenderer.renderFullLengthRecapMp4(
            context = context,
            videoMeta = clippedMeta,
            subtitleCues = emptyList(),
            timelinePcm = pcm,
            subtitleConfig = SubtitleConfig(enabled = false),
            blurConfig = BlurOverlayConfig(),
            watermarkConfig = WatermarkConfig(text = "", logoEnabled = false),
            aspectRatioOption = aspectRatioOption,
            qualityOption = qualityOption,
            outMp4File = outFile,
            compactedPlan = fullPlan,
            preCompactedAudio = true,
            copyrightSafeConfig = CopyrightSafeConfig(enabled = false)
        ) { _, _, _ -> }

        return outFile.exists() && outFile.length() > 2048L
    }

    private fun readClipMeta(file: File): VideoMeta? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (width <= 0 || height <= 0 || durationMs <= 0L) return null
            VideoMeta(
                uri = Uri.fromFile(file),
                displayName = file.name,
                durationMs = durationMs,
                width = width,
                height = height,
                rotation = rotation,
                fileSizeBytes = file.length()
            )
        } catch (_: Exception) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun concatMatchingMp4s(inputs: List<File>, outputFile: File) {
        require(inputs.size >= 2) { "Need at least 2 MP4 clips to concatenate" }
        var videoFormat: MediaFormat? = null
        var audioFormat: MediaFormat? = null

        val firstEx = MediaExtractor()
        try {
            firstEx.setDataSource(inputs.first().absolutePath)
            for (i in 0 until firstEx.trackCount) {
                val fmt = firstEx.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && videoFormat == null) videoFormat = fmt
                if (mime.startsWith("audio/") && audioFormat == null) audioFormat = fmt
            }
        } finally {
            firstEx.release()
        }

        val vFmt = videoFormat ?: error("Missing video track for concatenation")
        val muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        try {
            val outVideoTrack = muxer.addTrack(vFmt)
            val outAudioTrack = audioFormat?.let { muxer.addTrack(it) } ?: -1
            muxer.start()
            muxerStarted = true

            val buffer = ByteBuffer.allocate(2 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()
            var timelineOffsetUs = 0L

            for (clip in inputs) {
                val clipEndUs = copyClipTracks(
                    clip = clip,
                    muxer = muxer,
                    outVideoTrack = outVideoTrack,
                    outAudioTrack = outAudioTrack,
                    baseOffsetUs = timelineOffsetUs,
                    buffer = buffer,
                    info = info
                )
                timelineOffsetUs = max(timelineOffsetUs + 33_333L, clipEndUs + 33_333L)
            }
        } finally {
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun copyClipTracks(
        clip: File,
        muxer: MediaMuxer,
        outVideoTrack: Int,
        outAudioTrack: Int,
        baseOffsetUs: Long,
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo
    ): Long {
        var maxWrittenPtsUs = baseOffsetUs

        // Copy video track
        val vEx = MediaExtractor()
        try {
            vEx.setDataSource(clip.absolutePath)
            val vTrack = findTrackIndex(vEx, "video/")
            if (vTrack >= 0) {
                vEx.selectTrack(vTrack)
                var firstPtsUs = -1L
                var prevPtsUs = -1L
                while (true) {
                    buffer.clear()
                    val size = vEx.readSampleData(buffer, 0)
                    if (size < 0) break
                    val rawPts = vEx.sampleTime
                    if (firstPtsUs < 0L) firstPtsUs = rawPts
                    var pts = baseOffsetUs + (rawPts - firstPtsUs).coerceAtLeast(0L)
                    if (prevPtsUs >= 0L && pts <= prevPtsUs) pts = prevPtsUs + 1L
                    prevPtsUs = pts
                    info.set(0, size, pts, vEx.sampleFlags)
                    muxer.writeSampleData(outVideoTrack, buffer, info)
                    if (pts > maxWrittenPtsUs) maxWrittenPtsUs = pts
                    vEx.advance()
                }
            }
        } finally {
            vEx.release()
        }

        // Copy audio track
        if (outAudioTrack >= 0) {
            val aEx = MediaExtractor()
            try {
                aEx.setDataSource(clip.absolutePath)
                val aTrack = findTrackIndex(aEx, "audio/")
                if (aTrack >= 0) {
                    aEx.selectTrack(aTrack)
                    var firstPtsUs = -1L
                    var prevPtsUs = -1L
                    while (true) {
                        buffer.clear()
                        val size = aEx.readSampleData(buffer, 0)
                        if (size < 0) break
                        val rawPts = aEx.sampleTime
                        if (firstPtsUs < 0L) firstPtsUs = rawPts
                        var pts = baseOffsetUs + (rawPts - firstPtsUs).coerceAtLeast(0L)
                        if (prevPtsUs >= 0L && pts <= prevPtsUs) pts = prevPtsUs + 1L
                        prevPtsUs = pts
                        info.set(0, size, pts, aEx.sampleFlags)
                        muxer.writeSampleData(outAudioTrack, buffer, info)
                        if (pts > maxWrittenPtsUs) maxWrittenPtsUs = pts
                        aEx.advance()
                    }
                }
            } finally {
                aEx.release()
            }
        }

        return maxWrittenPtsUs
    }

    private fun findTrackIndex(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }
}
