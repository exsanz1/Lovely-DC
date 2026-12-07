package com.ldrwidget.app.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessaging
import com.ldrwidget.app.BuildConfig
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

class AuthRepository(
    private val auth: FirebaseAuth,
    private val firestore: FirebaseFirestore,
    private val messaging: FirebaseMessaging,
) {
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val currentUserFlow: Flow<FirebaseUser?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun signInWithEmail(email: String, password: String): FirebaseUser {
        val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: error("Login gagal, coba lagi.")
        ensureUserProfileDocument(user)
        syncFcmToken()
        return user
    }

    suspend fun registerWithEmail(
        displayName: String,
        email: String,
        password: String,
    ): FirebaseUser {
        val cleanName = displayName.trim().take(50)
        require(cleanName.isNotBlank()) { "Nama panggilan tidak boleh kosong." }

        val result = auth.createUserWithEmailAndPassword(email.trim(), password).await()
        val user = result.user ?: error("Registrasi gagal, coba lagi.")

        val profileUpdate = UserProfileChangeRequest.Builder()
            .setDisplayName(cleanName)
            .build()
        user.updateProfile(profileUpdate).await()

        ensureUserProfileDocument(user, fallbackName = cleanName)
        syncFcmToken()
        return user
    }

    suspend fun signInWithGoogle(activityContext: Context): FirebaseUser {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()
        require(webClientId.isNotBlank()) {
            "GOOGLE_WEB_CLIENT_ID belum diisi di local.properties. Kamu tetap bisa login dengan Email."
        }

        val activity = activityContext.findActivity()
            ?: error("Activity tidak ditemukan untuk menampilkan dialog Google Sign-In.")

        // Use GetSignInWithGoogleOption (explicit Google account picker) instead of One-Tap
        // GetGoogleIdOption so button clicks work reliably across all Android/MIUI devices.
        val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInWithGoogleOption)
            .build()

        val credentialManager = CredentialManager.create(activity)
        val credentialResult = try {
            credentialManager.getCredential(
                context = activity,
                request = request,
            )
        } catch (_: GetCredentialCancellationException) {
            error("Login Google dibatalkan.")
        } catch (e: NoCredentialException) {
            error(
                "Tidak ada akun Google yang tersedia atau konfigurasi SHA-1 / Google Auth di Firebase belum cocok (${e.errorMessage ?: "NoCredential"}).",
            )
        } catch (e: GetCredentialException) {
            error("Login Google gagal: ${e.errorMessage ?: e.localizedMessage ?: e.type}")
        }

        val credential = credentialResult.credential
        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            error("Tipe kredensial Google tidak dikenali.")
        }

        val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
        val authResult = auth.signInWithCredential(firebaseCredential).await()
        val user = authResult.user ?: error("Login Google gagal.")

        ensureUserProfileDocument(user)
        syncFcmToken()
        return user
    }

    suspend fun ensureUserProfileDocument(
        user: FirebaseUser,
        fallbackName: String? = null,
    ) {
        val docRef = firestore.collection("users").document(user.uid)
        val snapshot = docRef.get().await()
        val token = runCatching { messaging.token.await() }.getOrDefault("")
        val now = Timestamp.now()

        if (!snapshot.exists()) {
            val resolvedName = (fallbackName
                ?: user.displayName
                ?: user.email?.substringBefore("@")
                ?: "Pengguna")
                .trim()
                .take(50)
                .ifBlank { "Pengguna" }

            val payload = hashMapOf<String, Any?>(
                "displayName" to resolvedName,
                "photoUrl" to user.photoUrl?.toString(),
                "fcmToken" to token,
                "roomId" to null,
                "updatedAt" to now,
            )
            docRef.set(payload).await()
        } else {
            val updates = mutableMapOf<String, Any?>(
                "updatedAt" to now,
            )
            if (token.isNotBlank()) {
                updates["fcmToken"] = token
            }
            if (!fallbackName.isNullOrBlank()) {
                updates["displayName"] = fallbackName.trim().take(50)
            }
            docRef.update(updates).await()
        }
    }

    suspend fun syncFcmToken(explicitToken: String? = null) {
        val user = auth.currentUser ?: return
        val token = explicitToken ?: runCatching { messaging.token.await() }.getOrNull() ?: return
        if (token.isBlank()) return

        val docRef = firestore.collection("users").document(user.uid)
        val snap = runCatching { docRef.get().await() }.getOrNull()
        if (snap != null && snap.exists()) {
            runCatching {
                docRef.update(
                    mapOf(
                        "fcmToken" to token,
                        "updatedAt" to Timestamp.now(),
                    ),
                ).await()
            }
        } else {
            runCatching { ensureUserProfileDocument(user) }
        }
    }

    suspend fun updateDisplayName(newName: String) {
        val user = auth.currentUser ?: error("Belum login")
        val cleanName = newName.trim().take(50)
        require(cleanName.isNotBlank()) { "Nama panggilan tidak boleh kosong." }

        val profileUpdate = UserProfileChangeRequest.Builder()
            .setDisplayName(cleanName)
            .build()
        user.updateProfile(profileUpdate).await()

        firestore.collection("users").document(user.uid).update(
            mapOf(
                "displayName" to cleanName,
                "updatedAt" to Timestamp.now(),
            ),
        ).await()
    }

    suspend fun getFreshIdToken(): String? {
        val user = auth.currentUser ?: return null
        return runCatching { user.getIdToken(false).await().token }.getOrNull()
    }

    fun signOut() {
        auth.signOut()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
