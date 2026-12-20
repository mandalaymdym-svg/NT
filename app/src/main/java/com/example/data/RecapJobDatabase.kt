package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.model.DetectedLanguage
import com.example.model.NARA_MINI_MODEL_ID
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepType
import com.example.model.PipelineStepUi
import com.example.model.TranscriptSegment
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.WordTimestamp
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "recap_jobs")
data class RecapJobEntity(
    @PrimaryKey val jobId: String,
    val userId: String = "",
    val projectTitle: String = "",
    val videoUriString: String,
    val videoDisplayName: String,
    val videoDurationMs: Long,
    val videoWidth: Int,
    val videoHeight: Int,
    val videoRotation: Int,
    val currentStageOrdinal: Int = 0,
    val completedStagesMask: Int = 0,
    val progressFraction: Float = 0f,
    val statusHeadline: String = "အသင့်ဖြစ်နေပါပြီ",
    val isRunning: Boolean = false,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null,
    val extractedWavPath: String? = null,
    val segmentsJson: String = "[]",
    val preparedAudioPath: String? = null,
    val timelineJsonPath: String? = null,
    val timingConflictCount: Int = 0,
    val aspectRatioName: String = VideoAspectRatioOption.ORIGINAL.name,
    val qualityName: String = VideoQualityOption.FHD_1080P.name,
    val outputVideoPath: String? = null,
    val outputWidth: Int = 0,
    val outputHeight: Int = 0,
    val outputFileSizeBytes: Long = 0L,
    val outputDurationMs: Long = 0L,
    val isValidated: Boolean = false,
    val validationSummary: String = "",
    val voiceoverSummary: String = "Nara Mini v1 ($NARA_MINI_MODEL_ID)",
    val savedVideoUri: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface RecapJobDao {
    @Query("SELECT * FROM recap_jobs WHERE userId = :userId ORDER BY updatedAtMs DESC LIMIT 1")
    fun observeLatestJob(userId: String): Flow<RecapJobEntity?>

    @Query("SELECT * FROM recap_jobs WHERE userId = :userId ORDER BY updatedAtMs DESC")
    fun observeAllJobs(userId: String): Flow<List<RecapJobEntity>>

    @Query("SELECT * FROM recap_jobs WHERE jobId = :jobId AND userId = :userId LIMIT 1")
    suspend fun getJobById(jobId: String, userId: String): RecapJobEntity?

    @Query("SELECT * FROM recap_jobs WHERE userId = :userId ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getLatestJob(userId: String): RecapJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: RecapJobEntity)

    @Query("DELETE FROM recap_jobs WHERE jobId = :jobId AND userId = :userId")
    suspend fun deleteJobById(jobId: String, userId: String)

    @Query("DELETE FROM recap_jobs WHERE userId = :userId AND updatedAtMs < :cutoffMs AND isRunning = 0")
    suspend fun deleteExpiredJobs(userId: String, cutoffMs: Long)
}

@Database(entities = [RecapJobEntity::class], version = 5, exportSchema = false)
abstract class StudioDatabase : RoomDatabase() {
    abstract fun recapJobDao(): RecapJobDao

    companion object {
        @Volatile
        private var INSTANCE: StudioDatabase? = null

        fun getInstance(context: Context): StudioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    StudioDatabase::class.java,
                    "nt_recap_jobs.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}

class RecapJobRepository(
    private val dao: RecapJobDao,
    private val userId: String = ""
) {
    val latestJobFlow: Flow<RecapJobEntity?> = dao.observeLatestJob(userId)
    val allJobsFlow: Flow<List<RecapJobEntity>> = dao.observeAllJobs(userId)

    suspend fun getLatestJob(): RecapJobEntity? = dao.getLatestJob(userId)

    suspend fun getJobById(jobId: String): RecapJobEntity? = dao.getJobById(jobId, userId)

    suspend fun saveJob(job: RecapJobEntity) =
        dao.upsertJob(job.copy(userId = userId, updatedAtMs = System.currentTimeMillis()))

    suspend fun deleteJob(jobId: String) = dao.deleteJobById(jobId, userId)

    suspend fun cleanupOldJobs(retentionHours: Long = 168L) {
        val cutoff = System.currentTimeMillis() - retentionHours * 3600_000L
        dao.deleteExpiredJobs(userId, cutoff)
    }

    companion object {
        fun isStageCompleted(mask: Int, step: PipelineStepType): Boolean {
            return (mask and (1 shl step.ordinal)) != 0
        }

        fun markStageCompleted(mask: Int, step: PipelineStepType): Int {
            return mask or (1 shl step.ordinal)
        }

        fun buildStepUiList(job: RecapJobEntity): List<PipelineStepUi> {
            return PipelineStepType.entries.map { step ->
                val done = isStageCompleted(job.completedStagesMask, step)
                val status = when {
                    done -> PipelineStepStatus.COMPLETED
                    job.errorMessage != null && job.currentStageOrdinal == step.ordinal -> PipelineStepStatus.FAILED
                    job.isRunning && job.currentStageOrdinal == step.ordinal -> PipelineStepStatus.IN_PROGRESS
                    else -> PipelineStepStatus.PENDING
                }
                val detail = when (status) {
                    PipelineStepStatus.IN_PROGRESS -> job.statusHeadline
                    PipelineStepStatus.FAILED -> job.errorMessage ?: step.subtitle
                    PipelineStepStatus.COMPLETED -> "ပြီးစီးပါပြီ"
                    PipelineStepStatus.PENDING -> step.subtitle
                }
                PipelineStepUi(step, status, detail)
            }
        }

        fun encodeSegments(segments: List<TranscriptSegment>): String {
            val arr = JSONArray()
            segments.forEach { s ->
                arr.put(JSONObject().apply {
                    put("index", s.index)
                    put("startMs", s.startMs)
                    put("endMs", s.endMs)
                    put("originalText", s.originalText)
                    put("speakerLabel", s.speakerLabel ?: "")
                    put("burmeseText", s.burmeseText)
                    put("voiceAudioPath", s.voiceAudioPath ?: "")
                    put("measuredAudioDurationMs", s.measuredAudioDurationMs)
                    put("finalStartMs", s.finalStartMs)
                    put("finalEndMs", s.finalEndMs)
                    put("hasTimingConflict", s.hasTimingConflict)
                    put("timingConflictReason", s.timingConflictReason ?: "")
                    put("detectedLanguage", s.detectedLanguage.name)
                    put("providerUsed", s.providerUsed)
                    put("voiceIdUsed", s.voiceIdUsed)
                    put("speakerGender", s.speakerGender?.name ?: "")
                    val wordsArr = JSONArray()
                    s.words.forEach { w ->
                        wordsArr.put(JSONObject().apply {
                            put("text", w.text)
                            put("startMs", w.startMs)
                            put("endMs", w.endMs)
                            put("speakerLabel", w.speakerLabel ?: "")
                        })
                    }
                    put("words", wordsArr)
                })
            }
            return arr.toString()
        }

        fun decodeSegments(jsonStr: String): List<TranscriptSegment> {
            return runCatching {
                val arr = JSONArray(jsonStr)
                buildList {
                    for (i in 0 until arr.length()) {
                        val o = arr.getJSONObject(i)
                        val startMs = o.optLong("startMs", 0L)
                        val endMs = o.optLong("endMs", 1000L)
                        val wordsArr = o.optJSONArray("words")
                        val wordsList = buildList {
                            if (wordsArr != null) {
                                for (wi in 0 until wordsArr.length()) {
                                    val wo = wordsArr.getJSONObject(wi)
                                    add(
                                        WordTimestamp(
                                            text = wo.optString("text", ""),
                                            startMs = wo.optLong("startMs", startMs),
                                            endMs = wo.optLong("endMs", endMs),
                                            speakerLabel = wo.optString("speakerLabel", "").takeIf { it.isNotBlank() }
                                        )
                                    )
                                }
                            }
                        }
                        add(
                            TranscriptSegment(
                                index = o.optInt("index", i),
                                startMs = startMs,
                                endMs = endMs,
                                originalText = o.optString("originalText", ""),
                                speakerLabel = o.optString("speakerLabel", "").takeIf { it.isNotBlank() },
                                burmeseText = o.optString("burmeseText", ""),
                                voiceAudioPath = o.optString("voiceAudioPath", "").takeIf { it.isNotBlank() },
                                measuredAudioDurationMs = o.optLong("measuredAudioDurationMs", 0L),
                                finalStartMs = o.optLong("finalStartMs", startMs),
                                finalEndMs = o.optLong("finalEndMs", endMs),
                                hasTimingConflict = o.optBoolean("hasTimingConflict", false),
                                timingConflictReason = o.optString("timingConflictReason", "").takeIf { it.isNotBlank() },
                                words = wordsList,
                                detectedLanguage = o.optString("detectedLanguage", "MYANMAR")
                                    .let { name -> runCatching { DetectedLanguage.valueOf(name) }.getOrDefault(DetectedLanguage.MYANMAR) },
                                providerUsed = o.optString("providerUsed", ""),
                                voiceIdUsed = o.optString("voiceIdUsed", ""),
                                speakerGender = o.optString("speakerGender", "")
                                    .takeIf { it.isNotBlank() }
                                    ?.let { runCatching { com.example.model.VoiceGender.valueOf(it) }.getOrNull() }
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }
    }
}
