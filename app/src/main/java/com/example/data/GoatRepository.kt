package com.example.data

import android.content.Context
import android.os.Build
import com.example.R
import com.example.model.AdminGrant
import com.example.model.AdminVaultConfig
import com.example.model.AnalyticsEvent
import com.example.model.AppRelease
import com.example.model.CrashReport
import com.example.model.CrashSeverity
import com.example.model.CrashStatus
import com.example.model.DownloadRecord
import com.example.model.DownloadStatus
import com.example.model.ManagedApp
import com.example.model.UserProfile
import com.example.security.VaultCrypto
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.Blob
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class Publisher(val uid: String, val name: String, val email: String, val status: String)

class GoatRepository(private val db: FirebaseFirestore) {

    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    companion object {
        const val BOOTSTRAPPED_ADMIN_EMAIL = "bigstou16@gmail.com"
        private const val VAULT_DOC_ID = "config"
        private val DAY_FORMAT = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        fun todayKey(): String = synchronized(DAY_FORMAT) { DAY_FORMAT.format(Date()) }
    }

    fun currentUserId(): String = auth.currentUser?.uid.orEmpty()

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to continue.")
    }

    fun isCurrentUserBootstrappedAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    suspend fun checkIsAdmin(): Result<Boolean> {
        return try {
            val uid = requireUserId()
            if (isCurrentUserBootstrappedAdmin()) return Result.success(true)
            val snap = db.collection("admins").document(uid).get().await()
            Result.success(snap.exists())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "admins/${auth.currentUser?.uid}")
            Result.failure(e)
        }
    }

    suspend fun ensureUserProfile(installedCount: Int): Result<UserProfile> {
        var path = "store_users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not authenticated")
            val uid = user.uid
            val ref = db.collection("store_users").document(uid)
            path = ref.path
            val snap = ref.get().await()
            val displayName = (user.displayName?.takeIf { it.isNotBlank() }
                ?: user.email?.substringBefore("@")
                ?: "Goat User").take(80)
            val email = (user.email ?: "").take(160)
            val model = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120)

            if (!snap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "photoUrl" to (user.photoUrl?.toString()?.take(500)),
                    "deviceModel" to model,
                    "accountStatus" to "ACTIVE",
                    "autoDownload" to true,
                    "autoInstall" to false,
                    "wifiOnly" to true,
                    "notifyReleases" to true,
                    "notifyInstalls" to true,
                    "notifyCrashes" to isCurrentUserBootstrappedAdmin(),
                    "checkIntervalMinutes" to 60L,
                    "installedCount" to installedCount.toLong().coerceAtLeast(0L),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                ref.set(payload).await()
            } else {
                val updates = mapOf(
                    "displayName" to displayName,
                    "email" to email,
                    "deviceModel" to model,
                    "installedCount" to installedCount.toLong().coerceAtLeast(0L),
                    "lastActiveAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                ref.update(updates).await()
            }
            val updatedSnap = ref.get().await()
            val profile = updatedSnap.toObject(
                UserProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: UserProfile(userId = uid, displayName = displayName, email = email)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeMyProfile(): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        val path = "store_users/$uid"
        emitAll(
            db.collection("store_users").document(uid)
                .snapshots()
                .map { snap ->
                    snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    suspend fun updateMyPreferences(
        autoDownload: Boolean? = null,
        autoInstall: Boolean? = null,
        wifiOnly: Boolean? = null,
        notifyReleases: Boolean? = null,
        notifyInstalls: Boolean? = null,
        notifyCrashes: Boolean? = null,
        checkIntervalMinutes: Long? = null,
        installedCount: Long? = null
    ): Result<Unit> {
        var path = "store_users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val ref = db.collection("store_users").document(uid)
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "lastActiveAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            autoDownload?.let { updates["autoDownload"] = it }
            autoInstall?.let { updates["autoInstall"] = it }
            wifiOnly?.let { updates["wifiOnly"] = it }
            notifyReleases?.let { updates["notifyReleases"] = it }
            notifyInstalls?.let { updates["notifyInstalls"] = it }
            notifyCrashes?.let { updates["notifyCrashes"] = it }
            checkIntervalMinutes?.let { updates["checkIntervalMinutes"] = it.coerceIn(15L, 1440L) }
            installedCount?.let { updates["installedCount"] = it.coerceAtLeast(0L) }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeApps(includeAdminOnly: Boolean): Flow<List<ManagedApp>> = flow {
        val uid = currentUserId()
        val path = "apps"
        val query: Query = if (includeAdminOnly) {
            db.collection("apps")
        } else {
            db.collection("apps").whereEqualTo("visibility", "STORE")
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(ManagedApp::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMyPublishedApps(): Flow<List<ManagedApp>> = flow {
        val uid = requireUserId()
        val path = "apps"
        emitAll(
            db.collection("apps").whereEqualTo("ownerUid", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ManagedApp::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeReleases(
        appId: String,
        includeAdminOnly: Boolean,
        isOwner: Boolean = false
    ): Flow<List<AppRelease>> = flow {
        val uid = currentUserId()
        val path = "apps/$appId/releases"
        val base = db.collection("apps").document(appId).collection("releases")
        val query: Query = when {
            includeAdminOnly -> base
            isOwner -> base.whereEqualTo("publishedBy", uid)
            else -> base.whereEqualTo("visibility", "STORE")
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(AppRelease::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.versionCode }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeMyDownloads(): Flow<List<DownloadRecord>> = flow {
        val uid = requireUserId()
        val path = "store_users/$uid/downloads"
        emitAll(
            db.collection("store_users").document(uid).collection("downloads")
                .snapshots()
                .map { snap ->
                    snap.toObjects(DownloadRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun createDownloadRecord(
        app: ManagedApp,
        status: DownloadStatus = DownloadStatus.QUEUED
    ): Result<String> {
        var path = "store_users/${auth.currentUser?.uid ?: "unauthenticated"}/downloads"
        return try {
            val uid = requireUserId()
            val ref = db.collection("store_users").document(uid).collection("downloads").document()
            path = ref.path
            val payload = mapOf(
                "appId" to app.id,
                "appName" to app.name.take(80),
                "packageName" to app.packageName.take(150),
                "versionName" to app.latestVersionName.take(40),
                "versionCode" to app.latestVersionCode.coerceAtLeast(1L),
                "status" to status.name,
                "progressPercent" to 0L,
                "bytesDownloaded" to 0L,
                "totalBytes" to app.sizeBytes.coerceAtLeast(0L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(ref.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateDownloadRecord(
        downloadId: String,
        status: DownloadStatus,
        progressPercent: Int,
        bytesDownloaded: Long,
        totalBytes: Long,
        errorMessage: String? = null
    ): Result<Unit> {
        var path = "store_users/${auth.currentUser?.uid ?: "unauthenticated"}/downloads/$downloadId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("store_users").document(uid).collection("downloads").document(downloadId)
            path = ref.path
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "progressPercent" to progressPercent.toLong().coerceIn(0L, 100L),
                "bytesDownloaded" to bytesDownloaded.coerceAtLeast(0L),
                "totalBytes" to totalBytes.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!errorMessage.isNullOrBlank()) {
                updates["errorMessage"] = errorMessage.take(500)
            }
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDownloadRecord(downloadId: String): Result<Unit> {
        var path = "store_users/${auth.currentUser?.uid ?: "unauthenticated"}/downloads/$downloadId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("store_users").document(uid).collection("downloads").document(downloadId)
            path = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementAppDownloadCount(appId: String): Result<Unit> {
        val path = "apps/$appId"
        return try {
            requireUserId()
            db.collection("apps").document(appId)
                .update(
                    mapOf(
                        "downloadCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeCrashReports(isAdmin: Boolean): Flow<List<CrashReport>> = flow {
        val uid = requireUserId()
        val path = "crash_reports"
        val query = if (isAdmin) {
            db.collection("crash_reports")
        } else {
            db.collection("crash_reports").whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(CrashReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun submitCrashReport(
        appId: String,
        appName: String,
        packageName: String,
        versionName: String,
        versionCode: Long,
        severity: CrashSeverity,
        title: String,
        stackTrace: String
    ): Result<Unit> {
        var path = "crash_reports"
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Not authenticated")
            val ref = db.collection("crash_reports").document()
            path = ref.path
            val payload = mapOf(
                "userId" to user.uid,
                "userEmail" to (user.email ?: "").take(160),
                "appId" to appId.take(128),
                "appName" to appName.trim().ifBlank { "Goat Store" }.take(80),
                "packageName" to packageName.trim().ifBlank { "com.example" }.take(150),
                "versionName" to versionName.trim().ifBlank { "1.0.0" }.take(40),
                "versionCode" to versionCode.coerceAtLeast(0L),
                "severity" to severity.name,
                "status" to CrashStatus.OPEN.name,
                "title" to title.trim().ifBlank { "Unhandled Exception" }.take(140),
                "stackTrace" to stackTrace.trim().ifBlank { "No stack trace captured." }.take(4000),
                "deviceModel" to "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(120),
                "androidVersion" to "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})".take(40),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCrashStatus(reportId: String, status: CrashStatus): Result<Unit> {
        val path = "crash_reports/$reportId"
        return try {
            requireUserId()
            db.collection("crash_reports").document(reportId)
                .update(
                    mapOf(
                        "status" to status.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCrashReport(reportId: String): Result<Unit> {
        val path = "crash_reports/$reportId"
        return try {
            requireUserId()
            db.collection("crash_reports").document(reportId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeAnalyticsEvents(isAdmin: Boolean): Flow<List<AnalyticsEvent>> = flow {
        val uid = requireUserId()
        val path = "analytics_events"
        val query = if (isAdmin) {
            db.collection("analytics_events")
        } else {
            db.collection("analytics_events").whereEqualTo("userId", uid)
        }
        emitAll(
            query.snapshots()
                .map { snap ->
                    snap.toObjects(AnalyticsEvent::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun recordAnalyticsEvent(
        eventType: String,
        appId: String = "",
        channel: String = "STABLE"
    ): Result<Unit> {
        var path = "analytics_events"
        return try {
            val uid = requireUserId()
            val ref = db.collection("analytics_events").document()
            path = ref.path
            val payload = mapOf(
                "userId" to uid,
                "appId" to appId.take(128),
                "eventType" to eventType,
                "channel" to channel.take(20),
                "dayKey" to todayKey(),
                "createdAt" to FieldValue.serverTimestamp()
            )
            ref.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Admin Operations ---

    /** The rules compare the password; it is never stored in the app or readable from it. */
    suspend fun unlockAdmin(password: String): Result<Unit> {
        return try {
            val user = auth.currentUser ?: throw IllegalStateException("Sign in first.")
            val claim = db.collection("admin_claims").document(user.uid)
            claim.set(mapOf("code" to password)).await()
            try {
                val grant = db.collection("admins").document(user.uid)
                if (!grant.get().await().exists()) {
                    grant.set(
                        mapOf(
                            "email" to (user.email ?: "").take(160),
                            "grantedBy" to user.uid,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            } finally {
                claim.delete()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** "PENDING", "APPROVED" or null when the user never asked. */
    fun observeMyPublisherStatus(): Flow<String?> =
        db.collection("publishers").document(currentUserId()).snapshots().map { it.getString("status") }

    fun observePublishers(): Flow<List<Publisher>> =
        db.collection("publishers").snapshots().map { snap ->
            snap.documents.map {
                Publisher(it.id, it.getString("name").orEmpty(), it.getString("email").orEmpty(), it.getString("status").orEmpty())
            }.sortedBy { it.status != "PENDING" }
        }

    suspend fun requestPublisher(): Result<Unit> = runCatching {
        val user = auth.currentUser ?: throw IllegalStateException("Sign in first.")
        db.collection("publishers").document(user.uid).set(
            mapOf(
                "name" to (user.displayName ?: "").take(80),
                "email" to (user.email ?: "").take(160),
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Unit
    }

    suspend fun setPublisher(uid: String, approve: Boolean): Result<Unit> = runCatching {
        val ref = db.collection("publishers").document(uid)
        if (approve) ref.update("status", "APPROVED").await() else ref.delete().await()
        Unit
    }

    suspend fun saveScreenshots(appId: String, shots: List<ByteArray>): Result<Unit> = runCatching {
        val folder = db.collection("apps").document(appId).collection("screenshots")
        shots.forEachIndexed { index, bytes ->
            folder.document(index.toString()).set(mapOf("data" to Blob.fromBytes(bytes))).await()
        }
        for (index in shots.size until 5) folder.document(index.toString()).delete().await()
    }

    suspend fun loadScreenshots(appId: String): List<ByteArray> = runCatching {
        db.collection("apps").document(appId).collection("screenshots").get().await()
            .documents.sortedBy { it.id }.mapNotNull { it.getBlob("data")?.toBytes() }
    }.getOrDefault(emptyList())

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        val path = "store_users"
        emitAll(
            db.collection("store_users").snapshots()
                .map { snap ->
                    snap.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.lastActiveAt?.seconds ?: 0L }
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeAdminGrants(): Flow<List<AdminGrant>> = flow {
        val uid = requireUserId()
        val path = "admins"
        emitAll(
            db.collection("admins").snapshots()
                .map { snap ->
                    snap.toObjects(AdminGrant::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    unwrapAndLog(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    suspend fun setUserAccountStatus(targetUid: String, status: String): Result<Unit> {
        val path = "store_users/$targetUid"
        return try {
            requireUserId()
            db.collection("store_users").document(targetUid)
                .update(
                    mapOf(
                        "accountStatus" to if (status == "SUSPENDED") "SUSPENDED" else "ACTIVE",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setAdminRole(targetUid: String, email: String, grant: Boolean): Result<Unit> {
        val path = "admins/$targetUid"
        return try {
            val uid = requireUserId()
            val ref = db.collection("admins").document(targetUid)
            if (grant) {
                ref.set(
                    mapOf(
                        "email" to email.take(160),
                        "grantedBy" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun publishAppOrRelease(
        existingAppId: String?,
        name: String,
        packageName: String,
        category: String,
        channel: String,
        visibility: String,
        description: String,
        versionName: String,
        versionCode: Long,
        minSdk: Long,
        sizeBytes: Long,
        releaseNotes: String,
        apkUrl: String,
        sha256: String,
        accentHex: String,
        forceUpdate: Boolean,
        isAdmin: Boolean = false,
        publisherNameOverride: String = "",
        iconUrl: String = ""
    ): Result<String> {
        var path = "apps"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser
            val cleanName = name.trim().take(60)
            val cleanPkg = packageName.trim().take(150)
            val cleanVersion = versionName.trim().take(40)
            if (cleanName.isEmpty() || cleanVersion.isEmpty()) {
                return Result.failure(IllegalArgumentException("App name and version name are required."))
            }
            if (!cleanPkg.matches(Regex("^[a-zA-Z0-9._\\-]{3,150}$"))) {
                return Result.failure(IllegalArgumentException("Package name must be 3–150 chars (letters, numbers, '.', '_', '-')."))
            }
            val cleanUrl = apkUrl.trim()
            if (cleanUrl.isNotEmpty() && !cleanUrl.startsWith("https://")) {
                return Result.failure(IllegalArgumentException("APK URL must start with https:// or be left blank."))
            }
            val cleanIconUrl = iconUrl.trim()
            val uploadedIcon = cleanIconUrl.startsWith("data:image/") && cleanIconUrl.length < MAX_ICON_LENGTH
            val linkedIcon = cleanIconUrl.startsWith("https://") && cleanIconUrl.length <= 500
            if (cleanIconUrl.isNotEmpty() && !uploadedIcon && !linkedIcon) {
                return Result.failure(IllegalArgumentException("That app icon can't be used. Choose another picture."))
            }
            val cleanHex = if (accentHex.matches(Regex("^#[0-9a-fA-F]{6}$"))) accentHex else "#10B981"
            val effectiveVisibility = if (isAdmin) visibility else "PENDING_REVIEW"
            val effectiveForceUpdate = if (isAdmin) forceUpdate else false
            // Every app published through the admin dashboard carries the official
            // Goat Team® identity, no matter what (if anything) was typed into the
            // publisher field — this is not a default, it's enforced.
            val effectivePublisherName = if (isAdmin) {
                ManagedApp.OFFICIAL_PUBLISHER_NAME
            } else {
                publisherNameOverride.trim()
                    .ifBlank { user?.displayName?.trim().orEmpty() }
                    .ifBlank { user?.email?.substringBefore("@")?.trim().orEmpty() }
                    .ifBlank { "Publisher" }
                    .take(80)
            }
            val effectiveIsOfficialPublisher = isAdmin

            val appRef = if (!existingAppId.isNullOrBlank()) {
                db.collection("apps").document(existingAppId)
            } else {
                db.collection("apps").document()
            }
            path = appRef.path
            val appId = appRef.id

            if (existingAppId.isNullOrBlank()) {
                val payload = mapOf(
                    "ownerUid" to uid,
                    "publisherName" to effectivePublisherName,
                    "isOfficialPublisher" to effectiveIsOfficialPublisher,
                    "visibility" to effectiveVisibility,
                    "name" to cleanName,
                    "packageName" to cleanPkg,
                    "category" to category,
                    "channel" to channel,
                    "description" to description.trim().take(600),
                    "latestVersionName" to cleanVersion,
                    "latestVersionCode" to versionCode.coerceAtLeast(1L),
                    "minSdk" to minSdk.coerceIn(21L, 40L),
                    "sizeBytes" to sizeBytes.coerceAtLeast(0L),
                    "downloadCount" to 0L,
                    "activeUsersCount" to 0L,
                    "crashCount" to 0L,
                    "releaseNotes" to releaseNotes.trim().take(1000),
                    "apkUrl" to cleanUrl.take(1000),
                    "iconUrl" to cleanIconUrl,
                    "sha256" to sha256.trim().take(128),
                    "accentHex" to cleanHex,
                    "iconSymbol" to "apps",
                    "forceUpdate" to effectiveForceUpdate,
                    "reviewNote" to "",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                appRef.set(payload).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "publisherName" to effectivePublisherName,
                    "isOfficialPublisher" to effectiveIsOfficialPublisher,
                    "name" to cleanName,
                    "packageName" to cleanPkg,
                    "category" to category,
                    "channel" to channel,
                    "description" to description.trim().take(600),
                    "latestVersionName" to cleanVersion,
                    "latestVersionCode" to versionCode.coerceAtLeast(1L),
                    "minSdk" to minSdk.coerceIn(21L, 40L),
                    "sizeBytes" to sizeBytes.coerceAtLeast(0L),
                    "releaseNotes" to releaseNotes.trim().take(1000),
                    "apkUrl" to cleanUrl.take(1000),
                    "iconUrl" to cleanIconUrl,
                    "sha256" to sha256.trim().take(128),
                    "accentHex" to cleanHex,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (isAdmin) {
                    updates["visibility"] = effectiveVisibility
                    updates["forceUpdate"] = effectiveForceUpdate
                    if (effectiveVisibility == "STORE") {
                        updates["reviewNote"] = ""
                    }
                } else {
                    // Any user edit or new version must pass admin review again
                    updates["visibility"] = "PENDING_REVIEW"
                }
                appRef.update(updates).await()
            }

            val releaseRef = appRef.collection("releases").document()
            val releasePayload = mapOf(
                "appId" to appId,
                "visibility" to effectiveVisibility,
                "versionName" to cleanVersion,
                "versionCode" to versionCode.coerceAtLeast(1L),
                "channel" to channel,
                "releaseNotes" to releaseNotes.trim().take(1000),
                "apkUrl" to cleanUrl.take(1000),
                "sha256" to sha256.trim().take(128),
                "sizeBytes" to sizeBytes.coerceAtLeast(0L),
                "publishedBy" to uid,
                "createdAt" to FieldValue.serverTimestamp()
            )
            releaseRef.set(releasePayload).await()
            Result.success(appId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun rollbackAppToRelease(appId: String, release: AppRelease): Result<Unit> {
        val path = "apps/$appId"
        return try {
            requireUserId()
            db.collection("apps").document(appId)
                .update(
                    mapOf(
                        "latestVersionName" to release.versionName.take(40),
                        "latestVersionCode" to release.versionCode.coerceAtLeast(1L),
                        "channel" to release.channel,
                        "releaseNotes" to release.releaseNotes.take(1000),
                        "apkUrl" to release.apkUrl.take(1000),
                        "sha256" to release.sha256.take(128),
                        "sizeBytes" to release.sizeBytes.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reviewAppSubmission(
        appId: String,
        approve: Boolean,
        reviewNote: String = ""
    ): Result<Unit> {
        val path = "apps/$appId"
        return try {
            requireUserId()
            val newVisibility = if (approve) "STORE" else "REJECTED"
            val cleanNote = if (approve) "" else reviewNote.trim().take(300)
            val appRef = db.collection("apps").document(appId)
            appRef.update(
                mapOf(
                    "visibility" to newVisibility,
                    "reviewNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val pendingReleases = appRef.collection("releases")
                .whereEqualTo("visibility", "PENDING_REVIEW")
                .get()
                .await()
            pendingReleases.documents.forEach { doc ->
                doc.reference.update(mapOf("visibility" to newVisibility)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /** Admin only. A banned app is hidden and its publisher can't touch it. */
    suspend fun setAppBanned(appId: String, banned: Boolean): Result<Unit> = runCatching {
        val visibility = if (banned) "BANNED" else "PENDING_REVIEW"
        val ref = db.collection("apps").document(appId)
        ref.update(
            mapOf("visibility" to visibility, "reviewNote" to "", "updatedAt" to FieldValue.serverTimestamp()),
        ).await()
        ref.collection("releases").get().await().documents.forEach {
            it.reference.update("visibility", visibility).await()
        }
    }

    private suspend fun appIdsOwnedBy(uid: String): List<String> =
        db.collection("apps").whereEqualTo("ownerUid", uid).get().await().documents.map { it.id }

    /** Admin only. Banning also takes down everything the person published. */
    suspend fun setUserBanned(uid: String, banned: Boolean): Result<Unit> = runCatching {
        setUserAccountStatus(uid, if (banned) "SUSPENDED" else "ACTIVE").getOrThrow()
        if (banned) appIdsOwnedBy(uid).forEach { setAppBanned(it, true).getOrThrow() }
    }

    /**
     * Admin only. Deletes the person's apps, publisher access and store record. A banned
     * person's record is kept, otherwise signing in again would lift the ban.
     */
    suspend fun removeUser(uid: String): Result<Unit> = runCatching {
        appIdsOwnedBy(uid).forEach { deleteApp(it).getOrThrow() }
        db.collection("publishers").document(uid).delete().await()
        val record = db.collection("store_users").document(uid)
        if (record.get().await().getString("accountStatus") != "SUSPENDED") record.delete().await()
        Unit
    }

    suspend fun deleteApp(appId: String): Result<Unit> {
        val path = "apps/$appId"
        return try {
            val uid = requireUserId()
            val ref = db.collection("apps").document(appId)
            // Screenshots and releases go first: the rules need the app to still exist to allow it.
            runCatching { saveScreenshots(appId, emptyList()).getOrThrow() }
            runCatching {
                val releases = ref.collection("releases")
                val mine = if (checkIsAdmin().getOrDefault(false)) releases else releases.whereEqualTo("publishedBy", uid)
                mine.get().await().documents.forEach { it.reference.delete().await() }
            }
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Admin Vault Passcode ---

    suspend fun fetchAdminVaultConfig(): Result<AdminVaultConfig?> {
        val path = "admin_vault/$VAULT_DOC_ID"
        return try {
            requireUserId()
            val snap = db.collection("admin_vault").document(VAULT_DOC_ID).get().await()
            if (!snap.exists()) return Result.success(null)
            Result.success(
                snap.toObject(AdminVaultConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun setOrRotateVaultPasscode(passcode: CharArray, isExisting: Boolean): Result<AdminVaultConfig> {
        val path = "admin_vault/$VAULT_DOC_ID"
        return try {
            val uid = requireUserId()
            val hashed = VaultCrypto.hashPasscode(passcode)
            val ref = db.collection("admin_vault").document(VAULT_DOC_ID)
            if (!isExisting) {
                ref.set(
                    mapOf(
                        "ownerUid" to uid,
                        "saltBase64" to hashed.saltBase64,
                        "hashBase64" to hashed.hashBase64,
                        "iterations" to hashed.iterations.toLong(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.update(
                    mapOf(
                        "saltBase64" to hashed.saltBase64,
                        "hashBase64" to hashed.hashBase64,
                        "iterations" to hashed.iterations.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            val snap = ref.get().await()
            val config = snap.toObject(
                AdminVaultConfig::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: AdminVaultConfig(
                ownerUid = uid,
                saltBase64 = hashed.saltBase64,
                hashBase64 = hashed.hashBase64,
                iterations = hashed.iterations.toLong()
            )
            Result.success(config)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun unwrapAndLog(error: Throwable, op: OperationType, path: String, expectedUid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }
}
