package com.example.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.SubtitleFontFamily
import com.example.model.TranscriptSegment
import com.example.subtitle.MyanmarSubtitleConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class TikTokPackResult(
    val bestTimestampMs: Long,
    val bestTimestampsMs: List<Long> = listOf(bestTimestampMs),
    val caption: String,
    val hashtags: List<String>,
    val postCaption: String = ""
)

object ThumbnailGenerator {

    const val TIKTOK_WIDTH = 1080
    const val TIKTOK_HEIGHT = 1920

    private val DRAMA_KEYWORDS = listOf(
        "သေ", "သတ်", "ချစ်", "မုန်း", "ထွက်", "လျှို့ဝှက်", "တကယ်", "မဖြစ်နိုင်", "ဘာဖြစ်", "ကယ်",
        "ပိုက်ဆံ", "လိမ်", "အမှန်", "နောက်ဆုံး", "shock", "dead", "kill", "love", "secret",
        "money", "run", "help", "why", "never", "truth", "betray", "police", "die", "stop"
    )

    fun selectFallbackTikTokPack(
        segments: List<TranscriptSegment>,
        durationMs: Long,
        fallbackTitle: String = "ဒီဇာတ်လမ်းလေး ကြည့်ကြည့်ပါ"
    ): TikTokPackResult {
        val safeDuration = durationMs.coerceAtLeast(1000L)
        if (segments.isEmpty()) {
            val spread = listOf(0.18f, 0.38f, 0.60f, 0.80f).map { (safeDuration * it).toLong().coerceIn(0L, safeDuration) }
            return TikTokPackResult(
                bestTimestampMs = spread[1],
                bestTimestampsMs = spread,
                caption = fallbackTitle.take(48),
                hashtags = normalizeHashtags(listOf("#Foryou", "#fyp", "#MyanmarRecap", "#MovieRecap", "#ဇာတ်လမ်းတို", "#မြန်မာဘာသာပြန်", "#MovieClip")),
                postCaption = "${fallbackTitle.take(48)}\nအဆုံးထိ ကြည့်ကြည့်ပါ ဘာဆက်ဖြစ်မလဲ။ ကြိုက်ရင် Like & Follow လုပ်ခဲ့ပါဦးနော်!"
            )
        }

        val scored = segments.map { seg ->
            val combined = "${seg.burmeseText} ${seg.originalText}".lowercase()
            val keywordHits = DRAMA_KEYWORDS.count { kw -> combined.contains(kw) }
            val punctBoost = (if (combined.contains("!") || combined.contains("?")) 3 else 0)
            val lenScore = min(seg.burmeseText.length, 60) / 10
            val relPos = seg.startMs.toFloat() / safeDuration.toFloat()
            val positionBoost = if (relPos in 0.12f..0.85f) 3 else 0
            val totalScore = keywordHits * 4 + punctBoost + lenScore + positionBoost
            seg to totalScore
        }.sortedByDescending { it.second }

        val minGapMs = (safeDuration / 8L).coerceAtLeast(1500L)
        val pickedTs = mutableListOf<Long>()
        for ((seg, _) in scored) {
            val midMs = ((seg.startMs + seg.endMs) / 2L).coerceIn(0L, safeDuration)
            if (pickedTs.none { kotlin.math.abs(it - midMs) < minGapMs }) {
                pickedTs.add(midMs)
            }
            if (pickedTs.size >= 4) break
        }
        val fallbackFractions = listOf(0.20f, 0.42f, 0.64f, 0.82f)
        for (f in fallbackFractions) {
            if (pickedTs.size >= 4) break
            val candidate = (safeDuration * f).toLong().coerceIn(0L, safeDuration)
            if (pickedTs.none { kotlin.math.abs(it - candidate) < minGapMs / 2 }) {
                pickedTs.add(candidate)
            }
        }
        if (pickedTs.isEmpty()) pickedTs.add((safeDuration * 0.35f).toLong())

        val bestSeg = scored.first().first
        val rawCaption = bestSeg.burmeseText.ifBlank { bestSeg.originalText }.trim()
        val conciseCaption = rawCaption
            .replace("\n", " ")
            .replace(Regex("""\s+"""), " ")
            .let { if (it.length > 48) it.take(45).trimEnd() + "..." else it }
            .ifBlank { fallbackTitle }

        val storyTags = buildStoryHashtags(segments)
        val fallbackPostCaption = buildFallbackPostCaption(conciseCaption, segments)
        return TikTokPackResult(
            bestTimestampMs = pickedTs.first(),
            bestTimestampsMs = pickedTs.take(4),
            caption = conciseCaption,
            hashtags = normalizeHashtags(storyTags),
            postCaption = fallbackPostCaption
        )
    }

    private fun buildFallbackPostCaption(hookLine: String, segments: List<TranscriptSegment>): String {
        val opening = segments.firstOrNull { it.burmeseText.isNotBlank() }?.burmeseText?.trim().orEmpty()
        val summaryLine = if (opening.isNotBlank() && opening != hookLine) {
            opening.take(90).trimEnd()
        } else {
            ""
        }
        return buildString {
            append(hookLine.ifBlank { "ဒီဇာတ်လမ်းလေးက တကယ်မိုက်တယ်!" })
            if (summaryLine.isNotBlank()) {
                append("\n")
                append(summaryLine)
            }
            append("\nအဆုံးထိ ကြည့်ကြည့်ပါဦး၊ ဘယ်လိုထင်လဲ Comment မှာ ပြောခဲ့နော်!")
        }
    }

    private fun buildStoryHashtags(segments: List<TranscriptSegment>): List<String> {
        val text = segments.joinToString(" ") { "${it.burmeseText} ${it.originalText}" }.lowercase()
        val tags = mutableListOf("#Foryou", "#fyp", "#MyanmarRecap", "#MovieRecap")
        if (text.contains("ချစ်") || text.contains("love") || text.contains("heart") || text.contains("kiss") || text.contains("marry")) {
            tags.addAll(listOf("#LoveStory", "#အချစ်ဇာတ်လမ်း", "#Romance"))
        }
        if (text.contains("သတ်") || text.contains("kill") || text.contains("fight") || text.contains("gun") || text.contains("police") || text.contains("run")) {
            tags.addAll(listOf("#ActionMovie", "#Thriller", "#Suspense"))
        }
        if (text.contains("သရဲ") || text.contains("ghost") || text.contains("horror") || text.contains("scary") || text.contains("monster")) {
            tags.addAll(listOf("#HorrorStory", "#သရဲဇာတ်လမ်း"))
        }
        if (text.contains("ဟာသ") || text.contains("funny") || text.contains("laugh") || text.contains("joke")) {
            tags.addAll(listOf("#Comedy", "#ဟာသ"))
        }
        if (text.contains("လျှို့ဝှက်") || text.contains("secret") || text.contains("twist") || text.contains("betray") || text.contains("lie") || text.contains("လိမ်")) {
            tags.addAll(listOf("#PlotTwist", "#Mystery", "#လျှို့ဝှက်ချက်"))
        }
        if (text.contains("မိသားစု") || text.contains("family") || text.contains("mom") || text.contains("dad") || text.contains("mother") || text.contains("father")) {
            tags.addAll(listOf("#FamilyDrama", "#မိသားစု"))
        }
        if (text.contains("ကျောင်း") || text.contains("school") || text.contains("teacher") || text.contains("student")) {
            tags.addAll(listOf("#SchoolDrama", "#TeenDrama"))
        }
        if (text.contains("ပိုက်ဆံ") || text.contains("money") || text.contains("rich") || text.contains("boss") || text.contains("company")) {
            tags.addAll(listOf("#Drama", "#LifeStory"))
        }
        tags.addAll(listOf("#ဇာတ်လမ်းတို", "#မြန်မာဘာသာပြန်", "#TikTokMyanmar"))
        return tags
    }

    fun normalizeHashtags(rawTags: List<String>): List<String> {
        val ordered = linkedSetOf<String>()
        ordered.add("#Foryou")
        ordered.add("#fyp")
        for (raw in rawTags) {
            val cleaned = raw.trim()
                .removePrefix("#")
                .replace(Regex("""\s+"""), "")
                .replace(Regex("""[^\p{L}\p{N}_\u1000-\u109F]"""), "")
            if (cleaned.length >= 2) {
                val formatted = "#$cleaned"
                if (ordered.none { it.equals(formatted, ignoreCase = true) }) {
                    ordered.add(formatted)
                }
            }
            if (ordered.size >= 12) break
        }
        return ordered.toList()
    }

    fun parseHashtagsText(text: String): List<String> {
        val tokens = text.split(Regex("""[\s,\n]+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        return if (tokens.isEmpty()) emptyList() else normalizeHashtags(tokens)
    }

    suspend fun extractBestRawFrame(
        context: Context,
        preferredMp4Path: String?,
        fallbackVideoUri: Uri?,
        timestampMs: Long,
        outFile: File
    ): File = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        val rawBitmap: Bitmap? = try {
            val mp4Exists = !preferredMp4Path.isNullOrBlank() && File(preferredMp4Path).exists()
            if (mp4Exists) {
                retriever.setDataSource(preferredMp4Path)
            } else if (fallbackVideoUri != null) {
                retriever.setDataSource(context, fallbackVideoUri)
            } else {
                throw IllegalStateException("Thumbnail ထုတ်ရန် ဗီဒီယိုဖိုင် မတွေ့ရှိပါ။")
            }

            val timeUs = (timestampMs.coerceAtLeast(0L)) * 1000L
            retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST)
                ?: retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
        } finally {
            runCatching { retriever.release() }
        }

        val frame = rawBitmap ?: throw IllegalStateException("ဗီဒီယိုမှ ပုံကွက် (Frame) ထုတ်ယူ၍ မရပါ။")
        outFile.parentFile?.mkdirs()
        val composedBg = composeTikTokBackgroundBitmap(frame)
        FileOutputStream(outFile).use { fos ->
            composedBg.compress(Bitmap.CompressFormat.JPEG, 92, fos)
        }
        if (composedBg !== frame) {
            composedBg.recycle()
        }
        frame.recycle()
        outFile
    }

    /**
     * Composes a crisp 1080x1920 (9:16 TikTok Cover) image from any source aspect ratio:
     * - Full-bleed blurred + darkened frame background (zero ugly black bars)
     * - Sharp centered original frame filling beautifully
     * - Subtle top gradient scrim so the top-center Caption is always razor-readable
     */
    private fun composeTikTokBackgroundBitmap(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(TIKTOK_WIDTH, TIKTOK_HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val srcAspect = source.width.toFloat() / source.height.coerceAtLeast(1).toFloat()
        val dstAspect = TIKTOK_WIDTH.toFloat() / TIKTOK_HEIGHT.toFloat()

        if (srcAspect in 0.50f..0.64f) {
            // Near 9:16 portrait source — crisp full-bleed center crop
            val cropRect = computeCenterCropRect(source.width, source.height, dstAspect)
            canvas.drawBitmap(source, cropRect, Rect(0, 0, TIKTOK_WIDTH, TIKTOK_HEIGHT), paint)
        } else {
            // Landscape / Square source — gorgeous blurred full-bleed background + crisp centered foreground
            val bgSmall = createBlurredCoverBitmap(source, TIKTOK_WIDTH / 12, TIKTOK_HEIGHT / 12)
            canvas.drawBitmap(bgSmall, null, Rect(0, 0, TIKTOK_WIDTH, TIKTOK_HEIGHT), paint)
            bgSmall.recycle()

            // Slight dark overlay on background so foreground pops
            canvas.drawColor(Color.argb(120, 8, 12, 24))

            val targetW = TIKTOK_WIDTH.toFloat()
            val targetH = min(TIKTOK_HEIGHT * 0.72f, targetW / srcAspect)
            val drawW = targetH * srcAspect
            val left = (TIKTOK_WIDTH - drawW) / 2f
            // Shift slightly down so top-center caption has glorious breathing room
            val top = ((TIKTOK_HEIGHT - targetH) / 2f + 70f).coerceIn(180f, TIKTOK_HEIGHT - targetH - 60f)
            val fgRect = RectF(left, top, left + drawW, top + targetH)
            canvas.drawBitmap(source, null, fgRect, paint)
        }

        // Subtle top gradient scrim for ultra-readable top-center caption
        val scrimPaint = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, TIKTOK_HEIGHT * 0.34f,
                intArrayOf(Color.argb(195, 0, 0, 0), Color.argb(95, 0, 0, 0), Color.TRANSPARENT),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, TIKTOK_WIDTH.toFloat(), TIKTOK_HEIGHT * 0.34f, scrimPaint)

        return out
    }

    private fun computeCenterCropRect(srcW: Int, srcH: Int, targetAspect: Float): Rect {
        val srcAspect = srcW.toFloat() / srcH.coerceAtLeast(1).toFloat()
        return if (srcAspect > targetAspect) {
            val newW = (srcH * targetAspect).roundToInt().coerceIn(1, srcW)
            val left = (srcW - newW) / 2
            Rect(left, 0, left + newW, srcH)
        } else {
            val newH = (srcW / targetAspect).roundToInt().coerceIn(1, srcH)
            val top = (srcH - newH) / 2
            Rect(0, top, srcW, top + newH)
        }
    }

    private fun createBlurredCoverBitmap(source: Bitmap, smallW: Int, smallH: Int): Bitmap {
        val crop = computeCenterCropRect(source.width, source.height, smallW.toFloat() / smallH.toFloat())
        val tiny = Bitmap.createBitmap(max(1, smallW), max(1, smallH), Bitmap.Config.ARGB_8888)
        val c = Canvas(tiny)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawBitmap(source, crop, Rect(0, 0, tiny.width, tiny.height), p)
        // Simple 2-pass box blur on tiny bitmap (ultra-fast & creamy smooth)
        return fastBoxBlur(tiny, radius = 4)
    }

    private fun fastBoxBlur(src: Bitmap, radius: Int): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        repeat(2) {
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var r = 0
                    var g = 0
                    var b = 0
                    var count = 0
                    for (dx in -radius..radius) {
                        val nx = (x + dx).coerceIn(0, w - 1)
                        val c = pix[y * w + nx]
                        r += (c shr 16) and 0xFF
                        g += (c shr 8) and 0xFF
                        b += c and 0xFF
                        count++
                    }
                    out[y * w + x] = Color.rgb(r / count, g / count, b / count)
                }
            }
            for (y in 0 until h) {
                for (x in 0 until w) {
                    var r = 0
                    var g = 0
                    var b = 0
                    var count = 0
                    for (dy in -radius..radius) {
                        val ny = (y + dy).coerceIn(0, h - 1)
                        val c = out[ny * w + x]
                        r += (c shr 16) and 0xFF
                        g += (c shr 8) and 0xFF
                        b += c and 0xFF
                        count++
                    }
                    pix[y * w + x] = Color.rgb(r / count, g / count, b / count)
                }
            }
        }
        val blurred = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        blurred.setPixels(pix, 0, w, 0, 0, w, h)
        src.recycle()
        return blurred
    }

    /**
     * Renders the user's editable Caption directly at the TOP-CENTER of the 1080x1920 TikTok cover JPEG.
     */
    suspend fun renderFinalThumbnailWithCaption(
        context: Context,
        rawBgFile: File,
        caption: String,
        fontFamily: SubtitleFontFamily,
        outFile: File
    ): File = withContext(Dispatchers.IO) {
        val base = BitmapFactory.decodeFile(rawBgFile.absolutePath)
            ?: throw IllegalStateException("Thumbnail နောက်ခံပုံ ဖတ်ရှု၍ မရပါ။")
        val mutable = base.copy(Bitmap.Config.ARGB_8888, true)
        base.recycle()

        val canvas = Canvas(mutable)
        val trimmedCaption = caption.trim()
        if (trimmedCaption.isNotEmpty()) {
            val fontRes = when (fontFamily) {
                SubtitleFontFamily.ZAWGYI_ONE -> R.font.zawgyi_one
                SubtitleFontFamily.NOTO_SANS_MYANMAR -> R.font.noto_sans_myanmar
                SubtitleFontFamily.PADAUK -> R.font.padauk
            }
            val typeface = runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull()
                ?: Typeface.DEFAULT_BOLD
            val displayText = MyanmarSubtitleConverter.toDisplayText(trimmedCaption, fontFamily)

            val horizontalPad = 84
            val maxTextWidth = (mutable.width - horizontalPad * 2).coerceAtLeast(200)
            val textSizePx = when {
                trimmedCaption.length <= 18 -> 78f
                trimmedCaption.length <= 32 -> 66f
                trimmedCaption.length <= 48 -> 56f
                else -> 48f
            }

            val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                textSize = textSizePx
                color = Color.BLACK
                style = Paint.Style.STROKE
                strokeWidth = 14f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.typeface = Typeface.create(typeface, Typeface.BOLD)
                textSize = textSizePx
                color = Color.WHITE
                style = Paint.Style.FILL
                setShadowLayer(12f, 0f, 5f, Color.argb(220, 0, 0, 0))
            }

            val strokeLayout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, strokePaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.24f)
                .setIncludePad(true)
                .build()
            val fillLayout = StaticLayout.Builder.obtain(displayText, 0, displayText.length, fillPaint, maxTextWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.24f)
                .setIncludePad(true)
                .build()

            val topMarginPx = 140f // safe below TikTok top UI bar
            canvas.save()
            canvas.translate(horizontalPad.toFloat(), topMarginPx)
            strokeLayout.draw(canvas)
            fillLayout.draw(canvas)
            canvas.restore()
        }

        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { fos ->
            mutable.compress(Bitmap.CompressFormat.JPEG, 94, fos)
        }
        mutable.recycle()
        outFile
    }

    suspend fun saveThumbnailToGallery(
        context: Context,
        jpegFile: File,
        displayName: String
    ): String = withContext(Dispatchers.IO) {
        if (!jpegFile.exists() || jpegFile.length() < 1024L) {
            throw IllegalStateException("Thumbnail ပုံဖိုင် မတွေ့ရှိပါ။")
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.SIZE, jpegFile.length())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/NT Recap")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Gallery သို့ Thumbnail သိမ်းဆည်း၍ မရပါ။")

        resolver.openOutputStream(uri)?.use { out ->
            FileInputStream(jpegFile).use { input ->
                input.copyTo(out, bufferSize = 32 * 1024)
            }
        } ?: throw IllegalStateException("Gallery OutputStream ဖွင့်၍ မရပါ။")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        uri.toString()
    }
}
