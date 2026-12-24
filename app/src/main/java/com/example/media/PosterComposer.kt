package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.model.ImageAspectRatio
import com.example.model.PosterTheme
import com.example.model.SubtitleFontFamily
import com.example.subtitle.MyanmarSubtitleConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Composes theatrical movie-poster covers from clean, text-free 3–4 character AI artwork
 * and crisp bundled Myanmar typography (Title, Caption/Tagline, optional Top Badge).
 */
object PosterComposer {

    /**
     * Resolves high-resolution poster output dimensions for the selected aspect ratio.
     */
    fun resolveOutputSize(aspectRatio: ImageAspectRatio): Pair<Int, Int> = when (aspectRatio) {
        ImageAspectRatio.PORTRAIT -> 1080 to 1920
        ImageAspectRatio.LANDSCAPE -> 1280 to 720
        ImageAspectRatio.STANDARD_3_4 -> 1080 to 1440
        ImageAspectRatio.STANDARD_4_3 -> 1280 to 960
        ImageAspectRatio.SQUARE -> 1080 to 1080
    }

    /**
     * Builds a rich Hollywood-style ensemble movie-poster prompt requesting 3 or 4 characters
     * with dramatic lighting and ZERO baked-in text (so crisp Burmese typography overlays cleanly).
     */
    fun buildEnsemblePosterPrompt(
        sceneDescription: String,
        characterDetails: String,
        characterCount: Int,
        styleSuffix: String,
        theme: PosterTheme
    ): String {
        val clampedCount = characterCount.coerceIn(3, 4)
        val layoutGuide = if (clampedCount == 3) {
            "dramatic theatrical movie poster ensemble featuring exactly 3 distinct main characters arranged in a balanced triangular pyramid composition: one prominent lead hero in the center foreground, two supporting or rival characters framed slightly behind on the left and right, expressive faces clearly visible in the upper two-thirds of the frame"
        } else {
            "dramatic theatrical movie poster ensemble featuring exactly 4 distinct main characters arranged in a dynamic layered pyramid composition: one central main hero in the foreground, two key characters flanking mid-ground left and right, and a fourth mysterious rival or mentor looming slightly above behind them, expressive faces clearly visible in the upper two-thirds of the frame"
        }

        val moodLighting = when (theme) {
            PosterTheme.CINEMATIC_GOLD -> "warm golden amber rim lighting contrasting with deep midnight blue shadows, glowing embers, atmospheric haze"
            PosterTheme.NEON_ACTION -> "electric cyan and fiery orange rim lighting, rain mist, dynamic action energy, high contrast blockbuster color grading"
            PosterTheme.ROMANCE_GLOW -> "soft rose-gold sunset backlight, dreamy bokeh lights, warm emotional glow, pastel violet atmospheric depth"
            PosterTheme.HORROR_DARK -> "eerie crimson backlight through dark fog, deep obsidian shadows, suspenseful thriller atmosphere, dramatic high-contrast faces"
        }

        return buildString {
            append(layoutGuide)
            if (characterDetails.isNotBlank()) {
                append(", characters: ")
                append(characterDetails.trim())
            }
            if (sceneDescription.isNotBlank()) {
                append(", story scene and background: ")
                append(sceneDescription.trim())
            }
            append(", ")
            append(moodLighting)
            append(", darker clean negative space along the lower third of the composition for poster title placement")
            if (styleSuffix.isNotBlank()) {
                append(", ")
                append(styleSuffix.trim())
            }
            append(", ultra detailed painted key art, crisp facial features, symmetrical theatrical framing, NO text, NO words, NO letters, NO title, NO logo, NO watermark, NO typography, NO signature")
        }
    }

    /**
     * Composites crisp Myanmar/English Title, Caption, Badge, and theatrical theme accents
     * on top of a clean AI character artwork file.
     */
    suspend fun renderPoster(
        context: Context,
        rawArtworkFile: File,
        outFile: File,
        aspectRatio: ImageAspectRatio,
        title: String,
        caption: String,
        badge: String,
        theme: PosterTheme,
        fontFamily: SubtitleFontFamily
    ): File = withContext(Dispatchers.IO) {
        val src = BitmapFactory.decodeFile(rawArtworkFile.absolutePath)
            ?: throw IllegalStateException("Poster နောက်ခံပုံ ဖတ်ရှု၍ မရပါ။")

        val (dstW, dstH) = resolveOutputSize(aspectRatio)
        val out = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        // Bias vertical crop slightly upward (0.30) so 3–4 character heads/faces stay cleanly framed.
        val srcRect = computePortraitBiasedCrop(src.width, src.height, dstW.toFloat() / dstH.toFloat())
        canvas.drawBitmap(src, srcRect, Rect(0, 0, dstW, dstH), bmpPaint)
        src.recycle()

        val palette = resolveThemePalette(theme)

        // Top subtle vignette so badge reads cleanly
        val topScrim = Paint().apply {
            shader = LinearGradient(
                0f, 0f, 0f, dstH * 0.20f,
                intArrayOf(Color.argb(170, 6, 8, 16), Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, dstW.toFloat(), dstH * 0.20f, topScrim)

        // Rich bottom theatrical gradient scrim rising gently behind Title + Caption
        val bottomStart = dstH * 0.44f
        val bottomScrim = Paint().apply {
            shader = LinearGradient(
                0f, bottomStart, 0f, dstH.toFloat(),
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(115, palette.scrimR, palette.scrimG, palette.scrimB),
                    Color.argb(218, palette.scrimR, palette.scrimG, palette.scrimB),
                    Color.argb(245, 5, 7, 13)
                ),
                floatArrayOf(0f, 0.34f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, bottomStart, dstW.toFloat(), dstH.toFloat(), bottomScrim)

        // Subtle colored ambient aura along lower center behind title
        val glowPaint = Paint().apply {
            shader = LinearGradient(
                dstW * 0.5f, dstH * 0.65f, dstW * 0.5f, dstH.toFloat(),
                intArrayOf(Color.TRANSPARENT, Color.argb(46, palette.accentR, palette.accentG, palette.accentB)),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, dstH * 0.65f, dstW.toFloat(), dstH.toFloat(), glowPaint)

        // Crisp subtle cinema border inset
        val inset = min(dstW, dstH) * 0.028f
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(2f, min(dstW, dstH) * 0.0026f)
            color = Color.argb(120, palette.accentR, palette.accentG, palette.accentB)
        }
        canvas.drawRoundRect(
            RectF(inset, inset, dstW - inset, dstH - inset),
            inset * 0.55f,
            inset * 0.55f,
            framePaint
        )

        val fontRes = when (fontFamily) {
            SubtitleFontFamily.ZAWGYI_ONE -> R.font.zawgyi_one
            SubtitleFontFamily.NOTO_SANS_MYANMAR -> R.font.noto_sans_myanmar
            SubtitleFontFamily.PADAUK -> R.font.padauk
        }
        val baseTypeface = runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull()
            ?: Typeface.DEFAULT_BOLD
        val boldTypeface = Typeface.create(baseTypeface, Typeface.BOLD)

        val scale = min(dstW, dstH) / 1080f

        // 1. Optional Top Badge pill
        val cleanBadge = badge.trim()
        if (cleanBadge.isNotEmpty()) {
            drawTopBadge(
                canvas = canvas,
                text = MyanmarSubtitleConverter.toDisplayText(cleanBadge, fontFamily),
                typeface = boldTypeface,
                dstW = dstW,
                topY = inset + 34f * scale,
                scale = scale,
                palette = palette
            )
        }

        // 2. Title + Ornamental Divider + Caption anchored cleanly in lower third
        val cleanTitle = title.trim()
        val cleanCaption = caption.trim()
        val horizontalPad = (dstW * 0.075f).roundToInt()
        val maxTextWidth = (dstW - horizontalPad * 2).coerceAtLeast(240)

        var titleLayoutStroke: StaticLayout? = null
        var titleLayoutFill: StaticLayout? = null
        if (cleanTitle.isNotEmpty()) {
            val displayTitle = MyanmarSubtitleConverter.toDisplayText(cleanTitle, fontFamily)
            val titleSizePx = when {
                cleanTitle.length <= 12 -> 92f * scale
                cleanTitle.length <= 22 -> 76f * scale
                cleanTitle.length <= 34 -> 64f * scale
                else -> 52f * scale
            }.coerceIn(34f, 118f)

            val titleStroke = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldTypeface
                textSize = titleSizePx
                style = Paint.Style.STROKE
                strokeWidth = 12f * scale
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(235, 8, 10, 18)
            }
            val titleFill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldTypeface
                textSize = titleSizePx
                style = Paint.Style.FILL
                setShadowLayer(18f * scale, 0f, 6f * scale, Color.argb(230, 0, 0, 0))
            }

            titleLayoutStroke = buildCenteredLayout(displayTitle, titleStroke, maxTextWidth, 1.18f)
            titleLayoutFill = buildCenteredLayout(displayTitle, titleFill, maxTextWidth, 1.18f)

            // Vertical metallic gradient shader over actual title height
            titleFill.shader = LinearGradient(
                0f, 0f, 0f, titleLayoutFill.height.toFloat().coerceAtLeast(titleSizePx),
                intArrayOf(palette.titleTopColor, palette.titleMidColor, palette.titleBottomColor),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }

        var captionLayoutStroke: StaticLayout? = null
        var captionLayoutFill: StaticLayout? = null
        if (cleanCaption.isNotEmpty()) {
            val displayCaption = MyanmarSubtitleConverter.toDisplayText(cleanCaption, fontFamily)
            val capSizePx = when {
                cleanCaption.length <= 28 -> 40f * scale
                cleanCaption.length <= 54 -> 34f * scale
                else -> 29f * scale
            }.coerceIn(22f, 48f)

            val capStroke = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldTypeface
                textSize = capSizePx
                style = Paint.Style.STROKE
                strokeWidth = 7f * scale
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(215, 0, 0, 0)
            }
            val capFill = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = boldTypeface
                textSize = capSizePx
                style = Paint.Style.FILL
                color = Color.argb(248, 245, 247, 255)
                setShadowLayer(10f * scale, 0f, 3f * scale, Color.argb(200, 0, 0, 0))
            }
            captionLayoutStroke = buildCenteredLayout(displayCaption, capStroke, maxTextWidth, 1.24f)
            captionLayoutFill = buildCenteredLayout(displayCaption, capFill, maxTextWidth, 1.24f)
        }

        val dividerGap = if (titleLayoutFill != null && captionLayoutFill != null) 34f * scale else 0f
        val blockHeight =
            (titleLayoutFill?.height ?: 0) +
                dividerGap +
                (captionLayoutFill?.height ?: 0)
        val bottomMargin = max(inset + 52f * scale, dstH * 0.068f)
        var cursorY = (dstH - bottomMargin - blockHeight).coerceAtLeast(dstH * 0.45f)

        if (titleLayoutStroke != null && titleLayoutFill != null) {
            canvas.save()
            canvas.translate(horizontalPad.toFloat(), cursorY)
            titleLayoutStroke.draw(canvas)
            titleLayoutFill.draw(canvas)
            canvas.restore()
            cursorY += titleLayoutFill.height.toFloat()
        }

        if (titleLayoutFill != null && captionLayoutFill != null) {
            val midY = cursorY + dividerGap * 0.48f
            drawOrnamentalDivider(canvas, dstW * 0.5f, midY, dstW * 0.34f, scale, palette)
            cursorY += dividerGap
        }

        if (captionLayoutStroke != null && captionLayoutFill != null) {
            canvas.save()
            canvas.translate(horizontalPad.toFloat(), cursorY)
            captionLayoutStroke.draw(canvas)
            captionLayoutFill.draw(canvas)
            canvas.restore()
        }

        outFile.parentFile?.mkdirs()
        FileOutputStream(outFile).use { fos ->
            out.compress(Bitmap.CompressFormat.JPEG, 94, fos)
        }
        out.recycle()
        outFile
    }

    private fun buildCenteredLayout(
        text: String,
        paint: TextPaint,
        maxWidth: Int,
        lineMult: Float
    ): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, lineMult)
            .setIncludePad(true)
            .build()
    }

    private fun drawTopBadge(
        canvas: Canvas,
        text: String,
        typeface: Typeface,
        dstW: Int,
        topY: Float,
        scale: Float,
        palette: ThemePalette
    ) {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = 28f * scale
            color = Color.WHITE
            letterSpacing = 0.08f
        }
        val textW = textPaint.measureText(text)
        val padH = 26f * scale
        val padV = 12f * scale
        val pillW = (textW + padH * 2f).coerceAtMost(dstW * 0.80f)
        val fm = textPaint.fontMetrics
        val textH = fm.descent - fm.ascent
        val pillH = textH + padV * 2f
        val left = (dstW - pillW) * 0.5f
        val rect = RectF(left, topY, left + pillW, topY + pillH)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(190, 10, 14, 26)
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, palette.accentR, palette.accentG, palette.accentB)
            style = Paint.Style.STROKE
            strokeWidth = 2.6f * scale
        }
        canvas.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, bgPaint)
        canvas.drawRoundRect(rect, pillH * 0.5f, pillH * 0.5f, borderPaint)

        val baseline = rect.centerY() - (fm.ascent + fm.descent) * 0.5f
        canvas.drawText(text, rect.centerX() - textW * 0.5f, baseline, textPaint)
    }

    private fun drawOrnamentalDivider(
        canvas: Canvas,
        centerX: Float,
        centerY: Float,
        halfSpan: Float,
        scale: Float,
        palette: ThemePalette
    ) {
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2.8f * scale
            shader = LinearGradient(
                centerX - halfSpan, centerY, centerX + halfSpan, centerY,
                intArrayOf(
                    Color.TRANSPARENT,
                    Color.argb(220, palette.accentR, palette.accentG, palette.accentB),
                    Color.argb(220, palette.accentR, palette.accentG, palette.accentB),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.35f, 0.65f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        val gap = 14f * scale
        canvas.drawLine(centerX - halfSpan, centerY, centerX - gap, centerY, linePaint)
        canvas.drawLine(centerX + gap, centerY, centerX + halfSpan, centerY, linePaint)

        val r = 6.5f * scale
        val diamond = Path().apply {
            moveTo(centerX, centerY - r)
            lineTo(centerX + r, centerY)
            lineTo(centerX, centerY + r)
            lineTo(centerX - r, centerY)
            close()
        }
        val gemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(palette.accentR, palette.accentG, palette.accentB)
            style = Paint.Style.FILL
        }
        canvas.drawPath(diamond, gemPaint)
    }

    private fun computePortraitBiasedCrop(srcW: Int, srcH: Int, targetAspect: Float): Rect {
        val srcAspect = srcW.toFloat() / srcH.coerceAtLeast(1).toFloat()
        return if (srcAspect > targetAspect) {
            val newW = (srcH * targetAspect).roundToInt().coerceIn(1, srcW)
            val left = (srcW - newW) / 2
            Rect(left, 0, left + newW, srcH)
        } else {
            val newH = (srcW / targetAspect).roundToInt().coerceIn(1, srcH)
            val top = ((srcH - newH) * 0.25f).roundToInt().coerceIn(0, srcH - newH)
            Rect(0, top, srcW, top + newH)
        }
    }

    private data class ThemePalette(
        val scrimR: Int,
        val scrimG: Int,
        val scrimB: Int,
        val accentR: Int,
        val accentG: Int,
        val accentB: Int,
        val titleTopColor: Int,
        val titleMidColor: Int,
        val titleBottomColor: Int
    )

    private fun resolveThemePalette(theme: PosterTheme): ThemePalette = when (theme) {
        PosterTheme.CINEMATIC_GOLD -> ThemePalette(
            scrimR = 12, scrimG = 10, scrimB = 18,
            accentR = 245, accentG = 191, accentB = 79,
            titleTopColor = Color.rgb(255, 246, 206),
            titleMidColor = Color.rgb(248, 200, 92),
            titleBottomColor = Color.rgb(209, 134, 28)
        )
        PosterTheme.NEON_ACTION -> ThemePalette(
            scrimR = 7, scrimG = 14, scrimB = 28,
            accentR = 56, accentG = 212, accentB = 255,
            titleTopColor = Color.rgb(235, 251, 255),
            titleMidColor = Color.rgb(112, 224, 255),
            titleBottomColor = Color.rgb(42, 148, 245)
        )
        PosterTheme.ROMANCE_GLOW -> ThemePalette(
            scrimR = 22, scrimG = 10, scrimB = 24,
            accentR = 250, accentG = 152, accentB = 196,
            titleTopColor = Color.rgb(255, 242, 247),
            titleMidColor = Color.rgb(255, 190, 218),
            titleBottomColor = Color.rgb(225, 118, 168)
        )
        PosterTheme.HORROR_DARK -> ThemePalette(
            scrimR = 18, scrimG = 6, scrimB = 8,
            accentR = 232, accentG = 68, accentB = 76,
            titleTopColor = Color.rgb(255, 234, 236),
            titleMidColor = Color.rgb(244, 108, 114),
            titleBottomColor = Color.rgb(176, 30, 38)
        )
    }
}
