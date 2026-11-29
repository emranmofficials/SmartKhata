package com.example.auth

import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * UI-facing user model. Keeps the rest of the app independent of whether Firebase is configured.
 */
data class AppUser(
    val uid: String,
    val displayName: String?,
    val email: String?
)

object AppAuth {
    /** True only when a real google-services.json was present at build time. */
    val isConfigured: Boolean = BuildConfig.FIREBASE_CONFIGURED

    /** Stable local identity used when Firebase is not configured (offline-only build). */
    private val offlineUser = AppUser(
        uid = "local-offline-user",
        displayName = "Offline User",
        email = null
    )

    fun currentUser(): AppUser? =
        if (isConfigured) Firebase.auth.currentUser?.toAppUser() else offlineUser

    fun userFlow(): Flow<AppUser?> =
        if (isConfigured) {
            Firebase.auth.authStateFlow().map { user -> user?.toAppUser() }
        } else {
            kotlinx.coroutines.flow.flowOf(offlineUser)
        }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onBeforeSignOut: suspend () -> Unit = {},
        onSignOutComplete: () -> Unit = {}
    ) {
        if (isConfigured) {
            signOutUser(
                credentialManager = credentialManager,
                scope = scope,
                onBeforeSignOut = onBeforeSignOut,
                onSignOutComplete = onSignOutComplete
            )
        } else {
            onSignOutComplete()
        }
    }
}

private fun FirebaseUser.toAppUser(): AppUser = AppUser(
    uid = uid,
    displayName = displayName,
    email = email
)
