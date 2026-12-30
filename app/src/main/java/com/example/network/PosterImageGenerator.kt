package com.example.network

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import com.example.model.ContentTone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

data class AiPosterResult(
    val imageBytes: ByteArray,
    val providerLabel: String,
    val usedReferenceFrame: Boolean
)

/**
 * Generates strictly text-free 9:16 3D animated storybook movie poster backgrounds
 * (Pixar/Disney-style CGI art) directly preserving the ACTUAL characters, faces,
 * hairstyles, outfits, props, and poses from the rendered video frame when available.
 *
 * Primary path: Gemini native multimodal image-to-image (`gemini-2.5-flash-image` /
 * `gemini-2.0-flash-exp-image-generation`) passing the selected video frame as reference.
 * Fallback path: Gemini Vision describes the exact video characters -> Pollinations.ai Flux
 * (zero-key, no watermark) so the poster still reflects the real characters in the scene.
 */
object PosterImageGenerator {

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val imageModels = listOf(
        "gemini-2.5-flash-image",
        "gemini-2.0-flash-exp-image-generation"
    )
    private val promptModels = listOf(
        "gemini-2.5-flash",
        "gemini-2.0-flash"
    )

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(100, TimeUnit.SECONDS)
            .writeTimeout(35, TimeUnit.SECONDS)
            .build()
    }

    internal fun buildFallbackPosterPrompt(
        storyContext: String,
        tone: ContentTone
    ): String {
        val mood = toneMoodDirective(tone)
        val cleanHint = storyContext
            .replace(Regex("""[^\x20-\x7E]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(180)
        val sceneCore = if (cleanHint.length >= 10) {
            "Scene inspired by: $cleanHint."
        } else {
            "Expressive main characters facing a dramatic turning point in a breathtaking cinematic world."
        }
        return "Vertical 9:16 3D animated movie poster illustration, stylized Pixar Disney CGI storybook art style, " +
            "highly expressive characters with detailed hair and clothing, $sceneCore $mood, ultra-detailed depth of field, " +
            "clean open composition space at top for a title. Strictly NO text, NO letters, NO words, NO logos, NO watermarks."
    }

    internal fun buildReferenceStylizationPrompt(
        storyContext: String,
        tone: ContentTone
    ): String {
        val mood = toneMoodDirective(tone)
        val cleanHint = storyContext
            .replace(Regex("""\s+"""), " ")
            .trim()
            .take(260)
        val contextLine = if (cleanHint.isNotBlank()) {
            "Story context (for emotional tone only, do NOT write this text on the image): $cleanHint."
        } else ""
        return "Transform the EXACT characters, faces, hairstyles, ages, genders, outfits, accessories, props, vehicles, " +
            "poses, and setting from this reference video frame into a breathtaking vertical 9:16 stylized 3D CGI animated " +
            "movie poster (Pixar/Disney/DreamWorks storybook 3D model aesthetic). Keep EVERY character unmistakably recognizable " +
            "from the original frame while giving them expressive glossy 3D eyes, sculpted hair, rich fabric textures, and heroic " +
            "cinematic framing. $mood. Keep clean atmospheric breathing room at the top or center for a separate title overlay. " +
            "$contextLine Strictly NO text, NO subtitles, NO letters, NO words, NO logos, NO watermarks anywhere in the image."
    }

    private fun toneMoodDirective(tone: ContentTone): String = when (tone) {
        ContentTone.THRILLER -> "Dramatic moody rim lighting, intense suspenseful expressions, glowing highlights and deep shadows, high contrast"
        ContentTone.ROMANCE -> "Warm golden sunset glow, emotional cinematic backlight, soft floating sparkles, dreamy atmosphere"
        ContentTone.COMEDY -> "Bright vibrant playful lighting, lively expressive facial reactions, colorful storybook backdrop"
        ContentTone.EDUCATIONAL -> "Crisp clear daylight cinematic lighting, focused expressive characters, clean informative storybook backdrop"
        ContentTone.STANDARD -> "Rich cinematic golden-hour lighting, dramatic rim light, vivid saturated storybook colors"
    }

    /**
     * Compresses and downscales a reference video frame JPEG to max 768px long edge
     * so multimodal Gemini image-to-image uploads stay fast and reliable on mobile.
     */
    private fun encodeReferenceFrameBase64(frameFile: File, maxLongEdge: Int = 768): String? {
        if (!frameFile.exists() || frameFile.length() < 1024L) return null
        return runCatching {
            val decoded = BitmapFactory.decodeFile(frameFile.absolutePath) ?: return@runCatching null
            val longEdge = max(decoded.width, decoded.height).coerceAtLeast(1)
            val scaled = if (longEdge > maxLongEdge) {
                val scale = maxLongEdge.toFloat() / longEdge.toFloat()
                val newW = (decoded.width * scale).roundToInt().coerceAtLeast(1)
                val newH = (decoded.height * scale).roundToInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(decoded, newW, newH, true).also {
                    if (it !== decoded) decoded.recycle()
                }
            } else {
                decoded
            }
            val bos = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, 84, bos)
            scaled.recycle()
            Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    private data class CharacterDescriptionResult(
        val prompt: String,
        val usedFrameVision: Boolean
    )

    /**
     * Uses Gemini Vision (when a Gemini key + reference frame exist) to extract an exact
     * visual description of the characters in the rendered video frame, so even text-only
     * fallback generators match the real characters closely.
     */
    private suspend fun describeCharactersFromFrame(
        referenceBase64: String?,
        storyContext: String,
        tone: ContentTone,
        geminiApiKey: String
    ): CharacterDescriptionResult = withContext(Dispatchers.IO) {
        val trimmedKey = geminiApiKey.trim()
        val trimmedStory = storyContext.trim().take(1200)
        if (trimmedKey.isEmpty()) {
            return@withContext CharacterDescriptionResult(buildFallbackPosterPrompt(trimmedStory, tone), false)
        }

        val instruction = if (referenceBase64 != null) {
            """
            Inspect the EXACT characters and objects in this video frame. Write ONE vivid English image-generation prompt
            to recreate these EXACT characters as a vertical 9:16 stylized 3D CGI animated movie poster (Pixar/Disney 3D model style).
            Requirements:
            - Faithfully describe EVERY visible main character's gender, approximate age, face shape, hairstyle/hair color, glasses/beard, clothing colors/styles, pose, and emotional expression.
            - Include key props/vehicles/setting from the frame so it unmistakably matches the video scene.
            - Mood/lighting: ${toneMoodDirective(tone)}.
            - Ignore any overlaid subtitle text, logos, or black bars in the frame.
            - End with: "Stylized 3D CGI storybook animation movie poster, vertical 9:16, ultra detailed, cinematic lighting. Strictly NO text, NO letters, NO words, NO logo, NO watermark."
            - Output ONLY the single English prompt paragraph (max 85 words, no quotes).
            """.trimIndent()
        } else {
            """
            Read the following story/dialogue summary and write ONE vivid English prompt for a vertical 9:16 Pixar/Disney-style 3D animated movie poster.
            Mood/lighting: ${toneMoodDirective(tone)}.
            Describe 1-2 expressive stylized 3D animated characters with clear emotions, outfits, dramatic lighting, and key props.
            End with: "Stylized 3D CGI storybook animation movie poster, vertical 9:16, ultra detailed, cinematic lighting. Strictly NO text, NO letters, NO words, NO logo, NO watermark."
            Output ONLY the single English prompt paragraph (max 75 words, no quotes).

            Story context:
            $trimmedStory
            """.trimIndent()
        }

        for (model in promptModels) {
            val result = runCatching {
                val partsArr = JSONArray().put(JSONObject().put("text", instruction))
                if (referenceBase64 != null) {
                    partsArr.put(JSONObject().apply {
                        put("inlineData", JSONObject().apply {
                            put("mimeType", "image/jpeg")
                            put("data", referenceBase64)
                        })
                    })
                }
                val payload = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("role", "user")
                        put("parts", partsArr)
                    }))
                    put("generationConfig", JSONObject().apply {
                        put("temperature", 0.5)
                    })
                }
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                    .header("x-goog-api-key", trimmedKey)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use ""
                    val body = JSONObject(resp.body?.string().orEmpty())
                    val parts = body.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                    buildString {
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                append(parts.optJSONObject(i)?.optString("text").orEmpty())
                            }
                        }
                    }.trim()
                }
            }.getOrDefault("")
            if (result.length >= 25) {
                val enforced = if (result.contains("NO text", ignoreCase = true)) {
                    result
                } else {
                    "$result Strictly NO text, NO letters, NO words, NO logo, NO watermark."
                }
                return@withContext CharacterDescriptionResult(
                    prompt = enforced.take(560),
                    usedFrameVision = referenceBase64 != null
                )
            }
        }
        CharacterDescriptionResult(buildFallbackPosterPrompt(trimmedStory, tone), false)
    }

    /**
     * Generates a 9:16 3D CGI animated poster directly from [referenceFrameFile] characters
     * (when provided), preserving exact character likeness, outfits, props, and poses.
     */
    suspend fun generateCharacter3DPoster(
        referenceFrameFile: File?,
        storyContext: String,
        tone: ContentTone,
        geminiApiKey: String
    ): AiPosterResult = withContext(Dispatchers.IO) {
        val refBase64 = referenceFrameFile?.let { encodeReferenceFrameBase64(it) }
        val trimmedKey = geminiApiKey.trim()
        var lastError: Throwable? = null

        // 1. Primary: Gemini native multimodal image-to-image (exact 3D transformation of real video characters!)
        if (trimmedKey.isNotEmpty()) {
            val directPrompt = if (refBase64 != null) {
                buildReferenceStylizationPrompt(storyContext, tone)
            } else {
                describeCharactersFromFrame(null, storyContext, tone, trimmedKey).prompt
            }
            for (model in imageModels) {
                val attempt = runCatching {
                    callGeminiImageModel(model, trimmedKey, directPrompt, refBase64)
                }
                val bytes = attempt.getOrNull()
                if (bytes != null && bytes.size > 4096) {
                    return@withContext AiPosterResult(
                        imageBytes = bytes,
                        providerLabel = if (refBase64 != null) {
                            "Video ဇာတ်ကောင်များအတိုင်း 3D Poster"
                        } else {
                            "Gemini 3D Poster"
                        },
                        usedReferenceFrame = refBase64 != null
                    )
                }
                lastError = attempt.exceptionOrNull()
            }
        }

        // 2. Fallback: Use Gemini Vision to describe the exact characters in the frame (if key works),
        //    then generate via free zero-key Pollinations.ai Flux 9:16 (no watermark).
        val described = describeCharactersFromFrame(refBase64, storyContext, tone, trimmedKey)
        val pollAttempt = runCatching { callPollinationsFlux(described.prompt) }
        val pollBytes = pollAttempt.getOrNull()
        if (pollBytes != null && pollBytes.size > 4096) {
            return@withContext AiPosterResult(
                imageBytes = pollBytes,
                providerLabel = if (described.usedFrameVision) {
                    "Video ဇာတ်ကောင်ဖော်ပြချက်ဖြင့် 3D Poster (Free)"
                } else {
                    "AI 3D Poster (Free)"
                },
                usedReferenceFrame = described.usedFrameVision
            )
        }
        lastError = pollAttempt.exceptionOrNull() ?: lastError

        val reason = lastError?.message?.take(100).orEmpty()
        throw IllegalStateException(
            if (reason.isNotBlank()) {
                "AI 3D Poster ပုံထုတ်မရပါ ($reason)။ အင်တာနက်လိုင်း သို့မဟုတ် Gemini API Key ကို စစ်ဆေးပါ။"
            } else {
                "AI 3D Poster ပုံထုတ်မရပါ။ အင်တာနက်လိုင်း ပြန်စစ်ပြီး ထပ်စမ်းပါ။"
            }
        )
    }

    private fun callGeminiImageModel(
        model: String,
        apiKey: String,
        prompt: String,
        referenceBase64: String?
    ): ByteArray {
        val partsArr = JSONArray().put(JSONObject().put("text", prompt))
        if (referenceBase64 != null) {
            partsArr.put(JSONObject().apply {
                put("inlineData", JSONObject().apply {
                    put("mimeType", "image/jpeg")
                    put("data", referenceBase64)
                })
            })
        }
        val payload = JSONObject().apply {
            put("contents", JSONArray().put(JSONObject().apply {
                put("role", "user")
                put("parts", partsArr)
            }))
            put("generationConfig", JSONObject().apply {
                put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
            })
        }
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody(jsonMediaType))
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Gemini HTTP ${resp.code}")
            }
            val json = JSONObject(raw)
            val parts = json.optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?: throw IllegalStateException("Gemini image parts missing")
            for (i in 0 until parts.length()) {
                val inline = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                val b64 = inline.optString("data", "")
                if (b64.isNotBlank()) {
                    return Base64.decode(b64, Base64.DEFAULT)
                }
            }
            throw IllegalStateException("Gemini response had no image data")
        }
    }

    private fun callPollinationsFlux(prompt: String): ByteArray {
        val encoded = URLEncoder.encode(prompt.take(480), StandardCharsets.UTF_8.toString())
            .replace("+", "%20")
        val seed = Random.nextInt(1000, 999999)
        val url = "https://image.pollinations.ai/prompt/$encoded?width=768&height=1344&nologo=true&model=flux&seed=$seed"
        val req = Request.Builder()
            .url(url)
            .header("Accept", "image/*")
            .get()
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Free AI Image HTTP ${resp.code}")
            }
            val bytes = resp.body?.bytes() ?: throw IllegalStateException("Empty image response")
            if (bytes.size <= 4096) throw IllegalStateException("Image payload too small")
            return bytes
        }
    }

    suspend fun savePosterBackgroundFile(
        imageBytes: ByteArray,
        outFile: File
    ): File = withContext(Dispatchers.IO) {
        com.example.media.ThumbnailGenerator.composeAiPosterBackgroundToFile(imageBytes, outFile)
    }
}
