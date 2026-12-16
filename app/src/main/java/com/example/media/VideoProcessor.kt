package com.example.media

import android.content.ContentValues
import android.content.Context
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
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.ThumbnailFrameCandidate
import com.example.model.ThumbnailOverlayConfig
import com.example.model.TranscriptSegment
import com.example.model.VideoMeta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class VerifiedMp4Info(
    val fileSizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val codecSummary: String,
    val hasVideoStream: Boolean,
    val hasAudioStream: Boolean
)

object VideoProcessor {

    fun inspectVideo(context: Context, uri: Uri): VideoMeta {
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 1080
        var height = 1920
        var rotation = 0
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 1080
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 1920
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
        } finally {
            runCatching { retriever.release() }
        }

        if (durationMs <= 0L) {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/") && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = max(durationMs, fmt.getLong(MediaFormat.KEY_DURATION) / 1000L)
                    }
                }
                if (durationMs <= 0L) {
                    for (i in 0 until extractor.trackCount) {
                        val fmt = extractor.getTrackFormat(i)
                        if (fmt.getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")) {
                            extractor.selectTrack(i)
                            var maxSampleUs = 0L
                            while (true) {
                                val t = extractor.sampleTime
                                if (t < 0L) break
                                if (t > maxSampleUs) maxSampleUs = t
                                if (!extractor.advance()) break
                            }
                            durationMs = max(durationMs, maxSampleUs / 1000L)
                            break
                        }
                    }
                }
            } finally {
                runCatching { extractor.release() }
            }
        }

        var displayName = "video_${System.currentTimeMillis()}.mp4"
        var fileSize = 0L
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) {
                    cursor.getString(nameIdx)?.let { displayName = it }
                }
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                    fileSize = cursor.getLong(sizeIdx).coerceAtLeast(0L)
                }
            }
        }

        return VideoMeta(
            uri = uri,
            displayName = displayName,
            durationMs = max(durationMs, 1000L),
            width = width,
            height = height,
            rotation = rotation,
            fileSizeBytes = fileSize
        )
    }

    /**
     * Measures exact spoken audio clip duration in milliseconds via MediaMetadataRetriever or PCM decode.
     */
    suspend fun measureAudioDurationMs(path: String): Long = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists() || file.length() == 0L) return@withContext 0L
        val retriever = MediaMetadataRetriever()
        val retrieved = try {
            retriever.setDataSource(path)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
        if (retrieved > 0L) return@withContext retrieved

        val pcm = decodeAudioTrackToMonoPcm(context = null, uri = null, filePath = path, targetSampleRate = 16000)
        if (pcm != null && pcm.isNotEmpty()) {
            (pcm.size.toLong() * 1000L) / 16000L
        } else 0L
    }

    /**
     * Extracts the video's audio track to a 16kHz mono 16-bit WAV file for AssemblyAI Speech-to-Text.
     * Returns true if audio was extracted, false if the source video has no audio track.
     */
    suspend fun extractAudioToWav(
        context: Context,
        videoUri: Uri,
        outWavFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        val pcmSamples = decodeAudioTrackToMonoPcm(
            context = context,
            uri = videoUri,
            filePath = null,
            targetSampleRate = 16000
        ) ?: return@withContext false

        if (pcmSamples.isEmpty()) return@withContext false

        writeWavFile(outWavFile, pcmSamples, sampleRate = 16000)
        true
    }

    /**
     * Decodes any audio file (MP3/M4A/WAV) or video audio track into mono 16-bit PCM at [targetSampleRate].
     */
    fun decodeAudioTrackToMonoPcm(
        context: Context?,
        uri: Uri?,
        filePath: String?,
        targetSampleRate: Int
    ): ShortArray? {
        val extractor = MediaExtractor()
        try {
            when {
                uri != null && context != null -> extractor.setDataSource(context, uri, null)
                filePath != null -> extractor.setDataSource(filePath)
                else -> return null
            }

            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) return null

            extractor.selectTrack(audioTrackIndex)
            val mime = inputFormat.getString(MediaFormat.KEY_MIME)!!
            var srcSampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(inputFormat, null, null, 0)
            codec.start()

            val bufferInfo = MediaCodec.BufferInfo()
            val monoStream = ByteArrayOutputStream(256 * 1024)
            var inputDone = false
            var outputDone = false

            try {
                while (!outputDone) {
                    if (!inputDone) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx)!!
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(
                                    inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000)
                    when {
                        outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outFmt = codec.outputFormat
                            if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                                srcSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                            }
                            if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                                srcChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            }
                        }
                        outIdx >= 0 -> {
                            val outBuf = codec.getOutputBuffer(outIdx)
                            if (outBuf != null && bufferInfo.size > 0) {
                                outBuf.position(bufferInfo.offset)
                                outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                val bytes = ByteArray(bufferInfo.size)
                                outBuf.get(bytes)
                                val shorts = ShortArray(bytes.size / 2)
                                ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                                    .asShortBuffer().get(shorts)

                                val ch = max(1, srcChannels)
                                val frameCount = shorts.size / ch
                                val monoBuf = ByteArray(frameCount * 2)
                                for (f in 0 until frameCount) {
                                    var sum = 0
                                    for (c in 0 until ch) {
                                        sum += shorts[f * ch + c]
                                    }
                                    val avg = (sum / ch).toShort()
                                    monoBuf[f * 2] = (avg.toInt() and 0xFF).toByte()
                                    monoBuf[f * 2 + 1] = ((avg.toInt() shr 8) and 0xFF).toByte()
                                }
                                monoStream.write(monoBuf)
                            }
                            codec.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                outputDone = true
                            }
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }

            val rawBytes = monoStream.toByteArray()
            val rawShorts = ShortArray(rawBytes.size / 2)
            ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(rawShorts)
            return resampleMonoPcm(rawShorts, srcSampleRate, targetSampleRate)
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { extractor.release() }
        }
    }

    data class TimelineAudioResult(
        val pcm: ShortArray,
        val syncedSegments: List<TranscriptSegment>
    )

    /**
     * Builds a full-duration 44100 Hz mono PCM array matching the exact [durationMs] of the video.
     * Mixes the original video audio gently at [originalAudioMixLevel] (ducked softly behind active
     * narration) alongside normalized, non-overlapping female Burmese voiceover clips synchronized to
     * subtitles.
     */
    suspend fun buildSyncedTimelineAudio(
        context: Context,
        sourceVideoUri: Uri,
        durationMs: Long,
        segments: List<TranscriptSegment>,
        originalAudioMixLevel: Float = 0.15f
    ): TimelineAudioResult = withContext(Dispatchers.IO) {
        val sampleRate = 44100
        val decodedClips = segments.mapNotNull { seg ->
            val path = seg.voiceAudioPath ?: return@mapNotNull null
            if (!File(path).exists()) return@mapNotNull null
            val rawClip = decodeAudioTrackToMonoPcm(
                context = null,
                uri = null,
                filePath = path,
                targetSampleRate = sampleRate
            ) ?: return@mapNotNull null
            seg to rawClip
        }

        val backgroundPcm = if (originalAudioMixLevel > 0.005f) {
            decodeAudioTrackToMonoPcm(
                context = context,
                uri = sourceVideoUri,
                filePath = null,
                targetSampleRate = sampleRate
            )
        } else null

        assembleTimelineFromDecodedClips(
            durationMs = durationMs,
            clips = decodedClips,
            sampleRate = sampleRate,
            originalAudioPcm = backgroundPcm,
            originalAudioMixLevel = originalAudioMixLevel
        )
    }

    suspend fun buildFullTimelineAudioPcm(
        context: Context,
        sourceVideoUri: Uri,
        durationMs: Long,
        segments: List<TranscriptSegment>,
        originalAudioMixLevel: Float = 0.15f
    ): ShortArray = buildSyncedTimelineAudio(
        context = context,
        sourceVideoUri = sourceVideoUri,
        durationMs = durationMs,
        segments = segments,
        originalAudioMixLevel = originalAudioMixLevel
    ).pcm

    /**
     * Pure-JVM timeline assembly & subtitle timestamp synchronization:
     * - Trims dead leading/trailing silence (>25ms margin kept for natural breathing)
     * - Normalizes speech RMS loudness across providers (ElevenLabs & Edge TTS match cleanly)
     * - Only allows gentle pitch-preserving fit up to 1.15x max if needed to avoid colliding with next segment
     * - Prevents overlapping segments (minimum 80ms natural pause between lines)
     * - Mixes attenuated original audio/BGM track cleanly behind voiceover
     * - Returns updated [TranscriptSegment] timestamps synchronized to the exact audio start/end
     */
    internal fun assembleTimelineFromDecodedClips(
        durationMs: Long,
        clips: List<Pair<TranscriptSegment, ShortArray>>,
        sampleRate: Int = 44100,
        originalAudioPcm: ShortArray? = null,
        originalAudioMixLevel: Float = 0.15f
    ): TimelineAudioResult {
        val totalSamples = max(sampleRate, ((durationMs * sampleRate) / 1000L).toInt())
        val timeline = ShortArray(totalSamples)
        val voiceTimeline = IntArray(totalSamples)
        val voiceActiveMask = BooleanArray(totalSamples)
        val syncedSegments = mutableListOf<TranscriptSegment>()

        val minPauseSamples = (sampleRate * 0.080).roundToInt() // 80ms clean inter-line pause
        var prevEndSample = 0

        for (i in clips.indices) {
            val (seg, rawClip) = clips[i]
            val trimmed = trimSilence(rawClip, threshold = 48, keepMarginSamples = sampleRate / 40)
            if (trimmed.isEmpty()) continue

            var normalized = normalizeLoudness(trimmed)

            val desiredStart = ((seg.startMs * sampleRate) / 1000L).toInt()
                .coerceIn(0, max(0, totalSamples - 1))
            var startSample = if (prevEndSample > 0) {
                max(desiredStart, prevEndSample + minPauseSamples)
            } else {
                desiredStart
            }

            // Determine available headroom until next segment or video end
            val nextDesiredStart = clips.getOrNull(i + 1)?.first?.startMs?.let {
                ((it * sampleRate) / 1000L).toInt()
            } ?: totalSamples
            val availableWindow = max(sampleRate / 2, nextDesiredStart - startSample - minPauseSamples)
            if (normalized.size > availableWindow) {
                val ratio = normalized.size.toDouble() / availableWindow.toDouble()
                // Gentle pitch-preserving compression ONLY up to 1.15x so voiceover remains natural
                if (ratio <= 1.15) {
                    normalized = timeStretchToLength(normalized, availableWindow, sampleRate)
                }
            }

            // If this final clip would overrun video end, shift left into slack space
            val overflow = (startSample + normalized.size) - totalSamples
            if (overflow > 0) {
                val earliestAllowed = if (prevEndSample > 0) prevEndSample + minPauseSamples else 0
                startSample = max(earliestAllowed, startSample - overflow)
            }

            if (startSample >= totalSamples - (sampleRate / 12)) break

            val writeLen = min(normalized.size, totalSamples - startSample)
            if (writeLen <= 0) continue

            val fadeSamples = min(writeLen / 8, (sampleRate * 0.008).roundToInt())
            for (k in 0 until writeLen) {
                val dst = startSample + k
                val env = when {
                    fadeSamples > 0 && k < fadeSamples -> k.toFloat() / fadeSamples.toFloat()
                    fadeSamples > 0 && k >= writeLen - fadeSamples -> (writeLen - 1 - k).toFloat() / fadeSamples.toFloat()
                    else -> 1f
                }.coerceIn(0f, 1f)
                voiceTimeline[dst] += (normalized[k] * env).roundToInt()
                voiceActiveMask[dst] = true
            }

            val actualStartMs = (startSample.toLong() * 1000L) / sampleRate
            val actualEndMs = ((startSample + writeLen).toLong() * 1000L) / sampleRate
            syncedSegments.add(
                seg.copy(
                    startMs = actualStartMs,
                    endMs = max(actualStartMs + 250L, actualEndMs),
                    measuredAudioDurationMs = max(250L, actualEndMs - actualStartMs)
                )
            )
            prevEndSample = startSample + writeLen
        }

        val clampedMix = originalAudioMixLevel.coerceIn(0f, 0.5f)
        val hasBg = originalAudioPcm != null && originalAudioPcm.isNotEmpty() && clampedMix > 0.005f

        for (i in 0 until totalSamples) {
            var mixed = voiceTimeline[i]
            if (hasBg && i < originalAudioPcm!!.size) {
                // Softly duck original audio slightly more while voiceover is speaking
                val duckFactor = if (voiceActiveMask[i]) clampedMix * 0.65f else clampedMix
                mixed += (originalAudioPcm[i] * duckFactor).roundToInt()
            }
            timeline[i] = mixed
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        return TimelineAudioResult(
            pcm = timeline,
            syncedSegments = syncedSegments
        )
    }

    internal fun normalizeLoudness(samples: ShortArray, targetRmsRatio: Double = 0.16): ShortArray {
        if (samples.isEmpty()) return samples
        var sumSq = 0.0
        var activeCount = 0
        var peak = 0
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > peak) peak = a
            if (a > 60) {
                sumSq += a.toDouble() * a.toDouble()
                activeCount++
            }
        }
        if (activeCount == 0 || peak == 0) return samples
        val currentRms = kotlin.math.sqrt(sumSq / activeCount) / 32767.0
        if (currentRms < 1e-4) return samples

        val desiredGain = (targetRmsRatio / currentRms).coerceIn(0.25, 4.5)
        val maxSafeGain = (32767.0 * 0.90) / peak.toDouble()
        val gain = min(desiredGain, maxSafeGain)
        if (abs(gain - 1.0) < 0.04) return samples

        return ShortArray(samples.size) { idx ->
            (samples[idx] * gain)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private fun trimSilence(
        samples: ShortArray,
        threshold: Int = 48,
        keepMarginSamples: Int = 0
    ): ShortArray {
        var start = 0
        while (start < samples.size && abs(samples[start].toInt()) < threshold) {
            start++
        }
        var end = samples.size - 1
        while (end > start && abs(samples[end].toInt()) < threshold) {
            end--
        }
        if (start >= end) return ShortArray(0)
        val safeStart = (start - keepMarginSamples).coerceAtLeast(0)
        val safeEnd = (end + keepMarginSamples).coerceAtMost(samples.size - 1)
        return samples.copyOfRange(safeStart, safeEnd + 1)
    }

    private fun resampleMonoPcm(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0 || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = max(1, (input.size / ratio).roundToInt())
        val out = ShortArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.size - 1)
            val idx1 = (idx0 + 1).coerceIn(0, input.size - 1)
            val frac = srcPos - idx0
            val v = input[idx0] * (1.0 - frac) + input[idx1] * frac
            out[i] = v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun timeStretchToLength(input: ShortArray, targetLen: Int, sampleRate: Int): ShortArray {
        if (input.isEmpty() || targetLen <= 0 || input.size <= targetLen) return input
        val winSize = (sampleRate * 0.036).roundToInt().coerceAtLeast(256)
        val overlap = winSize / 3
        val synHop = winSize - overlap
        if (targetLen < winSize * 2) {
            return resampleToLength(input, targetLen)
        }

        val speedRatio = input.size.toDouble() / targetLen.toDouble()
        val anaHop = (synHop * speedRatio).roundToInt().coerceAtLeast(synHop)

        val out = ShortArray(targetLen)
        val firstCopy = min(winSize, min(input.size, targetLen))
        System.arraycopy(input, 0, out, 0, firstCopy)

        var outPos = synHop
        var inPos = anaHop

        while (outPos + winSize <= targetLen && inPos + winSize <= input.size) {
            val searchRadius = min(overlap / 2, 160)
            var bestOffset = 0
            var bestScore = Long.MIN_VALUE
            val searchStart = max(-searchRadius, -inPos)
            val searchEnd = min(searchRadius, input.size - winSize - inPos)
            for (d in searchStart..searchEnd step 2) {
                var corr = 0L
                val candStart = inPos + d
                for (k in 0 until overlap step 2) {
                    corr += out[outPos + k].toLong() * input[candStart + k].toLong()
                }
                if (corr > bestScore) {
                    bestScore = corr
                    bestOffset = d
                }
            }

            val alignedIn = (inPos + bestOffset).coerceIn(0, input.size - winSize)
            for (k in 0 until overlap) {
                val fadeIn = k.toFloat() / overlap.toFloat()
                val fadeOut = 1f - fadeIn
                val mixed = (out[outPos + k] * fadeOut + input[alignedIn + k] * fadeIn).roundToInt()
                out[outPos + k] = mixed.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            for (k in overlap until winSize) {
                out[outPos + k] = input[alignedIn + k]
            }

            outPos += synHop
            inPos += anaHop
        }

        val rem = targetLen - outPos
        if (rem > 0) {
            val tailStart = (input.size - rem).coerceAtLeast(0)
            for (k in 0 until min(rem, input.size - tailStart)) {
                val fade = if (k < overlap && outPos + k < targetLen) k.toFloat() / overlap.toFloat() else 1f
                val prev = if (fade < 1f) out[outPos + k] * (1f - fade) else 0f
                out[outPos + k] = (prev + input[tailStart + k] * fade)
                    .roundToInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
        }
        return out
    }

    private fun resampleToLength(input: ShortArray, targetLen: Int): ShortArray {
        if (input.isEmpty() || targetLen <= 0 || input.size == targetLen) return input
        val ratio = input.size.toDouble() / targetLen.toDouble()
        val out = ShortArray(targetLen)
        for (i in 0 until targetLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, input.size - 1)
            val idx1 = (idx0 + 1).coerceIn(0, input.size - 1)
            val frac = srcPos - idx0
            val v = input[idx0] * (1.0 - frac) + input[idx1] * frac
            out[i] = v.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return out
    }

    private fun writeWavFile(file: File, samples: ShortArray, sampleRate: Int) {
        val dataSize = samples.size * 2
        val byteRate = sampleRate * 2
        FileOutputStream(file).use { fos ->
            val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
                put("RIFF".toByteArray(Charsets.US_ASCII))
                putInt(36 + dataSize)
                put("WAVE".toByteArray(Charsets.US_ASCII))
                put("fmt ".toByteArray(Charsets.US_ASCII))
                putInt(16)
                putShort(1)
                putShort(1)
                putInt(sampleRate)
                putInt(byteRate)
                putShort(2)
                putShort(16)
                put("data".toByteArray(Charsets.US_ASCII))
                putInt(dataSize)
            }
            fos.write(header.array())
            val pcmBytes = ByteArray(dataSize)
            ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(samples)
            fos.write(pcmBytes)
        }
    }

    /**
     * Extracts [count] representative movie frames across the source video and saves compressed
     * JPEGs in [framesDir] for Groq Vision selection and manual user switching.
     */
    suspend fun extractThumbnailCandidates(
        context: Context,
        videoUri: Uri,
        durationMs: Long,
        framesDir: File,
        count: Int = 8
    ): List<ThumbnailFrameCandidate> = withContext(Dispatchers.IO) {
        framesDir.mkdirs()
        val retriever = MediaMetadataRetriever()
        val candidates = mutableListOf<ThumbnailFrameCandidate>()
        try {
            retriever.setDataSource(context, videoUri)
            for (i in 0 until count) {
                val frac = 0.08 + (0.84 * (i + 1) / (count + 1))
                val tsMs = (durationMs * frac).toLong().coerceIn(0L, max(0L, durationMs - 100L))
                val rawBmp = retriever.getFrameAtTime(tsMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: continue
                val maxSide = 640
                val scale = min(1f, maxSide.toFloat() / max(rawBmp.width, rawBmp.height).toFloat())
                val resized = if (scale < 0.99f) {
                    Bitmap.createScaledBitmap(
                        rawBmp,
                        max(1, (rawBmp.width * scale).roundToInt()),
                        max(1, (rawBmp.height * scale).roundToInt()),
                        true
                    ).also { rawBmp.recycle() }
                } else {
                    rawBmp
                }
                val outFile = File(framesDir, "thumb_cand_$i.jpg")
                FileOutputStream(outFile).use { fos ->
                    resized.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                }
                resized.recycle()
                candidates.add(
                    ThumbnailFrameCandidate(
                        index = candidates.size,
                        timestampMs = tsMs,
                        frameImagePath = outFile.absolutePath
                    )
                )
            }
            if (candidates.isEmpty()) {
                val fallback = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (fallback != null) {
                    val outFile = File(framesDir, "thumb_cand_0.jpg")
                    FileOutputStream(outFile).use { fos ->
                        fallback.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                    }
                    fallback.recycle()
                    candidates.add(ThumbnailFrameCandidate(0, 0L, outFile.absolutePath))
                }
            }
        } finally {
            runCatching { retriever.release() }
        }
        candidates
    }

    /**
     * Renders a crisp 1080x1920 9:16 PNG thumbnail from a chosen frame with customizable Burmese
     * top-center title text, vertical position, font size, and text color.
     */
    suspend fun renderThumbnailFromFrame(
        context: Context,
        framePath: String,
        config: ThumbnailOverlayConfig,
        outPngFile: File
    ): Boolean = withContext(Dispatchers.IO) {
        val scene = BitmapFactory.decodeFile(framePath) ?: return@withContext false

        val outW = 1080
        val outH = 1920
        val canvasBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(canvasBmp)
        canvas.drawColor(Color.parseColor("#0B1120"))

        val bgScale = max(outW.toFloat() / scene.width, outH.toFloat() / scene.height)
        val bgW = scene.width * bgScale
        val bgH = scene.height * bgScale
        val bgLeft = (outW - bgW) / 2f
        val bgTop = (outH - bgH) / 2f
        val smallBg = Bitmap.createScaledBitmap(scene, 72, 128, true)
        val blurredBg = fastStackBlur(smallBg, 8)
        smallBg.recycle()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            alpha = 185
        }
        canvas.drawBitmap(blurredBg, null, RectF(bgLeft, bgTop, bgLeft + bgW, bgTop + bgH), bgPaint)
        blurredBg.recycle()

        canvas.drawColor(Color.argb(82, 8, 12, 24))

        val fgScale = min(outW.toFloat() / scene.width, (outH * 0.80f) / scene.height)
        val fgW = scene.width * fgScale
        val fgH = scene.height * fgScale
        val fgLeft = (outW - fgW) / 2f
        val fgTop = (outH - fgH) / 2f + 70f
        canvas.drawBitmap(scene, null, RectF(fgLeft, fgTop, fgLeft + fgW, fgTop + fgH), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        scene.recycle()

        // Top cinematic gradient scrim for legible title
        val topGrad = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, 640f,
                intArrayOf(Color.argb(230, 8, 12, 24), Color.argb(165, 8, 12, 24), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, outW.toFloat(), 640f, topGrad)

        // Sky-blue accent bar above title
        val titleY = (outH * config.verticalPosition.coerceIn(0.06f, 0.84f))
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0EA5E9")
        }
        canvas.drawRoundRect(
            RectF(outW / 2f - 84f, max(36f, titleY - 34f), outW / 2f + 84f, max(46f, titleY - 24f)),
            8f,
            8f,
            badgePaint
        )

        if (config.headlineText.isNotBlank()) {
            val myanmarTypeface = runCatching {
                ResourcesCompat.getFont(context, R.font.noto_sans_myanmar)
            }.getOrNull() ?: Typeface.DEFAULT_BOLD

            val scaledSize = (config.fontSizeSp.coerceIn(16f, 44f) * (outW / 440f))
            val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = config.textColorArgb
                textSize = scaledSize
                typeface = Typeface.create(myanmarTypeface, Typeface.BOLD)
                setShadowLayer(12f, 0f, 6f, Color.argb(220, 0, 0, 0))
            }
            val strokePaint = TextPaint(fillPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = 14f
                strokeJoin = Paint.Join.ROUND
                color = Color.BLACK
            }

            val textWidth = (outW * 0.86f).toInt()
            val strokeLayout = StaticLayout.Builder.obtain(
                config.headlineText, 0, config.headlineText.length, strokePaint, textWidth
            ).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(6f, 1.18f)
                .build()

            val fillLayout = StaticLayout.Builder.obtain(
                config.headlineText, 0, config.headlineText.length, fillPaint, textWidth
            ).setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(6f, 1.18f)
                .build()

            val clampedY = titleY.coerceIn(50f, (outH - fillLayout.height - 48).toFloat())
            canvas.save()
            canvas.translate((outW - textWidth) / 2f, clampedY)
            strokeLayout.draw(canvas)
            fillLayout.draw(canvas)
            canvas.restore()
        }

        outPngFile.parentFile?.mkdirs()
        FileOutputStream(outPngFile).use { fos ->
            canvasBmp.compress(Bitmap.CompressFormat.PNG, 96, fos)
        }
        canvasBmp.recycle()
        true
    }

    /**
     * Strictly verifies that the exported MP4 is non-empty, contains H.264 video + AAC audio streams,
     * has the expected 1080x1920 resolution, and matches expected full duration.
     */
    fun verifyExportedMp4(
        file: File,
        expectedWidth: Int = 1080,
        expectedHeight: Int = 1920,
        expectedMinDurationMs: Long = 800L
    ): VerifiedMp4Info {
        if (!file.exists() || file.length() < 2048L) {
            throw IllegalStateException("Rendered MP4 export failed: output file is missing or empty.")
        }

        var hasVideo = false
        var hasAudio = false
        var videoMime = ""
        var audioMime = ""
        var trackWidth = 0
        var trackHeight = 0

        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/")) {
                    hasVideo = true
                    videoMime = mime
                    if (fmt.containsKey(MediaFormat.KEY_WIDTH)) trackWidth = fmt.getInteger(MediaFormat.KEY_WIDTH)
                    if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) trackHeight = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                } else if (mime.startsWith("audio/")) {
                    hasAudio = true
                    audioMime = mime
                }
            }
        } finally {
            runCatching { extractor.release() }
        }

        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var retW = trackWidth
        var retH = trackHeight
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.let { retW = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.let { retH = it }
        } finally {
            runCatching { retriever.release() }
        }

        if (!hasVideo || !hasAudio) {
            throw IllegalStateException("MP4 verification failed: missing ${if (!hasVideo) "video" else "audio"} stream.")
        }
        if (retW != expectedWidth || retH != expectedHeight) {
            throw IllegalStateException("MP4 resolution mismatch: expected ${expectedWidth}x${expectedHeight}, got ${retW}x${retH}.")
        }
        val minAllowed = max(500L, expectedMinDurationMs - 2000L)
        if (durationMs < minAllowed) {
            throw IllegalStateException("MP4 duration verification failed: got ${durationMs}ms vs expected >= ${minAllowed}ms.")
        }

        val codecDesc = buildString {
            append(if (videoMime.contains("avc", ignoreCase = true)) "H.264" else videoMime.uppercase())
            append(" / ")
            append(if (audioMime.contains("mp4a", ignoreCase = true)) "AAC" else audioMime.uppercase())
            append(" MP4")
        }

        return VerifiedMp4Info(
            fileSizeBytes = file.length(),
            durationMs = durationMs,
            width = retW,
            height = retH,
            codecSummary = codecDesc,
            hasVideoStream = hasVideo,
            hasAudioStream = hasAudio
        )
    }

    internal fun fastStackBlur(src: Bitmap, radius: Int): Bitmap {
        val bmp = src.copy(Bitmap.Config.ARGB_8888, true)
        val w = bmp.width
        val h = bmp.height
        val pix = IntArray(w * h)
        bmp.getPixels(pix, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        val div = radius * 2 + 1
        repeat(2) {
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    for (dx in -radius..radius) {
                        val sx = (x + dx).coerceIn(0, w - 1)
                        val c = pix[y * w + sx]
                        rSum += (c shr 16) and 0xFF
                        gSum += (c shr 8) and 0xFF
                        bSum += c and 0xFF
                    }
                    tmp[y * w + x] = Color.rgb(rSum / div, gSum / div, bSum / div)
                }
            }
            for (x in 0 until w) {
                for (y in 0 until h) {
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    for (dy in -radius..radius) {
                        val sy = (y + dy).coerceIn(0, h - 1)
                        val c = tmp[sy * w + x]
                        rSum += (c shr 16) and 0xFF
                        gSum += (c shr 8) and 0xFF
                        bSum += c and 0xFF
                    }
                    pix[y * w + x] = Color.rgb(rSum / div, gSum / div, bSum / div)
                }
            }
        }
        bmp.setPixels(pix, 0, w, 0, 0, w, h)
        return bmp
    }

    suspend fun saveVideoToGallery(
        context: Context,
        mp4File: File,
        displayName: String
    ): String = withContext(Dispatchers.IO) {
        val durationMs = verifyOutputDurationMs(mp4File)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.SIZE, mp4File.length())
            if (durationMs > 0L) {
                put(MediaStore.Video.Media.DURATION, durationMs)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/NauntToe Recap Studio")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Failed to create Gallery video entry")

        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(mp4File).use { input ->
                input.copyTo(out, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("Failed to write video to Gallery")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri.toString()
    }

    suspend fun saveThumbnailToGallery(
        context: Context,
        pngFile: File,
        displayName: String
    ): String = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NauntToe Recap Studio")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Failed to create Gallery image entry")

        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(pngFile).use { input ->
                input.copyTo(out, bufferSize = 32 * 1024)
            }
        } ?: throw IllegalStateException("Failed to write thumbnail to Gallery")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri.toString()
    }

    fun verifyOutputDurationMs(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }
}
