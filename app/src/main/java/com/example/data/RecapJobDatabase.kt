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
import com.example.model.PipelineStepStatus
import com.example.model.PipelineStepType
import com.example.model.PipelineStepUi
import com.example.model.ThumbnailFrameCandidate
import com.example.model.TranscriptSegment
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject

@Entity(tableName = "recap_jobs")
data class RecapJobEntity(
    @PrimaryKey val jobId: String,
    val videoUriString: String,
    val videoDisplayName: String,
    val videoDurationMs: Long,
    val videoWidth: Int,
    val videoHeight: Int,
    val videoRotation: Int,
    val currentStageOrdinal: Int = 0,
    val completedStagesMask: Int = 0,
    val progressFraction: Float = 0f,
    val statusHeadline: String = "Ready",
    val isRunning: Boolean = false,
    val isCompleted: Boolean = false,
    val errorMessage: String? = null,
    val extractedWavPath: String? = null,
    val segmentsJson: String = "[]",
    val thumbnailHeadline: String = "",
    val tiktokCaption: String = "",
    val hashtagsJson: String = "[]",
    val candidateFramesJson: String = "[]",
    val selectedFrameIndex: Int = 0,
    val outputVideoPath: String? = null,
    val outputFileSizeBytes: Long = 0L,
    val outputDurationMs: Long = 0L,
    val outputThumbnailPath: String? = null,
    val voiceoverSummary: String = "",
    val overlaySnapshotJson: String = "{}",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Dao
interface RecapJobDao {
    @Query("SELECT * FROM recap_jobs ORDER BY updatedAtMs DESC LIMIT 1")
    fun observeLatestJob(): Flow<RecapJobEntity?>

    @Query("SELECT * FROM recap_jobs WHERE jobId = :jobId LIMIT 1")
    suspend fun getJobById(jobId: String): RecapJobEntity?

    @Query("SELECT * FROM recap_jobs ORDER BY updatedAtMs DESC LIMIT 1")
    suspend fun getLatestJob(): RecapJobEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertJob(job: RecapJobEntity)

    @Query("DELETE FROM recap_jobs WHERE updatedAtMs < :cutoffMs AND isRunning = 0")
    suspend fun deleteExpiredJobs(cutoffMs: Long)
}

@Database(entities = [RecapJobEntity::class], version = 1, exportSchema = false)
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
                    "naunttoe_studio_jobs.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}

class RecapJobRepository(private val dao: RecapJobDao) {
    val latestJobFlow: Flow<RecapJobEntity?> = dao.observeLatestJob()

    suspend fun getLatestJob(): RecapJobEntity? = dao.getLatestJob()

    suspend fun getJobById(jobId: String): RecapJobEntity? = dao.getJobById(jobId)

    suspend fun saveJob(job: RecapJobEntity) = dao.upsertJob(job.copy(updatedAtMs = System.currentTimeMillis()))

    suspend fun cleanupOldJobs(retentionHours: Long = 72L) {
        val cutoff = System.currentTimeMillis() - retentionHours * 3600_000L
        dao.deleteExpiredJobs(cutoff)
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
                    PipelineStepStatus.COMPLETED -> "Completed"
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
                    put("detectedLanguage", s.detectedLanguage.name)
                    put("providerUsed", s.providerUsed)
                    put("voiceIdUsed", s.voiceIdUsed)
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
                        add(
                            TranscriptSegment(
                                index = o.optInt("index", i),
                                startMs = o.optLong("startMs", 0L),
                                endMs = o.optLong("endMs", 1000L),
                                originalText = o.optString("originalText", ""),
                                speakerLabel = o.optString("speakerLabel", "").takeIf { it.isNotBlank() },
                                burmeseText = o.optString("burmeseText", ""),
                                voiceAudioPath = o.optString("voiceAudioPath", "").takeIf { it.isNotBlank() },
                                measuredAudioDurationMs = o.optLong("measuredAudioDurationMs", 0L),
                                detectedLanguage = o.optString("detectedLanguage", "MYANMAR")
                                    .let { name -> runCatching { DetectedLanguage.valueOf(name) }.getOrDefault(DetectedLanguage.MYANMAR) },
                                providerUsed = o.optString("providerUsed", ""),
                                voiceIdUsed = o.optString("voiceIdUsed", "")
                            )
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

        fun encodeHashtags(tags: List<String>): String = JSONArray(tags).toString()

        fun decodeHashtags(jsonStr: String): List<String> = runCatching {
            val arr = JSONArray(jsonStr)
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())

        fun encodeCandidates(list: List<ThumbnailFrameCandidate>): String {
            val arr = JSONArray()
            list.forEach { c ->
                arr.put(JSONObject().apply {
                    put("index", c.index)
                    put("timestampMs", c.timestampMs)
                    put("frameImagePath", c.frameImagePath)
                })
            }
            return arr.toString()
        }

        fun decodeCandidates(jsonStr: String): List<ThumbnailFrameCandidate> = runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        ThumbnailFrameCandidate(
                            index = o.optInt("index", i),
                            timestampMs = o.optLong("timestampMs", 0L),
                            frameImagePath = o.optString("frameImagePath", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
