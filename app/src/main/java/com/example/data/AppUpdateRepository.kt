package com.example.data

import android.content.Context
import android.net.Uri
import androidx.annotation.Keep
import com.example.BuildConfig
import com.example.R
import com.example.auth.OperationType
import com.example.auth.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class AppReleaseConfig(
    val latestVersionCode: Int = 1,
    val minSupportedVersionCode: Int = 1,
    val latestVersionName: String = "",
    val message: String = "",
    val downloadUrl: String = "",
    val forceUpdate: Boolean = false
)

enum class AppUpdateRequirement {
    NONE,
    OPTIONAL,
    REQUIRED
}

data class AppUpdateStatus(
    val requirement: AppUpdateRequirement = AppUpdateRequirement.NONE,
    val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    val currentVersionName: String = BuildConfig.VERSION_NAME,
    val latestVersionCode: Int = BuildConfig.VERSION_CODE,
    val latestVersionName: String = BuildConfig.VERSION_NAME,
    val message: String = "",
    val downloadUrl: String = ""
) {
    companion object {
        const val DEFAULT_REQUIRED_MESSAGE =
            "Update လုပ်ရန် လိုအပ်နေပါသည်။ ပိုမိုကောင်းမွန်သော လုပ်ဆောင်ချက်အသစ်များနှင့် အဆင်ပြေစွာ ဆက်လက်အသုံးပြုရန် Version အသစ်သို့ Update ပြုလုပ်ပေးပါ။"
        const val DEFAULT_OPTIONAL_MESSAGE =
            "Version အသစ် ရရှိနိုင်ပါပြီ။ လုပ်ဆောင်ချက်အသစ်များ အသုံးပြုရန် Update ပြုလုပ်နိုင်ပါသည်။"

        fun evaluate(
            config: AppReleaseConfig?,
            currentVersionCode: Int = BuildConfig.VERSION_CODE,
            currentVersionName: String = BuildConfig.VERSION_NAME
        ): AppUpdateStatus {
            if (config == null) {
                return AppUpdateStatus(
                    requirement = AppUpdateRequirement.NONE,
                    currentVersionCode = currentVersionCode,
                    currentVersionName = currentVersionName,
                    latestVersionCode = currentVersionCode,
                    latestVersionName = currentVersionName
                )
            }
            val safeLatestCode = maxOf(config.latestVersionCode, config.minSupportedVersionCode, 1)
            val safeLatestName = config.latestVersionName.trim().ifBlank { "$safeLatestCode" }
            val safeUrl = sanitizeDownloadUrl(config.downloadUrl)
            val requirement = when {
                currentVersionCode < config.minSupportedVersionCode -> AppUpdateRequirement.REQUIRED
                config.forceUpdate && currentVersionCode < safeLatestCode -> AppUpdateRequirement.REQUIRED
                currentVersionCode < safeLatestCode -> AppUpdateRequirement.OPTIONAL
                else -> AppUpdateRequirement.NONE
            }
            val safeMessage = config.message.trim().take(500).ifBlank {
                if (requirement == AppUpdateRequirement.REQUIRED) DEFAULT_REQUIRED_MESSAGE
                else DEFAULT_OPTIONAL_MESSAGE
            }
            return AppUpdateStatus(
                requirement = requirement,
                currentVersionCode = currentVersionCode,
                currentVersionName = currentVersionName,
                latestVersionCode = safeLatestCode,
                latestVersionName = safeLatestName,
                message = safeMessage,
                downloadUrl = safeUrl
            )
        }

        /** Allows only safe https:// links from remote release config. */
        fun sanitizeDownloadUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim().take(500)
            if (trimmed.isEmpty()) return ""
            if (!trimmed.startsWith("https://", ignoreCase = true)) return ""
            val host = runCatching { java.net.URI(trimmed).host }.getOrNull()
            return if (!host.isNullOrBlank()) trimmed else ""
        }
    }
}

class AppUpdateRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun parseConfig(data: Map<String, Any>?): AppReleaseConfig? {
        if (data == null) return null
        val latestCode = (data["latestVersionCode"] as? Number)?.toInt() ?: 1
        val minCode = (data["minSupportedVersionCode"] as? Number)?.toInt() ?: 1
        val latestName = (data["latestVersionName"] as? String).orEmpty().trim().take(32)
        val message = (data["message"] as? String).orEmpty().trim().take(500)
        val downloadUrl = (data["downloadUrl"] as? String).orEmpty().trim().take(500)
        val forceUpdate = (data["forceUpdate"] as? Boolean) ?: false
        return AppReleaseConfig(
            latestVersionCode = latestCode,
            minSupportedVersionCode = minCode,
            latestVersionName = latestName,
            message = message,
            downloadUrl = downloadUrl,
            forceUpdate = forceUpdate
        )
    }

    /** Real-time listener on /app_config/release so old builds detect updates immediately. */
    fun observeUpdateStatus(
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): Flow<AppUpdateStatus> = flow {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            emit(AppUpdateStatus(currentVersionCode = currentVersionCode, currentVersionName = currentVersionName))
            return@flow
        }
        val path = "app_config/release"
        emitAll(
            db.collection("app_config").document("release")
                .snapshots()
                .map { snapshot ->
                    val cfg = if (snapshot.exists()) parseConfig(snapshot.data) else null
                    AppUpdateStatus.evaluate(
                        config = cfg,
                        currentVersionCode = currentVersionCode,
                        currentVersionName = currentVersionName
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    // Fail open so transient offline states never falsely lock out legitimate users
                    emit(
                        AppUpdateStatus(
                            requirement = AppUpdateRequirement.NONE,
                            currentVersionCode = currentVersionCode,
                            currentVersionName = currentVersionName
                        )
                    )
                }
        )
    }

    /** One-shot fresh check triggered by the user from the update dialog or Settings. */
    suspend fun checkOnce(
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        currentVersionName: String = BuildConfig.VERSION_NAME
    ): Result<AppUpdateStatus> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not signed in"))
        val path = "app_config/release"
        return try {
            val snap = db.collection("app_config").document("release").get().await()
            val cfg = if (snap.exists()) parseConfig(snap.data) else null
            Result.success(
                AppUpdateStatus.evaluate(
                    config = cfg,
                    currentVersionCode = currentVersionCode,
                    currentVersionName = currentVersionName
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == uid) {
                handleFirestoreError(e, OperationType.GET, path)
            }
            Result.failure(e)
        }
    }
}
