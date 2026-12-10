package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
) {
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onUnauthenticated()
        return
    }
    // Single credential option per request for API 36 bottom-sheet responsiveness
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
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {},
) {
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        onAuthError("Google Sign-In configuration missing: default_web_client_id not found.")
        return
    }
    val activity = context as? Activity
    if (activity == null) {
        onAuthError("Unable to launch Google Sign-In from this screen context.")
        return
    }
    // Single credential option per request using GetSignInWithGoogleOption
    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type returned by Google Sign-In.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign-in failed. Please try again.")
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}

/**
 * Returns true when Firebase Auth's last sign-in is older than 4 minutes, meaning
 * sensitive operations like account deletion should re-authenticate first before wiping data.
 */
fun needsRecentReauthentication(): Boolean {
    val lastSignIn = Firebase.auth.currentUser?.metadata?.lastSignInTimestamp ?: return true
    return (System.currentTimeMillis() - lastSignIn) > 4L * 60L * 1000L
}

/**
 * Re-authenticates the active Firebase user with Google via Jetpack Credential Manager.
 */
suspend fun reauthenticateWithGoogle(
    context: Context,
    credentialManager: CredentialManager,
): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("No signed-in account found."))
    val clientId = try {
        context.getString(R.string.default_web_client_id)
    } catch (_: Exception) {
        return Result.failure(IllegalStateException("Google Sign-In configuration missing."))
    }
    val activity = context as? Activity
        ?: return Result.failure(IllegalStateException("Unable to verify Google identity from this screen."))

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    return try {
        val cred = credentialManager.getCredential(activity, request).credential
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            user.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Unexpected credential returned during verification."))
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w(TAG, "Re-authentication cancelled by user", e)
        Result.failure(e)
    } catch (e: Exception) {
        Log.e(TAG, "Google re-authentication failed", e)
        Result.failure(e)
    }
}

/**
 * Permanently deletes the current Firebase Authentication user, retrying with Google
 * re-authentication if Firebase requires a fresh login, and clears local Credential Manager state.
 */
suspend fun deleteCurrentFirebaseUser(
    context: Context,
    credentialManager: CredentialManager,
): Result<Unit> {
    val user = Firebase.auth.currentUser
        ?: return Result.failure(IllegalStateException("No signed-in account found."))

    return try {
        try {
            user.delete().await()
        } catch (recentErr: com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
            Log.i(TAG, "Recent login required for account deletion; prompting Google re-auth", recentErr)
            reauthenticateWithGoogle(context, credentialManager).getOrThrow()
            Firebase.auth.currentUser?.delete()?.await()
        }
        withContext(NonCancellable) {
            runCatching {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            }
            Firebase.auth.signOut()
        }
        Result.success(Unit)
    } catch (e: GetCredentialCancellationException) {
        Result.failure(e)
    } catch (e: Exception) {
        Log.e(TAG, "Failed deleting Firebase user account", e)
        Result.failure(e)
    }
}
