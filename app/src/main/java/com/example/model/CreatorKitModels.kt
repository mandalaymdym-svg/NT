package com.example.model

enum class BatchItemStatus(val label: String) {
    QUEUED("တန်းစီထား"),
    PROCESSING("လုပ်ဆောင်နေ"),
    COMPLETED("ပြီးစီးပြီး"),
    FAILED("မအောင်မြင်ပါ")
}

data class BatchQueueItem(
    val id: String,
    val videoUri: String,
    val displayName: String,
    val durationMs: Long = 0L,
    val fileSizeBytes: Long = 0L,
    val status: BatchItemStatus = BatchItemStatus.QUEUED,
    val progress: Float = 0f,
    val statusText: String = "အသင့်ဖြစ်နေသည်",
    val outputVideoPath: String? = null,
    val jobId: String? = null,
    val errorMessage: String? = null
)

enum class EpisodeSplitMode(val label: String, val segmentDurationMs: Long) {
    OFF("ပိတ်", 0L),
    SEC_60("60s Parts", 60_000L),
    SEC_90("90s Parts", 90_000L)
}

data class EpisodePartResult(
    val partNumber: Int,
    val totalParts: Int,
    val startMs: Long,
    val endMs: Long,
    val videoPath: String,
    val thumbnailPath: String? = null,
    val caption: String = "",
    val savedGalleryUri: String? = null
) {
    val durationMs: Long get() = (endMs - startMs).coerceAtLeast(0L)
}
