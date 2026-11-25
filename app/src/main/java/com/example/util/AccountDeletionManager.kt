package com.example.util

import android.content.Context
import android.util.Log
import android.widget.Toast
import com.example.data.AppRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Modular 90-day Grace-Period Account Deletion Manager.
 * - Requesting deletion marks the user's Firebase records with `PENDING_DELETION`
 *   and `scheduledPermanentDeletionAt = now + 90 days`, then signs them out.
 * - Logging back in within 90 days automatically cancels the deletion and restores the account.
 * - Logging in (or checking) after 90 days permanently wipes Firebase user data and Auth account.
 */
object AccountDeletionManager {
    private const val TAG = "AccountDeletionManager"
    const val GRACE_PERIOD_DAYS = 90L
    const val GRACE_PERIOD_MILLIS = GRACE_PERIOD_DAYS * 24L * 60L * 60L * 1000L

    enum class LoginCheckResult {
        NONE,
        REACTIVATED_WITHIN_90_DAYS,
        PERMANENTLY_DELETED_AFTER_90_DAYS
    }

    fun requestAccountDeletion(
        context: Context,
        repository: AppRepository,
        onComplete: () -> Unit,
        onError: (String) -> Unit
    ) {
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val now = System.currentTimeMillis()
                val purgeAt = now + GRACE_PERIOD_MILLIS
                val uid = repository.getEffectiveUserId().trim()
                val email = (GoogleAuthHelper.signedInEmailState.value
                    ?: GoogleAuthHelper.currentUser?.email
                    ?: "").trim().lowercase(Locale.ROOT)
                val userName = repository.userName.value.trim()

                if (uid.isBlank() && email.isBlank()) {
                    onError("No active account found to delete.")
                    return@launch
                }

                withContext(Dispatchers.IO) {
                    val pendingPayload = hashMapOf<String, Any>(
                        "accountDeletionStatus" to "PENDING_DELETION",
                        "deletionRequestedAt" to now,
                        "scheduledPermanentDeletionAt" to purgeAt,
                        "aceYourExamLoggedIn" to false,
                        "isLoggedIn" to false
                    )

                    if (uid.isNotBlank()) {
                        repository.db.collection("students").document(uid)
                            .set(pendingPayload, SetOptions.merge()).await()
                        repository.db.collection("users").document(uid)
                            .set(pendingPayload, SetOptions.merge()).await()
                    }
                    if (email.isNotBlank() && email.contains("@")) {
                        repository.db.collection("user_access_control").document(email)
                            .set(pendingPayload, SetOptions.merge()).await()
                    }

                    val requestDocId = uid.ifBlank { email }
                    val requestPayload = hashMapOf<String, Any>(
                        "uid" to uid,
                        "email" to email,
                        "userName" to userName,
                        "requestedAt" to now,
                        "scheduledPermanentDeletionAt" to purgeAt,
                        "status" to "PENDING_90_DAYS"
                    )
                    repository.db.collection("account_deletion_requests")
                        .document(requestDocId)
                        .set(requestPayload, SetOptions.merge()).await()
                }

                GoogleAuthHelper.signOut(context, repository) {
                    Toast.makeText(
                        context,
                        "Account scheduled for deletion. Log in within 90 days to recover it.",
                        Toast.LENGTH_LONG
                    ).show()
                    onComplete()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to schedule account deletion: ${e.message}", e)
                onError(e.localizedMessage ?: "Failed to schedule account deletion. Please try again.")
            }
        }
    }

    /**
     * Checks if the user had a pending 90-day deletion request when logging back in.
     * - Within 90 days: cancels deletion & restores account.
     * - After 90 days: permanently deletes all Firebase data & signs out.
     */
    suspend fun checkAndHandlePendingDeletionOnLogin(
        context: Context,
        repository: AppRepository?,
        rawUid: String,
        rawEmail: String
    ): LoginCheckResult {
        if (repository == null) return LoginCheckResult.NONE
        val uid = rawUid.trim()
        val email = rawEmail.trim().lowercase(Locale.ROOT)
        if (uid.isBlank() && email.isBlank()) return LoginCheckResult.NONE

        return try {
            withContext(Dispatchers.IO) {
                var status: String? = null
                var purgeAt = 0L

                if (uid.isNotBlank()) {
                    val snap = repository.db.collection("students").document(uid).get().await()
                    if (snap.exists()) {
                        status = snap.getString("accountDeletionStatus")
                        purgeAt = snap.getLong("scheduledPermanentDeletionAt") ?: 0L
                    }
                }
                if (status != "PENDING_DELETION" && email.isNotBlank() && email.contains("@")) {
                    val snap = repository.db.collection("user_access_control").document(email).get().await()
                    if (snap.exists()) {
                        status = snap.getString("accountDeletionStatus")
                        purgeAt = snap.getLong("scheduledPermanentDeletionAt") ?: 0L
                    }
                }

                if (status != "PENDING_DELETION") {
                    return@withContext LoginCheckResult.NONE
                }

                val now = System.currentTimeMillis()
                val requestDocId = uid.ifBlank { email }

                if (purgeAt > 0L && now >= purgeAt) {
                    // 90 days elapsed without login -> permanently wipe Firebase data
                    if (uid.isNotBlank()) {
                        runCatching { repository.db.collection("students").document(uid).delete().await() }
                        runCatching { repository.db.collection("users").document(uid).delete().await() }
                    }
                    if (email.isNotBlank() && email.contains("@")) {
                        runCatching { repository.db.collection("user_access_control").document(email).delete().await() }
                    }
                    runCatching {
                        repository.db.collection("account_deletion_requests").document(requestDocId)
                            .set(
                                mapOf("status" to "PERMANENTLY_DELETED", "permanentlyDeletedAt" to now),
                                SetOptions.merge()
                            ).await()
                    }
                    runCatching { Firebase.auth.currentUser?.delete()?.await() }
                    withContext(Dispatchers.Main) {
                        GoogleAuthHelper.forceSignOutPreservingBlockState(context, repository)
                        Toast.makeText(
                            context,
                            "Your previous account was permanently deleted after 90 days of inactivity.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    LoginCheckResult.PERMANENTLY_DELETED_AFTER_90_DAYS
                } else {
                    // User logged back in within 90 days -> restore account!
                    val clearUpdate = hashMapOf<String, Any>(
                        "accountDeletionStatus" to "ACTIVE",
                        "deletionRequestedAt" to FieldValue.delete(),
                        "scheduledPermanentDeletionAt" to FieldValue.delete()
                    )
                    if (uid.isNotBlank()) {
                        runCatching { repository.db.collection("students").document(uid).update(clearUpdate).await() }
                        runCatching { repository.db.collection("users").document(uid).update(clearUpdate).await() }
                    }
                    if (email.isNotBlank() && email.contains("@")) {
                        runCatching { repository.db.collection("user_access_control").document(email).update(clearUpdate).await() }
                    }
                    runCatching {
                        repository.db.collection("account_deletion_requests").document(requestDocId)
                            .set(
                                mapOf("status" to "CANCELLED_BY_LOGIN", "restoredAt" to now),
                                SetOptions.merge()
                            ).await()
                    }
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            context,
                            "Welcome back! Your account deletion was cancelled and your data is restored.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    LoginCheckResult.REACTIVATED_WITHIN_90_DAYS
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Pending deletion login check failed: ${e.message}")
            LoginCheckResult.NONE
        }
    }
}
