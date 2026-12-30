package com.example.auth

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.LinkState
import com.example.data.LinkedAccount
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest

/** False when the app was built without google-services.json. */
fun isServerConfigured(context: Context): Boolean = FirebaseApp.getApps(context).isNotEmpty()

/** Outlives the sign-in screen, which closes as soon as Firebase reports a user. */
private val accountScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

/** Same number the Goat Account app derives from the user id. */
fun goatNumber(uid: String): Long {
    val digest = MessageDigest.getInstance("SHA-256").digest(uid.toByteArray())
    var value = 0L
    for (i in 0 until 8) value = (value shl 8) or (digest[i].toLong() and 0xFFL)
    return 1_000_000_000L + ((value and Long.MAX_VALUE) % 9_000_000_000L)
}

/** The signed-in user's own Goat profile, from the same document the Goat Account app edits. */
suspend fun readGoatProfile(context: Context): LinkedAccount? = runCatching {
    val user = Firebase.auth.currentUser ?: return null
    val doc = FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
        .collection("users").document(user.uid).get().await()
    LinkedAccount(
        state = LinkState.READY,
        email = user.email.orEmpty(),
        name = doc.getString("displayName").orEmpty(),
        handle = doc.getString("goatHandle").orEmpty(),
        number = doc.getLong("userNumber") ?: 0L,
        bio = doc.getString("bio").orEmpty(),
        phone = doc.getString("phoneNumber").orEmpty(),
        createdAt = doc.getTimestamp("createdAt")?.toDate()?.time ?: 0L,
    )
}.getOrNull()

/** Creates users/{uid} in the shape the Goat Account app uses, when it is not there yet. */
fun ensureGoatProfile(context: Context, chosenName: String = "") {
    val app = context.applicationContext
    accountScope.launch {
        runCatching {
            val user = Firebase.auth.currentUser ?: return@launch
            val ref = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                .collection("users").document(user.uid)
            if (ref.get().await().exists()) return@launch
            val name = chosenName.trim()
                .ifBlank { user.displayName?.trim().orEmpty() }
                .ifBlank { user.email?.substringBefore("@").orEmpty() }
                .ifBlank { "Goat Member" }
                .take(80)
            val handle = name.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "member" }.take(28)
            ref.set(
                mapOf(
                    "userId" to user.uid,
                    "userNumber" to goatNumber(user.uid),
                    "displayName" to name,
                    "email" to user.email?.trim()?.takeIf { it.length in 3..120 },
                    "goatHandle" to "@$handle",
                    "biometricEnabled" to false,
                    "biometricScope" to "ALL_APPS",
                    "requireBiometricForPairing" to true,
                    "browserLinked" to true,
                    "tvLinked" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null },
            ).await()
        }.onFailure { Log.w("GoatAccount", "Profile not created: ${it.message}") }
    }
}

fun signInWithEmail(context: Context, email: String, password: String, onError: (String) -> Unit) {
    val app = context.applicationContext
    accountScope.launch {
        runCatching { Firebase.auth.signInWithEmailAndPassword(email.trim(), password).await() }
            .onSuccess { ensureGoatProfile(app) }
            .onFailure { onError(it.localizedMessage ?: "Sign in failed.") }
    }
}

fun registerWithEmail(context: Context, name: String, email: String, password: String, onError: (String) -> Unit) {
    val app = context.applicationContext
    accountScope.launch {
        runCatching {
            val user = Firebase.auth.createUserWithEmailAndPassword(email.trim(), password).await().user!!
            runCatching {
                user.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name.trim()).build()).await()
                user.sendEmailVerification().await()
            }
        }.onSuccess { ensureGoatProfile(app, name) }
            .onFailure { onError(it.localizedMessage ?: "Could not create the account.") }
    }
}

fun sendPasswordReset(email: String, onResult: (String) -> Unit) {
    accountScope.launch {
        runCatching { Firebase.auth.sendPasswordResetEmail(email.trim()).await() }
            .onSuccess { onResult("Password reset email sent.") }
            .onFailure { onResult(it.localizedMessage ?: "Could not send the email.") }
    }
}

fun resendVerification(onResult: (String) -> Unit) {
    accountScope.launch {
        runCatching { Firebase.auth.currentUser!!.sendEmailVerification().await() }
            .onSuccess { onResult("Verification email sent. Check spam too.") }
            .onFailure { onResult(it.localizedMessage ?: "Could not send the email.") }
    }
}
