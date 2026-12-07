package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.example.R
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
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

object GoogleAuthHelper {

    private const val TAG = "Auth"

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {},
        onLaunchLegacySignIn: (Intent) -> Unit = {}
    ) {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        val activity = context as? Activity
        if (activity == null) {
            onAuthError("Unable to launch sign-in from non-activity context.")
            return
        }

        scope.launch {
            // 1) Primary: Jetpack CredentialManager Sign in with Google bottom sheet (all accounts)
            try {
                val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInOption)
                    .build()
                val cred = credentialManager.getCredential(activity, request).credential
                if (handleGoogleCredential(cred, onAuthSuccess)) return@launch
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google Sign-In cancelled by user: ${e.message}")
                onAuthCancelled()
                return@launch
            } catch (e: GetCredentialException) {
                Log.w(TAG, "Primary GetSignInWithGoogleOption failed (${e.javaClass.simpleName}): ${e.message}")
            } catch (e: Exception) {
                Log.w(TAG, "Primary Sign-In unexpected error: ${e.message}")
            }

            // 2) Fallback A: CredentialManager GetGoogleIdOption with filterByAuthorizedAccounts=false
            //    Ensures ALL Google accounts on the device are displayed without auto-selecting one.
            try {
                val allAccountsOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(clientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(allAccountsOption)
                    .build()
                val cred = credentialManager.getCredential(activity, request).credential
                if (handleGoogleCredential(cred, onAuthSuccess)) return@launch
            } catch (e: GetCredentialCancellationException) {
                Log.w(TAG, "Google ID picker cancelled by user: ${e.message}")
                onAuthCancelled()
                return@launch
            } catch (e: Exception) {
                Log.w(TAG, "CredentialManager all-accounts fallback failed (${e.javaClass.simpleName}): ${e.message}")
            }

            // 3) Fallback B: Legacy Play Services GoogleSignIn native "Choose an account" picker
            //    Guarantees compatibility on Android 7.0-9 / MIUI devices where CredentialManager provider fails.
            try {
                val legacyIntent = prepareLegacySignInIntent(activity, clientId)
                onLaunchLegacySignIn(legacyIntent)
            } catch (e: Exception) {
                Log.e(TAG, "All Google Sign-In methods failed", e)
                onAuthError(
                    e.localizedMessage
                        ?: "Google Sign-In could not open on this device. Please ensure Google Play Services is enabled."
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    fun handleLegacySignInResult(
        data: Intent?,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: () -> Unit
    ) {
        scope.launch {
            try {
                @Suppress("DEPRECATION")
                val account = GoogleSignIn.getSignedInAccountFromIntent(data).await()
                val idToken = account.idToken
                if (idToken.isNullOrBlank()) {
                    onAuthError("Google account did not return an ID token. Verify SHA-1 & google-services.json.")
                    return@launch
                }
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                onAuthSuccess()
            } catch (e: ApiException) {
                if (
                    e.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED ||
                    e.statusCode == CommonStatusCodes.CANCELED
                ) {
                    onAuthCancelled()
                } else {
                    Log.e(TAG, "Legacy Google Sign-In failed with status=${e.statusCode}", e)
                    onAuthError("Google Sign-In failed (code ${e.statusCode}): ${e.localizedMessage ?: "Please check Google Play Services."}")
                }
            } catch (e: Exception) {
                Log.e(TAG, "Legacy Google Sign-In error", e)
                onAuthError(e.localizedMessage ?: "Google Sign-In failed")
            }
        }
    }

    private suspend fun handleGoogleCredential(
        cred: androidx.credentials.Credential,
        onAuthSuccess: () -> Unit
    ): Boolean {
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            onAuthSuccess()
            return true
        }
        return false
    }

    @Suppress("DEPRECATION")
    private suspend fun prepareLegacySignInIntent(activity: Activity, clientId: String): Intent {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(clientId)
            .requestEmail()
            .build()
        val client = GoogleSignIn.getClient(activity, gso)
        // Clear cached last account so the OS dialog ALWAYS shows all Google accounts on the phone.
        runCatching { client.signOut().await() }
        return client.signInIntent
    }

    @Suppress("DEPRECATION")
    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        appContext: Context? = null,
        onBeforeSignOut: suspend () -> Unit = {},
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    onBeforeSignOut()
                } catch (e: Exception) {
                    Log.w(TAG, "Pre-signout cleanup warning: ${e.message}")
                }
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                }
                if (appContext != null) {
                    runCatching {
                        val clientId = appContext.getString(R.string.default_web_client_id)
                        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                            .requestIdToken(clientId)
                            .requestEmail()
                            .build()
                        GoogleSignIn.getClient(appContext, gso).signOut().await()
                    }
                }
                Firebase.auth.signOut()
                onSignOutComplete()
            }
        }
    }
}
