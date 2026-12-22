package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "Auth"

/** Unwrap ContextWrapper (e.g., Compose ContextThemeWrapper) to host Activity safely. */
tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Return true if FirebaseApp is initialized (or can be initialized from google-services.json). */
fun isFirebaseConfigured(context: Context): Boolean = runCatching {
    if (FirebaseApp.getApps(context).isNotEmpty()) return@runCatching true
    FirebaseApp.initializeApp(context) != null
}.getOrDefault(false)

/** Compute the running APK's signing certificate SHA-1 (colon-separated uppercase hex) for diagnostics. */
@Suppress("DEPRECATION")
fun getAppSigningSha1(context: Context): String? = runCatching {
    val pm = context.packageManager
    val sigBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signingInfo = info.signingInfo ?: return@runCatching null
        val signers = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }
        signers?.firstOrNull()?.toByteArray()
    } else {
        val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        info.signatures?.firstOrNull()?.toByteArray()
    } ?: return@runCatching null
    val digest = java.security.MessageDigest.getInstance("SHA-1").digest(sigBytes)
    digest.joinToString(":") { "%02X".format(it) }
}.getOrNull()

/** Look up Google Services generated default_web_client_id without failing compile if google-services.json is omitted in CI. */
private fun resolveDefaultWebClientId(context: Context): String? {
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    if (resId == 0) return null
    return try {
        context.getString(resId).trim().takeIf { it.isNotEmpty() }
    } catch (_: Exception) {
        null
    }
}

/** Reactive Flow over FirebaseAuth's current user state. */
fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

/** Silent startup auto sign-in using GetGoogleIdOption (one option per request). */
fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    Firebase.auth.currentUser?.let {
        onAuthSuccess(it)
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val result = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                    .await()
                val user = result.user
                if (user != null) onAuthSuccess(user) else onUnauthenticated()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

/** Interactive Google Sign-In / Sign-Up using GetSignInWithGoogleOption (one option per request). */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Activity Context မတွေ့ရှိပါ။ ကျေးဇူးပြု၍ ထပ်မံကြိုးစားပါ။")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        val sha1 = getAppSigningSha1(context)?.let { "\nSHA-1: $it" }.orEmpty()
        onAuthError("ဒီ APK ထဲမှာ Google Sign-In config (google-services.json / default_web_client_id) မပါဝင်သေးပါ။$sha1")
        return
    }
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()
    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val result = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                    .await()
                val user = result.user
                if (user != null) {
                    onAuthSuccess(user)
                } else {
                    onAuthError("Google အကောင့် ဝင်ရောက်၍ မရပါ။")
                }
            } else {
                onAuthError("မမှန်ကန်သော Google Credential အမျိုးအစား ဖြစ်နေပါသည်။")
            }
        } catch (e: GetCredentialCancellationException) {
            val raw = listOfNotNull(e.errorMessage?.toString(), e.message)
                .joinToString(" ")
                .trim()
            Log.w(AUTH_TAG, "Google Sign-In flow cancelled or dismissed: $raw", e)
            val looksLikeError = listOf("28444", "reauth", "developer", "failed", "error", "denied", "config", "16", "10")
                .any { raw.contains(it, ignoreCase = true) }
            if (looksLikeError) {
                val sha1 = getAppSigningSha1(context)?.let { "\nSHA-1: $it" }.orEmpty()
                onAuthError("Google Sign-In ပယ်ဖျက်ခံရပါသည် (စနစ်/SHA-1 ပြဿနာ ဖြစ်နိုင်ပါသည်)။\n$raw$sha1")
            } else {
                onAuthCancelled()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            val raw = e.localizedMessage.orEmpty().trim()
            val sha1 = getAppSigningSha1(context)?.let { "\nSHA-1: $it" }.orEmpty()
            val detail = when {
                raw.contains("28444") || raw.contains("DEVELOPER_ERROR", ignoreCase = true) ||
                    raw.contains("Developer console", ignoreCase = true) ||
                    raw.contains("10:", ignoreCase = true) ||
                    raw.contains("16", ignoreCase = true) ||
                    raw.contains("reauth", ignoreCase = true) ->
                    "APK Signing SHA-1 နဲ့ Firebase/Google Cloud အချက်အလက် မကိုက်ညီပါ။\n$raw$sha1"
                e is NoCredentialException ->
                    "ဒီဖုန်းမှာ Google (Gmail) အကောင့် မရှိသေးပါ (သို့) Google Play Services ကို Update လုပ်ပေးပါ။\n$raw$sha1"
                else ->
                    "${raw.ifBlank { "Google အကောင့် ဝင်ရောက်၍ မရပါ (${e::class.java.simpleName})။" }}$sha1"
            }
            onAuthError(detail)
        }
    }
}

/** Clear Credential Manager state and sign out safely inside NonCancellable. */
fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

/**
 * Generates a deterministic, human-friendly 8-digit numeric User ID (e.g., "48291037")
 * for display in the User tab while keeping the full Firebase UID internally for security.
 */
fun formatShortUserId(uid: String): String {
    val clean = uid.trim()
    if (clean.isEmpty()) return "-"
    val digest = java.security.MessageDigest.getInstance("SHA-256")
        .digest(clean.toByteArray(Charsets.UTF_8))
    var value = 0L
    for (i in 0 until 8) {
        value = (value shl 8) or (digest[i].toLong() and 0xFFL)
    }
    val positive = if (value == Long.MIN_VALUE) 0L else kotlin.math.abs(value)
    val eightDigit = 10_000_000L + (positive % 90_000_000L)
    return eightDigit.toString()
}
