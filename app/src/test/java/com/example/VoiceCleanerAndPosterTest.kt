package com.example

import com.example.audio.VoiceAudioCleaner
import com.example.media.PosterComposer
import com.example.model.ImageAspectRatio
import com.example.model.PosterTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class VoiceCleanerAndPosterTest {

    @Test
    fun cleanSpeech_suppressesDcOffsetLowHumAndQuietPauseBuzzWhilePreservingVoice() {
        val sr = 24_000
        val total = sr // 1.0 s: 0..0.35s quiet buzz, 0.35..0.75s voice + buzz, 0.75..1.0s quiet buzz
        val raw = ShortArray(total) { i ->
            val t = i.toDouble() / sr
            val dc = 420.0
            val hum = sin(2.0 * PI * 50.0 * t) * 180.0
            val fizz = sin(2.0 * PI * 11_200.0 * t) * 110.0
            val voice = if (i in (sr * 35 / 100)..(sr * 75 / 100)) {
                sin(2.0 * PI * 420.0 * t) * 12_000.0
            } else 0.0
            (dc + hum + fizz + voice).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }

        val cleaned = VoiceAudioCleaner.cleanSpeech(raw, sr)
        assertEquals(raw.size, cleaned.size)

        // Quiet pause region (0.05..0.25s) should drop dramatically vs raw buzz floor
        val rawPauseRms = rms(raw, (sr * 0.05).toInt(), (sr * 0.25).toInt())
        val cleanedPauseRms = rms(cleaned, (sr * 0.05).toInt(), (sr * 0.25).toInt())
        assertTrue(
            "Expected quiet pause buzz to drop sharply: raw=$rawPauseRms, cleaned=$cleanedPauseRms",
            cleanedPauseRms < rawPauseRms * 0.15
        )

        // Active speech region (0.45..0.65s) should stay strong & natural
        val rawVoiceRms = rms(raw, (sr * 0.45).toInt(), (sr * 0.65).toInt())
        val cleanedVoiceRms = rms(cleaned, (sr * 0.45).toInt(), (sr * 0.65).toInt())
        assertTrue(
            "Expected speech energy preserved: raw=$rawVoiceRms, cleaned=$cleanedVoiceRms",
            cleanedVoiceRms > rawVoiceRms * 0.85
        )
    }

    @Test
    fun buildEnsemblePosterPrompt_requestsExactCharacterCountAndNoText() {
        val prompt3 = PosterComposer.buildEnsemblePosterPrompt(
            sceneDescription = "rainy night rooftop",
            characterDetails = "brave hero, clever sister, masked villain",
            characterCount = 3,
            styleSuffix = "cinematic movie still",
            theme = PosterTheme.CINEMATIC_GOLD
        )
        assertTrue(prompt3.contains("exactly 3 distinct main characters"))
        assertTrue(prompt3.contains("brave hero, clever sister, masked villain"))
        assertTrue(prompt3.contains("NO text"))
        assertTrue(prompt3.contains("NO watermark"))

        val prompt4 = PosterComposer.buildEnsemblePosterPrompt(
            sceneDescription = "ancient palace mystery",
            characterDetails = "prince, detective, spy, general",
            characterCount = 4,
            styleSuffix = "",
            theme = PosterTheme.HORROR_DARK
        )
        assertTrue(prompt4.contains("exactly 4 distinct main characters"))
        assertTrue(prompt4.contains("crimson backlight"))
    }

    @Test
    fun resolveOutputSize_matchesExpectedAspectRatios() {
        assertEquals(1080 to 1920, PosterComposer.resolveOutputSize(ImageAspectRatio.PORTRAIT))
        assertEquals(1280 to 720, PosterComposer.resolveOutputSize(ImageAspectRatio.LANDSCAPE))
        assertEquals(1080 to 1440, PosterComposer.resolveOutputSize(ImageAspectRatio.STANDARD_3_4))
        assertEquals(1080 to 1080, PosterComposer.resolveOutputSize(ImageAspectRatio.SQUARE))
    }

    private fun rms(samples: ShortArray, start: Int, end: Int): Double {
        var sumSq = 0.0
        val count = (end - start).coerceAtLeast(1)
        for (i in start until end) {
            val v = samples[i].toDouble()
            sumSq += v * v
        }
        return sqrt(sumSq / count)
    }
}
