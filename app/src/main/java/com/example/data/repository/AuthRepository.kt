package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.core.SessionPreferences
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.auth.userProfileChangeRequest
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

class AuthRepository(
    private val sessionPreferences: SessionPreferences,
    private val auth: FirebaseAuth = Firebase.auth
) {
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    fun hasEmailPasswordLinked(): Boolean =
        auth.currentUser?.providerData?.any { it.providerId == EmailAuthProvider.PROVIDER_ID } == true

    fun observeAuthState(): Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun attemptSilentAutoSignIn(context: Context): Result<FirebaseUser?> {
        auth.currentUser?.let {
            sessionPreferences.setLastUserId(it.uid)
            return Result.success(it)
        }
        val clientId = runCatching { context.getString(R.string.default_web_client_id) }.getOrNull()
            ?: return Result.success(null)

        return try {
            val credentialManager = CredentialManager.create(context)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val result = credentialManager.getCredential(context, request)
            signInWithCredentialResult(result.credential)
        } catch (_: Exception) {
            Result.success(null)
        }
    }

    suspend fun signInWithGoogleInteractive(activity: Activity): Result<FirebaseUser> {
        val clientId = try {
            activity.getString(R.string.default_web_client_id)
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Google Sign-In configuration missing: default_web_client_id"))
        }

        val credentialManager = CredentialManager.create(activity)
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val result = credentialManager.getCredential(activity, request)
            val signInRes = signInWithCredentialResult(result.credential)
            val user = signInRes.getOrNull()
                ?: return Result.failure(signInRes.exceptionOrNull() ?: IllegalStateException("Google Sign-In failed"))
            Result.success(user)
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In cancelled or dismissed: ${e.message}", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            Result.failure(e)
        }
    }

    suspend fun signInWithEmail(email: String, password: String): Result<FirebaseUser> {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        return try {
            val credential = EmailAuthProvider.getCredential(cleanEmail, password)
            val authResult = auth.signInWithCredential(credential).await()
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Account unavailable after email sign-in."))
            sessionPreferences.setLastUserId(user.uid)
            Result.success(user)
        } catch (e: Exception) {
            Log.w(TAG, "Email sign-in failed: ${e.message}")
            Result.failure(IllegalStateException(mapFirebaseAuthError(e, "Email sign-in failed.")))
        }
    }

    suspend fun signUpWithEmail(
        displayName: String,
        email: String,
        password: String
    ): Result<FirebaseUser> {
        val cleanName = displayName.trim().take(80)
        val cleanEmail = email.trim().lowercase()
        if (cleanName.length < 2) {
            return Result.failure(IllegalArgumentException("Please enter your name (at least 2 characters)."))
        }
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        return try {
            // Save chosen name first because createUserWithEmailAndPassword triggers AuthStateListener
            // before updateProfile completes.
            sessionPreferences.savePendingDisplayName(cleanName)
            val authResult = auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Account creation did not return a user."))
            runCatching {
                user.updateProfile(
                    userProfileChangeRequest { this.displayName = cleanName }
                ).await()
                user.reload().await()
            }
            sessionPreferences.setLastUserId(user.uid)
            Result.success(user)
        } catch (e: Exception) {
            sessionPreferences.clearPendingDisplayName()
            Log.w(TAG, "Email sign-up failed: ${e.message}")
            Result.failure(IllegalStateException(mapFirebaseAuthError(e, "Account creation failed.")))
        }
    }

    suspend fun linkEmailPasswordToCurrentUser(email: String, password: String): Result<FirebaseUser> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Sign in first to link Email/Password."))
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        if (password.length < 6) {
            return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
        }
        return try {
            val credential = EmailAuthProvider.getCredential(cleanEmail, password)
            val result = user.linkWithCredential(credential).await()
            Result.success(result.user ?: user)
        } catch (e: Exception) {
            Log.w(TAG, "Email credential linking failed: ${e.message}")
            Result.failure(IllegalStateException(mapFirebaseAuthError(e, "Could not link Email/Password.")))
        }
    }

    private suspend fun signInWithCredentialResult(credential: androidx.credentials.Credential): Result<FirebaseUser> {
        return if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val authCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
            val authResult = auth.signInWithCredential(authCredential).await()
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Firebase user missing after credential sign-in"))
            sessionPreferences.setLastUserId(user.uid)
            Result.success(user)
        } else {
            Result.failure(IllegalStateException("Unexpected credential type"))
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim().lowercase()
        if (cleanEmail.isBlank() || !cleanEmail.contains("@")) {
            return Result.failure(IllegalArgumentException("Please enter a valid email address."))
        }
        return try {
            auth.sendPasswordResetEmail(cleanEmail).await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapFirebaseAuthError(e, "Could not send password reset email.")))
        }
    }

    private fun mapFirebaseAuthError(e: Exception, fallback: String): String {
        val code = (e as? FirebaseAuthException)?.errorCode.orEmpty()
        val msg = e.localizedMessage.orEmpty()
        return when {
            code == "ERROR_OPERATION_NOT_ALLOWED" ->
                "Email/Password login is not enabled on Firebase Console yet. Enable Authentication > Sign-in method > Email/Password in Firebase Console, or sign in with Google."
            code == "ERROR_INVALID_EMAIL" ->
                "Please enter a valid email address."
            code == "ERROR_USER_NOT_FOUND" ->
                "No YatriVoice account found with this email. Tap Sign up to create a new account."
            code in setOf("ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_LOGIN_CREDENTIALS") ||
                e is com.google.firebase.auth.FirebaseAuthInvalidCredentialsException ||
                msg.contains("incorrect, malformed or has expired", ignoreCase = true) ||
                msg.contains("INVALID_LOGIN_CREDENTIALS", ignoreCase = true) ->
                "Incorrect email or password, or this account uses Google Sign-In. Double-check your password, tap Forgot password?, or Continue with Google."
            code in setOf("ERROR_EMAIL_ALREADY_IN_USE", "ERROR_CREDENTIAL_ALREADY_IN_USE", "ERROR_ACCOUNT_EXISTS_WITH_DIFFERENT_CREDENTIAL") ->
                "An account already exists with this email. Sign in with Google or your existing password."
            code == "ERROR_WEAK_PASSWORD" ->
                "Password must be at least 6 characters."
            code == "ERROR_USER_DISABLED" ->
                "This account has been disabled."
            code == "ERROR_TOO_MANY_REQUESTS" ->
                "Too many attempts. Please wait a moment and try again."
            code.contains("RECAPTCHA", ignoreCase = true) || msg.contains("recaptcha", ignoreCase = true) ->
                "Security verification could not complete. Please check your internet connection or sign in with Google."
            code == "ERROR_NETWORK_REQUEST_FAILED" || msg.contains("network", ignoreCase = true) ->
                "Network error. Please check your internet connection and try again."
            else -> msg.ifBlank { fallback }
        }
    }

    suspend fun signOut(context: Context) {
        withContext(NonCancellable) {
            try {
                val credentialManager = CredentialManager.create(context)
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                sessionPreferences.clearSessionCache()
                auth.signOut()
            }
        }
    }

    suspend fun deleteAuthAccount(context: Context): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            user.delete().await()
            withContext(NonCancellable) {
                runCatching {
                    CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
                }
                sessionPreferences.clearSessionCache()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "AuthRepository"
    }
}
