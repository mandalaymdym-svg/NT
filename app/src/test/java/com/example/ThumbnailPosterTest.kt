package com.example

import com.example.media.ThumbnailGenerator
import com.example.model.ContentTone
import com.example.model.ThumbnailDesignConfig
import com.example.model.ThumbnailTitlePosition
import com.example.model.ThumbnailTitleStyle
import com.example.network.PosterImageGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThumbnailPosterTest {

    @Test
    fun designConfig_defaultsToGoldPosterTopWithBoostAndStacked() {
        val cfg = ThumbnailDesignConfig()
        assertEquals(ThumbnailTitleStyle.GOLD_POSTER, cfg.titleStyle)
        assertEquals(ThumbnailTitlePosition.TOP, cfg.titlePosition)
        assertTrue(cfg.posterColorBoost)
        assertTrue(cfg.stackedTitle)
        assertTrue(cfg.autoGenerate3DPosterOnRender)
    }

    @Test
    fun splitTitleLines_preservesExplicitNewlinesAndCapsAtMaxLines() {
        val lines = ThumbnailGenerator.splitTitleLinesForPoster("ပထမတန်း\nဒုတိယတန်း\nတတိယတန်း\nစတုတ္ထတန်း", maxLines = 3)
        assertEquals(listOf("ပထမတန်း", "ဒုတိယတန်း", "တတိယတန်း"), lines)
    }

    @Test
    fun splitTitleLines_splitsSpaceSeparatedHeadlineCleanly() {
        val two = ThumbnailGenerator.splitTitleLinesForPoster("စက်ဘီးအိုနဲ့ ပြိုင်ကား")
        assertEquals(listOf("စက်ဘီးအိုနဲ့", "ပြိုင်ကား"), two)

        val four = ThumbnailGenerator.splitTitleLinesForPoster("ဂုဏ်ယူပါတယ် မင်း တောထဲမှာ အိမ်ဆောက်နိုင်သွားပြီ")
        assertTrue(four.size in 2..3)
        assertEquals("ဂုဏ်ယူပါတယ် မင်း တောထဲမှာ အိမ်ဆောက်နိုင်သွားပြီ", four.joinToString(" "))
    }

    @Test
    fun splitTitleLines_doesNotSplitOnMyanmarCombiningMarks() {
        val text = "မယုံနိုင်စရာအချစ်ဇာတ်လမ်းကြီးတစ်ပုဒ်"
        val lines = ThumbnailGenerator.splitTitleLinesForPoster(text)
        assertEquals(2, lines.size)
        assertEquals(text, lines.joinToString(""))
        val firstCharOfSecondLine = lines[1].first().code
        assertFalse(
            "Second line must not start with a Myanmar combining mark (0x${firstCharOfSecondLine.toString(16)})",
            firstCharOfSecondLine in 0x102B..0x103E
        )
    }

    @Test
    fun referenceStylizationPrompt_preservesVideoCharactersAndForbidsText() {
        val prompt = PosterImageGenerator.buildReferenceStylizationPrompt(
            storyContext = "ဒီဇာတ်လမ်းမှာ ဇာတ်ကောင်နှစ်ယောက် ပြိုင်ဆိုင်ကြတယ်",
            tone = ContentTone.ROMANCE
        )
        assertTrue(prompt.contains("EXACT characters", ignoreCase = true))
        assertTrue(prompt.contains("reference video frame", ignoreCase = true))
        assertTrue(prompt.contains("3D CGI", ignoreCase = true))
        assertTrue(prompt.contains("NO text", ignoreCase = true))
        assertTrue(prompt.contains("NO subtitles", ignoreCase = true))
        assertTrue(prompt.contains("NO watermarks", ignoreCase = true))
    }

    @Test
    fun fallbackPosterPrompt_stripsNonAsciiMyanmarTextAndForbidsText() {
        val prompt = PosterImageGenerator.buildFallbackPosterPrompt(
            storyContext = "မြန်မာစာသား Hero rescues friend at night",
            tone = ContentTone.THRILLER
        )
        assertTrue(prompt.contains("Hero rescues friend at night"))
        assertFalse(prompt.contains("မြန်မာ"))
        assertTrue(prompt.contains("NO text", ignoreCase = true))
        assertTrue(prompt.contains("NO watermarks", ignoreCase = true))
    }
}
