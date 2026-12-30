package com.example.media

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.example.audio.DialogueRemover
import com.example.audio.VoiceAudioCleaner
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
import java.util.Locale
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

    private val allowedExtensions = setOf("mp4", "mov", "mkv", "m4v", "webm", "3gp")

    fun validateVideoDescriptor(
        displayName: String,
        fileSizeBytes: Long,
        mimeType: String?
    ) {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        val mimeOk = mimeType?.lowercase(Locale.US)?.startsWith("video/") == true
        val extOk = ext in allowedExtensions
        if (!mimeOk && !extOk) {
            throw IllegalArgumentException(
                "ဖိုင်အမျိုးအစား မမှန်ကန်ပါ — MP4, MOV, MKV ဗီဒီယိုဖိုင်ကိုသာ ရွေးချယ်ပါ။"
            )
        }
        if (fileSizeBytes <= 0L) {
            throw IllegalArgumentException(
                "ဗီဒီယိုဖိုင် အရွယ်အစား မမှန်ကန်ပါ (0 bytes)။ ကျေးဇူးပြု၍ အခြားဗီဒီယိုဖိုင် ရွေးချယ်ပါ။"
            )
        }
    }

    fun inspectVideo(context: Context, uri: Uri): VideoMeta {
        var displayName = "video_${System.currentTimeMillis()}.mp4"
        var fileSize = 0L
        val mimeType = context.contentResolver.getType(uri)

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

        if (fileSize <= 0L) {
            runCatching {
                context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { afd ->
                    if (afd.length > 0L) fileSize = afd.length
                }
            }
        }

        validateVideoDescriptor(displayName, fileSize, mimeType)

        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        var rotation = 0
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
        } finally {
            runCatching { retriever.release() }
        }

        if (durationMs <= 0L || width <= 0 || height <= 0) {
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                    if (mime.startsWith("video/")) {
                        if (durationMs <= 0L && fmt.containsKey(MediaFormat.KEY_DURATION)) {
                            durationMs = max(durationMs, fmt.getLong(MediaFormat.KEY_DURATION) / 1000L)
                        }
                        if (width <= 0 && fmt.containsKey(MediaFormat.KEY_WIDTH)) {
                            width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                        }
                        if (height <= 0 && fmt.containsKey(MediaFormat.KEY_HEIGHT)) {
                            height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                        }
                    }
                }
            } finally {
                runCatching { extractor.release() }
            }
        }

        if (width <= 0 || height <= 0) {
            throw IllegalArgumentException("ဗီဒီယို Track ဖတ်ရှု၍ မရပါ။ ဖိုင်ပျက်စီးနေနိုင်ပါသည်။")
        }

        return VideoMeta(
            uri = uri,
            displayName = displayName,
            durationMs = max(durationMs, 1000L),
            width = width,
            height = height,
            rotation = rotation,
            fileSizeBytes = fileSize,
            mimeType = mimeType ?: "video/mp4"
        )
    }

    suspend fun measureAudioDurationMs(path: String): Long = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists() || file.length() == 0L) return@withContext 0L

        readWavDurationMs(file)?.let { wavMs ->
            if (wavMs > 0L) return@withContext wavMs
        }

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
     * Measures actual spoken audio duration after trimming leading/trailing TTS silence,
     * falling back to container duration when PCM decoding isn't available.
     */
    suspend fun measureSpeechDurationMs(path: String): Long = withContext(Dispatchers.IO) {
        val file = File(path)
        if (!file.exists() || file.length() == 0L) return@withContext 0L
        measureWavSpeechDurationMs(file)?.let { fastMs ->
            if (fastMs > 0L) return@withContext fastMs
        }
        val sampleRate = 16000
        val wavPcm = decodeWavFileToMonoPcm(file, targetSampleRate = sampleRate)
        if (wavPcm != null && wavPcm.isNotEmpty()) {
            val trimmed = trimSilence(
                samples = wavPcm,
                threshold = SPEECH_TRIM_THRESHOLD,
                leadingMarginSamples = sampleRate / 45,
                trailingMarginSamples = sampleRate / 30
            )
            if (trimmed.isNotEmpty()) {
                return@withContext (trimmed.size.toLong() * 1000L) / sampleRate.toLong()
            }
        }
        measureAudioDurationMs(path)
    }

    /**
     * Zero-resample, zero-copy spoken-duration scanner for 16-bit PCM WAV files.
     * Scans only leading and trailing silence from the ends of the data chunk directly
     * at the file's native sample rate.
     */
    internal fun measureWavSpeechDurationMs(file: File, threshold: Int = SPEECH_TRIM_THRESHOLD): Long? {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 44) return@runCatching null
            if (bytes[0] != 'R'.code.toByte() ||
                bytes[1] != 'I'.code.toByte() ||
                bytes[2] != 'F'.code.toByte() ||
                bytes[3] != 'F'.code.toByte() ||
                bytes[8] != 'W'.code.toByte() ||
                bytes[9] != 'A'.code.toByte() ||
                bytes[10] != 'V'.code.toByte() ||
                bytes[11] != 'E'.code.toByte()
            ) {
                return@runCatching null
            }

            var channels = 1
            var sampleRate = 0
            var bitsPerSample = 0
            var dataOffset = -1
            var dataSize = 0
            var pos = 12
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            while (pos + 8 <= bytes.size) {
                val id0 = bytes[pos]
                val id1 = bytes[pos + 1]
                val id2 = bytes[pos + 2]
                val id3 = bytes[pos + 3]
                val size = bb.getInt(pos + 4)
                if (size < 0 || pos + 8 + size > bytes.size) break
                if (id0 == 'f'.code.toByte() && id1 == 'm'.code.toByte() && id2 == 't'.code.toByte() && id3 == ' '.code.toByte() && size >= 16) {
                    channels = bb.getShort(pos + 10).toInt().coerceAtLeast(1)
                    sampleRate = bb.getInt(pos + 12)
                    bitsPerSample = bb.getShort(pos + 22).toInt()
                } else if (id0 == 'd'.code.toByte() && id1 == 'a'.code.toByte() && id2 == 't'.code.toByte() && id3 == 'a'.code.toByte()) {
                    dataOffset = pos + 8
                    dataSize = size
                    break
                }
                pos += 8 + size + (size and 1)
            }
            if (sampleRate <= 0 || bitsPerSample != 16 || dataOffset < 0 || dataSize < channels * 2) {
                return@runCatching null
            }

            val frameBytes = channels * 2
            val frameCount = dataSize / frameBytes
            if (frameCount <= 0) return@runCatching null

            fun framePeak(frameIdx: Int): Int {
                val base = dataOffset + frameIdx * frameBytes
                if (channels == 1) {
                    return abs(bb.getShort(base).toInt())
                }
                var sum = 0
                for (c in 0 until channels) {
                    sum += bb.getShort(base + c * 2).toInt()
                }
                return abs(sum / channels)
            }

            var start = 0
            while (start < frameCount && framePeak(start) < threshold) start++
            if (start >= frameCount) return@runCatching 0L

            var end = frameCount - 1
            while (end > start && framePeak(end) < threshold) end--

            val leadingMargin = sampleRate / 45
            val trailingMargin = sampleRate / 30
            val safeStart = (start - leadingMargin).coerceAtLeast(0)
            val safeEnd = (end + trailingMargin).coerceAtMost(frameCount - 1)
            val trimmedFrames = (safeEnd - safeStart + 1).coerceAtLeast(1)
            (trimmedFrames.toLong() * 1000L) / sampleRate.toLong()
        }.getOrNull()
    }

    internal fun readWavDurationMs(file: File): Long? {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 44) return@runCatching null
            if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) {
                return@runCatching null
            }
            var byteRate = 0
            var dataSize = 0
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val chunkId = String(bytes, pos, 4, Charsets.US_ASCII)
                val chunkSize = ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (chunkSize < 0 || pos + 8 + chunkSize > bytes.size) break
                if (chunkId == "fmt " && chunkSize >= 16) {
                    byteRate = ByteBuffer.wrap(bytes, pos + 16, 4).order(ByteOrder.LITTLE_ENDIAN).int
                } else if (chunkId == "data") {
                    dataSize = chunkSize
                    break
                }
                pos += 8 + chunkSize + (chunkSize and 1)
            }
            if (byteRate > 0 && dataSize > 0) {
                (dataSize.toLong() * 1000L) / byteRate.toLong()
            } else null
        }.getOrNull()
    }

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

    /**
     * Decodes a media audio track preserving true stereo L/R channels whenever available
     * so [DialogueRemover] can cancel centered character dialogue while keeping stereo BGM/SFX.
     */
    fun decodeAudioTrackToStereoOrMonoPcm(
        context: Context?,
        uri: Uri?,
        filePath: String?,
        targetSampleRate: Int
    ): DialogueRemover.DecodedAudioBuffer? {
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
            val leftStream = ByteArrayOutputStream(256 * 1024)
            val rightStream = ByteArrayOutputStream(256 * 1024)
            var sawStereo = srcChannels >= 2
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
                                if (srcChannels >= 2) sawStereo = true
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
                                val lBuf = ByteArray(frameCount * 2)
                                val rBuf = if (sawStereo) ByteArray(frameCount * 2) else null

                                for (f in 0 until frameCount) {
                                    val base = f * ch
                                    val lVal: Int
                                    val rVal: Int
                                    when {
                                        ch == 1 -> {
                                            lVal = shorts[base].toInt()
                                            rVal = lVal
                                        }
                                        ch == 2 -> {
                                            lVal = shorts[base].toInt()
                                            rVal = shorts[base + 1].toInt()
                                        }
                                        ch >= 6 -> {
                                            // Standard 5.1 layout: FL(0), FR(1), FC(2-dialogue), LFE(3), SL(4), SR(5)
                                            // Keep FL/FR/SL/SR/LFE cleanly and softly fold FC so dialogue stays centered
                                            val fl = shorts[base].toDouble()
                                            val fr = shorts[base + 1].toDouble()
                                            val fc = shorts[base + 2].toDouble() * 0.12
                                            val lfe = shorts[base + 3].toDouble() * 0.45
                                            val sl = shorts[base + 4].toDouble() * 0.72
                                            val sr = shorts[base + 5].toDouble() * 0.72
                                            lVal = (fl + sl + lfe + fc).roundToInt()
                                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                            rVal = (fr + sr + lfe + fc).roundToInt()
                                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                                        }
                                        else -> {
                                            lVal = shorts[base].toInt()
                                            rVal = shorts[base + 1].toInt()
                                        }
                                    }
                                    lBuf[f * 2] = (lVal and 0xFF).toByte()
                                    lBuf[f * 2 + 1] = ((lVal shr 8) and 0xFF).toByte()
                                    if (rBuf != null) {
                                        rBuf[f * 2] = (rVal and 0xFF).toByte()
                                        rBuf[f * 2 + 1] = ((rVal shr 8) and 0xFF).toByte()
                                    }
                                }
                                leftStream.write(lBuf)
                                if (rBuf != null) rightStream.write(rBuf)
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

            val leftRawBytes = leftStream.toByteArray()
            if (leftRawBytes.isEmpty()) return null
            val leftRaw = ShortArray(leftRawBytes.size / 2)
            ByteBuffer.wrap(leftRawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(leftRaw)
            val leftResampled = resampleMonoPcm(leftRaw, srcSampleRate, targetSampleRate)

            val rightResampled = if (sawStereo) {
                val rightRawBytes = rightStream.toByteArray()
                if (rightRawBytes.size == leftRawBytes.size) {
                    val rightRaw = ShortArray(rightRawBytes.size / 2)
                    ByteBuffer.wrap(rightRawBytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(rightRaw)
                    resampleMonoPcm(rightRaw, srcSampleRate, targetSampleRate)
                } else null
            } else null

            return DialogueRemover.DecodedAudioBuffer(
                left = leftResampled,
                right = rightResampled,
                sampleRate = targetSampleRate
            )
        } catch (_: Exception) {
            return null
        } finally {
            runCatching { extractor.release() }
        }
    }

    data class TimelineAudioResult(
        val pcm: ShortArray,
        val syncedSegments: List<TranscriptSegment>,
        val bgmPreserved: Boolean = false
    )

    suspend fun buildSyncedTimelineAudio(
        context: Context,
        sourceVideoUri: Uri,
        durationMs: Long,
        segments: List<TranscriptSegment>,
        voiceVolumeLevel: Float = 1.0f,
        originalBgMixLevel: Float = 0.0f
    ): TimelineAudioResult = withContext(Dispatchers.IO) {
        val sampleRate = 44100
        val decodedClips = segments.mapNotNull { seg ->
            val path = seg.voiceAudioPath ?: return@mapNotNull null
            val f = File(path)
            if (!f.exists()) return@mapNotNull null
            val rawClip = decodeWavFileToMonoPcm(f, targetSampleRate = sampleRate)
                ?: decodeAudioTrackToMonoPcm(
                    context = null,
                    uri = null,
                    filePath = path,
                    targetSampleRate = sampleRate
                )
                ?: return@mapNotNull null
            seg to rawClip
        }

        // When originalBgMixLevel > 0%, extract BGM & SFX with character dialogue suppressed.
        val clampedBgMix = originalBgMixLevel.coerceIn(0f, 1.0f)
        val bgBed = if (clampedBgMix > 0.01f) {
            runCatching {
                val decodedOriginal = decodeAudioTrackToStereoOrMonoPcm(
                    context = context,
                    uri = sourceVideoUri,
                    filePath = null,
                    targetSampleRate = sampleRate
                )
                if (decodedOriginal != null && decodedOriginal.frameCount > 0) {
                    val dialogueIntervals = segments.map { it.startMs to it.endMs }
                    DialogueRemover.extractBackgroundBed(
                        audio = decodedOriginal,
                        dialogueIntervalsMs = dialogueIntervals
                    )
                } else {
                    ShortArray(0)
                }
            }.getOrDefault(ShortArray(0))
        } else {
            ShortArray(0)
        }

        assembleTimelineFromDecodedClips(
            durationMs = durationMs,
            clips = decodedClips,
            sampleRate = sampleRate,
            voiceVolumeLevel = voiceVolumeLevel,
            bgBed = bgBed,
            bgMixLevel = clampedBgMix
        )
    }

    internal fun decodeWavFileToMonoPcm(file: File, targetSampleRate: Int): ShortArray? {
        return runCatching {
            val bytes = file.readBytes()
            if (bytes.size < 44) return@runCatching null
            if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" ||
                String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE"
            ) {
                return@runCatching null
            }
            var channels = 1
            var sampleRate = targetSampleRate
            var bitsPerSample = 16
            var dataOffset = -1
            var dataSize = 0
            var pos = 12
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4, Charsets.US_ASCII)
                val size = ByteBuffer.wrap(bytes, pos + 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
                if (size < 0 || pos + 8 + size > bytes.size) break
                if (id == "fmt " && size >= 16) {
                    channels = ByteBuffer.wrap(bytes, pos + 10, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt().coerceAtLeast(1)
                    sampleRate = ByteBuffer.wrap(bytes, pos + 12, 4).order(ByteOrder.LITTLE_ENDIAN).int.coerceAtLeast(8000)
                    bitsPerSample = ByteBuffer.wrap(bytes, pos + 22, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt()
                } else if (id == "data") {
                    dataOffset = pos + 8
                    dataSize = size
                    break
                }
                pos += 8 + size + (size and 1)
            }
            if (dataOffset < 0 || dataSize <= 0 || bitsPerSample != 16) return@runCatching null
            val totalShorts = dataSize / 2
            val allShorts = ShortArray(totalShorts)
            ByteBuffer.wrap(bytes, dataOffset, totalShorts * 2)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
                .get(allShorts)
            val mono = if (channels == 1) {
                allShorts
            } else {
                val frames = totalShorts / channels
                ShortArray(frames) { f ->
                    var sum = 0
                    for (c in 0 until channels) sum += allShorts[f * channels + c]
                    (sum / channels).toShort()
                }
            }
            resampleMonoPcm(mono, sampleRate, targetSampleRate)
        }.getOrNull()
    }

    internal fun assembleTimelineFromDecodedClips(
        durationMs: Long,
        clips: List<Pair<TranscriptSegment, ShortArray>>,
        sampleRate: Int = 44100,
        voiceVolumeLevel: Float = 1.0f,
        bgBed: ShortArray = ShortArray(0),
        bgMixLevel: Float = 0.0f
    ): TimelineAudioResult {
        val preparedClips = clips.mapNotNull { (seg, rawClip) ->
            val cleaned = VoiceAudioCleaner.cleanSpeech(rawClip, sampleRate)
            val trimmed = trimSilence(
                samples = cleaned,
                threshold = SPEECH_TRIM_THRESHOLD,
                leadingMarginSamples = sampleRate / 65,  // ~15ms tight attack margin for crisp character lip sync
                trailingMarginSamples = sampleRate / 35  // ~28ms decay margin so final syllables stay clean
            )
            if (trimmed.isEmpty()) return@mapNotNull null
            Triple(seg, rawClip, normalizeLoudness(trimmed))
        }

        val minPauseSamples = (sampleRate * 0.025).roundToInt() // 25ms tight natural turnaround between speakers
        val minPauseMs = 25L
        var simulatedPrevEnd = 0
        var maxRequiredEndSample = 0
        val plannedPlacements = ArrayList<Pair<Triple<TranscriptSegment, ShortArray, ShortArray>, Int>>(preparedClips.size)

        for (idx in preparedClips.indices) {
            val item = preparedClips[idx]
            val seg = item.first
            var fitted = item.third
            val desiredStart = ((seg.startMs * sampleRate.toLong() + 500L) / 1000L).toInt().coerceAtLeast(0)
            val startSample = if (simulatedPrevEnd > 0) {
                max(desiredStart, simulatedPrevEnd + minPauseSamples)
            } else {
                desiredStart
            }
            val startMs = (startSample.toLong() * 1000L + sampleRate / 2L) / sampleRate.toLong()
            val originalWindowMs = (seg.endMs - seg.startMs).coerceAtLeast(350L)
            val nextSegStartMs = preparedClips.getOrNull(idx + 1)?.first?.startMs
            val hardSlotMs = if (nextSegStartMs != null) {
                (nextSegStartMs - startMs - minPauseMs).coerceAtLeast(350L)
            } else {
                max(originalWindowMs, durationMs - startMs).coerceAtLeast(350L)
            }

            // Dual-target pitch-preserving WSOLA sync:
            // 1. Strongly fit collisions against nextSegStartMs (up to 1.28x, attempted up to 1.45x) to stop cascading drift.
            // 2. Gently tighten overflows past the character's original mouth-close window (up to 1.16x) even when silence follows.
            val currentDurationMs = (fitted.size.toLong() * 1000L + sampleRate / 2L) / sampleRate.toLong()
            val syncSpeed = computeAutoSyncSpeed(
                currentDurationMs = currentDurationMs,
                originalWindowMs = originalWindowMs,
                hardSlotMs = hardSlotMs
            )
            if (syncSpeed > 1.01f) {
                fitted = DialogueTimelineCompactor.timeScalePcm(fitted, sampleRate, syncSpeed)
            }

            val endSample = startSample + fitted.size
            if (endSample > maxRequiredEndSample) maxRequiredEndSample = endSample
            simulatedPrevEnd = endSample
            plannedPlacements.add(Triple(seg, item.second, fitted) to startSample)
        }

        val baseTotalSamples = max(sampleRate, ((durationMs * sampleRate.toLong() + 500L) / 1000L).toInt())
        val totalSamples = max(baseTotalSamples, maxRequiredEndSample)

        val voiceTimeline = IntArray(totalSamples)
        val syncedSegments = mutableListOf<TranscriptSegment>()

        val voiceGain = voiceVolumeLevel.coerceIn(0f, 1.0f)

        for (i in plannedPlacements.indices) {
            val (item, startSample) = plannedPlacements[i]
            val seg = item.first
            val normalized = item.third
            val writeLen = min(normalized.size, totalSamples - startSample)
            if (writeLen <= 0) continue

            val fadeSamples = min(writeLen / 6, (sampleRate * 0.009).roundToInt())
            for (k in 0 until writeLen) {
                val dst = startSample + k
                val env = when {
                    fadeSamples > 0 && k < fadeSamples -> {
                        val t = (k + 1).toDouble() / (fadeSamples + 1).toDouble()
                        (0.5 - 0.5 * kotlin.math.cos(Math.PI * t)).toFloat()
                    }
                    fadeSamples > 0 && k >= writeLen - fadeSamples -> {
                        val tailPos = (writeLen - k).toDouble() / (fadeSamples + 1).toDouble()
                        (0.5 - 0.5 * kotlin.math.cos(Math.PI * tailPos)).toFloat()
                    }
                    else -> 1f
                }.coerceIn(0f, 1f)
                voiceTimeline[dst] += (normalized[k] * env * voiceGain).roundToInt()
            }

            val placedDurationMs = (writeLen.toLong() * 1000L + sampleRate / 2L) / sampleRate.toLong()
            val finalStartMs = (startSample.toLong() * 1000L + sampleRate / 2L) / sampleRate.toLong()
            val finalEndMs = ((startSample + writeLen).toLong() * 1000L + sampleRate / 2L) / sampleRate.toLong()
            val originalWindowMs = (seg.endMs - seg.startMs).coerceAtLeast(400L)
            val nextOriginalStartMs = plannedPlacements.getOrNull(i + 1)?.first?.first?.startMs

            val conflictReasons = buildList {
                if (placedDurationMs > originalWindowMs + 120L) {
                    add("မူရင်း Dialogue အချိန် (${originalWindowMs}ms) ထက် Voiceover (${placedDurationMs}ms) ပိုရှည်နေသည်")
                }
                if (nextOriginalStartMs != null && finalEndMs > nextOriginalStartMs) {
                    add("နောက်စာကြောင်း စတင်ချိန် (${nextOriginalStartMs}ms) ထက် ကျော်လွန်နေသည်")
                }
            }

            val hasConflict = conflictReasons.isNotEmpty() || seg.hasTimingConflict
            val conflictReason = conflictReasons.joinToString("; ").ifBlank { seg.timingConflictReason }

            syncedSegments.add(
                seg.copy(
                    measuredAudioDurationMs = placedDurationMs,
                    finalStartMs = finalStartMs,
                    finalEndMs = max(finalStartMs + 200L, finalEndMs),
                    hasTimingConflict = hasConflict,
                    timingConflictReason = conflictReason
                )
            )
        }

        val hasBgBed = bgBed.isNotEmpty() && bgMixLevel > 0.01f
        val finalTimeline = DialogueRemover.mixWithVoiceover(
            voiceTimeline = voiceTimeline,
            bgBed = bgBed,
            bgMixLevel = if (hasBgBed) bgMixLevel else 0.0f,
            sampleRate = sampleRate
        )

        return TimelineAudioResult(
            pcm = finalTimeline,
            syncedSegments = syncedSegments,
            bgmPreserved = hasBgBed
        )
    }

    private fun softLimit(x: Double): Double {
        val threshold = 0.78
        val absX = abs(x)
        if (absX <= threshold) return x
        val sign = if (x >= 0.0) 1.0 else -1.0
        val excess = (absX - threshold) / (1.0 - threshold)
        // Smooth asymptotic curve approaching 0.985 ceiling (zero harsh clipping)
        val compressed = threshold + (0.985 - threshold) * kotlin.math.tanh(excess * 1.15)
        return sign * compressed
    }

    internal fun normalizeLoudness(samples: ShortArray, targetRmsRatio: Double = 0.20): ShortArray {
        if (samples.isEmpty()) return samples
        var sumSq = 0.0
        var activeCount = 0
        var peak = 0
        for (s in samples) {
            val a = abs(s.toInt())
            if (a > peak) peak = a
            if (a > 120) {
                sumSq += a.toDouble() * a.toDouble()
                activeCount++
            }
        }
        if (activeCount == 0 || peak == 0) return samples
        val currentRms = kotlin.math.sqrt(sumSq / activeCount) / 32767.0
        if (currentRms < 1e-4) return samples

        // Keep narration loud and crisp without over-boosting quiet TTS floor noise.
        val peakSafeGain = 0.92 / (peak.toDouble() / 32767.0).coerceAtLeast(1e-4)
        val gain = min((targetRmsRatio / currentRms).coerceIn(0.4, 3.2), peakSafeGain.coerceAtLeast(0.4))
        if (abs(gain - 1.0) < 0.04 && peak < 31200) return samples

        return ShortArray(samples.size) { idx ->
            val boosted = (samples[idx] / 32767.0) * gain
            (softLimit(boosted) * 32767.0)
                .roundToInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private const val SPEECH_TRIM_THRESHOLD = 110
    private const val MAX_AUTO_SYNC_SPEED = 1.28f
    private const val MAX_AUTO_SYNC_SPEED_ATTEMPT = 1.45f
    private const val MAX_WINDOW_TRIM_SPEED = 1.16f

    internal fun computeAutoSyncSpeed(
        currentDurationMs: Long,
        originalWindowMs: Long,
        hardSlotMs: Long
    ): Float {
        if (currentDurationMs <= 0L) return 1.0f
        if (hardSlotMs >= 350L && currentDurationMs > hardSlotMs + 20L) {
            val neededForSlot = currentDurationMs.toFloat() / hardSlotMs.toFloat()
            return if (neededForSlot in 1.02f..MAX_AUTO_SYNC_SPEED_ATTEMPT) {
                neededForSlot.coerceAtMost(MAX_AUTO_SYNC_SPEED)
            } else {
                // Leave extreme outliers untouched so intelligibility stays high and conflicts are flagged cleanly
                1.0f
            }
        }
        val hasTrailingSilence = hardSlotMs > originalWindowMs + 150L
        if (hasTrailingSilence && originalWindowMs >= 450L && currentDurationMs > originalWindowMs + 80L) {
            val neededForWindow = currentDurationMs.toFloat() / originalWindowMs.toFloat()
            if (neededForWindow in 1.04f..1.35f) {
                return neededForWindow.coerceAtMost(MAX_WINDOW_TRIM_SPEED)
            }
        }
        return 1.0f
    }

    internal fun trimSilence(
        samples: ShortArray,
        threshold: Int = 48,
        keepMarginSamples: Int = 0,
        leadingMarginSamples: Int = keepMarginSamples,
        trailingMarginSamples: Int = keepMarginSamples
    ): ShortArray {
        var start = 0
        while (start < samples.size && abs(samples[start].toInt()) < threshold) start++
        var end = samples.size - 1
        while (end > start && abs(samples[end].toInt()) < threshold) end--
        if (start >= end) return ShortArray(0)
        val safeStart = (start - leadingMarginSamples).coerceAtLeast(0)
        val safeEnd = (end + trailingMarginSamples).coerceAtMost(samples.size - 1)
        return samples.copyOfRange(safeStart, safeEnd + 1)
    }

    private fun resampleMonoPcm(input: ShortArray, srcRate: Int, dstRate: Int): ShortArray {
        if (input.isEmpty() || srcRate <= 0 || srcRate == dstRate) return input
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = max(1, (input.size / ratio).roundToInt())
        val lastIdx = input.size - 1
        return ShortArray(outLen) { i ->
            val srcPos = i * ratio
            val idx1 = srcPos.toInt().coerceIn(0, lastIdx)
            val t = srcPos - idx1
            val p0 = input[(idx1 - 1).coerceIn(0, lastIdx)].toDouble()
            val p1 = input[idx1].toDouble()
            val p2 = input[(idx1 + 1).coerceIn(0, lastIdx)].toDouble()
            val p3 = input[(idx1 + 2).coerceIn(0, lastIdx)].toDouble()
            // Catmull-Rom cubic interpolation for clean artifact-free upsampling
            val a0 = -0.5 * p0 + 1.5 * p1 - 1.5 * p2 + 0.5 * p3
            val a1 = p0 - 2.5 * p1 + 2.0 * p2 - 0.5 * p3
            val a2 = -0.5 * p0 + 0.5 * p2
            val a3 = p1
            val sample = ((a0 * t + a1) * t + a2) * t + a3
            sample.roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    private fun timeStretchToLength(input: ShortArray, targetLen: Int, sampleRate: Int): ShortArray {
        if (input.isEmpty() || targetLen <= 0 || input.size <= targetLen) return input
        val winSize = (sampleRate * 0.036).roundToInt().coerceAtLeast(256)
        val overlap = winSize / 3
        val synHop = winSize - overlap
        if (targetLen < winSize * 2) return resampleToLength(input, targetLen)

        val speedRatio = input.size.toDouble() / targetLen.toDouble()
        val anaHop = (synHop * speedRatio).roundToInt().coerceAtLeast(synHop)
        val out = ShortArray(targetLen)
        System.arraycopy(input, 0, out, 0, min(winSize, min(input.size, targetLen)))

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

    fun writeMonoPcmToWav(file: File, samples: ShortArray, sampleRate: Int = 44100) {
        writeWavFile(file, samples, sampleRate)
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

    fun checkAvailableStorageBytes(dir: File): Long {
        val stat = android.os.StatFs(dir.absolutePath)
        return stat.availableBlocksLong * stat.blockSizeLong
    }

    fun hasVoiceoverEnergy(pcm: ShortArray): Boolean {
        if (pcm.isEmpty()) return false
        var peak = 0
        for (s in pcm) {
            val a = abs(s.toInt())
            if (a > peak) {
                peak = a
                if (peak >= 120) return true
            }
        }
        return false
    }

    fun verifyExportedMp4(
        file: File,
        expectedWidth: Int,
        expectedHeight: Int,
        expectedMinDurationMs: Long = 800L,
        expectNonSilentAudio: Boolean = true
    ): VerifiedMp4Info {
        if (!file.exists() || file.length() < 2048L) {
            throw IllegalStateException("MP4 ဖိုင် ထုတ်လုပ်မှု မအောင်မြင်ပါ — ဖိုင်မတွေ့ပါ။")
        }

        var videoTrackCount = 0
        var audioTrackCount = 0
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
                    videoTrackCount++
                    videoMime = mime
                    if (fmt.containsKey(MediaFormat.KEY_WIDTH)) trackWidth = fmt.getInteger(MediaFormat.KEY_WIDTH)
                    if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) trackHeight = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                } else if (mime.startsWith("audio/")) {
                    audioTrackCount++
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
        var firstFrameReadable = false
        try {
            retriever.setDataSource(file.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull()?.let { retW = it }
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()?.let { retH = it }
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            if (frame != null) {
                firstFrameReadable = true
                frame.recycle()
            }
        } finally {
            runCatching { retriever.release() }
        }

        if (videoTrackCount == 0 || audioTrackCount == 0) {
            throw IllegalStateException("MP4 စစ်ဆေးမှု မအောင်မြင်ပါ — Video/Audio stream မပြည့်စုံပါ။")
        }
        if (audioTrackCount > 1) {
            throw IllegalStateException("MP4 စစ်ဆေးမှု မအောင်မြင်ပါ — Original Audio stream ပိုလျှံနေပါသည်။")
        }
        if (!firstFrameReadable) {
            throw IllegalStateException("MP4 ဖိုင်အား ဖွင့်ကြည့်၍မရပါ (Video frame ဖတ်မရပါ)။")
        }
        if (retW != expectedWidth || retH != expectedHeight) {
            throw IllegalStateException("MP4 Resolution မကိုက်ညီပါ (${retW}×${retH} vs ${expectedWidth}×${expectedHeight})။")
        }
        val minAllowed = max(500L, expectedMinDurationMs - 2000L)
        if (durationMs < minAllowed) {
            throw IllegalStateException("MP4 ကြာချိန် စစ်ဆေးမှု မအောင်မြင်ပါ (${durationMs}ms)။")
        }

        if (expectNonSilentAudio) {
            val decodedAudio = decodeAudioTrackToMonoPcm(
                context = null,
                uri = null,
                filePath = file.absolutePath,
                targetSampleRate = 16000
            )
            if (decodedAudio != null && !hasVoiceoverEnergy(decodedAudio)) {
                throw IllegalStateException("Final MP4 ထဲတွင် AI Voiceover အသံ မပါဝင်ဘဲ Silent Video ဖြစ်နေပါသည်။")
            }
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
            hasVideoStream = videoTrackCount > 0,
            hasAudioStream = audioTrackCount == 1
        )
    }

    suspend fun saveVideoToGallery(
        context: Context,
        mp4File: File,
        displayName: String
    ): String = withContext(Dispatchers.IO) {
        if (!mp4File.exists() || mp4File.length() < 2048L) {
            throw IllegalStateException("MP4 ဖိုင် မတွေ့ရှိပါ သို့မဟုတ် ဖိုင်ပျက်စီးနေပါသည်။")
        }
        val durationMs = verifyOutputDurationMs(mp4File)
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.SIZE, mp4File.length())
            if (durationMs > 0L) {
                put(MediaStore.Video.Media.DURATION, durationMs)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/NT Recap")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Gallery သို့ ဗီဒီယိုဖိုင် သိမ်းဆည်း၍ မရပါ။")

        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(mp4File).use { input ->
                input.copyTo(out, bufferSize = 64 * 1024)
            }
        } ?: throw IllegalStateException("Gallery OutputStream ဖွင့်၍ မရပါ။")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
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
