package com.example.audio

import com.example.media.VideoProcessor
import com.example.model.EdgeVoicePreset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/**
 * Unofficial Microsoft Edge Read Aloud WebSocket client for Burmese Neural voices
 * (`my-MM-NilarNeural` and `my-MM-ThihaNeural`) with zero API key requirement.
 * Audio arrives as 24kHz mono MP3 frames and is decoded to WAV locally for seamless
 * compatibility with the rest of the NT Recap timeline/cleaning pipeline.
 */
class EdgeTtsClient(
    private val client: OkHttpClient
) {
    companion object {
        const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        const val SEC_MS_GEC_VERSION = "1-143.0.3650.75"
        const val WIN_EPOCH_SECONDS = 11_644_473_600L
        const val WSS_BASE_URL =
            "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
        private const val CHROMIUM_ORIGIN =
            "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0"
        private const val OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3"
        private const val TIMEOUT_MS = 35_000L

        internal fun generateSecMsGec(unixSeconds: Long = System.currentTimeMillis() / 1000L): String {
            var ticks = unixSeconds + WIN_EPOCH_SECONDS
            ticks -= ticks % 300L
            ticks *= 10_000_000L
            val toHash = "${ticks}${TRUSTED_CLIENT_TOKEN}"
            val digest = MessageDigest.getInstance("SHA-256").digest(toHash.toByteArray(Charsets.US_ASCII))
            return buildString(digest.size * 2) {
                for (b in digest) {
                    val v = b.toInt() and 0xFF
                    append("0123456789ABCDEF"[v ushr 4])
                    append("0123456789ABCDEF"[v and 0x0F])
                }
            }
        }

        internal fun speedToProsodyRate(speed: Float): String {
            val deltaPct = ((speed.coerceIn(0.60f, 1.60f) - 1.0f) * 100f).roundToInt()
            return if (deltaPct >= 0) "+${deltaPct}%" else "${deltaPct}%"
        }

        internal fun escapeXml(text: String): String = buildString(text.length + 16) {
            for (ch in text) {
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&apos;")
                    else -> {
                        // Strip invalid XML 1.0 control characters while preserving tabs/newlines.
                        val code = ch.code
                        if (code == 0x9 || code == 0xA || code == 0xD || code >= 0x20) {
                            append(ch)
                        }
                    }
                }
            }
        }

        internal fun buildSsml(
            text: String,
            voiceId: String,
            speakingSpeed: Float
        ): String {
            val rate = speedToProsodyRate(speakingSpeed)
            val lang = voiceId.split("-").take(2).joinToString("-").ifBlank { "my-MM" }
            val safeText = escapeXml(text.trim())
            return "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='$lang'>" +
                "<voice name='$voiceId'>" +
                "<prosody pitch='+0Hz' rate='$rate' volume='+0%'>$safeText</prosody>" +
                "</voice></speak>"
        }

        internal fun extractAudioPayloadFromBinaryFrame(frame: ByteArray): ByteArray? {
            if (frame.size <= 2) return null
            val headerLen = ((frame[0].toInt() and 0xFF) shl 8) or (frame[1].toInt() and 0xFF)
            val dataOffset = 2 + headerLen
            if (dataOffset >= frame.size) return null
            val header = String(frame, 2, headerLen, Charsets.UTF_8)
            val isAudioPath = header.lineSequence().any { it.trim().equals("Path:audio", ignoreCase = true) }
            if (!isAudioPath) return null
            return frame.copyOfRange(dataOffset, frame.size)
        }

        private fun jsUtcTimestamp(): String {
            val fmt = SimpleDateFormat(
                "EEE MMM dd yyyy HH:mm:ss 'GMT+0000 (Coordinated Universal Time)'",
                Locale.US
            )
            fmt.timeZone = TimeZone.getTimeZone("UTC")
            return fmt.format(Date())
        }
    }

    suspend fun synthesizeToWav(
        text: String,
        preset: EdgeVoicePreset,
        speakingSpeed: Float,
        outputAudioFile: File
    ): String = withContext(Dispatchers.IO) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) {
            throw InvalidVoiceInputException("Voiceover စာသား ဗလာဖြစ်နေပါသည်။")
        }

        val mp3Bytes = try {
            withTimeout(TIMEOUT_MS) {
                streamEdgeMp3Bytes(cleanText, preset.voiceId, speakingSpeed)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val friendly = when {
                msg.contains("403") ->
                    "Edge TTS ချိတ်ဆက်မှု ငြင်းပယ်ခံရပါသည် (HTTP 403)။ Nara Mini v1 သို့ပြောင်းပြီး ပြန်စမ်းပေးပါ။"
                msg.contains("timeout", ignoreCase = true) || msg.contains("timed out", ignoreCase = true) ->
                    "Edge TTS တုံ့ပြန်ချိန် ကျော်လွန်သွားပါသည်။ အင်တာနက်စစ်ဆေးပြီး ပြန်စမ်းပေးပါ။"
                else ->
                    "Edge TTS အသံထုတ်လုပ်၍ မရပါ - ${msg.take(140)}"
            }
            throw VoiceProviderUnavailableException(friendly, e)
        }

        if (mp3Bytes.size < 256) {
            throw VoiceProviderUnavailableException("Edge TTS မှ ဗလာအသံဖိုင် ပြန်လာပါသည်။")
        }

        writeMp3AsWavOrFallback(mp3Bytes, outputAudioFile)
        preset.voiceId
    }

    private suspend fun streamEdgeMp3Bytes(
        text: String,
        voiceId: String,
        speakingSpeed: Float
    ): ByteArray = suspendCancellableCoroutine { cont ->
        val connId = UUID.randomUUID().toString().replace("-", "")
        val reqId = UUID.randomUUID().toString().replace("-", "")
        val gec = generateSecMsGec()
        val url = "$WSS_BASE_URL?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&Sec-MS-GEC=$gec&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION&ConnectionId=$connId"

        val request = Request.Builder()
            .url(url)
            .header("Origin", CHROMIUM_ORIGIN)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("User-Agent", USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val audioBuffer = ByteArrayOutputStream(32 * 1024)
        val finished = AtomicBoolean(false)

        val ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val ts = jsUtcTimestamp()
                val configMsg = buildString {
                    append("X-Timestamp:").append(ts).append("\r\n")
                    append("Content-Type:application/json; charset=utf-8\r\n")
                    append("Path:speech.config\r\n\r\n")
                    append("""{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"$OUTPUT_FORMAT"}}}}""")
                }
                val ssml = buildSsml(text, voiceId, speakingSpeed)
                val ssmlMsg = buildString {
                    append("X-RequestId:").append(reqId).append("\r\n")
                    append("Content-Type:application/ssml+xml\r\n")
                    append("X-Timestamp:").append(ts).append("Z\r\n")
                    append("Path:ssml\r\n\r\n")
                    append(ssml)
                }
                webSocket.send(configMsg)
                webSocket.send(ssmlMsg)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val chunk = extractAudioPayloadFromBinaryFrame(bytes.toByteArray())
                if (chunk != null && chunk.isNotEmpty()) {
                    synchronized(audioBuffer) {
                        audioBuffer.write(chunk)
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end")) {
                    if (finished.compareAndSet(false, true)) {
                        val collected = synchronized(audioBuffer) { audioBuffer.toByteArray() }
                        webSocket.close(1000, "done")
                        if (cont.isActive) {
                            cont.resume(collected)
                        }
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (finished.compareAndSet(false, true)) {
                    val collected = synchronized(audioBuffer) { audioBuffer.toByteArray() }
                    if (cont.isActive) {
                        if (collected.size >= 256) {
                            cont.resume(collected)
                        } else {
                            cont.resumeWithException(
                                IllegalStateException("Edge TTS closed prematurely ($code $reason)")
                            )
                        }
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (finished.compareAndSet(false, true)) {
                    val codeInfo = response?.code?.let { "HTTP $it " }.orEmpty()
                    if (cont.isActive) {
                        cont.resumeWithException(
                            IllegalStateException("${codeInfo}${t.message ?: "WebSocket error"}", t)
                        )
                    }
                }
            }
        })

        cont.invokeOnCancellation {
            finished.set(true)
            runCatching { ws.cancel() }
        }
    }

    private fun writeMp3AsWavOrFallback(mp3Bytes: ByteArray, outputAudioFile: File) {
        outputAudioFile.parentFile?.mkdirs()
        val tempMp3 = File(
            outputAudioFile.parentFile ?: File("."),
            ".edge_tmp_${System.nanoTime()}.mp3"
        )
        try {
            FileOutputStream(tempMp3).use { it.write(mp3Bytes) }
            val pcm = runCatching {
                VideoProcessor.decodeAudioTrackToMonoPcm(
                    context = null,
                    uri = null,
                    filePath = tempMp3.absolutePath,
                    targetSampleRate = 24_000
                )
            }.getOrNull()
            if (pcm != null && pcm.isNotEmpty()) {
                VideoProcessor.writeMonoPcmToWav(outputAudioFile, pcm, sampleRate = 24_000)
            } else {
                // Keep MP3 bytes if MediaCodec isn't available (e.g., plain JVM tests).
                FileOutputStream(outputAudioFile).use { it.write(mp3Bytes) }
            }
        } finally {
            runCatching { if (tempMp3.exists()) tempMp3.delete() }
        }
    }
}
