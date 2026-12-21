package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialCustomException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

private const val AUTH_TAG = "Auth"
private const val INSTANT_CANCEL_THRESHOLD_MS = 1_200L

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * Returns the installed APK's signing certificate digest (e.g. "SHA-1" or "SHA-256")
 * formatted as uppercase colon-separated hex to match Firebase Console.
 */
fun getAppSigningFingerprint(context: Context, algorithm: String = "SHA-1"): String? {
    return runCatching {
        val pm = context.packageManager
        val certBytes: ByteArray? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            val sig = if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners.firstOrNull()
            } else {
                signingInfo?.signingCertificateHistory?.firstOrNull()
                    ?: signingInfo?.apkContentsSigners?.firstOrNull()
            }
            sig?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()?.toByteArray()
        }
        val bytes = certBytes ?: return null
        MessageDigest.getInstance(algorithm)
            .digest(bytes)
            .joinToString(":") { "%02X".format(it) }
    }.getOrNull()
}

private fun buildFingerprintHint(context: Context): String {
    val pkg = context.packageName
    val sha1 = getAppSigningFingerprint(context, "SHA-1")
    return if (sha1 != null) {
        "Package: $pkg\nInstalled APK SHA-1: $sha1\nAdd this SHA-1 (and SHA-256) in Firebase Console → Project Settings → Your apps → Android, download the updated google-services.json, and rebuild."
    } else {
        "Package: $pkg\nVerify this APK's SHA-1 and SHA-256 fingerprints are registered in Firebase Console → Project Settings → Your apps → Android, download the updated google-services.json, and rebuild."
    }
}

suspend fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
): Boolean {
    if (Firebase.auth.currentUser != null) return true
    val activity = context.findActivity() ?: return false
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        return false
    }
    if (clientId.isEmpty()) return false
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    return try {
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            Firebase.auth.currentUser != null
        } else {
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        false
    }
}

private suspend fun exchangeGoogleCredential(
    credential: androidx.credentials.Credential,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
) {
    if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        val idToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
        Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        onAuthSuccess()
    } else {
        onAuthError("Received an unexpected credential type. Please pick a Google account.")
    }
}

/**
 * Interactive Google Sign-In via Jetpack Credential Manager.
 * Primary flow uses [GetSignInWithGoogleOption] (one option per request).
 * If Play Services rejects or closes the sheet instantly, retries once with
 * [GetGoogleIdOption] (filterByAuthorizedAccounts = false) as a separate request
 * for improved emulator/preview/APK compatibility.
 */
fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to open Google Sign-In because no active screen context was found.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        onAuthError("Google Sign-In is missing default_web_client_id in google-services.json. Re-download google-services.json from Firebase Console and rebuild.")
        return
    }
    if (clientId.isEmpty()) {
        onAuthError("Google Sign-In web client ID is empty. Download the latest google-services.json from Firebase Console and rebuild.")
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val primaryRequest = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        val startedAtMs = SystemClock.elapsedRealtime()
        try {
            val result = credentialManager.getCredential(activity, primaryRequest)
            exchangeGoogleCredential(result.credential, onAuthSuccess, onAuthError)
        } catch (e: CancellationException) {
            // Rethrow so coroutine cancellation on AuthScreen unmount never reports a failure.
            throw e
        } catch (e: GetCredentialCancellationException) {
            val elapsedMs = SystemClock.elapsedRealtime() - startedAtMs
            Log.w(AUTH_TAG, "Google Sign-In cancelled/dismissed after ${elapsedMs}ms: ${e.message}", e)
            if (elapsedMs < INSTANT_CANCEL_THRESHOLD_MS) {
                // On some emulators/preview builds and certain Android 14–16 devices, the primary
                // button sheet closes immediately while the bottom-sheet Google ID option works.
                tryGoogleIdFallback(
                    activity = activity,
                    context = context,
                    credentialManager = credentialManager,
                    clientId = clientId,
                    onAuthSuccess = onAuthSuccess,
                    onAuthError = onAuthError,
                    onAuthCancelled = onAuthCancelled,
                    triggerReason = "instant_cancel",
                )
            } else {
                // User dismissed the picker themselves; reset loading state quietly.
                onAuthCancelled()
            }
        } catch (e: NoCredentialException) {
            Log.w(AUTH_TAG, "No credential from primary option; trying GetGoogleIdOption fallback: ${e.message}", e)
            tryGoogleIdFallback(
                activity = activity,
                context = context,
                credentialManager = credentialManager,
                clientId = clientId,
                onAuthSuccess = onAuthSuccess,
                onAuthError = onAuthError,
                onAuthCancelled = onAuthCancelled,
                triggerReason = "no_credential",
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            Log.e(AUTH_TAG, "Credential provider configuration error", e)
            onAuthError(
                "Google Play Services Credential Manager is unavailable or outdated on this device. Update Google Play Services and try again.\n\n${buildFingerprintHint(context)}"
            )
        } catch (e: GetCredentialUnsupportedException) {
            Log.e(AUTH_TAG, "Credential Manager unsupported on device", e)
            onAuthError(
                "This device or emulator does not support Google Credential Manager. Sign in on a device with updated Google Play Services."
            )
        } catch (e: GetCredentialCustomException) {
            Log.e(AUTH_TAG, "Custom Credential Manager error: ${e.type} - ${e.errorMessage}", e)
            onAuthError(mapCredentialExceptionMessage(context, e))
        } catch (e: GetCredentialException) {
            Log.e(AUTH_TAG, "Credential Manager error: ${e.type} - ${e.errorMessage}", e)
            onAuthError(mapCredentialExceptionMessage(context, e))
        } catch (e: FirebaseNetworkException) {
            Log.e(AUTH_TAG, "Firebase network error during sign-in", e)
            onAuthError("No internet connection. Check Wi-Fi or mobile data and try again.")
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.e(AUTH_TAG, "Invalid Google credential for Firebase Auth", e)
            onAuthError("Google sign-in token was rejected by Firebase Auth. Ensure Google Sign-In is enabled in Firebase Console → Authentication → Sign-in method.")
        } catch (e: FirebaseAuthException) {
            Log.e(AUTH_TAG, "Firebase Auth error (${e.errorCode})", e)
            onAuthError(mapFirebaseAuthException(e))
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign-in failed. Check your internet connection and Firebase SHA-1 setup.")
        }
    }
}

private suspend fun tryGoogleIdFallback(
    activity: Activity,
    context: Context,
    credentialManager: CredentialManager,
    clientId: String,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit,
    triggerReason: String,
) {
    val fallbackOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(false)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(false)
        .build()
    val fallbackRequest = GetCredentialRequest.Builder()
        .addCredentialOption(fallbackOption)
        .build()

    val fallbackStartMs = SystemClock.elapsedRealtime()
    try {
        val result = credentialManager.getCredential(activity, fallbackRequest)
        exchangeGoogleCredential(result.credential, onAuthSuccess, onAuthError)
    } catch (e: CancellationException) {
        throw e
    } catch (e: GetCredentialCancellationException) {
        val elapsedMs = SystemClock.elapsedRealtime() - fallbackStartMs
        Log.w(AUTH_TAG, "Fallback Google Sign-In cancelled after ${elapsedMs}ms (reason=$triggerReason): ${e.message}", e)
        if (elapsedMs < INSTANT_CANCEL_THRESHOLD_MS) {
            onAuthError(
                "Google Sign-In picker closed immediately.\n\n${buildFingerprintHint(context)}"
            )
        } else {
            onAuthCancelled()
        }
    } catch (e: NoCredentialException) {
        Log.w(AUTH_TAG, "No Google account available in fallback: ${e.message}", e)
        onAuthError(
            "No Google account is available on this device. Add a Google account in Android Settings → Accounts, then tap Sign in with Google again."
        )
    } catch (e: GetCredentialException) {
        Log.e(AUTH_TAG, "Fallback Credential Manager error: ${e.type} - ${e.errorMessage}", e)
        onAuthError(mapCredentialExceptionMessage(context, e))
    } catch (e: FirebaseNetworkException) {
        onAuthError("No internet connection. Check Wi-Fi or mobile data and try again.")
    } catch (e: FirebaseAuthException) {
        onAuthError(mapFirebaseAuthException(e))
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Fallback Google Sign-In failed", e)
        onAuthError(
            "Google Sign-In could not complete (${e.localizedMessage ?: "unknown error"}).\n\n${buildFingerprintHint(context)}"
        )
    }
}

private fun mapCredentialExceptionMessage(context: Context, e: GetCredentialException): String {
    val detail = "${e.type} ${e.errorMessage?.toString().orEmpty()}"
    return when {
        detail.contains("DEVELOPER_ERROR", ignoreCase = true) ||
            detail.contains("10:", ignoreCase = false) ||
            detail.contains("12500", ignoreCase = false) ->
            "Firebase rejected this APK's signature or OAuth setup (DEVELOPER_ERROR).\n\n${buildFingerprintHint(context)}"
        detail.contains("16:", ignoreCase = false) ||
            detail.contains("REAUTH_REQUIRED", ignoreCase = true) ||
            detail.contains("Cannot find a matching credential", ignoreCase = true) ->
            "Google account picker could not verify this app.\n\n${buildFingerprintHint(context)}"
        detail.contains("network", ignoreCase = true) || detail.contains("7:", ignoreCase = false) ->
            "No internet connection. Check Wi-Fi or mobile data and try again."
        else -> {
            val clean = e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: e.localizedMessage ?: "Unknown error"
            "Google Sign-In failed: $clean\n\n${buildFingerprintHint(context)}"
        }
    }
}

private fun mapFirebaseAuthException(e: FirebaseAuthException): String {
    return when (e.errorCode) {
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Google Sign-In is disabled in Firebase Console. Enable Google under Authentication → Sign-in method."
        "ERROR_USER_DISABLED" ->
            "This Google account has been disabled in Firebase Authentication."
        "ERROR_INVALID_CREDENTIAL" ->
            "Google credential expired or did not match this Firebase project. Try signing in again."
        else -> e.localizedMessage ?: "Firebase Authentication failed (${e.errorCode})."
    }
}

fun signOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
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
