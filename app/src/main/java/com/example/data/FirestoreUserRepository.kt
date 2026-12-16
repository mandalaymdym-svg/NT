package com.example.data

import android.content.Context
import android.util.Log
import androidx.annotation.Keep
import com.example.R
import com.example.model.ApiSettings
import com.example.model.SubtitleFontFamily
import com.example.model.VideoAspectRatioOption
import com.example.model.VideoQualityOption
import com.example.model.VoiceGender
import com.example.network.RecapApiClient
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Throwable, operationType: OperationType, path: String?): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()

    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

@Keep
@IgnoreExtraProperties
data class FirestoreUserProfile(
    val uid: String = "",
    val email: String = "",
    val displayName: String? = null,
    val photoUrl: String? = null,
    val providerId: String = "google.com",
    val emailVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
    @ServerTimestamp val lastLoginAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreUserPreferences(
    val userId: String = "",
    val voiceGender: String = VoiceGender.FEMALE.name,
    val speakingSpeed: Double = 1.0,
    val voiceVolume: Double = 1.0,
    val subtitleEnabled: Boolean = true,
    val subtitleFont: String = SubtitleFontFamily.ZAWGYI_ONE.name,
    val subtitleSizeSp: Double = 22.0,
    val subtitleVerticalPosition: Double = 0.80,
    val videoAspectRatio: String = VideoAspectRatioOption.ORIGINAL.name,
    val videoQuality: String = VideoQualityOption.FHD_1080P.name,
    val watermarkName: String = "NT Recap",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreRecapProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectTitle: String = "",
    val videoDisplayName: String = "",
    val videoDurationMs: Long = 0L,
    val videoWidth: Long = 0L,
    val videoHeight: Long = 0L,
    val statusHeadline: String = "",
    val progressFraction: Double = 0.0,
    val stageStatus: String = "PAUSED",
    val aspectRatioName: String = VideoAspectRatioOption.ORIGINAL.name,
    val qualityName: String = VideoQualityOption.FHD_1080P.name,
    val voiceoverSummary: String = "",
    val timingConflictCount: Long = 0L,
    val validated: Boolean = false,
    val validationSummary: String? = null,
    val errorMessage: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class FirestoreUserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUid(expectedUserId: String): String {
        val currentUid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in before accessing Firestore.")
        check(currentUid == expectedUserId) { "Active Firebase UID mismatch; refusing cross-user operation." }
        return currentUid
    }

    suspend fun syncUserProfileOnSignIn(user: FirebaseUser): Result<Unit> {
        val uid = user.uid
        val docPath = "users/$uid"
        return try {
            requireUid(uid)
            val docRef = db.collection("users").document(uid)
            val existing = docRef.get().await()
            val providerId = user.providerData
                .firstOrNull { it.providerId != "firebase" }
                ?.providerId
                ?.take(64)
                ?: "google.com"
            val safeEmail = user.email.orEmpty().take(320)
            val safeName = user.displayName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val safePhoto = user.photoUrl?.toString()?.take(1024)?.takeIf { it.isNotEmpty() }

            if (!existing.exists()) {
                val createMap = linkedMapOf<String, Any?>(
                    "uid" to uid,
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "providerId" to providerId,
                    "emailVerified" to user.isEmailVerified,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastLoginAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(createMap).await()
            } else {
                val updateMap = linkedMapOf<String, Any?>(
                    "email" to safeEmail,
                    "displayName" to safeName,
                    "photoUrl" to safePhoto,
                    "providerId" to providerId,
                    "emailVerified" to user.isEmailVerified,
                    "updatedAt" to FieldValue.serverTimestamp(),
                    "lastLoginAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserPreferences(userId: String): Flow<FirestoreUserPreferences?> {
        val docPath = "users/$userId/preferences/app_settings"
        return db.collection("users").document(userId)
            .collection("preferences").document("app_settings")
            .snapshots()
            .map { snapshot ->
                if (!snapshot.exists()) null
                else snapshot.toObject(
                    FirestoreUserPreferences::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.GET, docPath)
                }
                throw error
            }
    }

    suspend fun saveUserPreferences(
        userId: String,
        settings: ApiSettings,
        watermarkName: String
    ): Result<Unit> {
        val docPath = "users/$userId/preferences/app_settings"
        return try {
            requireUid(userId)
            val docRef = db.collection("users").document(userId)
                .collection("preferences").document("app_settings")
            val existing = docRef.get().await()
            val cleanWatermark = watermarkName.trim().ifBlank { "NT Recap" }.take(60)
            val commonFields = linkedMapOf<String, Any>(
                "voiceGender" to settings.voiceGender.name,
                "speakingSpeed" to settings.speakingSpeed.coerceIn(0.75f, 1.35f).toDouble(),
                "voiceVolume" to settings.voiceVolume.coerceIn(0f, 1f).toDouble(),
                "subtitleEnabled" to settings.subtitleEnabled,
                "subtitleFont" to settings.subtitleFont.name,
                "subtitleSizeSp" to settings.subtitleSizeSp.coerceIn(14f, 36f).toDouble(),
                "subtitleVerticalPosition" to settings.subtitleVerticalPosition.coerceIn(0.08f, 0.92f).toDouble(),
                "videoAspectRatio" to settings.videoAspectRatio.name,
                "videoQuality" to settings.videoQuality.name,
                "watermarkName" to cleanWatermark,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!existing.exists()) {
                val createMap = linkedMapOf<String, Any>(
                    "userId" to userId,
                    "createdAt" to FieldValue.serverTimestamp()
                ).apply { putAll(commonFields) }
                docRef.set(createMap).await()
            } else {
                docRef.update(commonFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserProjects(userId: String): Flow<List<FirestoreRecapProject>> {
        val colPath = "users/$userId/projects"
        return db.collection("users").document(userId)
            .collection("projects")
            .orderBy("updatedAt", Query.Direction.DESCENDING)
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    FirestoreRecapProject::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val exceptionToLog = firestoreError ?: (error as? Exception)
                if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(exceptionToLog, OperationType.LIST, colPath)
                }
                throw error
            }
    }

    suspend fun upsertProjectMetadata(userId: String, job: RecapJobEntity): Result<Unit> {
        val safeDocId = job.jobId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "job_default" }
        val docPath = "users/$userId/projects/$safeDocId"
        return try {
            requireUid(userId)
            val docRef = db.collection("users").document(userId)
                .collection("projects").document(safeDocId)
            val existing = docRef.get().await()

            val stageStatus = when {
                job.isCompleted -> "COMPLETED"
                job.errorMessage != null -> "FAILED"
                job.isRunning -> "RUNNING"
                else -> "PAUSED"
            }
            val safeAspect = enumValues<VideoAspectRatioOption>()
                .firstOrNull { it.name == job.aspectRatioName }?.name ?: VideoAspectRatioOption.ORIGINAL.name
            val safeQuality = enumValues<VideoQualityOption>()
                .firstOrNull { it.name == job.qualityName }?.name ?: VideoQualityOption.FHD_1080P.name
            val safeTitle = job.projectTitle.ifBlank { job.videoDisplayName }.trim().ifBlank { "Untitled Recap" }.take(200)
            val safeDisplay = job.videoDisplayName.trim().ifBlank { "video.mp4" }.take(260)
            val safeValidationSummary = job.validationSummary.trim().take(400).takeIf { it.isNotEmpty() }
            val safeError = job.errorMessage?.let { RecapApiClient.redactSecrets(it) }?.trim()?.take(600)?.takeIf { it.isNotEmpty() }

            val mutableFields = linkedMapOf<String, Any?>(
                "projectTitle" to safeTitle,
                "statusHeadline" to job.statusHeadline.trim().take(300),
                "progressFraction" to job.progressFraction.coerceIn(0f, 1f).toDouble(),
                "stageStatus" to stageStatus,
                "aspectRatioName" to safeAspect,
                "qualityName" to safeQuality,
                "voiceoverSummary" to job.voiceoverSummary.trim().take(160),
                "timingConflictCount" to job.timingConflictCount.coerceIn(0, 10000).toLong(),
                "validated" to job.isValidated,
                "validationSummary" to safeValidationSummary,
                "errorMessage" to safeError,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            if (!existing.exists()) {
                val createMap = linkedMapOf<String, Any>(
                    "userId" to userId,
                    "videoDisplayName" to safeDisplay,
                    "videoDurationMs" to job.videoDurationMs.coerceIn(0L, 86_400_000L),
                    "videoWidth" to job.videoWidth.coerceIn(0, 16384).toLong(),
                    "videoHeight" to job.videoHeight.coerceIn(0, 16384).toLong(),
                    "createdAt" to FieldValue.serverTimestamp()
                ).apply {
                    mutableFields.forEach { (k, v) -> if (v != null) put(k, v) }
                }
                docRef.set(createMap).await()
            } else {
                docRef.update(mutableFields).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProjectMetadata(userId: String, jobId: String): Result<Unit> {
        val safeDocId = jobId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
        val docPath = "users/$userId/projects/$safeDocId"
        return try {
            requireUid(userId)
            require(safeDocId.isNotBlank()) { "Project ID cannot be blank" }
            db.collection("users").document(userId)
                .collection("projects").document(safeDocId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
