package com.example.model

enum class BgmMood(val label: String) {
    OFF("ပိတ်"),
    CINEMATIC_WARM("ဇာတ်လမ်း နွေး"),
    SUSPENSE("သည်းထိတ်"),
    DRAMATIC("ဒရာမာ"),
    CHILL("ပေါ့ပါး"),
    CUSTOM_FILE("ကိုယ်ပိုင် MP3");

    companion object {
        fun fromName(raw: String?): BgmMood =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: OFF
    }
}

enum class SilenceTrimMode(
    val label: String,
    val description: String,
    val prePadMs: Long,
    val postPadMs: Long,
    val mergeGapMs: Long,
    val minSkipThresholdMs: Long,
    val enableSmartTempo: Boolean
) {
    OFF(
        label = "ပိတ်",
        description = "မူရင်းအချိန်အတိုင်း ထားမည်",
        prePadMs = 0L,
        postPadMs = 0L,
        mergeGapMs = 0L,
        minSkipThresholdMs = Long.MAX_VALUE,
        enableSmartTempo = false
    ),
    NORMAL(
        label = "ပုံမှန်",
        description = "စကားမပြောသည့် အပိုင်းများ ပုံမှန်ဖြတ်မည်",
        prePadMs = 60L,
        postPadMs = 90L,
        mergeGapMs = 220L,
        minSkipThresholdMs = 180L,
        enableSmartTempo = true
    ),
    FAST(
        label = "အမြန်",
        description = "TikTok ပုံစံ သွက်လက်စွာ ဖြတ်မည်",
        prePadMs = 35L,
        postPadMs = 50L,
        mergeGapMs = 130L,
        minSkipThresholdMs = 110L,
        enableSmartTempo = true
    ),
    ULTRA(
        label = "အလွန်မြန်",
        description = "Jump-Cut ပြင်းပြင်းဖြင့် Watch Time မြှင့်မည်",
        prePadMs = 20L,
        postPadMs = 30L,
        mergeGapMs = 70L,
        minSkipThresholdMs = 60L,
        enableSmartTempo = true
    );

    companion object {
        fun fromName(raw: String?): SilenceTrimMode =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: NORMAL
    }
}

data class PronunciationRule(
    val id: String,
    val match: String,
    val replacement: String,
    val enabled: Boolean = true
)

enum class SfxCueType(val label: String) {
    WHOOSH("Whoosh"),
    BOOM("Boom"),
    DRAMATIC_HIT("Dramatic Hit"),
    COMEDY_POP("Comedy Pop")
}

data class ProStudioConfig(
    // Feature 1: BGM & Auto-Ducking
    val bgmMood: BgmMood = BgmMood.OFF,
    val bgmCustomPath: String = "",
    val bgmCustomName: String = "",
    val bgmVolume: Float = 0.22f,
    val bgmAutoDucking: Boolean = true,
    // Feature 3: Smart Pronunciation Dictionary
    val pronunciationEnabled: Boolean = true,
    val pronunciationRules: List<PronunciationRule> = emptyList(),
    // Feature 4: Auto Jump-Cut / Silence Trim
    val silenceTrimMode: SilenceTrimMode = SilenceTrimMode.NORMAL,
    // Feature 6: Channel Intro / Outro Clip Concat
    val introEnabled: Boolean = false,
    val introClipPath: String = "",
    val introClipName: String = "",
    val outroEnabled: Boolean = false,
    val outroClipPath: String = "",
    val outroClipName: String = "",
    // Feature 7: Auto Sound Effects (SFX)
    val autoSfxEnabled: Boolean = false,
    val sfxVolume: Float = 0.35f
) {
    val isBgmActive: Boolean
        get() = bgmMood != BgmMood.OFF && bgmVolume > 0.005f &&
            (bgmMood != BgmMood.CUSTOM_FILE || bgmCustomPath.isNotBlank())

    val activeIntroPath: String?
        get() = introClipPath.takeIf { introEnabled && it.isNotBlank() }

    val activeOutroPath: String?
        get() = outroClipPath.takeIf { outroEnabled && it.isNotBlank() }

    fun clampedBgmVolume(): Float = bgmVolume.coerceIn(0f, 1f)
    fun clampedSfxVolume(): Float = sfxVolume.coerceIn(0f, 1f)
}
