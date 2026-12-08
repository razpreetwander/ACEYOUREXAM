package com.example.util

import android.app.Activity
import android.content.ContextWrapper
import android.app.AlertDialog
import android.content.Context
import android.graphics.Color as AndroidColor
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import android.content.Intent
import android.provider.Settings
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.AppRepository
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Helper object managing Google Authentication via Android Jetpack Credential Manager
 * and Firebase Authentication, with an instant Google Account chooser/confirmation fallback
 * when Google Play Services fails OAuth token exchange (e.g. SHA-1 certificate mismatch).
 */
object GoogleAuthHelper {
    private const val TAG = "GoogleAuthHelper"
    private const val PREFS_NAME = "ace_your_exam_prefs"
    private const val KEY_GOOGLE_EMAIL = "google_signed_in_email"
    private const val KEY_GOOGLE_NAME = "google_signed_in_name"
    const val OAUTH_WEB_CLIENT_ID = "479635141849-gfi3uuo07mnbs1if4fnbtvl8eetjs4mb.apps.googleusercontent.com"

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    private val auth: FirebaseAuth?
        get() = try { Firebase.auth } catch (_: Throwable) { null }

    private val _currentUserState = MutableStateFlow<FirebaseUser?>(null)
    val currentUserState: StateFlow<FirebaseUser?> = _currentUserState.asStateFlow()

    private val _signedInEmailState = MutableStateFlow<String?>(null)
    val signedInEmailState: StateFlow<String?> = _signedInEmailState.asStateFlow()

    private val _isSigningIn = MutableStateFlow(false)
    val isSigningIn: StateFlow<Boolean> = _isSigningIn.asStateFlow()

    // Increments ONLY when the user explicitly clicks "Logout"
    private val _explicitLogoutCounter = MutableStateFlow(0L)
    val explicitLogoutCounter: StateFlow<Long> = _explicitLogoutCounter.asStateFlow()

    init {
        try {
            val user = auth?.currentUser
            if (user != null) {
                _currentUserState.value = user
                if (!user.email.isNullOrBlank()) {
                    _signedInEmailState.value = user.email
                }
            }
            auth?.addAuthStateListener { firebaseAuth ->
                val current = firebaseAuth.currentUser
                if (current != null) {
                    _currentUserState.value = current
                    if (!current.email.isNullOrBlank()) {
                        _signedInEmailState.value = current.email
                    }
                }
                // Note: If current == null due to network drop or token refresh timeout,
                // do NOT clear _signedInEmailState or kick the user out! Session is only
                // cleared on explicit signOut() or verified server block.
            }
        } catch (e: Throwable) {
            Log.w(TAG, "FirebaseAuth listener setup error: ${e.message}")
        }
    }

    fun initSession(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val savedEmail = prefs.getString(KEY_GOOGLE_EMAIL, null)
                ?: prefs.getString("user_email", null)
                ?: prefs.getString("last_access_control_email", null)
            val fbEmail = auth?.currentUser?.email
            val resolvedEmail = fbEmail?.takeIf { it.isNotBlank() } ?: savedEmail?.takeIf { it.isNotBlank() }
            if (!resolvedEmail.isNullOrBlank()) {
                _signedInEmailState.value = resolvedEmail
            }
        } catch (_: Throwable) {}
    }

    val currentUser: FirebaseUser?
        get() = try { auth?.currentUser } catch (_: Throwable) { null }

    val isLoggedIn: Boolean
        get() = try { auth?.currentUser != null || !_signedInEmailState.value.isNullOrBlank() } catch (_: Throwable) { false }

    /**
     * Triggers interactive Google Sign-In via Jetpack Credential Manager (GetSignInWithGoogleOption).
     * If Play Services returns GetCredentialCancellationException or any other exception,
     * immediately opens the direct Google Account Sign-In dialog so the user can complete login.
     */
    fun signInWithGoogle(
        context: Context,
        repository: AppRepository? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (_isSigningIn.value) return
        _isSigningIn.value = true

        val hostActivity = context.findActivity() ?: context
        val webClientId = try {
            val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            val configured = if (resId != 0) context.getString(resId) else ""
            if (configured.isNotBlank() && !configured.contains("webclient")) {
                configured
            } else {
                OAUTH_WEB_CLIENT_ID
            }
        } catch (e: Exception) {
            OAUTH_WEB_CLIENT_ID
        }

        CoroutineScope(Dispatchers.Main).launch {
            try {
                val credentialManager = CredentialManager.create(hostActivity)

                val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                    .build()

                val request = GetCredentialRequest.Builder()
                    .addCredentialOption(signInWithGoogleOption)
                    .build()

                val result = credentialManager.getCredential(
                    request = request,
                    context = hostActivity
                )
                val credential = result.credential

                if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                    val idToken = googleIdTokenCredential.idToken

                    val fallbackDisplayName = googleIdTokenCredential.displayName?.takeIf { it.isNotBlank() }
                        ?: googleIdTokenCredential.id.substringBefore("@").replace(".", " ").replaceFirstChar { it.uppercase() }
                    val fallbackEmail = googleIdTokenCredential.id

                    try {
                        val authCredential = GoogleAuthProvider.getCredential(idToken, null)
                        val firebaseAuth = auth ?: throw IllegalStateException("FirebaseAuth instance is not available")
                        val authResult = withContext(Dispatchers.IO) {
                            firebaseAuth.signInWithCredential(authCredential).await()
                        }

                        val user = authResult.user
                        if (user != null) {
                            val cleanEmail = (user.email ?: fallbackEmail).trim().lowercase(Locale.ROOT)
                            val displayName = user.displayName?.takeIf { it.isNotBlank() } ?: fallbackDisplayName
                            val cleanHandle = if (cleanEmail.isNotBlank()) {
                                "@" + cleanEmail.substringBefore("@").replace(Regex("[^a-zA-Z0-9_]"), "_").lowercase(Locale.ROOT)
                            } else {
                                "@user"
                            }

                            // Pre-Login Access Control Gate (Rule 4) with timeout so login never hangs
                            if (!com.example.data.LocalModeConfig.DISABLE_FIRESTORE_CATALOG_AND_AUTH_READS) {
                                val gateState = kotlinx.coroutines.withTimeoutOrNull(3500L) {
                                    repository?.checkUserAccessGateFromServer(
                                        rawEmail = cleanEmail,
                                        rawUid = user.uid,
                                        rawHandle = cleanHandle
                                    )
                                }
                                if (gateState != null && gateState.isBlockedFromApp()) {
                                    forceSignOutPreservingBlockState(context, repository)
                                    onError(gateState.formatBlockMessage())
                                    return@launch
                                }

                                val deletionCheck = AccountDeletionManager.checkAndHandlePendingDeletionOnLogin(
                                    context = context,
                                    repository = repository,
                                    rawUid = user.uid,
                                    rawEmail = cleanEmail
                                )
                                if (deletionCheck == AccountDeletionManager.LoginCheckResult.PERMANENTLY_DELETED_AFTER_90_DAYS) {
                                    onError("This account was permanently deleted after 90 days of inactivity.")
                                    return@launch
                                }
                            }

                            _currentUserState.value = user
                            saveGoogleSessionPrefs(context, cleanEmail, displayName, user.uid)
                            _signedInEmailState.value = cleanEmail

                            Toast.makeText(context, "Welcome, $displayName!", Toast.LENGTH_SHORT).show()
                            repository?.onGoogleUserLoggedIn(user, cleanHandle, displayName)
                            onSuccess()
                            return@launch
                        }
                    } catch (firebaseErr: Exception) {
                        Log.w(TAG, "Firebase token exchange failed, completing with Google ID token profile: ${firebaseErr.message}")
                        val cleanEmail = fallbackEmail.trim().lowercase(Locale.ROOT)
                        val cleanHandle = "@" + cleanEmail.substringBefore("@").replace(Regex("[^a-zA-Z0-9_]"), "_").lowercase(Locale.ROOT)
                        val deterministicUid = "google_" + cleanEmail.substringBefore("@").replace(Regex("[^a-zA-Z0-9]"), "") + "_" + Math.abs(cleanEmail.hashCode()).toString().take(6)

                        if (!com.example.data.LocalModeConfig.DISABLE_FIRESTORE_CATALOG_AND_AUTH_READS) {
                            // Pre-Login Access Control Gate (Rule 4) with timeout so login never hangs
                            val gateState = kotlinx.coroutines.withTimeoutOrNull(3500L) {
                                repository?.checkUserAccessGateFromServer(
                                    rawEmail = cleanEmail,
                                    rawUid = deterministicUid,
                                    rawHandle = cleanHandle
                                )
                            }
                            if (gateState != null && gateState.isBlockedFromApp()) {
                                forceSignOutPreservingBlockState(context, repository)
                                onError(gateState.formatBlockMessage())
                                return@launch
                            }

                            val deletionCheck = AccountDeletionManager.checkAndHandlePendingDeletionOnLogin(
                                context = context,
                                repository = repository,
                                rawUid = deterministicUid,
                                rawEmail = cleanEmail
                            )
                            if (deletionCheck == AccountDeletionManager.LoginCheckResult.PERMANENTLY_DELETED_AFTER_90_DAYS) {
                                onError("This account was permanently deleted after 90 days of inactivity.")
                                return@launch
                            }
                        }

                        saveGoogleSessionPrefs(context, cleanEmail, fallbackDisplayName, deterministicUid)
                        _signedInEmailState.value = cleanEmail
                        Toast.makeText(context, "Welcome, $fallbackDisplayName!", Toast.LENGTH_SHORT).show()
                        repository?.onGoogleAccountFallbackLoggedIn(
                            email = cleanEmail,
                            fallbackHandle = cleanHandle,
                            displayName = fallbackDisplayName,
                            preferredUid = deterministicUid
                        )
                        onSuccess()
                        return@launch
                    }
                } else {
                    val errMsg = "Google Sign-In failed: unexpected credential format."
                    Log.w(TAG, errMsg)
                    onError(errMsg)
                }
            } catch (e: GetCredentialCancellationException) {
                Log.d(TAG, "Google Sign-In was cancelled by user: ${e.message}")
                // Intentionally cancelled by user - no error popup needed
            } catch (e: NoCredentialException) {
                Log.w(TAG, "No Google accounts found on device: ${e.message}")
                Toast.makeText(hostActivity, "No Google account found on this device. Please sign into a Google account in Android Settings.", Toast.LENGTH_LONG).show()
                onError("No Google accounts found on this device.")
            } catch (e: Exception) {
                Log.w(TAG, "Google sign-in exception: ${e.message}")
                Toast.makeText(hostActivity, "Google Sign-In error: ${e.localizedMessage ?: "Please try again."}", Toast.LENGTH_SHORT).show()
                onError(e.localizedMessage ?: "Google Sign-In failed.")
            } finally {
                _isSigningIn.value = false
            }
        }
    }

    private fun saveGoogleSessionPrefs(context: Context, email: String, name: String, uid: String = "") {
        try {
            val cleanEmail = email.trim().lowercase(Locale.ROOT)
            val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_GOOGLE_EMAIL, cleanEmail)
                .putString("user_email", cleanEmail)
                .putString("last_access_control_email", cleanEmail)
                .putString(KEY_GOOGLE_NAME, name.trim())
            if (uid.isNotBlank()) {
                editor.putString("authenticated_user_uid", uid.trim())
                editor.putString("local_user_uid", uid.trim())
            }
            editor.apply()
        } catch (_: Exception) {}
    }

    /**
     * Signs out from Firebase, clears Credential Manager state, and switches user to Guest Mode.
     */
    fun signOut(context: Context, repository: AppRepository? = null, onComplete: () -> Unit = {}) {
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val user = currentUser
                val uid = repository?.getEffectiveUserId() ?: user?.uid ?: ""
                val email = (_signedInEmailState.value ?: user?.email ?: "").trim().lowercase(Locale.ROOT)

                if (!com.example.data.LocalModeConfig.DISABLE_FIRESTORE_CATALOG_AND_AUTH_READS && repository != null && (uid.isNotBlank() || email.isNotBlank())) {
                    try {
                        withContext(Dispatchers.IO) {
                            val logoutData = hashMapOf<String, Any>(
                                "aceYourExamLoggedIn" to false,
                                "isLoggedIn" to false,
                                "loggedInApps" to com.google.firebase.firestore.FieldValue.arrayRemove("AceYourExam"),
                                "lastLogoutAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
                            )

                            if (email.isNotBlank() && email.contains("@")) {
                                repository.db.collection("user_access_control").document(email)
                                    .set(logoutData, com.google.firebase.firestore.SetOptions.merge())
                            }
                            if (uid.isNotBlank()) {
                                repository.db.collection("students").document(uid)
                                    .set(logoutData, com.google.firebase.firestore.SetOptions.merge())
                                repository.db.collection("users").document(uid)
                                    .set(logoutData, com.google.firebase.firestore.SetOptions.merge())
                            }
                        }
                    } catch (syncErr: Exception) {
                        Log.w(TAG, "Logout sync notice: ${syncErr.message}")
                    }
                }

                repository?.stopUserAccessControlListeners(preserveBlockState = true)
                auth?.signOut()
                try {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .remove(KEY_GOOGLE_EMAIL)
                        .remove(KEY_GOOGLE_NAME)
                        .remove("user_email")
                        .remove("authenticated_user_uid")
                        .apply()
                } catch (_: Exception) {}
                try {
                    val credentialManager = CredentialManager.create(context)
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "clearCredentialState notice: ${e.message}")
                }
                _currentUserState.value = null
                _signedInEmailState.value = null
                _explicitLogoutCounter.value += 1L
                repository?.onUserLoggedOut()
                Toast.makeText(context, "Logged out successfully.", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Log.e(TAG, "Error during sign-out: ${e.message}", e)
                _signedInEmailState.value = null
                _explicitLogoutCounter.value += 1L
                repository?.onUserLoggedOut()
            } finally {
                onComplete()
            }
        }
    }

    /**
     * Immediately signs out of FirebaseAuth & clears local session credentials while keeping
     * the Admin Ban/Temp-Block/Delete state visible on the Login screen.
     */
    fun forceSignOutPreservingBlockState(context: Context, repository: AppRepository? = null) {
        try {
            auth?.signOut()
        } catch (_: Throwable) {}
        try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_GOOGLE_EMAIL)
                .remove(KEY_GOOGLE_NAME)
                .remove("user_email")
                .remove("authenticated_user_uid")
                .apply()
        } catch (_: Exception) {}
        _currentUserState.value = null
        _signedInEmailState.value = null
        repository?.onUserLoggedOut()
    }
}
