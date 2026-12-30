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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/**
 * Unofficial Microsoft Edge Read Aloud WebSocket client for Burmese Neural voices
 * (`my-MM-NilarNeural` and `my-MM-ThihaNeural`) with zero API key requirement.
 * Audio arrives as 24kHz mono MP3 frames and is decoded to WAV locally for seamless
 * compatibility with the rest of the NT Recap timeline/cleaning pipeline.
 *
 * Uses a bounded keep-alive WebSocket pool so sequential dialogue lines reuse open
 * WSS connections and skip repeated TLS + HTTP Upgrade + `speech.config` handshakes.
 */
class EdgeTtsClient(
    private val client: OkHttpClient,
    private val wsFactory: WebSocket.Factory = client
) {
    companion object {
        const val TRUSTED_CLIENT_TOKEN = EdgeSecMsGecV2.TRUSTED_CLIENT_TOKEN
        const val CHROMIUM_FULL_VERSION = "143.0.3650.75"
        const val SEC_MS_GEC_VERSION = "2-$CHROMIUM_FULL_VERSION"
        const val WIN_EPOCH_SECONDS = EdgeSecMsGecV2.WIN_EPOCH_SECONDS
        const val WSS_BASE_URL =
            "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1"
        private const val CHROMIUM_ORIGIN =
            "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold"
        private const val USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0"
        private const val OUTPUT_FORMAT = "audio-24khz-48kbitrate-mono-mp3"
        private const val TIMEOUT_MS = 22_000L
        private const val MAX_IDLE_SOCKETS = 8
        private const val IDLE_SOCKET_TTL_MS = 25_000L
        private const val MAX_REUSES_PER_SOCKET = 12

        internal fun generateSecMsGec(
            unixSeconds: Long = EdgeSecMsGecV2.currentAdjustedUnixSeconds()
        ): String = EdgeSecMsGecV2.generate(unixSeconds)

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

    private class ActiveTurn(
        val audioBuffer: ByteArrayOutputStream = ByteArrayOutputStream(32 * 1024),
        val finished: AtomicBoolean = AtomicBoolean(false),
        val onComplete: (ByteArray) -> Unit,
        val onError: (Throwable) -> Unit
    )

    private class PooledEdgeSocket(
        val alive: AtomicBoolean = AtomicBoolean(true),
        @Volatile var lastUsedMs: Long = System.currentTimeMillis(),
        @Volatile var reuseCount: Int = 0,
        val activeTurn: AtomicReference<ActiveTurn?> = AtomicReference(null),
        @Volatile var webSocket: WebSocket? = null
    ) {
        fun closeQuietly() {
            alive.set(false)
            activeTurn.set(null)
            runCatching { webSocket?.close(1000, "idle_evict") }
        }
    }

    private val idlePool = ConcurrentLinkedQueue<PooledEdgeSocket>()

    internal fun idleSocketCount(): Int = idlePool.size

    fun closeIdleConnections() {
        while (true) {
            val sock = idlePool.poll() ?: break
            sock.closeQuietly()
        }
    }

    private fun pollReusableSocket(): PooledEdgeSocket? {
        val now = System.currentTimeMillis()
        while (true) {
            val sock = idlePool.poll() ?: return null
            val expired = (now - sock.lastUsedMs) > IDLE_SOCKET_TTL_MS ||
                sock.reuseCount >= MAX_REUSES_PER_SOCKET
            if (sock.alive.get() && sock.webSocket != null && !expired) {
                return sock
            }
            sock.closeQuietly()
        }
    }

    private fun releaseSocket(sock: PooledEdgeSocket) {
        if (!sock.alive.get() || sock.reuseCount >= MAX_REUSES_PER_SOCKET || idlePool.size >= MAX_IDLE_SOCKETS) {
            sock.closeQuietly()
            return
        }
        sock.activeTurn.set(null)
        sock.lastUsedMs = System.currentTimeMillis()
        idlePool.offer(sock)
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

    private class EdgeHandshakeClockSkewException(
        message: String,
        val serverDateHeader: String?,
        cause: Throwable? = null
    ) : IllegalStateException(message, cause)

    private suspend fun streamEdgeMp3Bytes(
        text: String,
        voiceId: String,
        speakingSpeed: Float,
        allowSkewRetry: Boolean = true
    ): ByteArray {
        val pooled = pollReusableSocket()
        if (pooled != null) {
            try {
                return streamOnPooledSocket(pooled, text, voiceId, speakingSpeed)
            } catch (ce: CancellationException) {
                pooled.closeQuietly()
                throw ce
            } catch (_: Exception) {
                // Server may close idle WSS after turn.end — discard and retry cleanly on a fresh socket.
                pooled.closeQuietly()
            }
        }

        return try {
            streamOnFreshSocket(text, voiceId, speakingSpeed)
        } catch (e: EdgeHandshakeClockSkewException) {
            val adjusted = EdgeSecMsGecV2.adjustClockSkewFromServerDate(e.serverDateHeader)
            if (allowSkewRetry && adjusted) {
                streamOnFreshSocket(text, voiceId, speakingSpeed)
            } else {
                throw e
            }
        }
    }

    private fun buildSsmlFrame(text: String, voiceId: String, speakingSpeed: Float): String {
        val reqId = UUID.randomUUID().toString().replace("-", "")
        val ts = jsUtcTimestamp()
        val ssml = buildSsml(text, voiceId, speakingSpeed)
        return buildString(ssml.length + 128) {
            append("X-RequestId:").append(reqId).append("\r\n")
            append("Content-Type:application/ssml+xml\r\n")
            append("X-Timestamp:").append(ts).append("Z\r\n")
            append("Path:ssml\r\n\r\n")
            append(ssml)
        }
    }

    private suspend fun streamOnPooledSocket(
        sock: PooledEdgeSocket,
        text: String,
        voiceId: String,
        speakingSpeed: Float
    ): ByteArray = suspendCancellableCoroutine { cont ->
        val ws = sock.webSocket
        if (ws == null || !sock.alive.get()) {
            cont.resumeWithException(IllegalStateException("Pooled Edge socket already closed"))
            return@suspendCancellableCoroutine
        }

        val turn = ActiveTurn(
            onComplete = { collected ->
                sock.reuseCount++
                releaseSocket(sock)
                if (cont.isActive) cont.resume(collected)
            },
            onError = { err ->
                sock.closeQuietly()
                if (cont.isActive) cont.resumeWithException(err)
            }
        )
        sock.activeTurn.set(turn)
        val sent = runCatching { ws.send(buildSsmlFrame(text, voiceId, speakingSpeed)) }.getOrDefault(false)
        if (!sent) {
            sock.closeQuietly()
            if (cont.isActive) {
                cont.resumeWithException(IllegalStateException("Pooled Edge socket send failed"))
            }
            return@suspendCancellableCoroutine
        }

        cont.invokeOnCancellation {
            turn.finished.set(true)
            sock.closeQuietly()
        }
    }

    private suspend fun streamOnFreshSocket(
        text: String,
        voiceId: String,
        speakingSpeed: Float
    ): ByteArray = suspendCancellableCoroutine { cont ->
        val connId = UUID.randomUUID().toString().replace("-", "")
        val gec = generateSecMsGec()
        val muid = EdgeSecMsGecV2.generateMuid()
        val url = "$WSS_BASE_URL?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&ConnectionId=$connId&Sec-MS-GEC=$gec&Sec-MS-GEC-Version=$SEC_MS_GEC_VERSION"

        val request = Request.Builder()
            .url(url)
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Origin", CHROMIUM_ORIGIN)
            .header("User-Agent", USER_AGENT)
            .header("Accept-Encoding", "gzip, deflate, br, zstd")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Cookie", "muid=$muid;")
            .build()

        val sock = PooledEdgeSocket()
        val initialTurn = ActiveTurn(
            onComplete = { collected ->
                sock.reuseCount++
                releaseSocket(sock)
                if (cont.isActive) cont.resume(collected)
            },
            onError = { err ->
                sock.closeQuietly()
                if (cont.isActive) cont.resumeWithException(err)
            }
        )
        sock.activeTurn.set(initialTurn)

        val ws = wsFactory.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                sock.webSocket = webSocket
                val ts = jsUtcTimestamp()
                val configMsg = buildString {
                    append("X-Timestamp:").append(ts).append("\r\n")
                    append("Content-Type:application/json; charset=utf-8\r\n")
                    append("Path:speech.config\r\n\r\n")
                    append("""{"context":{"synthesis":{"audio":{"metadataoptions":{"sentenceBoundaryEnabled":"false","wordBoundaryEnabled":"false"},"outputFormat":"$OUTPUT_FORMAT"}}}}""")
                }
                val ssmlMsg = buildSsmlFrame(text, voiceId, speakingSpeed)
                webSocket.send(configMsg)
                webSocket.send(ssmlMsg)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                val turn = sock.activeTurn.get() ?: return
                val chunk = extractAudioPayloadFromBinaryFrame(bytes.toByteArray())
                if (chunk != null && chunk.isNotEmpty()) {
                    synchronized(turn.audioBuffer) {
                        turn.audioBuffer.write(chunk)
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (!text.contains("Path:turn.end")) return
                val turn = sock.activeTurn.get() ?: return
                if (turn.finished.compareAndSet(false, true)) {
                    val collected = synchronized(turn.audioBuffer) { turn.audioBuffer.toByteArray() }
                    turn.onComplete(collected)
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                sock.alive.set(false)
                val turn = sock.activeTurn.getAndSet(null) ?: return
                if (turn.finished.compareAndSet(false, true)) {
                    val collected = synchronized(turn.audioBuffer) { turn.audioBuffer.toByteArray() }
                    if (collected.size >= 256) {
                        turn.onComplete(collected)
                    } else {
                        turn.onError(IllegalStateException("Edge TTS closed prematurely ($code $reason)"))
                    }
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                sock.alive.set(false)
                val turn = sock.activeTurn.getAndSet(null) ?: return
                if (turn.finished.compareAndSet(false, true)) {
                    val code = response?.code
                    val codeInfo = code?.let { "HTTP $it " }.orEmpty()
                    val serverDate = response?.header("Date")
                    val err = if (code == 403 && !serverDate.isNullOrBlank()) {
                        EdgeHandshakeClockSkewException(
                            "${codeInfo}${t.message ?: "WebSocket rejected"}",
                            serverDateHeader = serverDate,
                            cause = t
                        )
                    } else {
                        IllegalStateException("${codeInfo}${t.message ?: "WebSocket error"}", t)
                    }
                    turn.onError(err)
                }
            }
        })
        sock.webSocket = ws

        cont.invokeOnCancellation {
            initialTurn.finished.set(true)
            sock.alive.set(false)
            sock.activeTurn.set(null)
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
