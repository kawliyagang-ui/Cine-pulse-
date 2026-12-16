package com.scarlet.admin.ui.auth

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
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.OAuthProvider
import com.google.firebase.auth.auth
import com.scarlet.admin.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.security.MessageDigest

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun getAppSigningSha1(context: Context): String? = getAppSigningDigest(context, "SHA-1")

fun getAppSigningSha256(context: Context): String? = getAppSigningDigest(context, "SHA-256")

private fun getAppSigningDigest(context: Context, algorithm: String): String? {
    return try {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo
            if (signingInfo?.hasMultipleSigners() == true) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo?.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        }
        val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
        val digest = MessageDigest.getInstance(algorithm).digest(certBytes)
        digest.joinToString(":") { "%02X".format(it) }
    } catch (_: Exception) {
        null
    }
}

fun formatCredentialErrorMessage(error: Throwable, apkSha1: String? = null): String {
    val shaSuffix = apkSha1?.let { " (APK SHA-1: $it)" }.orEmpty()
    return when (error) {
        is NoCredentialException ->
            "No eligible Google account found for Credential Manager$shaSuffix. Try 'Sign in via Google Browser' below."
        is GetCredentialProviderConfigurationException ->
            "Google Credential Manager is unavailable or Play Services needs an update. Use 'Sign in via Google Browser' below."
        is GetCredentialUnsupportedException ->
            "Credential Manager sign-in is unsupported on this device. Use 'Sign in via Google Browser' below."
        is GetCredentialInterruptedException ->
            "Google Sign-In was interrupted. Please try again or use 'Sign in via Google Browser'."
        is GetCredentialException ->
            error.errorMessage?.toString()?.takeIf { it.isNotBlank() }?.let { "$it$shaSuffix" }
                ?: "Google Sign-In failed (${error.type})$shaSuffix. Try 'Sign in via Google Browser' below."
        is FirebaseAuthException ->
            "Firebase authentication error (${error.errorCode}): ${error.localizedMessage ?: "Sign-in rejected"}"
        else -> error.localizedMessage ?: "Administrator sign-in failed."
    }
}

fun checkPendingBrowserAuthResult(
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val pending = Firebase.auth.pendingAuthResult ?: return
    scope.launch {
        try {
            val result = pending.await()
            if (result.user != null) {
                onAuthSuccess()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("AdminAuth", "Pending browser OAuth result failed: ${e.message}", e)
            onAuthError(e.localizedMessage ?: "Browser Google Sign-In did not complete.")
        }
    }
}

fun attemptAdminAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        onUnauthenticated()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    if (clientId.isBlank()) {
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
                val authResult = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                if (authResult.user != null) {
                    onAuthSuccess()
                } else {
                    onUnauthenticated()
                }
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d("AdminAuth", "Silent auto sign-in skipped: ${e.message}")
            onUnauthenticated()
        }
    }
}

fun onAdminGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: (String) -> Unit = {}
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing (default_web_client_id).")
        return
    }
    if (clientId.isBlank()) {
        onAuthError("Google Sign-In client ID is empty.")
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
                val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                val authResult = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(googleCred.idToken, null)
                ).await()
                if (authResult.user != null) {
                    onAuthSuccess()
                } else {
                    onAuthError("Firebase sign-in returned an empty user session.")
                }
            } else {
                onAuthError("Unexpected credential type returned by Google Sign-In.")
            }
        } catch (e: GetCredentialCancellationException) {
            val sha1 = getAppSigningSha1(activity)
            val sha256 = getAppSigningSha256(activity)
            val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() }
            Log.w("AdminAuth", "Admin Sign-In cancelled (${detail ?: "no detail"}, SHA1=$sha1): ${e.message}", e)
            val message = buildString {
                append("Google One-Tap sign-in was cancelled")
                if (detail != null) append(" ($detail)")
                append(". Register this APK SHA-1 in Firebase Console under com.aistudio.scarletstream.admin.vqmrkz:")
                if (sha1 != null) append("\nAPK SHA-1: $sha1")
                if (sha256 != null) append("\nAPK SHA-256: $sha256")
            }
            onAuthCancelled(message)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("AdminAuth", "Admin Sign-In failed", e)
            onAuthError(formatCredentialErrorMessage(e, getAppSigningSha1(activity)))
        }
    }
}

fun onAdminBrowserGoogleSignInClicked(
    context: Context,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope
) {
    val activity = context.findActivity() ?: run {
        onAuthError("Unable to launch Google Browser Sign-In without an Activity context.")
        return
    }
    scope.launch {
        try {
            val pending = Firebase.auth.pendingAuthResult
            if (pending != null) {
                val pendingResult = pending.await()
                if (pendingResult.user != null) {
                    onAuthSuccess()
                    return@launch
                }
            }
            val provider = OAuthProvider.newBuilder("google.com")
                .addCustomParameter("prompt", "select_account")
                .build()
            val result = Firebase.auth.startActivityForSignInWithProvider(activity, provider).await()
            if (result.user != null) {
                onAuthSuccess()
            } else {
                onAuthError("Google Browser Sign-In returned an empty user session.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthUserCollisionException) {
            onAuthError(e.localizedMessage ?: "Account conflict while signing in with Google.")
        } catch (e: FirebaseAuthException) {
            val sha1 = getAppSigningSha1(activity)
            val sha256 = getAppSigningSha256(activity)
            Log.e("AdminAuth", "Browser Google Sign-In failed (${e.errorCode}, SHA1=$sha1)", e)
            val extra = if (e.errorCode == "ERROR_INVALID_CERT_HASH" && sha1 != null) {
                "\nRegister this APK SHA-1 in Firebase Console → com.aistudio.scarletstream.admin.vqmrkz:\nSHA-1: $sha1" +
                    (sha256?.let { "\nSHA-256: $it" } ?: "")
            } else {
                ""
            }
            onAuthError("Google Browser Sign-In failed (${e.errorCode}): ${e.localizedMessage ?: "Authentication error"}$extra")
        } catch (e: Exception) {
            Log.e("AdminAuth", "Browser Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Google Browser Sign-In cancelled or failed.")
        }
    }
}

fun adminSignOut(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w("AdminAuth", "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onComplete()
            }
        }
    }
}
